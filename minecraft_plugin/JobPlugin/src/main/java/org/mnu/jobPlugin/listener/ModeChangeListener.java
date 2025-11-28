package org.mnu.jobPlugin.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.mnu.jobPlugin.JobPlugin;

public class ModeChangeListener implements Listener {

    private final JobPlugin plugin;

    public ModeChangeListener(JobPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onModeChange(PlayerSwapHandItemsEvent e) {
        Player player = e.getPlayer();
        // Shift + F 를 눌렀을 때만 작동
        if (player.isSneaking()) {
            e.setCancelled(true); // F키 기본 동작 취소
            plugin.togglePlayerMode(player);
        }
    }
}