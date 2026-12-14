package dev.demonz.redstonereboot.common.seasonal;

import java.util.Locale;

public enum FestivalGreetingMode {
    ADMINS,
    ALL,
    NONE;

    public boolean allows(boolean admin) {
        return switch (this) {
            case ADMINS -> admin;
            case ALL -> true;
            case NONE -> false;
        };
    }

    public static FestivalGreetingMode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ADMINS;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return ADMINS;
        }
    }
}
