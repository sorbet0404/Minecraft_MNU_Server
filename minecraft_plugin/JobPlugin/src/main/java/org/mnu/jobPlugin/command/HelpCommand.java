package org.mnu.jobPlugin.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.*;
import org.bukkit.plugin.PluginDescriptionFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mnu.jobPlugin.JobPlugin;

import java.util.*;
import java.util.stream.Collectors;

/**
 * /도움말 [페이지] [검색어...]
 *  - plugin.yml 의 commands 섹션을 읽어 목록을 표시
 *  - 각 항목: /명령어  - 설명
 *             사용법: <usage>
 *             별칭: alias1, alias2 ...
 *  - 하단 네비게이션: [이전] [다음] 클릭으로 페이지 이동 (검색어 유지)
 */
public class HelpCommand implements CommandExecutor, TabCompleter {

    private static final int PAGE_SIZE = 10;
    private final JobPlugin plugin;

    public HelpCommand(JobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        // 인자 파싱: 숫자는 페이지, 그 외는 검색어(복수 단어 허용)
        int page = 1;
        List<String> filterTerms = new ArrayList<>();
        for (String a : args) {
            if (a.matches("\\d+")) page = Math.max(1, Integer.parseInt(a));
            else filterTerms.add(a);
        }
        String filter = filterTerms.isEmpty() ? null : String.join(" ", filterTerms).toLowerCase(Locale.ROOT);

        List<Entry> entries = loadEntriesFromPluginYml();
        if (filter != null) {
            String f = filter;
            entries = entries.stream()
                    .filter(e -> e.nameLc.contains(f)
                            || e.descLc.contains(f)
                            || e.usageLc.contains(f)
                            || e.aliasesLc.stream().anyMatch(a -> a.contains(f)))
                    .collect(Collectors.toList());
        }

        if (entries.isEmpty()) {
            sender.sendMessage(Component.text("표시할 명령이 없습니다.", NamedTextColor.GRAY)
                    .append(filter != null ? Component.text(" (검색어: " + filter + ")", NamedTextColor.DARK_GRAY) : Component.empty()));
            return true;
        }

        entries.sort(Comparator.comparing(e -> e.name, String.CASE_INSENSITIVE_ORDER));

        int maxPage = Math.max(1, (int)Math.ceil(entries.size() / (double) PAGE_SIZE));
        page = Math.min(page, maxPage);
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, entries.size());

        // 헤더
        Component header = Component.text("===== 플러그인 명령어 (" + page + "/" + maxPage + ") =====", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD)
                .append(filter != null ? Component.text("  - 검색: ", NamedTextColor.GRAY)
                        .append(Component.text(filter, NamedTextColor.WHITE)) : Component.empty());
        sender.sendMessage(header);

        // 리스트 출력 (각 항목 클릭 가능)
        for (int i = from; i < to; i++) {
            Entry e = entries.get(i);

            // /명령어 (클릭 → 채팅창에 자동 입력)
            Component nameLine = Component.text("/")
                    .append(Component.text(e.name, NamedTextColor.YELLOW).decorate(TextDecoration.UNDERLINED)
                            .hoverEvent(HoverEvent.showText(Component.text("클릭하면 채팅창에 입력됩니다.", NamedTextColor.GRAY)))
                            .clickEvent(ClickEvent.suggestCommand("/" + e.name + " ")))
                    .append(Component.text(" - " + e.desc, NamedTextColor.WHITE));

            sender.sendMessage(nameLine);

            // 사용법 (클릭 → /명령어 까지만 제안)
            if (!e.usage.isBlank()) {
                Component usage = Component.text("  사용법: ", NamedTextColor.DARK_GRAY)
                        .append(Component.text(e.usage, NamedTextColor.GRAY)
                                .hoverEvent(HoverEvent.showText(Component.text("클릭하여 채팅창에 '/" + e.name + " ' 입력", NamedTextColor.GRAY)))
                                .clickEvent(ClickEvent.suggestCommand("/" + e.name + " ")));
                sender.sendMessage(usage);
            }

            // 별칭
            if (!e.aliases.isEmpty()) {
                sender.sendMessage(Component.text("  별칭: ", NamedTextColor.DARK_GRAY)
                        .append(Component.text(String.join(", ", e.aliases), NamedTextColor.GRAY)));
            }
        }

        // 하단 네비게이션 [이전] [다음] (검색어 유지)
        if (maxPage > 1) {
            sender.sendMessage(navBar(page, maxPage, filter));
        }

        // 검색 힌트 (클릭 → "/도움말 " 자동 입력)
        Component hint = Component.text("검색: ", NamedTextColor.GRAY)
                .append(Component.text("/도움말 ", NamedTextColor.WHITE)
                        .hoverEvent(HoverEvent.showText(Component.text("클릭하여 '/도움말 ' 입력", NamedTextColor.GRAY)))
                        .clickEvent(ClickEvent.suggestCommand("/도움말 ")))
                .append(Component.text("<키워드>  예) /도움말 전직", NamedTextColor.DARK_GRAY));
        sender.sendMessage(hint);

        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                                @NotNull String alias, @NotNull String[] args) {
        List<Entry> entries = loadEntriesFromPluginYml();

        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            // 페이지 숫자 + 명령어 이름 제안
            Set<String> sugg = new LinkedHashSet<>(List.of("1","2","3"));
            for (Entry e : entries) sugg.add(e.name);
            return sugg.stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(p))
                    .limit(20)
                    .collect(Collectors.toList());
        } else if (args.length >= 2) {
            // 검색어 보조: 명령/별칭/usage에서 단어 하나 추천
            String p = args[args.length - 1].toLowerCase(Locale.ROOT);
            Set<String> pool = new LinkedHashSet<>();
            for (Entry e : entries) {
                pool.add(e.name);
                pool.addAll(e.aliases);
                for (String token : e.usage.split("\\s+")) {
                    if (!token.startsWith("/")) pool.add(token);
                }
            }
            return pool.stream()
                    .map(String::toLowerCase)
                    .filter(s -> s.startsWith(p))
                    .limit(20)
                    .collect(Collectors.toList());
        }
        return List.of();
    }

    /* ================= 내부 ================= */

    private List<Entry> loadEntriesFromPluginYml() {
        PluginDescriptionFile pdf = plugin.getDescription();
        Map<String, Map<String, Object>> map = pdf.getCommands();
        if (map == null) return List.of();

        List<Entry> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> en : map.entrySet()) {
            String name = en.getKey();
            Map<String, Object> data = en.getValue();

            String desc  = objToString(data.get("description"));
            String usage = objToString(data.get("usage"));
            List<String> aliases = toStringList(data.get("aliases"));

            out.add(new Entry(name, desc, usage, aliases));
        }
        return out;
    }

    private Component navBar(int page, int maxPage, @Nullable String filter) {
        String f = (filter == null || filter.isBlank()) ? "" : " " + filter;

        Component prev = (page > 1)
                ? Component.text("[이전]", NamedTextColor.GREEN)
                .decorate(TextDecoration.UNDERLINED)
                .hoverEvent(HoverEvent.showText(Component.text("/도움말 " + (page - 1) + f, NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.runCommand("/도움말 " + (page - 1) + f))
                : Component.text("[이전]", NamedTextColor.DARK_GRAY);

        Component next = (page < maxPage)
                ? Component.text("[다음]", NamedTextColor.GREEN)
                .decorate(TextDecoration.UNDERLINED)
                .hoverEvent(HoverEvent.showText(Component.text("/도움말 " + (page + 1) + f, NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.runCommand("/도움말 " + (page + 1) + f))
                : Component.text("[다음]", NamedTextColor.DARK_GRAY);

        return Component.text("")
                .append(Component.text("페이지: ", NamedTextColor.GRAY))
                .append(prev)
                .append(Component.text("  ", NamedTextColor.GRAY))
                .append(next);
    }

    private String objToString(Object o) {
        if (o == null) return "";
        return String.valueOf(o);
    }

    @SuppressWarnings("unchecked")
    private List<String> toStringList(Object o) {
        if (o == null) return List.of();
        if (o instanceof List<?>) {
            List<?> l = (List<?>) o;
            List<String> r = new ArrayList<>(l.size());
            for (Object x : l) if (x != null) r.add(String.valueOf(x));
            return r;
        }
        return List.of(String.valueOf(o));
    }

    private static final class Entry {
        final String name, nameLc;
        final String desc, descLc;
        final String usage, usageLc;
        final List<String> aliases, aliasesLc;
        Entry(String name, String desc, String usage, List<String> aliases) {
            this.name = name;
            this.desc = desc == null ? "" : desc;
            this.usage = usage == null ? "" : usage;
            this.aliases = aliases == null ? List.of() : aliases;

            this.nameLc = this.name.toLowerCase(Locale.ROOT);
            this.descLc = this.desc.toLowerCase(Locale.ROOT);
            this.usageLc = this.usage.toLowerCase(Locale.ROOT);
            this.aliasesLc = this.aliases.stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toList());
        }
    }
}
