package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class SketchCameraTest {

    private final SketchCamera cam = new SketchCamera();

    @Before public void size() { cam.size(640, 1000); }

    @Test public void startsOnTheWholePageCentred() {
        assertTrue(cam.atStart());
        assertEquals(2f, cam.scale(), 1e-4);
        assertEquals(0f, cam.left(), 1e-3);
        assertEquals(60f, cam.top(), 1e-3);
    }

    @Test public void panMovesTheDrawingWithTheFinger() {
        float x = cam.toCanvasX(100), y = cam.toCanvasY(200);
        cam.pan(50, -30);
        assertEquals(x, cam.toCanvasX(150), 1e-3);
        assertEquals(y, cam.toCanvasY(170), 1e-3);
        assertFalse(cam.atStart());
    }

    @Test public void zoomKeepsThePointUnderTheFingers() {
        float x = cam.toCanvasX(500), y = cam.toCanvasY(120);
        cam.zoomAt(500, 120, 2.5f);
        assertEquals(x, cam.toCanvasX(500), 1e-2);
        assertEquals(y, cam.toCanvasY(120), 1e-2);
        cam.zoomAt(500, 120, 1000);
        assertEquals(SketchCamera.MAX, cam.zoom(), 1e-4);
        cam.zoomAt(500, 120, 0.00001f);
        assertEquals(SketchCamera.MIN, cam.zoom(), 1e-4);
    }

    @Test public void frameShowsADrawingThatLeftThePage() {
        float[] b = {-300, -50, 900, 200};
        cam.frame(b);
        assertTrue(cam.toCanvasX(0) <= b[0] && cam.toCanvasX(640) >= b[2]);
        assertTrue(cam.toCanvasY(0) <= b[1] && cam.toCanvasY(1000) >= b[3]);
        cam.frame(new float[]{10, 10, 100, 100});
        assertTrue(cam.atStart());
        cam.pan(5, 5);
        cam.frame(null);
        assertTrue(cam.atStart());
    }
}
