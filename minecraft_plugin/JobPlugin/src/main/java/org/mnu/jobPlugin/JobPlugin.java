package org.mnu.jobPlugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import org.mnu.jobPlugin.command.JobAdvancementCommand;
import org.mnu.jobPlugin.command.JobChangeAdminCommand;
import org.mnu.jobPlugin.command.JobResetAdminCommand;

import org.mnu.jobPlugin.listener.*;
import org.mnu.jobPlugin.ui.DamageBoard;

// Vault
import net.milkbowl.vault.economy.Economy;

// 커맨드 & 로그
import org.mnu.jobPlugin.command.EconomyCommands;
import org.mnu.jobPlugin.command.EconomyLogCommand;
import org.mnu.jobPlugin.command.HelpCommand;
import org.mnu.jobPlugin.command.StarterKitCommand;
import org.mnu.jobPlugin.util.EconomyLog;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.HashMap;

public final class JobPlugin extends JavaPlugin {

    private final Map<UUID, String>      playerJobs  = new HashMap<>();
    private final Map<UUID, PlayerMode>  playerModes = new ConcurrentHashMap<>();

    // 1.21+: UUID 대신 NamespacedKey로 AttributeModifier 식별
    private NamespacedKey barbarianAxeSpeedKey;

    // Vault Economy
    private static Economy econ;

    // ====== 글로벌 쿨타임 관리 ======
    private final Map<UUID, Long> globalCooldownUntil = new ConcurrentHashMap<>();
    private long gamblerGlobalCooldownMillis = 700L; // 기본 0.7초 (config로 오버라이드)

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadPlayerJobs();

        // 설정에서 글로벌 쿨다운(ms) 읽기 (기본 700ms)
        try {
            gamblerGlobalCooldownMillis = getConfig().getLong("gambler.globalCooldownMillis", 700L);
        } catch (Throwable ignore) {}
        getLogger().info("[GCD] Gambler global cooldown = " + gamblerGlobalCooldownMillis + " ms");

        // AttributeModifier 키 준비
        barbarianAxeSpeedKey = new NamespacedKey(this, "barbarian_axe_speed");

        // Vault Economy 초기화
        if (!setupEconomy()) {
            getLogger().severe("Vault Economy를 찾지 못했습니다. (소지금은 0으로 표시됩니다)");
        }

        // 로그 모듈 초기화(선택 기능)
        try { EconomyLog.init(this); } catch (Throwable ignore) {}

        // ★ CaneSwordFactory 초기화 (겜블러 리스너 등록 전에!)
        try {
            org.mnu.jobPlugin.util.CaneSwordFactory.init(this);
        } catch (Throwable t) {
            getLogger().warning("CaneSwordFactory 초기화 실패: " + t.getMessage());
        }

        getLogger().info("JobPlugin이 활성화되었습니다.");

        // 이벤트 등록
        var pm = getServer().getPluginManager();
        BarbarianAbilityListener barbarian = new BarbarianAbilityListener(this);
        pm.registerEvents(barbarian, this);
        pm.registerEvents(new PlayerConnectionListener(this, barbarian), this);
        pm.registerEvents(new ModeChangeListener(this), this);
        pm.registerEvents(new SwordsmanAbilityListener(this), this);
        pm.registerEvents(new ArcherAbilityListener(this), this);
        pm.registerEvents(new AssassinAbilityListener(this), this);
        pm.registerEvents(new ExplorerAbilityListener(this), this);

        // === 겜블러 리스너 등록 (단 한 번) ===
        GamblerAbilityListener gambler = null;
        try {
            gambler = new GamblerAbilityListener(this, economy());
            pm.registerEvents(gambler, this);
        } catch (Throwable t) {
            getLogger().warning("GamblerAbilityListener 등록 실패: " + t.getMessage());
        }

        // 사이드바 보드
        DamageBoard.init(this);

        // ===== 명령어 등록 =====
        try {
            // (1) 전직 계열
            if (getCommand("전직") != null) {
                var cmd = new JobAdvancementCommand(this);
                getCommand("전직").setExecutor(cmd);
                if (cmd instanceof org.bukkit.command.TabCompleter tc) {
                    getCommand("전직").setTabCompleter(tc);
                }
            }
            if (getCommand("전직바꾸기") != null) {
                var cmd = new JobChangeAdminCommand(this);
                getCommand("전직바꾸기").setExecutor(cmd);
                if (cmd instanceof org.bukkit.command.TabCompleter tc) {
                    getCommand("전직바꾸기").setTabCompleter(tc);
                }
            }
            if (getCommand("전직해제") != null) {
                var cmd = new JobResetAdminCommand(this);
                getCommand("전직해제").setExecutor(cmd);
                if (cmd instanceof org.bukkit.command.TabCompleter tc) {
                    getCommand("전직해제").setTabCompleter(tc);
                }
            }

            // (2) 경제 관련 (하나의 executor/tabCompleter로 묶음)
            EconomyCommands econCmd = new EconomyCommands(this);
            String[] econCmds = {
                    "계좌이체","재산압류","재산설정","금액확인",
                    "송금차단","송금허용","송금차단설정","송금금지설정","일괄지급"
            };
            for (String c : econCmds) {
                if (getCommand(c) != null) {
                    getCommand(c).setExecutor(econCmd);
                    getCommand(c).setTabCompleter(econCmd);
                }
            }
            if (getCommand("거래로그") != null) {
                getCommand("거래로그").setExecutor(new EconomyLogCommand(this));
            }

            // (3) 도움말 (/도움말)
            if (getCommand("도움말") != null) {
                HelpCommand helpCmd = new HelpCommand(this);
                getCommand("도움말").setExecutor(helpCmd);
                getCommand("도움말").setTabCompleter(helpCmd);
            }

            // (4) 기초물품 지급 (/기초물품 지급 [플레이어])
            if (getCommand("기초물품") != null) {
                StarterKitCommand kitCmd = new StarterKitCommand();
                getCommand("기초물품").setExecutor(kitCmd);
                getCommand("기초물품").setTabCompleter(kitCmd);
            }

            // (5) 투자금액 명령 (/투자금액 설정 <금액>)
            if (getCommand("투자금액") != null && gambler != null) {
                var investCmd = new org.mnu.jobPlugin.command.InvestAmountCommand(this, gambler);
                getCommand("투자금액").setExecutor(investCmd);
                getCommand("투자금액").setTabCompleter(investCmd);
            }

            // ★ (6) 관리자 전용 케인 지급 명령 (/케인지급)
            if (getCommand("케인지급") != null) {
                var give = new org.mnu.jobPlugin.command.CaneGiveCommand();
                getCommand("케인지급").setExecutor(give);
                getCommand("케인지급").setTabCompleter(give);
            }

        } catch (Throwable ignore) {
            // 일부 커맨드 클래스가 없으면 조용히 스킵
        }

        cleanupModifiers();
        startBarbarianPassiveChecker();
    }


    @Override
    public void onDisable() {
        // 사이드바 갱신 타이머 정리
        try { org.mnu.jobPlugin.ui.DamageBoard.shutdown(); } catch (Throwable ignore) {}
        // 버프 정리 & 데이터 저장
        cleanupModifiers();
        savePlayerJobs();
        try { EconomyLog.shutdown(); } catch (Throwable ignore) {}
        getLogger().info("JobPlugin이 비활성화되었습니다.");
    }

    /** 바바리안 도끼 패시브: 기존 버프 정리 */
    private void cleanupModifiers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            AttributeInstance inst = player.getAttribute(Attribute.GENERIC_ATTACK_SPEED);
            if (inst == null) continue;
            AttributeModifier existing = inst.getModifier(barbarianAxeSpeedKey);
            if (existing != null) inst.removeModifier(existing);
        }
    }

    /** 바바리안 도끼 패시브: 1초마다 상태 체크 */
    private void startBarbarianPassiveChecker() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    String jobData = getPlayerJobs().get(player.getUniqueId());
                    AttributeInstance inst = player.getAttribute(Attribute.GENERIC_ATTACK_SPEED);
                    if (inst == null) continue;

                    // 중첩 방지: 기존 버프 제거
                    AttributeModifier existing = inst.getModifier(barbarianAxeSpeedKey);
                    if (existing != null) inst.removeModifier(existing);

                    boolean shouldHaveBuff =
                            jobData != null
                                    && jobData.startsWith("바바리안")
                                    && player.getInventory().getItemInMainHand().getType().name().endsWith("_AXE");

                    if (shouldHaveBuff) {
                        double current = inst.getValue();   // 현재(최종) 값
                        double bonus   = current * 0.10;    // +10%
                        AttributeModifier mod = new AttributeModifier(
                                barbarianAxeSpeedKey, bonus, AttributeModifier.Operation.ADD_NUMBER
                        );
                        inst.addTransientModifier(mod);
                    }
                }
            }
        }.runTaskTimer(this, 0L, 20L);
    }

    /** 플레이어의 현재 모드(기본: 생활) */
    public PlayerMode getPlayerMode(UUID playerId) {
        return playerModes.getOrDefault(playerId, PlayerMode.LIFE);
    }

    /** 플레이어 모드 설정 */
    public void setPlayerMode(Player player, PlayerMode mode) {
        playerModes.put(player.getUniqueId(), mode);
    }

    /** 플레이어 모드 토글(생활↔전투) */
    public void togglePlayerMode(Player player) {
        PlayerMode currentMode = getPlayerMode(player.getUniqueId());
        PlayerMode nextMode    = (currentMode == PlayerMode.COMBAT) ? PlayerMode.LIFE : PlayerMode.COMBAT;
        playerModes.put(player.getUniqueId(), nextMode);

        NamedTextColor color = (nextMode == PlayerMode.COMBAT) ? NamedTextColor.RED : NamedTextColor.GREEN;
        player.sendActionBar(Component.text("▶ " + nextMode.getDisplayName() + " ◀", color));
        // 사이드바 즉시 갱신
        org.mnu.jobPlugin.ui.DamageBoard.display(player);
    }

    /** 플레이어 퇴장 시 모드 데이터 정리 */
    public void clearPlayerMode(Player player) {
        playerModes.remove(player.getUniqueId());
    }

    public Map<UUID, String> getPlayerJobs() {
        return playerJobs;
    }

    public void loadPlayerJobs() {
        FileConfiguration config = getConfig();
        ConfigurationSection dataSection = config.getConfigurationSection("data");
        if (dataSection != null) {
            for (String uuidString : dataSection.getKeys(false)) {
                playerJobs.put(UUID.fromString(uuidString), dataSection.getString(uuidString));
            }
        }
    }

    public void savePlayerJobs() {
        FileConfiguration config = getConfig();
        config.set("data", null);
        for (Map.Entry<UUID, String> entry : playerJobs.entrySet()) {
            config.set("data." + entry.getKey().toString(), entry.getValue());
        }
        saveConfig();
    }

    /* ===== Vault Economy ===== */
    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    public static Economy economy() {
        return econ;
    }

    // ====== 글로벌 쿨타임 API ======

    /**
     * 글로벌 쿨타임을 시도합니다.
     * - 아직 GCD가 끝나지 않았다면 false를 반환(스킬 사용 불가).
     * - 가능하면 다음 종료시각을 설정하고 true를 반환(스킬 사용 가능).
     */
    public boolean tryUseGlobalCooldown(Player player) {
        long now = System.currentTimeMillis();
        long until = globalCooldownUntil.getOrDefault(player.getUniqueId(), 0L);
        if (now < until) {
            long remainMs = until - now;
            long remainSec = Math.max(1, remainMs / 1000);
            player.sendActionBar(Component.text("글로벌 쿨타임 " + remainSec + "초 남음", NamedTextColor.RED));
            return false;
        }
        globalCooldownUntil.put(player.getUniqueId(), now + gamblerGlobalCooldownMillis);
        return true;
    }

    /** 글로벌 쿨타임 길이를 ms로 반환 */
    public long getGamblerGlobalCooldownMillis() {
        return gamblerGlobalCooldownMillis;
    }

    /** 런타임에서 GCD 길이를 동적으로 바꾸고 싶을 때 사용 */
    public void setGamblerGlobalCooldownMillis(long millis) {
        this.gamblerGlobalCooldownMillis = Math.max(0L, millis);
    }
}
