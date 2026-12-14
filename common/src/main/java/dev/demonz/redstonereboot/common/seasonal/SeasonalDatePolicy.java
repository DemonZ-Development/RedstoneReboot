package dev.demonz.redstonereboot.common.seasonal;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

public final class SeasonalDatePolicy {

    private SeasonalDatePolicy() {
    }

    public static Optional<SeasonalEventType> activeEvent(LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        int month = date.getMonthValue();
        int day = date.getDayOfMonth();
        if ((month == 9 && day == 30) || month == 10) {
            return Optional.of(SeasonalEventType.HALLOWEEN);
        }
        if ((month == 1 && day >= 14) || (month == 2 && day <= 14)) {
            return Optional.of(SeasonalEventType.VALENTINES_DAY);
        }
        if ((month == 3 && day >= 1) || (month == 4 && day == 1)) {
            return Optional.of(SeasonalEventType.APRIL_FOOLS);
        }
        if ((month == 4 && day >= 17) || (month == 5 && day <= 17)) {
            return Optional.of(SeasonalEventType.MINECRAFT_ANNIVERSARY);
        }
        if ((month == 5 && day >= 21) || (month == 6 && day <= 21)) {
            return Optional.of(SeasonalEventType.SUMMER_SOLSTICE);
        }
        if ((month == 11 && day >= 25) || (month == 12 && day <= 26)) {
            return Optional.of(SeasonalEventType.CHRISTMAS);
        }
        if (month == 12 || (month == 1 && day == 1)) {
            return Optional.of(SeasonalEventType.NEW_YEAR);
        }
        return Optional.empty();
    }

    public static Optional<SeasonalEventType> festivalEvent(LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        if (date.getMonthValue() == 12 && date.getDayOfMonth() == 25) {
            return Optional.of(SeasonalEventType.CHRISTMAS);
        }
        if (date.getMonthValue() == 1 && date.getDayOfMonth() == 1) {
            return Optional.of(SeasonalEventType.NEW_YEAR);
        }
        return Optional.empty();
    }

    public static boolean isInSeason(SeasonalEventType event, LocalDate date) {
        if (event == null || date == null) {
            return false;
        }
        int month = date.getMonthValue();
        int day = date.getDayOfMonth();
        return switch (event) {
            case HALLOWEEN -> (month == 9 && day == 30) || month == 10;
            case VALENTINES_DAY -> (month == 1 && day >= 14) || (month == 2 && day <= 14);
            case APRIL_FOOLS -> (month == 3 && day >= 1) || (month == 4 && day == 1);
            case MINECRAFT_ANNIVERSARY -> (month == 4 && day >= 17) || (month == 5 && day <= 17);
            case SUMMER_SOLSTICE -> (month == 5 && day >= 21) || (month == 6 && day <= 21);
            case CHRISTMAS -> (month == 11 && day >= 25) || (month == 12 && day <= 26);
            case NEW_YEAR -> month == 12 || (month == 1 && day == 1);
        };
    }

    public static boolean isChristmasSeason(LocalDate date) {
        return date != null
            && ((date.getMonthValue() == 11 && date.getDayOfMonth() >= 25)
            || (date.getMonthValue() == 12 && date.getDayOfMonth() <= 26));
    }

    public static long daysUntilFestival(SeasonalEventType event, LocalDate date) {
        if (event == null || date == null) {
            return -1;
        }
        LocalDate target = event.festivalDate(date.getYear());
        if (date.isAfter(target)) {
            target = event.festivalDate(date.getYear() + 1);
        }
        return ChronoUnit.DAYS.between(date, target);
    }

    public static long daysUntilHalloween(LocalDate date) {
        return daysUntilFestival(SeasonalEventType.HALLOWEEN, date);
    }

    public static long daysUntilNewYear(LocalDate date) {
        return daysUntilFestival(SeasonalEventType.NEW_YEAR, date);
    }

    public static long daysUntilChristmas(LocalDate date) {
        return daysUntilFestival(SeasonalEventType.CHRISTMAS, date);
    }
}
