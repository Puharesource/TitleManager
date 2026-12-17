package dev.tarkan.titlemanager.examples;

import dev.tarkan.titlemanager.selection.SelectionEntry;
import dev.tarkan.titlemanager.selection.SelectionStrategy;
import dev.tarkan.titlemanager.selection.SelectionWarning;
import dev.tarkan.titlemanager.selection.TitleManagerSelector;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

public class JavaSelectionTest {
    private record Greeting(String title, String subtitle) {}

    @Test
    public void equalGreetingsRemainDistinctWhenDeliveryIsDelayedOrCancelled() {
        var greeting = new Greeting("Hello", "Come in");
        var entries = List.of(
            new SelectionEntry<>("welcome", greeting, 9.0),
            new SelectionEntry<>("return", greeting)
        );
        var selector = new TitleManagerSelector<Greeting>(SelectionStrategy.WEIGHTED, true, 42L);
        assertNull(selector.select(List.of()));

        var delayed = selector.select(entries);
        assertEquals(greeting, delayed.getValue());
        assertEquals(SelectionWarning.INEFFECTIVE_WEIGHTS, delayed.getWarning());
        assertNull(selector.snapshot().getPreviousId());
        delayed.commit();

        var restored = new TitleManagerSelector<Greeting>(SelectionStrategy.WEIGHTED, true);
        restored.restore(selector.snapshot(), entries);
        var cancelled = restored.select(entries);
        cancelled.discard();
        assertEquals(delayed.getId(), restored.snapshot().getPreviousId());

        var next = restored.select(entries);
        next.commit();
        assertEquals(greeting, next.getValue());
        assertNotEquals(delayed.getId(), next.getId());
        assertEquals(next.getId(), restored.snapshot().getPreviousId());
    }
}
