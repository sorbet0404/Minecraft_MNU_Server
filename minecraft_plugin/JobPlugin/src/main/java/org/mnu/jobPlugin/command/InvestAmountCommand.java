package org.mnu.jobPlugin.command;

import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.listener.GamblerAbilityListener;

import java.util.Collections;
import java.util.List;

public class InvestAmountCommand implements CommandExecutor, TabCompleter {
    private final JobPlugin plugin;
    private final GamblerAbilityListener gambler;

    public InvestAmountCommand(JobPlugin plugin, GamblerAbilityListener gambler) {
        this.plugin = plugin;
        this.gambler = gambler;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("플레이어만 사용 가능합니다.");
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage(ChatColor.YELLOW + "사용법: /" + label + " <금액>");
            return true;
        }
        int min = plugin.getConfig().getInt("gambler.invest.min", 10000);
        int max = plugin.getConfig().getInt("gambler.invest.max", 100000);

        try {
            int amount = Integer.parseInt(args[0]);
            if (amount < min || amount > max) {
                sender.sendMessage(ChatColor.RED + "투자액은 " + String.format("%,d", min) + " ~ " + String.format("%,d", max) + " 사이여야 합니다.");
                return true;
            }
            gambler.setPlayerInvestAmount(p.getUniqueId(), amount);
            sender.sendMessage(ChatColor.GOLD + "투자금액 설정: " + String.format("%,d", amount) + "원");
        } catch (NumberFormatException ex) {
            sender.sendMessage(ChatColor.RED + "숫자를 입력하세요.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        // 자동완성 제거
        return Collections.emptyList();
    }
}
