package org.mnu.jobPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.stream.Collectors;

/**
 * /기초물품 지급 [플레이어]
 *  - 본인: /기초물품 지급
 *  - 타인: [OP] /기초물품 지급 <플레이어>
 */
public class StarterKitCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        if (args.length == 0) {
            // 본인 지급
            if (!(sender instanceof Player p)) {
                sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
                return true;
            }
            if (!sender.hasPermission("jobplugin.kit.basic")) {
                sender.sendMessage("§c권한이 없습니다.");
                return true;
            }
            giveKit(p);
            sender.sendMessage("§a기초 물품이 지급되었습니다!");
            return true;
        }

        // 타인 지급 (OP)
        if (!sender.hasPermission("jobplugin.kit.basic.others")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage("§c해당 플레이어가 온라인이 아닙니다.");
            return true;
        }
        giveKit(target);
        sender.sendMessage("§a" + target.getName() + " §f에게 기초 물품을 지급했습니다.");
        target.sendMessage("§a관리자로부터 기초 물품이 지급되었습니다!");
        return true;
    }

    private void giveKit(Player p) {
        PlayerInventory inv = p.getInventory();

        // 돌 도구 세트
        give(inv, new ItemStack(Material.STONE_SWORD));
        give(inv, new ItemStack(Material.STONE_PICKAXE));
        give(inv, new ItemStack(Material.STONE_AXE));
        give(inv, new ItemStack(Material.STONE_SHOVEL));
        give(inv, new ItemStack(Material.STONE_HOE));

        // 가죽 갑옷: 빈 슬롯이면 장착, 아니면 인벤토리로
        equipOrGive(inv, Armor.HELMET,  new ItemStack(Material.LEATHER_HELMET));
        equipOrGive(inv, Armor.CHEST,   new ItemStack(Material.LEATHER_CHESTPLATE));
        equipOrGive(inv, Armor.LEGS,    new ItemStack(Material.LEATHER_LEGGINGS));
        equipOrGive(inv, Armor.BOOTS,   new ItemStack(Material.LEATHER_BOOTS));
    }

    private enum Armor { HELMET, CHEST, LEGS, BOOTS }

    private void equipOrGive(PlayerInventory inv, Armor slot, ItemStack item) {
        switch (slot) {
            case HELMET -> {
                if (inv.getHelmet() == null) inv.setHelmet(item);
                else give(inv, item);
            }
            case CHEST -> {
                if (inv.getChestplate() == null) inv.setChestplate(item);
                else give(inv, item);
            }
            case LEGS -> {
                if (inv.getLeggings() == null) inv.setLeggings(item);
                else give(inv, item);
            }
            case BOOTS -> {
                if (inv.getBoots() == null) inv.setBoots(item);
                else give(inv, item);
            }
        }
    }

    private void give(PlayerInventory inv, ItemStack item) {
        Map<Integer, ItemStack> left = inv.addItem(item);
        if (!left.isEmpty()) {
            // 공간 없으면 땅에 드롭
            inv.getHolder().getWorld().dropItemNaturally(inv.getHolder().getLocation(), item);
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1 && sender.hasPermission("jobplugin.kit.basic.others")) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
