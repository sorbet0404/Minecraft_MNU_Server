/*    */ package org.mnu.style_mnu.util;
/*    */ 
/*    */ import java.awt.Color;
/*    */ import java.util.List;
/*    */ import net.md_5.bungee.api.ChatColor;
/*    */ 
/*    */ public class GradientUtil
/*    */ {
/*    */   public static String getSlidingWindowFrame(String text, List<Color> palette, int frameIndex, int windowSize) {
/* 10 */     StringBuilder sb = new StringBuilder();
/* 11 */     int textLen = text.length();
/* 12 */     int paletteSize = palette.size();
/*    */     
/* 14 */     for (int i = 0; i < textLen; i++) {
/* 15 */       double textRatio = i / (textLen - 1);
/* 16 */       if (textLen == 1) textRatio = 0.5D;
/*    */       
/* 18 */       int startColorIndex = frameIndex % paletteSize;
/*    */       
/* 20 */       Color finalColor = getColorInWindow(palette, startColorIndex, windowSize, textRatio);
/*    */       
/* 22 */       sb.append(ChatColor.of(finalColor)).append(ChatColor.BOLD).append(text.charAt(i));
/*    */     } 
/* 24 */     return sb.toString();
/*    */   }
/*    */   
/*    */   private static Color getColorInWindow(List<Color> palette, int startIndex, int windowSize, double textRatio) {
/* 28 */     int paletteSize = palette.size();
/*    */     
/* 30 */     double windowPosition = textRatio * (windowSize - 1);
/* 31 */     int colorIndex1 = (int)Math.floor(windowPosition);
/* 32 */     int colorIndex2 = (int)Math.ceil(windowPosition);
/* 33 */     double localRatio = windowPosition - colorIndex1;
/*    */     
/* 35 */     Color c1 = palette.get((startIndex + colorIndex1) % paletteSize);
/* 36 */     Color c2 = palette.get((startIndex + colorIndex2) % paletteSize);
/*    */     
/* 38 */     return interpolateColor(c1, c2, localRatio);
/*    */   }
/*    */   
/*    */   private static Color interpolateColor(Color color1, Color color2, double ratio) {
/* 42 */     int red = (int)(color1.getRed() * (1.0D - ratio) + color2.getRed() * ratio);
/* 43 */     int green = (int)(color1.getGreen() * (1.0D - ratio) + color2.getGreen() * ratio);
/* 44 */     int blue = (int)(color1.getBlue() * (1.0D - ratio) + color2.getBlue() * ratio);
/* 45 */     return new Color(red, green, blue);
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mn\\util\GradientUtil.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */