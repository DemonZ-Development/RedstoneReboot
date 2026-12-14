package dev.demonz.redstonereboot.bukkit.managers;

import dev.demonz.redstonereboot.common.platform.PlatformConfig;
import dev.demonz.redstonereboot.common.seasonal.FestivalGreetingMode;
import dev.demonz.redstonereboot.common.seasonal.FestivalPostponeScope;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public class ConfigManager implements PlatformConfig {

    public static final int CURRENT_CONFIG_VERSION = 5;

    private final Plugin plugin;
    private volatile FileConfiguration config;

    public ConfigManager(Plugin plugin) {
        this.plugin = plugin;
        loadConfig();
    }

    private void loadConfig() {
        plugin.saveDefaultConfig();
        config = plugin.getConfig();
        migrateConfig(config);
        if (isStrictValidationEnabled()) {
            validateConfiguration();
        }
    }

    private void migrateConfig(FileConfiguration cfg) {
        int version = cfg.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }

        plugin.getLogger().info("Migrating config.yml from version " + version + " to " + CURRENT_CONFIG_VERSION + "...");

        boolean backupEnabled = cfg.getBoolean("advanced.backup-on-migration", true);
        if (backupEnabled) {
            java.io.File configFile = new java.io.File(plugin.getDataFolder(), "config.yml");
            if (configFile.exists()) {
                java.io.File backupFile = new java.io.File(plugin.getDataFolder(), "config.yml.v" + version + ".backup");
                try {
                    java.nio.file.Files.copy(configFile.toPath(), backupFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    plugin.getLogger().info("Created config backup: " + backupFile.getName());
                } catch (Exception e) {
                    plugin.getLogger().warning("Failed to create config backup: " + e.getMessage());
                }
            }
        }

        if (version < 3) {
            cfg.set("permissions.luckperms.default-permission", null);
            cfg.set("permissions.luckperms.admin-permission", null);
            cfg.set("advanced.async-operations", null);
            cfg.set("advanced.thread-pool-size", null);

            if (!cfg.contains("permissions.fallback.use-op-as-admin")) {
                cfg.set("permissions.fallback.use-op-as-admin", true);
            }
            if (!cfg.contains("permissions.fallback.default-level")) {
                cfg.set("permissions.fallback.default-level", 2);
            }
            if (!cfg.contains("permissions.fallback.public-permissions-enabled")) {
                cfg.set("permissions.fallback.public-permissions-enabled", true);
            }
            if (!cfg.contains("placeholders.enabled")) {
                cfg.set("placeholders.enabled", true);
            }
            if (!cfg.contains("advanced.metrics-enabled")) {
                cfg.set("advanced.metrics-enabled", true);
            }
            if (!cfg.contains("advanced.shutdown-delay-ticks")) {
                cfg.set("advanced.shutdown-delay-ticks", 60);
            }
        }

        if (version < 4) {
            if (!cfg.contains("advanced.history-file")) {
                cfg.set("advanced.history-file", "logs/redstonereboot/restarts.log");
            }
        }

        if (version < 5) {
            if (!cfg.contains("seasonal.enabled")) cfg.set("seasonal.enabled", true);
            if (!cfg.contains("seasonal.greeting")) cfg.set("seasonal.greeting", "admins");
            if (!cfg.contains("seasonal.halloween.enabled")) cfg.set("seasonal.halloween.enabled", true);
            if (!cfg.contains("seasonal.valentines-day.enabled")) cfg.set("seasonal.valentines-day.enabled", true);
            if (!cfg.contains("seasonal.april-fools.enabled")) cfg.set("seasonal.april-fools.enabled", true);
            if (!cfg.contains("seasonal.minecraft-anniversary.enabled")) cfg.set("seasonal.minecraft-anniversary.enabled", true);
            if (!cfg.contains("seasonal.summer-solstice.enabled")) cfg.set("seasonal.summer-solstice.enabled", true);
            if (!cfg.contains("seasonal.christmas.enabled")) cfg.set("seasonal.christmas.enabled", true);
            if (!cfg.contains("seasonal.christmas.advent-messages")) cfg.set("seasonal.christmas.advent-messages", true);
            if (!cfg.contains("seasonal.christmas.bell-on-countdown")) cfg.set("seasonal.christmas.bell-on-countdown", true);
            if (!cfg.contains("seasonal.christmas.day-command")) cfg.set("seasonal.christmas.day-command", "");
            if (!cfg.contains("seasonal.new-year.enabled")) cfg.set("seasonal.new-year.enabled", true);
            if (!cfg.contains("seasonal.new-year.countdown-seconds")) cfg.set("seasonal.new-year.countdown-seconds", 10);
            if (!cfg.contains("seasonal.new-year.fireworks-for-admins")) cfg.set("seasonal.new-year.fireworks-for-admins", true);
            if (!cfg.contains("seasonal.new-year.year-in-review")) cfg.set("seasonal.new-year.year-in-review", true);
            if (!cfg.contains("seasonal.festival-postpone.enabled")) cfg.set("seasonal.festival-postpone.enabled", true);
            if (!cfg.contains("seasonal.festival-postpone.minutes")) cfg.set("seasonal.festival-postpone.minutes", 300);
            if (!cfg.contains("seasonal.festival-postpone.apply-to")) cfg.set("seasonal.festival-postpone.apply-to", "first");
            if (!cfg.contains("updates.source")) cfg.set("updates.source", "auto");
            if (!cfg.contains("updates.check-interval-hours")) cfg.set("updates.check-interval-hours", 6);
            if (!cfg.contains("advanced.announce-discord")) cfg.set("advanced.announce-discord", true);
        }

        cfg.set("config-version", CURRENT_CONFIG_VERSION);

        plugin.saveConfig();
        plugin.getLogger().info("Successfully migrated config.yml to version " + CURRENT_CONFIG_VERSION + "!");
    }

    private void validateConfiguration() {
        validateConfiguration(this.config);
    }

    private void validateConfiguration(FileConfiguration cfg) {
        int version = cfg.getInt("config-version", CURRENT_CONFIG_VERSION);
        if (version < CURRENT_CONFIG_VERSION) {
            plugin.getLogger().warning("Your config.yml is outdated! (v" + version + " < v" + CURRENT_CONFIG_VERSION + ")");
        }

        String timezone = cfg.getString("scheduled-restarts.timezone", "UTC");
        try {
            ZoneId.of(timezone);
        } catch (Exception exception) {
            throw new RuntimeException("Invalid timezone '" + timezone + "'. Use a valid ZoneId like 'Europe/London' or 'UTC'.");
        }

        for (String time : cfg.getStringList("scheduled-restarts.times")) {
            if (!time.matches("^([0-1]?\\d|2[0-3]):[0-5]\\d$")) {
                throw new RuntimeException("Invalid time format '" + time + "'. Use HH:MM (24-hour).");
            }
        }

        Set<String> validDays = Set.of("ALL");
        Set<String> weekdayKeys = java.util.Arrays.stream(DayOfWeek.values())
            .map(Enum::name)
            .collect(Collectors.toSet());
        List<String> configuredDays = cfg.getStringList("scheduled-restarts.days");
        List<String> days = configuredDays.isEmpty() ? List.of("ALL") : configuredDays;
        for (String day : days) {
            String normalized = day.toUpperCase(Locale.ROOT);
            if (!validDays.contains(normalized) && !weekdayKeys.contains(normalized)) {
                throw new RuntimeException("Invalid day value '" + day + "'.");
            }
        }

        double tpsThreshold = cfg.getDouble("monitoring.tps-threshold", 18.0D);
        if (tpsThreshold < 0.0D || tpsThreshold > 20.0D) {
            throw new RuntimeException("TPS threshold must be between 0 and 20.");
        }
        double memThreshold = cfg.getDouble("monitoring.memory-threshold", 85.0D);
        if (memThreshold < 0.0D || memThreshold > 100.0D) {
            throw new RuntimeException("Memory threshold must be between 0 and 100.");
        }
        double emergTps = cfg.getDouble("emergency.tps-threshold", 12.0D);
        if (emergTps < 0.0D || emergTps > 20.0D) {
            throw new RuntimeException("Emergency TPS threshold must be between 0 and 20.");
        }
        double emergMem = cfg.getDouble("emergency.memory-threshold", 95.0D);
        if (emergMem < 0.0D || emergMem > 100.0D) {
            throw new RuntimeException("Emergency memory threshold must be between 0 and 100.");
        }
        if (cfg.getInt("monitoring.check-interval", 30) <= 0) {
            throw new RuntimeException("Monitoring check-interval must be greater than 0.");
        }
        if (cfg.getInt("monitoring.consecutive-checks", 3) <= 0) {
            throw new RuntimeException("Monitoring consecutive-checks must be greater than 0.");
        }
        if (cfg.getInt("emergency.delay", 30) < 0) {
            throw new RuntimeException("Emergency delay must not be negative.");
        }
        int permLevel = cfg.getInt("permissions.fallback.default-level", 2);
        if (permLevel < 0 || permLevel > 4) {
            throw new RuntimeException("default-permission-level must be 0-4 (got " + permLevel + ").");
        }
        String greeting = cfg.getString("seasonal.greeting", "admins");
        if (!Set.of("admins", "all", "none").contains(greeting.toLowerCase(Locale.ROOT))) {
            throw new RuntimeException("seasonal.greeting must be admins, all, or none.");
        }
        int countdownSeconds = cfg.getInt("seasonal.new-year.countdown-seconds", 10);
        if (countdownSeconds < 0 || countdownSeconds > 60) {
            throw new RuntimeException("seasonal.new-year.countdown-seconds must be between 0 and 60.");
        }
        int postponeMinutes = cfg.getInt("seasonal.festival-postpone.minutes", 300);
        if (postponeMinutes < 1 || postponeMinutes > 1440) {
            throw new RuntimeException("seasonal.festival-postpone.minutes must be between 1 and 1440.");
        }
        String applyTo = cfg.getString("seasonal.festival-postpone.apply-to", "first");
        if (!Set.of("first", "all").contains(applyTo.toLowerCase(Locale.ROOT))) {
            throw new RuntimeException("seasonal.festival-postpone.apply-to must be first or all.");
        }
        String updateSource = cfg.getString("updates.source", "auto");
        if (!Set.of("auto", "demonz", "modrinth").contains(updateSource.toLowerCase(Locale.ROOT))) {
            throw new RuntimeException("updates.source must be auto, demonz, or modrinth.");
        }
        int updateInterval = cfg.getInt("updates.check-interval-hours", 6);
        if (updateInterval < 1 || updateInterval > 168) {
            throw new RuntimeException("updates.check-interval-hours must be between 1 and 168.");
        }
    }

    public void reloadConfig() {
        java.io.File configFile = new java.io.File(plugin.getDataFolder(), "config.yml");
        org.bukkit.configuration.file.YamlConfiguration tempConfig = new org.bukkit.configuration.file.YamlConfiguration();
        try {
            tempConfig.load(configFile);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to parse config.yml: " + e.getMessage() + " — keeping previous config!");
            throw new RuntimeException("Invalid YAML configuration: " + e.getMessage(), e);
        }

        plugin.reloadConfig();
        FileConfiguration newConfig = plugin.getConfig();
        migrateConfig(newConfig);
        if (isStrictValidationEnabled()) {
            try {
                validateConfiguration(newConfig);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Config validation failed — keeping previous config. Error: " + e.getMessage());
                throw e;
            }
        }
        this.config = newConfig;
    }

    public int getConfigVersion() {
        return config.getInt("config-version", CURRENT_CONFIG_VERSION);
    }

    public String getPrefix() {
        return config.getString("general.plugin-prefix", "§8[§cRedstone§8] §aReboot");
    }

    public boolean isDebugMode() {
        return config.getBoolean("general.debug-mode", false);
    }

    public boolean isStrictValidationEnabled() {
        return config.getBoolean("general.strict-validation", true);
    }

    public boolean isScheduledRestartsEnabled() {
        return config.getBoolean("scheduled-restarts.enabled", true);
    }

    public List<String> getScheduledTimes() {
        return config.getStringList("scheduled-restarts.times");
    }

    public String getTimezone() {
        return config.getString("scheduled-restarts.timezone", "UTC");
    }

    public ZoneId getZoneId() {
        try {
            return ZoneId.of(getTimezone());
        } catch (Exception exception) {
            plugin.getLogger().warning("Invalid timezone '" + getTimezone() + "' in config. Falling back to UTC.");
            return ZoneId.of("UTC");
        }
    }

    public List<String> getScheduledDays() {
        List<String> configuredDays = config.getStringList("scheduled-restarts.days");
        return configuredDays.isEmpty() ? List.of("ALL") : configuredDays;
    }

    public int getScheduledWarningTime() {
        return Math.max(config.getInt("scheduled-restarts.warning-time", 300), 0);
    }

    public boolean isAlertsEnabled() {
        return config.getBoolean("alerts.enabled", true);
    }

    public List<Integer> getWarningTimes() {
        return config.getIntegerList("alerts.warning-times").stream()
            .filter(value -> value > 0)
            .distinct()
            .sorted(Comparator.reverseOrder())
            .toList();
    }

    public boolean isChatAlertsEnabled() {
        return config.getBoolean("alerts.chat.enabled", true);
    }

    public String getChatAlertFormat() {
        return config.getString("alerts.chat.format", "§8[§cRedstone§8] §eServer will restart in §c{time}§e!");
    }

    public boolean isTitleAlertsEnabled() {
        return config.getBoolean("alerts.title.enabled", true);
    }

    public String getTitleMainText() {
        return config.getString("alerts.title.main-title", "§cServer Restart");
    }

    public String getTitleSubText() {
        return config.getString("alerts.title.sub-title", "§ein §c{time}");
    }

    public boolean isActionBarAlertsEnabled() {
        return config.getBoolean("alerts.actionbar.enabled", true);
    }

    public String getActionBarFormat() {
        return config.getString("alerts.actionbar.format", "§8[§cRedstone§8] §eRestart in: §c{time}");
    }

    public boolean isSoundAlertsEnabled() {
        return config.getBoolean("alerts.sound.enabled", true);
    }

    public String getSoundName() {
        return config.getString("alerts.sound.sound-name", "BLOCK_NOTE_BLOCK_PLING");
    }

    public boolean isMonitoringEnabled() {
        return config.getBoolean("monitoring.enabled", true);
    }

    public double getTpsThreshold() {
        return config.getDouble("monitoring.tps-threshold", 18.0D);
    }

    public double getMemoryThreshold() {
        return config.getDouble("monitoring.memory-threshold", 85.0D);
    }

    public int getCheckInterval() {
        return Math.max(config.getInt("monitoring.check-interval", 30), 1);
    }

    public int getConsecutiveChecks() {
        return Math.max(config.getInt("monitoring.consecutive-checks", 3), 1);
    }

    public boolean isEmergencyRestartEnabled() {
        return config.getBoolean("emergency.enabled", true);
    }

    public double getEmergencyTpsThreshold() {
        return config.getDouble("emergency.tps-threshold", 12.0D);
    }

    public double getEmergencyMemoryThreshold() {
        return config.getDouble("emergency.memory-threshold", 95.0D);
    }

    public int getEmergencyDelay() {
        return Math.max(config.getInt("emergency.delay", 30), 0);
    }

    public int getShutdownDelayTicks() {
        return Math.max(config.getInt("advanced.shutdown-delay-ticks", 60), 0);
    }

    public boolean isLuckPermsIntegrationEnabled() {
        return config.getBoolean("permissions.luckperms.integration-enabled", true);
    }

    public boolean isUseOpAsAdminEnabled() {
        return config.getBoolean("permissions.fallback.use-op-as-admin", true);
    }

    public boolean isPlaceholderAPIEnabled() {
        return config.getBoolean("placeholders.enabled", true);
    }

    @Override
    public int getDefaultPermissionLevel() {
        return config.getInt("permissions.fallback.default-level", 2);
    }

    @Override
    public boolean isPublicPermissionsEnabled() {
        return config.getBoolean("permissions.fallback.public-permissions-enabled", true);
    }

    public boolean isMetricsEnabled() {
        return config.getBoolean("advanced.metrics-enabled", true);
    }

    public boolean isDiscordEnabled() {
        return config.getBoolean("integrations.discord.enabled", false);
    }

    public String getDiscordWebhookUrl() {
        return config.getString("integrations.discord.webhook-url", "");
    }

    public String getDiscordUsername() {
        return config.getString("integrations.discord.username", "RedstoneReboot");
    }

    @Override
    public String getRestartHistoryFile() {
        String path = config.getString("advanced.history-file");
        if (path == null || path.isBlank()) {
            path = config.getString("general.history-file");
        }
        return (path != null && !path.isBlank()) ? path.trim() : "logs/redstonereboot/restarts.log";
    }

    @Override
    public boolean isSeasonalEnabled() {
        return config.getBoolean("seasonal.enabled", true);
    }

    @Override
    public FestivalGreetingMode getSeasonalGreetingMode() {
        return FestivalGreetingMode.parse(config.getString("seasonal.greeting", "admins"));
    }

    @Override
    public boolean isHalloweenEnabled() {
        return config.getBoolean("seasonal.halloween.enabled", true);
    }

    @Override
    public boolean isValentinesDayEnabled() {
        return config.getBoolean("seasonal.valentines-day.enabled", true);
    }

    @Override
    public boolean isAprilFoolsEnabled() {
        return config.getBoolean("seasonal.april-fools.enabled", true);
    }

    @Override
    public boolean isMinecraftAnniversaryEnabled() {
        return config.getBoolean("seasonal.minecraft-anniversary.enabled", true);
    }

    @Override
    public boolean isSummerSolsticeEnabled() {
        return config.getBoolean("seasonal.summer-solstice.enabled", true);
    }

    @Override
    public boolean isChristmasEnabled() {
        return config.getBoolean("seasonal.christmas.enabled", true);
    }

    @Override
    public boolean isChristmasAdventMessagesEnabled() {
        return config.getBoolean("seasonal.christmas.advent-messages", true);
    }

    @Override
    public boolean isChristmasBellEnabled() {
        return config.getBoolean("seasonal.christmas.bell-on-countdown", true);
    }

    @Override
    public String getChristmasDayCommand() {
        return config.getString("seasonal.christmas.day-command", "");
    }

    @Override
    public boolean isNewYearEnabled() {
        return config.getBoolean("seasonal.new-year.enabled", true);
    }

    @Override
    public int getNewYearCountdownSeconds() {
        return Math.max(0, Math.min(60, config.getInt("seasonal.new-year.countdown-seconds", 10)));
    }

    @Override
    public boolean isNewYearFireworksEnabled() {
        return config.getBoolean("seasonal.new-year.fireworks-for-admins", true);
    }

    @Override
    public boolean isNewYearYearReviewEnabled() {
        return config.getBoolean("seasonal.new-year.year-in-review", true);
    }

    @Override
    public boolean isFestivalPostponeEnabled() {
        return config.getBoolean("seasonal.festival-postpone.enabled", true);
    }

    @Override
    public int getFestivalPostponeMinutes() {
        return Math.max(1, Math.min(1440, config.getInt("seasonal.festival-postpone.minutes", 300)));
    }

    @Override
    public FestivalPostponeScope getFestivalPostponeScope() {
        return FestivalPostponeScope.parse(config.getString("seasonal.festival-postpone.apply-to", "first"));
    }

    @Override
    public String getUpdateSource() {
        return config.getString("updates.source", "auto");
    }

    @Override
    public int getUpdateCheckIntervalHours() {
        return Math.max(1, Math.min(168, config.getInt("updates.check-interval-hours", 6)));
    }

    @Override
    public boolean isAnnounceDiscordEnabled() {
        return config.getBoolean("advanced.announce-discord", true);
    }

    public FileConfiguration getRawConfig() {
        return config;
    }
}
