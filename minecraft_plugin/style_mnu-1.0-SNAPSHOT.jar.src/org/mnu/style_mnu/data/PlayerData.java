/*    */ package org.mnu.style_mnu.data;
/*    */ 
/*    */ import java.util.HashMap;
/*    */ import java.util.HashSet;
/*    */ import java.util.Map;
/*    */ import java.util.Set;
/*    */ import java.util.UUID;
/*    */ 
/*    */ public class PlayerData
/*    */ {
/*    */   private final UUID uuid;
/*    */   private String currentTitle;
/* 13 */   private final Set<String> ownedTitles = new HashSet<>();
/* 14 */   private int chatCount = 0;
/* 15 */   private int harvestCount = 0;
/* 16 */   private int dyeCount = 0;
/*    */ 
/*    */   
/* 19 */   private int dwarfBlockCount = 0;
/* 20 */   private int treeGrowCount = 0;
/*    */   
/* 22 */   private int wheatHarvestCount = 0;
/* 23 */   private int bareHandKillCount = 0;
/*    */   
/* 25 */   private String lastChatMessage = "";
/* 26 */   private int consecutiveChatCount = 0;
/* 27 */   private final Map<String, Integer> interactionCounts = new HashMap<>();
/*    */   
/*    */   public PlayerData(UUID uuid) {
/* 30 */     this.uuid = uuid;
/*    */   }
/*    */   
/*    */   public UUID getUuid() {
/* 34 */     return this.uuid;
/* 35 */   } public String getCurrentTitle() { return this.currentTitle; }
/* 36 */   public Set<String> getOwnedTitles() { return this.ownedTitles; }
/* 37 */   public int getChatCount() { return this.chatCount; }
/* 38 */   public int getHarvestCount() { return this.harvestCount; }
/* 39 */   public int getDyeCount() { return this.dyeCount; }
/* 40 */   public int getWheatHarvestCount() { return this.wheatHarvestCount; }
/* 41 */   public int getBareHandKillCount() { return this.bareHandKillCount; }
/* 42 */   public String getLastChatMessage() { return this.lastChatMessage; }
/* 43 */   public int getConsecutiveChatCount() { return this.consecutiveChatCount; }
/* 44 */   public int getDwarfBlockCount() { return this.dwarfBlockCount; }
/* 45 */   public int getTreeGrowCount() { return this.treeGrowCount; }
/* 46 */   public Map<String, Integer> getInteractionCounts() { return this.interactionCounts; } public int getInteractionCount(String locationKey) {
/* 47 */     return ((Integer)this.interactionCounts.getOrDefault(locationKey, Integer.valueOf(0))).intValue();
/*    */   }
/*    */   
/* 50 */   public void setCurrentTitle(String currentTitle) { this.currentTitle = currentTitle; }
/* 51 */   public void setChatCount(int chatCount) { this.chatCount = chatCount; }
/* 52 */   public void setHarvestCount(int harvestCount) { this.harvestCount = harvestCount; }
/* 53 */   public void setDyeCount(int dyeCount) { this.dyeCount = dyeCount; }
/* 54 */   public void setWheatHarvestCount(int wheatHarvestCount) { this.wheatHarvestCount = wheatHarvestCount; }
/* 55 */   public void setBareHandKillCount(int bareHandKillCount) { this.bareHandKillCount = bareHandKillCount; }
/* 56 */   public void setLastChatMessage(String lastChatMessage) { this.lastChatMessage = lastChatMessage; }
/* 57 */   public void setConsecutiveChatCount(int consecutiveChatCount) { this.consecutiveChatCount = consecutiveChatCount; }
/* 58 */   public void setDwarfBlockCount(int dwarfBlockCount) { this.dwarfBlockCount = dwarfBlockCount; } public void setTreeGrowCount(int treeGrowCount) {
/* 59 */     this.treeGrowCount = treeGrowCount;
/*    */   }
/*    */   
/* 62 */   public void incrementChatCount() { this.chatCount++; }
/* 63 */   public void incrementHarvestCount() { this.harvestCount++; }
/* 64 */   public void incrementDyeCount() { this.dyeCount++; }
/* 65 */   public void incrementWheatHarvestCount() { this.wheatHarvestCount++; }
/* 66 */   public void incrementBareHandKillCount() { this.bareHandKillCount++; }
/* 67 */   public void addOwnedTitle(String titleKey) { this.ownedTitles.add(titleKey); }
/* 68 */   public void incrementDwarfBlockCount() { this.dwarfBlockCount++; } public void incrementTreeGrowCount() {
/* 69 */     this.treeGrowCount++;
/*    */   } public void incrementInteractionCount(String locationKey) {
/* 71 */     int currentCount = getInteractionCount(locationKey);
/* 72 */     this.interactionCounts.put(locationKey, Integer.valueOf(currentCount + 1));
/*    */   }
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\data\PlayerData.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */