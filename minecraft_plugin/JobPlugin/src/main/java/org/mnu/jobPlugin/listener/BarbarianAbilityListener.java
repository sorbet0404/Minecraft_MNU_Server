package org.mnu.jobPlugin.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.PlayerMode;
import org.mnu.jobPlugin.api.SkillUtils;
import org.mnu.jobPlugin.ui.DamageBoard;

import java.util.*;

public class BarbarianAbilityListener implements Listener {

    private final JobPlugin plugin;
    // 클래스 필드에 추가
    private static final long INTERACT_LOCK_MS = 160; // 0.16초 정도
    private final Map<UUID, Long> interactLock = new HashMap<>();

    public BarbarianAbilityListener(JobPlugin plugin) {
        this.plugin = plugin;
        new BukkitRunnable(){ @Override public void run(){ tickRageDecay(); }}.runTaskTimer(plugin, 20L, 20L);
    }

    // ===== 설정 =====
    private static final int    RAGE_MAX_STACKS = 50;
    private static final double RAGE_PER_STACK  = 0.02; // 스택당 +2% 피해 (최대 +100%)
    private static final int    RAGE_GAIN_ON_HIT   = 2;
    private static final int    RAGE_GAIN_ON_TAKEN = 1;
    private static final int    RAGE_DECAY_IDLE_SECONDS = 4;

    private static final Set<Material> AXES = Set.of(
            Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE,
            Material.GOLDEN_AXE, Material.DIAMOND_AXE, Material.NETHERITE_AXE
    );

    // 카포테(구 불러시): 좌클릭
    private static final int    RUSH_CD_MS       = 9000;
    private static final double RUSH_HIT_RADIUS  = 2.0;
    private static final double RUSH_DMG_MULT    = 1.0;
    private static final int    RUSH_SLOW_TICKS  = 30;   // 1.5s
    private static final double RUSH_KNOCK       = 1.0;
    private static final double RUSH_DASH_SPEED  = 1.1;

    // 워 크라이(우클릭)
    private static final int    WARCRY_CD_MS               = 9000;
    private static final int    WARCRY_RADIUS              = 5;
    // 기본(분노 0) 적 디버프
    private static final int    WARCRY_BASE_DEBUFF_TICKS   = 60;  // 3s
    private static final int    WARCRY_BASE_DEBUFF_AMP     = 0;   // I
    // 기본(분노 0) 자기 버프
    private static final int    WARCRY_BASE_SELF_TICKS     = 100; // 5s
    private static final int    WARCRY_BASE_SELF_RESIST_AMP= 1;   // Resistance II (저항은 보통 1로 충분)
    private static final int    WARCRY_BASE_SELF_ABSORB_AMP= 1;   // Absorption II
    // 분노가 있을 때 티어별(≤15, ≤35, 50) 적 디버프/자기 버프 설정
    private static final int    WARCRY_T1_MAX_RAGE         = 15;  // I, 5s
    private static final int    WARCRY_T2_MAX_RAGE         = 35;  // II, 7s
    // T3는 그 이상(최대 50)
    private static final int    WARCRY_T1_TICKS            = 100; // 5s
    private static final int    WARCRY_T2_TICKS            = 140; // 7s
    private static final int    WARCRY_T3_TICKS            = 180; // 9s
    private static final int    WARCRY_T1_AMP              = 0;   // I
    private static final int    WARCRY_T2_AMP              = 1;   // II
    private static final int    WARCRY_T3_AMP              = 1;   // III
    // 자기 버프(티어별) — 저항/흡수 지속시간 확장 + 힘/신속 추가
    private static final int    WARCRY_T1_SELF_TICKS       = 140; // 7s
    private static final int    WARCRY_T2_SELF_TICKS       = 180; // 9s
    private static final int    WARCRY_T3_SELF_TICKS       = 220; // 11s
    private static final int    WARCRY_T1_SELF_RESIST_AMP  = 1;   // Resistance II
    private static final int    WARCRY_T2_SELF_RESIST_AMP  = 1;   // Resistance II
    private static final int    WARCRY_T3_SELF_RESIST_AMP  = 1;   // Resistance II
    private static final int    WARCRY_T1_SELF_ABSORB_AMP  = 1;   // Absorption II
    private static final int    WARCRY_T2_SELF_ABSORB_AMP  = 2;   // Absorption III
    private static final int    WARCRY_T3_SELF_ABSORB_AMP  = 3;   // Absorption IV
    private static final int    WARCRY_T1_SELF_STRENGTH_AMP= 0;   // Strength I
    private static final int    WARCRY_T2_SELF_STRENGTH_AMP= 1;   // Strength II
    private static final int    WARCRY_T3_SELF_STRENGTH_AMP= 2;   // Strength III
    private static final int    WARCRY_T2_SELF_SPEED_AMP   = 0;   // Speed I (T2~)
    private static final int    WARCRY_T3_SELF_SPEED_AMP   = 1;   // Speed II (T3)

    // 어스 섀터(Shift+우클릭)
    private static final int    SHATTER_CD_MS     = 10000;
    private static final double SHATTER_PULSE_DMG = 0.7;
    private static final double[] SHATTER_RADII   = {3.0, 4.5, 6.0};
    private static final int    SHATTER_PULSE_GAP_TICKS = 5;
    private static final double SHATTER_KNOCK     = 0.6;

    // 휠윈드(Shift+좌클릭)
    private static final int    WHIRL_CD_MS            = 30000;
    private static final int    WHIRL_DURATION_TICKS   = 20 * 12;
    private static final int    WHIRL_TICK_GAP         = 10;
    private static final double WHIRL_RADIUS           = 3.0;
    private static final double WHIRL_DMG_MULT         = 0.6;
    private static final double WHIRL_PULL             = 0.25;
    private final Map<UUID, Float> whirlOrigWalk = new HashMap<>();

    // ===== 내부 상태 =====
    private final Map<UUID, Integer> rageStacks = new HashMap<>();
    private final Map<UUID, Long>    rageLastCombat = new HashMap<>();
    private final Map<UUID, Long> cdRush = new HashMap<>();
    private final Map<UUID, Long> cdWarcry = new HashMap<>();
    private final Map<UUID, Long> cdShatter = new HashMap<>();
    private final Map<UUID, Long> cdWhirl = new HashMap<>();
    private final Map<UUID, Long> actionBarLock = new HashMap<>();

    // ===== 유틸 =====
    private boolean  isBarbarianWeapon(Player p){
        ItemStack hand = p.getInventory().getItemInMainHand();
        return hand != null && AXES.contains(hand.getType());
    }

    private boolean isBarbarian(Player p){
        String job = plugin.getPlayerJobs().get(p.getUniqueId());
        return job != null && job.startsWith("바바리안");
    }

    private double weaponDamage(Player p){
        AttributeInstance attr = p.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
        return (attr != null) ? attr.getValue() : 1.0;
    }

    private boolean offCD(Map<UUID, Long> m, UUID id, int cdMs){
        return m.get(id) == null || (System.currentTimeMillis() - m.get(id)) >= cdMs;
    }

    private void stampCD(Map<UUID, Long> m, UUID id){ m.put(id, System.currentTimeMillis()); }

    private void ab(Player p, String msg, NamedTextColor c){
        p.sendActionBar(Component.text(msg, c));
        actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private void addRage(Player p, int amt){
        long lastLock = actionBarLock.getOrDefault(p.getUniqueId(), 0L);
        if (System.currentTimeMillis() - lastLock < 1000L) {
            int current = Math.min(RAGE_MAX_STACKS, rageStacks.getOrDefault(p.getUniqueId(),0) + amt);
            rageStacks.put(p.getUniqueId(), current);
            rageLastCombat.put(p.getUniqueId(), System.currentTimeMillis());
            return;
        }

        int cur = Math.min(RAGE_MAX_STACKS, rageStacks.getOrDefault(p.getUniqueId(),0) + amt);
        rageStacks.put(p.getUniqueId(), cur);
        rageLastCombat.put(p.getUniqueId(), System.currentTimeMillis());
        p.sendActionBar(Component.text("분노 " + cur + "/" + RAGE_MAX_STACKS, NamedTextColor.RED));
    }

    private int getRage(Player p){ return rageStacks.getOrDefault(p.getUniqueId(), 0); }

    private void tickRageDecay(){
        long now = System.currentTimeMillis();
        for (UUID id : new ArrayList<>(rageStacks.keySet())){
            long last = rageLastCombat.getOrDefault(id, 0L);
            if (now - last >= RAGE_DECAY_IDLE_SECONDS * 1000L){
                int cur = rageStacks.getOrDefault(id,0);
                if (cur > 0) rageStacks.put(id, cur-1);
            }
        }
    }

    private double applyRageBonus(Player p, double baseDmg){
        return baseDmg * (1.0 + getRage(p) * RAGE_PER_STACK);
    }

    private Location targetGround(Player p, int maxRange) {
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), maxRange, FluidCollisionMode.NEVER, true);
        if (r != null && r.getHitPosition() != null) {
            return r.getHitPosition().toLocation(p.getWorld()).add(0, 0.1, 0);
        }
        return p.getLocation().add(p.getLocation().getDirection().normalize().multiply(4)).add(0,0.1,0);
    }

    //몬스터,엔티티 좌클릭 공격
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onMeleeHit(EntityDamageByEntityEvent e){
        if (!(e.getDamager() instanceof Player p)) return;
        //스킬 한번에 연달아 못쓰게 하는 코드.
        long now = System.currentTimeMillis();
        Long last = interactLock.get(p.getUniqueId());
        if (last != null && (now - last) < INTERACT_LOCK_MS) {
            e.setCancelled(true);
            return;
        }
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isBarbarian(p)) return;
        if (!isBarbarianWeapon(p)) return;

        if (e.getEntity() instanceof LivingEntity target && target != p) {
            boolean sneak = p.isSneaking();

            // Shift + 좌클릭 엔티티 → 휠윈드 (쿨타임 OK일 때만 스킬로 대체)
            if (sneak && offCD(cdWhirl, p.getUniqueId(), WHIRL_CD_MS)) {
                e.setCancelled(true);   // 일반 공격 취소
                castWhirlwind(p);
                return;
            }

            // 좌클릭 엔티티 → 카포테 (쿨타임 OK일 때만 스킬로 대체)
            if (!sneak && offCD(cdRush, p.getUniqueId(), RUSH_CD_MS)) {
                e.setCancelled(true);   // 일반 공격 취소
                castRush(p);
                return;
            }
            // 쿨타임이면 스킬 미발동: 일반 공격 진행
        }

        // 평타 진행: 분노 스택/피해 증폭은 그대로 적용
        addRage(p, RAGE_GAIN_ON_HIT);
        double finalDamage = applyRageBonus(p, e.getDamage());
        e.setDamage(finalDamage);
        DamageBoard.updateLastDamage(p, finalDamage);
    }


    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTake(EntityDamageByEntityEvent e){
        if (!(e.getEntity() instanceof Player p)) return;
        if (!isBarbarian(p)) return;
        if (!isBarbarianWeapon(p)) return;
        addRage(p, RAGE_GAIN_ON_TAKEN);
    }

    //허공.블럭 좌/우클릭
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e){
        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = interactLock.get(p.getUniqueId());
        if (last != null && (now - last) < INTERACT_LOCK_MS) {
            e.setCancelled(true);
            return;
        }
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isBarbarian(p)) return;
        if (!isBarbarianWeapon(p)) return;


        Action a = e.getAction();
        boolean left  = (a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK);
        boolean right = (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK);
        boolean sneak = p.isSneaking();

        if (left && !sneak){
            if (!offCD(cdRush, p.getUniqueId(), RUSH_CD_MS)){
                SkillUtils.sendCooldownBar(p, "카포테", cdRush.get(p.getUniqueId()), RUSH_CD_MS);
                actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
                e.setCancelled(true);
                return;
            }
            e.setCancelled(true);
            castRush(p);
            return;
        }

        if (right && !sneak){
            if (!offCD(cdWarcry, p.getUniqueId(), WARCRY_CD_MS)){
                SkillUtils.sendCooldownBar(p, "워 크라이", cdWarcry.get(p.getUniqueId()), WARCRY_CD_MS);
                actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
                e.setCancelled(true);
                return;
            }
            e.setCancelled(true);
            castWarCry(p);
            return;
        }

        if (right && sneak){
            if (!offCD(cdShatter, p.getUniqueId(), SHATTER_CD_MS)){
                SkillUtils.sendCooldownBar(p, "대지 분쇄", cdShatter.get(p.getUniqueId()), SHATTER_CD_MS);
                actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
                e.setCancelled(true);
                return;
            }
            e.setCancelled(true);
            castEarthShatter(p);
            return;
        }

        if (left && sneak){
            if (!offCD(cdWhirl, p.getUniqueId(), WHIRL_CD_MS)){
                SkillUtils.sendCooldownBar(p, "휠윈드", cdWhirl.get(p.getUniqueId()), WHIRL_CD_MS);
                actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
                e.setCancelled(true);
                return;
            }
            e.setCancelled(true);
            castWhirlwind(p);
        }
    }

    //몬스터,엔티티 우클릭
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent e){
        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = interactLock.get(p.getUniqueId());
        if (last != null && (now - last) < INTERACT_LOCK_MS) {
            e.setCancelled(true);
            return;
        }
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.LIFE) return;
        if (!isBarbarian(p)) return;
        if (!isBarbarianWeapon(p)) return;

        boolean sneak = p.isSneaking();

        // Shift + 우클릭 엔티티 → 대지 분쇄
        if (sneak) {
            if (!offCD(cdShatter, p.getUniqueId(), SHATTER_CD_MS)) {
                SkillUtils.sendCooldownBar(p, "대지 분쇄", cdShatter.get(p.getUniqueId()), SHATTER_CD_MS);
                actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
                return; // 쿨타임이면 기본 상호작용 허용
            }
            e.setCancelled(true);
            castEarthShatter(p);
            return;
        }

        // 우클릭 엔티티 → 워 크라이
        if (!offCD(cdWarcry, p.getUniqueId(), WARCRY_CD_MS)) {
            SkillUtils.sendCooldownBar(p, "워 크라이", cdWarcry.get(p.getUniqueId()), WARCRY_CD_MS);
            actionBarLock.put(p.getUniqueId(), System.currentTimeMillis());
            return; // 쿨타임이면 기본 상호작용 허용
        }
        e.setCancelled(true);
        castWarCry(p);
    }



    // ===== 스킬 구현 =====

    private void castRush(Player p){
        stampCD(cdRush, p.getUniqueId());
        World w = p.getWorld();

        Vector dir = p.getEyeLocation().getDirection().normalize();
        p.setVelocity(dir.clone().multiply(RUSH_DASH_SPEED).setY(0.1));

        w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.8f, 0.8f);
        w.spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3,0.1,0.3, 0.02);

        double dmg = applyRageBonus(p, weaponDamage(p) * RUSH_DMG_MULT);

        new BukkitRunnable(){
            int tick=0;
            @Override public void run(){
                if (!p.isOnline() || tick>8){ cancel(); return; }
                Vector forward = p.getEyeLocation().getDirection().normalize();
                Location center = p.getLocation().add(forward.multiply(1.5));
                w.spawnParticle(Particle.SWEEP_ATTACK, center.clone().add(0,1,0), 2, 0.2,0.2,0.2, 0.0);

                for (Entity ent : w.getNearbyEntities(center, RUSH_HIT_RADIUS, 1.5, RUSH_HIT_RADIUS)){
                    if (ent instanceof LivingEntity le && ent != p){
                        le.damage(dmg, p);
                        DamageBoard.updateLastDamage(p, dmg);
                        Vector kb = forward.clone().multiply(RUSH_KNOCK).setY(0.15);
                        le.setVelocity(le.getVelocity().add(kb));
                        le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, RUSH_SLOW_TICKS, 1, false, true, true));
                        w.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.7f, 0.9f);
                    }
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        ab(p, "§c카포테!", NamedTextColor.RED);
    }

    private void castWarCry(Player p){
        stampCD(cdWarcry, p.getUniqueId());
        World w = p.getWorld();
        int rage = getRage(p);

        // 연출
        w.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.3f);
        w.spawnParticle(Particle.SONIC_BOOM, p.getLocation().add(0,1.2,0), 1, 0,0,0, 0);

        // ★ 기본(분노 0) 자기 버프
        p.addPotionEffect(new PotionEffect(
                PotionEffectType.RESISTANCE, WARCRY_BASE_SELF_TICKS, WARCRY_BASE_SELF_RESIST_AMP, false, true, true));
        p.addPotionEffect(new PotionEffect(
                PotionEffectType.ABSORPTION, WARCRY_BASE_SELF_TICKS, WARCRY_BASE_SELF_ABSORB_AMP, false, true, true));

        // 분노 0: 기본 디버프만 주고 종료
        if (rage <= 0) {
            for (Entity ent : w.getNearbyEntities(p.getLocation(), WARCRY_RADIUS, WARCRY_RADIUS, WARCRY_RADIUS)){
                if (ent instanceof LivingEntity le && ent != p){
                    le.addPotionEffect(new PotionEffect(
                            PotionEffectType.WEAKNESS, WARCRY_BASE_DEBUFF_TICKS, WARCRY_BASE_DEBUFF_AMP, false, true, true));
                    le.addPotionEffect(new PotionEffect(
                            PotionEffectType.SLOWNESS, WARCRY_BASE_DEBUFF_TICKS, WARCRY_BASE_DEBUFF_AMP, false, true, true));
                    w.spawnParticle(Particle.ANGRY_VILLAGER, le.getLocation().add(0,1,0), 6, 0.3,0.2,0.3, 0.01);
                }
            }
            ab(p, "§6워 크라이!", NamedTextColor.GOLD);
            return;
        }

        // ── 분노 > 0: 티어 계산 ──
        final int debuffAmp, debuffTicks;
        final int selfTicks;
        final int selfResistAmp;
        final int selfAbsorbAmp;
        Integer selfStrengthAmp = null;
        Integer selfSpeedAmp    = null;

        if (rage <= WARCRY_T1_MAX_RAGE) {
            // T1 (≤15)
            debuffAmp   = WARCRY_T1_AMP;
            debuffTicks = WARCRY_T1_TICKS;
            selfTicks       = WARCRY_T1_SELF_TICKS;
            selfResistAmp   = WARCRY_T1_SELF_RESIST_AMP;
            selfAbsorbAmp   = WARCRY_T1_SELF_ABSORB_AMP;
            selfStrengthAmp = WARCRY_T1_SELF_STRENGTH_AMP; // Strength I
            // Speed 없음
        } else if (rage <= WARCRY_T2_MAX_RAGE) {
            // T2 (≤35)
            debuffAmp   = WARCRY_T2_AMP;
            debuffTicks = WARCRY_T2_TICKS;
            selfTicks       = WARCRY_T2_SELF_TICKS;
            selfResistAmp   = WARCRY_T2_SELF_RESIST_AMP;
            selfAbsorbAmp   = WARCRY_T2_SELF_ABSORB_AMP;
            selfStrengthAmp = WARCRY_T2_SELF_STRENGTH_AMP; // Strength II
            selfSpeedAmp    = WARCRY_T2_SELF_SPEED_AMP;    // Speed I
        } else {
            // T3 (≥36, 최대 50)
            debuffAmp   = WARCRY_T3_AMP;
            debuffTicks = WARCRY_T3_TICKS;
            selfTicks       = WARCRY_T3_SELF_TICKS;
            selfResistAmp   = WARCRY_T3_SELF_RESIST_AMP;
            selfAbsorbAmp   = WARCRY_T3_SELF_ABSORB_AMP;
            selfStrengthAmp = WARCRY_T3_SELF_STRENGTH_AMP; // Strength III
            selfSpeedAmp    = WARCRY_T3_SELF_SPEED_AMP;    // Speed II
        }

        // 분노 소모
        rageStacks.put(p.getUniqueId(), 0);

        // 적 디버프 적용 (티어별)
        for (Entity ent : w.getNearbyEntities(p.getLocation(), WARCRY_RADIUS, WARCRY_RADIUS, WARCRY_RADIUS)){
            if (ent instanceof LivingEntity le && ent != p){
                le.addPotionEffect(new PotionEffect(
                        PotionEffectType.WEAKNESS, debuffTicks, debuffAmp, false, true, true));
                le.addPotionEffect(new PotionEffect(
                        PotionEffectType.SLOWNESS, debuffTicks, debuffAmp, false, true, true));
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, le.getLocation().add(0,1,0), 10, 0.3,0.2,0.3, 0.02);
            }
        }

        // 자기 버프(티어별 강화분) 적용 — 기본 버프 위에 덮어씀
        p.addPotionEffect(new PotionEffect(
                PotionEffectType.RESISTANCE, selfTicks, selfResistAmp, false, true, true));
        p.addPotionEffect(new PotionEffect(
                PotionEffectType.ABSORPTION, selfTicks, selfAbsorbAmp, false, true, true));
        if (selfSpeedAmp != null) {
            p.addPotionEffect(new PotionEffect(
                    PotionEffectType.SPEED, selfTicks, selfSpeedAmp, false, true, true));
        }

        ab(p, "§6강화된 워 크라이 (" + (selfAbsorbAmp) + "단계/" + (debuffTicks/20) + "초)!", NamedTextColor.GOLD);
    }



    private void castEarthShatter(Player p){
        stampCD(cdShatter, p.getUniqueId());
        World w = p.getWorld();
        Location c = p.getLocation();
        w.playSound(c, Sound.BLOCK_ANVIL_LAND, 0.8f, 0.7f);
        BlockData crack = Bukkit.createBlockData(Material.STONE);
        w.spawnParticle(Particle.BLOCK, c, 30, 1,0.1,1, crack);
        double base = weaponDamage(p);

        new BukkitRunnable(){
            int pulse=0;
            @Override public void run(){
                if (!p.isOnline() || pulse >= SHATTER_RADII.length){ cancel(); return; }
                double r = SHATTER_RADII[pulse];
                for (int i=0;i<36;i++){
                    double ang = Math.toRadians((360.0/36)*i);
                    Location ring = c.clone().add(Math.cos(ang)*r, 0.1, Math.sin(ang)*r);
                    w.spawnParticle(Particle.CRIT, ring, 1, 0,0,0, 0);
                }
                w.playSound(c, Sound.BLOCK_STONE_BREAK, 0.6f, 0.9f);
                double dmg = applyRageBonus(p, base * SHATTER_PULSE_DMG);
                for (Entity ent : w.getNearbyEntities(c, r, 1.5, r)){
                    if (ent instanceof LivingEntity le && ent != p){
                        le.damage(dmg, p);
                        DamageBoard.updateLastDamage(p, dmg);
                        Vector away = le.getLocation().toVector().subtract(c.toVector()).normalize().multiply(SHATTER_KNOCK).setY(0.2);
                        le.setVelocity(le.getVelocity().add(away));
                        le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 1, false, true, true));
                    }
                }
                pulse++;
            }
        }.runTaskTimer(plugin, 0L, SHATTER_PULSE_GAP_TICKS);
        ab(p, "§b대지 분쇄!", NamedTextColor.AQUA);
    }


    private void castWhirlwind(Player p){
        stampCD(cdWhirl, p.getUniqueId());
        World w = p.getWorld();

        // 시작: 저항 부여
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, WHIRL_DURATION_TICKS, 0, false, true, true));

        // ✅ 이동속도 50%로 감소
        if (!whirlOrigWalk.containsKey(p.getUniqueId())) {
            whirlOrigWalk.put(p.getUniqueId(), p.getWalkSpeed()); // 보통 0.2f
        }
        {
            float base = whirlOrigWalk.get(p.getUniqueId());
            float slowed = Math.max(0.05f, base * 0.5f); // 절반(최저 0.05f 안전선)
            p.setWalkSpeed(slowed);
        }

        w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 0.9f);
        double base = weaponDamage(p);

        new BukkitRunnable(){
            int t=0;
            @Override public void run(){
                if (!p.isOnline() || t >= WHIRL_DURATION_TICKS){
                    // ✅ 종료: 이동속도 원복
                    Float orig = whirlOrigWalk.remove(p.getUniqueId());
                    p.setWalkSpeed(orig != null ? orig : 0.2f);

                    if (p.isOnline()) {
                        w.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.0f);
                    }
                    cancel();
                    return;
                }

                // 지속 타격/이펙트
                w.spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0,1,0), 6, 0.4,0.3,0.4, 0.0);
                w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.3f, 1.0f);

                if (t % WHIRL_TICK_GAP == 0){
                    double dmg = applyRageBonus(p, base * WHIRL_DMG_MULT);
                    for (Entity ent : w.getNearbyEntities(p.getLocation(), WHIRL_RADIUS, 1.5, WHIRL_RADIUS)){
                        if (ent instanceof LivingEntity le && ent != p){
                            le.damage(dmg, p);
                            DamageBoard.updateLastDamage(p, dmg);
                            Vector pull = p.getLocation().toVector().subtract(le.getLocation().toVector())
                                    .normalize().multiply(WHIRL_PULL).setY(0.05);
                            le.setVelocity(le.getVelocity().add(pull));
                        }
                    }
                }
                t += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);

        ab(p, "§d휠윈드!", NamedTextColor.LIGHT_PURPLE);
    }

    /** 휠윈드 중 로그아웃/중단 대비 복원용(외부에서 호출) */
    public void restoreWalkSpeedIfNeeded(Player p) {
        Float orig = whirlOrigWalk.remove(p.getUniqueId());
        if (orig != null) {
            p.setWalkSpeed(orig);
        }
    }
}