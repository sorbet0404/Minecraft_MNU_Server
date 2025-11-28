/*    */ package org.mnu.style_mnu.listener;
/*    */ 
/*    */ import java.time.LocalTime;
/*    */ import java.util.Map;
/*    */ import org.bukkit.entity.Player;
/*    */ import org.bukkit.event.EventHandler;
/*    */ import org.bukkit.event.Listener;
/*    */ import org.bukkit.event.player.AsyncPlayerChatEvent;
/*    */ import org.mnu.style_mnu.Style_mnu;
/*    */ import org.mnu.style_mnu.data.PlayerData;
/*    */ import org.mnu.style_mnu.manager.TitleManager;
/*    */ 
/*    */ public class ChatListener implements Listener {
/*    */   private final Style_mnu plugin;
/*    */   private final TitleManager titleManager;
/*    */   private static final String REDS_RIVAL_WORD = "...";
/*    */   
/*    */   public ChatListener(Style_mnu plugin, TitleManager titleManager) {
/* 19 */     this.plugin = plugin;
/* 20 */     this.titleManager = titleManager;
/*    */   }
/*    */   
/*    */   @EventHandler
/*    */   public void onPlayerChat(AsyncPlayerChatEvent event) {
/* 25 */     Player player = event.getPlayer();
/* 26 */     PlayerData playerData = this.titleManager.getPlayerData(player.getUniqueId());
/*    */ 
/*    */     
/* 29 */     String currentTitleKey = playerData.getCurrentTitle();
/* 30 */     if (currentTitleKey != null && this.titleManager.getAvailableTitles().containsKey(currentTitleKey)) {
/* 31 */       String title = "§l" + TitleManager.translateColorCodes(((Map)this.titleManager.getAvailableTitles().get(currentTitleKey)).get("title").toString());
/* 32 */       String format = title + " §r" + title;
/* 33 */       event.setFormat(format);
/*    */     } 
/*    */     
/* 36 */     checkChatBasedTitles(player, playerData, event.getMessage());
/*    */   }
/*    */ 
/*    */   
/*    */   private void checkChatBasedTitles(Player player, PlayerData playerData, String message) {
/* 41 */     playerData.incrementChatCount();
/* 42 */     player.getServer().getLogger().info("[디버그][종달새] " + player.getName() + " 채팅 횟수: " + playerData.getChatCount());
/* 43 */     if (playerData.getChatCount() >= 300) {
/* 44 */       this.titleManager.awardTitle(player, "종달새");
/*    */     }
/*    */ 
/*    */     
/* 48 */     if (message.equals("...")) {
/* 49 */       playerData.setConsecutiveChatCount(playerData.getConsecutiveChatCount() + 1);
/*    */     } else {
/* 51 */       playerData.setConsecutiveChatCount(0);
/*    */     } 
/* 53 */     player.getServer().getLogger().info("[디버그][레드의 라이벌] " + player.getName() + " 연속 채팅 횟수: " + playerData.getConsecutiveChatCount());
/* 54 */     if (playerData.getConsecutiveChatCount() >= 6) {
/* 55 */       this.titleManager.awardTitle(player, "레드의라이벌");
/*    */     }
/*    */     
/* 58 */     LocalTime now = LocalTime.now();
/* 59 */     LocalTime targetTime = LocalTime.of(15, 14);
/* 60 */     LocalTime startTime = targetTime.minusMinutes(15L);
/* 61 */     LocalTime endTime = targetTime.plusMinutes(15L);
/*    */ 
/*    */     
/* 64 */     if (!now.isBefore(startTime) && !now.isAfter(endTime) && 
/* 65 */       message.equals("3.14")) {
/* 66 */       this.plugin.getLogger().info("[디버그][파이러버] " + player.getName() + "님이 정확한 시간에 '3.14'를 입력했습니다.");
/* 67 */       this.titleManager.awardTitle(player, "파이러버");
/*    */     } 
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\listener\ChatListener.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */