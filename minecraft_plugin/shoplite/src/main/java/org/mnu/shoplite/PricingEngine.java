package org.mnu.shoplite;

import java.util.*;

/**
 * PricingEngine (집계 기반 + 로그 확장)
 * - windowSeconds는 ShopConfig.DynamicCfg에서만 읽음
 * - 거래 집계 후 윈도우 종료 시 일괄 반영
 * - floor/ceiling(±%) 클램프, sell <= buy 보장
 */
public class PricingEngine implements Runnable {

    private final ShopLitePlugin plugin;
    private final ShopConfig cfg;
    private final ShopDataStore store;

    private static final int MIN_WINDOW_SECONDS = 15;

    private static final class Agg {
        int buys, sells;
        void addBuy(int n)  { buys  += Math.max(1, n); }
        void addSell(int n) { sells += Math.max(1, n); }
        boolean isEmpty() { return buys == 0 && sells == 0; }
        void reset() { buys = sells = 0; }
    }

    // shopKey -> itemKey -> Agg
    private final Map<String, Map<String, Agg>> buckets = new HashMap<>();

    private final Map<String, Integer> lastWindowSeconds = new HashMap<>();
    private final Set<String> loggedDynDisabled = new HashSet<>();

    private long lastFlushMillis = System.currentTimeMillis();

    public PricingEngine(ShopLitePlugin plugin, ShopConfig cfg, ShopDataStore store) {
        this.plugin = Objects.requireNonNull(plugin);
        this.cfg    = Objects.requireNonNull(cfg);
        this.store  = Objects.requireNonNull(store);
    }

    private boolean dynEnabled(ShopConfig.Shop shop) {
        return shop != null && shop.dynamic != null && shop.dynamic.enabled;
    }

    private int windowSeconds(ShopConfig.Shop shop, String shopKey) {
        int result = (shop != null && shop.dynamic != null)
                ? Math.max(MIN_WINDOW_SECONDS, shop.dynamic.windowSeconds)
                : 300;
        Integer prev = lastWindowSeconds.get(shopKey);
        if (prev == null || prev != result) {
            lastWindowSeconds.put(shopKey, result);
            plugin.getLogger().info("[Pricing] windowSeconds(shop=" + shopKey + ")=" + result);
        }
        return result;
    }

    private double safeElasticity(ShopConfig.Shop shop) {
        double e = (shop != null && shop.dynamic != null) ? shop.dynamic.elasticity : 0.0;
        if (Double.isNaN(e) || Double.isInfinite(e) || e < 0) e = 0.0;
        return Math.min(e, 0.02); // 윈도우당 최대 2% 기준
    }

    private static double clamp(double v, double lo, double hi) {
        if (lo > hi) { double t = lo; lo = hi; hi = t; }
        return Math.max(lo, Math.min(hi, v));
    }

    private static double round(double v) {
        return Math.rint(v);
    }

    public double[] currentPrices(String shopKey, ShopConfig.Shop shop, ShopConfig.ShopItem item) {
        double baseBuy  = item.baseBuyPrice;
        double baseSell = item.baseSellPrice;

        if (!dynEnabled(shop)) {
            double buy  = Math.max(1.0, round(baseBuy));
            double sell = Math.max(1.0, Math.min(buy, round(baseSell)));
            return new double[]{buy, sell};
        }

        double curBuy  = store.getCurrentPrice(shopKey, item.key(), "buy",  baseBuy);
        double curSell = store.getCurrentPrice(shopKey, item.key(), "sell", baseSell);

        int floorPct = Math.max(0, shop.dynamic.floor);
        int ceilPct  = Math.max(0, shop.dynamic.ceiling);

        double loBuy   = baseBuy  * (1 - floorPct / 100.0);
        double hiBuy   = baseBuy  * (1 + ceilPct  / 100.0);
        double loSell  = baseSell * (1 - floorPct / 100.0);
        double hiSell  = baseSell * (1 + ceilPct  / 100.0);

        double buy  = round(clamp(curBuy,  loBuy,  hiBuy));
        double sell = round(clamp(curSell, loSell, hiSell));
        buy  = Math.max(1.0, buy);
        sell = Math.max(1.0, Math.min(buy, sell));

        return new double[]{buy, sell};
    }

    public void onBuy(String shopKey, ShopConfig.Shop shop, ShopConfig.ShopItem item) {
        if (!dynEnabled(shop)) return;
        buckets.computeIfAbsent(shopKey, k -> new HashMap<>())
                .computeIfAbsent(item.key(), k -> new Agg())
                .addBuy(1);
    }

    public void onSell(String shopKey, ShopConfig.Shop shop, ShopConfig.ShopItem item) {
        if (!dynEnabled(shop)) return;
        buckets.computeIfAbsent(shopKey, k -> new HashMap<>())
                .computeIfAbsent(item.key(), k -> new Agg())
                .addSell(1);
    }

    /** (선택) 편집 저장 시 기본가로 현재가 초기화할 때 유용 */
    public void resetToBase(String shopKey, ShopConfig.Shop shop, ShopConfig.ShopItem item) {
        double buy  = Math.max(1.0, Math.rint(item.baseBuyPrice));
        double sell = Math.max(1.0, Math.min(buy, Math.rint(item.baseSellPrice)));
        store.setCurrentPrice(shopKey, item.key(), "buy",  buy);
        store.setCurrentPrice(shopKey, item.key(), "sell", sell);
        store.save();
    }

    // === 추가: PricingEngine.java 클래스 내부 ===
    public void noteBuy(String shopKey, ShopConfig.ShopItem item, int qty, int unitPrice) {
        // TODO: 거래 집계 로직이 있다면 연결하세요.
        // 예: recordTrade(shopKey, item.key(), +qty, unitPrice);
    }

    public void noteSell(String shopKey, ShopConfig.ShopItem item, int qty, int unitPrice) {
        // TODO: 거래 집계 로직이 있다면 연결하세요.
        // 예: recordTrade(shopKey, item.key(), -qty, unitPrice);
    }


    @Override
    public void run() {
        long now = System.currentTimeMillis();

        for (Map.Entry<String, ShopConfig.Shop> entry : cfg.allShops().entrySet()) {
            String shopKey = entry.getKey();
            ShopConfig.Shop shop = entry.getValue();

            if (!dynEnabled(shop)) {
                if (loggedDynDisabled.add(shopKey)) {
                    plugin.getLogger().info("[Pricing] dynamicPricing disabled for shop=" + shopKey);
                }
                Map<String, Agg> m = buckets.get(shopKey);
                if (m != null) m.clear();
                continue;
            }

            int winSec = windowSeconds(shop, shopKey);
            long windowMillis = winSec * 1000L;

            if (now - lastFlushMillis < windowMillis) continue;

            Map<String, Agg> aggMap = buckets.get(shopKey);
            if (aggMap == null || aggMap.isEmpty()) {
                plugin.getLogger().info("[Pricing] window ended (" + winSec + "s) for shop=" + shopKey + ", no trades");
                lastFlushMillis = now;
                continue;
            }

            double e = safeElasticity(shop);
            int floorPct = Math.max(0, shop.dynamic.floor);
            int ceilPct  = Math.max(0, shop.dynamic.ceiling);

            plugin.getLogger().info("[Pricing] window ended (" + winSec + "s) for shop=" + shopKey);

            for (ShopConfig.ShopItem item : shop.items) {
                Agg a = aggMap.get(item.key());
                if (a == null || a.isEmpty()) continue;

                int net = a.buys - a.sells;
                if (net == 0) { a.reset(); continue; }

                double[] cur = currentPrices(shopKey, shop, item);
                double buy  = cur[0];
                double sell = cur[1];

                // 단계 크기: 기본가 * 탄력도 (최소 1원)
                double step = Math.max(1.0, Math.max(1.0, item.baseBuyPrice) * e);

                // 윈도우당 최대 10스텝 캡
                if (net > 10) net = 10;
                if (net < -10) net = -10;

                double nb = buy  + step * net;
                double ns = sell + (step * 0.5) * net;

                double loBuy   = item.baseBuyPrice  * (1 - floorPct / 100.0);
                double hiBuy   = item.baseBuyPrice  * (1 + ceilPct  / 100.0);
                double loSell  = item.baseSellPrice * (1 - floorPct / 100.0);
                double hiSell  = item.baseSellPrice * (1 + ceilPct  / 100.0);

                nb = round(clamp(nb, loBuy, hiBuy));
                ns = round(clamp(ns, loSell, hiSell));

                nb = Math.max(1.0, nb);
                ns = Math.max(1.0, Math.min(nb, ns));

                // 로그
                plugin.getLogger().info(String.format(
                        "[Pricing] %s | buys=%d, sells=%d, net=%d | buy %d→%d, sell %d→%d",
                        item.key(), a.buys, a.sells, net, (int)buy, (int)nb, (int)sell, (int)ns
                ));

                store.setCurrentPrice(shopKey, item.key(), "buy",  nb);
                store.setCurrentPrice(shopKey, item.key(), "sell", ns);
                a.reset();
            }

            store.save();
            lastFlushMillis = now;
        }
    }
}
