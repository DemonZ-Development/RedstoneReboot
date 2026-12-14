package dev.demonz.redstonereboot.common.platform;

import dev.demonz.redstonereboot.common.seasonal.FestivalGreetingMode;
import dev.demonz.redstonereboot.common.seasonal.FestivalPostponeScope;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;

public class SimplePlatformConfig implements PlatformConfig {

    private static final Logger LOGGER = Logger.getLogger(SimplePlatformConfig.class.getName());

    private volatile boolean scheduledRestartsEnabled = false;
    private volatile List<String> scheduledTimes = new ArrayList<>();
    private volatile List<String> scheduledDays = new ArrayList<>(Collections.singletonList("ALL"));
    private volatile String timezone = "UTC";
    private volatile int scheduledWarningTime = 300;
    private volatile List<Integer> warningTimes = new ArrayList<>(List.of(300, 60, 30, 10, 5));
    private volatile boolean alertsEnabled = true;

    private volatile boolean monitoringEnabled = false;
    private volatile double tpsThreshold = 18.0;
    private volatile double memoryThreshold = 85.0;
    private volatile int checkInterval = 30;
    private volatile int consecutiveChecks = 3;

    private volatile boolean emergencyRestartEnabled = false;
    private volatile double emergencyTpsThreshold = 12.0;
    private volatile double emergencyMemoryThreshold = 95.0;
    private volatile int emergencyDelay = 30;
    private volatile int shutdownDelayTicks = 60;
    private volatile boolean useOpAsAdminEnabled = true;
    private volatile int defaultPermissionLevel = 2;
    private volatile boolean publicPermissionsEnabled = true;

    @Override public boolean isScheduledRestartsEnabled() { return scheduledRestartsEnabled; }
    @Override public List<String> getScheduledTimes() { return Collections.unmodifiableList(scheduledTimes); }
    @Override public List<String> getScheduledDays() { return Collections.unmodifiableList(scheduledDays); }
    @Override public ZoneId getZoneId() {
        try {
            return ZoneId.of(timezone);
        } catch (Exception e) {
            LOGGER.warning("Invalid timezone '" + timezone + "' configured, falling back to UTC");
            return ZoneId.of("UTC");
        }
    }
    @Override public String getTimezone() { return timezone; }
    @Override public int getScheduledWarningTime() { return scheduledWarningTime; }
    @Override public List<Integer> getWarningTimes() { return Collections.unmodifiableList(warningTimes); }
    @Override public boolean isAlertsEnabled() { return alertsEnabled; }
    @Override public boolean isMonitoringEnabled() { return monitoringEnabled; }
    @Override public double getTpsThreshold() { return tpsThreshold; }
    @Override public double getMemoryThreshold() { return memoryThreshold; }
    @Override public int getCheckInterval() { return checkInterval; }
    @Override public int getConsecutiveChecks() { return consecutiveChecks; }
    @Override public boolean isEmergencyRestartEnabled() { return emergencyRestartEnabled; }
    @Override public double getEmergencyTpsThreshold() { return emergencyTpsThreshold; }
    @Override public double getEmergencyMemoryThreshold() { return emergencyMemoryThreshold; }
    @Override public int getEmergencyDelay() { return emergencyDelay; }
    @Override public int getShutdownDelayTicks() { return shutdownDelayTicks; }
    @Override public boolean isUseOpAsAdminEnabled() { return useOpAsAdminEnabled; }
    @Override public int getDefaultPermissionLevel() { return defaultPermissionLevel; }
    @Override public boolean isPublicPermissionsEnabled() { return publicPermissionsEnabled; }

    public void setScheduledRestartsEnabled(boolean enabled) { this.scheduledRestartsEnabled = enabled; }
    public void setScheduledTimes(List<String> times) { this.scheduledTimes = times; }
    public void setScheduledDays(List<String> days) { this.scheduledDays = days; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public void setScheduledWarningTime(int warningTime) { this.scheduledWarningTime = warningTime; }
    public void setWarningTimes(List<Integer> warningTimes) { this.warningTimes = warningTimes; }
    public void setAlertsEnabled(boolean alertsEnabled) { this.alertsEnabled = alertsEnabled; }
    public void setMonitoringEnabled(boolean monitoringEnabled) { this.monitoringEnabled = monitoringEnabled; }
    public void setTpsThreshold(double tpsThreshold) { this.tpsThreshold = tpsThreshold; }
    public void setMemoryThreshold(double memoryThreshold) { this.memoryThreshold = memoryThreshold; }
    public void setCheckInterval(int checkInterval) { this.checkInterval = checkInterval; }
    public void setConsecutiveChecks(int consecutiveChecks) { this.consecutiveChecks = consecutiveChecks; }
    public void setEmergencyRestartEnabled(boolean enabled) { this.emergencyRestartEnabled = enabled; }
    public void setEmergencyTpsThreshold(double threshold) { this.emergencyTpsThreshold = threshold; }
    public void setEmergencyMemoryThreshold(double threshold) { this.emergencyMemoryThreshold = threshold; }
    public void setEmergencyDelay(int seconds) { this.emergencyDelay = seconds; }
    public void setShutdownDelayTicks(int ticks) { this.shutdownDelayTicks = ticks; }
    public void setUseOpAsAdminEnabled(boolean enabled) { this.useOpAsAdminEnabled = enabled; }
    public void setDefaultPermissionLevel(int level) { this.defaultPermissionLevel = level; }
    public void setPublicPermissionsEnabled(boolean enabled) { this.publicPermissionsEnabled = enabled; }

    private volatile String prefix = "§8[§cRedstone§8] §aReboot";
    private volatile boolean chatAlertsEnabled = true;
    private volatile String chatAlertFormat = "§8[§cRedstone§8] §eServer will restart in §c{time}§e!";
    private volatile boolean titleAlertsEnabled = true;
    private volatile String titleMainText = "§c⚡ Server Restart";
    private volatile String titleSubText = "§ein §c{time}";
    private volatile boolean actionBarAlertsEnabled = true;
    private volatile String actionBarFormat = "§8[§cRedstone§8] §eRestart in: §c{time}";
    private volatile boolean discordEnabled = false;
    private volatile String discordWebhookUrl = "";
    private volatile String discordUsername = "RedstoneReboot";
    private volatile String restartHistoryFile = "logs/redstonereboot/restarts.log";

    @Override public String getPrefix() { return prefix; }
    @Override public boolean isChatAlertsEnabled() { return chatAlertsEnabled; }
    @Override public String getChatAlertFormat() { return chatAlertFormat; }
    @Override public boolean isTitleAlertsEnabled() { return titleAlertsEnabled; }
    @Override public String getTitleMainText() { return titleMainText; }
    @Override public String getTitleSubText() { return titleSubText; }
    @Override public boolean isActionBarAlertsEnabled() { return actionBarAlertsEnabled; }
    @Override public String getActionBarFormat() { return actionBarFormat; }
    @Override public boolean isDiscordEnabled() { return discordEnabled; }
    @Override public String getDiscordWebhookUrl() { return discordWebhookUrl; }
    @Override public String getDiscordUsername() { return discordUsername; }
    @Override public String getRestartHistoryFile() { return restartHistoryFile; }

    public void setPrefix(String prefix) { this.prefix = prefix; }
    public void setChatAlertsEnabled(boolean enabled) { this.chatAlertsEnabled = enabled; }
    public void setChatAlertFormat(String format) { this.chatAlertFormat = format; }
    public void setTitleAlertsEnabled(boolean enabled) { this.titleAlertsEnabled = enabled; }
    public void setTitleMainText(String text) { this.titleMainText = text; }
    public void setTitleSubText(String text) { this.titleSubText = text; }
    public void setActionBarAlertsEnabled(boolean enabled) { this.actionBarAlertsEnabled = enabled; }
    public void setActionBarFormat(String format) { this.actionBarFormat = format; }
    public void setDiscordEnabled(boolean enabled) { this.discordEnabled = enabled; }
    public void setDiscordWebhookUrl(String url) { this.discordWebhookUrl = url; }
    public void setDiscordUsername(String username) { this.discordUsername = username; }
    public void setRestartHistoryFile(String restartHistoryFile) { this.restartHistoryFile = restartHistoryFile; }

    private volatile boolean seasonalEnabled = true;
    private volatile FestivalGreetingMode seasonalGreetingMode = FestivalGreetingMode.ADMINS;
    private volatile boolean halloweenEnabled = true;
    private volatile boolean valentinesDayEnabled = true;
    private volatile boolean aprilFoolsEnabled = true;
    private volatile boolean minecraftAnniversaryEnabled = true;
    private volatile boolean summerSolsticeEnabled = true;
    private volatile boolean christmasEnabled = true;
    private volatile boolean christmasAdventMessagesEnabled = true;
    private volatile boolean christmasBellEnabled = true;
    private volatile String christmasDayCommand = "";
    private volatile boolean newYearEnabled = true;
    private volatile int newYearCountdownSeconds = 10;
    private volatile boolean newYearFireworksEnabled = true;
    private volatile boolean newYearYearReviewEnabled = true;
    private volatile boolean festivalPostponeEnabled = true;
    private volatile int festivalPostponeMinutes = 300;
    private volatile FestivalPostponeScope festivalPostponeScope = FestivalPostponeScope.FIRST;
    private volatile String updateSource = "auto";
    private volatile int updateCheckIntervalHours = 6;
    private volatile boolean announceDiscordEnabled = true;

    @Override public boolean isSeasonalEnabled() { return seasonalEnabled; }
    @Override public FestivalGreetingMode getSeasonalGreetingMode() { return seasonalGreetingMode; }
    @Override public boolean isHalloweenEnabled() { return halloweenEnabled; }
    @Override public boolean isValentinesDayEnabled() { return valentinesDayEnabled; }
    @Override public boolean isAprilFoolsEnabled() { return aprilFoolsEnabled; }
    @Override public boolean isMinecraftAnniversaryEnabled() { return minecraftAnniversaryEnabled; }
    @Override public boolean isSummerSolsticeEnabled() { return summerSolsticeEnabled; }
    @Override public boolean isChristmasEnabled() { return christmasEnabled; }
    @Override public boolean isChristmasAdventMessagesEnabled() { return christmasAdventMessagesEnabled; }
    @Override public boolean isChristmasBellEnabled() { return christmasBellEnabled; }
    @Override public String getChristmasDayCommand() { return christmasDayCommand; }
    @Override public boolean isNewYearEnabled() { return newYearEnabled; }
    @Override public int getNewYearCountdownSeconds() { return newYearCountdownSeconds; }
    @Override public boolean isNewYearFireworksEnabled() { return newYearFireworksEnabled; }
    @Override public boolean isNewYearYearReviewEnabled() { return newYearYearReviewEnabled; }
    @Override public boolean isFestivalPostponeEnabled() { return festivalPostponeEnabled; }
    @Override public int getFestivalPostponeMinutes() { return festivalPostponeMinutes; }
    @Override public FestivalPostponeScope getFestivalPostponeScope() { return festivalPostponeScope; }
    @Override public String getUpdateSource() { return updateSource; }
    @Override public int getUpdateCheckIntervalHours() { return updateCheckIntervalHours; }
    @Override public boolean isAnnounceDiscordEnabled() { return announceDiscordEnabled; }

    public void setSeasonalEnabled(boolean enabled) { this.seasonalEnabled = enabled; }
    public void setSeasonalGreetingMode(FestivalGreetingMode mode) { this.seasonalGreetingMode = mode; }
    public void setHalloweenEnabled(boolean enabled) { this.halloweenEnabled = enabled; }
    public void setValentinesDayEnabled(boolean enabled) { this.valentinesDayEnabled = enabled; }
    public void setAprilFoolsEnabled(boolean enabled) { this.aprilFoolsEnabled = enabled; }
    public void setMinecraftAnniversaryEnabled(boolean enabled) { this.minecraftAnniversaryEnabled = enabled; }
    public void setSummerSolsticeEnabled(boolean enabled) { this.summerSolsticeEnabled = enabled; }
    public void setChristmasEnabled(boolean enabled) { this.christmasEnabled = enabled; }
    public void setChristmasAdventMessagesEnabled(boolean enabled) { this.christmasAdventMessagesEnabled = enabled; }
    public void setChristmasBellEnabled(boolean enabled) { this.christmasBellEnabled = enabled; }
    public void setChristmasDayCommand(String command) { this.christmasDayCommand = command == null ? "" : command; }
    public void setNewYearEnabled(boolean enabled) { this.newYearEnabled = enabled; }
    public void setNewYearCountdownSeconds(int seconds) { this.newYearCountdownSeconds = seconds; }
    public void setNewYearFireworksEnabled(boolean enabled) { this.newYearFireworksEnabled = enabled; }
    public void setNewYearYearReviewEnabled(boolean enabled) { this.newYearYearReviewEnabled = enabled; }
    public void setFestivalPostponeEnabled(boolean enabled) { this.festivalPostponeEnabled = enabled; }
    public void setFestivalPostponeMinutes(int minutes) { this.festivalPostponeMinutes = minutes; }
    public void setFestivalPostponeScope(FestivalPostponeScope scope) { this.festivalPostponeScope = scope; }
    public void setUpdateSource(String source) { this.updateSource = source; }
    public void setUpdateCheckIntervalHours(int hours) { this.updateCheckIntervalHours = hours; }
    public void setAnnounceDiscordEnabled(boolean enabled) { this.announceDiscordEnabled = enabled; }
}
