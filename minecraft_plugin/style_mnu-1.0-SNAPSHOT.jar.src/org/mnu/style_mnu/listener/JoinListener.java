/*     */ package org.mnu.style_mnu.listener;
/*     */ 
/*     */ import java.time.LocalDateTime;
/*     */ import java.time.LocalTime;
/*     */ import java.time.Month;
/*     */ import org.bukkit.NamespacedKey;
/*     */ import org.bukkit.advancement.AdvancementProgress;
/*     */ import org.bukkit.entity.Player;
/*     */ import org.bukkit.event.EventHandler;
/*     */ import org.bukkit.event.Listener;
/*     */ import org.bukkit.event.player.PlayerChangedWorldEvent;
/*     */ import org.bukkit.event.player.PlayerJoinEvent;
/*     */ import org.bukkit.event.player.PlayerQuitEvent;
/*     */ import org.bukkit.plugin.Plugin;
/*     */ import org.mnu.style_mnu.Style_mnu;
/*     */ import org.mnu.style_mnu.manager.TitleManager;
/*     */ 
/*     */ public class JoinListener
/*     */   implements Listener {
/*     */   private final Style_mnu plugin;
/*     */   private final TitleManager titleManager;
/*     */   
/*     */   public JoinListener(Style_mnu plugin, TitleManager titleManager) {
/*  24 */     this.plugin = plugin;
/*  25 */     this.titleManager = titleManager;
/*     */   }
/*     */ 
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onPlayerJoin(PlayerJoinEvent event) {
/*  33 */     Player player = event.getPlayer();
/*     */ 
/*     */     
/*  36 */     this.plugin.getServer().getScheduler().runTaskLater((Plugin)this.plugin, () -> { this.titleManager.cleanupOrphanedStands(player); this.titleManager.applyTitleOnLoad(player); checkCompletedAdvancements(player); }20L);
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */     
/*  48 */     checkTimeBasedTitles(player);
/*     */   }
/*     */ 
/*     */ 
/*     */   
/*     */   private void checkTimeBasedTitles(Player player) {
/*  54 */     LocalDateTime now = LocalDateTime.now();
/*  55 */     int hour = now.getHour();
/*     */ 
/*     */     
/*  58 */     if (hour >= 0 && hour < 4) {
/*  59 */       this.plugin.getLogger().info("[디버그][새벽의 전사] " + player.getName() + "님이 새벽 시간에 접속했습니다.");
/*  60 */       this.titleManager.awardTitle(player, "새벽의전사");
/*     */     } 
/*     */     
/*  63 */     if (now.getMonth() == Month.JANUARY && now.getDayOfMonth() == 12) {
/*  64 */       LocalTime currentTime = now.toLocalTime();
/*  65 */       LocalTime targetTime = LocalTime.of(3, 58);
/*  66 */       LocalTime startTime = targetTime.minusMinutes(30L);
/*  67 */       LocalTime endTime = targetTime.plusMinutes(30L);
/*     */ 
/*     */       
/*  70 */       if (!currentTime.isBefore(startTime) && !currentTime.isAfter(endTime)) {
/*  71 */         this.plugin.getLogger().info("[디버그][뾰로롱] " + player.getName() + "님이 특별한 시간에 접속했습니다.");
/*  72 */         this.titleManager.awardTitle(player, "뾰로롱");
/*     */       } 
/*     */     } 
/*     */   }
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */   
/*     */   private void checkCompletedAdvancements(Player player) {
/*  82 */     AdvancementProgress progress = player.getAdvancementProgress(this.plugin.getServer().getAdvancement(NamespacedKey.minecraft("story/enter_the_nether")));
/*     */     
/*  84 */     if (progress.isDone()) {
/*  85 */       this.plugin.getLogger().info("[디버그][네더탐험가] " + player.getName() + "님은 이미 '더 깊은 곳으로' 과제를 달성했습니다.");
/*  86 */       this.titleManager.awardTitle(player, "네더탐험가");
/*     */     } 
/*     */   }
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onPlayerQuit(PlayerQuitEvent event) {
/*  98 */     this.titleManager.removeArmorStand(event.getPlayer());
/*  99 */     this.plugin.getDataManager().unloadPlayerData(event.getPlayer().getUniqueId());
/*     */   }
/*     */ 
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onWorldChange(PlayerChangedWorldEvent event) {
/* 107 */     Player player = event.getPlayer();
/*     */     
/* 109 */     this.plugin.getServer().getScheduler().runTaskLater((Plugin)this.plugin, () -> this.titleManager.updateArmorStand(player), 5L);
/*     */   }
/*     */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\listener\JoinListener.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */