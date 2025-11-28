/*     */ package org.mnu.style_mnu.manager;
/*     */ import java.awt.Color;
/*     */ import java.util.ArrayList;
/*     */ import java.util.HashMap;
/*     */ import java.util.List;
/*     */ import java.util.Map;
/*     */ import java.util.UUID;
/*     */ import java.util.regex.Matcher;
/*     */ import java.util.regex.Pattern;
/*     */ import java.util.stream.Collectors;
/*     */ import net.md_5.bungee.api.ChatColor;
/*     */ import org.bukkit.Bukkit;
/*     */ import org.bukkit.Location;
/*     */ import org.bukkit.Material;
/*     */ import org.bukkit.NamespacedKey;
/*     */ import org.bukkit.World;
/*     */ import org.bukkit.block.Block;
/*     */ import org.bukkit.entity.ArmorStand;
/*     */ import org.bukkit.entity.Player;
/*     */ import org.bukkit.inventory.Inventory;
/*     */ import org.bukkit.inventory.ItemFlag;
/*     */ import org.bukkit.inventory.ItemStack;
/*     */ import org.bukkit.inventory.meta.ItemMeta;
/*     */ import org.bukkit.metadata.FixedMetadataValue;
/*     */ import org.bukkit.metadata.MetadataValue;
/*     */ import org.bukkit.plugin.Plugin;
/*     */ import org.mnu.style_mnu.Style_mnu;
/*     */ import org.mnu.style_mnu.data.DataManager;
/*     */ import org.mnu.style_mnu.data.PlayerData;
/*     */ 
/*     */ public class TitleManager {
/*     */   private final Style_mnu plugin;
/*  33 */   private final Map<UUID, ArmorStand> playerTitleStands = new HashMap<>(); private final DataManager dataManager;
/*  34 */   private final Map<UUID, Integer> playerPages = new HashMap<>();
/*  35 */   private final Map<String, Map<String, Object>> animationDataCache = new HashMap<>();
/*     */   private static final String TITLE_STAND_OWNER_META_KEY = "style_mnu_owner_uuid";
/*  37 */   private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
/*     */   
/*     */   public TitleManager(Style_mnu plugin, DataManager dataManager) {
/*  40 */     this.plugin = plugin;
/*  41 */     this.dataManager = dataManager;
/*  42 */     cacheAnimationData();
/*     */   }
/*     */ 
/*     */ 
/*     */   
/*     */   public void cacheAnimationData() {
/*  48 */     this.animationDataCache.clear();
/*  49 */     for (Map.Entry<String, Map<String, Object>> entry : (Iterable<Map.Entry<String, Map<String, Object>>>)this.dataManager.getAvailableTitles().entrySet()) {
/*  50 */       String key = entry.getKey();
/*  51 */       Map<String, Object> data = entry.getValue();
/*  52 */       if (data.get("animation_enabled") != null && ((Boolean)data.get("animation_enabled")).booleanValue()) {
/*  53 */         Map<String, Object> animData = new HashMap<>();
/*  54 */         animData.put("text", data.get("animation_text"));
/*  55 */         animData.put("prefix", translateColorCodes((String)data.get("animation_prefix")));
/*  56 */         animData.put("suffix", translateColorCodes((String)data.get("animation_suffix")));
/*  57 */         List<String> colorStrings = (List<String>)data.get("animation_colors");
/*  58 */         if (colorStrings != null && !colorStrings.isEmpty()) {
/*     */ 
/*     */ 
/*     */           
/*  62 */           List<Color> colorPalette = (List<Color>)colorStrings.stream().map(this::decodeColor).filter(Objects::nonNull).collect(Collectors.toList());
/*  63 */           animData.put("colors", colorPalette);
/*  64 */           this.animationDataCache.put(key, animData);
/*     */         } 
/*     */       } 
/*     */     } 
/*     */   }
/*     */   
/*     */   private Color decodeColor(String hex) {
/*     */     try {
/*  72 */       return Color.decode(hex);
/*  73 */     } catch (NumberFormatException e) {
/*  74 */       this.plugin.getLogger().warning("애니메이션 칭호의 색상 코드 형식이 잘못되었습니다: " + hex);
/*  75 */       return null;
/*     */     } 
/*     */   }
/*     */   
/*     */   public void placeSpecialChests() {
/*  80 */     this.plugin.getLogger().info("[정보] 특수 상자 위치를 확인하고 생성합니다...");
/*  81 */     for (Map.Entry<String, Map<String, Object>> entry : (Iterable<Map.Entry<String, Map<String, Object>>>)this.plugin.getDataManager().getSpecialLocations().entrySet()) {
/*  82 */       Map<String, Object> locData = entry.getValue();
/*  83 */       World world = Bukkit.getWorld((String)locData.get("world"));
/*  84 */       if (world == null) {
/*  85 */         this.plugin.getLogger().warning("월드 '" + String.valueOf(locData.get("world")) + "'를 찾을 수 없어 특수 상자를 생성할 수 없습니다.");
/*     */         continue;
/*     */       } 
/*  88 */       Location loc = new Location(world, ((Integer)locData.get("x")).intValue(), ((Integer)locData.get("y")).intValue(), ((Integer)locData.get("z")).intValue());
/*  89 */       Block block = world.getBlockAt(loc);
/*  90 */       block.setType(Material.CHEST);
/*  91 */       this.plugin.getLogger().info(" -> " + (String)entry.getKey() + " 위치에 상자를 생성/덮어썼습니다.");
/*     */     } 
/*     */   }
/*     */   
/*     */   public void openSpecialBoxGui(Player player, String locationKey) {
/*  96 */     Map<String, Object> locationData = (Map<String, Object>)this.plugin.getDataManager().getSpecialLocations().get(locationKey);
/*  97 */     if (locationData == null)
/*  98 */       return;  String titleToAward = (String)locationData.get("title_to_award");
/*  99 */     Map<String, Object> titleData = getAvailableTitles().get(titleToAward);
/* 100 */     if (titleData == null)
/* 101 */       return;  Inventory gui = Bukkit.createInventory(null, 9, "특별한 상자");
/* 102 */     ItemStack ticket = new ItemStack(Material.PAPER);
/* 103 */     ItemMeta meta = ticket.getItemMeta();
/* 104 */     String titleDisplayName = translateColorCodes(titleData.get("title").toString());
/* 105 */     meta.setDisplayName(String.valueOf(ChatColor.GOLD) + String.valueOf(ChatColor.GOLD) + "[" + String.valueOf(ChatColor.ITALIC) + "§6§o] 교환권");
/* 106 */     meta.setLore(Collections.singletonList("§7클릭하여 칭호를 획득하세요."));
/* 107 */     NamespacedKey key = new NamespacedKey((Plugin)this.plugin, "title_to_award");
/* 108 */     meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, titleToAward);
/* 109 */     ticket.setItemMeta(meta);
/* 110 */     gui.setItem(4, ticket);
/* 111 */     player.openInventory(gui);
/*     */   }
/*     */   
/*     */   public void setPlayerTitle(Player player, String titleKey) {
/* 115 */     PlayerData playerData = this.dataManager.getPlayerData(player.getUniqueId());
/* 116 */     if (titleKey == null) {
/* 117 */       playerData.setCurrentTitle(null);
/*     */     }
/* 119 */     else if (player.isOp() || playerData.getOwnedTitles().contains(titleKey)) {
/* 120 */       playerData.setCurrentTitle(titleKey);
/*     */     } else {
/* 122 */       player.sendMessage(String.valueOf(ChatColor.RED) + "해당 칭호를 소유하고 있지 않습니다.");
/*     */       
/*     */       return;
/*     */     } 
/* 126 */     updateArmorStand(player);
/* 127 */     updateTabListName(player);
/*     */   }
/*     */   
/*     */   public void awardTitle(Player player, String titleKey) {
/* 131 */     PlayerData playerData = this.dataManager.getPlayerData(player.getUniqueId());
/* 132 */     if (!getAvailableTitles().containsKey(titleKey)) {
/* 133 */       this.plugin.getLogger().warning("'" + titleKey + "'(은)는 존재하지 않는 칭호이므로 부여할 수 없습니다. config.yml을 확인해주세요.");
/*     */       return;
/*     */     } 
/* 136 */     if (!playerData.getOwnedTitles().contains(titleKey)) {
/* 137 */       this.plugin.getLogger().info("[플러그인] " + player.getName() + "님에게 '" + titleKey + "' 칭호 부여 시도...");
/* 138 */       playerData.addOwnedTitle(titleKey);
/* 139 */       String titleDisplay = translateColorCodes(((Map)getAvailableTitles().get(titleKey)).get("title").toString());
/* 140 */       player.sendMessage(String.valueOf(ChatColor.AQUA) + "[칭호 획득!]");
/* 141 */       player.sendMessage(titleDisplay + "§e 칭호를 획득하셨습니다!");
/* 142 */       if (playerData.getOwnedTitles().size() >= 10) {
/* 143 */         awardTitle(player, "콜렉터");
/*     */       }
/*     */     } else {
/* 146 */       this.plugin.getLogger().info("[플러그인] " + player.getName() + "님은 이미 '" + titleKey + "' 칭호를 소유하고 있어 건너뜁니다.");
/*     */     } 
/*     */   }
/*     */   
/*     */   public void applyTitleOnLoad(Player player) {
/* 151 */     updateArmorStand(player);
/* 152 */     updateTabListName(player);
/*     */   }
/*     */ 
/*     */   
/*     */   public void updateArmorStand(Player player) {
/* 157 */     removeArmorStand(player);
/* 158 */     String titleKey = getCurrentTitleKey(player.getUniqueId());
/* 159 */     if (titleKey == null)
/*     */       return; 
/* 161 */     Map<String, Object> titleData = getAvailableTitles().get(titleKey);
/* 162 */     if (titleData == null)
/*     */       return; 
/* 164 */     String baseTitle = translateColorCodes(titleData.get("title").toString());
/* 165 */     createBaseArmorStand(player, baseTitle);
/*     */   }
/*     */   
/*     */   private void createBaseArmorStand(Player player, String name) {
/* 169 */     if (name.isEmpty())
/* 170 */       return;  ArmorStand titleStand = (ArmorStand)player.getWorld().spawn(player.getEyeLocation(), ArmorStand.class, as -> {
/*     */           as.setCustomName(name);
/*     */           as.setCustomNameVisible(true);
/*     */           as.setGravity(false);
/*     */           as.setInvulnerable(true);
/*     */           as.setSmall(true);
/*     */           as.setMarker(true);
/*     */           as.setInvisible(true);
/*     */           as.setMetadata("style_mnu_owner_uuid", (MetadataValue)new FixedMetadataValue((Plugin)this.plugin, player.getUniqueId().toString()));
/*     */         });
/* 180 */     player.addPassenger((Entity)titleStand);
/* 181 */     this.playerTitleStands.put(player.getUniqueId(), titleStand);
/*     */   }
/*     */ 
/*     */   
/*     */   public void updateTabListName(Player player) {
/* 186 */     String titleKey = getCurrentTitleKey(player.getUniqueId());
/* 187 */     String prefix = "";
/*     */     
/* 189 */     if (titleKey != null) {
/* 190 */       Map<String, Object> titleData = getAvailableTitles().get(titleKey);
/* 191 */       if (titleData == null) {
/* 192 */         player.setPlayerListName(player.getName());
/*     */         return;
/*     */       } 
/* 195 */       prefix = translateColorCodes(titleData.get("title").toString()) + " §r";
/*     */     } 
/* 197 */     player.setPlayerListName(prefix + prefix);
/*     */   }
/*     */   
/*     */   public void updateAnimatedTitleDisplay(Player player, String animatedTitle) {
/* 201 */     ArmorStand stand = this.playerTitleStands.get(player.getUniqueId());
/* 202 */     if (stand != null && stand.isValid()) {
/* 203 */       stand.setCustomName(animatedTitle);
/*     */     }
/* 205 */     player.setPlayerListName(animatedTitle + " §r" + animatedTitle);
/*     */   }
/*     */   public void openTitleGui(Player player, int page) {
/*     */     List<String> ownedTitleKeys;
/* 209 */     this.playerPages.put(player.getUniqueId(), Integer.valueOf(page));
/* 210 */     PlayerData playerData = this.dataManager.getPlayerData(player.getUniqueId());
/*     */     
/* 212 */     if (player.isOp()) {
/* 213 */       ownedTitleKeys = new ArrayList<>(getAvailableTitles().keySet());
/*     */     } else {
/* 215 */       ownedTitleKeys = new ArrayList<>(playerData.getOwnedTitles());
/*     */     } 
/* 217 */     int totalPages = (int)Math.ceil(ownedTitleKeys.size() / 27.0D);
/* 218 */     if (totalPages == 0) totalPages = 1; 
/* 219 */     Inventory gui = Bukkit.createInventory(null, 36, "칭호 목록 (" + page + "/" + totalPages + ")");
/* 220 */     int startIndex = (page - 1) * 27;
/* 221 */     int endIndex = Math.min(startIndex + 27, ownedTitleKeys.size());
/* 222 */     String currentTitleKey = playerData.getCurrentTitle();
/* 223 */     for (int i = startIndex; i < endIndex; i++) {
/* 224 */       String key = ownedTitleKeys.get(i);
/* 225 */       Map<String, Object> titleData = getAvailableTitles().get(key);
/* 226 */       if (titleData != null) {
/* 227 */         boolean isSelected = key.equals(currentTitleKey);
/* 228 */         ItemStack item = new ItemStack(isSelected ? Material.ENCHANTED_BOOK : Material.BOOK);
/* 229 */         ItemMeta meta = item.getItemMeta();
/* 230 */         String displayName = translateColorCodes(titleData.get("title").toString());
/* 231 */         String description = translateColorCodes(titleData.get("description").toString());
/* 232 */         meta.setDisplayName(displayName);
/* 233 */         meta.setLore(Arrays.asList(new String[] { description, "", "§7클릭하여 이 칭호를 선택합니다.", "§8내부 이름: " + key }));
/* 234 */         if (isSelected) {
/* 235 */           meta.addEnchant(Enchantment.SILK_TOUCH, 1, true);
/* 236 */           meta.addItemFlags(new ItemFlag[] { ItemFlag.HIDE_ENCHANTS });
/*     */         } 
/* 238 */         item.setItemMeta(meta);
/* 239 */         gui.addItem(new ItemStack[] { item });
/*     */       } 
/* 241 */     }  ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
/* 242 */     ItemMeta fillerMeta = filler.getItemMeta();
/* 243 */     fillerMeta.setDisplayName(" ");
/* 244 */     filler.setItemMeta(fillerMeta);
/* 245 */     for (int j = 27; j < 36; j++) {
/* 246 */       gui.setItem(j, filler);
/*     */     }
/* 248 */     if (page > 1) {
/* 249 */       ItemStack prevButton = new ItemStack(Material.ARROW);
/* 250 */       ItemMeta prevMeta = prevButton.getItemMeta();
/* 251 */       prevMeta.setDisplayName("§e이전 페이지");
/* 252 */       prevButton.setItemMeta(prevMeta);
/* 253 */       gui.setItem(27, prevButton);
/*     */     } 
/* 255 */     ItemStack removeButton = new ItemStack(Material.BARRIER);
/* 256 */     ItemMeta removeMeta = removeButton.getItemMeta();
/* 257 */     removeMeta.setDisplayName("§c칭호 해제");
/* 258 */     removeButton.setItemMeta(removeMeta);
/* 259 */     gui.setItem(31, removeButton);
/* 260 */     if (page < totalPages) {
/* 261 */       ItemStack nextButton = new ItemStack(Material.ARROW);
/* 262 */       ItemMeta nextMeta = nextButton.getItemMeta();
/* 263 */       nextMeta.setDisplayName("§e다음 페이지");
/* 264 */       nextButton.setItemMeta(nextMeta);
/* 265 */       gui.setItem(35, nextButton);
/*     */     } 
/* 267 */     player.openInventory(gui);
/*     */   }
/*     */   
/*     */   public static String translateColorCodes(String text) {
/* 271 */     if (text == null) return ""; 
/* 272 */     String replacedText = text.replace('§', '&');
/* 273 */     Matcher matcher = HEX_PATTERN.matcher(replacedText);
/* 274 */     StringBuffer buffer = new StringBuffer();
/* 275 */     while (matcher.find()) {
/* 276 */       matcher.appendReplacement(buffer, ChatColor.of("#" + matcher.group(1)).toString());
/*     */     }
/* 278 */     matcher.appendTail(buffer);
/* 279 */     return ChatColor.translateAlternateColorCodes('&', buffer.toString());
/*     */   }
/*     */   public void removeArmorStand(Player player) {
/* 282 */     ArmorStand trackedStand = this.playerTitleStands.remove(player.getUniqueId());
/* 283 */     if (trackedStand != null && trackedStand.isValid())
/* 284 */       trackedStand.remove(); 
/*     */   }
/*     */   
/*     */   public void cleanupOrphanedStands(Player player) {
/* 288 */     for (World world : Bukkit.getWorlds()) {
/* 289 */       for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) {
/* 290 */         if (stand.hasMetadata("style_mnu_owner_uuid")) {
/* 291 */           String ownerUUID = ((MetadataValue)stand.getMetadata("style_mnu_owner_uuid").get(0)).asString();
/* 292 */           if (player.getUniqueId().toString().equals(ownerUUID))
/* 293 */             stand.remove(); 
/*     */         } 
/*     */       } 
/*     */     } 
/*     */   }
/*     */   
/*     */   public void removeAllTitleStands() {
/* 300 */     for (ArmorStand stand : this.playerTitleStands.values()) {
/* 301 */       if (stand != null && stand.isValid()) {
/* 302 */         stand.remove();
/*     */       }
/*     */     } 
/* 305 */     this.playerTitleStands.clear();
/*     */   }
/*     */   
/* 308 */   public PlayerData getPlayerData(UUID uuid) { return this.dataManager.getPlayerData(uuid); }
/* 309 */   public String getCurrentTitleKey(UUID uuid) { return this.dataManager.getPlayerData(uuid).getCurrentTitle(); }
/* 310 */   public Map<String, Map<String, Object>> getAvailableTitles() { return this.dataManager.getAvailableTitles(); }
/* 311 */   public int getPlayerPage(UUID uuid) { return ((Integer)this.playerPages.getOrDefault(uuid, Integer.valueOf(1))).intValue(); } public Map<String, Object> getAnimationData(String titleKey) {
/* 312 */     return this.animationDataCache.get(titleKey);
/*     */   }
/*     */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\manager\TitleManager.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */