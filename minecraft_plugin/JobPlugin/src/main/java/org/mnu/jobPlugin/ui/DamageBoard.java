package org.mnu.jobPlugin.ui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.PlayerMode;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.scheduler.BukkitTask;

// Paper API (1.20.6+). Paper가 아닐 경우 try-catch로 무시 처리
import io.papermc.paper.scoreboard.numbers.NumberFormat;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DamageBoard – 확장 가능한 사이드바
 * - 상단 타이틀 GAP을 25로 시작하여 여유를 크게 둠
 * - 직업별 섹션(겜블러/탐험가/확장용)을 서로 다른 라인대로 분리
 * - 소지금/투자금액 색상: #FAC608 (헥스)
 * - 겜블러: 투자금액 + 효과 ①~⑤ + (⑥ 럭키펀치 전용), 실시간 남은 초 표기
 */
public class DamageBoard {
    private static final String OBJ_NAME = "PLAYER_INFO";

    private static final Map<UUID, Scoreboard> BOARDS = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> LAST_DAMAGE = new ConcurrentHashMap<>();

    // 겜블러 효과(버프/디버프) 저장
    private static final class EffectSlot {
        String label;
        long   expireAt; // ms
        boolean isBuff;  // true=초록, false=빨강
        EffectSlot(String label, long expireAt, boolean isBuff) {
            this.label = label; this.expireAt = expireAt; this.isBuff = isBuff;
        }
    }
    private static final Map<UUID, List<EffectSlot>> GAMBLER_EFFECTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> GAMBLER_INVEST = new ConcurrentHashMap<>();
    private static JobPlugin plugin;
    private static BukkitTask ticker;

    /* ===================== 라인 배치 (확장성 우선) ===================== */
    // ── 상단 공통정보 (25부터 넉넉히 시작)
    private static final int S_TITLE_GAP         = 25;
    private static final int S_NICK              = 24;
    private static final int S_TITLE             = 23;
    private static final int S_MONEY             = 22;  // 소지금(#FAC608)
    // (요청) 소지금 뒤의 빈칸 제거 → 21번 라인은 더 이상 사용하지 않음
    private static final int S_MAINJOB           = 20;
    private static final int S_SUBJOB            = 19;
    private static final int S_GUILD             = 18;
    private static final int S_MODE              = 17;
    private static final int S_GAP_BEFORE_DAMAGE = 16;
    private static final int S_LAST_DAMAGE       = 15;

    // ── 겜블러 섹션 (최근 데미지 아래부터)
    private static final int S_GAMBLER_BLANK1 = 14;
    private static final int S_GAMBLER_HEADER = 13;   // §e[겜블러]
    private static final int S_GAMBLER_INVEST = 12;   // 투자금액
    private static final int S_GAMBLER_EFF_1  = 11;   // ①
    private static final int S_GAMBLER_EFF_2  = 10;   // ②
    private static final int S_GAMBLER_EFF_3  =  9;   // ③
    private static final int S_GAMBLER_EFF_4  =  8;   // ④
    private static final int S_GAMBLER_EFF_5  =  7;   // ⑤
    // ── 탐험가 섹션 (겜블러 미사용 시에만 노출)
    private static final int S_EXPLORER_BLANK =  6;
    private static final int S_EXPLORER_HDR   =  5;   // §e[유물]
    private static final int S_EXPLORER_1     =  4;
    private static final int S_EXPLORER_2     =  3;

    // ── 확장(예비 슬롯)
    private static final int S_EXT_1          =  2;
    private static final int S_EXT_2          =  1;

    // 색상: 소지금/투자금액
    private static final String HEX_MONEY = "#FAC608";

    /* ===================== 수명주기 ===================== */

    public static void init(JobPlugin mainPlugin) {
        plugin = mainPlugin;

        // 1초 주기: 소지금과 겜블러 효과 남은 시간 갱신
        if (ticker != null) ticker.cancel();
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    Scoreboard sb = BOARDS.get(p.getUniqueId());
                    if (sb == null) continue;
                    Objective obj = sb.getObjective(OBJ_NAME);
                    if (obj == null) continue;

                    trySetBlankNumberFormat(obj);

                    // 돈 갱신
                    setLine(sb, obj, S_MONEY, moneyLine(p));

                    // 겜블러 효과 카운트다운 갱신
                    renderGamblerEffects(p);

                    // 스코어보드 적용
                    if (p.getScoreboard() != sb) p.setScoreboard(sb);
                }
            } catch (Throwable ignore) {}
        }, 20L, 20L); // 1초
    }

    public static void shutdown() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        BOARDS.clear();
        LAST_DAMAGE.clear();
        GAMBLER_INVEST.clear();
        GAMBLER_EFFECTS.clear();
    }

    /* ===================== 외부 API ===================== */

    public static void updateLastDamage(Player p, double damage) {
        LAST_DAMAGE.put(p.getUniqueId(), damage);
        display(p);
    }

    /** 겜블러: 투자금액 UI 반영 */
    public static void updateGamblerInvest(Player p, int amount) {
        GAMBLER_INVEST.put(p.getUniqueId(), amount);
        Scoreboard sb = ensureSB(p);
        Objective obj = ensureObj(sb);
        // 헤더/금액
        setLine(sb, obj, S_GAMBLER_HEADER, "§e[겜블러]");
        setLine(sb, obj, S_GAMBLER_INVEST,
                ChatColor.WHITE + "투자금액 : " + hex(HEX_MONEY) + String.format("%,d", amount) + "원");
        if (p.getScoreboard() != sb) p.setScoreboard(sb);
    }

    /** 겜블러: 효과 1건 추가(버프/디버프) – ①~⑤에 채움 */
    public static void addGamblerEffect(Player p, String label, long durationMs, boolean isBuff) {
        List<EffectSlot> list = GAMBLER_EFFECTS.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
        long expireAt = System.currentTimeMillis() + Math.max(0L, durationMs);
        list.add(new EffectSlot(label, expireAt, isBuff));
        renderGamblerEffects(p);
    }

    /** 탐험가: 유물 라인 갱신 */
    public static void updateExplorerRelics(Player p, String slot1Text, String slot2Text) {
        Scoreboard sb = ensureSB(p);
        Objective obj = ensureObj(sb);

        setLine(sb, obj, S_EXPLORER_BLANK, " ");
        setLine(sb, obj, S_EXPLORER_HDR,   "§e[유물]");
        setLine(sb, obj, S_EXPLORER_1,     (slot1Text != null ? slot1Text : "§7① -"));
        setLine(sb, obj, S_EXPLORER_2,     (slot2Text != null ? slot2Text : "§7② -"));

        if (p.getScoreboard() != sb) p.setScoreboard(sb);
    }

    /** 탐험가: 유물 섹션 제거 */
    public static void clearExplorerRelics(Player p) {
        Scoreboard sb = BOARDS.get(p.getUniqueId());
        if (sb == null) return;
        Objective obj = sb.getObjective(OBJ_NAME);
        if (obj == null) return;
        removeLine(sb, obj, S_EXPLORER_BLANK);
        removeLine(sb, obj, S_EXPLORER_HDR);
        removeLine(sb, obj, S_EXPLORER_1);
        removeLine(sb, obj, S_EXPLORER_2);
    }

    /** 전체 보드(및 캐시) 초기화 – PlayerConnectionListener에서 호출 */
    public static void clear(Player p) {
        if (p == null) return;
        BOARDS.remove(p.getUniqueId());
        LAST_DAMAGE.remove(p.getUniqueId());
        GAMBLER_INVEST.remove(p.getUniqueId());
        GAMBLER_EFFECTS.remove(p.getUniqueId());
        try {
            ScoreboardManager mgr = Bukkit.getScoreboardManager();
            if (mgr != null) p.setScoreboard(mgr.getMainScoreboard());
        } catch (Throwable ignore) {}
    }

    /** 공용 보드 표시/갱신 */
    public static void display(Player p) {
        if (!p.isOnline()) return;

        Scoreboard sb = ensureSB(p);
        Objective obj = ensureObj(sb);

        // 상단 공통 정보
        setLine(sb, obj, S_TITLE_GAP, " ");
        setLine(sb, obj, S_NICK,  "§f§l닉네임 : §f" + p.getName());
        setLine(sb, obj, S_TITLE, "§f§l칭호 : §f-");
        setLine(sb, obj, S_MONEY, moneyLine(p));

        String jobData = plugin.getPlayerJobs().get(p.getUniqueId());
        String mainJob = "§7없음";
        String subJob  = "§7없음";
        if (jobData != null && !jobData.isEmpty()) {
            String[] parts = jobData.split("/");
            mainJob = parts[0];
            if (parts.length > 1) subJob = parts[1];
        }
        setLine(sb, obj, S_MAINJOB, "§f§l전공 : §f" + mainJob + " §7| §f§l부전공 : §f" + subJob);

        setLine(sb, obj, S_SUBJOB,  "§f§l소속 길드 : §f- §7| §f§l레벨 : §f" + p.getLevel());

        PlayerMode mode = plugin.getPlayerMode(p.getUniqueId());
        double lastDmg = LAST_DAMAGE.getOrDefault(p.getUniqueId(), 0.0);
        String modeLine = (mode == PlayerMode.COMBAT)
                ? "§c§l전투 모드 §7| §f§l최근 데미지 : §f" + String.format("%.1f", lastDmg)
                : "§a§l생활 모드";
        setLine(sb, obj, S_MODE, modeLine);
        removeLine(sb, obj, S_GAP_BEFORE_DAMAGE);
        removeLine(sb, obj, S_LAST_DAMAGE);
        removeLine(sb, obj, S_GUILD);

        boolean isGambler  = jobData != null && jobData.startsWith("겜블러");
        boolean isExplorer = jobData != null && jobData.startsWith("탐험가");

        if (isGambler) {
            // 겜블러 영역 활성화
            setLine(sb, obj, S_GAMBLER_BLANK1, " ");
            setLine(sb, obj, S_GAMBLER_HEADER, "§e[겜블러]");

            int invest = GAMBLER_INVEST.getOrDefault(p.getUniqueId(), 0);
            setLine(sb, obj, S_GAMBLER_INVEST,
                    ChatColor.WHITE + "투자금액 : " + hex(HEX_MONEY) + String.format("%,d", invest) + "원");
            renderGamblerEffects(p);

            // 탐험가 섹션 숨김
            clearExplorerRelics(p);
        } else if (isExplorer) {
            // 탐험가 영역 활성화(유물은 별도 API로 덮어씀)
            setLine(sb, obj, S_EXPLORER_BLANK, " ");
            setLine(sb, obj, S_EXPLORER_HDR,   "§e[유물]");
            setLine(sb, obj, S_EXPLORER_1,     "§7① -");
            setLine(sb, obj, S_EXPLORER_2,     "§7② -");

            // 겜블러 섹션 숨김
            clearGamblerSection(p, sb, obj);
        } else {
            // 둘 다 아님 → 두 섹션 정리
            clearGamblerSection(p, sb, obj);
            clearExplorerRelics(p);
        }

        if (p.getScoreboard() != sb) p.setScoreboard(sb);
    }

    /* ===================== 내부: 겜블러 렌더링 ===================== */

    private static void renderGamblerEffects(Player p) {
        Scoreboard sb = BOARDS.get(p.getUniqueId());
        if (sb == null) return;
        Objective obj = sb.getObjective(OBJ_NAME);
        if (obj == null) return;

        List<EffectSlot> list = GAMBLER_EFFECTS.get(p.getUniqueId());

        long now = System.currentTimeMillis();
        if (list != null) list.removeIf(e -> e == null || e.expireAt <= now);

        // 먼저 모두 지움(①~⑤)
        removeLine(sb, obj, S_GAMBLER_EFF_1);
        removeLine(sb, obj, S_GAMBLER_EFF_2);
        removeLine(sb, obj, S_GAMBLER_EFF_3);
        removeLine(sb, obj, S_GAMBLER_EFF_4);
        removeLine(sb, obj, S_GAMBLER_EFF_5);

        if (list != null && !list.isEmpty()) {
            // 만료가 가까운 순으로 정렬
            list.sort(Comparator.comparingLong(e -> e.expireAt));

            // 최대 5개 표시
            int max = Math.min(5, list.size());
            int[] slots = { S_GAMBLER_EFF_1, S_GAMBLER_EFF_2, S_GAMBLER_EFF_3, S_GAMBLER_EFF_4, S_GAMBLER_EFF_5 };
            String[] marks = { "①","②","③","④","⑤" };

            for (int i = 0; i < max; i++) {
                EffectSlot ef = list.get(i);
                long remainMs = Math.max(0L, ef.expireAt - now);
                long remainS = (remainMs + 999) / 1000;
                String color = ef.isBuff ? "§a" : "§c"; // 버프=초록, 디버프=빨강
                String text = marks[i] + " " + color + ef.label + " §f(" + remainS + "s)";
                setLine(sb, obj, slots[i], text);
            }
        }
    }

    private static void clearGamblerSection(Player p, Scoreboard sb, Objective obj) {
        removeLine(sb, obj, S_GAMBLER_BLANK1);
        removeLine(sb, obj, S_GAMBLER_HEADER);
        removeLine(sb, obj, S_GAMBLER_INVEST);
        removeLine(sb, obj, S_GAMBLER_EFF_1);
        removeLine(sb, obj, S_GAMBLER_EFF_2);
        removeLine(sb, obj, S_GAMBLER_EFF_3);
        removeLine(sb, obj, S_GAMBLER_EFF_4);
        removeLine(sb, obj, S_GAMBLER_EFF_5);
    }

    /* ===================== 내부 유틸 ===================== */

    private static Scoreboard ensureSB(Player p) {
        return BOARDS.computeIfAbsent(p.getUniqueId(),
                k -> Bukkit.getScoreboardManager().getNewScoreboard());
    }

    private static Objective ensureObj(Scoreboard sb) {
        Objective obj = sb.getObjective(OBJ_NAME);
        if (obj == null) {
            // 제목(Adventure)
            final Style titleStyle = Style.style(TextColor.fromHexString("#6CD3E8"), TextDecoration.BOLD);
            final Component titleComponent = Component.text("ES SERVER", titleStyle);

            obj = sb.registerNewObjective(OBJ_NAME, Criteria.DUMMY, titleComponent);
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            trySetBlankNumberFormat(obj);
        } else {
            trySetBlankNumberFormat(obj);
        }
        return obj;
    }

    private static void trySetBlankNumberFormat(Objective obj) {
        try {
            obj.setRenderType(RenderType.HEARTS);
            obj.numberFormat(NumberFormat.blank());
        } catch (Throwable ignore) {
            // Paper가 아닐 때는 무시
        }
    }

    /** 점수별 고유 엔트리 키(색코드만 사용해서 화면에 글자가 안 찍히도록) */
    private static String entryKey(int score) {
        ChatColor[] c = ChatColor.values();
        int a = Math.floorMod(score, c.length);
        int b = Math.floorMod(score / c.length + 1, c.length);
        return c[a].toString() + c[b].toString();
    }

    private static void setLine(Scoreboard sb, Objective obj, int score, String text) {
        String entry = entryKey(score);
        String teamName = "LINE_" + score;

        Team team = sb.getTeam(teamName);
        if (team == null) {
            team = sb.registerNewTeam(teamName);
            if (!team.hasEntry(entry)) team.addEntry(entry);
        } else if (!team.hasEntry(entry)) {
            team.addEntry(entry);
        }

        obj.getScore(entry).setScore(score);
        // §x 헥스/§ 색코드 파싱 적용
        team.prefix(LegacyComponentSerializer.legacySection().deserialize(text != null ? text : ""));
    }

    private static void removeLine(Scoreboard sb, Objective obj, int score) {
        String entry = entryKey(score);
        sb.resetScores(entry);
        Team team = sb.getTeam("LINE_" + score);
        if (team != null) team.unregister();
    }

    /* ================ 표시 문자열 ================ */

    private static String moneyLine(Player p) {
        double bal = 0.0;
        Economy eco = JobPlugin.economy();
        if (eco != null) {
            try { bal = eco.getBalance(p); } catch (Throwable ignore) {}
        }
        return ChatColor.WHITE + "§l소지금 : " + hex(HEX_MONEY) + formatMoney(bal) + "원";
    }

    private static String formatMoney(double amount) {
        long v = (long)Math.floor(amount);
        return String.format("%,d", v);
    }

    /** "#RRGGBB" → "§x§R§R§G§G§B§B" */
    private static String hex(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        StringBuilder sb = new StringBuilder("§x");
        for (char c : h.toCharArray()) sb.append('§').append(c);
        return sb.toString();
    }
}
