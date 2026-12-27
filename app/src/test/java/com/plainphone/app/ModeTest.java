package com.plainphone.app;

import static org.junit.Assert.*;

import org.junit.Test;

public class ModeTest {

    @Test
    public void unknownNamesFollowThePhone() {
        assertEquals(Mode.SYSTEM, Mode.parse(null));
        assertEquals(Mode.SYSTEM, Mode.parse("SEPIA"));
        for (Mode m : Mode.values()) assertEquals(m, Mode.parse(m.name()));
    }

    @Test
    public void onlySystemLooksAtThePhone() {
        assertTrue(Mode.SYSTEM.light(false));
        assertFalse(Mode.SYSTEM.light(true));
        assertTrue(Mode.LIGHT.light(true));
        assertFalse(Mode.DARK.light(false));
    }
}
