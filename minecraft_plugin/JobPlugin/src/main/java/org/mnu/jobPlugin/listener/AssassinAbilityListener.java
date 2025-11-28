package org.mnu.jobPlugin.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.api.SkillUtils;

public class AssassinAbilityListener implements Listener {
    private final JobPlugin plugin;
    public AssassinAbilityListener(JobPlugin plugin) { this.plugin = plugin; }

    private boolean isMyJob(Player p) {
        String j = plugin.getPlayerJobs().get(p.getUniqueId());
        return j != null && j.startsWith("도둑");
    }

    // Sneak 토글 시 은신(간단 버전)
    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        if (!isMyJob(p) || !e.isSneaking()) return;
        if (SkillUtils.onCooldown(p, "은신", 5000)) return;
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 200, 1, false,false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 1, false,false));
    }
}
