package dev.demonz.redstonereboot.common.platform;

import dev.demonz.redstonereboot.common.seasonal.FestivalGreetingMode;
import dev.demonz.redstonereboot.common.seasonal.FestivalPostponeScope;

import java.time.ZoneId;
import java.util.List;

public interface PlatformConfig {

    boolean isScheduledRestartsEnabled();

    List<String> getScheduledTimes();

    List<String> getScheduledDays();

    ZoneId getZoneId();

    String getTimezone();

    int getScheduledWarningTime();

    List<Integer> getWarningTimes();

    boolean isAlertsEnabled();

    boolean isMonitoringEnabled();

    double getTpsThreshold();

    double getMemoryThreshold();

    int getCheckInterval();

    int getConsecutiveChecks();

    boolean isEmergencyRestartEnabled();

    double getEmergencyTpsThreshold();

    double getEmergencyMemoryThreshold();

    int getEmergencyDelay();

    int getShutdownDelayTicks();

    boolean isUseOpAsAdminEnabled();

    default int getDefaultPermissionLevel() {
        return 2;
    }

    boolean isPublicPermissionsEnabled();

    default String getPrefix() { return "§8[§cRedstone§8] §aReboot"; }

    default boolean isChatAlertsEnabled() { return true; }

    default String getChatAlertFormat() { return "§8[§cRedstone§8] §eServer will restart in §c{time}§e!"; }

    default boolean isTitleAlertsEnabled() { return true; }

    default String getTitleMainText() { return "§c⚡ Server Restart"; }

    default String getTitleSubText() { return "§ein §c{time}"; }

    default boolean isActionBarAlertsEnabled() { return true; }

    default String getActionBarFormat() { return "§8[§cRedstone§8] §eRestart in: §c{time}"; }

    default boolean isDiscordEnabled() { return false; }

    default String getDiscordWebhookUrl() { return ""; }

    default String getDiscordUsername() { return "RedstoneReboot"; }

    default String getRestartHistoryFile() { return "logs/redstonereboot/restarts.log"; }

    default boolean isSeasonalEnabled() { return true; }

    default FestivalGreetingMode getSeasonalGreetingMode() { return FestivalGreetingMode.ADMINS; }

    default boolean isHalloweenEnabled() { return true; }

    default boolean isValentinesDayEnabled() { return true; }

    default boolean isAprilFoolsEnabled() { return true; }

    default boolean isMinecraftAnniversaryEnabled() { return true; }

    default boolean isSummerSolsticeEnabled() { return true; }

    default boolean isChristmasEnabled() { return true; }

    default boolean isChristmasAdventMessagesEnabled() { return true; }

    default boolean isChristmasBellEnabled() { return true; }

    default String getChristmasDayCommand() { return ""; }

    default boolean isNewYearEnabled() { return true; }

    default int getNewYearCountdownSeconds() { return 10; }

    default boolean isNewYearFireworksEnabled() { return true; }

    default boolean isNewYearYearReviewEnabled() { return true; }

    default boolean isFestivalPostponeEnabled() { return true; }

    default int getFestivalPostponeMinutes() { return 300; }

    default FestivalPostponeScope getFestivalPostponeScope() { return FestivalPostponeScope.FIRST; }

    default String getUpdateSource() { return "auto"; }

    default int getUpdateCheckIntervalHours() { return 6; }

    default boolean isAnnounceDiscordEnabled() { return true; }
}
