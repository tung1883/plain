package com.plainphone.app;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** A screen reports what it shows on every state change, so a report that changes nothing must be seen as such. */
public class DevServiceTest {

    private static String[] item(String host, String kind) {
        return new String[]{host, kind};
    }

    @Test
    public void theSameWindowsInNewObjectsAreTheSame() {
        assertTrue(DevService.sameItems(
                Arrays.asList(item("pc", "shell"), item("pc", "screen")),
                Arrays.asList(item("pc", "shell"), item("pc", "screen"))));
    }

    @Test
    public void anyDifferenceCounts() {
        assertFalse(DevService.sameItems(Collections.singletonList(item("pc", "shell")),
                Collections.singletonList(item("pc", "perf"))));
        assertFalse(DevService.sameItems(Collections.singletonList(item("pc", "shell")),
                Collections.singletonList(item("laptop", "shell"))));
        assertFalse(DevService.sameItems(Collections.singletonList(item("pc", "shell")),
                Arrays.asList(item("pc", "shell"), item("pc", "shell"))));
    }
}
