package org.mnu.jobPlugin.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.mnu.jobPlugin.ui.DamageBoard;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.bukkit.World;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 공용 스킬 유틸 모음
 * - 손에 검 체크, 공격력, 쿨타임, 액션바 ■ 타이머, 전방 히트박스 등
 */
public final class SkillUtils {

    private SkillUtils() {}

    /** 쿨타임 시작 시각 저장 (playerUUID -> (skillName -> lastStartMs)) */
    private static final Map<UUID, Map<String, Long>> LAST_USE = new ConcurrentHashMap<>();

    /** 플레이어가 "검"을 들고 있는지 (메인핸드) */
    public static boolean hasSword(Player p) {
        var item = p.getInventory().getItemInMainHand();
        return item != null && item.getType().name().endsWith("_SWORD");
    }

    /** 현재 공격력(장비/버프 포함 최종값) */
    public static double getAttack(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
        return (inst != null ? inst.getValue() : 1.0);
    }

    /**
     * 쿨타임 체크.
     * - 쿨중이면 남은시간을 액션바(■ 좌→우)로 표시하고 true 반환(스킬 중단)
     * - 쿨이 끝났다면 시작 시각을 지금으로 갱신하고 false 반환(스킬 진행)
     */
    public static boolean onCooldown(Player p, String skillName, long cooldownMs) {
        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();
        Map<String, Long> map = LAST_USE.computeIfAbsent(id, k -> new ConcurrentHashMap<>());
        long last = map.getOrDefault(skillName, 0L);
        long passed = now - last;
        if (passed < cooldownMs) {
            // 쿨다운 바(좌→우 채우기)
            sendCooldownBar(p, skillName, last, cooldownMs);
            return true;
        }
        map.put(skillName, now);
        return false;
    }

    /* =========================
     * 액션바 타이머 (■)
     * - 쿨타임: 좌→우 채우기
     * - 지속시간: 우→좌 줄어들기
     * ========================= */

    public static void sendCooldownBar(Player p, String title, long startMs, long totalMs) {
        sendBar(p, title, startMs, totalMs, true);
    }

    public static void sendDurationBar(Player p, String title, long startMs, long totalMs) {
        sendBar(p, title, startMs, totalMs, false);
    }

    private static void sendBar(Player p, String title, long start, long total, boolean leftToRightFill) {
        final int blocks = 10; // ■ 10개
        long now = System.currentTimeMillis();
        long remain = Math.max(0L, (start + total) - now);

        double ratioRemain = total <= 0 ? 0 : (double) remain / (double) total;
        ratioRemain = Math.min(1.0, Math.max(0.0, ratioRemain));

        int active; // 초록 ■ 개수
        if (leftToRightFill) { // 쿨타임 (좌→우 채우기)
            // 경과 비율에 따라 active 블록 수가 증가
            active = (int) Math.round((1.0 - ratioRemain) * blocks);
        } else { // 지속시간 (우→좌 감소)
            // 남은 비율에 따라 active 블록 수가 감소
            active = (int) Math.round(ratioRemain * blocks);
        }
        active = Math.min(blocks, Math.max(0, active));
        int inactive = blocks - active;

        // 색상: 초록(활성), 진회색(비활성)
        String green = ChatColor.GREEN + "■";
        String dark = ChatColor.DARK_GRAY + "■";

        String bar;
        // active 계산 방식이 다르므로, 바 구성은 동일하게 하여 원하는 효과를 구현
        bar = green.repeat(active) + dark.repeat(inactive);

        p.sendActionBar(Component.text(title + " " + bar, NamedTextColor.WHITE));
    }

    /* =========================
     * 전방 히트박스
     * - 플레이어 기준 전방 사각 박스에 있는 엔티티들 피해
     *
     * 사용법:
     * forwardStart : 전방 거리 시작 (예: 0 = 발 앞부터)
     * forwardEnd   : 전방 거리 끝   (예: 5 = 5칸까지)
     * halfWidth    : 좌/우 반폭      (예: 1.5 = 좌우 1.5칸)
     * halfHeight   : 상/하 반높이    (예: 2 = 위아래 2칸)
     * damage       : 입힐 피해량
     * ========================= */
    public static void hitBox(Player p, double forwardStart, double forwardEnd,
                              double halfWidth, double halfHeight, double damage) {

        Location loc = p.getLocation();
        Vector forward = loc.getDirection().setY(0).normalize();
        if (forward.lengthSquared() == 0) forward = new Vector(0, 0, 1);

        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        Vector origin = loc.toVector();

        double minF = Math.min(forwardStart, forwardEnd);
        double maxF = Math.max(forwardStart, forwardEnd);

        World w = p.getWorld();

        for (Entity e : p.getNearbyEntities(maxF + 1.0, halfHeight + 1.0, maxF + 1.0)) {
            if (!(e instanceof LivingEntity t) || t.equals(p)) continue;

            Vector rel = t.getLocation().toVector().subtract(origin);
            // 수직 거리
            double dy = Math.abs(t.getLocation().getY() - loc.getY());
            if (dy > halfHeight) continue;

            // 전방/좌우 투영
            double f = rel.dot(forward);  // 전방 성분(+가 전방, -가 후방)
            double s = rel.dot(right);    // 좌우 성분(+우, -좌)

            if (f < minF || f > maxF) continue;
            if (Math.abs(s) > halfWidth) continue;

            t.damage(damage, p);
            DamageBoard.updateLastDamage(p, damage);
        }
    }
}