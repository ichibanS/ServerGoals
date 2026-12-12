package me.ichiban.servergoals.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DurationsTest {

    @Test
    void parsesWhatServerOwnersType() {
        assertEquals(Duration.ofSeconds(30), Durations.parse("30s"));
        assertEquals(Duration.ofMinutes(15), Durations.parse("15m"));
        assertEquals(Duration.ofHours(2), Durations.parse("2h"));
        assertEquals(Duration.ofDays(3), Durations.parse("3d"));
        assertEquals(Duration.ofDays(14), Durations.parse("2w"));
        assertEquals(Duration.ofHours(36), Durations.parse("1d12h"));
        assertEquals(Duration.ofMinutes(90), Durations.parse("1h 30m"));
        assertEquals(Duration.ofMinutes(45), Durations.parse("45"), "a bare number means minutes");
        assertEquals(Duration.ofHours(2), Durations.parse("2H"));
    }

    @Test
    void rejectsNonsense() {
        assertNull(Durations.parse(""));
        assertNull(Durations.parse("soon"));
        assertNull(Durations.parse("3x"));
        assertNull(Durations.parse("2h banana"));
        assertNull(Durations.parse("0m"));
    }

    @Test
    void formatsShortAndReadable() {
        assertEquals("2d 4h", Durations.format(Duration.ofHours(52)));
        assertEquals("3d", Durations.format(Duration.ofDays(3)));
        assertEquals("3h 12m", Durations.format(Duration.ofMinutes(192)));
        assertEquals("4m 10s", Durations.format(Duration.ofSeconds(250)));
        assertEquals("25m", Durations.format(Duration.ofSeconds(25 * 60 + 9)));
        assertEquals("9s", Durations.format(Duration.ofSeconds(9)));
        assertEquals("0s", Durations.format(Duration.ofSeconds(-5)));
    }
}
