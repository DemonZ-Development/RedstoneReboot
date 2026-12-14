package dev.demonz.redstonereboot.common.seasonal;

import dev.demonz.redstonereboot.common.platform.PlatformConfig;
import dev.demonz.redstonereboot.common.scheduler.PlatformTaskScheduler;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

public final class SeasonalEventManager implements AutoCloseable {

    public interface Actions {
        void notifySeasonalAdmins();

        void broadcastMessage(String message);

        void broadcastTitle(String title, String subtitle);

        void broadcastActionBar(String message);

        void celebrateNewYear();

        void executeConsoleCommand(String command);
    }

    private final Supplier<ZonedDateTime> nowSupplier;
    private final PlatformConfig config;
    private final PlatformTaskScheduler scheduler;
    private final Actions actions;
    private final Consumer<String> console;
    private final IntFunction<String> yearReviewSupplier;
    private final ScheduledExecutorService executor;

    private static final List<SeasonalEventType> FIXED_DAY_EVENTS = List.of(
        SeasonalEventType.VALENTINES_DAY,
        SeasonalEventType.APRIL_FOOLS,
        SeasonalEventType.MINECRAFT_ANNIVERSARY,
        SeasonalEventType.SUMMER_SOLSTICE
    );

    private final Set<UUID> greetedHalloweenPlayers = new HashSet<>();
    private final Map<SeasonalEventType, LocalDate> lastFixedEventConsoleDates = new EnumMap<>(SeasonalEventType.class);
    private final Map<SeasonalEventType, Integer> announcedFixedEventYears = new EnumMap<>(SeasonalEventType.class);

    private boolean running;
    private boolean closed;
    private int announcedHalloweenYear = -1;
    private int greetedHalloweenYear = -1;
    private LocalDate lastChristmasAdventDate;
    private int announcedChristmasYear = -1;
    private LocalDate lastNewYearConsoleDate;
    private int celebratedNewYearYear = -1;
    private int newYearCountdownScheduledYear = -1;
    private int newYearCountdownActiveYear = -1;

    private ScheduledFuture<?> periodicTask;
    private ScheduledFuture<?> midnightTask;
    private ScheduledFuture<?> newYearCountdownStartTask;
    private ScheduledFuture<?> newYearCountdownTask;

    public SeasonalEventManager(
        Supplier<ZonedDateTime> nowSupplier,
        PlatformConfig config,
        PlatformTaskScheduler scheduler,
        Actions actions,
        Consumer<String> console,
        IntFunction<String> yearReviewSupplier
    ) {
        this(nowSupplier, config, scheduler, actions, console, yearReviewSupplier,
            Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "RedstoneReboot-Seasonal");
                thread.setDaemon(true);
                return thread;
            }));
    }

    SeasonalEventManager(
        Supplier<ZonedDateTime> nowSupplier,
        PlatformConfig config,
        PlatformTaskScheduler scheduler,
        Actions actions,
        Consumer<String> console,
        IntFunction<String> yearReviewSupplier,
        ScheduledExecutorService executor
    ) {
        this.nowSupplier = Objects.requireNonNull(nowSupplier, "nowSupplier");
        this.config = Objects.requireNonNull(config, "config");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.console = Objects.requireNonNull(console, "console");
        this.yearReviewSupplier = yearReviewSupplier;
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public synchronized void start() {
        if (running || closed) {
            return;
        }
        running = true;
        checkDate(true);
        periodicTask = executor.scheduleWithFixedDelay(() -> checkDate(false), 1, 1, TimeUnit.HOURS);
    }

    public synchronized void greetPlayer(UUID playerId, boolean admin, Consumer<String> sendMessage) {
        if (!running || closed || playerId == null || sendMessage == null || !config.isSeasonalEnabled()) {
            return;
        }
        FestivalGreetingMode mode = config.getSeasonalGreetingMode();
        if (mode == null || !mode.allows(admin)) {
            return;
        }

        ZonedDateTime now = nowSupplier.get();
        if (now == null) {
            return;
        }
        LocalDate date = now.toLocalDate();
        Optional<SeasonalEventType> event = activeEvent(date);
        if (event.isEmpty() || !event.get().isFestivalDay(date)) {
            return;
        }

        if (event.get() == SeasonalEventType.HALLOWEEN) {
            if (greetedHalloweenYear != date.getYear()) {
                greetedHalloweenYear = date.getYear();
                greetedHalloweenPlayers.clear();
            }
            if (greetedHalloweenPlayers.contains(playerId)) {
                return;
            }
            sendMessage.accept(event.get().styledGreeting());
            greetedHalloweenPlayers.add(playerId);
            return;
        }

        sendMessage.accept(event.get().styledGreeting());
    }

    public Optional<SeasonalEventType> getActiveEvent() {
        if (!config.isSeasonalEnabled()) {
            return Optional.empty();
        }
        ZonedDateTime now = nowSupplier.get();
        return now == null ? Optional.empty() : activeEvent(now.toLocalDate());
    }

    public String getStatusLine() {
        Optional<SeasonalEventType> event = getActiveEvent();
        if (event.isEmpty()) {
            return "Seasonal event: none";
        }
        ZonedDateTime now = nowSupplier.get();
        LocalDate date = now == null ? LocalDate.now() : now.toLocalDate();
        if (event.get().isFestivalDay(date)) {
            return "Seasonal event: " + event.get().name() + " (festival day)";
        }
        return "Seasonal event: " + event.get().name();
    }

    public String getCountdownLine() {
        Optional<SeasonalEventType> event = getActiveEvent();
        if (event.isEmpty()) {
            return null;
        }
        ZonedDateTime now = nowSupplier.get();
        LocalDate date = now == null ? LocalDate.now() : now.toLocalDate();
        long days = SeasonalDatePolicy.daysUntilFestival(event.get(), date);
        if (days <= 0) {
            return event.get().displayName() + " is today!";
        }
        return event.get().displayName() + " in " + days + (days == 1 ? " day!" : " days!");
    }

    public boolean isChristmasBellActive() {
        if (!config.isSeasonalEnabled() || !config.isChristmasEnabled() || !config.isChristmasBellEnabled()) {
            return false;
        }
        ZonedDateTime now = nowSupplier.get();
        return now != null && SeasonalDatePolicy.isChristmasSeason(now.toLocalDate());
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        running = false;
        cancel(periodicTask);
        cancel(midnightTask);
        cancel(newYearCountdownStartTask);
        cancel(newYearCountdownTask);
        periodicTask = null;
        midnightTask = null;
        newYearCountdownStartTask = null;
        newYearCountdownTask = null;
        executor.shutdownNow();
        greetedHalloweenPlayers.clear();
    }

    synchronized void checkDate(boolean startup) {
        if (!running || closed) {
            return;
        }
        ZonedDateTime now = nowSupplier.get();
        if (now == null) {
            return;
        }

        if (config.isSeasonalEnabled()) {
            LocalDate date = now.toLocalDate();
            handleHalloween(now, startup);
            handleFixedDayEvents(now);
            handleChristmas(now);
            handleNewYear(now);
        }

        scheduleMidnight(now);
        scheduleNewYearCountdownStart(now);
    }

    private void handleHalloween(ZonedDateTime now, boolean startup) {
        if (!config.isHalloweenEnabled()) {
            return;
        }
        LocalDate date = now.toLocalDate();
        if (!((date.getMonthValue() == 9 && date.getDayOfMonth() == 30) || date.getMonthValue() == 10)) {
            return;
        }
        long days = SeasonalDatePolicy.daysUntilHalloween(date);
        if (days == 0) {
            if (announcedHalloweenYear != date.getYear()) {
                announcedHalloweenYear = date.getYear();
                console.accept(SeasonalEventType.HALLOWEEN.greeting());
                dispatch(actions::notifySeasonalAdmins);
            }
        } else if (startup) {
            console.accept("Halloween in " + days + (days == 1 ? " day!" : " days!"));
        }
    }

    private void handleFixedDayEvents(ZonedDateTime now) {
        LocalDate date = now.toLocalDate();
        for (SeasonalEventType event : FIXED_DAY_EVENTS) {
            if (!isEventEnabled(event) || !SeasonalDatePolicy.isInSeason(event, date)) {
                continue;
            }
            long days = SeasonalDatePolicy.daysUntilFestival(event, date);
            if (days == 0) {
                Integer announcedYear = announcedFixedEventYears.get(event);
                if (announcedYear == null || announcedYear != date.getYear()) {
                    announcedFixedEventYears.put(event, date.getYear());
                    console.accept(event.greeting());
                    dispatch(actions::notifySeasonalAdmins);
                }
            } else if (!date.equals(lastFixedEventConsoleDates.get(event))) {
                lastFixedEventConsoleDates.put(event, date);
                console.accept(event.displayName() + " in " + days + (days == 1 ? " day!" : " days!"));
            }
        }
    }

    private void handleChristmas(ZonedDateTime now) {
        if (!config.isChristmasEnabled()) {
            return;
        }
        LocalDate date = now.toLocalDate();
        long daysUntilChristmas = SeasonalDatePolicy.daysUntilChristmas(date);
        if (daysUntilChristmas < 0 || daysUntilChristmas > 30) {
            return;
        }
        int day = date.getDayOfMonth();
        if (config.isChristmasAdventMessagesEnabled() && daysUntilChristmas >= 1 && !date.equals(lastChristmasAdventDate)) {
            lastChristmasAdventDate = date;
            long days = SeasonalDatePolicy.daysUntilChristmas(date);
            console.accept("Christmas in " + days + (days == 1 ? " day!" : " days!"));
        }
        if (date.getMonthValue() == 12 && day == 25 && announcedChristmasYear != date.getYear()) {
            announcedChristmasYear = date.getYear();
            console.accept(SeasonalEventType.CHRISTMAS.greeting());
            dispatch(actions::notifySeasonalAdmins);
            String command = config.getChristmasDayCommand();
            if (command != null && !command.isBlank()) {
                String executable = command.trim();
                dispatch(() -> actions.executeConsoleCommand(executable));
            }
        }
    }

    private void handleNewYear(ZonedDateTime now) {
        if (!config.isNewYearEnabled()) {
            return;
        }
        LocalDate date = now.toLocalDate();
        if (date.getMonthValue() == 12 && date.getDayOfMonth() >= 1 && date.getDayOfMonth() <= 30
            && !date.equals(lastNewYearConsoleDate)) {
            lastNewYearConsoleDate = date;
            long days = SeasonalDatePolicy.daysUntilNewYear(date);
            console.accept("New Year in " + days + (days == 1 ? " day!" : " days!"));
        }
        if (date.getMonthValue() == 12 && date.getDayOfMonth() == 31) {
            int countdownSeconds = Math.max(0, config.getNewYearCountdownSeconds());
            long secondsToMidnight = secondsUntilNewYear(now);
            if (countdownSeconds > 0 && secondsToMidnight > 0 && secondsToMidnight <= countdownSeconds) {
                startNewYearCountdown(now, (int) secondsToMidnight);
            }
            return;
        }
        if (date.getMonthValue() == 1 && date.getDayOfMonth() == 1 && celebratedNewYearYear != date.getYear()) {
            celebratedNewYearYear = date.getYear();
            console.accept(SeasonalEventType.NEW_YEAR.greeting());
            dispatch(() -> actions.broadcastMessage("\u00A7a\u00A7lHappy New Year!"));
            dispatch(() -> actions.broadcastTitle("\u00A7a\u00A7lHappy New Year!", "\u00A7eA new year on the server"));
            dispatch(() -> actions.broadcastActionBar("\u00A7a\u00A7lHappy New Year!"));
            if (config.isNewYearFireworksEnabled()) {
                dispatch(actions::celebrateNewYear);
            }
            dispatch(actions::notifySeasonalAdmins);
            if (config.isNewYearYearReviewEnabled() && yearReviewSupplier != null) {
                String review = yearReviewSupplier.apply(date.getYear() - 1);
                if (review != null && !review.isBlank()) {
                    console.accept(review);
                }
            }
        }
    }

    private void startNewYearCountdown(ZonedDateTime now, int remainingSeconds) {
        int year = now.getYear();
        if (newYearCountdownActiveYear == year) {
            return;
        }
        newYearCountdownActiveYear = year;
        announceNewYearCountdown(remainingSeconds);
        newYearCountdownTask = executor.scheduleWithFixedDelay(
            () -> tickNewYearCountdown(year), 1, 1, TimeUnit.SECONDS);
    }

    private synchronized void tickNewYearCountdown(int year) {
        if (!running || closed || newYearCountdownActiveYear != year) {
            return;
        }
        ZonedDateTime now = nowSupplier.get();
        if (now == null || now.getMonthValue() != 12 || now.getDayOfMonth() != 31) {
            newYearCountdownActiveYear = -1;
            if (newYearCountdownTask != null) {
                newYearCountdownTask.cancel(false);
                newYearCountdownTask = null;
            }
            return;
        }
        long remaining = secondsUntilNewYear(now);
        if (remaining <= 0) {
            return;
        }
        announceNewYearCountdown((int) remaining);
    }

    private void announceNewYearCountdown(int remainingSeconds) {
        String value = String.valueOf(remainingSeconds);
        dispatch(() -> actions.broadcastTitle("\u00A7a\u00A7lHappy New Year!", "\u00A7e" + value));
        dispatch(() -> actions.broadcastActionBar("\u00A7a\u00A7lHappy New Year in " + value + "..."));
    }

    private void scheduleNewYearCountdownStart(ZonedDateTime now) {
        if (!config.isSeasonalEnabled() || !config.isNewYearEnabled()) {
            return;
        }
        int countdownSeconds = Math.max(0, config.getNewYearCountdownSeconds());
        if (countdownSeconds <= 0) {
            return;
        }
        ZonedDateTime start = newYearCountdownStart(now, countdownSeconds);
        if (!start.isAfter(now) || newYearCountdownScheduledYear == start.getYear()) {
            return;
        }
        newYearCountdownScheduledYear = start.getYear();
        cancel(newYearCountdownStartTask);
        long delay = Math.max(1, Duration.between(now, start).toMillis());
        newYearCountdownStartTask = executor.schedule(() -> checkDate(false), delay, TimeUnit.MILLISECONDS);
    }

    private ZonedDateTime newYearCountdownStart(ZonedDateTime now, int countdownSeconds) {
        int year = now.getYear();
        ZonedDateTime start = LocalDate.of(year, 12, 31).atTime(0, 0).plusDays(1).atZone(now.getZone()).minusSeconds(countdownSeconds);
        if (!start.isAfter(now)) {
            start = LocalDate.of(year + 1, 12, 31).atTime(0, 0).plusDays(1).atZone(now.getZone()).minusSeconds(countdownSeconds);
        }
        return start;
    }

    private long secondsUntilNewYear(ZonedDateTime now) {
        ZonedDateTime midnight = LocalDate.of(now.getYear(), 12, 31).atTime(0, 0).plusDays(1).atZone(now.getZone());
        if (!midnight.isAfter(now)) {
            midnight = LocalDate.of(now.getYear() + 1, 12, 31).atTime(0, 0).plusDays(1).atZone(now.getZone());
        }
        return Duration.between(now, midnight).getSeconds();
    }

    private void scheduleMidnight(ZonedDateTime now) {
        cancel(midnightTask);
        ZonedDateTime midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.getZone());
        long delay = Math.max(1, Duration.between(now, midnight).toMillis());
        midnightTask = executor.schedule(() -> checkDate(false), delay, TimeUnit.MILLISECONDS);
    }

    private Optional<SeasonalEventType> activeEvent(LocalDate date) {
        return SeasonalDatePolicy.activeEvent(date).filter(this::isEventEnabled);
    }

    private boolean isEventEnabled(SeasonalEventType event) {
        return switch (event) {
            case HALLOWEEN -> config.isHalloweenEnabled();
            case VALENTINES_DAY -> config.isValentinesDayEnabled();
            case APRIL_FOOLS -> config.isAprilFoolsEnabled();
            case MINECRAFT_ANNIVERSARY -> config.isMinecraftAnniversaryEnabled();
            case SUMMER_SOLSTICE -> config.isSummerSolsticeEnabled();
            case CHRISTMAS -> config.isChristmasEnabled();
            case NEW_YEAR -> config.isNewYearEnabled();
        };
    }

    private void dispatch(Runnable task) {
        try {
            scheduler.runLater(task, 1L);
        } catch (Exception ignored) {
        }
    }

    private void cancel(ScheduledFuture<?> task) {
        if (task != null) {
            try {
                task.cancel(false);
            } catch (Exception ignored) {
            }
        }
    }
}
