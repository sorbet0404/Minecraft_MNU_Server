package org.mnu.jobPlugin.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.PlayerMode;
import org.mnu.jobPlugin.ui.DamageBoard;

import java.security.SecureRandom;
import java.util.*;

/**
 * ExplorerAbilityListener
 * - 전투 모드에서만 15초마다 유물 획득(20초 지속, 2슬롯, 동종 스택2)
 * - 슬롯 초과 시 Dust(+1, 다음 스킬 +10%) & 최단잔여 유물 +5s(25s 캡)
 * - 스킬 글로벌 락 0.16s (연속 발동 방지)
 * - 키:
 *   저주받은 유물:       도끼 우클릭
 *   발굴된 비밀:         도끼 좌클릭
 *   고대의 호소(치유):   도끼 스니크+좌클릭
 *   봉인 해제(궁극):     도끼 스니크+우클릭
 * - 대상 없어도 발동(VFX만)
 * - 보드: 최근 데미지 밑에 유물 2칸 갱신
 */
public class ExplorerAbilityListener implements Listener {

    private final JobPlugin plugin;
    private final SecureRandom rng = new SecureRandom();

    public ExplorerAbilityListener(JobPlugin plugin) {
        this.plugin = plugin;
        new BukkitRunnable(){ @Override public void run(){ tickAll(); } }.runTaskTimer(plugin, 20L, 20L);
    }

    /* ================= 설정 ================= */

    private static final Set<Material> AXES = Set.of(
            Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE,
            Material.GOLDEN_AXE, Material.DIAMOND_AXE, Material.NETHERITE_AXE
    );

    // 유물 시스템
    private static final int RELIC_PERIOD_SEC   = 15;
    private static final int RELIC_DURATION_SEC = 20;
    private static final int RELIC_SLOTS        = 2;
    private static final int RELIC_MAX_STACK    = 2;
    private static final int DUST_MAX           = 3;
    private static final long MODE_WARMUP_MS    = 3000;

    // 쿨다운 & 글로벌 락
    private static final long CD_CURSED_MS = 10_000;
    private static final long CD_SECRET_MS = 25_000;
    private static final long CD_PLEA_MS   = 20_000;
    private static final long CD_UNSEAL_MS = 40_000;
    private static final long GLOBAL_LOCK_MS = 160; // 0.16s

    // 수치(HP=100 기준)
    private static final double DMG_CURSED = 22.0;
    private static final double DMG_UNSEAL = 24.0;
    private static final double HEAL_PLEA  = 14.0;
    private static final double PVP_SCALE  = 0.8;

    // 범위/지속
    private static final double RANGE_RAY  = 14.0;
    private static final double RANGE_AOE  = 6.0;
    private static final double RANGE_TEAM = 10.0;
    private static final int DURATION_DEBUFF_TICKS = 100; // 5s
    private static final int DURATION_BUFF_TICKS   = 200; // 10s
    private static final int DURATION_SHIELD_TICKS = 100; // 5s

    /* ================= 상태 ================= */

    private enum RelicType { COIN, TOTEM, CRYSTAL }

    private static class RelicBuff {
        final RelicType type;
        int stacks;
        long expireAtMillis;
        RelicBuff(RelicType t, int s, long e){ type=t; stacks=s; expireAtMillis=e; }
        long remainSec(){ return Math.max(0, (expireAtMillis - System.currentTimeMillis())/1000); }
    }

    private static class ExplorerState {
        long nextRelicAt, modeEligibleAt;
        final List<RelicBuff> relics = new ArrayList<>(RELIC_SLOTS);
        int dust = 0;
        final Map<String, Long> cds = new HashMap<>();
        long globalLockUntil = 0;
    }

    private final Map<UUID, ExplorerState> states = new HashMap<>();

    /* ================= 공용 유틸 ================= */

    private boolean isExplorer(Player p) {
        String job = plugin.getPlayerJobs().get(p.getUniqueId());
        return job != null && job.startsWith("탐험가");
    }

    private boolean isCombatMode(Player p) {
        return plugin.getPlayerMode(p.getUniqueId()) != PlayerMode.LIFE;
    }

    private boolean hasAxe(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        return it != null && AXES.contains(it.getType());
    }

    private ExplorerState state(Player p){
        return states.computeIfAbsent(p.getUniqueId(), k -> {
            ExplorerState st = new ExplorerState();
            long now = System.currentTimeMillis();
            st.nextRelicAt = now + RELIC_PERIOD_SEC*1000L;
            st.modeEligibleAt = now + MODE_WARMUP_MS;
            return st;
        });
    }

    private boolean cdReady(Player p, ExplorerState st, String key, long cdMs){
        long now = System.currentTimeMillis();
        if (now < st.globalLockUntil) return false; // 0.16s 글로벌 락
        long until = st.cds.getOrDefault(key, 0L);
        if (now < until) {
            long left = (until - now)/1000;
            p.sendActionBar(Component.text("쿨타임 " + left + "초", NamedTextColor.RED));
            return false;
        }
        st.cds.put(key, now + cdMs);
        st.globalLockUntil = now + GLOBAL_LOCK_MS;
        return true;
    }

    private double pvpScale(Entity target, double v){ return (target instanceof Player) ? v*PVP_SCALE : v; }

    private String nameOf(RelicType t){
        return switch (t){
            case COIN -> "§6고대 동전";
            case TOTEM -> "§5부러진 토템";
            case CRYSTAL -> "§b빛나는 수정";
        };
    }

    private static String fmt(double v) { return String.format("%.2f", v); }

    /* ================= 틱 루프 ================= */

    private void tickAll(){
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isExplorer(p)) { DamageBoard.clearExplorerRelics(p); continue; }
            ExplorerState st = state(p);

            // 만료
            st.relics.removeIf(r -> r.expireAtMillis <= now);

            // 전투모드 + 웜업 이후에만 유물 굴림
            if (isCombatMode(p) && now >= st.modeEligibleAt && now >= st.nextRelicAt) {
                st.nextRelicAt = now + RELIC_PERIOD_SEC*1000L;
                rollRelic(p, st);
            }

            // 보드: 최근 데미지 바로 아래 유물 2줄 갱신
            String s1 = "§7① -", s2 = "§7② -";
            if (!st.relics.isEmpty()) {
                st.relics.sort((a,b)->Long.compare(b.remainSec(), a.remainSec()));
                s1 = "① " + renderRelic(st.relics.get(0));
                if (st.relics.size() >= 2) s2 = "② " + renderRelic(st.relics.get(1));
            }
            DamageBoard.updateExplorerRelics(p, s1, s2);
        }
    }

    private String renderRelic(RelicBuff rb){
        return nameOf(rb.type) + (rb.stacks>1?(" x"+rb.stacks):"") + " §f(" + rb.remainSec() + "s)";
    }

    /* ================= 유물 획득 ================= */

    private void rollRelic(Player p, ExplorerState st){
        RelicType t = RelicType.values()[rng.nextInt(RelicType.values().length)];
        long exp = System.currentTimeMillis() + RELIC_DURATION_SEC*1000L;

        Optional<RelicBuff> same = st.relics.stream().filter(r->r.type==t).findFirst();
        if (same.isPresent()){
            RelicBuff r = same.get();
            r.stacks = Math.min(RELIC_MAX_STACK, r.stacks+1);
            r.expireAtMillis = exp;
            gainEffect(p, t, true);
            p.sendActionBar(Component.text("§e[유물 갱신] " + nameOf(t) + " §7(스택 "+r.stacks+", 20s)"));
            return;
        }
        if (st.relics.size() < RELIC_SLOTS){
            st.relics.add(new RelicBuff(t, 1, exp));
            gainEffect(p, t, false);
            p.sendActionBar(Component.text("§e[유물 획득] " + nameOf(t) + " §7(20s)"));
            return;
        }

        // 슬롯 꽉 참 → Dust +1 & 최단잔여 +5s(25s 캡)
        st.dust = Math.min(DUST_MAX, st.dust+1);
        RelicBuff shortest = st.relics.stream().min(Comparator.comparingLong(RelicBuff::remainSec)).orElse(null);
        if (shortest != null) {
            long cap = System.currentTimeMillis() + 25_000L;
            shortest.expireAtMillis = Math.min(shortest.expireAtMillis + 5_000L, cap);
        }
        dustEffect(p);
        p.sendActionBar(Component.text("§a[DUST +1] §7다음 스킬 +10% · 최저 유물 +5s"));
    }

    private void gainEffect(Player p, RelicType t, boolean refresh){
        Location loc = p.getLocation().add(0,1.1,0);
        switch (t){
            case COIN -> { // 노트블럭 ‘띠링’
                p.getWorld().spawnParticle(Particle.CRIT, loc, 16, 0.35,0.45,0.35, 0.1);
                p.getWorld().spawnParticle(Particle.CRIT, loc, 10, 0.25,0.35,0.25, 0.1);
                p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, refresh ? 1.95f : 1.85f);
            }
            case TOTEM -> {
                p.getWorld().spawnParticle(Particle.WITCH, loc, 14, 0.35,0.45,0.35, 0.0);
                p.getWorld().spawnParticle(Particle.SOUL,  loc, 10, 0.25,0.35,0.25, 0.02);
                p.playSound(loc, Sound.ENTITY_WITHER_SHOOT, 1f, refresh?1.2f:0.95f);
            }
            case CRYSTAL -> {
                p.getWorld().spawnParticle(Particle.END_ROD, loc, 14, 0.30,0.40,0.30, 0.0);
                p.getWorld().spawnParticle(Particle.INSTANT_EFFECT, loc, 12, 0.30,0.40,0.30, 0.0);
                p.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, refresh?1.3f:1.05f);
            }
        }
    }
    private void dustEffect(Player p){
        Location loc = p.getLocation().add(0,1.0,0);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc, 14, 0.4,0.5,0.4, 0.0);
        p.playSound(loc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    /* ================= 입력(키 바인딩) ================= */

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e){
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK
                && a != Action.LEFT_CLICK_AIR  && a != Action.LEFT_CLICK_BLOCK) return;

        Player p = e.getPlayer();
        if (!isExplorer(p) || !hasAxe(p) || !isCombatMode(p)) return;

        ExplorerState st = state(p);
        boolean sneaking = p.isSneaking();

        if (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) {
            // 우클릭: 저주 / (스니크) 봉인
            if (sneaking) {
                if (!cdReady(p, st, "UNSEAL", CD_UNSEAL_MS)) return;
                unsealRelic(p, st);
            } else {
                if (!cdReady(p, st, "CURSED", CD_CURSED_MS)) return;
                cursedRelic(p, st);
            }
        } else if (a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK) {
            // 좌클릭: 비밀 / (스니크) 호소
            if (sneaking) {
                if (!cdReady(p, st, "PLEA", CD_PLEA_MS)) return;
                ancientPlea(p, st);
            } else {
                if (!cdReady(p, st, "SECRET", CD_SECRET_MS)) return;
                unearthedSecret(p, st);
            }
        }
    }

    /* ================= 스킬 ================= */

    // 저주받은 유물 : 단일 피해 + 랜덤 디버프 (대상 없어도 VFX)
    private void cursedRelic(Player p, ExplorerState st){
        World w = p.getWorld();
        LivingEntity target = rayEntity(p, RANGE_RAY);
        double mult = applyRelicBonus(st, RelicType.COIN);

        if (target != null){
            double dmg = pvpScale(target, DMG_CURSED * mult);
            Location hit = target.getLocation().add(0,1.1,0);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, hit, 18, 0.35,0.45,0.35, 0.02);
            w.spawnParticle(Particle.WITCH,          hit, 14, 0.35,0.45,0.35, 0.00);
            w.spawnParticle(Particle.CRIT,     hit, 10, 0.25,0.35,0.25, 0.10);
            p.playSound(hit, Sound.ENTITY_WITHER_SHOOT, 1f, 1.0f);

            target.damage(Math.max(0.0, dmg), p);

            switch (rng.nextInt(3)){
                case 0 -> target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, DURATION_DEBUFF_TICKS, 0, false,false,false));
                case 1 -> target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, DURATION_DEBUFF_TICKS, 0, false,false,false));
                default -> { target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, DURATION_DEBUFF_TICKS, 1, false,false,false));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, DURATION_DEBUFF_TICKS, 0, false,false,false)); }
            }
        } else {
            Location eye = p.getEyeLocation();
            Location end = rayEnd(p, RANGE_RAY);
            drawBeam(w, eye, end, Particle.CRIT, 14);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, end, 14, 0.25,0.35,0.25, 0.02);
            p.playSound(end, Sound.ENTITY_WITHER_SHOOT, 0.8f, 1.2f);
        }

        p.sendActionBar(Component.text("저주받은 유물! §7(x" + fmt(mult) + ")", NamedTextColor.LIGHT_PURPLE));
    }

    // 발굴된 비밀 : 주변 6m 아군 랜덤 버프
    private void unearthedSecret(Player p, ExplorerState st){
        PotionEffect effect = switch (rng.nextInt(4)){
            case 0 -> new PotionEffect(PotionEffectType.STRENGTH,     DURATION_BUFF_TICKS, 0, false,false,true);
            case 1 -> new PotionEffect(PotionEffectType.SPEED,        DURATION_BUFF_TICKS, 0, false,false,true);
            case 2 -> new PotionEffect(PotionEffectType.REGENERATION, DURATION_BUFF_TICKS, 0, false,false,true);
            default -> new PotionEffect(PotionEffectType.LUCK,        DURATION_BUFF_TICKS, 0, false,false,true);
        };
        double mult = applyRelicBonus(st, RelicType.COIN);

        World w = p.getWorld();
        for (Player ally : w.getPlayers()){
            if (!ally.getWorld().equals(p.getWorld())) continue;
            if (ally.getLocation().distanceSquared(p.getLocation()) > 6*6) continue;
            ally.addPotionEffect(effect);
            w.spawnParticle(Particle.ENCHANT, ally.getLocation().add(0,1.0,0), 20, 0.5,0.6,0.5, 0.0);
            w.spawnParticle(Particle.HAPPY_VILLAGER,    ally.getLocation().add(0,1.0,0), 10, 0.35,0.45,0.35, 0.0);
        }
        p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.25f);
        p.sendActionBar(Component.text("발굴된 비밀! §7(+버프 x" + fmt(mult) + ")", NamedTextColor.GREEN));
    }

    // 고대의 호소 : 반경 10m 아군 힐 + 받피감
    private void ancientPlea(Player p, ExplorerState st){
        double mult = applyRelicBonus(st, RelicType.CRYSTAL);
        double healAmt = HEAL_PLEA * mult;

        World w = p.getWorld();
        w.spawnParticle(Particle.END_ROD, p.getLocation().add(0,1.0,0), 24, 0.6,0.8,0.6, 0.0);
        w.spawnParticle(Particle.INSTANT_EFFECT, p.getLocation().add(0,1.0,0), 30, 0.6,0.8,0.6, 0.0);
        w.playSound(p, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.1f);

        for (Player ally : w.getPlayers()){
            if (!ally.getWorld().equals(p.getWorld())) continue;
            if (ally.getLocation().distanceSquared(p.getLocation()) > RANGE_TEAM*RANGE_TEAM) continue;

            // 최대 체력 처리는 나중에 논의
            AttributeInstance attr = ally.getAttribute(Attribute.GENERIC_MAX_HEALTH);
            double max = (attr != null ? attr.getDefaultValue() : ally.getHealth()); // 임시
            ally.setHealth(Math.min(max, ally.getHealth() + Math.max(0, healAmt)));
            ally.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, DURATION_SHIELD_TICKS, 0, false,false,true));

            w.spawnParticle(Particle.HEART, ally.getLocation().add(0,1.2,0), 6, 0.3,0.4,0.3, 0.0);
            w.spawnParticle(Particle.ENCHANT, ally.getLocation().add(0,1.0,0), 18, 0.5,0.6,0.5, 0.0);
        }
        p.sendActionBar(Component.text("§b고대의 호소! §7(힐 x" + fmt(mult) + ")", NamedTextColor.AQUA));
    }

    // 봉인 해제 : AoE 피해 + 아군 흡수
    private void unsealRelic(Player p, ExplorerState st){
        RelicType pref = hasRelic(st, RelicType.COIN) ? RelicType.COIN
                : (hasRelic(st, RelicType.CRYSTAL) ? RelicType.CRYSTAL : null);
        double mult = applyRelicBonus(st, pref);
        double dmg = DMG_UNSEAL * mult;

        World w = p.getWorld();
        w.spawnParticle(Particle.EXPLOSION, p.getLocation().add(0,0.4,0), 1, 0,0,0, 0.0);
        w.spawnParticle(Particle.DRAGON_BREATH,  p.getLocation().add(0,0.8,0), 40, 0.8,1.0,0.8, 0.01);
        w.playSound(p, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1.0f);

        for (Entity e : p.getNearbyEntities(RANGE_AOE, RANGE_AOE, RANGE_AOE)){
            if (!(e instanceof LivingEntity le) || le == p) continue;
            le.damage(Math.max(0.0, pvpScale(le, dmg)), p);
            w.spawnParticle(Particle.SOUL,       le.getLocation().add(0,1.0,0), 14, 0.4,0.5,0.4, 0.02);
            w.spawnParticle(Particle.CRIT, le.getLocation().add(0,1.2,0), 10, 0.3,0.4,0.3, 0.1);
        }
        for (Player ally : w.getPlayers()){
            if (!ally.getWorld().equals(p.getWorld())) continue;
            if (ally.getLocation().distanceSquared(p.getLocation()) > RANGE_AOE*RANGE_AOE) continue;
            ally.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, DURATION_SHIELD_TICKS, 1, false,false,true));
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, ally.getLocation().add(0,1.0,0), 12, 0.3,0.4,0.3, 0.0);
        }
        p.sendActionBar(Component.text("§d봉인 해제! §7(AoE x" + fmt(mult) + ")", NamedTextColor.DARK_PURPLE));
    }

    /* ================= 유물 소비/보정 ================= */

    private boolean hasRelic(ExplorerState st, RelicType t){ return st.relics.stream().anyMatch(r->r.type==t); }

    /** 선호 유물 1개를 우선 소비, 없으면 Dust 1 소모. 반환: 이번 스킬 배수 */
    private double applyRelicBonus(ExplorerState st, RelicType preferred){
        if (preferred != null){
            RelicBuff rb = st.relics.stream().filter(r->r.type==preferred).findFirst().orElse(null);
            if (rb != null){
                if (--rb.stacks <= 0) st.relics.remove(rb);
                return 1.30; // 유물 소비 → +30%
            }
        }
        if (st.dust > 0){ st.dust--; return 1.10; } // Dust만 → +10%
        return 1.00;
    }

    /* ================= 타겟팅/궤적 ================= */

    private LivingEntity rayEntity(Player p, double range){
        RayTraceResult r = p.getWorld().rayTrace(
                p.getEyeLocation(), p.getEyeLocation().getDirection(),
                range, FluidCollisionMode.NEVER, true, 0.1,
                e -> e instanceof LivingEntity && e != p
        );
        if (r != null && r.getHitEntity() instanceof LivingEntity le) return le;
        return null;
    }

    /** 엔티티 실패 시 블럭 히트 지점 또는 공중 종점 반환 */
    private Location rayEnd(Player p, double range){
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1, ent -> false);
        if (r != null && r.getHitPosition() != null) {
            Vector v = r.getHitPosition();
            return new Location(p.getWorld(), v.getX(), v.getY(), v.getZ());
        }
        return eye.clone().add(dir.multiply(range));
    }

    /** 두 지점 사이로 간단한 레이 입자 표시 */
    private void drawBeam(World w, Location from, Location to, Particle particle, int points){
        Vector step = to.toVector().clone().subtract(from.toVector()).multiply(1.0/points);
        Location cur = from.clone();
        for (int i=0;i<points;i++){
            w.spawnParticle(particle, cur, 3, 0.02,0.02,0.02, 0.0);
            cur.add(step);
        }
    }

    /* ================= 로그 ================= */

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageLog(EntityDamageByEntityEvent e){
        if (!(e.getDamager() instanceof Player p)) return;
        if (!isExplorer(p)) return;
        DamageBoard.updateLastDamage(p, e.getFinalDamage());
    }
}
