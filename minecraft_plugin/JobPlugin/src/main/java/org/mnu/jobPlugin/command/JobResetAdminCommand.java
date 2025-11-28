package org.mnu.jobPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.ui.DamageBoard;

public class JobResetAdminCommand implements CommandExecutor {

    private final JobPlugin plugin;

    public JobResetAdminCommand(JobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(ChatColor.RED + "사용법: /전직해제 <플레이어>");
            return true;
        }

        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "오류: '" + args[0] + "' 플레이어를 찾을 수 없거나 오프라인 상태입니다.");
            return true;
        }

        if (plugin.getPlayerJobs().remove(target.getUniqueId()) != null) {
            sender.sendMessage(ChatColor.GREEN + target.getName() + "님의 직업을 초기화했습니다.");
            target.sendMessage(ChatColor.AQUA + "[알림] 관리자에 의해 당신의 직업이 초기화되었습니다.");
            DamageBoard.display(target);
        } else {
            sender.sendMessage(ChatColor.YELLOW + target.getName() + "님은 원래 직업이 없었습니다.");
        }

        return true;
    }
}