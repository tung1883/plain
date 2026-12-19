package com.plainphone.app;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Finding picked names again, and checking one chosen element. */
public class AutoPickTest {

    private static AutoMatcher.Seen seen(String desc, boolean presses, int top, int bottom) {
        AutoMatcher.Seen s = new AutoMatcher.Seen();
        s.desc = desc;
        s.presses = presses;
        s.right = 700;
        s.top = top;
        s.bottom = bottom;
        s.y = (top + bottom) / 2;
        return s;
    }

    private static AutoScript.Target named() {
        AutoScript.Target t = new AutoScript.Target();
        t.desc = "{name}";
        return t;
    }

    private static final Map<String, String> AN = Collections.singletonMap("name", "An");

    @Test
    public void aPickedNameFindsTheRowDescribedWithMore() {
        List<AutoMatcher.Seen> screen = new ArrayList<>();
        screen.add(seen("Anh, hello, 2 PM", true, 0, 100));
        screen.add(seen("An, see you, 1 PM", true, 100, 200));
        assertEquals(1, AutoMatcher.find(named(), AN, screen, false).index);
    }

    @Test
    public void wordsInsideTheRowDoNotMakeItAmbiguous() {
        List<AutoMatcher.Seen> screen = new ArrayList<>();
        screen.add(seen("An, see you", true, 0, 100));
        screen.add(seen("An", false, 10, 40));
        assertEquals(0, AutoMatcher.find(named(), AN, screen, false).index);
    }

    @Test
    public void twoRowsWithTheNameAreNotGuessedBetween() {
        List<AutoMatcher.Seen> screen = new ArrayList<>();
        screen.add(seen("An, one", true, 0, 100));
        screen.add(seen("An, two", true, 100, 200));
        assertTrue(AutoMatcher.find(named(), AN, screen, false).unsure);
    }

    @Test
    public void aCheckLooksOnlyAtTheChosenPlace() {
        List<AutoMatcher.Seen> screen = new ArrayList<>();
        screen.add(seen("Binh, Active now", true, 0, 100));
        screen.add(seen("An, a message", true, 300, 400));
        AutoScript.Target header = new AutoScript.Target();
        header.x = 100;
        header.y = 50;
        AutoMatcher.Seen there = AutoMatcher.at(header, screen);
        assertEquals("Binh", AutoMatcher.title(there.desc));
        header.y = 250;
        assertNull(AutoMatcher.at(header, screen));
    }

    @Test
    public void makingAnInputTakesTheNameOutOfALongDescription() {
        AutoScript script = new AutoScript("1", "x");
        AutoScript.Step tap = new AutoScript.Step(AutoScript.Kind.TAP, "app");
        tap.target.desc = "An, Active now";
        script.steps.add(tap);
        assertEquals(1, script.makeInput("An", "name"));
        assertEquals("{name}", tap.target.desc);
    }
}
