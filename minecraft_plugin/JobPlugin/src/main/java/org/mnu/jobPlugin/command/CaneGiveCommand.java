package org.mnu.jobPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import org.mnu.jobPlugin.util.CaneSwordFactory;
import org.mnu.jobPlugin.util.CaneSwordFactory.CaneType;

import java.util.ArrayList;
import java.util.List;

public class CaneGiveCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("job.cane.give")) {
            sender.sendMessage(ChatColor.RED + "이 명령을 사용할 권한이 없습니다.");
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(ChatColor.YELLOW + "사용법: /" + label + " <재질|all> [플레이어] [수량]");
            return true;
        }

        String matArg = args[0];
        boolean giveAll = matArg.equalsIgnoreCase("all") || matArg.equalsIgnoreCase("전체");

        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "해당 플레이어를 찾을 수 없습니다: " + args[1]);
                return true;
            }
        } else {
            if (!(sender instanceof Player p)) {
                sender.sendMessage(ChatColor.RED + "콘솔에서는 플레이어를 지정하세요.");
                return true;
            }
            target = p;
        }

        int amount = 1;
        if (args.length >= 3) {
            try { amount = Math.max(1, Integer.parseInt(args[2])); } catch (NumberFormatException ignore) {}
        }

        if (giveAll) {
            for (CaneType t : CaneType.values()) {
                for (int i = 0; i < amount; i++) {
                    target.getInventory().addItem(CaneSwordFactory.create(t));
                }
            }
            sender.sendMessage(ChatColor.GREEN + "[케인지급] " + target.getName()
                    + "에게 모든 케인(" + CaneType.values().length + "종) x" + amount + " 지급 완료");
            return true;
        }

        CaneType type = parseType(matArg);
        if (type == null) {
            sender.sendMessage(ChatColor.RED + "알 수 없는 재질. 사용 가능: WOOD/STONE/IRON/GOLD/DIAMOND/NETHERITE");
            return true;
        }

        for (int i = 0; i < amount; i++) {
            target.getInventory().addItem(CaneSwordFactory.create(type));
        }
        sender.sendMessage(ChatColor.GREEN + "[케인지급] " + target.getName()
                + "에게 " + type.name() + " x" + amount + " 지급 완료");
        return true;
    }

    private CaneType parseType(String s) {
        CaneType t = CaneType.byNameIgnoreCase(s);
        if (t != null) return t;
        return switch (s.toLowerCase()) {
            case "wood", "wooden", "나무" -> CaneType.WOOD;
            case "stone", "돌" -> CaneType.STONE;
            case "iron", "철" -> CaneType.IRON;
            case "gold", "금" -> CaneType.GOLD;
            case "dia", "diamond", "다이아", "다이아몬드" -> CaneType.DIAMOND;
            case "nether", "netherite", "네더", "네더라이트" -> CaneType.NETHERITE;
            default -> null;
        };
    }

    /* ===== 탭완성 ===== */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("job.cane.give")) return out;

        if (args.length == 1) {
            String p = args[0].toLowerCase();
            for (String opt : new String[]{
                    "WOOD","STONE","IRON","GOLD","DIAMOND","NETHERITE",
                    "나무","돌","철","금","다이아몬드","네더라이트",
                    "all","전체"
            }) if (opt.toLowerCase().startsWith(p)) out.add(opt);
            return out;
        } else if (args.length == 2) {
            String p = args[1].toLowerCase();
            for (Player pl : Bukkit.getOnlinePlayers())
                if (pl.getName().toLowerCase().startsWith(p)) out.add(pl.getName());
            return out;
        } else if (args.length == 3) {
            out.add("1"); out.add("2"); out.add("5"); out.add("10");
            return out;
        }
        return out;
    }
}
