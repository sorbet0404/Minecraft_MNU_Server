/*    */ package org.mnu.style_mnu.tasks;
/*    */ 
/*    */ import org.bukkit.Bukkit;
/*    */ import org.bukkit.Material;
/*    */ import org.bukkit.Statistic;
/*    */ import org.bukkit.entity.Player;
/*    */ import org.bukkit.inventory.ItemStack;
/*    */ import org.bukkit.inventory.PlayerInventory;
/*    */ import org.bukkit.scheduler.BukkitRunnable;
/*    */ import org.mnu.style_mnu.Style_mnu;
/*    */ import org.mnu.style_mnu.manager.TitleManager;
/*    */ 
/*    */ public class PeriodicTask
/*    */   extends BukkitRunnable {
/*    */   private final Style_mnu plugin;
/*    */   private final TitleManager titleManager;
/*    */   
/*    */   public PeriodicTask(Style_mnu plugin, TitleManager titleManager) {
/* 19 */     this.plugin = plugin;
/* 20 */     this.titleManager = titleManager;
/*    */   }
/*    */ 
/*    */ 
/*    */   
/*    */   public void run() {
/* 26 */     for (Player player : Bukkit.getOnlinePlayers()) {
/* 27 */       checkInventoryTitles(player);
/* 28 */       checkStatisticTitles(player);
/*    */     } 
/*    */   }
/*    */ 
/*    */ 
/*    */ 
/*    */   
/*    */   private void checkInventoryTitles(Player player) {
/* 36 */     PlayerInventory inventory = player.getInventory();
/*    */ 
/*    */     
/* 39 */     int mushroomCount = 0;
/*    */     
/* 41 */     for (ItemStack item : inventory.getContents()) {
/* 42 */       if (item != null && (item.getType() == Material.RED_MUSHROOM || item.getType() == Material.BROWN_MUSHROOM)) {
/* 43 */         mushroomCount += item.getAmount();
/*    */       }
/*    */     } 
/*    */     
/* 47 */     this.plugin.getLogger().info("[디버그][메짱] " + player.getName() + " 버섯 개수: " + mushroomCount);
/* 48 */     if (mushroomCount >= 30) {
/* 49 */       this.titleManager.awardTitle(player, "메짱");
/*    */     }
/*    */ 
/*    */ 
/*    */     
/* 54 */     boolean hasLava = inventory.contains(Material.LAVA_BUCKET);
/* 55 */     boolean hasGunpowder = inventory.contains(Material.GUNPOWDER);
/* 56 */     boolean hasTnt = inventory.contains(Material.TNT);
/* 57 */     boolean hasFlintAndSteel = inventory.contains(Material.FLINT_AND_STEEL);
/*    */ 
/*    */     
/* 60 */     this.plugin.getLogger().info("[디버그][클리너] " + player.getName() + " 아이템 소지 - 용암:" + hasLava + ", 화약:" + hasGunpowder + ", TNT:" + hasTnt + ", 부싯돌:" + hasFlintAndSteel);
/*    */ 
/*    */     
/* 63 */     if (hasLava && hasGunpowder && hasTnt && hasFlintAndSteel) {
/* 64 */       this.titleManager.awardTitle(player, "클리너");
/*    */     }
/*    */   }
/*    */   
/*    */   private void checkStatisticTitles(Player player) {
/* 69 */     long totalDistance = player.getStatistic(Statistic.WALK_ONE_CM) + player.getStatistic(Statistic.SPRINT_ONE_CM);
/* 70 */     this.plugin.getLogger().info("[디버그][마라토너] " + player.getName() + " 총 이동 거리: " + totalDistance);
/* 71 */     if (totalDistance >= 1500000L)
/* 72 */       this.titleManager.awardTitle(player, "마라토너"); 
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\tasks\PeriodicTask.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */