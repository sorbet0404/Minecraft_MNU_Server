package org.mnu.jobPlugin.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.mnu.jobPlugin.PlayerMode;
import org.mnu.jobPlugin.ui.DamageBoard;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.bukkit.FluidCollisionMode;
import org.bukkit.projectiles.ProjectileSource;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.api.SkillUtils;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SwordsmanAbilityListener implements Listener {

    private final JobPlugin plugin;
    public SwordsmanAbilityListener(JobPlugin plugin) { this.plugin = plugin; }

    private final Set<UUID> parryWaiting = new HashSet<>();
    // ===== 연격 패시브 관련 필드 =====
    private final Map<UUID, Long> comboCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> comboEndTasks = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> comboTimerTasks = new ConcurrentHashMap<>();

    private boolean isMyJob(Player p) {
        String j = plugin.getPlayerJobs().get(p.getUniqueId());
        return j != null && j.startsWith("검객");
    }

    private boolean hasSword(Player p) { return SkillUtils.hasSword(p); }

    private static final Set<Material> SWORDS = Set.of(
            Material.WOODEN_SWORD, Material.STONE_SWORD, Material.IRON_SWORD,
            Material.GOLDEN_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD
    );
    private boolean isSwordWeapon(Player p){
        ItemStack hand = p.getInventory().getItemInMainHand();
        return hand != null && SWORDS.contains(hand.getType());
    }

    // 검의 영역 활성 상태 추적
    private final Set<UUID> swordZoneActive = new HashSet<>();

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = e.getPlayer();
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isMyJob(p) || !hasSword(p)) return;

        if (p.isSneaking()) {
            galeSlash(p);
        } else {
            swordWaveProjectile(p);
        }
    }

    @EventHandler
    public void onRightClick(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (!(a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK)) return;

        Player p = e.getPlayer();
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isMyJob(p) || !hasSword(p)) return;

        if (p.isSneaking()) {
            swordZone(p);
        } else {
            parryStart(p);
        }
    }

    // ===== 연격(패시브) =====
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onConsecutiveStrikeDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        // 생활 모드일 땐 발동하지 않음
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isMyJob(p) || !hasSword(p)) return;

        long now = System.currentTimeMillis();
        long cdStart = comboCooldown.getOrDefault(p.getUniqueId(), 0L);
        if (now - cdStart < 5000L) {
            return;
        }

        // 데미지 1.2배
        double finalDamage = e.getDamage() * 1.2;
        e.setDamage(finalDamage);
        DamageBoard.updateLastDamage(p, finalDamage);

        if (comboEndTasks.containsKey(p.getUniqueId())) {
            comboEndTasks.get(p.getUniqueId()).cancel();
        }
        if (comboTimerTasks.containsKey(p.getUniqueId())) {
            comboTimerTasks.get(p.getUniqueId()).cancel();
        }

        if (e.getEntity() instanceof LivingEntity victim) {
            victim.getWorld().spawnParticle(Particle.FLAME, victim.getEyeLocation(), 15, 0.4, 0.4, 0.4, 0.1);
        }

        final long startTime = System.currentTimeMillis();
        final long duration = 3000L;

        BukkitTask timerTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline() || (System.currentTimeMillis() - startTime >= duration)) {
                    cancel();
                    return;
                }
                SkillUtils.sendDurationBar(p, "연격", startTime, duration);
            }
        }.runTaskTimer(plugin, 0L, 1L);

        BukkitTask endTask = new BukkitRunnable() {
            @Override
            public void run() {
                p.sendActionBar(Component.text("연격이 끊겼습니다.", NamedTextColor.GRAY));
                comboCooldown.put(p.getUniqueId(), System.currentTimeMillis());
                comboEndTasks.remove(p.getUniqueId());
                comboTimerTasks.remove(p.getUniqueId());
            }
        }.runTaskLater(plugin, duration / 50);

        comboTimerTasks.put(p.getUniqueId(), timerTask);
        comboEndTasks.put(p.getUniqueId(), endTask);
    }

    /* ------------------- 스킬: 질풍참 ------------------- */
    private void galeSlash(Player p) {
        final long cd = 4000L;
        if (SkillUtils.onCooldown(p, "질풍참", cd)) return;

        Vector dash = p.getLocation().getDirection().normalize().multiply(2.0);
        dash.setY(0.2);
        p.setVelocity(dash);

        double dmg = SkillUtils.getAttack(p) * 1.5;
        SkillUtils.hitBox(p,  0, 5, 1.5, 2, dmg);
        SkillUtils.hitBox(p, -3, 0, 1.5, 2, dmg);

        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20, 5, false, false, true));

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1, 1.5f);
        p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0, 1, 0), 10);
    }

    /* ------------------- 스킬: 검기 발사 ------------------- */
    private void swordWaveProjectile(Player p) {
        final long cd = 3000L;
        if (SkillUtils.onCooldown(p, "검기 방출", cd)) return;

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1f);

        final Location start = p.getEyeLocation().clone();
        final Vector dir = start.getDirection().normalize();
        final World w = p.getWorld();
        final int steps = 5;
        final Set<UUID> hitOnce = new HashSet<>();
        final boolean[] pierced = { false };

        new BukkitRunnable() {
            int i = 0;
            Location curr = start.clone().add(0, -0.8, 0);
            Location prev = curr.clone();

            @Override public void run() {
                if (!p.isOnline() || i >= steps) {
                    cancel();
                    return;
                }

                i++;
                prev = curr.clone();
                curr = curr.add(dir.clone());

                if (!pierced[0]) {
                    if (w.rayTraceBlocks(prev, dir, 1.0, FluidCollisionMode.NEVER, true) != null) {
                        pierced[0] = true;
                    }
                }

                int density = Math.max(8, 48 - i * 8);
                drawCrescentLavaAt(w, curr, dir, density);

                for (Entity en : w.getNearbyEntities(curr, 1.2, 1.2, 1.2)) {
                    if (!(en instanceof LivingEntity t) || t.equals(p) || hitOnce.contains(t.getUniqueId())) continue;

                    Vector to = t.getLocation().toVector().subtract(p.getLocation().toVector()).normalize();
                    if (to.dot(dir) < 0.4) continue;

                    double mult = pierced[0] ? 1.0 : 1.7;
                    double dmg  = SkillUtils.getAttack(p) * mult;
                    t.damage(dmg, p);
                    DamageBoard.updateLastDamage(p, dmg);
                    hitOnce.add(t.getUniqueId());
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void drawCrescentLavaAt(World w, Location base, Vector forwardDir, int density) {
        Vector forward = forwardDir.clone().normalize();
        Vector right   = forward.clone().crossProduct(new Vector(0,1,0)).normalize();

        double outerR = 1.6;
        double innerR = 1.0;
        Vector innerOffset = right.clone().multiply(-0.35);

        int steps = Math.max(6, density);
        Location origin = base.clone().add(0, 0.2, 0);

        for (int i=0; i<=steps; i++) {
            double t = (i/(double)steps) * (Math.PI/3)*2 - (Math.PI/3);
            Vector outer = forward.clone().multiply(Math.cos(t)*outerR).add(right.clone().multiply(Math.sin(t)*outerR));
            Vector inner = forward.clone().multiply(Math.cos(t)*innerR).add(right.clone().multiply(Math.sin(t)*innerR)).add(innerOffset);
            w.spawnParticle(Particle.LAVA, origin.clone().add(outer), 1);
            w.spawnParticle(Particle.LAVA, origin.clone().add(inner), 1);
        }
    }

    /* ------------------- 스킬: 패링 ------------------- */
    private void parryStart(Player p) {
        final long cd = 7000L;
        if (SkillUtils.onCooldown(p, "패링", cd)) return;

        UUID id = p.getUniqueId();
        parryWaiting.add(id);

        p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 0.8f);
        p.sendActionBar(Component.text("패링 대기중...", NamedTextColor.AQUA));

        new BukkitRunnable() {
            @Override public void run() {
                parryWaiting.remove(id);
            }
        }.runTaskLater(plugin, 20L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onParryHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        UUID id = p.getUniqueId();
        if (!parryWaiting.contains(id)) return;

        e.setCancelled(true);
        parryWaiting.remove(id);

        LivingEntity attackerEntity = null;

        if (e.getDamager() instanceof LivingEntity le) {
            attackerEntity = le;
        } else if (e.getDamager() instanceof Projectile proj) {
            ProjectileSource src = proj.getShooter();
            proj.remove();
            if (src instanceof LivingEntity le) attackerEntity = le;
        }

        if (attackerEntity != null) {
            double dmg = SkillUtils.getAttack(p) * 2.0;
            attackerEntity.damage(dmg, p);
            DamageBoard.updateLastDamage(p, dmg);
            attackerEntity.getWorld().spawnParticle(Particle.CRIT, attackerEntity.getLocation().add(0,1,0), 24, 0.4,0.4,0.4, 0.1);
            attackerEntity.getWorld().playSound(attackerEntity.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1.2f);
        }

        p.sendActionBar(Component.text("패링 성공!", NamedTextColor.GREEN));
    }

    /* ------------------- 스킬: 검의 영역 ------------------- */
    private void swordZone(Player p) {
        final long cd = 60000L;
        if (SkillUtils.onCooldown(p, "검의 영역", cd)) return;

        // 검이 아니면 발동 자체 불가
        if (!hasSword(p)) {
            p.sendActionBar(Component.text("검을 손에 들어야 발동합니다.", NamedTextColor.GRAY));
            return;
        }

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1, .8f);

        final long dur = 10_000L;
        final long start = System.currentTimeMillis();
        final UUID pid = p.getUniqueId();

        swordZoneActive.add(pid);

        // 지속시간 바
        new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline()) { cancel(); return; }
                long past = System.currentTimeMillis() - start;
                if (past >= dur) { cancel(); return; }
                SkillUtils.sendDurationBar(p, "검의 영역", start, dur);
            }
        }.runTaskTimer(plugin, 0L, 1L);

        // 효과
        new BukkitRunnable() {
            int ticks = 0;
            boolean ended = false;

            @Override public void run() {
                if (!p.isOnline()) { cancel(); return; }


                if (ticks >= 200 && !ended) {
                    ended = true;
                    p.sendActionBar(Component.text("검의 영역 종료", NamedTextColor.GRAY));
                    swordZoneActive.remove(pid);
                    cancel();
                    return;
                }
                ticks += 20;

                double dmg = hasSword(p) ? (SkillUtils.getAttack(p) * 2.5) : 1.0;
                for (var e : p.getNearbyEntities(5,3,5)) {
                    if (e instanceof LivingEntity t && !t.equals(p)) {
                        t.damage(dmg, p);
                        DamageBoard.updateLastDamage(p, dmg);
                    }
                }
                drawZoneParticles(p);
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    private void drawZoneParticles(Player p) {
        World w = p.getWorld();
        Location c = p.getLocation().clone();

        double r = 5.0;
        int points = 56;

        for (int i=0; i<points; i++) {
            double th = (2*Math.PI) * i / points;
            double x = r*Math.cos(th), z = r*Math.sin(th);
            Location pt = c.clone().add(x, 0.1, z);
            w.spawnParticle(Particle.SWEEP_ATTACK, pt, 1);
            if (i % 2 == 0) w.spawnParticle(Particle.CRIT, pt, 1);
        }

        w.spawnParticle(Particle.ENCHANT, c.clone().add(0,1.0,0), 80, 2.2, 1.4, 2.2, 0.0);
        w.spawnParticle(Particle.SMOKE,   c.clone().add(0,0.3,0), 30, 0.6, 0.2, 0.6, 0.01);
    }

    // 무기 교체 시 안내만: 검이 아니면 데미지가 1로 줄어듭니다(영역은 유지)
    @EventHandler
    public void onHeldChange(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!swordZoneActive.contains(p.getUniqueId())) return;
        if (!hasSword(p)) {
                p.sendActionBar(Component.text("검이 아니어서 '검의 영역' 피해가 1로 감소합니다.", NamedTextColor.GRAY));
            } else {
                p.sendActionBar(Component.text("검을 착용: '검의 영역' 정상 피해 적용", NamedTextColor.GREEN));
            }
    }

    @EventHandler
    public void onSwapHand(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!swordZoneActive.contains(p.getUniqueId())) return;
        if (!hasSword(p)) {
                p.sendActionBar(Component.text("검이 아니어서 '검의 영역' 피해가 1로 감소합니다.", NamedTextColor.GRAY));
            } else {
                p.sendActionBar(Component.text("검을 착용: '검의 영역' 정상 피해 적용", NamedTextColor.GREEN));
            }
    }
}
