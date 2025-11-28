package org.mnu.jobPlugin.listener;

import net.milkbowl.vault.economy.Economy;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.NamespacedKey;

import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.PlayerMode;
import org.mnu.jobPlugin.api.SkillUtils;
import org.mnu.jobPlugin.ui.DamageBoard;
import org.mnu.jobPlugin.util.CaneSwordFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Gambler – 좌/우클릭 트리거, 룰렛 추가타, 코인 일괄적용, 독 II, HUD, 라스트댄스 보완, GCD폐지, 허공 좌클릭 지원, 블록파괴 제한 */
public class GamblerAbilityListener implements Listener {

    private final JobPlugin plugin;
    private final Economy econ;
    private final Random rng = new Random();

    // === 쿨타임 (ms) – config에서 '초'를 읽어 변환
    private long CD_LUCKY_COIN;
    private long CD_LUCKY_PUNCH;
    private long CD_INVEST;
    private long CD_LAST_DANCE;

    // 투자 옵션
    private int INVEST_MIN;
    private int INVEST_MAX;
    private int INVEST_DURATION_SEC;

    // 럭키 코인 애니메이션
    private int    LUCKY_COIN_COUNT;             // n개 공개
    private String COIN_HEADS_HEX   = "#FDF7AA";  // 앞면
    private String COIN_TAILS_HEX   = "#311F0E";  // 뒷면
    private String COIN_UNKNOWN_HEX = "#BA8B4E";  // 아직 공개 안된 코인   // 뒷면 색

    // 라스트 댄스 옵션
    private double LD_DAMAGE_CAP;
    private double LD_RANGE_CAP;
    private double LD_RISE_HEIGHT;
    private int    LD_RISE_DELAY_TICKS;
    private double LD_LOW_THRESHOLD;
    private double LD_HIGH_BASE;

    // 풀/가중치
    private enum BuffType   { ATK, MOVESPD, DEF, REGEN, CRIT, MONEY_GAIN, ATK_SPEED }
    private enum DebuffType { POISON2_10S, MOVESPD_DOWN, BLIND, DMG_TAKEN_UP, MONEY_LOSS, INSTANT_HP_LOSS }
    private final List<BuffType>   buffPool   = new ArrayList<>();
    private final List<DebuffType> debuffPool = new ArrayList<>();
    private final Map<String, Double> weightBuffs   = new HashMap<>();
    private final Map<String, Double> weightDebuffs = new HashMap<>();

    // 임시 상태(치명/받피증/돈획득)
    private final Map<UUID, Long> vulnerableUntil = new HashMap<>();
    private final Map<UUID, Long> critUntil       = new HashMap<>();
    private final Map<UUID, Long> moneyGainUntil  = new HashMap<>();

    // 투자금 설정 저장소
    private final Map<UUID, Integer> investAmountMap = new ConcurrentHashMap<>();

    // 추가: 라스트 댄스 쿨타임 종료시각(ms) 저장
    private final Map<UUID, Long> lastDanceCooldownUntil = new ConcurrentHashMap<>();


    // NamespacedKey – 일시 속성 버프 식별
    private final NamespacedKey kAtk;
    private final NamespacedKey kAsp;

    // 허공 좌클릭 보완 가드(중복 방지)
    private final Map<UUID, Long> swingGuardUntil = new ConcurrentHashMap<>();

    public GamblerAbilityListener(JobPlugin plugin, Economy econ) {
        this.plugin = plugin;
        this.econ   = econ;
        this.kAtk   = new NamespacedKey("gambler","buff_atk");
        this.kAsp   = new NamespacedKey("gambler","buff_atk_speed");
        reloadFromConfig();
    }

    /* ===================== 설정 로드 ===================== */
    public final void reloadFromConfig() {
        var cfg = plugin.getConfig();

        // 쿨타임 (초 → ms)
        CD_LUCKY_COIN  = 1000L * cfg.getInt("gambler.cooldowns.lucky_coin_sec", 20);
        CD_LUCKY_PUNCH = 1000L * cfg.getInt("gambler.cooldowns.lucky_punch_sec", 30);
        CD_INVEST      = 1000L * cfg.getInt("gambler.cooldowns.invest_sec", 60);
        CD_LAST_DANCE  = 1000L * cfg.getInt("gambler.cooldowns.last_dance_sec", 150);

        // 투자
        INVEST_MIN = cfg.getInt("gambler.invest.min", 10000);
        INVEST_MAX = cfg.getInt("gambler.invest.max", 100000);
        INVEST_DURATION_SEC = cfg.getInt("gambler.invest.duration_sec", 20);

        // 럭키 코인
        LUCKY_COIN_COUNT = cfg.getInt("gambler.lucky_coin.count", 5);
        COIN_HEADS_HEX   = cfg.getString("gambler.lucky_coin.heads_color", "#FDF7AA");
        COIN_TAILS_HEX   = cfg.getString("gambler.lucky_coin.tails_color", "#311F0E");
        COIN_UNKNOWN_HEX = cfg.getString("gambler.lucky_coin.unknown_color", "#BA8B4E");

        // 라스트 댄스
        LD_DAMAGE_CAP       = cfg.getDouble("gambler.last_dance.damage_cap", 200.0);
        LD_RANGE_CAP        = cfg.getDouble("gambler.last_dance.range_cap", 40.0);
        LD_RISE_HEIGHT      = cfg.getDouble("gambler.last_dance.rise_height", 2.0);
        LD_RISE_DELAY_TICKS = cfg.getInt("gambler.last_dance.rise_delay_ticks", 20);

        ConfigurationSection dp = cfg.getConfigurationSection("gambler.last_dance.damage_piecewise");
        LD_LOW_THRESHOLD = (dp != null) ? dp.getDouble("low_threshold", 100000.0) : 100000.0;
        LD_HIGH_BASE     = (dp != null) ? dp.getDouble("high_base", 70.71) : 70.71;

        // 풀
        loadPools(cfg.getStringList("gambler.pool.buffs"),
                cfg.getStringList("gambler.pool.debuffs"));

        // 가중치
        loadWeights(cfg.getConfigurationSection("gambler.weights.buffs"),
                cfg.getConfigurationSection("gambler.weights.debuffs"));
    }

    private void loadPools(List<String> buffIds, List<String> debuffIds) {
        buffPool.clear(); debuffPool.clear();

        if (buffIds == null || buffIds.isEmpty()) {
            buffPool.addAll(Arrays.asList(BuffType.values()));
        } else {
            for (String s : buffIds) {
                try { buffPool.add(BuffType.valueOf(s)); } catch (IllegalArgumentException ignore) {}
            }
            if (buffPool.isEmpty()) buffPool.addAll(Arrays.asList(BuffType.values()));
        }

        if (debuffIds == null || debuffIds.isEmpty()) {
            debuffPool.addAll(Arrays.asList(DebuffType.values()));
        } else {
            for (String s : debuffIds) {
                try { debuffPool.add(DebuffType.valueOf(s)); } catch (IllegalArgumentException ignore) {}
            }
            if (debuffPool.isEmpty()) debuffPool.addAll(Arrays.asList(DebuffType.values()));
        }
    }

    private void loadWeights(ConfigurationSection wb, ConfigurationSection wd) {
        weightBuffs.clear(); weightDebuffs.clear();
        if (wb != null) for (String k : wb.getKeys(false)) weightBuffs.put(k, wb.getDouble(k, 1.0));
        if (wd != null) for (String k : wd.getKeys(false)) weightDebuffs.put(k, wd.getDouble(k, 1.0));
    }

    /* ===================== 외부 연동 (투자금 커맨드) ===================== */
    public void setPlayerInvestAmount(UUID id, int amount) { investAmountMap.put(id, amount); }
    public int  getPlayerInvestAmount(Player p) {
        return investAmountMap.getOrDefault(p.getUniqueId(), Math.max(INVEST_MIN, Math.min(INVEST_MAX, INVEST_MIN)));
    }

    /* ===================== 직업/무기 판별 ===================== */
    private boolean isGambler(Player p) {
        String job = plugin.getPlayerJobs().get(p.getUniqueId());
        return (job != null && job.startsWith("겜블러")) || p.hasPermission("job.gambler");
    }
    private boolean isHoldingCane(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        return CaneSwordFactory.isCaneSword(main);
    }
    private boolean isCombatMode(Player p) {
        return plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.COMBAT;
    }

    /* ===================== 이벤트: 클릭 기준 ===================== */

    // ── 좌클릭(블록/허공) 허용: 코인/투자
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onLeftClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.LEFT_CLICK_AIR && e.getAction() != Action.LEFT_CLICK_BLOCK) return;

        Player p = e.getPlayer();
        if (!isGambler(p) || !isHoldingCane(p)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            return;
        }

        if (p.isSneaking()) {
            tryInvest(p);
            swingGuardUntil.put(p.getUniqueId(), System.currentTimeMillis() + 200L);
            return;
        }

        tryLuckyCoin(p);
        swingGuardUntil.put(p.getUniqueId(), System.currentTimeMillis() + 200L);
    }

    // ── 엔티티 좌클릭(공격) 허용: 코인/투자
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        if (!isGambler(p) || !isHoldingCane(p)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            swingGuardUntil.put(p.getUniqueId(), System.currentTimeMillis() + 200L);
            return;
        }

        if (p.isSneaking()) {
            tryInvest(p);
            swingGuardUntil.put(p.getUniqueId(), System.currentTimeMillis() + 200L);
            return;
        }

        tryLuckyCoin(p);
        swingGuardUntil.put(p.getUniqueId(), System.currentTimeMillis() + 200L);
    }

    // ── 허공 좌클릭 보조: ARM_SWING
    // 변경: onArmSwing
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onArmSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = e.getPlayer();
        if (!isGambler(p) || !isHoldingCane(p)) return;

        long now = System.currentTimeMillis();
        if (now < swingGuardUntil.getOrDefault(p.getUniqueId(), 0L)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            swingGuardUntil.put(p.getUniqueId(), now + 200L);
            return;
        }

        if (p.isSneaking()) {
            tryInvest(p);
            swingGuardUntil.put(p.getUniqueId(), now + 200L);
            return;
        }

        tryLuckyCoin(p);
        swingGuardUntil.put(p.getUniqueId(), now + 200L);
    }


    // 변경: onRightClick
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onRightClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!isGambler(p) || !isHoldingCane(p)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            return;
        }

        if (p.isSneaking() && isHoldingCane(p)) { // (기존 조건 유지)
            showLastDanceCooldown(p);
            return;
        }
        startLuckyPunchRoulette(p);
    }


    // 변경: onRightClickEntity
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onRightClickEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!isGambler(p) || !isHoldingCane(p)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            return;
        }

        if (p.isSneaking() && isHoldingCane(p)) {
            showLastDanceCooldown(p);
            return;
        }
        startLuckyPunchRoulette(p);
    }


    // 변경: onRightClickAtEntity
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onRightClickAtEntity(PlayerInteractAtEntityEvent e) {
        Player p = e.getPlayer();
        if (!isGambler(p) || !isHoldingCane(p)) return;

        // ★ 추가: 생활 모드 차단
        if (!isCombatMode(p)) {
            p.sendActionBar(Component.text("생활 모드에서는 스킬 사용 금지")
                    .color(TextColor.fromHexString("#FF5555")));
            return;
        }

        if (p.isSneaking() && isHoldingCane(p)) {
            showLastDanceCooldown(p);
            return;
        }
        startLuckyPunchRoulette(p);
    }


    private void showLastDanceCooldown(Player p) {
        long now = System.currentTimeMillis();
        long until = lastDanceCooldownUntil.getOrDefault(p.getUniqueId(), 0L);
        long remain = Math.max(0L, until - now);

        if (remain <= 0L) {
            p.sendActionBar(Component.text("라스트 댄스 사용 가능!")
                    .color(TextColor.fromHexString("#FAC680")));
            return;
        }
        double sec = Math.ceil(remain / 100.0) / 10.0; // 0.1초 단위
        p.sendActionBar(Component.text("라스트 댄스 쿨타임: " + sec + "초")
                .color(TextColor.fromHexString("#FAC680")));
    }


    /* ===================== 전투모드: 케인으로 블록 파괴 금지 ===================== */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void onBlockBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!isGambler(p)) return;
        if (plugin.getPlayerMode(p.getUniqueId()) == PlayerMode.COMBAT && isHoldingCane(p)) {
            e.setCancelled(true);
            p.sendActionBar(Component.text("전투 모드: 무기로 블록 파괴 불가").color(TextColor.fromHexString("#FF5555")));
        }
    }

    /* ===================== 럭키코인: 전부 공개 후 한 번에 적용 ===================== */
    private void tryLuckyCoin(Player p) {
        if (SkillUtils.onCooldown(p, "GAMBLER_LUCKY_COIN", CD_LUCKY_COIN)) return;

        List<Boolean> results = new ArrayList<>(LUCKY_COIN_COUNT);
        for (int i = 0; i < LUCKY_COIN_COUNT; i++) results.add(rng.nextBoolean());
        revealCoinsSequentiallyAndApplyOnce(p, results, 20L);
    }

    private void revealCoinsSequentiallyAndApplyOnce(Player p, List<Boolean> results, long intervalTicks) {
        // 애니메이션만 먼저
        showCoinBar(p, results, 0);
        new BukkitRunnable() {
            int i = 0;
            @Override public void run() {
                if (!p.isOnline()) { cancel(); return; }
                if (i >= results.size()) {
                    // 모든 코인 공개 완료 → 일괄 적용
                    int heads = 0, tails = 0;
                    for (boolean b : results) { if (b) heads++; else tails++; }
                    applyLuckyCoinEffectsOnce_NoRepeat(p, heads, tails);
                    cancel();
                    return;
                }
                // 공개 사운드(효과는 적용 X)
                if (results.get(i)) {
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
                } else {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
                }
                i++;
                showCoinBar(p, results, i);
            }
        }.runTaskTimer(plugin, 0L, intervalTicks);
    }

    private void showCoinBar(Player p, List<Boolean> results, int revealCount) {
        Component comp = Component.text("[럭키코인] ");
        for (int k = 0; k < results.size(); k++) {
            String hex = (k < revealCount)
                    ? (results.get(k) ? COIN_HEADS_HEX : COIN_TAILS_HEX)
                    : COIN_UNKNOWN_HEX; // 아직 공개 안된 코인
            comp = comp.append(Component.text("●").color(TextColor.fromHexString(hex)));
        }
        p.sendActionBar(comp); // 더 이상 WHITE로 덮지 않음
    }

    // 럭키코인: 전부 공개 후 일괄 적용(중복 금지 보장)
    private void applyLuckyCoinEffectsOnce_NoRepeat(Player p, int headsCount, int tailsCount) {
        // 1) 버프: 중복 금지 그대로 유지
        List<BuffType> buffs = pickUniqueByWeight(buffPool, weightBuffs, headsCount);
        for (BuffType bt : buffs) applyBuffType(p, bt);

        // 2) 디버프: 중복 금지
        Set<String> used = new HashSet<>();
        // 일반 디버프 풀은 BLIND/POISON2_10S 제외(이 둘은 7초 특수로 따로 처리)
        List<DebuffType> basePool = new ArrayList<>(debuffPool);
        basePool.remove(DebuffType.BLIND);
        basePool.remove(DebuffType.POISON2_10S);

        int applied = 0;
        while (applied < tailsCount) {
            double r = rng.nextDouble();

            // 20%: 독 I (7초) — 한 번만
            if (r < 0.20 && !used.contains("POISON7")) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 7 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "중독 I", 7_000L, false);
                used.add("POISON7");
                applied++;
                continue;
            }

            // 다음 20%: 실명 (7초) — 한 번만
            if (r < 0.40 && !used.contains("BLIND7")) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 7 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "실명", 7_000L, false);
                used.add("BLIND7");
                applied++;
                continue;
            }

            // 나머지 60%: 일반 디버프 풀에서 1개(중복 금지)
            List<DebuffType> rest = new ArrayList<>();
            for (DebuffType dt : basePool) if (!used.contains(dt.name())) rest.add(dt);

            if (!rest.isEmpty()) {
                DebuffType pick = pickWeightedOne(rest, weightDebuffs);
                if (pick != null) {
                    applyDebuffType(p, pick);
                    used.add(pick.name());
                    applied++;
                    continue;
                }
            }

            // 여기까지 못 뽑았으면, 남아있는 특수(POISON7/BLIND7)로 보충
            if (!used.contains("POISON7")) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 7 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "중독 I", 7_000L, false);
                used.add("POISON7");
                applied++;
                continue;
            }
            if (!used.contains("BLIND7")) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 7 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "실명", 7_000L, false);
                used.add("BLIND7");
                applied++;
                continue;
            }

            // 진짜로 남는 후보가 없으면 종료
            break;
        }
    }



    /* ===================== 투자 ===================== */
    private void tryInvest(Player p) {
        if (SkillUtils.onCooldown(p, "GAMBLER_INVEST", CD_INVEST)) return;
        doInvest(p);
    }

    private void doInvest(Player p) {
        int amount = getPlayerInvestAmount(p);
        if (amount < INVEST_MIN || amount > INVEST_MAX) {
            p.sendMessage(ChatColor.RED + "투자액은 " + String.format("%,d", INVEST_MIN) + " ~ " + String.format("%,d", INVEST_MAX) + " 사이여야 합니다. /투자금액 <금액>");
            return;
        }
        if (econ == null || econ.getBalance(p) < amount) {
            p.sendMessage(ChatColor.RED + "잔액이 부족합니다.");
            return;
        }
        econ.withdrawPlayer(p, amount);

        double scalar = (amount / 1000.0) / 100.0; // (투자액/1000)%
        applyTempAttackPercent(p, scalar, INVEST_DURATION_SEC * 20);

        DamageBoard.updateGamblerInvest(p, amount);
        Bukkit.getScheduler().runTask(plugin, () -> DamageBoard.updateGamblerInvest(p, amount));
        // 요구사항: 투자 효과는 보드에 넣지 않음(효과 슬롯 미표시)

        // 액션바(헥스)만 출력
        p.sendActionBar(Component.text("[투자] +" + (int)(amount/1000) + "% 공격력 ("+INVEST_DURATION_SEC+"초)")
                .color(TextColor.fromHexString("#FAC608")));
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.2f);
    }

    /* ===================== 패시브: 처치 시 확률형 수익/손실 ===================== */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || !isGambler(killer) || econ == null) return;

        double bal = Math.floor(econ.getBalance(killer));
        if (bal <= 0) return;

        double r = rng.nextDouble();
        double delta;
        if (r < 0.01) {                // 1% 대성공 +10%
            delta = Math.floor(bal * 0.10);
            econ.depositPlayer(killer, delta);
            killer.sendActionBar(Component.text("[패시브] 대성공! +" + (long)delta + "원")
                    .color(TextColor.fromHexString("#FAC608")));
            killer.playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
        } else if (r < 0.11) {         // 10% 성공 +5%
            delta = Math.floor(bal * 0.05);
            econ.depositPlayer(killer, delta);
            killer.sendActionBar(Component.text("[패시브] 성공 +" + (long)delta + "원")
                    .color(TextColor.fromHexString("#FAC608")));
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        } else if (r < 0.21) {         // 10% 실패 -5%
            delta = Math.floor(bal * 0.05);
            if (delta > 0) econ.withdrawPlayer(killer, delta);
            killer.sendActionBar(Component.text("[패시브] 실패 -" + (long)delta + "원")
                    .color(TextColor.fromHexString("#FAC608")));
            killer.playSound(killer.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        } else if (r < 0.22) {         // 1% 대실패 -10%
            delta = Math.floor(bal * 0.10);
            if (delta > 0) econ.withdrawPlayer(killer, delta);
            killer.sendActionBar(Component.text("[패시브] 대실패 -" + (long)delta + "원")
                    .color(TextColor.fromHexString("#FAC608")));
            killer.playSound(killer.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.7f);
        }
    }

    /* ===================== 라스트 댄스: 모든 피해에서 발동 ===================== */
    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onLethalDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!isGambler(p)) return;

        double hpAfter = p.getHealth() - e.getFinalDamage();
        if (hpAfter > 0) return;

        if (SkillUtils.onCooldown(p, "GAMBLER_LAST_DANCE", CD_LAST_DANCE)) return;

        e.setCancelled(true);

        lastDanceCooldownUntil.put(p.getUniqueId(), System.currentTimeMillis() + CD_LAST_DANCE);

        Location start = p.getLocation().clone();
        Location apex  = start.clone().add(0, LD_RISE_HEIGHT, 0);

        p.setInvulnerable(true);
        p.setGravity(false);
        p.teleport(apex);
        p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, LD_RISE_DELAY_TICKS, 1, true, false));

        double money  = (econ != null ? econ.getBalance(p) : 0.0);
        double damage = computeLastDanceDamage(money);
        double range  = computeLastDanceRange(money);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            World w = apex.getWorld();
            if (w != null) {
                w.spawnParticle(Particle.EXPLOSION, apex, 1);
                w.playSound(apex, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            }
            for (Entity ent : apex.getWorld().getNearbyEntities(apex, range, range, range)) {
                if (!(ent instanceof LivingEntity le) || le.equals(p)) continue;
                le.damage(damage, p);
            }
            if (econ != null && money > 0) econ.withdrawPlayer(p, money);

            p.setInvulnerable(false);
            p.setGravity(true);
            try { p.setHealth(0.0); } catch (Throwable ignore) { p.damage(1000.0); }
        }, LD_RISE_DELAY_TICKS);
    }

    /* ===================== 전투 훅(치명/받피증) ===================== */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onCombat(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player attacker)) return;

        if (System.currentTimeMillis() < critUntil.getOrDefault(attacker.getUniqueId(), 0L)) {
            if (rng.nextDouble() < 0.25) e.setDamage(e.getDamage() * 1.5);
        }

        if (e.getEntity() instanceof LivingEntity victim) {
            if (System.currentTimeMillis() < vulnerableUntil.getOrDefault(victim.getUniqueId(), 0L)) {
                e.setDamage(e.getDamage() * 1.20);
            }
        }
    }

    /* ===================== 럭키 펀치: 룰렛 → 추가타 ===================== */

    private static final class LastHit {
        public final LivingEntity target;
        public final double damage;
        public final long time;
        LastHit(LivingEntity t, double d, long tm) { target = t; damage = d; time = tm; }
    }
    private final Map<UUID, LastHit> lastHitMap = new ConcurrentHashMap<>();

    private enum Special { NONE, KILL_444, HALF_666, SEVEN777 }
    private static final class PendingRoulette {
        public final int d1, d2, d3;
        public final double mult;
        public final Special special;
        public final long expireAt;
        PendingRoulette(int a,int b,int c,double m,Special sp,long exp){
            d1=a; d2=b; d3=c; mult=m; special=sp; expireAt=exp;
        }
    }
    private final Map<UUID, PendingRoulette> pendingRoulette = new ConcurrentHashMap<>();

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDealDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        if (!isGambler(p) || !isHoldingCane(p)) return;
        if (!(e.getEntity() instanceof LivingEntity le)) return;

        lastHitMap.put(p.getUniqueId(), new LastHit(le, e.getFinalDamage(), System.currentTimeMillis()));

        PendingRoulette pr = pendingRoulette.get(p.getUniqueId());
        if (pr != null && System.currentTimeMillis() <= pr.expireAt) {
            applyLuckyPunchFollowUp(p, le, e.getFinalDamage(), pr);
            pendingRoulette.remove(p.getUniqueId());
        }
    }

    // 변경: startLuckyPunchRoulette
    private void startLuckyPunchRoulette(Player p) {
        if (SkillUtils.onCooldown(p, "GAMBLER_LUCKY_PUNCH", CD_LUCKY_PUNCH)) return;

        final long start = System.currentTimeMillis();
        final long durationMs = 2000; // 2초 도는 연출
        new BukkitRunnable() {
            @Override public void run() {
                long now = System.currentTimeMillis();
                if (!p.isOnline()) { cancel(); return; }
                if (now - start >= durationMs) {
                    int a = rng.nextInt(10), b = rng.nextInt(10), c = rng.nextInt(10);
                    var res = computeRoulette(a, b, c);
                    String txt = String.format("[룰렛] %d|%d|%d → %s",
                            a,b,c, (res.special==Special.KILL_444?"즉사": res.special==Special.HALF_666?"체력 절반":
                                    res.special==Special.SEVEN777?"x7": String.format("x%.2f", res.mult)));
                    p.sendActionBar(Component.text(txt).color(TextColor.fromHexString("#FAC680")));

                    LastHit lh = lastHitMap.get(p.getUniqueId());
                    long now2 = System.currentTimeMillis();
                    PendingRoulette pr = new PendingRoulette(a,b,c,res.mult,res.special, now2 + 3000);
                    if (lh != null && (now2 - lh.time) <= 1500 && lh.target.isValid() && !lh.target.isDead()) {
                        applyLuckyPunchFollowUp(p, lh.target, lh.damage, pr);
                    } else {
                        pendingRoulette.put(p.getUniqueId(), pr);
                    }

                    // 종료 사운드
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
                    cancel();
                    return;
                }
                // 회전 중: 액션바 표시 + 회전 사운드(점점 피치↑)
                int x = rng.nextInt(10), y = rng.nextInt(10), z = rng.nextInt(10);
                p.sendActionBar(Component.text(String.format("[룰렛] %d|%d|%d", x,y,z))
                        .color(TextColor.fromHexString("#FAC680")));

                // 진행률 기반 피치 계산 (0.8 → 1.8)
                double progress = Math.min(1.0, (now - start) / (double) durationMs);
                float pitch = (float)(0.8 + progress * 1.0);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, pitch);
            }
        }.runTaskTimer(plugin, 0L, 4L); // 0.2초 간격
    }


    private static final class RouletteResult { final Special special; final double mult;
        RouletteResult(Special s, double m){ special=s; mult=m; } }

    private RouletteResult computeRoulette(int a, int b, int c) {
        if (a==4 && b==4 && c==4) return new RouletteResult(Special.KILL_444, 0);
        if (a==6 && b==6 && c==6) return new RouletteResult(Special.HALF_666, 0);
        if (a==7 && b==7 && c==7) return new RouletteResult(Special.SEVEN777, 7.0);

        // 012, 123, 234, ..., 789 (연속증가)
        if ((a==0 && b==1 && c==2) || (b==a+1 && c==b+1)) {
            return new RouletteResult(Special.NONE, 1.0);
        }

        double mult = 1.0;
        if (a==7) mult *= 1.5;
        if (b==7) mult *= 2.0;
        if (c==7) mult *= 2.2;
        return new RouletteResult(Special.NONE, mult);
    }

    private void applyLuckyPunchFollowUp(Player p, LivingEntity target, double baseDamage, PendingRoulette pr) {
        new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || !target.isValid() || target.isDead()) return;

                switch (pr.special) {
                    case KILL_444 -> {
                        double huge = 9_999_999;
                        target.damage(huge, p);
                    }
                    case HALF_666 -> {
                        double d = Math.max(1.0, target.getHealth() * 0.5);
                        target.damage(d, p);
                    }
                    case SEVEN777 -> {
                        target.damage(baseDamage * 7.0, p);
                    }
                    case NONE -> {
                        target.damage(baseDamage * Math.max(1.0, pr.mult), p);
                    }
                }
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 1.2f);
                target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0,1,0), 12);
            }
        }.runTaskLater(plugin, 24L); // 0.5초(10틱) 후
    }

    /* ===================== 버프/디버프 공통 적용기 ===================== */

    private void applyBuffType(Player p, BuffType bt) {
        switch (bt) {
            case ATK -> {
                applyTempAttackPercent(p, 0.20, 10 * 20);
                DamageBoard.addGamblerEffect(p, "공격력 +20%", 10_000L, true);
            }
            case MOVESPD -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 10 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "이동 속도 증가", 10_000L, true);
            }
            case DEF -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 10 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "저항(피해감소)", 10_000L, true);
            }
            case REGEN -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 5 * 20, 2, true, false));
                DamageBoard.addGamblerEffect(p, "재생 III", 5_000L, true);
            }
            case CRIT -> {
                critUntil.put(p.getUniqueId(), System.currentTimeMillis() + 10_000L);
                DamageBoard.addGamblerEffect(p, "치명타 확률 +25%", 10_000L, true);
            }
            case MONEY_GAIN -> {
                moneyGainUntil.put(p.getUniqueId(), System.currentTimeMillis() + 20_000L);
                DamageBoard.addGamblerEffect(p, "돈 획득 +50%", 20_000L, true);
            }
            case ATK_SPEED -> {
                applyTempAttackSpeedPercent(p, 0.20, 10 * 20);
                DamageBoard.addGamblerEffect(p, "공격 속도 +20%", 10_000L, true);
            }
        }
    }

    private void applyDebuffType(Player p, DebuffType dt) {
        switch (dt) {
            case POISON2_10S -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 10 * 20, 1, true, false)); // II
                DamageBoard.addGamblerEffect(p, "독 II", 10_000L, false);
            }
            case MOVESPD_DOWN -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 10 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "이동 속도 감소", 10_000L, false);
            }
            case BLIND -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 10 * 20, 0, true, false));
                DamageBoard.addGamblerEffect(p, "실명", 10_000L, false);
            }
            case DMG_TAKEN_UP -> {
                vulnerableUntil.put(p.getUniqueId(), System.currentTimeMillis() + 10_000L);
                DamageBoard.addGamblerEffect(p, "받는 피해 +20%", 10_000L, false);
            }
            case MONEY_LOSS -> {
                if (econ != null) {
                    double bal = econ.getBalance(p);
                    double loss = Math.floor(bal * 0.05);
                    if (loss > 0) {
                        econ.withdrawPlayer(p, loss);
                        p.sendMessage(ChatColor.RED + "돈을 잃었습니다. -" + (int)loss + "원");
                        DamageBoard.addGamblerEffect(p, "금전 손실", 3_000L, false);
                    }
                }
            }
            case INSTANT_HP_LOSS -> {
                AttributeInstance attr = p.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                double maxHp = (attr != null) ? attr.getValue() : 20.0;
                double dmg = Math.max(1.0, maxHp * 0.10);
                p.damage(dmg);
                DamageBoard.addGamblerEffect(p, "즉시 피해", 2_000L, false);
            }
        }
    }

    /* ===================== 유틸 ===================== */

    private <E extends Enum<E>> List<E> pickUniqueByWeight(List<E> pool, Map<String, Double> weights, int need) {
        List<E> out = new ArrayList<>();
        if (need <= 0 || pool.isEmpty()) return out;
        need = Math.min(need, pool.size());

        // 가중 랜덤 뽑기(중복 방지)
        List<E> candidates = new ArrayList<>(pool);
        for (int i = 0; i < need; i++) {
            double total = 0.0;
            for (E e : candidates) total += Math.max(0.0, weights.getOrDefault(e.name(), 1.0));
            double r = rng.nextDouble() * (total > 0 ? total : candidates.size());
            double acc = 0.0;
            E pick = candidates.get(0);
            for (E e : candidates) {
                acc += Math.max(0.0, weights.getOrDefault(e.name(), 1.0));
                if (r <= acc) { pick = e; break; }
            }
            out.add(pick);
            candidates.remove(pick);
        }
        return out;
    }

    // 디버프에서 1개만 가중치로 뽑기
    private <E extends Enum<E>> E pickWeightedOne(List<E> pool, Map<String, Double> weights) {
        if (pool.isEmpty()) return null;
        double total = 0.0;
        for (E e : pool) total += Math.max(0.0, weights.getOrDefault(e.name(), 1.0));
        double r = rng.nextDouble() * (total > 0 ? total : pool.size());
        double acc = 0.0;
        E pick = pool.get(0);
        for (E e : pool) {
            acc += Math.max(0.0, weights.getOrDefault(e.name(), 1.0));
            if (r <= acc) { pick = e; break; }
        }
        return pick;
    }


    private void applyTempAttackPercent(Player p, double scalar, int durationTicks) {
        AttributeInstance inst = p.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
        if (inst == null) return;
        removeModifierByKey(inst, kAtk);
        AttributeModifier mod = new AttributeModifier(kAtk, scalar, AttributeModifier.Operation.ADD_SCALAR);
        inst.addTransientModifier(mod);
        SkillUtils.sendDurationBar(p, "공격력 +" + (int)(scalar*100) + "%", System.currentTimeMillis(), durationTicks * 50L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> removeModifierByKey(inst, kAtk), durationTicks);
    }

    private void applyTempAttackSpeedPercent(Player p, double scalar, int durationTicks) {
        AttributeInstance inst = p.getAttribute(Attribute.GENERIC_ATTACK_SPEED);
        if (inst == null) return;
        removeModifierByKey(inst, kAsp);
        AttributeModifier mod = new AttributeModifier(kAsp, scalar, AttributeModifier.Operation.ADD_SCALAR);
        inst.addTransientModifier(mod);
        SkillUtils.sendDurationBar(p, "공격 속도 +" + (int)(scalar*100) + "%", System.currentTimeMillis(), durationTicks * 50L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> removeModifierByKey(inst, kAsp), durationTicks);
    }

    private void removeModifierByKey(AttributeInstance inst, NamespacedKey key) {
        try {
            AttributeModifier existing = inst.getModifier(key);
            if (existing != null) inst.removeModifier(existing);
        } catch (Throwable ignore) {}
    }

    private double computeLastDanceDamage(double money) {
        double base = (money <= LD_LOW_THRESHOLD)
                ? Math.sqrt(money / 20.0)
                : LD_HIGH_BASE + Math.sqrt((money - LD_LOW_THRESHOLD) / 10.0);
        return Math.min(LD_DAMAGE_CAP, base);
    }

    private double computeLastDanceRange(double money) {
        return Math.min(LD_RANGE_CAP, Math.sqrt(money / 1000.0));
    }

    /** "#RRGGBB" → "§x§R§R§G§G§B§B" */
    private String hex(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        StringBuilder sb = new StringBuilder("§x");
        for (char c : h.toCharArray()) sb.append('§').append(c);
        return sb.toString();
    }
}
