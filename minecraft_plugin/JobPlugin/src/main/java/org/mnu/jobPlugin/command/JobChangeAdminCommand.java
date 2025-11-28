package org.mnu.jobPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.ui.DamageBoard;

public class JobChangeAdminCommand implements CommandExecutor {

    private final JobPlugin plugin;

    public JobChangeAdminCommand(JobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "사용법: /전직바꾸기 <플레이어> <전공> <부전공>");
            return true;
        }

        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "오류: '" + args[0] + "' 플레이어를 찾을 수 없거나 오프라인 상태입니다.");
            return true;
        }

        String mainJob = args[1];
        String subJob = args[2];
        String newJob = mainJob + "/" + subJob;

        plugin.getPlayerJobs().put(target.getUniqueId(), newJob);

        sender.sendMessage(ChatColor.AQUA + target.getName() + "님의 직업을 " + newJob + "(으)로 변경했습니다.");
        DamageBoard.display(target);
        return true;
    }
}