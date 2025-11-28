/*     */ package org.mnu.style_mnu.listener;
/*     */ 
/*     */ import java.util.Arrays;
/*     */ import java.util.List;
/*     */ import java.util.Map;
/*     */ import java.util.Set;
/*     */ import java.util.stream.Collectors;
/*     */ import java.util.stream.Stream;
/*     */ import org.bukkit.Location;
/*     */ import org.bukkit.Material;
/*     */ import org.bukkit.NamespacedKey;
/*     */ import org.bukkit.Statistic;
/*     */ import org.bukkit.TreeType;
/*     */ import org.bukkit.advancement.Advancement;
/*     */ import org.bukkit.block.data.Ageable;
/*     */ import org.bukkit.entity.EntityType;
/*     */ import org.bukkit.entity.Player;
/*     */ import org.bukkit.event.EventHandler;
/*     */ import org.bukkit.event.Listener;
/*     */ import org.bukkit.event.block.Action;
/*     */ import org.bukkit.event.block.BlockBreakEvent;
/*     */ import org.bukkit.event.entity.EntityDeathEvent;
/*     */ import org.bukkit.event.inventory.CraftItemEvent;
/*     */ import org.bukkit.event.inventory.InventoryClickEvent;
/*     */ import org.bukkit.event.player.PlayerAdvancementDoneEvent;
/*     */ import org.bukkit.event.player.PlayerInteractEvent;
/*     */ import org.bukkit.event.player.PlayerRespawnEvent;
/*     */ import org.bukkit.event.player.PlayerStatisticIncrementEvent;
/*     */ import org.bukkit.event.world.StructureGrowEvent;
/*     */ import org.bukkit.inventory.ItemStack;
/*     */ import org.bukkit.persistence.PersistentDataType;
/*     */ import org.bukkit.plugin.Plugin;
/*     */ import org.mnu.style_mnu.Style_mnu;
/*     */ import org.mnu.style_mnu.data.PlayerData;
/*     */ import org.mnu.style_mnu.manager.TitleManager;
/*     */ 
/*     */ 
/*     */ 
/*     */ public class PlayerActivityListener
/*     */   implements Listener
/*     */ {
/*     */   private final Style_mnu plugin;
/*     */   private final TitleManager titleManager;
/*  44 */   private final List<Material> LEATHER_ARMORS = Arrays.asList(new Material[] { Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS, Material.LEATHER_HORSE_ARMOR });
/*     */ 
/*     */   
/*  47 */   private final Set<Material> DWARF_BLOCKS = (Set<Material>)Stream.<Material>of(new Material[] { Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE, Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE, Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.NETHER_GOLD_ORE, Material.NETHER_QUARTZ_ORE, Material.ANCIENT_DEBRIS
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */       
/*  54 */       }).collect(Collectors.toSet());
/*     */   
/*     */   public PlayerActivityListener(Style_mnu plugin, TitleManager titleManager) {
/*  57 */     this.plugin = plugin;
/*  58 */     this.titleManager = titleManager;
/*     */   }
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onPlayerInteract(PlayerInteractEvent event) {
/*  65 */     if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
/*     */       return;
/*     */     }
/*     */     
/*  69 */     Player player = event.getPlayer();
/*  70 */     Location clickedLocation = event.getClickedBlock().getLocation();
/*     */ 
/*     */     
/*  73 */     for (Map.Entry<String, Map<String, Object>> entry : (Iterable<Map.Entry<String, Map<String, Object>>>)this.plugin.getDataManager().getSpecialLocations().entrySet()) {
/*  74 */       String locationKey = entry.getKey();
/*  75 */       Map<String, Object> locationData = entry.getValue();
/*     */ 
/*     */       
/*  78 */       if (clickedLocation.getWorld().getName().equals(locationData.get("world")) && clickedLocation
/*  79 */         .getBlockX() == ((Integer)locationData.get("x")).intValue() && clickedLocation
/*  80 */         .getBlockY() == ((Integer)locationData.get("y")).intValue() && clickedLocation
/*  81 */         .getBlockZ() == ((Integer)locationData.get("z")).intValue()) {
/*     */         
/*  83 */         this.plugin.getLogger().info("[디버그][" + locationKey + "] 특수 위치 상호작용 감지됨.");
/*     */         
/*  85 */         String titleToAward = (String)locationData.get("title_to_award");
/*     */ 
/*     */         
/*  88 */         if (locationData.containsKey("required_interactions")) {
/*  89 */           PlayerData playerData = this.titleManager.getPlayerData(player.getUniqueId());
/*  90 */           playerData.incrementInteractionCount(locationKey);
/*     */           
/*  92 */           int currentCount = playerData.getInteractionCount(locationKey);
/*  93 */           int requiredCount = ((Integer)locationData.get("required_interactions")).intValue();
/*     */           
/*  95 */           this.plugin.getLogger().info("[디버그][" + locationKey + "] " + player.getName() + "님의 상호작용 횟수: " + currentCount + "/" + requiredCount);
/*     */           
/*  97 */           if (currentCount >= requiredCount) {
/*  98 */             this.titleManager.awardTitle(player, titleToAward);
/*     */           }
/*     */           
/*     */           break;
/*     */         } 
/* 103 */         event.setCancelled(true);
/* 104 */         this.titleManager.openSpecialBoxGui(player, locationKey);
/*     */         break;
/*     */       } 
/*     */     } 
/*     */   }
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onCustomGuiClick(InventoryClickEvent event) {
/* 114 */     if (!event.getView().getTitle().equals("특별한 상자")) {
/*     */       return;
/*     */     }
/*     */     
/* 118 */     event.setCancelled(true);
/*     */     
/* 120 */     ItemStack clickedItem = event.getCurrentItem();
/* 121 */     if (clickedItem == null || clickedItem.getType() != Material.PAPER) {
/*     */       return;
/*     */     }
/*     */     
/* 125 */     Player player = (Player)event.getWhoClicked();
/*     */ 
/*     */     
/* 128 */     NamespacedKey key = new NamespacedKey((Plugin)this.plugin, "title_to_award");
/* 129 */     if (clickedItem.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.STRING)) {
/* 130 */       String titleToAward = (String)clickedItem.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
/*     */       
/* 132 */       this.plugin.getLogger().info("[디버그] 교환권 클릭 감지! '" + titleToAward + "' 칭호 부여 시도.");
/*     */ 
/*     */       
/* 135 */       this.titleManager.awardTitle(player, titleToAward);
/* 136 */       player.closeInventory();
/*     */     } 
/*     */   }
/*     */ 
/*     */ 
/*     */ 
/*     */   
/*     */   @EventHandler
/*     */   public void onCraftItem(CraftItemEvent event) {
/* 145 */     if (!(event.getWhoClicked() instanceof Player))
/*     */       return; 
/* 147 */     ItemStack craftedItem = event.getCurrentItem();
/* 148 */     if (craftedItem == null || !this.LEATHER_ARMORS.contains(craftedItem.getType())) {
/*     */       return;
/*     */     }
/*     */     
/* 152 */     boolean hasDye = false;
/* 153 */     for (ItemStack ingredient : event.getInventory().getMatrix()) {
/* 154 */       if (ingredient != null && ingredient.getType().name().endsWith("_DYE")) {
/* 155 */         hasDye = true;
/*     */         
/*     */         break;
/*     */       } 
/*     */     } 
/* 160 */     if (hasDye) {
/* 161 */       Player player = (Player)event.getWhoClicked();
/* 162 */       PlayerData playerData = this.titleManager.getPlayerData(player.getUniqueId());
/* 163 */       playerData.incrementDyeCount();
/* 164 */       this.plugin.getLogger().info("[디버그][밀레시안] " + player.getName() + " 염색 횟수: " + playerData.getDyeCount());
/* 165 */       if (playerData.getDyeCount() >= 10) {
/* 166 */         this.titleManager.awardTitle(player, "밀레시안");
/*     */       }
/*     */     } 
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onStatisticIncrement(PlayerStatisticIncrementEvent event) {
/* 173 */     Player player = event.getPlayer();
/* 174 */     Statistic statistic = event.getStatistic();
/* 175 */     int newValue = event.getNewValue();
/*     */     
/* 177 */     if (statistic == Statistic.MOB_KILLS && newValue >= 100) {
/* 178 */       this.plugin.getLogger().info("[디버그][몬스터학살자] " + player.getName() + " 몹 처치: " + newValue);
/* 179 */       this.titleManager.awardTitle(player, "몬스터학살자");
/*     */     } 
/* 181 */     if (statistic == Statistic.KILL_ENTITY && event.getEntityType() == EntityType.CREEPER && newValue >= 100) {
/* 182 */       this.plugin.getLogger().info("[디버그][킬러퀸] " + player.getName() + " 크리퍼 처치: " + newValue);
/* 183 */       this.titleManager.awardTitle(player, "킬러퀸");
/*     */     } 
/* 185 */     if (statistic == Statistic.USE_ITEM && event.getMaterial() == Material.TOTEM_OF_UNDYING && newValue >= 5) {
/* 186 */       this.plugin.getLogger().info("[디버그][리인카네이션] " + player.getName() + " 토템 사용: " + newValue);
/* 187 */       this.titleManager.awardTitle(player, "리인카네이션");
/*     */     } 
/* 189 */     if (statistic == Statistic.DEATHS && newValue >= 50) {
/* 190 */       this.plugin.getLogger().info("[디버그][마이데이] " + player.getName() + " 죽은 횟수: " + newValue);
/* 191 */       this.titleManager.awardTitle(player, "마이데이");
/*     */     } 
/*     */     
/* 194 */     if (statistic == Statistic.JUMP && newValue >= 3000) {
/* 195 */       this.plugin.getLogger().info("[디버그][점프킹] " + player.getName() + " 점프 횟수: " + newValue);
/* 196 */       this.titleManager.awardTitle(player, "점프킹");
/*     */     } 
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onEntityDeath(EntityDeathEvent event) {
/* 202 */     if (!(event.getEntity() instanceof org.bukkit.entity.Monster) || event.getEntity().getKiller() == null) {
/*     */       return;
/*     */     }
/* 205 */     Player killer = event.getEntity().getKiller();
/* 206 */     ItemStack weapon = killer.getInventory().getItemInMainHand();
/* 207 */     if (weapon == null || weapon.getType() == Material.AIR) {
/* 208 */       PlayerData playerData = this.titleManager.getPlayerData(killer.getUniqueId());
/* 209 */       playerData.incrementBareHandKillCount();
/* 210 */       if (playerData.getBareHandKillCount() >= 50) {
/* 211 */         this.titleManager.awardTitle(killer, "베어그릴스");
/*     */       }
/*     */     } 
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onBlockBreak(BlockBreakEvent event) {
/* 218 */     Player player = event.getPlayer();
/* 219 */     PlayerData playerData = this.titleManager.getPlayerData(player.getUniqueId());
/*     */     
/* 221 */     if (this.DWARF_BLOCKS.contains(event.getBlock().getType())) {
/* 222 */       playerData.incrementDwarfBlockCount();
/* 223 */       if (playerData.getDwarfBlockCount() >= 1500) {
/* 224 */         this.titleManager.awardTitle(player, "드워프");
/*     */       }
/*     */     } 
/*     */     
/* 228 */     if (event.getBlock().getBlockData() instanceof Ageable) {
/* 229 */       Ageable crop = (Ageable)event.getBlock().getBlockData();
/* 230 */       if (crop.getAge() == crop.getMaximumAge()) {
/* 231 */         playerData.incrementHarvestCount();
/* 232 */         if (playerData.getHarvestCount() >= 250) {
/* 233 */           this.titleManager.awardTitle(player, "농사꾼");
/*     */         }
/* 235 */         if (playerData.getOwnedTitles().contains("메짱") && event.getBlock().getType() == Material.WHEAT) {
/* 236 */           playerData.incrementWheatHarvestCount();
/* 237 */           if (playerData.getWheatHarvestCount() >= 100) {
/* 238 */             this.titleManager.awardTitle(player, "쌀숭이");
/* 239 */             if (!this.plugin.getDataManager().isFirstSsalSungClaimed()) {
/* 240 */               this.plugin.getDataManager().setFirstSsalSungClaimed();
/* 241 */               this.titleManager.awardTitle(player, "최초의쌀숭이");
/*     */             } 
/*     */           } 
/*     */         } 
/*     */       } 
/*     */     } 
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onStructureGrow(StructureGrowEvent event) {
/* 251 */     if (event.getPlayer() != null) {
/* 252 */       TreeType species = event.getSpecies();
/* 253 */       if (species != TreeType.CHORUS_PLANT && species != TreeType.RED_MUSHROOM && species != TreeType.BROWN_MUSHROOM) {
/* 254 */         Player player = event.getPlayer();
/* 255 */         PlayerData playerData = this.titleManager.getPlayerData(player.getUniqueId());
/* 256 */         playerData.incrementTreeGrowCount();
/* 257 */         if (playerData.getTreeGrowCount() >= 75) {
/* 258 */           this.titleManager.awardTitle(player, "엘프");
/*     */         }
/*     */       } 
/*     */     } 
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
/* 266 */     Player player = event.getPlayer();
/* 267 */     Advancement advancement = event.getAdvancement();
/* 268 */     if (advancement.getKey().equals(NamespacedKey.minecraft("story/enter_the_nether"))) {
/* 269 */       this.titleManager.awardTitle(player, "네더탐험가");
/*     */     }
/*     */   }
/*     */   
/*     */   @EventHandler
/*     */   public void onPlayerRespawn(PlayerRespawnEvent event) {
/* 275 */     Player player = event.getPlayer();
/* 276 */     this.plugin.getServer().getScheduler().runTaskLater((Plugin)this.plugin, () -> this.titleManager.updateArmorStand(player), 2L);
/*     */   }
/*     */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\listener\PlayerActivityListener.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */