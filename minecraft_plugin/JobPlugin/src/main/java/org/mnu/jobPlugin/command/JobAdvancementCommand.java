package org.mnu.jobPlugin.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;

import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import org.mnu.jobPlugin.JobPlugin;
import org.mnu.jobPlugin.ui.DamageBoard;
import org.mnu.jobPlugin.util.CaneSwordFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/**
 * 전직 커맨드
 *
 * 사용법:
 *  /전직 목록
 *  /전직 상황
 *  /전직 <전공> <부전공>
 *
 * 겜블러 전직 시:
 *  - 확인/취소 UI 제공
 *  - 소지금 10,000원 이상 조건
 *  - 전직 성공 시 케인 소드 지급
 *
 * 확정/취소 경로:
 *  /전직 확정 겜블러 <부전공>
 *  /전직 취소
 */
public class JobAdvancementCommand implements CommandExecutor, TabCompleter {

    private final JobPlugin plugin;
    private final Map<String, String> mainJobDescriptions = new LinkedHashMap<>();
    private final Map<String, String> subJobDescriptions  = new LinkedHashMap<>();

    public JobAdvancementCommand(JobPlugin plugin) {
        this.plugin = plugin;
        initializeJobDescriptions();
    }

    private void initializeJobDescriptions() {
        // 전공 설명
        mainJobDescriptions.put("바바리안", "튼튼한 몸과 끈질긴 힘으로 적의 공격을 막아내는 전장의 수호자입니다.");
        // "버서커" 항목을 제거하고, "겜블러" 설명 추가
        mainJobDescriptions.put("겜블러", "행운과 돈을 굴리는 도박사. 럭키코인/럭키 펀치/투자/라스트 댄스로 전장을 흔듭니다.");
        mainJobDescriptions.put("도둑", "그림자에 숨어 기회를 노리고, 한순간에 치명타를 꽂아넣는 암살자입니다.");
        mainJobDescriptions.put("탐험가", "미지의 길을 개척하며, 누구보다 빠르게 세상을 누비는 모험가입니다.");
        mainJobDescriptions.put("궁수", "한 발의 화살로 멀리 있는 적을 정확히 꿰뚫는 침착한 명사수입니다.");
        mainJobDescriptions.put("검객", "날카로운 검술로 적을 베어내며, 전장을 지배하는 무사의 혼을 지녔습니다.");

        // 부전공 설명
        subJobDescriptions.put("광부", "어둠 속에서도 반짝이는 보물을 누구보다 빨리 찾아내는 채굴 전문가입니다.");
        subJobDescriptions.put("농부", "푸른 대지를 일구어 풍성한 수확을 이끌어내는 자연의 친구입니다.");
        subJobDescriptions.put("어부", "강과 바다의 비밀을 간파해 진귀한 물고기를 낚아올리는 낚시꾼입니다.");
        subJobDescriptions.put("연금술사", "허름한 실험실에서 시작해, 물약과 비약으로 기적을 만들어내는 조합사입니다.");
        subJobDescriptions.put("대장장이", "불과 망치의 노래 속에서 강철을 담금질해 강력한 무기를 만들어냅니다.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("플레이어만 사용 가능합니다.");
            return true;
        }

        if (args.length == 0) {
            p.sendMessage(ChatColor.GOLD + "--- 전직 시스템 ---");
            p.sendMessage(ChatColor.YELLOW + "/전직 [전공] [부전공]");
            p.sendMessage(ChatColor.YELLOW + "/전직 목록");
            p.sendMessage(ChatColor.YELLOW + "/전직 상황");
            return true;
        }

        String sub = args[0].toLowerCase();

        // /전직 상황
        if (args.length == 1 && sub.equals("상황")) {
            String jobData = plugin.getPlayerJobs().get(p.getUniqueId());
            if (jobData != null) {
                String[] parts = jobData.split("/");
                String mainJob = parts[0];
                String subJob  = (parts.length > 1) ? parts[1] : "없음";
                p.sendMessage(ChatColor.GREEN + "당신은 " + ChatColor.AQUA + mainJob + ChatColor.GREEN + "과(와) " +
                        ChatColor.AQUA + subJob + ChatColor.GREEN + "의 길을 걷고 있습니다.");
            } else {
                p.sendMessage(ChatColor.YELLOW + "당신은 어떠한 길도 걷고 있지 않습니다.");
            }
            return true;
        }

        // /전직 목록
        if (args.length == 1 && sub.equals("목록")) {
            p.sendMessage(ChatColor.GOLD + "--- 전공 ---");
            for (Map.Entry<String, String> entry : mainJobDescriptions.entrySet()) {
                p.sendMessage(ChatColor.AQUA + entry.getKey() + ": " + ChatColor.GRAY + entry.getValue());
            }
            p.sendMessage(ChatColor.GOLD + "--- 부전공 ---");
            for (Map.Entry<String, String> entry : subJobDescriptions.entrySet()) {
                p.sendMessage(ChatColor.AQUA + entry.getKey() + ": " + ChatColor.GRAY + entry.getValue());
            }
            return true;
        }

        // /전직 취소
        if (args.length == 1 && sub.equals("취소")) {
            p.sendMessage(ChatColor.GRAY + "전직이 취소되었습니다.");
            return true;
        }

        // /전직 확정 겜블러 <부전공>
        if (args.length >= 2 && sub.equals("확정")) {
            return handleConfirm(p, args);
        }

        // /전직 <전공> <부전공>
        if (args.length == 2) {
            if (plugin.getPlayerJobs().containsKey(p.getUniqueId())) {
                p.sendMessage(ChatColor.RED + "이미 전직을 완료하였습니다.");
                return true;
            }

            String mainJob = args[0];
            String subJob  = args[1];

            if (!mainJobDescriptions.containsKey(mainJob) || !subJobDescriptions.containsKey(subJob)) {
                p.sendMessage(ChatColor.RED + "존재하지 않는 전공 또는 부전공입니다. '/전직 목록'으로 확인해주세요.");
                return true;
            }

            // 겜블러는 확인 UI + 소지금 조건 + 케인 소드 지급
            if (mainJob.equalsIgnoreCase("겜블러")) {
                sendGamblerConfirmUI(p, subJob);
                return true;
            }

            // 그 외 전공은 즉시 전직 (원하면 동일한 확인 절차로 확장 가능)
            String chosenJob = mainJob + "/" + subJob;
            plugin.getPlayerJobs().put(p.getUniqueId(), chosenJob);
            plugin.savePlayerJobs();

            p.sendMessage(ChatColor.GREEN + "당신의 운명이 결정되었습니다!");
            p.sendMessage(ChatColor.WHITE + "전공: " + ChatColor.AQUA + mainJob + ChatColor.WHITE +
                    " / 부전공: " + ChatColor.AQUA + subJob);
            DamageBoard.display(p);
            return true;
        }

        p.sendMessage(ChatColor.RED + "잘못된 명령어입니다. /전직 을 입력하여 사용법을 확인하세요.");
        return true;
    }

    /* ===================== 겜블러 확인 UI & 확정 처리 ===================== */

    private void sendGamblerConfirmUI(Player p, String subJob) {
        Component line1 = Component.text()
                .append(Component.text("[전직 확인] ", NamedTextColor.GOLD))
                .append(Component.text("겜블러", NamedTextColor.WHITE))
                .append(Component.text(" 직업으로 전직하시겠습니까?", NamedTextColor.GRAY))
                .build();

        // [예] → /전직 확정 겜블러 <부전공>
        Component yes = Component.text("[예]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/전직 확정 겜블러 " + subJob));
        // [아니오] → /전직 취소
        Component no  = Component.text("[아니오]", NamedTextColor.RED)
                .clickEvent(ClickEvent.runCommand("/전직 취소"));

        p.sendMessage(line1);
        p.sendMessage(Component.text("선택: ").append(yes).append(Component.text("  ")).append(no));
        p.sendMessage(ChatColor.YELLOW + "(전직 조건: 소지금 10,000원 이상)");
    }

    private boolean handleConfirm(Player p, String[] args) {
        // /전직 확정 겜블러 <부전공>
        if (args.length < 2) {
            p.sendMessage(ChatColor.RED + "사용법: /전직 확정 겜블러 <부전공>");
            return true;
        }
        String mainJob = args[1];
        if (!mainJob.equalsIgnoreCase("겜블러")) {
            p.sendMessage(ChatColor.RED + "이 확정 경로는 겜블러 전직 전용입니다.");
            return true;
        }
        if (args.length < 3) {
            p.sendMessage(ChatColor.RED + "부전공을 입력해주세요. 사용법: /전직 확정 겜블러 <부전공>");
            return true;
        }
        String subJob = args[2];

        if (!subJobDescriptions.containsKey(subJob)) {
            p.sendMessage(ChatColor.RED + "존재하지 않는 부전공입니다. '/전직 목록'으로 확인해주세요.");
            return true;
        }

        // 경제(Vault) 체크 + 소지금 조건
        var eco = JobPlugin.economy();
        if (eco == null) {
            p.sendMessage(ChatColor.RED + "경제 시스템(Vault)을 찾을 수 없습니다. 전직을 진행할 수 없습니다.");
            return true;
        }
        double bal = 0.0;
        try { bal = eco.getBalance(p); } catch (Throwable ignore) {}
        if (bal < 10_000) {
            p.sendMessage(ChatColor.RED + "전직 실패: 소지금 10,000원 이상 필요합니다. (현재 " + (int)bal + "원)");
            return true;
        }

        // 전직 처리
        Map<UUID, String> jobs = plugin.getPlayerJobs();
        jobs.put(p.getUniqueId(), "겜블러" + "/" + subJob);
        plugin.savePlayerJobs();

        // 케인 소드 지급
        p.getInventory().addItem(CaneSwordFactory.create());

        p.sendMessage(ChatColor.GOLD + "도박사(겜블러)로 전직되었습니다!");
        p.sendMessage(ChatColor.YELLOW + "케인 소드를 지급했습니다.");
        DamageBoard.display(p);
        return true;
    }

    /* ===================== TabComplete ===================== */

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!(sender instanceof Player)) return out;

        if (args.length == 1) {
            out.add("목록");
            out.add("상황");
            out.add("취소");
            out.add("확정");
            out.addAll(mainJobDescriptions.keySet()); // 전공 후보
            return filter(out, args[0]);
        }

        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("확정")) {
                out.add("겜블러");
                return filter(out, args[1]);
            } else {
                // 부전공 후보
                out.addAll(subJobDescriptions.keySet());
                return filter(out, args[1]);
            }
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("확정")) {
            // /전직 확정 겜블러 <부전공>
            out.addAll(subJobDescriptions.keySet());
            return filter(out, args[2]);
        }

        return out;
    }

    private List<String> filter(List<String> src, String prefix) {
        String low = (prefix == null) ? "" : prefix.toLowerCase();
        List<String> res = new ArrayList<>();
        for (String s : src) {
            if (s.toLowerCase().startsWith(low)) res.add(s);
        }
        return res;
    }
}
