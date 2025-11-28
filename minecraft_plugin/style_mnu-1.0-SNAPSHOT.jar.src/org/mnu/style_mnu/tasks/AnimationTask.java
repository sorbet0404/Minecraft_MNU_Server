/*    */ package org.mnu.style_mnu.tasks;
/*    */ 
/*    */ import java.awt.Color;
/*    */ import java.util.List;
/*    */ import java.util.Map;
/*    */ import org.bukkit.Bukkit;
/*    */ import org.bukkit.entity.Player;
/*    */ import org.bukkit.scheduler.BukkitRunnable;
/*    */ import org.mnu.style_mnu.manager.TitleManager;
/*    */ import org.mnu.style_mnu.util.GradientUtil;
/*    */ 
/*    */ public class AnimationTask
/*    */   extends BukkitRunnable
/*    */ {
/*    */   private final TitleManager titleManager;
/* 16 */   private int frame = 0;
/*    */   
/*    */   public AnimationTask(TitleManager titleManager) {
/* 19 */     this.titleManager = titleManager;
/*    */   }
/*    */ 
/*    */   
/*    */   public void run() {
/* 24 */     for (Player player : Bukkit.getOnlinePlayers()) {
/* 25 */       String titleKey = this.titleManager.getCurrentTitleKey(player.getUniqueId());
/* 26 */       if (titleKey == null)
/*    */         continue; 
/* 28 */       Map<String, Object> animData = this.titleManager.getAnimationData(titleKey);
/* 29 */       if (animData == null)
/*    */         continue; 
/* 31 */       String text = (String)animData.get("text");
/* 32 */       String prefix = (String)animData.get("prefix");
/* 33 */       String suffix = (String)animData.getOrDefault("suffix", "");
/* 34 */       List<Color> palette = (List<Color>)animData.get("colors");
/*    */       
/* 36 */       if (text == null || text.isEmpty() || palette == null || palette.size() < 2)
/*    */         continue; 
/* 38 */       int windowSize = text.length();
/* 39 */       String animatedText = GradientUtil.getSlidingWindowFrame(text, palette, this.frame, windowSize);
/*    */ 
/*    */       
/* 42 */       String finalTitle = prefix + prefix + animatedText;
/*    */       
/* 44 */       this.titleManager.updateAnimatedTitleDisplay(player, finalTitle);
/*    */     } 
/* 46 */     this.frame++;
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\tasks\AnimationTask.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */