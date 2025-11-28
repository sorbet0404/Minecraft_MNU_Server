// 안되면 지울것.
package org.mnu.shoplite;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

public class ShopCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERM = "shoplite.admin";
    private static final String NO_COLLIDE_TEAM = "shoplite_nopush";

    private final ShopLitePlugin plugin;
    private final ShopGUI gui;                // 사용 안하지만 생성자 시그니처 유지
    private final ShopConfig shopConfig;
    private final NpcLinkService npc;
    private final ShopEditorGUI editor;

    public ShopCommand(ShopLitePlugin plugin, ShopGUI gui, ShopConfig shopConfig, NpcLinkService npc, ShopEditorGUI editor) {
        this.plugin = plugin;
        this.gui = gui;
        this.shopConfig = shopConfig;
        this.npc = npc;
        this.editor = editor;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }

        // ★ 관리자 전용
        if (!p.hasPermission(ADMIN_PERM) && !p.isOp()) {
            p.sendMessage(ChatColor.RED + "이 명령어를 사용할 권한이 없습니다.");
            return true;
        }

        if (args.length == 0) {
            help(p, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {

            /* ===================== 새 상점 생성 + 바인딩 모드 ===================== */
            case "create": {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.RED + "사용법: /" + label + " create <상점 제목>");
                    return true;
                }
                String titleInput = String.join(" ", Arrays.copyOfRange(args, 1, args.length)); // 공백 포함 제목

                // 같은 제목이 있으면 재사용, 없으면 새로 생성
                ShopKeyTitle existing = findByTitleExact(titleInput);
                String key;
                String titleFinal;

                if (existing != null) {
                    key = existing.key;
                    titleFinal = existing.title;
                } else {
                    key = generateKeyForTitle(titleInput);
                    titleFinal = stripColors(titleInput);
                    plugin.ensureShopInConfig(key, titleFinal);
                    plugin.reloadShops();
                }

                // 바인딩 모드 진입 (좌/우클릭으로 주민 바인딩)
                npc.startSelect(p.getUniqueId(), key, titleFinal);
                p.sendMessage(ChatColor.GREEN + "생성/선택됨: " + ChatColor.YELLOW + titleFinal
                        + ChatColor.GRAY + " (주민을 좌/우클릭하여 바인딩)");
                return true;
            }

            /* ===================== 전체 해제 ===================== */
            case "allclear": {
                int cleared = VillagerShopListener.unbindAllInAllWorlds(plugin);
                p.sendMessage(ChatColor.RED + "모든 바인딩 해제 완료: " + cleared + "개 주민");
                return true;
            }

            /* ===================== 상점 아이템 초기화(비우기) ===================== */
            case "reset": {
                if (args.length < 2) { p.sendMessage(ChatColor.RED + "사용법: /" + label + " reset <상점>"); return true; }
                String input = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                ShopKeyTitle kt = findShopByKeyOrTitleSmart(input);
                if (kt == null) {
                    p.sendMessage(ChatColor.RED + "상점을 찾을 수 없습니다: " + input);
                    return true;
                }
                // items만 빈 목록으로
                plugin.getConfig().set("shops."+kt.key+".items", new ArrayList<>());
                plugin.saveConfig();
                plugin.reloadShops();
                p.sendMessage(ChatColor.GREEN + "상점 초기화 완료: " + ChatColor.YELLOW + kt.title + ChatColor.GRAY + " (아이템 비움)");
                return true;
            }

            /* ===================== 상점 완전 삭제 + 해당 키 바인딩 해제 ===================== */
            case "delete": {
                if (args.length < 2) { p.sendMessage(ChatColor.RED + "사용법: /" + label + " delete <상점>"); return true; }
                String input = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                ShopKeyTitle kt = findShopByKeyOrTitleSmart(input);
                if (kt == null) {
                    p.sendMessage(ChatColor.RED + "상점을 찾을 수 없습니다: " + input);
                    return true;
                }

                // 1) 해당 키로 바인딩된 주민들만 해제
                int unbound = unbindAllVillagersByKey(kt.key);

                // 2) 섹션 자체 제거
                plugin.getConfig().set("shops."+kt.key, null);
                plugin.saveConfig();
                plugin.reloadShops();

                p.sendMessage(ChatColor.RED + "상점 삭제 완료: " + ChatColor.YELLOW + kt.title
                        + ChatColor.GRAY + " (해제된 주민: " + unbound + ")");
                return true;
            }

            /* ===================== 에디터 열기 ===================== */
            case "modify": {
                if (args.length < 2) { p.sendMessage(ChatColor.RED + "사용법: /" + label + " modify <상점>"); return true; }
                String input = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                ShopKeyTitle kt = findShopByKeyOrTitleSmart(input);
                if (kt == null) { p.sendMessage(ChatColor.RED + "상점을 찾을 수 없습니다: " + input); return true; }
                editor.openModify(p, kt.key);
                return true;
            }

            default:
                help(p, label);
                return true;
        }
    }

    private void help(Player p, String label) {
        p.sendMessage(ChatColor.YELLOW + "관리자용 명령어:");
        p.sendMessage(ChatColor.GOLD + "/" + label + " create <제목>" + ChatColor.GRAY + "   - 새 상점 생성 또는 기존 제목 선택 후 주민 바인딩 모드");
        p.sendMessage(ChatColor.GOLD + "/" + label + " allclear" + ChatColor.GRAY + "        - 모든 주민 바인딩 일괄 해제");
        p.sendMessage(ChatColor.GOLD + "/" + label + " reset <상점>" + ChatColor.GRAY + "    - 상점 아이템 초기화(비우기)");
        p.sendMessage(ChatColor.GOLD + "/" + label + " delete <상점>" + ChatColor.GRAY + "   - 상점 완전 삭제 + 해당 키 바인딩 해제");
        p.sendMessage(ChatColor.GOLD + "/" + label + " modify <상점>" + ChatColor.GRAY + "   - 물건 등록 화면 열기");
        p.sendMessage(ChatColor.DARK_GRAY + "(이 명령어들은 " + ADMIN_PERM + " 권한 또는 OP 에게만 허용됩니다)");
    }

    /* ===================== 키 자동 생성 ===================== */
    private String generateKeyForTitle(String titleRaw) {
        String base = normalizeKeyish(stripColors(titleRaw));
        base = base.replaceAll("[^a-z0-9\\-]", "-");
        base = base.replaceAll("-{2,}", "-");
        base = base.replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) base = "shop";

        Set<String> existing = getExistingKeys();
        if (!existing.contains(base)) return base;
        for (int i=2; i<10000; i++) {
            String cand = base + "-" + i;
            if (!existing.contains(cand)) return cand;
        }
        return base + "-" + System.currentTimeMillis();
    }

    private Set<String> getExistingKeys() {
        if (plugin.getConfig().getConfigurationSection("shops") == null) return Collections.emptySet();
        return plugin.getConfig().getConfigurationSection("shops").getKeys(false);
    }

    /* ===================== 찾기 (제목 완전일치) ===================== */
    private ShopKeyTitle findByTitleExact(String titleRaw) {
        if (plugin.getConfig().getConfigurationSection("shops") == null) return null;
        String target = normalize(stripColors(titleRaw));
        for (String key : getExistingKeys()) {
            String title = plugin.getConfig().getString("shops."+key+".title", key);
            if (normalize(stripColors(title)).equals(target)) {
                return new ShopKeyTitle(key, stripColors(title));
            }
        }
        return null;
    }

    /* ===================== 똑똑한 찾기 (키/제목/부분일치) ===================== */
    private ShopKeyTitle findShopByKeyOrTitleSmart(String inputRaw) {
        String inputNorm = normalize(inputRaw);
        String inputKeyish = normalizeKeyish(inputRaw);

        // 1) ShopConfig를 통한 키 직접 조회
        ShopConfig.Shop byKey = shopConfig.getShop(inputRaw);
        if (byKey != null) return new ShopKeyTitle(byKey.key, stripColors(byKey.title));

        // 2) config.yml 순회하며 키/제목 매칭
        if (plugin.getConfig().getConfigurationSection("shops") == null) return null;
        Set<String> keys = plugin.getConfig().getConfigurationSection("shops").getKeys(false);

        // 완전 일치
        for (String key : keys) {
            String title = plugin.getConfig().getString("shops."+key+".title", key);
            if (normalize(stripColors(title)).equals(inputNorm)) {
                return new ShopKeyTitle(key, stripColors(title));
            }
            if (normalize(key).equals(inputNorm) || normalize(normalizeKeyish(key)).equals(inputNorm) ||
                    normalizeKeyish(key).equals(inputKeyish)) {
                return new ShopKeyTitle(key, stripColors(title));
            }
        }
        // 부분 일치 (1개면 채택)
        List<ShopKeyTitle> partial = new ArrayList<>();
        for (String key : keys) {
            String title = plugin.getConfig().getString("shops."+key+".title", key);
            String nTitle = normalize(stripColors(title));
            String nKey   = normalize(key);
            String nkKey  = normalize(normalizeKeyish(key));
            if (nTitle.contains(inputNorm) || nKey.contains(inputNorm) || nkKey.contains(inputNorm)) {
                partial.add(new ShopKeyTitle(key, stripColors(title)));
            }
        }
        if (partial.size() == 1) return partial.get(0);
        return null;
    }

    /* ===================== 해당 키 바인딩 해제(주민만) ===================== */
    private int unbindAllVillagersByKey(String key) {
        NamespacedKey KEY_SHOP  = new NamespacedKey(ShopLitePlugin.get(), "shop_key");
        NamespacedKey KEY_TITLE = new NamespacedKey(ShopLitePlugin.get(), "shop_title");
        int count = 0;

        for (var world : plugin.getServer().getWorlds()) {
            for (var v : world.getEntitiesByClass(Villager.class)) {
                var pdc = v.getPersistentDataContainer();
                String k = pdc.get(KEY_SHOP, PersistentDataType.STRING);
                if (k != null && k.equalsIgnoreCase(key)) {
                    // PDC 제거
                    pdc.remove(KEY_SHOP);
                    pdc.remove(KEY_TITLE);

                    // 표시/물리 원복
                    v.setCustomName(null);
                    v.setCustomNameVisible(false);
                    try { v.setInvulnerable(false); } catch (Throwable ignored) {}
                    try { v.setGravity(true); } catch (Throwable ignored) {}
                    try { v.setAI(true); } catch (Throwable ignored) {}
                    try { v.setCollidable(true); } catch (Throwable ignored) {}

                    // 팀에서 제거(충돌 금지 해제)
                    try {
                        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
                        Team team = sb.getTeam(NO_COLLIDE_TEAM);
                        if (team != null) team.removeEntry(v.getUniqueId().toString());
                    } catch (Throwable ignored) {}

                    count++;
                }
            }
        }
        return count;
    }

    /* ===================== 정규화 유틸 ===================== */
    private static String stripColors(String s) {
        if (s == null) return "";
        return ChatColor.stripColor(s.replace('&', '§'));
    }
    private static String normalize(String s) {
        return stripColors(s).replaceAll("[\\s\\u00A0]+", " ").trim().toLowerCase(Locale.ROOT);
    }
    private static String normalizeKeyish(String s) {
        return normalize(s.replace('-', ' ').replace('_', ' '));
    }

    /* ===================== 컨테이너 & 탭완성 ===================== */
    static final class ShopKeyTitle {
        final String key; final String title;
        ShopKeyTitle(String key, String title){ this.key=key; this.title=title; }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // 관리자만 탭완성 제공
        if (sender instanceof Player p) {
            if (!p.hasPermission(ADMIN_PERM) && !p.isOp()) return Collections.emptyList();
        }

        if (args.length == 1) {
            return Arrays.asList("create", "allclear", "reset", "delete", "modify")
                    .stream().filter(s->s.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (args.length >= 2 && (
                args[0].equalsIgnoreCase("reset") ||
                        args[0].equalsIgnoreCase("delete") ||
                        args[0].equalsIgnoreCase("modify")
        )) {
            Set<String> keys = plugin.getConfig().getConfigurationSection("shops")!=null
                    ? plugin.getConfig().getConfigurationSection("shops").getKeys(false) : Collections.emptySet();
            List<String> list = new ArrayList<>(keys);
            return list.stream().filter(k -> k.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }
}
