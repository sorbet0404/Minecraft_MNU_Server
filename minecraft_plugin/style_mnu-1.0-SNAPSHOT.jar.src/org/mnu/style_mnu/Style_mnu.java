/*    */ package org.mnu.style_mnu;
/*    */ 
/*    */ import org.bukkit.command.CommandExecutor;
/*    */ import org.bukkit.entity.Player;
/*    */ import org.bukkit.event.Listener;
/*    */ import org.bukkit.plugin.Plugin;
/*    */ import org.bukkit.plugin.java.JavaPlugin;
/*    */ import org.mnu.style_mnu.commands.TitleCommand;
/*    */ import org.mnu.style_mnu.data.DataManager;
/*    */ import org.mnu.style_mnu.listener.ChatListener;
/*    */ import org.mnu.style_mnu.listener.GuiListener;
/*    */ import org.mnu.style_mnu.listener.JoinListener;
/*    */ import org.mnu.style_mnu.listener.PlayerActivityListener;
/*    */ import org.mnu.style_mnu.manager.TitleManager;
/*    */ import org.mnu.style_mnu.tasks.AnimationTask;
/*    */ import org.mnu.style_mnu.tasks.PeriodicTask;
/*    */ 
/*    */ public final class Style_mnu extends JavaPlugin {
/*    */   private DataManager dataManager;
/*    */   private TitleManager titleManager;
/*    */   
/*    */   public void onEnable() {
/* 23 */     this.dataManager = new DataManager(this);
/* 24 */     this.titleManager = new TitleManager(this, this.dataManager);
/*    */ 
/*    */     
/* 27 */     getCommand("title").setExecutor((CommandExecutor)new TitleCommand(this, this.titleManager));
/*    */ 
/*    */     
/* 30 */     getServer().getPluginManager().registerEvents((Listener)new GuiListener(this, this.titleManager), (Plugin)this);
/* 31 */     getServer().getPluginManager().registerEvents((Listener)new JoinListener(this, this.titleManager), (Plugin)this);
/* 32 */     getServer().getPluginManager().registerEvents((Listener)new ChatListener(this, this.titleManager), (Plugin)this);
/* 33 */     getServer().getPluginManager().registerEvents((Listener)new PlayerActivityListener(this, this.titleManager), (Plugin)this);
/*    */ 
/*    */ 
/*    */     
/* 37 */     (new PeriodicTask(this, this.titleManager)).runTaskTimer((Plugin)this, 20L, 200L);
/*    */     
/* 39 */     (new AnimationTask(this.titleManager)).runTaskTimerAsynchronously((Plugin)this, 0L, 3L);
/*    */     
/* 41 */     getServer().getScheduler().runTaskLater((Plugin)this, () -> this.titleManager.placeSpecialChests(), 100L);
/*    */ 
/*    */ 
/*    */ 
/*    */     
/* 46 */     for (Player player : getServer().getOnlinePlayers()) {
/* 47 */       this.titleManager.applyTitleOnLoad(player);
/*    */     }
/*    */     
/* 50 */     getLogger().info("Style_mnu 플러그인이 활성화되었습니다.");
/*    */   }
/*    */ 
/*    */ 
/*    */   
/*    */   public void onDisable() {
/* 56 */     this.titleManager.removeAllTitleStands();
/* 57 */     this.dataManager.saveAllPlayerData();
/* 58 */     getLogger().info("Style_mnu 플러그인이 비활성화되었습니다.");
/*    */   }
/*    */ 
/*    */   
/*    */   public DataManager getDataManager() {
/* 63 */     return this.dataManager;
/*    */   }
/*    */ 
/*    */   
/*    */   public TitleManager getTitleManager() {
/* 68 */     return this.titleManager;
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\Style_mnu.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */