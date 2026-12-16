package dev.tarkan.titlemanager.examples;

import dev.tarkan.titlemanager.time.TitleManagerDuration;

import java.util.function.Consumer;

final class JavaDurationExample {
    static void sendTo(Consumer<TitleManagerDuration> consumer) {
        var delay = TitleManagerDuration.ticks(20);
        var interval = TitleManagerDuration.seconds(30);
        var event = TitleManagerDuration.hours(1).plus(TitleManagerDuration.minutes(30));
        var parsed = TitleManagerDuration.parse("1h30m");

        consumer.accept(delay);
        consumer.accept(interval);
        consumer.accept(event);
        consumer.accept(parsed);
    }
}
