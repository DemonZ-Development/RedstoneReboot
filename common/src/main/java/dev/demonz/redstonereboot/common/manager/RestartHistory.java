package dev.demonz.redstonereboot.common.manager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

public class RestartHistory {

    private static final DateTimeFormatter FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withLocale(Locale.ROOT);
    private static final int MAX_MEMORY = 50;

    private final Deque<Entry> memory = new ArrayDeque<>();
    private final Path logFile;
    private final Supplier<ZonedDateTime> nowSupplier;

    public RestartHistory(Path dataFolder) {
        this(dataFolder, "logs/redstonereboot/restarts.log", ZonedDateTime::now);
    }

    public RestartHistory(Path dataFolder, Supplier<ZonedDateTime> nowSupplier) {
        this(dataFolder, "logs/redstonereboot/restarts.log", nowSupplier);
    }

    public RestartHistory(Path dataFolder, String customLogPath, Supplier<ZonedDateTime> nowSupplier) {
        this.logFile = resolveLogFile(dataFolder, customLogPath);
        this.nowSupplier = nowSupplier;
        migrateLegacyLog(dataFolder, this.logFile);
    }

    public Path getLogFile() {
        return logFile;
    }

    private static Path resolveLogFile(Path dataFolder, String customPath) {
        if (customPath == null || customPath.isBlank()) {
            return Path.of("logs", "redstonereboot", "restarts.log");
        }
        String trimmed = customPath.trim();
        if (dataFolder != null && (trimmed.startsWith("{dataFolder}") || trimmed.startsWith("dataFolder"))) {
            String remainder = trimmed.replaceFirst("^\\{?dataFolder\\}?[/\\\\]?", "");
            return remainder.isBlank() ? dataFolder.resolve("restarts.log") : dataFolder.resolve(remainder);
        }
        return Path.of(trimmed);
    }

    private static void migrateLegacyLog(Path dataFolder, Path targetLog) {
        if (targetLog == null) {
            return;
        }
        try {
            Path normalizedTarget = targetLog.toAbsolutePath().normalize();
            if (Files.exists(normalizedTarget)) {
                return;
            }
            if (dataFolder != null) {
                Path legacyLog = dataFolder.resolve("restarts.log");
                if (Files.exists(legacyLog)) {
                    Path normalizedLegacy = legacyLog.toAbsolutePath().normalize();
                    if (!normalizedLegacy.equals(normalizedTarget)) {
                        relocateLog(legacyLog, targetLog);
                        return;
                    }
                }
            }
            Path legacyRootLog = Path.of("logs", "restarts.log");
            if (Files.exists(legacyRootLog)) {
                Path normalizedRoot = legacyRootLog.toAbsolutePath().normalize();
                if (!normalizedRoot.equals(normalizedTarget)) {
                    relocateLog(legacyRootLog, targetLog);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void relocateLog(Path source, Path target) throws IOException {
        Path targetParent = target.toAbsolutePath().getParent();
        if (targetParent != null && !Files.exists(targetParent)) {
            Files.createDirectories(targetParent);
        }
        if (!Files.exists(target)) {
            Files.move(source, target);
        }
    }

    public synchronized void record(String type, String reason, String initiator) {
        ZonedDateTime now = nowSupplier.get();
        Entry entry = new Entry(now, type, reason, initiator);
        memory.addLast(entry);
        while (memory.size() > MAX_MEMORY) {
            memory.removeFirst();
        }
        if (logFile != null) {
            try {
                Path parent = logFile.toAbsolutePath().getParent();
                if (parent != null && !Files.exists(parent)) {
                    Files.createDirectories(parent);
                }
                Files.writeString(logFile, entry.toLogLine() + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized boolean hasFestivalPostponedOn(LocalDate date) {
        if (date == null) {
            return false;
        }
        for (Entry entry : memory) {
            if ("FESTIVAL_POSTPONED".equals(entry.type) && date.equals(entry.time.toLocalDate())) {
                return true;
            }
        }
        if (logFile == null || !Files.exists(logFile)) {
            return false;
        }
        String marker = date.toString() + " | FESTIVAL_POSTPONED |";
        try {
            for (String line : Files.readAllLines(logFile)) {
                if (line.startsWith(marker)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public synchronized String summarizeYear(int year) {
        List<String> lines = readLogLines();
        int executed = 0;
        int emergencies = 0;
        int cancelled = 0;
        Map<String, Integer> reasons = new HashMap<>();
        for (String line : lines) {
            String[] parts = line.split("\\s*\\|\\s*", 4);
            if (parts.length < 3 || !parts[0].startsWith(String.valueOf(year))) {
                continue;
            }
            String type = parts[1].trim();
            String reason = parts[2].startsWith("reason=")
                ? parts[2].substring("reason=".length()).trim()
                : parts[2].trim();
            if ("EXECUTED".equals(type)) {
                executed++;
                reasons.merge(reason, 1, Integer::sum);
            }
            if (reason.contains("Emergency")) {
                emergencies++;
            }
            if ("CANCELLED".equals(type)) {
                cancelled++;
            }
        }
        String mostCommon = reasons.entrySet().stream()
            .max(Comparator.comparingInt(Map.Entry::getValue))
            .map(Map.Entry::getKey)
            .orElse("None");
        return "Year review " + year + ": restarts=" + executed
            + ", emergencies=" + emergencies
            + ", cancelled=" + cancelled
            + ", most common reason=" + mostCommon;
    }

    private List<String> readLogLines() {
        if (logFile != null && Files.exists(logFile)) {
            try {
                return Files.readAllLines(logFile);
            } catch (Exception ignored) {
            }
        }
        List<String> lines = new ArrayList<>();
        for (Entry entry : memory) {
            lines.add(entry.toLogLine());
        }
        return lines;
    }

    public synchronized List<Entry> getRecent(int limit) {
        List<Entry> all = new ArrayList<>(memory);
        if (limit <= 0 || limit >= all.size()) {
            return all;
        }
        return all.subList(all.size() - limit, all.size());
    }

    public static final class Entry {
        private final ZonedDateTime time;
        private final String type;
        private final String reason;
        private final String initiator;

        Entry(ZonedDateTime time, String type, String reason, String initiator) {
            this.time = time;
            this.type = type;
            this.reason = reason;
            this.initiator = initiator;
        }

        public ZonedDateTime getTime() { return time; }

        public String getType() { return type; }

        public String getReason() { return reason; }

        public String getInitiator() { return initiator; }

        public String toLogLine() {
            return FORMAT.format(time) + " | " + type + " | reason=" + reason + " | initiator=" + initiator;
        }

        public String format() {
            return FORMAT.format(time) + "  " + type + "  (" + reason + ", by " + initiator + ")";
        }
    }
}
