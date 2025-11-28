package org.mnu.jobPlugin.command;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.util.EconomyLog;

import java.util.*;
import java.util.stream.Collectors;

public class EconomyCommands implements TabExecutor {

    private final JobPlugin plugin;
    private final Economy eco;

    public EconomyCommands(JobPlugin plugin) {
        this.plugin = plugin;
        this.eco = JobPlugin.economy();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        if (eco == null) {
            sender.sendMessage("§c경제 시스템(Vault)을 사용할 수 없습니다.");
            return true;
        }

        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "계좌이체":
            case "송금":
            case "transfer":
                return cmdTransfer(sender, args);

            case "재산압류":
                return cmdSeize(sender, args);

            case "재산설정":
                return cmdSetWealth(sender, args);

            case "금액확인":
            case "balancecheck":
                return cmdCheck(sender, args);

            case "송금차단":
                return cmdToggleBlockSelf(sender, true);

            case "송금허용":
                return cmdToggleBlockSelf(sender, false);

            case "송금차단설정":
                return cmdAdminSetReceiveBlock(sender, args);

            case "송금금지설정":
                return cmdAdminSetSendBan(sender, args);

            case "일괄지급":
                return cmdGiveAll(sender, args);
        }
        return false;
    }

    /* ===================== Commands ===================== */

    /** /계좌이체 <플레이어> <금액> */
    private boolean cmdTransfer(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!sender.hasPermission("jobplugin.econ.transfer")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e사용법: /계좌이체 <플레이어> <금액>");
            return true;
        }

        // 보내기 금지(관리자 설정) 체크
        if (isSendBanned(player.getUniqueId())) {
            sender.sendMessage("§c관리자에 의해 현재 '송금 금지' 상태입니다.");
            return true;
        }

        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            sender.sendMessage("§c자기 자신에게는 송금할 수 없습니다.");
            return true;
        }

        long amount = parseMoneyToLong(args[1]);
        if (amount <= 0) {
            sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
            return true;
        }

        // 받기 차단(본인 토글 또는 관리자 설정) 체크
        if (isReceiveBlocked(target.getUniqueId())) {
            sender.sendMessage("§c상대 플레이어가 송금을 차단했습니다.");
            return true;
        }

        double bal = eco.getBalance(player);
        if (bal < amount) {
            sender.sendMessage("§c잔액이 부족합니다. (보유: " + fmt(bal) + "원)");
            return true;
        }

        EconomyResponse w = eco.withdrawPlayer(player, amount);
        if (!w.transactionSuccess()) {
            sender.sendMessage("§c출금 실패: " + w.errorMessage);
            return true;
        }
        EconomyResponse d = eco.depositPlayer(target, amount);
        if (!d.transactionSuccess()) {
            eco.depositPlayer(player, amount); // 롤백
            sender.sendMessage("§c입금 실패: " + d.errorMessage);
            return true;
        }

        player.sendMessage("§a송금 완료! §f" + target.getName() + "§a 님에게 §e" + comma(amount) + "원§a 보냈습니다.");
        if (target.isOnline()) {
            Objects.requireNonNull(target.getPlayer())
                    .sendMessage("§a입금 알림: §f" + player.getName() + "§a 님으로부터 §e" + comma(amount) + "원§a이 입금되었습니다.");
        }

        // 로그
        try { EconomyLog.transfer(player, target, amount); } catch (Throwable ignored) {}
        Bukkit.getLogger().info("[ECON] TRANSFER " + player.getName() + " -> " + target.getName() + " : " + amount);
        return true;
    }

    /** /재산압류 <플레이어> <금액|all> */
    private boolean cmdSeize(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.admin.seize")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e사용법: /재산압류 <플레이어> <금액|all>");
            return true;
        }
        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }

        double cur = eco.getBalance(target);
        long amount = "all".equalsIgnoreCase(args[1]) ? (long)Math.floor(cur) : parseMoneyToLong(args[1]);
        if (amount <= 0) {
            sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
            return true;
        }
        if (amount > cur) amount = (long)Math.floor(cur);
        if (amount <= 0) {
            sender.sendMessage("§e압류할 금액이 없습니다. (현재: " + fmt(cur) + "원)");
            return true;
        }

        EconomyResponse w = eco.withdrawPlayer(target, amount);
        if (!w.transactionSuccess()) {
            sender.sendMessage("§c압류 실패: " + w.errorMessage);
            return true;
        }

        sender.sendMessage("§a압류 완료: §f" + target.getName() + "§a 님에게서 §e" + comma(amount) + "원§a 압류했습니다.");
        if (target.isOnline()) {
            target.getPlayer().sendMessage("§c[알림] §f관리자§c에 의해 §e" + comma(amount) + "원§c이 압류되었습니다.");
        }

        // 로그
        try { EconomyLog.seize(sender.getName(), target, amount); } catch (Throwable ignored) {}
        Bukkit.getLogger().info("[ECON] SEIZE " + target.getName() + " : " + amount + " by " + sender.getName());
        return true;
    }

    /** /재산설정 <플레이어> <금액> */
    private boolean cmdSetWealth(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.admin.setwealth")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e사용법: /재산설정 <플레이어> <금액>");
            return true;
        }
        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }

        long set = parseMoneyToLong(args[1]);
        if (set < 0) {
            sender.sendMessage("§c금액은 0 이상이어야 합니다.");
            return true;
        }

        double cur = eco.getBalance(target);
        long diff = set - (long)Math.floor(cur);

        EconomyResponse r;
        if (diff > 0) {
            r = eco.depositPlayer(target, diff);
        } else if (diff < 0) {
            r = eco.withdrawPlayer(target, -diff);
        } else {
            sender.sendMessage("§e현재 금액과 동일합니다. (현재: " + fmt(cur) + "원)");
            return true;
        }
        if (!r.transactionSuccess()) {
            sender.sendMessage("§c설정 실패: " + r.errorMessage);
            return true;
        }

        sender.sendMessage("§a설정 완료: §f" + target.getName() + "§a 님의 재산을 §e" + comma(set) + "원§a으로 설정했습니다.");
        if (target.isOnline()) {
            target.getPlayer().sendMessage("§a[알림] 재산이 §e" + comma(set) + "원§a으로 설정되었습니다.");
        }

        // 로그
        try { EconomyLog.setWealth(sender.getName(), target, set, diff); } catch (Throwable ignored) {}
        Bukkit.getLogger().info("[ECON] SET " + target.getName() + " : " + set + " by " + sender.getName());
        return true;
    }

    /** /금액확인 <플레이어>  (OP 전용) */
    private boolean cmdCheck(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.econ.balance.view")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage("§e사용법: /금액확인 <플레이어>");
            return true;
        }
        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }
        double bal = eco.getBalance(target);
        sender.sendMessage("§e" + target.getName() + "§e님의 재산은 §f" + fmt(bal) + "원 §e입니다.");
        return true;
    }

    /** (본인) /송금차단, /송금허용 */
    private boolean cmdToggleBlockSelf(CommandSender sender, boolean block) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!sender.hasPermission("jobplugin.econ.block.toggle")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        UUID id = p.getUniqueId();
        plugin.getConfig().set("transferBlock." + id, block);
        plugin.saveConfig();
        if (block) {
            p.sendMessage("§6이제 §e다른 플레이어가 당신에게 송금할 수 없습니다.§7 (/송금허용 으로 해제)");
        } else {
            p.sendMessage("§a이제 송금을 받을 수 있습니다.");
        }
        try { EconomyLog.toggleReceive(p.getName(), block); } catch (Throwable ignored) {}
        return true;
    }

    /** [OP] /송금차단설정 <플레이어> <on|off> : 받기 차단 강제 */
    private boolean cmdAdminSetReceiveBlock(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.admin.block.receive")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e사용법: /송금차단설정 <플레이어> <on|off>");
            return true;
        }
        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }
        Boolean on = parseOnOff(args[1]);
        if (on == null) {
            sender.sendMessage("§e두 번째 인자는 on 또는 off 여야 합니다.");
            return true;
        }
        plugin.getConfig().set("transferBlock." + target.getUniqueId(), on);
        plugin.saveConfig();
        sender.sendMessage("§a설정 완료: §f" + target.getName() + "§a 님의 '받기 차단' = §e" + (on ? "ON" : "OFF"));
        if (target.isOnline()) {
            target.getPlayer().sendMessage("§e[알림] 관리자에 의해 '송금 받기 " + (on ? "차단" : "허용") + "' 상태로 변경되었습니다.");
        }
        try { EconomyLog.adminReceive(sender.getName(), target, on); } catch (Throwable ignored) {}
        return true;
    }

    /** [OP] /송금금지설정 <플레이어> <on|off> : 보내기 금지 강제 */
    private boolean cmdAdminSetSendBan(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.admin.block.send")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e사용법: /송금금지설정 <플레이어> <on|off>");
            return true;
        }
        OfflinePlayer target = findOfflinePlayer(args[0]);
        if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
            return true;
        }
        Boolean on = parseOnOff(args[1]);
        if (on == null) {
            sender.sendMessage("§e두 번째 인자는 on 또는 off 여야 합니다.");
            return true;
        }
        plugin.getConfig().set("transferSendBan." + target.getUniqueId(), on);
        plugin.saveConfig();
        sender.sendMessage("§a설정 완료: §f" + target.getName() + "§a 님의 '송금 금지(보내기)' = §e" + (on ? "ON" : "OFF"));
        if (target.isOnline()) {
            target.getPlayer().sendMessage("§e[알림] 관리자에 의해 '송금 보내기 " + (on ? "금지" : "허용") + "' 상태로 변경되었습니다.");
        }
        try { EconomyLog.adminSend(sender.getName(), target, on); } catch (Throwable ignored) {}
        return true;
    }

    /** [OP] /일괄지급 <금액> */
    private boolean cmdGiveAll(CommandSender sender, String[] args) {
        if (!sender.hasPermission("jobplugin.admin.giveall")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage("§e사용법: /일괄지급 <금액>");
            return true;
        }
        long amount = parseMoneyToLong(args[0]);
        if (amount <= 0) {
            sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
            return true;
        }

        int cnt = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            EconomyResponse r = eco.depositPlayer(p, amount);
            if (r.transactionSuccess()) {
                p.sendMessage("§a[일괄지급] §e" + comma(amount) + "원 §a이 지급되었습니다.");
                cnt++;
            }
        }
        sender.sendMessage("§a일괄지급 완료: 온라인 §f" + cnt + "명§a에게 §e" + comma(amount) + "원 §a지급");

        // 로그
        try { EconomyLog.giveAll(sender.getName(), amount, cnt); } catch (Throwable ignored) {}
        Bukkit.getLogger().info("[ECON] GIVEALL " + amount + " by " + sender.getName() + " to " + cnt + " players");
        return true;
    }

    /* ===================== Tab Complete ===================== */

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                                @NotNull String alias, @NotNull String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);

        if (name.equals("계좌이체") || name.equals("송금") || name.equals("transfer")) {
            if (args.length == 1) return onlineNames(args[0]);
        } else if (name.equals("재산압류") || name.equals("재산설정") || name.equals("금액확인")) {
            if (args.length == 1) return onlineNames(args[0]);
            if (name.equals("재산압류") && args.length == 2) return List.of("all");
        } else if (name.equals("송금차단설정") || name.equals("송금금지설정")) {
            if (args.length == 1) return onlineNames(args[0]);
            if (args.length == 2) return List.of("on","off");
        }
        // /일괄지급 은 금액만 입력 → 탭완성 없음
        return Collections.emptyList();
    }

    /* ===================== Helpers ===================== */

    private OfflinePlayer findOfflinePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        for (OfflinePlayer op : Bukkit.getOfflinePlayers()) {
            if (op.getName() != null && op.getName().equalsIgnoreCase(name)) return op;
        }
        return null;
    }

    private List<String> onlineNames(String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(p))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    private boolean isReceiveBlocked(UUID uuid) {
        return plugin.getConfig().getBoolean("transferBlock." + uuid, false);
    }

    private boolean isSendBanned(UUID uuid) {
        return plugin.getConfig().getBoolean("transferSendBan." + uuid, false);
    }

    private Boolean parseOnOff(String s) {
        String v = s.toLowerCase(Locale.ROOT);
        if (v.equals("on") || v.equals("true") || v.equals("1")) return true;
        if (v.equals("off") || v.equals("false") || v.equals("0")) return false;
        return null;
    }

    private long parseMoneyToLong(String raw) {
        String s = raw.replaceAll("[_,]", "").trim();
        try {
            long v = Long.parseLong(s);
            return Math.max(0, v);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String comma(long v) { return String.format("%,d", v); }
    private String fmt(double d)  { return String.format("%,d", (long)Math.floor(d)); }
}
