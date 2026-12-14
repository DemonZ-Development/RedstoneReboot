package dev.demonz.redstonereboot.common.seasonal;

import java.time.LocalDate;

public enum SeasonalEventType {
    HALLOWEEN,
    VALENTINES_DAY,
    APRIL_FOOLS,
    MINECRAFT_ANNIVERSARY,
    SUMMER_SOLSTICE,
    CHRISTMAS,
    NEW_YEAR;

    public LocalDate festivalDate(int year) {
        return switch (this) {
            case HALLOWEEN -> LocalDate.of(year, 10, 31);
            case VALENTINES_DAY -> LocalDate.of(year, 2, 14);
            case APRIL_FOOLS -> LocalDate.of(year, 4, 1);
            case MINECRAFT_ANNIVERSARY -> LocalDate.of(year, 5, 17);
            case SUMMER_SOLSTICE -> LocalDate.of(year, 6, 21);
            case CHRISTMAS -> LocalDate.of(year, 12, 25);
            case NEW_YEAR -> LocalDate.of(year, 1, 1);
        };
    }

    public boolean isFestivalDay(LocalDate date) {
        return date != null && date.equals(festivalDate(date.getYear()));
    }

    public String displayName() {
        return switch (this) {
            case HALLOWEEN -> "Halloween";
            case VALENTINES_DAY -> "Valentine's Day";
            case APRIL_FOOLS -> "April Fools' Day";
            case MINECRAFT_ANNIVERSARY -> "Minecraft Anniversary";
            case SUMMER_SOLSTICE -> "Summer Solstice";
            case CHRISTMAS -> "Christmas";
            case NEW_YEAR -> "New Year";
        };
    }

    public String styledGreeting() {
        return switch (this) {
            case HALLOWEEN -> "\u00A76\u00A7lHappy Halloween! \u00A77Stay spooky, stay saved.";
            case VALENTINES_DAY -> "\u00A7d\u00A7lHappy Valentine's Day! \u00A77Share the love, save the world first.";
            case APRIL_FOOLS -> "\u00A7e\u00A7lHappy April Fools' Day! \u00A77No fake restarts here.";
            case MINECRAFT_ANNIVERSARY -> "\u00A7a\u00A7lHappy Minecraft Anniversary! \u00A77Thanks for building with us.";
            case SUMMER_SOLSTICE -> "\u00A76\u00A7lHappy Summer Solstice! \u00A77Long day, smooth restarts.";
            case CHRISTMAS -> "\u00A7a\u00A7lMerry Christmas! \u00A77Hope your worlds stay cozy.";
            case NEW_YEAR -> "\u00A7e\u00A7lHappy New Year! \u00A77Thanks for another great year.";
        };
    }

    public String greeting() {
        return switch (this) {
            case HALLOWEEN -> "Happy Halloween!";
            case VALENTINES_DAY -> "Happy Valentine's Day!";
            case APRIL_FOOLS -> "Happy April Fools' Day!";
            case MINECRAFT_ANNIVERSARY -> "Happy Minecraft Anniversary!";
            case SUMMER_SOLSTICE -> "Happy Summer Solstice!";
            case CHRISTMAS -> "Merry Christmas!";
            case NEW_YEAR -> "Happy New Year!";
        };
    }
}
