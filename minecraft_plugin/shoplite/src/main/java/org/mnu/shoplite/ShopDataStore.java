package org.mnu.shoplite;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** data.yml 관리 (현재가/통계/NPC링크 등) */
public class ShopDataStore {
    private final ShopLitePlugin plugin;
    private final File file;
    private final FileConfiguration data;

    public ShopDataStore(ShopLitePlugin plugin) {
        this.plugin = plugin;
        File dir = new File(plugin.getDataFolder(), "");
        if (!dir.exists()) dir.mkdirs();
        this.file = new File(dir, "data.yml");
        this.data = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
    }

    public synchronized void save() {
        try { data.save(file); } catch (IOException e) {
            plugin.getLogger().warning("data.yml 저장 실패: " + e.getMessage());
        }
    }

    // ===== 가격/통계 =====
    private String pathPrice(String shopKey, String itemKey, String priceType) {
        return "shops."+shopKey+".items."+itemKey+"."+priceType; // buy/sell
    }
    private String pathStats(String shopKey, String itemKey, String field) {
        return "shops."+shopKey+".stats."+itemKey+"."+field; // bought/sold
    }

    public double getCurrentPrice(String shopKey, String itemKey, String priceType, double fallback) {
        return data.getDouble(pathPrice(shopKey, itemKey, priceType), fallback);
    }
    public void setCurrentPrice(String shopKey, String itemKey, String priceType, double value) {
        data.set(pathPrice(shopKey, itemKey, priceType), value);
    }

    /** 편집/삭제 시 현재가 캐시 제거 */
    public void resetCurrentPrice(String shopKey, String itemKey) {
        data.set(pathPrice(shopKey, itemKey, "buy"), null);
        data.set(pathPrice(shopKey, itemKey, "sell"), null);
        save();
    }

    public int getIntStat(String shopKey, String itemKey, String field) {
        return data.getInt(pathStats(shopKey, itemKey, field), 0);
    }
    public void addIntStat(String shopKey, String itemKey, String field, int delta) {
        int cur = getIntStat(shopKey, itemKey, field);
        data.set(pathStats(shopKey, itemKey, field), cur + delta);
    }

    // ===== NPC 바인딩 (프로젝트 기존 로직 보존용) =====
    private String npcBase(String npcId) { return "npcs."+npcId; }

    public synchronized void bindNpc(String npcId, String shopKey) {
        data.set(npcBase(npcId)+".shopKey", shopKey);
        save();
    }
    public synchronized void unbindNpc(String npcId) {
        data.set(npcBase(npcId), null);
        save();
    }

    // === 추가: ShopDataStore.java 클래스 내부 ===
    public void addBuy(String shopKey, String itemKey, int qty) {
        // TODO: 5분(또는 30초) 집계를 한다면 여기서 누적하세요.
        // 기존에 사용중인 통계 구조/맵이 있다면 그쪽에 합산하면 됩니다.
    }

    public void addSell(String shopKey, String itemKey, int qty) {
        // TODO: 위와 동일. 판매 누적.
    }


    public synchronized String getNpcShop(String npcId) {
        return data.getString(npcBase(npcId)+".shopKey", null);
    }
    public synchronized String getNpcTitle(String npcId) {
        return data.getString(npcBase(npcId)+".title", null);
    }
    public synchronized void setNpcTitle(String npcId, String title) {
        data.set(npcBase(npcId)+".title", title);
        save();
    }
    public synchronized boolean isTitleUsed(String title) {
        ConfigurationSection sec = data.getConfigurationSection("npcs");
        if (sec == null) return false;
        for (String id : sec.getKeys(false)) {
            String t = data.getString(npcBase(id)+".title", null);
            if (t != null && t.equalsIgnoreCase(title)) return true;
        }
        return false;
    }
    public synchronized void clearAllNpcBindings() {
        data.set("npcs", null);
        save();
    }
    public synchronized Set<String> getAllNpcIds() {
        ConfigurationSection sec = data.getConfigurationSection("npcs");
        if (sec == null) return Collections.emptySet();
        return new HashSet<>(sec.getKeys(false));
    }
}
