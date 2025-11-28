package org.mnu.shoplite;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * 간단 통계 서비스:
 * - 구매 1건마다 bought++
 * - 판매 1건마다 sold++
 * 저장은 ShopDataStore(data.yml)에 누적
 */
public class StatsService {
    private final JavaPlugin plugin;
    private final ShopDataStore store;

    public StatsService(JavaPlugin plugin, ShopDataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public void recordBuy(String shopKey, String itemKey) {
        store.addIntStat(shopKey, itemKey, "bought", 1);
    }

    public void recordSell(String shopKey, String itemKey) {
        store.addIntStat(shopKey, itemKey, "sold", 1);
    }
}
