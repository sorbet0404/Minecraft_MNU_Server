//package org.mnu.jobPlugin;
//
//import net.kyori.adventure.text.Component;
//import net.kyori.adventure.text.format.NamedTextColor;
//import org.bukkit.*;
//import org.bukkit.attribute.Attribute;
//import org.bukkit.attribute.AttributeInstance;
//import org.bukkit.block.Block;
//import org.bukkit.block.data.Ageable;
//import org.bukkit.block.data.BlockData;
//import org.bukkit.entity.*;
//import org.bukkit.event.EventHandler;
//import org.bukkit.event.Listener;
//import org.bukkit.event.block.Action;
//import org.bukkit.event.block.BlockBreakEvent;
//import org.bukkit.event.entity.EntityDamageByEntityEvent;
//import org.bukkit.event.entity.EntityDamageEvent;
//import org.bukkit.event.entity.EntityShootBowEvent;
//import org.bukkit.event.entity.ProjectileHitEvent;
//import org.bukkit.event.player.PlayerAnimationEvent;
//import org.bukkit.event.player.PlayerAnimationType;
//import org.bukkit.event.player.PlayerInteractEvent;
//import org.bukkit.event.player.PlayerToggleSneakEvent;
//import org.bukkit.inventory.ItemStack;
//import org.bukkit.metadata.FixedMetadataValue;
//import org.bukkit.potion.PotionEffect;
//import org.bukkit.potion.PotionEffectType;
//import org.bukkit.scheduler.BukkitRunnable;
//import org.bukkit.scheduler.BukkitTask;
//import org.bukkit.util.RayTraceResult;
//import org.bukkit.util.Vector;
//
//import java.util.*;
//import java.util.function.Predicate;
//
//public class JobAbilityListener implements Listener {
//
//    private final JobPlugin plugin;
//    private final Random random = new Random();
//
//    // ─── 검객 관련 ───
//    private final Map<UUID, Long> lastAttackTime = new HashMap<>();
//    private final Map<UUID, BukkitTask> comboTasks = new HashMap<>();
//    private final Map<UUID, Long> lastGaleSlashTime = new HashMap<>();
//    private final Map<UUID, Long> lastSwordWaveTime = new HashMap<>();
//    private final Map<UUID, Long> lastSwordZoneTime = new HashMap<>();
//    private final Set<UUID> activeSwordZone = new HashSet<>();
//    private final Map<UUID, BukkitTask> zoneTasks = new HashMap<>();
//
//    // ─── 궁수, 도둑, 바바리안 등 기존 필드 그대로 유지 ───
//    private final Map<UUID, Long> lastArrowBombTime = new HashMap<>();
//    private final Map<UUID, Long> lastThunderSlamTime = new HashMap<>();
//    private final Set<UUID> isUsingActiveSkill = new HashSet<>();
//    private final Map<UUID, Integer> archerNormalAttackCount = new HashMap<>();
//    private final Set<UUID> arrowBombImmunity = new HashSet<>();
//    private final Map<UUID, BukkitTask> thiefSneakTasks = new HashMap<>();
//    private final Map<UUID, Long> lastInvisibilityTime = new HashMap<>();
//    private final Map<UUID, Long> lastShadowStrikeTime = new HashMap<>();
//
//    public JobAbilityListener(JobPlugin plugin) {
//        this.plugin = plugin;
//    }
//
//    @EventHandler
//    public void onEntityShootBow(EntityShootBowEvent event) {
//        if (!(event.getEntity() instanceof Player)) return;
//        Player player = (Player) event.getEntity();
//        UUID playerUUID = player.getUniqueId();
//        String jobData = plugin.getPlayerJobs().get(player.getUniqueId());
//
//        if (jobData != null && jobData.startsWith("궁수")) {
//            int currentCount = archerNormalAttackCount.getOrDefault(playerUUID, 0);
//            if (currentCount >= 3) {
//                archerNormalAttackCount.remove(playerUUID);
//                if (event.getProjectile() instanceof Arrow) {
//                    Arrow arrow = (Arrow) event.getProjectile();
//                    arrow.setDamage(20.0);
//                    player.getWorld().spawnParticle(Particle.CRIT, arrow.getLocation(), 20, 0.2, 0.2, 0.2);
//                    player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1.0f, 0.5f);
//                    player.sendActionBar(Component.text("강화 사격!", NamedTextColor.GOLD));
//                }
//            } else {
//                archerNormalAttackCount.put(playerUUID, currentCount + 1);
//                player.sendActionBar(Component.text("공격 충전: " + (currentCount + 1) + "/4", NamedTextColor.GRAY));
//            }
//        }
//    }
//
//    @EventHandler
//    public void onProjectileHit(ProjectileHitEvent event) {
//        if (event.getEntity() instanceof Arrow && event.getEntity().hasMetadata("arrow_bomb")) {
//            Arrow arrow = (Arrow) event.getEntity();
//            handleArrowBombImpact(arrow);
//        }
//    }
//
//    @EventHandler
//    public void onPlayerDamage(EntityDamageEvent event) {
//        if (!(event.getEntity() instanceof Player)) return;
//        Player player = (Player) event.getEntity();
//        if (arrowBombImmunity.contains(player.getUniqueId())) {
//            if (event.getCause() == DamageCause.ENTITY_EXPLOSION || event.getCause() == DamageCause.BLOCK_EXPLOSION || event.getCause() == DamageCause.FALL) {
//                event.setCancelled(true);
//            }
//        }
//    }
//
//    @EventHandler
//    public void onPlayerAnimate(PlayerAnimationEvent event) {
//        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
//        Player player = event.getPlayer();
//        String jobData = plugin.getPlayerJobs().get(player.getUniqueId());
//        if (jobData == null) return;
//        if (jobData.startsWith("검객")) handleGaleSlash(player);
//        if (jobData.startsWith("바바리안")) handleThunderSlam(player);
//        if (jobData.startsWith("도둑")) handleShadowStrike(player);
//    }
//
//    @EventHandler
//    public void onPlayerInteract(PlayerInteractEvent event) {
//        Player player = event.getPlayer();
//        String jobData = plugin.getPlayerJobs().get(player.getUniqueId());
//        if (jobData == null) return;
//        if (jobData.startsWith("궁수")) {
//            if (player.getInventory().getItemInMainHand().getType() == Material.BOW) {
//                // [수정] 발동 조건을 더 명확하게 변경
//                if ((event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) && player.isSneaking()) {
//                    handleArrowBomb(player);
//                    event.setCancelled(true);
//                }
//            }
//        }
//    }
//
//    @EventHandler
//    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
//        Player player = event.getPlayer();
//        UUID playerUUID = player.getUniqueId();
//        String jobData = plugin.getPlayerJobs().get(playerUUID);
//        if (jobData != null && jobData.startsWith("도둑")) {
//            if (event.isSneaking()) {
//                long currentTime = System.currentTimeMillis();
//                long cooldown = 5000;
//                if (lastInvisibilityTime.getOrDefault(playerUUID, 0L) + cooldown > currentTime) {
//                    displayCooldownTimer(player, lastInvisibilityTime.get(playerUUID), cooldown, "은신");
//                    return;
//                }
//                BukkitTask sneakTask = new BukkitRunnable() {
//                    @Override
//                    public void run() {
//                        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 1, false, false));
//                        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 1, false, false));
//                        player.playSound(player.getLocation(), Sound.ENTITY_CAT_PURR, 0.5f, 2.0f);
//                    }
//                }.runTaskLater(plugin, 20L);
//                thiefSneakTasks.put(playerUUID, sneakTask);
//            } else {
//                cancelSneakTask(player);
//            }
//        }
//    }
//
//    private void handleGaleSlash(Player player) {
//        UUID playerUUID = player.getUniqueId();
//        long currentTime = System.currentTimeMillis();
//        long cooldown = 1000;
//        if (lastGaleSlashTime.getOrDefault(playerUUID, 0L) + cooldown > currentTime) {
//            displayCooldownTimer(player, lastGaleSlashTime.get(playerUUID), cooldown, "질풍참");
//            return;
//        }
//        if (player.isSneaking() && player.getInventory().getItemInMainHand().getType().name().endsWith("_SWORD")) {
//            lastGaleSlashTime.put(playerUUID, currentTime);
//            Bukkit.getScheduler().runTaskLater(plugin, () -> {
//                Player p = Bukkit.getPlayer(playerUUID);
//                if (p != null) p.sendActionBar(Component.text("질풍참 사용 가능!", NamedTextColor.YELLOW));
//            }, cooldown / 50);
//            Vector direction = player.getLocation().getDirection().normalize().multiply(2.0);
//            direction.setY(0.1);
//            player.setVelocity(direction);
//            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1, 1.5f);
//            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, player.getLocation().add(0, 1, 0), 1);
//            AttributeInstance attackDamageAttr = player.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
//            double baseDamage = (attackDamageAttr != null) ? attackDamageAttr.getValue() : 1.0;
//            double comboMultiplier = 1.0;
//            if (lastAttackTime.containsKey(playerUUID) && System.currentTimeMillis() - lastAttackTime.get(playerUUID) < 3000) {
//                comboMultiplier = 1.2;
//            }
//            double skillMultiplier = 1.5;
//            double skillDamage = (baseDamage * comboMultiplier) * skillMultiplier;
//            isUsingActiveSkill.add(playerUUID);
//            Location playerLoc = player.getLocation();
//            Vector playerDir = playerLoc.getDirection().setY(0).normalize();
//            Vector rightDir = playerDir.clone().crossProduct(new Vector(0, 1, 0));
//            for (Entity entity : player.getNearbyEntities(7, 4, 7)) {
//                if (entity instanceof LivingEntity && !entity.equals(player)) {
//                    Vector toEntity = entity.getLocation().toVector().subtract(playerLoc.toVector());
//                    if (Math.abs(toEntity.getY()) > 2) continue;
//                    double forwardDist = toEntity.dot(playerDir);
//                    if (forwardDist < 0 || forwardDist > 6) continue;
//                    double sidewaysDist = toEntity.dot(rightDir);
//                    if (Math.abs(sidewaysDist) > 1.5) continue;
//                    ((LivingEntity) entity).damage(skillDamage, player);
//                }
//            }
//            Bukkit.getScheduler().runTaskLater(plugin, () -> isUsingActiveSkill.remove(playerUUID), 1L);
//        }
//    }
//
//    private void handleThunderSlam(Player player) {
//        UUID playerUUID = player.getUniqueId();
//        long currentTime = System.currentTimeMillis();
//        long cooldown = 4000;
//        if (player.isSneaking() && player.getInventory().getItemInMainHand().getType().name().endsWith("_AXE")) {
//            if (lastThunderSlamTime.getOrDefault(playerUUID, 0L) + cooldown > currentTime) {
//                displayCooldownTimer(player, lastThunderSlamTime.get(playerUUID), cooldown, "천둥 강타");
//                return;
//            }
//            Location targetCenter = null;
//            Predicate<Entity> filter = e -> e instanceof LivingEntity && !e.equals(player);
//            RayTraceResult entityResult = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getLocation().getDirection(), 5, filter);
//            if (entityResult != null && entityResult.getHitEntity() != null) {
//                targetCenter = entityResult.getHitEntity().getLocation().getBlock().getLocation();
//            } else {
//                Block targetBlock = player.getTargetBlock(null, 5);
//                if (targetBlock != null && targetBlock.getType() != Material.AIR) {
//                    targetCenter = targetBlock.getLocation();
//                }
//            }
//            if (targetCenter == null) {
//                player.sendActionBar(Component.text("대상이 너무 멉니다.", NamedTextColor.GRAY));
//                return;
//            }
//            lastThunderSlamTime.put(playerUUID, currentTime);
//            Bukkit.getScheduler().runTaskLater(plugin, () -> {
//                Player p = Bukkit.getPlayer(playerUUID);
//                if (p != null) p.sendActionBar(Component.text("천둥 강타 사용 가능!", NamedTextColor.YELLOW));
//            }, cooldown / 50);
//            player.getWorld().playSound(targetCenter, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
//            player.getWorld().spawnParticle(Particle.EXPLOSION, targetCenter, 1);
//            showSkillArea(targetCenter);
//            AttributeInstance attackDamageAttr = player.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
//            double baseDamage = (attackDamageAttr != null) ? attackDamageAttr.getValue() : 1.0;
//            double passiveMultiplier = 1.2;
//            double skillMultiplier = 1.5;
//            double skillDamage = (baseDamage * passiveMultiplier) * skillMultiplier;
//            isUsingActiveSkill.add(playerUUID);
//            for (Entity entity : targetCenter.getWorld().getNearbyEntities(targetCenter, 2.0, 2.0, 2.0)) {
//                if (entity instanceof LivingEntity && !entity.equals(player)) {
//                    if (entity.getLocation().distance(targetCenter) <= 2.0) {
//                        LivingEntity target = (LivingEntity) entity;
//                        target.damage(skillDamage, player);
//                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 255, true));
//                    }
//                }
//            }
//            Bukkit.getScheduler().runTaskLater(plugin, () -> isUsingActiveSkill.remove(playerUUID), 1L);
//        }
//    }
//
//    private void handleArrowBomb(Player player) {
//        UUID playerUUID = player.getUniqueId();
//        long currentTime = System.currentTimeMillis();
//        long cooldown = 200;
//        if (lastArrowBombTime.getOrDefault(playerUUID, 0L) + cooldown > currentTime) {
//            displayCooldownTimer(player, lastArrowBombTime.get(playerUUID), cooldown, "애로우 봄");
//            return;
//        }
//        if (!hasAndConsumeArrow(player)) {
//            player.sendMessage(Component.text("화살이 부족합니다.", NamedTextColor.RED));
//            return;
//        }
//        lastArrowBombTime.put(playerUUID, currentTime);
//        Bukkit.getScheduler().runTaskLater(plugin, () -> {
//            Player p = Bukkit.getPlayer(playerUUID);
//            if (p != null) p.sendActionBar(Component.text("애로우 봄 사용 가능!", NamedTextColor.YELLOW));
//        }, cooldown / 50);
//
//        Arrow arrow = player.launchProjectile(Arrow.class, player.getLocation().getDirection().multiply(1.5));
//        arrow.setMetadata("arrow_bomb", new FixedMetadataValue(plugin, true));
//
//        applyParticleTrail(arrow, Particle.LAVA, 1);
//    }
//
//    private void handleShadowStrike(Player player) {
//        UUID playerUUID = player.getUniqueId();
//        long currentTime = System.currentTimeMillis();
//        long cooldown = 5000;
//        if (player.isSneaking()) {
//            if (lastShadowStrikeTime.getOrDefault(playerUUID, 0L) + cooldown > currentTime) {
//                displayCooldownTimer(player, lastShadowStrikeTime.get(playerUUID), cooldown, "그림자 습격");
//                return;
//            }
//            LivingEntity closestTarget = null;
//            double closestDistance = Double.MAX_VALUE;
//            for (Entity entity : player.getNearbyEntities(7, 7, 7)) {
//                if (entity instanceof LivingEntity && !entity.equals(player)) {
//                    double distance = player.getLocation().distance(entity.getLocation());
//                    if (distance < closestDistance) {
//                        closestDistance = distance;
//                        closestTarget = (LivingEntity) entity;
//                    }
//                }
//            }
//            if (closestTarget != null) {
//                lastShadowStrikeTime.put(playerUUID, currentTime);
//
//                // ✅ target.getLocation() 수정 → clone() 사용
//                Location targetLoc = closestTarget.getLocation().clone();
//                Vector targetDir = targetLoc.getDirection().normalize();
//
//                // ✅ 뒤쪽 좌표로 정확히 순간이동
//                Location teleportLoc = targetLoc.add(targetDir.multiply(-1.5));
//                teleportLoc.setDirection(targetDir);
//
//                player.teleport(teleportLoc);
//                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.5f);
//                player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation(), 20, 0.2, 0.5, 0.2);
//
//                AttributeInstance attackDamageAttr = player.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
//                double baseDamage = (attackDamageAttr != null) ? attackDamageAttr.getValue() : 1.0;
//                double skillDamage = baseDamage * 1.7; // ✅ 170% 데미지
//                isUsingActiveSkill.add(playerUUID);
//
//                closestTarget.damage(skillDamage, player);
//
//                Bukkit.getScheduler().runTaskLater(plugin, () -> isUsingActiveSkill.remove(playerUUID), 1L);
//                Bukkit.getScheduler().runTaskLater(plugin, () -> {
//                    Player p = Bukkit.getPlayer(playerUUID);
//                    if (p != null) p.sendActionBar(Component.text("그림자 습격 사용 가능!", NamedTextColor.YELLOW));
//                }, cooldown / 50);
//            } else {
//                player.sendActionBar(Component.text("주변에 대상이 없습니다.", NamedTextColor.GRAY));
//            }
//        }
//    }
//
//    private void handleArrowBombImpact(Arrow arrow) {
//        if(!(arrow.getShooter() instanceof Player)) return;
//        Player shooter = (Player) arrow.getShooter();
//        UUID shooterUUID = shooter.getUniqueId();
//        arrowBombImmunity.add(shooterUUID);
//        Location hitLocation = arrow.getLocation();
//        hitLocation.getWorld().createExplosion(arrow.getLocation(), 2.0f, false, false);
//        arrow.remove();
//        Bukkit.getScheduler().runTaskLater(plugin, () -> arrowBombImmunity.remove(shooterUUID), 20L);
//    }
//
//    private void cancelSneakTask(Player player) {
//        UUID playerUUID = player.getUniqueId();
//        if (thiefSneakTasks.containsKey(playerUUID)) {
//            thiefSneakTasks.get(playerUUID).cancel();
//            thiefSneakTasks.remove(playerUUID);
//        }
//        if (player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
//            lastInvisibilityTime.put(playerUUID, System.currentTimeMillis());
//        }
//        player.removePotionEffect(PotionEffectType.INVISIBILITY);
//        player.removePotionEffect(PotionEffectType.SPEED);
//    }
//
//    private void applyParticleTrail(Arrow arrow, Particle particle, int count) {
//        new BukkitRunnable() {
//            @Override
//            public void run() {
//                if (arrow.isDead() || arrow.isOnGround()) {
//                    this.cancel();
//                    return;
//                }
//                arrow.getWorld().spawnParticle(particle, arrow.getLocation(), count, 0, 0, 0, 0);
//            }
//        }.runTaskTimer(plugin, 0L, 1L);
//    }
//
//    private boolean hasAndConsumeArrow(Player player) {
//        for (ItemStack item : player.getInventory().getContents()) {
//            if (item != null && (item.getType() == Material.ARROW || item.getType() == Material.SPECTRAL_ARROW || item.getType() == Material.TIPPED_ARROW)) {
//                item.setAmount(item.getAmount() - 1);
//                return true;
//            }
//        }
//        return false;
//    }
//
//    private void showSkillArea(Location center) {
//        List<Block> changedBlocks = new ArrayList<>();
//        Map<Block, BlockData> originalBlocks = new HashMap<>();
//        for (int x = -1; x <= 1; x++) {
//            for (int y = 0; y <= 1; y++) {
//                for (int z = -1; z <= 1; z++) {
//                    Block block = center.clone().add(x, y, z).getBlock();
//                    if (!block.isPassable()) {
//                        changedBlocks.add(block);
//                        originalBlocks.put(block, block.getBlockData());
//                        block.setType(Material.RED_STAINED_GLASS);
//                    }
//                }
//            }
//        }
//        Bukkit.getScheduler().runTaskLater(plugin, () -> {
//            for (Block block : changedBlocks) {
//                if (originalBlocks.containsKey(block)) {
//                    block.setBlockData(originalBlocks.get(block));
//                }
//            }
//        }, 10L);
//    }
//
//    @EventHandler
//    public void onPlayerAttack(EntityDamageByEntityEvent event) {
//        Entity damager = event.getDamager();
//        Player player = null;
//        if (damager instanceof Player) player = (Player) damager;
//        else if (damager instanceof Projectile && ((Projectile) damager).getShooter() instanceof Player) {
//            player = (Player) ((Projectile) damager).getShooter();
//        }
//        if (player == null) return;
//
//        UUID playerUUID = player.getUniqueId();
//        String jobData = plugin.getPlayerJobs().get(playerUUID);
//        if (jobData == null) return;
//
//        if (jobData.startsWith("도둑")) {
//            // [수정] 급습 데미지를 170%로 명확하게 수정
//            if (player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
//                event.setDamage(event.getDamage() * 1.7);
//                player.getWorld().spawnParticle(Particle.CRIT, event.getEntity().getLocation().add(0, 1, 0), 30);
//                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 1.2f);
//                cancelSneakTask(player);
//            } else {
//                event.setDamage(event.getDamage() * 0.85);
//            }
//        }
//
//        if (isUsingActiveSkill.contains(playerUUID)) return;
//
//        if (jobData.startsWith("바바리안")) {
//            if (player.getInventory().getItemInMainHand().getType().toString().endsWith("_AXE")) {
//                event.setDamage(event.getDamage() * 1.2);
//            }
//        }
//        if (jobData.startsWith("검객")) {
//            if (player.getInventory().getItemInMainHand().getType().name().endsWith("_SWORD")) {
//                if (lastAttackTime.containsKey(playerUUID) && System.currentTimeMillis() - lastAttackTime.get(playerUUID) < 3000) {
//                    event.setDamage(event.getDamage() * 1.2);
//                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.5f);
//                }
//                lastAttackTime.put(playerUUID, System.currentTimeMillis());
//                startComboTimer(player);
//            }
//        }
//        displayDamage(player, event.getFinalDamage());
//    }
//
//    @EventHandler
//    public void onBlockBreak(BlockBreakEvent event) {
//        Player player = event.getPlayer();
//        String jobData = plugin.getPlayerJobs().get(player.getUniqueId());
//        if (jobData == null) return;
//        if (jobData.contains("광부")) {
//            Block brokenBlock = event.getBlock();
//            if (brokenBlock.getType().toString().contains("_ORE")) {
//                if (random.nextDouble() < 0.20) {
//                    Collection<ItemStack> drops = brokenBlock.getDrops(player.getInventory().getItemInMainHand());
//                    for (ItemStack drop : drops) brokenBlock.getWorld().dropItemNaturally(brokenBlock.getLocation(), drop);
//                    player.sendMessage("§b광맥 발견! §7(아이템 추가 드랍)");
//                }
//            }
//        }
//        if (jobData.contains("농부")) {
//            Block brokenBlock = event.getBlock();
//            if (brokenBlock.getBlockData() instanceof Ageable) {
//                Ageable ageable = (Ageable) brokenBlock.getBlockData();
//                if (ageable.getAge() == ageable.getMaximumAge()) {
//                    if (random.nextDouble() < 0.30) {
//                        Collection<ItemStack> drops = brokenBlock.getDrops(player.getInventory().getItemInMainHand());
//                        for (ItemStack drop : drops) brokenBlock.getWorld().dropItemNaturally(brokenBlock.getLocation(), drop);
//                        player.sendMessage("§a풍년의 기운! §7(수확물 2배)");
//                    }
//                }
//            }
//        }
//    }
//
//    private void displayDamage(Player player, double damage) {
//        String damageString = String.format("%.2f", damage);
//        Component damageMessage = Component.text("⚔ 데미지: ", NamedTextColor.WHITE)
//                .append(Component.text(damageString, NamedTextColor.RED))
//                .append(Component.text(" ❤", NamedTextColor.WHITE));
//        player.sendActionBar(damageMessage);
//    }
//
//    private void displayCooldownTimer(Player player, long lastUsedTime, long cooldown, String skillName) {
//        long timePassed = System.currentTimeMillis() - lastUsedTime;
//        long remainingTime = cooldown - timePassed;
//        String remainingSeconds = String.format("%.1f", remainingTime / 1000.0);
//        String prefix = skillName + " 재사용 대기중 (" + remainingSeconds + "초): ";
//        player.sendActionBar(createTimerBar(remainingTime, cooldown, prefix, NamedTextColor.RED, NamedTextColor.DARK_GRAY));
//    }
//
//    private void startComboTimer(Player player) {
//        if (comboTasks.containsKey(player.getUniqueId())) comboTasks.get(player.getUniqueId()).cancel();
//        long cooldown = 3000;
//        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
//            long timePassed = System.currentTimeMillis() - lastAttackTime.get(player.getUniqueId());
//            long remainingTime = cooldown - timePassed;
//            if (remainingTime <= 0) {
//                if (comboTasks.containsKey(player.getUniqueId())) {
//                    comboTasks.get(player.getUniqueId()).cancel();
//                    comboTasks.remove(player.getUniqueId());
//                    player.sendActionBar(Component.text("연격 종료", NamedTextColor.GRAY));
//                }
//                return;
//            }
//            player.sendActionBar(createTimerBar(remainingTime, cooldown, "연격: ", NamedTextColor.GREEN, NamedTextColor.GRAY));
//        }, 0L, 1L);
//        comboTasks.put(player.getUniqueId(), task);
//    }
//
//    private Component createTimerBar(long remainingTime, long totalDuration, String prefix, NamedTextColor activeColor, NamedTextColor inactiveColor) {
//        int totalBlocks = 10;
//        double ratio = Math.max(0, (double) remainingTime / totalDuration);
//        int activeBlocks = (int) (totalBlocks * ratio);
//        int inactiveBlocks = totalBlocks - activeBlocks;
//        Component timerComponent = Component.text(prefix, NamedTextColor.WHITE);
//        if (activeBlocks > 0) timerComponent = timerComponent.append(Component.text("■".repeat(activeBlocks), activeColor));
//        if (inactiveBlocks > 0) timerComponent = timerComponent.append(Component.text("■".repeat(inactiveBlocks), inactiveColor));
//        return timerComponent;
//    }
//}