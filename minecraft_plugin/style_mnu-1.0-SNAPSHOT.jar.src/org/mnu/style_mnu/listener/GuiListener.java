/*    */ package org.mnu.style_mnu.listener;
/*    */ 
/*    */ import java.util.List;
/*    */ import java.util.Map;
/*    */ import org.bukkit.Material;
/*    */ import org.bukkit.entity.Player;
/*    */ import org.bukkit.event.EventHandler;
/*    */ import org.bukkit.event.Listener;
/*    */ import org.bukkit.event.inventory.InventoryClickEvent;
/*    */ import org.bukkit.inventory.ItemStack;
/*    */ import org.bukkit.inventory.meta.ItemMeta;
/*    */ import org.mnu.style_mnu.Style_mnu;
/*    */ import org.mnu.style_mnu.manager.TitleManager;
/*    */ 
/*    */ 
/*    */ public class GuiListener
/*    */   implements Listener
/*    */ {
/*    */   private final Style_mnu plugin;
/*    */   private final TitleManager titleManager;
/*    */   
/*    */   public GuiListener(Style_mnu plugin, TitleManager titleManager) {
/* 23 */     this.plugin = plugin;
/* 24 */     this.titleManager = titleManager;
/*    */   }
/*    */   
/*    */   @EventHandler
/*    */   public void onInventoryClick(InventoryClickEvent event) {
/* 29 */     if (!event.getView().getTitle().startsWith("칭호 목록")) {
/*    */       return;
/*    */     }
/*    */     
/* 33 */     event.setCancelled(true);
/* 34 */     Player player = (Player)event.getWhoClicked();
/* 35 */     ItemStack clickedItem = event.getCurrentItem();
/*    */     
/* 37 */     if (clickedItem == null || clickedItem.getType() == Material.AIR) {
/*    */       return;
/*    */     }
/*    */     
/* 41 */     ItemMeta meta = clickedItem.getItemMeta();
/* 42 */     if (meta == null)
/*    */       return; 
/* 44 */     String displayName = meta.getDisplayName();
/* 45 */     int currentPage = this.titleManager.getPlayerPage(player.getUniqueId());
/*    */ 
/*    */     
/* 48 */     if (clickedItem.getType() == Material.ARROW) {
/* 49 */       if (displayName.equals("§e다음 페이지")) {
/* 50 */         this.titleManager.openTitleGui(player, currentPage + 1);
/* 51 */       } else if (displayName.equals("§e이전 페이지")) {
/* 52 */         this.titleManager.openTitleGui(player, currentPage - 1);
/*    */       } 
/*    */       
/*    */       return;
/*    */     } 
/*    */     
/* 58 */     if (clickedItem.getType() == Material.BARRIER) {
/* 59 */       this.titleManager.setPlayerTitle(player, null);
/* 60 */       player.sendMessage(TitleManager.translateColorCodes("§a칭호가 성공적으로 제거되었습니다."));
/* 61 */       this.titleManager.openTitleGui(player, currentPage);
/*    */       
/*    */       return;
/*    */     } 
/*    */     
/* 66 */     if ((clickedItem.getType() == Material.BOOK || clickedItem.getType() == Material.ENCHANTED_BOOK) && 
/* 67 */       meta.hasLore()) {
/* 68 */       List<String> lore = meta.getLore();
/* 69 */       if (lore.isEmpty() || lore.size() < 4)
/*    */         return; 
/* 71 */       String internalNameLine = lore.get(lore.size() - 1);
/* 72 */       if (internalNameLine.startsWith("§8내부 이름: ")) {
/* 73 */         String titleKey = internalNameLine.substring("§8내부 이름: ".length());
/* 74 */         if (this.titleManager.getAvailableTitles().containsKey(titleKey)) {
/* 75 */           this.titleManager.setPlayerTitle(player, titleKey);
/* 76 */           String titleDisplay = "§l" + TitleManager.translateColorCodes(((Map)this.titleManager.getAvailableTitles().get(titleKey)).get("title").toString());
/* 77 */           player.sendMessage(titleDisplay + "§a(으)로 칭호가 변경되었습니다.");
/* 78 */           this.titleManager.openTitleGui(player, currentPage);
/*    */         } 
/*    */       } 
/*    */     } 
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\listener\GuiListener.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */