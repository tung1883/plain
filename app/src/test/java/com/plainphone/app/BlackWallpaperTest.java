package com.plainphone.app;

import static org.junit.Assert.*;

import org.junit.Test;

public class BlackWallpaperTest {

    /** The last row Samsung's wallpaper filter touches: every thread but the last takes a rounded-up share. */
    private static int rowsTouched(int height) {
        int threads = 4, share = (height + threads - 1) / threads, end = 0;
        for (int t = 0; t < threads; t++) {
            int start = share * t;
            int rows = t < threads - 1 ? share : height - share * (threads - 1);
            if (rows > 0) end = Math.max(end, start + rows);
        }
        return end;
    }

    @Test
    public void theOldSizeWasWrittenPastItsEnd() {
        assertEquals(3, rowsTouched(2));
    }

    @Test
    public void theNewSizeIsNot() {
        assertEquals(BlackWallpaper.SIZE, rowsTouched(BlackWallpaper.SIZE));
    }
}
