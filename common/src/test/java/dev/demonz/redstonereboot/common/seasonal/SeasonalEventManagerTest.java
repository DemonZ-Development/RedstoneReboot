package dev.demonz.redstonereboot.common.seasonal;

import dev.demonz.redstonereboot.common.platform.SimplePlatformConfig;
import dev.demonz.redstonereboot.common.scheduler.PlatformTaskScheduler;
import dev.demonz.redstonereboot.common.scheduler.ScheduledTaskHandle;
import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeasonalEventManagerTest {

    @Test
    void halloweenCountdownAndAdminGreetingRunInTheSeasonalWindow() {
        try (Fixture fixture = new Fixture(ZonedDateTime.parse("2026-10-01T12:00:00Z[UTC]"))) {
            fixture.start();
            assertEquals(List.of("Halloween in 30 days!"), fixture.console);

            UUID admin = UUID.randomUUID();
            List<String> messages = new ArrayList<>();
            fixture.manager.greetPlayer(admin, true, messages::add);
            assertTrue(messages.isEmpty());

            fixture.now.set(ZonedDateTime.parse("2026-10-31T12:00:00Z[UTC]"));
            fixture.scheduler.periodic.run();
            fixture.manager.greetPlayer(admin, true, messages::add);
            fixture.manager.greetPlayer(admin, true, messages::add);
            fixture.manager.greetPlayer(UUID.randomUUID(), false, messages::add);

            assertEquals(List.of("Halloween in 30 days!", "Happy Halloween!"), fixture.console);
            assertEquals(List.of("\u00A76\u00A7lHappy Halloween! \u00A77Stay spooky, stay saved."), messages);
            assertEquals(1, fixture.actions.notifications);
        }
    }

    @Test
    void identicalInstantUsesEachServersLocalCalendar() {
        try (Fixture india = new Fixture(ZonedDateTime.parse("2026-10-30T20:00:00Z[Asia/Kolkata]"));
             Fixture california = new Fixture(ZonedDateTime.parse("2026-10-30T20:00:00Z[America/Los_Angeles]"))) {
            india.start();
            california.start();
            assertEquals(List.of("Happy Halloween!"), india.console);
            assertEquals(List.of("Halloween in 1 day!"), california.console);
        }
    }

    @Test
    void christmasAdventRunsDailyAndFestivalGreetingRepeatsForAdmins() {
        try (Fixture fixture = new Fixture(ZonedDateTime.parse("2026-12-01T12:00:00Z[UTC]"))) {
            fixture.start();
            fixture.now.set(ZonedDateTime.parse("2026-12-02T12:00:00Z[UTC]"));
            fixture.scheduler.periodic.run();
            fixture.scheduler.periodic.run();
            assertEquals(List.of(
                "Christmas in 24 days!",
                "New Year in 31 days!",
                "Christmas in 23 days!",
                "New Year in 30 days!"
            ), fixture.console);

            fixture.now.set(ZonedDateTime.parse("2026-12-25T12:00:00Z[UTC]"));
            fixture.scheduler.periodic.run();
            List<String> adminMessages = new ArrayList<>();
            List<String> playerMessages = new ArrayList<>();
            fixture.manager.greetPlayer(UUID.randomUUID(), true, adminMessages::add);
            fixture.manager.greetPlayer(UUID.randomUUID(), true, adminMessages::add);
            fixture.manager.greetPlayer(UUID.randomUUID(), false, playerMessages::add);
            assertEquals(List.of(
                "\u00A7a\u00A7lMerry Christmas! \u00A77Hope your worlds stay cozy.",
                "\u00A7a\u00A7lMerry Christmas! \u00A77Hope your worlds stay cozy."
            ), adminMessages);
            assertTrue(playerMessages.isEmpty());

            fixture.config.setSeasonalGreetingMode(FestivalGreetingMode.ALL);
            fixture.manager.greetPlayer(UUID.randomUUID(), false, playerMessages::add);
            assertEquals(List.of("\u00A7a\u00A7lMerry Christmas! \u00A77Hope your worlds stay cozy."), playerMessages);
        }
    }

    @Test
    void modulesWakeAboutAMonthBeforeTheirFestivals() {
        try (Fixture halloween = new Fixture(ZonedDateTime.parse("2026-09-30T12:00:00Z[UTC]"))) {
            halloween.start();
            assertEquals(List.of("Halloween in 31 days!"), halloween.console);
        }
        try (Fixture christmas = new Fixture(ZonedDateTime.parse("2026-11-25T12:00:00Z[UTC]"))) {
            christmas.start();
            assertEquals(List.of("Christmas in 30 days!"), christmas.console);
        }
        try (Fixture december = new Fixture(ZonedDateTime.parse("2026-12-01T12:00:00Z[UTC]"))) {
            december.start();
            assertEquals(List.of("Christmas in 24 days!", "New Year in 31 days!"), december.console);
            assertTrue(december.manager.getStatusLine().contains("CHRISTMAS"));
            assertEquals("Christmas in 24 days!", december.manager.getCountdownLine());
        }
        try (Fixture newYear = new Fixture(ZonedDateTime.parse("2026-12-27T12:00:00Z[UTC]"))) {
            newYear.start();
            assertEquals(List.of("New Year in 5 days!"), newYear.console);
            assertTrue(newYear.manager.getStatusLine().contains("NEW_YEAR"));
        }
        try (Fixture valentines = new Fixture(ZonedDateTime.parse("2027-01-14T12:00:00Z[UTC]"))) {
            valentines.start();
            assertEquals(List.of("Valentine's Day in 31 days!"), valentines.console);
        }
        try (Fixture aprilFools = new Fixture(ZonedDateTime.parse("2027-03-01T12:00:00Z[UTC]"))) {
            aprilFools.start();
            assertEquals(List.of("April Fools' Day in 31 days!"), aprilFools.console);
        }
        try (Fixture anniversary = new Fixture(ZonedDateTime.parse("2027-04-17T12:00:00Z[UTC]"))) {
            anniversary.start();
            assertEquals(List.of("Minecraft Anniversary in 30 days!"), anniversary.console);
        }
        try (Fixture solstice = new Fixture(ZonedDateTime.parse("2027-05-21T12:00:00Z[UTC]"))) {
            solstice.start();
            assertEquals(List.of("Summer Solstice in 31 days!"), solstice.console);
        }
    }

    @Test
    void fixedFestivalsGreetAdminsOnTheDay() {
        try (Fixture fixture = new Fixture(ZonedDateTime.parse("2027-02-14T12:00:00Z[UTC]"))) {
            fixture.start();
            List<String> adminMessages = new ArrayList<>();
            List<String> playerMessages = new ArrayList<>();
            fixture.manager.greetPlayer(UUID.randomUUID(), true, adminMessages::add);
            fixture.manager.greetPlayer(UUID.randomUUID(), true, adminMessages::add);
            fixture.manager.greetPlayer(UUID.randomUUID(), false, playerMessages::add);
            assertEquals(List.of("Happy Valentine's Day!"), fixture.console);
            assertEquals(List.of(
                "\u00A7d\u00A7lHappy Valentine's Day! \u00A77Share the love, save the world first.",
                "\u00A7d\u00A7lHappy Valentine's Day! \u00A77Share the love, save the world first."
            ), adminMessages);
            assertTrue(playerMessages.isEmpty());
        }
    }

    @Test
    void newYearCountdownCelebratesAtMidnight() {
        try (Fixture fixture = new Fixture(ZonedDateTime.parse("2026-12-31T23:59:55Z[UTC]"))) {
            fixture.start();
            assertEquals(List.of("\u00A7a\u00A7lHappy New Year!"), fixture.actions.titles);

            fixture.now.set(ZonedDateTime.parse("2027-01-01T00:00:00Z[UTC]"));
            fixture.scheduler.lastScheduled().run();

            assertTrue(fixture.console.contains("Happy New Year!"));
            assertEquals(1, fixture.actions.celebrations);
        }
    }

    @Test
    void disabledSeasonalEventsDoNotGreetOrAnnounce() {
        try (Fixture fixture = new Fixture(ZonedDateTime.parse("2026-12-25T12:00:00Z[UTC]"))) {
            fixture.config.setSeasonalEnabled(false);
            fixture.start();
            List<String> messages = new ArrayList<>();
            fixture.manager.greetPlayer(UUID.randomUUID(), true, messages::add);
            assertTrue(fixture.console.isEmpty());
            assertTrue(messages.isEmpty());
        }
    }

    private static final class Fixture implements AutoCloseable {
        final AtomicReference<ZonedDateTime> now;
        final SimplePlatformConfig config = new SimplePlatformConfig();
        final RecordingExecutor scheduler = new RecordingExecutor();
        final RecordingActions actions = new RecordingActions();
        final List<String> console = new ArrayList<>();
        final SeasonalEventManager manager;

        Fixture(ZonedDateTime now) {
            this.now = new AtomicReference<>(now);
            this.manager = new SeasonalEventManager(
                this.now::get,
                config,
                new ImmediateScheduler(),
                actions,
                console::add,
                year -> "Year review " + year,
                scheduler
            );
        }

        void start() {
            manager.start();
        }

        @Override
        public void close() {
            manager.close();
        }
    }

    private static final class RecordingActions implements SeasonalEventManager.Actions {
        int notifications;
        int celebrations;
        final List<String> titles = new ArrayList<>();

        @Override public void notifySeasonalAdmins() { notifications++; }
        @Override public void broadcastMessage(String message) { }
        @Override public void broadcastTitle(String title, String subtitle) { titles.add(title); }
        @Override public void broadcastActionBar(String message) { }
        @Override public void celebrateNewYear() { celebrations++; }
        @Override public void executeConsoleCommand(String command) { }
    }

    private static final class ImmediateScheduler implements PlatformTaskScheduler {
        @Override public ScheduledTaskHandle runRepeating(Runnable task, long initialDelayTicks, long periodTicks) {
            return () -> { };
        }
        @Override public ScheduledTaskHandle runRepeatingAsync(Runnable task, long initialDelayTicks, long periodTicks) {
            return () -> { };
        }
        @Override public ScheduledTaskHandle runLater(Runnable task, long delayTicks) {
            task.run();
            return () -> { };
        }
        @Override public ScheduledTaskHandle runLaterAsync(Runnable task, long delayTicks) {
            task.run();
            return () -> { };
        }
        @Override public boolean isFolia() { return false; }
    }

    private static final class RecordingExecutor extends ScheduledThreadPoolExecutor {
        Runnable periodic;
        final List<Runnable> scheduled = new ArrayList<>();

        RecordingExecutor() {
            super(1);
        }

        @Override
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, long initialDelay, long delay, TimeUnit unit) {
            periodic = task;
            return super.scheduleWithFixedDelay(task, 365, 365, TimeUnit.DAYS);
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit) {
            scheduled.add(task);
            return super.schedule(task, 365, TimeUnit.DAYS);
        }

        Runnable lastScheduled() {
            return scheduled.get(scheduled.size() - 1);
        }
    }
}
