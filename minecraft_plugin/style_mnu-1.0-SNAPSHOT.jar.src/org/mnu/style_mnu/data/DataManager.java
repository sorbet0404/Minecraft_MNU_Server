/*    */ package org.mnu.style_mnu.data;
/*    */ 
/*    */ import java.io.File;
/*    */ import java.io.IOException;
/*    */ import java.util.ArrayList;
/*    */ import java.util.HashMap;
/*    */ import java.util.Map;
/*    */ import java.util.UUID;
/*    */ import org.bukkit.configuration.ConfigurationSection;
/*    */ import org.bukkit.configuration.file.FileConfiguration;
/*    */ import org.bukkit.configuration.file.YamlConfiguration;
/*    */ import org.mnu.style_mnu.Style_mnu;
/*    */ 
/*    */ 
/*    */ public class DataManager
/*    */ {
/*    */   private final Style_mnu plugin;
/* 18 */   private final Map<String, Map<String, Object>> availableTitles = new HashMap<>();
/* 19 */   private final Map<UUID, PlayerData> playerDataCache = new HashMap<>();
/*    */   private File playerDataFile;
/*    */   private FileConfiguration playerDataConfig;
/*    */   private File serverDataFile;
/*    */   private FileConfiguration serverDataConfig;
/* 24 */   private final Map<String, Map<String, Object>> specialLocations = new HashMap<>();
/*    */   
/*    */   public DataManager(Style_mnu plugin) {
/* 27 */     this.plugin = plugin;
/* 28 */     plugin.saveDefaultConfig();
/* 29 */     loadAvailableTitles();
/* 30 */     loadSpecialLocations();
/* 31 */     setupPlayerDataFile();
/* 32 */     setupServerDataFile();
/*    */   }
/*    */   
/*    */   public void loadAvailableTitles() {
/* 36 */     this.availableTitles.clear();
/* 37 */     this.plugin.reloadConfig();
/* 38 */     FileConfiguration config = this.plugin.getConfig();
/* 39 */     ConfigurationSection section = config.getConfigurationSection("availableTitles");
/* 40 */     if (section != null) {
/* 41 */       for (String key : section.getKeys(false)) {
/* 42 */         Map<String, Object> data = new HashMap<>();
/* 43 */         data.put("title", section.getString(key + ".title"));
/* 44 */         data.put("description", section.getString(key + ".description"));
/*    */         
/* 46 */         if (section.isConfigurationSection(key + ".animation")) {
/* 47 */           data.put("animation_enabled", Boolean.valueOf(section.getBoolean(key + ".animation.enabled", false)));
/* 48 */           data.put("animation_text", section.getString(key + ".animation.text"));
/* 49 */           data.put("animation_prefix", section.getString(key + ".animation.prefix", ""));
/* 50 */           data.put("animation_suffix", section.getString(key + ".animation.suffix", ""));
/* 51 */           data.put("animation_colors", section.getStringList(key + ".animation.colors"));
/*    */         } 
/* 53 */         this.availableTitles.put(key, data);
/*    */       } 
/*    */     }
/*    */   }
/*    */   
/*    */   public void loadSpecialLocations() {
/* 59 */     this.specialLocations.clear(); ConfigurationSection section = this.plugin.getConfig().getConfigurationSection("special_locations"); if (section != null) for (String key : section.getKeys(false)) { Map<String, Object> data = new HashMap<>(); data.put("world", section.getString(key + ".world")); data.put("x", Integer.valueOf(section.getInt(key + ".x"))); data.put("y", Integer.valueOf(section.getInt(key + ".y"))); data.put("z", Integer.valueOf(section.getInt(key + ".z"))); data.put("title_to_award", section.getString(key + ".title_to_award")); if (section.contains(key + ".required_interactions")) data.put("required_interactions", Integer.valueOf(section.getInt(key + ".required_interactions")));  this.specialLocations.put(key, data); }
/* 60 */         } public PlayerData getPlayerData(UUID uuid) { if (this.playerDataCache.containsKey(uuid)) return this.playerDataCache.get(uuid);  PlayerData data = new PlayerData(uuid); ConfigurationSection section = this.playerDataConfig.getConfigurationSection(uuid.toString()); if (section != null) { data.setCurrentTitle(section.getString("currentTitle")); data.getOwnedTitles().addAll(section.getStringList("ownedTitles")); data.setChatCount(section.getInt("chatCount", 0)); data.setHarvestCount(section.getInt("harvestCount", 0)); data.setDyeCount(section.getInt("dyeCount", 0)); data.setWheatHarvestCount(section.getInt("wheatHarvestCount", 0)); data.setBareHandKillCount(section.getInt("bareHandKillCount", 0)); data.setDwarfBlockCount(section.getInt("dwarfBlockCount", 0)); data.setTreeGrowCount(section.getInt("treeGrowCount", 0)); if (section.isConfigurationSection("interactionCounts")) section.getConfigurationSection("interactionCounts").getValues(false).forEach((key, value) -> data.getInteractionCounts().put(key, (Integer)value));  }  this.playerDataCache.put(uuid, data); return data; }
/* 61 */   public void savePlayerData(UUID uuid) { if (!this.playerDataCache.containsKey(uuid)) return;  PlayerData data = this.playerDataCache.get(uuid); ConfigurationSection section = this.playerDataConfig.createSection(uuid.toString()); section.set("currentTitle", data.getCurrentTitle()); section.set("ownedTitles", new ArrayList<>(data.getOwnedTitles())); section.set("chatCount", Integer.valueOf(data.getChatCount())); section.set("harvestCount", Integer.valueOf(data.getHarvestCount())); section.set("dyeCount", Integer.valueOf(data.getDyeCount())); section.set("wheatHarvestCount", Integer.valueOf(data.getWheatHarvestCount())); section.set("bareHandKillCount", Integer.valueOf(data.getBareHandKillCount())); section.set("dwarfBlockCount", Integer.valueOf(data.getDwarfBlockCount())); section.set("treeGrowCount", Integer.valueOf(data.getTreeGrowCount())); section.set("interactionCounts", data.getInteractionCounts()); }
/* 62 */   public Map<String, Map<String, Object>> getSpecialLocations() { return this.specialLocations; }
/* 63 */   public void setupServerDataFile() { this.serverDataFile = new File(this.plugin.getDataFolder(), "server_data.yml"); if (!this.serverDataFile.exists()) try { this.serverDataFile.createNewFile(); } catch (IOException e) { e.printStackTrace(); }   this.serverDataConfig = (FileConfiguration)YamlConfiguration.loadConfiguration(this.serverDataFile); }
/* 64 */   public boolean isFirstSsalSungClaimed() { return this.serverDataConfig.getBoolean("firstSsalSungClaimed", false); }
/* 65 */   public void setFirstSsalSungClaimed() { this.serverDataConfig.set("firstSsalSungClaimed", Boolean.valueOf(true)); try { this.serverDataConfig.save(this.serverDataFile); } catch (IOException e) { e.printStackTrace(); }
/* 66 */      } public void setupPlayerDataFile() { this.playerDataFile = new File(this.plugin.getDataFolder(), "player_data.yml"); if (!this.playerDataFile.exists()) try { this.playerDataFile.createNewFile(); } catch (IOException e) { this.plugin.getLogger().severe("player_data.yml 파일을 생성할 수 없습니다."); e.printStackTrace(); }   this.playerDataConfig = (FileConfiguration)YamlConfiguration.loadConfiguration(this.playerDataFile); }
/* 67 */   public void saveAllPlayerData() { for (UUID uuid : this.playerDataCache.keySet()) savePlayerData(uuid);  try { this.playerDataConfig.save(this.playerDataFile); } catch (IOException e) { this.plugin.getLogger().severe("player_data.yml 파일을 저장할 수 없습니다."); e.printStackTrace(); }
/* 68 */      } public void unloadPlayerData(UUID uuid) { if (this.playerDataCache.containsKey(uuid)) { savePlayerData(uuid); this.playerDataCache.remove(uuid); }
/* 69 */      } public Map<String, Map<String, Object>> getAvailableTitles() { return this.availableTitles; }
/*    */ 
/*    */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\data\DataManager.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */