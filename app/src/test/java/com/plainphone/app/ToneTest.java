package com.plainphone.app;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Test;

public class ToneTest {

    private static final int[] SAMPLES = {0xFF000000, 0xFF0A0A0A, 0xFF1C1C1C, 0xFF2C2C2C, 0xFF555555, 0xFF888888,
            0xFFB5B5B5, 0xFFFFFFFF, 0x24FFFFFF, 0x8C141A30, 0xF21C2238, 0xFF6D5EF5, 0xFFFFB347, 0};

    @After
    public void restore() {
        Skin.activate(Skin.MINIMAL);
    }

    @Test
    public void darkColoursAreLeftAloneInDark() {
        for (Skin skin : new Skin[]{Skin.MINIMAL, Skin.STAGE}) {
            for (int c : SAMPLES) {
                assertEquals(c, Tone.fill(c, skin));
                assertEquals(c, Tone.text(c, skin));
            }
        }
    }

    @Test
    public void lightTurnsGroundsPaleAndWordsDark() {
        assertEquals(0xFFFFFFFF, Tone.fill(0xFF000000, Skin.MINIMAL_LIGHT));
        assertEquals(0xFF111111, Tone.text(0xFFFFFFFF, Skin.MINIMAL_LIGHT));
        assertEquals(0xFF1B2030, Tone.text(0xFFFFFFFF, Skin.STAGE_LIGHT));
    }

    @Test
    public void wordsCanBeReadInLight() {
        int[] words = {0xFFFFFFFF, 0xFFD2D2D2, 0xFFB5B5B5, 0xFF999999, 0xFF888888, 0xFFFFB347, 0xFFFF6B6B,
                0xFFF0D98A, 0xFF4FD8A0, 0xFFC9C2FF, 0xFF6F9BFF};
        for (Skin skin : new Skin[]{Skin.MINIMAL_LIGHT, Skin.STAGE_LIGHT}) {
            for (int c : words) {
                double ratio = Tone.contrast(Tone.text(c, skin), Tone.LIGHT_GROUND);
                assertTrue(Integer.toHexString(c) + " only reaches " + ratio, ratio >= 4.5);
            }
        }
    }

    @Test
    public void colouredFillsKeepTheirColour() {
        for (int c : new int[]{0xFF6D5EF5, 0xFFD83A4A, 0xFF2FCB8E}) assertEquals(c, Tone.fill(c, Skin.STAGE_LIGHT));
    }

    @Test
    public void paleColoursTurnDarkOnlyInDarkStage() {
        Skin.activate(Skin.MINIMAL);
        assertEquals(0xFF1B2030, Tone.pale(0xFF1B2030));
        Skin.activate(Skin.STAGE_LIGHT);
        assertEquals(0xFF1B2030, Tone.pale(0xFF1B2030));
        Skin.activate(Skin.STAGE);
        assertEquals(0xFFFFFFFF, Tone.pale(0xFF1B2030));
    }

    @Test
    public void bothPalettesCanBeRead() {
        for (StagePalette p : new StagePalette[]{StagePalette.LIGHT, StagePalette.DARK}) {
            assertTrue(Tone.contrast(p.ink, p.page) >= 7);
        }
        assertTrue(Tone.contrast(StagePalette.LIGHT.dim, StagePalette.LIGHT.page) >= 4.5);
    }
}
