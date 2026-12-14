package dev.demonz.redstonereboot.common.manager;

import dev.demonz.redstonereboot.common.backend.BackendConfig;
import dev.demonz.redstonereboot.common.backend.BackendRegistry;
import dev.demonz.redstonereboot.common.backend.BackendResult;
import dev.demonz.redstonereboot.common.backend.BaseBackend;
import dev.demonz.redstonereboot.common.platform.ServerPlatform;
import dev.demonz.redstonereboot.common.platform.SimplePlatformConfig;
import dev.demonz.redstonereboot.common.scheduler.PlatformTaskScheduler;
import dev.demonz.redstonereboot.common.scheduler.ScheduledTaskHandle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestartManagerFestivalTest {

    @TempDir
    Path tempDir;

    private Logger logger;
    private SimplePlatformConfig config;
    private CapturingPlatform platform;
    private BackendRegistry backendRegistry;

    @BeforeEach
    void setUp() {
        logger = Logger.getLogger("RestartManagerFestivalTest");
        config = new SimplePlatformConfig();
        config.setScheduledRestartsEnabled(false);
        config.setTimezone("UTC");
        platform = new CapturingPlatform();
        backendRegistry = new BackendRegistry(logger, new BackendConfig(tempDir, logger), tempDir) {
            @Override
            public dev.demonz.redstonereboot.common.backend.RestartBackend getActiveBackend() {
                return new AcceptedBackend(logger);
            }
        };
        backendRegistry.initialize();
    }

    @Test
    void scheduledRestartOnChristmasIsPostponedByFiveHours() {
        TickableScheduler scheduler = new TickableScheduler();
        RestartManager manager = manager(scheduler, "2026-12-25T12:00:00Z[UTC]");

        manager.scheduleRestart(1, RestartReason.SCHEDULED, "Scheduled System");
        scheduler.tickRepeating();

        assertFalse(platform.shutdownCalled.get());
        assertEquals(17999, manager.getSecondsUntilRestart());
        assertEquals(RestartReason.SCHEDULED, manager.getCurrentRestartReason());
        assertTrue(platform.messages.stream().anyMatch(message -> message.contains("Merry Christmas!")));
        assertTrue(manager.getHistory().hasFestivalPostponedOn(java.time.LocalDate.of(2026, 12, 25)));
    }

    @Test
    void scheduledRestartOnNewYearIsPostponedByFiveHours() {
        TickableScheduler scheduler = new TickableScheduler();
        RestartManager manager = manager(scheduler, "2027-01-01T12:00:00Z[UTC]");

        manager.scheduleRestart(1, RestartReason.SCHEDULED, "Scheduled System");
        scheduler.tickRepeating();

        assertFalse(platform.shutdownCalled.get());
        assertEquals(17999, manager.getSecondsUntilRestart());
        assertTrue(platform.messages.stream().anyMatch(message -> message.contains("Happy New Year!")));
    }

    @Test
    void manualAndEmergencyRestartsBypassFestivalPostpone() {
        TickableScheduler manualScheduler = new TickableScheduler();
        RestartManager manualManager = manager(manualScheduler, "2026-12-25T12:00:00Z[UTC]");
        manualManager.scheduleRestart(1, RestartReason.MANUAL, "Admin");
        manualScheduler.tickRepeating();
        assertTrue(platform.shutdownCalled.get());

        platform.shutdownCalled.set(false);
        TickableScheduler emergencyScheduler = new TickableScheduler();
        RestartManager emergencyManager = manager(emergencyScheduler, "2027-01-01T12:00:00Z[UTC]");
        emergencyManager.scheduleRestart(1, RestartReason.EMERGENCY_TPS, "Emergency");
        emergencyScheduler.tickRepeating();
        assertTrue(platform.shutdownCalled.get());
    }

    @Test
    void secondScheduledRestartExecutesAfterFestivalPostpone() {
        TickableScheduler scheduler = new TickableScheduler();
        ZonedDateTime now = ZonedDateTime.parse("2026-12-25T12:00:00Z[UTC]");
        RestartManager manager = new RestartManager(
            logger, platform, scheduler, config, backendRegistry, () -> now);

        manager.scheduleRestart(1, RestartReason.SCHEDULED, "Scheduled System");
        scheduler.tickRepeating();
        assertFalse(platform.shutdownCalled.get());

        assertTrue(manager.cancelRestart());
        manager.scheduleRestart(1, RestartReason.SCHEDULED, "Scheduled System");
        scheduler.tickRepeating();
        assertTrue(platform.shutdownCalled.get());
    }

    private RestartManager manager(TickableScheduler scheduler, String instant) {
        ZonedDateTime now = ZonedDateTime.parse(instant);
        return new RestartManager(logger, platform, scheduler, config, backendRegistry, () -> now);
    }

    private static final class TickableScheduler implements PlatformTaskScheduler {
        private Runnable repeatingTask;

        @Override
        public ScheduledTaskHandle runRepeating(Runnable task, long initialDelayTicks, long periodTicks) {
            repeatingTask = task;
            task.run();
            return () -> repeatingTask = null;
        }

        @Override
        public ScheduledTaskHandle runRepeatingAsync(Runnable task, long initialDelayTicks, long periodTicks) {
            return runRepeating(task, initialDelayTicks, periodTicks);
        }

        @Override
        public ScheduledTaskHandle runLater(Runnable task, long delayTicks) {
            task.run();
            return () -> { };
        }

        @Override
        public ScheduledTaskHandle runLaterAsync(Runnable task, long delayTicks) {
            task.run();
            return () -> { };
        }

        @Override
        public boolean isFolia() {
            return false;
        }

        void tickRepeating() {
            if (repeatingTask != null) {
                repeatingTask.run();
            }
        }
    }

    private static final class CapturingPlatform implements ServerPlatform {
        final AtomicBoolean shutdownCalled = new AtomicBoolean(false);
        final List<String> messages = new ArrayList<>();

        @Override public void broadcastMessage(String message) { messages.add(message); }
        @Override public void broadcastTitle(String title, String subtitle) { messages.add(title); }
        @Override public void broadcastActionBar(String message) { messages.add(message); }
        @Override public void executeConsole(String command) { }
        @Override public double getTPS() { return 20.0; }
        @Override public void shutdownServer(String reason) { shutdownCalled.set(true); }
    }

    private static final class AcceptedBackend extends BaseBackend {
        AcceptedBackend(Logger logger) {
            super(logger, "Accepted");
        }

        @Override public BackendResult execute() { return BackendResult.ACCEPTED; }
        @Override public BackendState getState() { return BackendState.FULL; }
        @Override public boolean isControllerOwned() { return false; }
    }
}
