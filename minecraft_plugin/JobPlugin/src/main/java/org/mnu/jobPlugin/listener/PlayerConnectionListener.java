package org.mnu.jobPlugin.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.mnu.jobPlugin.listener.BarbarianAbilityListener;
import org.mnu.jobPlugin.JobPlugin; // JobPlugin import
import org.mnu.jobPlugin.PlayerMode; // PlayerMode import
import org.mnu.jobPlugin.ui.DamageBoard;

public class PlayerConnectionListener implements Listener {

    private final JobPlugin plugin;
    private final BarbarianAbilityListener barbarian;
    public PlayerConnectionListener(JobPlugin plugin, BarbarianAbilityListener barbarian) {
        this.plugin = plugin;
        this.barbarian = barbarian;
    }



    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // 1. 플레이어가 접속하면 즉시 스코어보드를 표시
        DamageBoard.display(player);
        plugin.setPlayerMode(player, PlayerMode.LIFE);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        // 플레이어가 퇴장하면 관련 데이터를 모두 지워 메모리 누수를 방지
        DamageBoard.clear(player);
        plugin.clearPlayerMode(player);
        barbarian.restoreWalkSpeedIfNeeded(player);
    }

}