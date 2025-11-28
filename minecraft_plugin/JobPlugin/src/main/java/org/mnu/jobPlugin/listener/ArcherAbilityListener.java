package org.mnu.jobPlugin.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.PlayerMode;
import org.mnu.jobPlugin.api.SkillUtils;
import org.mnu.jobPlugin.ui.DamageBoard;

import java.text.DecimalFormat;
import java.util.*;

public class ArcherAbilityListener implements Listener {

    private final JobPlugin plugin;
    public ArcherAbilityListener(JobPlugin plugin) { this.plugin = plugin; }

    // =========================
    // 설정
    // =========================
    // 관통 사격
    private static final double PENETRATE_RANGE = 10.0;
    private static final double PENETRATE_WIDTH = 0.6;
    private static final double PENETRATE_MULT  = 1.4;   // 표시/실제 배율
    private static final int    PENETRATE_SLOW_TICKS = 40;
    private static final int    PENETRATE_CD_MS = 4000;

    // 애로우 봄
    private static final double BOMB_RADIUS = 3.0;
    private static final double BOMB_MULT   = 2.7;
    private static final int    BOMB_CD_MS  = 8000;
    private static final int    BOMB_ARROW_COST = 1;
    private static final double BOMB_ARROW_SPEED = 2.8;

    // 에로우 레인 (5x5 격자, 4칸 앞 중심, 7초간 1초마다 전 격자 낙하)
    private static final int    RAINY_CD_MS = 25000;
    private static final int    RAINY_DURATION_TICKS = 20 * 7;
    private static final int    RAINY_TICK_GAP = 20; // 1초
    private static final int    RAINY_GRID_RADIUS = 2; // 중심 ±2 → 5x5
    private static final double RAINY_HEIGHT = 6.0;
    private static final int    RAINY_ARROW_COST = 20; // 필요시 조정

    // 섀도우 스텝 (도약 시작 시 일제사격, 그 뒤 짧은 대시)
    private static final int    STEP_CD_MS = 6000;
    private static final double STEP_DASH_SPEED = 0.60;
    private static final int    STEP_DASH_TICKS = 5;
    private static final double STEP_DASH_UP = 0.05;
    private static final int    STEP_IFRAME_TICKS = 10;
    private static final int    STEP_MAX_SHOTS = 5;

    private static final double PICKUP_PROBABILITY = 0.5;
    private static final double BOW_FULL_CHARGE_DAMAGE = 9.0;

    // =========================
    // 내부 상태
    // =========================
    private final Map<UUID, Long> cdPen = new HashMap<>();
    private final Map<UUID, Long> cdBomb = new HashMap<>();
    private final Map<UUID, Long> cdRain = new HashMap<>();
    private final Map<UUID, Long> cdStep = new HashMap<>();
    private final Random rng = new Random();

    private NamespacedKey keyArrowBomb() { return new NamespacedKey(plugin, "archer_arrow_bomb"); }
    private NamespacedKey keyLeftClickAuto() { return new NamespacedKey(plugin, "archer_auto_shot"); }

    // =========================
    // 유틸
    // =========================
    private boolean isMyJob(Player p) {
        String j = plugin.getPlayerJobs().get(p.getUniqueId());
        return j != null && j.startsWith("궁수");
    }

    private boolean holdingBow(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        if (main == null) return false;
        Material m = main.getType();
        return (m == Material.BOW || m == Material.CROSSBOW);
    }

    private boolean isCreative(Player p) {
        return p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR;
    }

    private double playerWeaponDamage(Player p) {

//        AttributeInstance attr = p.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
//        return (attr != null) ? attr.getValue() : 1.0;
        return 9.0;
    }

    private boolean offCooldown(Map<UUID, Long> map, UUID id, int cdMs) {
        return map.get(id) == null || (System.currentTimeMillis() - map.get(id)) >= cdMs;
    }

    private void stampCooldown(Map<UUID, Long> map, UUID id) { map.put(id, System.currentTimeMillis()); }

    private void actionbar(Player p, String msg, NamedTextColor color) { p.sendActionBar(Component.text(msg, color)); }

    private Location targetGroundFlexible(Player p, int forwardMax, int dropMax) {
        RayTraceResult forward = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), forwardMax, FluidCollisionMode.NEVER, true);
        Location base = (forward != null && forward.getHitPosition() != null)
                ? forward.getHitPosition().toLocation(p.getWorld()).add(0, 0.25, 0)
                : p.getLocation().add(p.getLocation().getDirection().normalize().multiply(6)).add(0, 0.25, 0);

        RayTraceResult down = p.getWorld().rayTraceBlocks(base.clone().add(0, 6, 0), new Vector(0, -1, 0), dropMax, FluidCollisionMode.NEVER, true);
        if (down != null && down.getHitPosition() != null) {
            return down.getHitPosition().toLocation(p.getWorld()).add(0, 0.1, 0);
        }
        return base;
    }

    /** 현재 보유 중인 일반 화살 수 */
    private int countArrows(Player p) {
        if (isCreative(p)) return Integer.MAX_VALUE;
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.ARROW) total += it.getAmount();
        }
        return total;
    }

    /** 일반 화살을 amount 만큼 차감 */
    private void removeArrows(Player p, int amount) {
        if (isCreative(p) || amount <= 0) return;
        int need = amount;
        ItemStack[] inv = p.getInventory().getContents();
        for (int i = 0; i < inv.length && need > 0; i++) {
            ItemStack it = inv[i];
            if (it != null && it.getType() == Material.ARROW) {
                int a = it.getAmount();
                if (a <= need) { need -= a; inv[i] = null; }
                else { it.setAmount(a - need); need = 0; }
            }
        }
        p.getInventory().setContents(inv);
        p.updateInventory();
    }

    /** 간단화된 화살 소비: ARROW만 차감 */
    private boolean consumeArrows(Player p, int amount) {
        if (isCreative(p) || amount <= 0) return true;
        return countArrows(p) >= amount; // 호출부에서 제거 로직 수행
    }

    private void setPickupChance(AbstractArrow arrow, double probability) {
        arrow.setPickupStatus(rng.nextDouble() < probability ? AbstractArrow.PickupStatus.ALLOWED : AbstractArrow.PickupStatus.DISALLOWED);
    }

    private boolean tryAutoFullChargeShot(Player p) {
        if (!consumeArrows(p, 1)) {
            actionbar(p, "화살이 부족합니다!", NamedTextColor.RED);
            return false;
        }
        removeArrows(p, 1);
        AbstractArrow arrow = p.launchProjectile(Arrow.class, p.getEyeLocation().getDirection().normalize().multiply(3.0));
        arrow.setCritical(true);
        arrow.getPersistentDataContainer().set(keyLeftClickAuto(), PersistentDataType.INTEGER, 1);
        setPickupChance(arrow, PICKUP_PROBABILITY);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.0f);
        return true;
    }

    // =========================
    // 입력 처리
    // =========================
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        Player p = e.getPlayer();
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isMyJob(p) || !holdingBow(p)) return;

        boolean isLeft = (a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK);
        boolean isRight = (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK);

        // 우클릭: 활 기본 조작 유지 (관통 사격은 풀차지 발사 이벤트에서 처리)
        if (isRight) {
            if (p.isSneaking()) {
                if (!offCooldown(cdRain, p.getUniqueId(), RAINY_CD_MS)) {
                    SkillUtils.sendCooldownBar(p, "에로우 레인", cdRain.get(p.getUniqueId()), RAINY_CD_MS);
                    return;
                }
                e.setCancelled(true);
                castArrowRain(p);
            } else {
                return; // 기본 활 당기기
            }
        }

        if (isLeft) {
            e.setCancelled(true);
            if (p.isSneaking()) {
                if (offCooldown(cdStep, p.getUniqueId(), STEP_CD_MS)) {
                    castShadowStepDash(p);
                } else {
                    SkillUtils.sendCooldownBar(p, "섀도우 스텝", cdStep.get(p.getUniqueId()), STEP_CD_MS);
                    tryAutoFullChargeShot(p);
                }
            } else {
                // 좌클릭: 애로우 봄
                if (offCooldown(cdBomb, p.getUniqueId(), BOMB_CD_MS)) {
                    castArrowBomb(p);
                } else {
                    SkillUtils.sendCooldownBar(p, "애로우 봄", cdBomb.get(p.getUniqueId()), BOMB_CD_MS);
                    tryAutoFullChargeShot(p);
                }
            }
        }
    }

    // 활 풀차지 발사 시 관통 사격 자동 발동 + 로그 출력
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!isMyJob(p)) return;
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (e.getBow() == null || e.getBow().getType() != Material.BOW) return; // 활만 적용
        if (e.getForce() < 0.99f) return; // 풀차지 체크
        if (!offCooldown(cdPen, p.getUniqueId(), PENETRATE_CD_MS)) return;

        stampCooldown(cdPen, p.getUniqueId());

        World w = p.getWorld();
        Location start = p.getEyeLocation();
        Vector dir = start.getDirection().normalize();
        double dmg = playerWeaponDamage(p) * PENETRATE_MULT;

        List<LivingEntity> hits = new ArrayList<>();
        for (int i = 0; i < (int)(PENETRATE_RANGE / 0.5); i++) {
            Location cur = start.clone().add(dir.clone().multiply(i * 0.5));
            w.spawnParticle(Particle.CRIT, cur, 1, 0, 0, 0, 0);
            for (Entity ent : w.getNearbyEntities(cur, PENETRATE_WIDTH, PENETRATE_WIDTH, PENETRATE_WIDTH)) {
                if (ent instanceof LivingEntity le && !le.equals(p) && !hits.contains(le)) {
                    hits.add(le);
                }
            }
        }

        DecimalFormat df = new DecimalFormat("#.##");
        for (LivingEntity le : hits) {
            le.damage(dmg, p);
            DamageBoard.updateLastDamage(p, dmg);
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PENETRATE_SLOW_TICKS, 0));
            w.playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.7f, 1.2f);

            // ✅ 로그창(채팅)으로 내가 입힌 피해 출력
            String name = (le.getName() != null ? le.getName() : le.getType().name());
            p.sendMessage(Component.text("관통 사격 → " + name + " 에게 " + df.format(dmg) + " 피해", NamedTextColor.AQUA));
        }
        actionbar(p, "관통 사격 (×1.4)!", NamedTextColor.AQUA);
    }

    // =========================
    // 스킬 구현부
    // =========================
    private void castArrowBomb(Player p) {
        if (!consumeArrows(p, BOMB_ARROW_COST)) {
            actionbar(p, "화살이 부족합니다 (필요: " + BOMB_ARROW_COST + ")", NamedTextColor.RED);
            return;
        }
        removeArrows(p, BOMB_ARROW_COST);
        stampCooldown(cdBomb, p.getUniqueId());

        Vector v = p.getEyeLocation().getDirection().normalize().multiply(BOMB_ARROW_SPEED);

        // 즉시 1발
        Arrow arrow1 = p.launchProjectile(Arrow.class, v);
        arrow1.setCritical(true);
        arrow1.setDamage(playerWeaponDamage(p) * BOMB_MULT);
        setPickupChance(arrow1, PICKUP_PROBABILITY);
        arrow1.getPersistentDataContainer().set(keyArrowBomb(), PersistentDataType.INTEGER, 1);

        // 1초 후 추가 1발
        new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline()) return;
                // 추가 발사는 화살이 남아있지 않아도 스킬 지속연출로 발사 (원하면 소비 로직 추가 가능)
                Arrow arrow2 = p.launchProjectile(Arrow.class, v);
                arrow2.setCritical(true);
                arrow2.setDamage(playerWeaponDamage(p) * BOMB_MULT);
                setPickupChance(arrow2, PICKUP_PROBABILITY);
                arrow2.getPersistentDataContainer().set(keyArrowBomb(), PersistentDataType.INTEGER, 1);
            }
        }.runTaskLater(plugin, 20L);

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.5f);
        p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation(), 8, 0.2, 0.2, 0.2, 0.02);
        actionbar(p, "애로우 봄!", NamedTextColor.GOLD);
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow arrow)) return;
        // 애로우 봄에만 반응 (태그 확인)
        Integer tag = arrow.getPersistentDataContainer().get(keyArrowBomb(), PersistentDataType.INTEGER);
        if (tag == null) return;

        Location loc = arrow.getLocation();
        World w = loc.getWorld();
        if (w == null) return;

        Player shooter = (arrow.getShooter() instanceof Player) ? (Player) arrow.getShooter() : null;
        double dmg = (shooter != null ? playerWeaponDamage(shooter) : 3.0) * BOMB_MULT;

        w.spawnParticle(Particle.EXPLOSION, loc, 1);
        w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, loc, 20, 0.6, 0.3, 0.6, 0.01);
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.2f);

        for (Entity ent : w.getNearbyEntities(loc, BOMB_RADIUS, BOMB_RADIUS, BOMB_RADIUS)) {
            if (ent instanceof LivingEntity le && !ent.equals(shooter)) {
                le.damage(dmg, (shooter != null ? shooter : arrow));
                if (shooter != null) DamageBoard.updateLastDamage(shooter, dmg);
            }
        }
        arrow.remove();
    }

    // 에로우 레인: 5x5 격자, 시선 4칸 앞 중심, 7초간 1초마다 격자 전체 낙하
    private void castArrowRain(Player p) {
        if (!consumeArrows(p, RAINY_ARROW_COST)) {
            actionbar(p, "화살이 부족합니다 (필요: " + RAINY_ARROW_COST + ")", NamedTextColor.RED);
            return;
        }
        removeArrows(p, RAINY_ARROW_COST);
        stampCooldown(cdRain, p.getUniqueId());

        World w = p.getWorld();
        Vector dir = p.getLocation().getDirection().normalize();

        // 중심: 시선 방향 4칸 앞, 높이는 지면 보정
        Location baseForward = p.getLocation().clone().add(dir.clone().multiply(4.0));
        Location ground = targetGroundFlexible(p, 6, 24);
        ground.setX(baseForward.getX());
        ground.setZ(baseForward.getZ());

        w.playSound(ground, Sound.ENTITY_ARROW_SHOOT, 1.0f, 0.9f);
        actionbar(p, "에로우 레인!", NamedTextColor.BLUE);

        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline() || t >= RAINY_DURATION_TICKS) { cancel(); return; }
                if (t % RAINY_TICK_GAP == 0) {
                    for (int dx = -RAINY_GRID_RADIUS; dx <= RAINY_GRID_RADIUS; dx++) {
                        for (int dz = -RAINY_GRID_RADIUS; dz <= RAINY_GRID_RADIUS; dz++) {
                            Location spawn = ground.clone().add(dx, RAINY_HEIGHT, dz);
                            Arrow rain = w.spawn(spawn, Arrow.class);
                            rain.setVelocity(new Vector(0, -2.2, 0)); // 수직 낙하
                            rain.setCritical(true);
                            setPickupChance(rain, PICKUP_PROBABILITY);
                        }
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void castShadowStepDash(Player p) {
        // 화살이 없어도 탈출은 항상 가능
        stampCooldown(cdStep, p.getUniqueId());

        World w = p.getWorld();
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, STEP_IFRAME_TICKS, 1));
        Vector dir = p.getEyeLocation().getDirection().normalize();
        w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.3f);
        w.spawnParticle(Particle.SMOKE, p.getLocation(), 20, 0.4, 0.3, 0.4, 0.02);

        // 도약 "시작" 시 일제사격
        int shots = isCreative(p) ? STEP_MAX_SHOTS : Math.min(countArrows(p), STEP_MAX_SHOTS);
        if (shots > 0) {
            Location eye = p.getEyeLocation().clone();
            for (int i = 0; i < shots; i++) {
                double ang = (2 * Math.PI) * i / Math.max(1, shots);
                Vector hv = new Vector(Math.cos(ang), 0, Math.sin(ang)).normalize();
                Vector vel = hv.multiply(1.6).add(new Vector(0, 0.1, 0));
                Arrow a = p.launchProjectile(Arrow.class);
                a.teleport(eye);
                a.setVelocity(vel);
                a.setCritical(true);
                a.setDamage(BOW_FULL_CHARGE_DAMAGE);
                setPickupChance(a, PICKUP_PROBABILITY);
            }
            if (!isCreative(p)) removeArrows(p, shots);
            actionbar(p, "섀도우 스텝 — 일제사격(" + shots + ")", NamedTextColor.DARK_PURPLE);
        } else {
            actionbar(p, "섀도우 스텝!", NamedTextColor.DARK_PURPLE);
        }

        // 대시 진행
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline() || t >= STEP_DASH_TICKS) { cancel(); return; }
                p.setVelocity(dir.clone().multiply(STEP_DASH_SPEED).setY(STEP_DASH_UP));
                w.spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0, 1, 0), 3, 0.2, 0.2, 0.2, 0.0);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================
    // 데미지 UI 갱신
    // =========================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Arrow arrow)) return;
        if (arrow.getShooter() instanceof Player shooter && isMyJob(shooter)) {
            DamageBoard.updateLastDamage(shooter, e.getFinalDamage());
        }
    }
}
