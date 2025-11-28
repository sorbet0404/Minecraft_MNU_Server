// 안되면 지울것.
package org.mnu.shoplite;

import java.util.ArrayList;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class ShopLitePlugin extends JavaPlugin {
    private static ShopLitePlugin instance;
    private Economy economy;
    private ShopConfig shopConfig;
    private ShopDataStore dataStore;
    private StatsService stats;
    private PricingEngine pricing;
    private ShopGUI shopGUI;
    private ShopEditorGUI shopEditor;
    private NpcLinkService npcLink;
    private VillagerShopListener villagerListener;
    private int pricingTaskId = -1;

    public void onEnable() {
        instance = this;
        if (!this.hookVault()) {
            this.getLogger().severe("Vault 연동 실패! Vault + 경제 플러그인이 필요합니다.");
            this.getServer().getPluginManager().disablePlugin(this);
        } else {
            this.saveDefaultConfig();
            this.shopConfig = new ShopConfig(this);
            this.dataStore = new ShopDataStore(this);
            this.stats = new StatsService(this, this.dataStore);
            this.pricing = new PricingEngine(this, this.shopConfig, this.dataStore);
            this.shopGUI = new ShopGUI(this, this.shopConfig, this.economy, this.pricing, this.stats);
            this.shopEditor = new ShopEditorGUI(this, this.shopConfig, (PricingEngine)null);
            this.npcLink = new NpcLinkService();
            this.villagerListener = new VillagerShopListener(this, this.shopGUI, this.shopConfig, this.dataStore, this.npcLink);
            Bukkit.getPluginManager().registerEvents(this.shopGUI, this);
            Bukkit.getPluginManager().registerEvents(this.shopEditor, this);
            Bukkit.getPluginManager().registerEvents(this.villagerListener, this);
            PluginCommand shopCmd = this.getCommand("shop");
            if (shopCmd != null) {
                shopCmd.setExecutor(new ShopCommand(this, this.shopGUI, this.shopConfig, this.npcLink, this.shopEditor));
            } else {
                this.getLogger().warning("plugin.yml 의 /shop 명령이 등록되지 않았습니다.");
            }

            this.ensureShopInConfig("default", "서버 상점");
            this.pricingTaskId = Bukkit.getScheduler().runTaskTimer(this, this.pricing, 20L, 20L).getTaskId();
            this.getLogger().info("ShopLite 활성화 완료.");
        }
    }

    public void onDisable() {
        if (this.dataStore != null) {
            this.dataStore.save();
        }

        HandlerList.unregisterAll(this);
        if (this.pricingTaskId != -1) {
            Bukkit.getScheduler().cancelTask(this.pricingTaskId);
            this.pricingTaskId = -1;
        }

    }

    public ShopConfig getShopConfig() {
        return this.shopConfig;
    }

    private boolean hookVault() {
        if (this.getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        } else {
            RegisteredServiceProvider<Economy> rsp = this.getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp == null) {
                return false;
            } else {
                this.economy = (Economy)rsp.getProvider();
                return this.economy != null;
            }
        }
    }

    public static ShopLitePlugin get() {
        return instance;
    }

    public Economy getEconomy() {
        return this.economy;
    }

    public ShopDataStore getDataStore() {
        return this.dataStore;
    }

    public void ensureShopInConfig(String key, String title) {
        String base = "shops." + key;
        if (this.getConfig().getConfigurationSection(base) == null) {
            this.getConfig().set(base + ".title", "§a" + title);
            this.getConfig().set(base + ".size", 54);
            this.getConfig().set(base + ".permission", "");
            this.getConfig().set(base + ".dynamicPricing.enabled", true);
            this.getConfig().set(base + ".dynamicPricing.elasticity", 0.01);
            this.getConfig().set(base + ".dynamicPricing.floor", 10);
            this.getConfig().set(base + ".dynamicPricing.ceiling", 10);
            this.getConfig().set(base + ".items", new ArrayList());
            this.saveConfig();
            this.reloadShops();
        }
    }

    public void reloadShops() {
        this.reloadConfig();
        this.shopConfig = new ShopConfig(this);
        if (this.shopGUI != null) {
            HandlerList.unregisterAll(this.shopGUI);
        }

        this.shopGUI = new ShopGUI(this, this.shopConfig, this.economy, this.pricing, this.stats);
        Bukkit.getPluginManager().registerEvents(this.shopGUI, this);
        if (this.shopEditor != null) {
            HandlerList.unregisterAll(this.shopEditor);
        }

        this.shopEditor = new ShopEditorGUI(this, this.shopConfig, (PricingEngine)null);
        Bukkit.getPluginManager().registerEvents(this.shopEditor, this);
        if (this.villagerListener != null) {
            HandlerList.unregisterAll(this.villagerListener);
        }

        this.villagerListener = new VillagerShopListener(this, this.shopGUI, this.shopConfig, this.dataStore, this.npcLink);
        Bukkit.getPluginManager().registerEvents(this.villagerListener, this);
        PluginCommand cmd = this.getCommand("shop");
        if (cmd != null) {
            cmd.setExecutor(new ShopCommand(this, this.shopGUI, this.shopConfig, this.npcLink, this.shopEditor));
        }

        this.getLogger().info("ShopLite 구성/GUI를 다시 불러왔습니다.");
    }
}
