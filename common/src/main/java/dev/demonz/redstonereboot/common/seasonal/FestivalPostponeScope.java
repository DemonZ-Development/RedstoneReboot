package dev.demonz.redstonereboot.common.seasonal;

import java.util.Locale;

public enum FestivalPostponeScope {
    FIRST,
    ALL;

    public boolean isAll() {
        return this == ALL;
    }

    public static FestivalPostponeScope parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return FIRST;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return FIRST;
        }
    }
}
