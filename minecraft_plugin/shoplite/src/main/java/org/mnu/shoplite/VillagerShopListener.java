package org.mnu.shoplite;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public class VillagerShopListener implements Listener {

    private final ShopLitePlugin plugin;
    private final ShopGUI gui;
    private final ShopConfig shopConfig;
    private final ShopDataStore dataStore; // 참조만 유지
    private final NpcLinkService npc;

    private final NamespacedKey KEY_SHOP  = new NamespacedKey(ShopLitePlugin.get(), "shop_key");
    private final NamespacedKey KEY_TITLE = new NamespacedKey(ShopLitePlugin.get(), "shop_title");

    private static final String NO_COLLIDE_TEAM = "shoplite_nopush";

    public VillagerShopListener(ShopLitePlugin plugin, ShopGUI gui, ShopConfig shopConfig,
                                ShopDataStore dataStore, NpcLinkService npc) {
        this.plugin = plugin;
        this.gui = gui;
        this.shopConfig = shopConfig;
        this.dataStore = dataStore;
        this.npc = npc;
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getRightClicked().getType() != EntityType.VILLAGER) return;
        Player p = e.getPlayer();
        Villager v = (Villager) e.getRightClicked();

        if (handleSelectOrUnselect(p, v)) {
            e.setCancelled(true);
            return;
        }

        if (isBound(v)) {
            String shopKey = getBoundKey(v);
            String title   = getBoundTitle(v);
            if (shopKey != null) {
                gui.openWithTitle(p, shopKey, title != null ? title : null);
                e.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onLeftClick(EntityDamageByEntityEvent e) {
        if (e.getEntityType() != EntityType.VILLAGER) return;
        if (!(e.getDamager() instanceof Player p)) return;
        Villager v = (Villager) e.getEntity();

        if (handleSelectOrUnselect(p, v)) {
            e.setCancelled(true);
        }
    }

    private boolean handleSelectOrUnselect(Player p, Villager v) {
        if (npc.hasPending(p.getUniqueId())) {
            NpcLinkService.Pending pend = npc.consumePending(p.getUniqueId());
            String key   = pend.shopKey;
            String title = pend.displayName != null ? pend.displayName : getTitleForKey(key);
            if (title == null) title = key;

            bindVillager(v, key, title);
            p.sendMessage(ChatColor.GREEN + "바인딩 완료: " + ChatColor.YELLOW + title);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1.2f);
            return true;
        }

        if (npc.hasUnselectPending(p.getUniqueId())) {
            npc.consumeUnselect(p.getUniqueId());
            if (isBound(v)) {
                unbindVillager(v);
                p.sendMessage(ChatColor.RED + "바인딩 해제됨.");
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
            } else {
                p.sendMessage(ChatColor.GRAY + "이 주민은 상점으로 바인딩되어 있지 않습니다.");
            }
            return true;
        }
        return false;
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntityType() != EntityType.VILLAGER) return;
        Villager v = (Villager) e.getEntity();
        if (isBound(v)) {
            e.setCancelled(true); // 모든 피해/넉백 대부분 차단
        }
    }

    private boolean isBound(Villager v) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        return pdc.has(KEY_SHOP, PersistentDataType.STRING);
    }
    private String getBoundKey(Villager v) {
        return v.getPersistentDataContainer().get(KEY_SHOP, PersistentDataType.STRING);
    }
    private String getBoundTitle(Villager v) {
        return v.getPersistentDataContainer().get(KEY_TITLE, PersistentDataType.STRING);
    }

    private void bindVillager(Villager v, String shopKey, String title) {
        v.getPersistentDataContainer().set(KEY_SHOP,  PersistentDataType.STRING, shopKey);
        v.getPersistentDataContainer().set(KEY_TITLE, PersistentDataType.STRING, title);

        v.setCustomName(ChatColor.GREEN + title);
        v.setCustomNameVisible(true);

        try { v.setInvulnerable(true); } catch (Throwable ignored) {}
        try { v.setGravity(false); } catch (Throwable ignored) {}
        try { v.setAI(false); } catch (Throwable ignored) {}
        try { v.setCollidable(false); } catch (Throwable ignored) {}
        try { v.setRemoveWhenFarAway(false); } catch (Throwable ignored) {}

        applyNoCollisionTeam(v);
    }

    private void unbindVillager(Villager v) {
        v.getPersistentDataContainer().remove(KEY_SHOP);
        v.getPersistentDataContainer().remove(KEY_TITLE);

        v.setCustomName(null);
        v.setCustomNameVisible(false);

        try { v.setInvulnerable(false); } catch (Throwable ignored) {}
        try { v.setGravity(true); } catch (Throwable ignored) {}
        try { v.setAI(true); } catch (Throwable ignored) {}
        try { v.setCollidable(true); } catch (Throwable ignored) {}

        removeFromNoCollisionTeam(v);
    }

    private String getTitleForKey(String key) {
        ShopConfig.Shop s = shopConfig.getShop(key);
        if (s != null) return ChatColor.stripColor(s.title);
        String path = "shops."+key+".title";
        return plugin.getConfig().getString(path);
    }

    public static int unbindAllInAllWorlds(ShopLitePlugin plugin) {
        NamespacedKey KEY_SHOP  = new NamespacedKey(ShopLitePlugin.get(), "shop_key");
        NamespacedKey KEY_TITLE = new NamespacedKey(ShopLitePlugin.get(), "shop_title");
        int count = 0;
        for (var world : plugin.getServer().getWorlds()) {
            for (var v : world.getEntitiesByClass(Villager.class)) {
                if (v.getPersistentDataContainer().has(KEY_SHOP, PersistentDataType.STRING)) {
                    v.getPersistentDataContainer().remove(KEY_SHOP);
                    v.getPersistentDataContainer().remove(KEY_TITLE);
                    v.setCustomName(null);
                    v.setCustomNameVisible(false);
                    try { v.setInvulnerable(false); } catch (Throwable ignored) {}
                    try { v.setGravity(true); } catch (Throwable ignored) {}
                    try { v.setAI(true); } catch (Throwable ignored) {}
                    try { v.setCollidable(true); } catch (Throwable ignored) {}
                    removeFromNoCollisionTeamStatic(v);
                    count++;
                }
            }
        }
        return count;
    }

    /* === 충돌 금지 팀 유틸 === */

    private void applyNoCollisionTeam(Villager v) {
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
            Team team = sb.getTeam(NO_COLLIDE_TEAM);
            if (team == null) {
                team = sb.registerNewTeam(NO_COLLIDE_TEAM);
            }
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            String entry = v.getUniqueId().toString();
            if (!team.hasEntry(entry)) team.addEntry(entry);
        } catch (Throwable ignored) { /* 구버전 호환 */ }
    }

    private void removeFromNoCollisionTeam(Villager v) {
        removeFromNoCollisionTeamStatic(v);
    }
    private static void removeFromNoCollisionTeamStatic(Villager v) {
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
            Team team = sb.getTeam(NO_COLLIDE_TEAM);
            if (team != null) {
                team.removeEntry(v.getUniqueId().toString());
            }
        } catch (Throwable ignored) { /* 구버전 호환 */ }
    }
}
