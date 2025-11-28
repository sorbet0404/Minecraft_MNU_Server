package org.mnu.shoplite;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

/**
 * Shop 설정 로더
 * - currencySuffix ("원" 등)
 * - shops:
 *   - title, size, permission, dynamicPricing
 *   - items: slot, material, amount, baseBuyPrice, baseSellPrice, permission, name, lore
 *            allowBulkBuy, allowBulkSell
 */
public class ShopConfig {

    /* ===================== Model ===================== */

    public static final class CurrencyFormat {
        public final String currencySuffix;

        public CurrencyFormat(FileConfiguration root) {
            this.currencySuffix = ChatColor.translateAlternateColorCodes('&',
                    root.getString("currencySuffix", "원"));
        }
    }

    public static final class DynamicCfg {
        public final boolean enabled;
        public final double elasticity;
        public final int floor;
        public final int ceiling;
        public final int windowSeconds;

        /** 프로젝트 전체에서 동일하게 호출하도록 시그니처를 고정합니다. */
        public DynamicCfg(ConfigurationSection root, String shopKey) {
            String base = "shops." + shopKey + ".dynamicPricing";
            this.enabled       = root.getBoolean(base + ".enabled", false);
            this.elasticity    = root.getDouble (base + ".elasticity", 0.01);
            this.floor         = root.getInt    (base + ".floor", 10);
            this.ceiling       = root.getInt    (base + ".ceiling", 10);
            this.windowSeconds = Math.max(15, root.getInt(base + ".windowSeconds", 300)); // 기본 5분
        }
    }

    public static final class ShopItem {
        public final int slot;
        public final Material material;
        public final int amount;
        public final double baseBuyPrice;
        public final double baseSellPrice;
        public int page = 0;
        public final String permission;
        public final String name;
        public final List<String> lore;
        public final boolean allowBulkBuy;
        public final boolean allowBulkSell;

        public ShopItem(int slot,
                        Material material,
                        int amount,
                        double baseBuyPrice,
                        double baseSellPrice,
                        String permission,
                        String name,
                        List<String> lore,
                        boolean allowBulkBuy,
                        boolean allowBulkSell) {
            this.slot = slot;
            this.material = material;
            this.amount = amount;
            this.baseBuyPrice = baseBuyPrice;
            this.baseSellPrice = baseSellPrice;
            this.permission = permission == null ? "" : permission;
            this.name = name;
            this.lore = lore == null ? Collections.emptyList() : Collections.unmodifiableList(lore);
            this.allowBulkBuy = allowBulkBuy;
            this.allowBulkSell = allowBulkSell;
        }

        /** 가격/통계 저장용 키. 기본적으로 머티리얼 이름 사용. */
        public String key() {
            return material.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Shop {
        public final String key;
        public final String title;
        public final int size;
        public final String permission;
        public final DynamicCfg dynamic;
        public final List<ShopItem> items;

        public Shop(String key, String title, int size, String permission, DynamicCfg dynamic, List<ShopItem> items) {
            this.key = key;
            this.title = title;
            this.size = size;
            this.permission = permission == null ? "" : permission;
            this.dynamic = dynamic;
            this.items = Collections.unmodifiableList(items);
        }
    }

    /* ===================== Fields ===================== */

    private final ShopLitePlugin plugin;
    private final FileConfiguration cfg;
    private final CurrencyFormat fmt;
    private final Map<String, Shop> shops = new LinkedHashMap<>();

    public ShopConfig(ShopLitePlugin plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getConfig();
        this.fmt = new CurrencyFormat(cfg);
        load();
    }

    public CurrencyFormat fmt() { return fmt; }

    /* ===================== Load ===================== */

    private static String colorize(String s) {
        return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s);
    }

    private void load() {
        shops.clear();

        ConfigurationSection rootShops = cfg.getConfigurationSection("shops");
        if (rootShops == null) return;

        for (String shopKey : rootShops.getKeys(false)) {
            ConfigurationSection s = rootShops.getConfigurationSection(shopKey);
            if (s == null) continue;

            String title = colorize(s.getString("title", "&aShop"));
            int size = Math.max(9, s.getInt("size", 54));
            size = ((size + 8) / 9) * 9; // 9의 배수 보정
            String perm = s.getString("permission", "");

            // 동적 가격 파싱
            DynamicCfg dyn = new DynamicCfg(cfg, shopKey);

            List<ShopItem> list = new ArrayList<>();
            List<Map<?, ?>> rawList = s.getMapList("items");
            if (rawList != null) {
                for (Map<?, ?> raw : rawList) {
                    int slot = asInt(raw.get("slot"), -1);

                    // ★ getOrDefault 대신 null 체크로 안전 처리
                    Object matObj = raw.get("material");
                    String matName = (matObj != null) ? String.valueOf(matObj) : "STONE";
                    Material m = Material.matchMaterial(matName);
                    if (m == null) m = Material.STONE;

                    int amount = Math.max(1, asInt(raw.get("amount"), 1));
                    double baseBuy = Math.max(1, asDouble(raw.get("baseBuyPrice"), 1.0));
                    double baseSell = Math.max(1, asDouble(raw.get("baseSellPrice"), 1.0));
                    String iperm = asString(raw.get("permission"), "");
                    String name = (String) raw.get("name");

                    // ★ lore도 캡처 문제 회피: 타입 체크 후 수동 변환
                    List<String> lore = Collections.emptyList();
                    Object loreObj = raw.get("lore");
                    if (loreObj instanceof List<?>) {
                        List<?> anyList = (List<?>) loreObj;
                        List<String> tmp = new ArrayList<>(anyList.size());
                        for (Object o : anyList) tmp.add(String.valueOf(o));
                        lore = tmp;
                    }

                    boolean allowBulkBuy  = asBoolean(raw.get("allowBulkBuy"), true);
                    boolean allowBulkSell = asBoolean(raw.get("allowBulkSell"), true);

                    // ★ page 로드 (없으면 0)
                    int page = Math.max(0, asInt(raw.get("page"), 0));

                    // 생성 후 page 설정
                    ShopItem item = new ShopItem(
                            slot, m, amount, baseBuy, Math.min(baseBuy, baseSell),
                            iperm, name, lore, allowBulkBuy, allowBulkSell
                    );
                    item.page = page; // ★ 여기서 page 주입

                    list.add(item);
                }
            }

            shops.put(shopKey, new Shop(shopKey, title, size, perm, dyn, list));
        }
    }

    /* ===================== API ===================== */

    public Shop getShop(String key) {
        return shops.get(key);
    }

    /** PricingEngine 등에서 순회할 때 사용 */
    public Map<String, Shop> allShops() {
        return Collections.unmodifiableMap(shops);
    }

    /* ===================== Utils ===================== */

    private static int asInt(Object o, int def) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) try { return Integer.parseInt((String) o); } catch (Exception ignored) {}
        return def;
    }

    private static double asDouble(Object o, double def) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        if (o instanceof String) try { return Double.parseDouble((String) o); } catch (Exception ignored) {}
        return def;
    }

    private static String asString(Object o, String def) {
        return (o == null) ? def : String.valueOf(o);
    }

    private static boolean asBoolean(Object o, boolean def) {
        if (o instanceof Boolean) return (Boolean) o;
        if (o instanceof String) return Boolean.parseBoolean((String) o);
        return def;
    }
}
