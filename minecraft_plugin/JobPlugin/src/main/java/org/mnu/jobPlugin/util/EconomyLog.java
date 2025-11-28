package org.mnu.jobPlugin.util;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.mnu.jobPlugin.JobPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Stream;

/**
 * CSV 경제 로그 유틸
 * 파일 경로: plugins/JobPlugin/logs/econ/YYYY-MM/econ-YYYY-MM-DD.csv
 * 컬럼: ts,type,by,by_uuid,from,from_uuid,to,to_uuid,amount,set,diff,count,state
 *  - 사용하지 않는 값은 빈 칸으로 둡니다.
 */
public final class EconomyLog {
    private static JobPlugin plugin;
    private static boolean enabled;
    private static ZoneId zone;
    private static int retentionDays;

    private static final DateTimeFormatter YM  = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TS  = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private EconomyLog() {}

    /* ===================== 라이프사이클 ===================== */

    public static void init(JobPlugin p) {
        plugin = p;
        enabled = plugin.getConfig().getBoolean("log.enabled", true);
        zone = ZoneId.of(plugin.getConfig().getString("log.timezone", "Asia/Seoul"));
        retentionDays = plugin.getConfig().getInt("log.retentionDays", 30);

        try { Files.createDirectories(baseDir()); } catch (IOException ignore) {}

        // 매일 24시간 주기로 오래된 파일 정리 (서버 켜져 있을 때 수행)
        new BukkitRunnable() {
            @Override public void run() { pruneOldLogs(); }
        }.runTaskTimerAsynchronously(plugin, 20L * 10, 20L * 60 * 60 * 24); // 10초 후 시작
    }

    public static void shutdown() {
        // no-op (모든 쓰기는 즉시 비동기 처리)
    }

    /* ===================== 기록 API ===================== */

    /** 플레이어 간 송금 */
    public static void transfer(Player from, OfflinePlayer to, long amount) {
        if (!enabled) return;
        writeCsv(
                "TRANSFER",
                from.getName(), from.getUniqueId().toString(),
                from.getName(), from.getUniqueId().toString(),
                nameOf(to), uuidOf(to),
                String.valueOf(amount), "", "", "", ""
        );
    }

    /** 관리자 압류 */
    public static void seize(String admin, OfflinePlayer target, long amount) {
        if (!enabled) return;
        writeCsv(
                "SEIZE",
                admin, "",
                "", "",
                nameOf(target), uuidOf(target),
                String.valueOf(amount), "", "", "", ""
        );
    }

    /** 관리자 재산 설정 */
    public static void setWealth(String admin, OfflinePlayer target, long set, long diff) {
        if (!enabled) return;
        writeCsv(
                "SET",
                admin, "",
                "", "",
                nameOf(target), uuidOf(target),
                "", String.valueOf(set), String.valueOf(diff), "", ""
        );
    }

    /** 온라인 전체 일괄 지급 */
    public static void giveAll(String admin, long amount, int count) {
        if (!enabled) return;
        writeCsv(
                "GIVEALL",
                admin, "",
                "", "",
                "", "",
                String.valueOf(amount), "", "", String.valueOf(count), ""
        );
    }

    /** 본인 '받기 차단/허용' 토글 */
    public static void toggleReceive(String who, boolean on) {
        if (!enabled) return;
        writeCsv(
                "BLOCK_RECEIVE",
                who, "",
                "", "",
                "", "",
                "", "", "", "", on ? "ON" : "OFF"
        );
    }

    /** 관리자: 대상의 '받기 차단' 강제 on/off */
    public static void adminReceive(String admin, OfflinePlayer target, boolean on) {
        if (!enabled) return;
        writeCsv(
                "ADMIN_BLOCK_RECEIVE",
                admin, "",
                "", "",
                nameOf(target), uuidOf(target),
                "", "", "", "", on ? "ON" : "OFF"
        );
    }

    /** 관리자: 대상의 '보내기 금지' 강제 on/off */
    public static void adminSend(String admin, OfflinePlayer target, boolean on) {
        if (!enabled) return;
        writeCsv(
                "ADMIN_BLOCK_SEND",
                admin, "",
                "", "",
                nameOf(target), uuidOf(target),
                "", "", "", "", on ? "ON" : "OFF"
        );
    }

    /* ============ 조회 보조: 오늘 로그의 마지막 N줄(헤더 제외) ============ */
    public static List<String> tailToday(int last) throws IOException {
        Path f = fileFor(LocalDate.now(zone));
        if (!Files.exists(f)) return List.of();
        List<String> all = Files.readAllLines(f, StandardCharsets.UTF_8);
        if (all.isEmpty()) return List.of();
        int from = Math.max(1, all.size() - last); // 헤더(0) 제외
        return all.subList(from, all.size());
    }

    /* ===================== 내부 구현 ===================== */

    private static void writeCsv(
            String type,
            String by, String byUuid,
            String from, String fromUuid,
            String to, String toUuid,
            String amount, String set, String diff, String count, String state
    ) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                ZonedDateTime now = ZonedDateTime.now(zone);
                Path dir = baseDir().resolve(now.format(YM));
                Files.createDirectories(dir);
                Path file = dir.resolve("econ-" + now.format(YMD) + ".csv");

                // 파일 없으면 헤더 작성
                if (Files.notExists(file)) {
                    String header = String.join(",",
                            "ts","type","by","by_uuid","from","from_uuid","to","to_uuid",
                            "amount","set","diff","count","state"
                    ) + System.lineSeparator();
                    Files.writeString(file, header, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }

                String ts = now.format(TS);
                String line = String.join(",",
                        csv(ts),
                        csv(type),
                        csv(by), csv(byUuid),
                        csv(from), csv(fromUuid),
                        csv(to), csv(toUuid),
                        csv(amount), csv(set), csv(diff), csv(count), csv(state)
                ) + System.lineSeparator();

                Files.writeString(file, line, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to write econ CSV: " + e.getMessage());
            }
        });
    }

    /** CSV 필드 인코딩: 항상 따옴표로 감싸고 내부 따옴표는 2번 반복 */
    private static String csv(String v) {
        if (v == null) v = "";
        String escaped = v.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private static void pruneOldLogs() {
        try (Stream<Path> months = Files.list(baseDir())) {
            final LocalDate cutoff = LocalDate.now(zone).minusDays(retentionDays);
            months.filter(Files::isDirectory).forEach(monthDir -> {
                try (Stream<Path> files = Files.list(monthDir)) {
                    files.filter(p -> p.getFileName().toString().startsWith("econ-"))
                            .filter(p -> olderThan(p, cutoff))
                            .forEach(p -> {
                                try { Files.deleteIfExists(p); } catch (IOException ignore) {}
                            });
                } catch (IOException ignore) {}
                // 빈 월 폴더 삭제
                try (Stream<Path> check = Files.list(monthDir)) {
                    if (check.findAny().isEmpty()) Files.deleteIfExists(monthDir);
                } catch (IOException ignore) {}
            });
        } catch (IOException ignore) {}
    }

    private static boolean olderThan(Path file, LocalDate cutoff) {
        String name = file.getFileName().toString(); // econ-YYYY-MM-DD.csv
        try {
            String date = name.substring(5, 15);
            LocalDate d = LocalDate.parse(date);
            return d.isBefore(cutoff);
        } catch (Exception e) { return false; }
    }

    private static Path fileFor(LocalDate date) {
        // 예: plugins/JobPlugin/logs/econ/2025-09/econ-2025-09-18.csv
        Path dir = baseDir().resolve(date.format(YM));
        return dir.resolve("econ-" + date.format(YMD) + ".csv");
    }


    private static Path baseDir() {
        return plugin.getDataFolder().toPath().resolve("logs").resolve("econ");
    }

    private static String nameOf(OfflinePlayer p) {
        return p.getName() == null ? "unknown" : p.getName();
    }
    private static String uuidOf(OfflinePlayer p) {
        return p.getUniqueId() == null ? "" : p.getUniqueId().toString();
    }
}
