package org.mnu.jobPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.util.EconomyLog;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /거래로그 [줄수]
 * - 오늘 CSV 로그의 마지막 N줄을 읽어 사람이 읽기 좋은 형식으로 출력
 * - 권한: jobplugin.admin.log (OP 기본)
 */
public class EconomyLogCommand implements CommandExecutor, TabCompleter {

    private final JobPlugin plugin;

    public EconomyLogCommand(JobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("jobplugin.admin.log")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        int lines = 20; // 기본 20줄
        if (args.length >= 1) {
            try {
                lines = Math.max(1, Math.min(500, Integer.parseInt(args[0])));
            } catch (NumberFormatException e) {
                sender.sendMessage("§e사용법: /거래로그 [줄수]");
                return true;
            }
        }

        final int n = lines;
        // 파일 I/O는 비동기로
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<String> raw;
            try {
                raw = EconomyLog.tailToday(n);
            } catch (IOException e) {
                // 메인 스레드로 메시지 전송
                final String err = e.getMessage();
                Bukkit.getScheduler().runTask(plugin, () ->
                        sender.sendMessage("§c로그 읽기 실패: " + err));
                return;
            }

            // CSV 파싱 → 사람이 읽기 쉬운 문자열로 변환
            List<String> pretty = new ArrayList<>();
            for (String line : raw) {
                List<String> f = parseCsvLine(line);
                // 컬럼: ts,type,by,by_uuid,from,from_uuid,to,to_uuid,amount,set,diff,count,state
                // 사이즈 보정
                while (f.size() < 13) f.add("");
                String ts      = f.get(0);
                String type    = f.get(1);
                String by      = f.get(2);
                String from    = f.get(4);
                String to      = f.get(6);
                String amount  = f.get(8);
                String set     = f.get(9);
                String diff    = f.get(10);
                String count   = f.get(11);
                String state   = f.get(12);

                StringBuilder sb = new StringBuilder();
                sb.append("§7[").append(ts).append("] §f").append(type);

                // 유형별로 핵심 정보만 간결하게 표시
                switch (type) {
                    case "TRANSFER" -> sb.append(" §8| §7from §f").append(from)
                            .append(" §7-> to §f").append(to)
                            .append(" §8| §7amount §f").append(commas(amount));
                    case "SEIZE" -> sb.append(" §8| §7by §f").append(by)
                            .append(" §7target §f").append(to)
                            .append(" §8| §7amount §f").append(commas(amount));
                    case "SET" -> sb.append(" §8| §7by §f").append(by)
                            .append(" §7target §f").append(to)
                            .append(" §8| §7set §f").append(commas(set))
                            .append(" §8(§7diff §f").append(commas(diff)).append("§8)");
                    case "GIVEALL" -> sb.append(" §8| §7by §f").append(by)
                            .append(" §8| §7amount §f").append(commas(amount))
                            .append(" §8| §7count §f").append(count);
                    case "BLOCK_RECEIVE" -> sb.append(" §8| §7who §f").append(by)
                            .append(" §8| §7state §f").append(state);
                    case "ADMIN_BLOCK_RECEIVE" -> sb.append(" §8| §7by §f").append(by)
                            .append(" §7target §f").append(to)
                            .append(" §8| §7state §f").append(state);
                    case "ADMIN_BLOCK_SEND" -> sb.append(" §8| §7by §f").append(by)
                            .append(" §7target §f").append(to)
                            .append(" §8| §7state §f").append(state);
                    default -> {
                        // 알 수 없는 타입은 전체 필드 축약 표시
                        sb.append(" §8| ").append(Arrays.toString(f.toArray()));
                    }
                }
                pretty.add(sb.toString());
            }

            // 메인 스레드에서 메시지 출력
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (pretty.isEmpty()) {
                    sender.sendMessage("§7(오늘 로그 없음)");
                } else {
                    sender.sendMessage("§6===== 오늘 거래 로그 (마지막 " + n + "줄) =====");
                    for (String s : pretty) sender.sendMessage(s);
                }
            });
        });

        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("jobplugin.admin.log")) return List.of();
        if (args.length == 1) return List.of("10","20","50","100","200");
        return List.of();
    }

    /* =============== CSV 파서(따옴표/콤마 처리) =============== */

    private static List<String> parseCsvLine(String line) {
        List<String> out = new ArrayList<>();
        if (line == null || line.isEmpty()) return out;

        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        // 이스케이프된 따옴표
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(ch);
                }
            } else { // not in quotes
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    out.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(ch);
                }
            }
        }
        out.add(cur.toString());
        return out;
    }

    private static String commas(String num) {
        try {
            long v = Long.parseLong(num);
            return String.format("%,d", v);
        } catch (Exception e) {
            return num == null ? "" : num;
        }
    }
}
