package me.ichiban.servergoals.util;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Durations {

    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([smhdw])", Pattern.CASE_INSENSITIVE);

    private Durations() {
    }

    // null if its not a time, just a number means minutes
    public static Duration parse(String text) {
        if (text == null || text.isBlank()) return null;
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.matches("\\d+")) return Duration.ofMinutes(Long.parseLong(s));
        Matcher m = PART.matcher(s);
        Duration total = Duration.ZERO;
        int end = 0;
        while (m.find()) {
            if (!s.substring(end, m.start()).isBlank()) return null;
            long n = Long.parseLong(m.group(1));
            total = total.plus(switch (m.group(2)) {
                case "s" -> Duration.ofSeconds(n);
                case "m" -> Duration.ofMinutes(n);
                case "h" -> Duration.ofHours(n);
                case "d" -> Duration.ofDays(n);
                default -> Duration.ofDays(n * 7);
            });
            end = m.end();
        }
        return end == s.length() && !total.isZero() ? total : null;
    }

    public static String format(Duration duration) {
        long s = Math.max(0, duration.toSeconds());
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, sec = s % 60;
        if (d > 0) return h > 0 ? d + "d " + h + "h" : d + "d";
        if (h > 0) return m > 0 ? h + "h " + m + "m" : h + "h";
        if (m > 0) return sec > 0 && m < 10 ? m + "m " + sec + "s" : m + "m";
        return sec + "s";
    }
}
