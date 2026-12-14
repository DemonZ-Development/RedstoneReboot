package dev.demonz.redstonereboot.bukkit.listeners;

import dev.demonz.redstonereboot.bukkit.RedstoneRebootPlugin;
import dev.demonz.redstonereboot.common.RedstoneRebootCore;
import dev.demonz.redstonereboot.common.manager.RestartManager;
import dev.demonz.redstonereboot.common.manager.RestartReason;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class ServerEventListener implements Listener {

    private final RedstoneRebootPlugin plugin;

    public ServerEventListener(RedstoneRebootPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.greetSeasonalPlayer(event.getPlayer());
        if (plugin.getPermissionManager() == null || !plugin.getPermissionManager().hasAdminPermission(event.getPlayer())) {
            return;
        }

        RestartManager restartManager = plugin.getRestartManager();
        if (restartManager != null) {
            if (restartManager.isRestartInProgress()) {
                event.getPlayer().sendMessage(plugin.getConfigManager().getPrefix()
                    + " §eRestart in progress - §c"
                    + (restartManager.getCurrentRestartReason() != null ? restartManager.getCurrentRestartReason().getDisplayName() : "Unknown"));
            } else {
                ZonedDateTime nextRestart = restartManager.getNextScheduledRestart();
                if (nextRestart != null) {
                    event.getPlayer().sendMessage(plugin.getConfigManager().getPrefix()
                        + " §aNext restart: §e"
                        + nextRestart.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withLocale(Locale.ROOT))
                        + " " + plugin.getConfigManager().getTimezone());
                }
            }
        }

        RedstoneRebootCore core = plugin.getCore();
        if (core != null && core.getUpdateChecker() != null && core.getUpdateChecker().hasUpdate()) {
            String source = core.getUpdateChecker().getLatestSource();
            event.getPlayer().sendMessage(plugin.getConfigManager().getPrefix()
                + " §aA new update for RedstoneReboot is available"
                + (source == null || source.isBlank() ? "" : " on " + source)
                + "! Latest: v" + core.getUpdateChecker().getLatestVersion());
        }
    }
}
