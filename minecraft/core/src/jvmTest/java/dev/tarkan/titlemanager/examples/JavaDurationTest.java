package dev.tarkan.titlemanager.examples;

import dev.tarkan.titlemanager.time.JavaDurations;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.junit.Test;

import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class JavaDurationTest {
    @Test
    public void elapsedDurationsRoundTripAcrossTheWholeMillisecondRange() {
        for (long millis : new long[]{0, 1_250, Long.MAX_VALUE}) {
            var elapsed = TitleManagerDuration.milliseconds(millis);
            var duration = Duration.ofMillis(millis);
            assertEquals(elapsed, JavaDurations.toTitleManagerDuration(duration));
            assertEquals(duration, JavaDurations.toJavaDuration(elapsed));
        }

        var delay = TitleManagerDuration.ticks(20);
        assertEquals(Duration.ofSeconds(2), JavaDurations.toJavaDuration(delay.toElapsed(100)));
        assertThrows(IllegalArgumentException.class, () -> JavaDurations.toJavaDuration(TitleManagerDuration.ticks(0)));
        assertThrows(IllegalArgumentException.class, () -> JavaDurations.toTitleManagerDuration(Duration.ofMillis(-1)));
        assertThrows(IllegalArgumentException.class, () -> JavaDurations.toTitleManagerDuration(Duration.ofNanos(1_000_001)));
        var tooLong = Duration.ofMillis(Long.MAX_VALUE).plusMillis(1);
        assertThrows(IllegalArgumentException.class, () -> JavaDurations.toTitleManagerDuration(tooLong));
    }

    @Test
    public void constructionAndParsingRejectOverflowAndMixedClocks() {
        assertThrows(IllegalArgumentException.class, () -> TitleManagerDuration.weeks(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> TitleManagerDuration.parse("9223372036854775808ms"));
        assertThrows(IllegalArgumentException.class, () -> TitleManagerDuration.days(1).plus(TitleManagerDuration.ticks(1)));
        assertThrows(IllegalArgumentException.class, () -> TitleManagerDuration.parse("1d1t"));
    }
}
