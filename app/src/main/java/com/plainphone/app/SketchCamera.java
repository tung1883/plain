package com.plainphone.app;

/**
 * Which part of the endless sketch canvas is on screen: the canvas point in the middle of the view,
 * and the zoom. At zoom 1 the 320 x 440 starting page just fits, so a sketch looks the same in a
 * small Stage window and full screen.
 */
final class SketchCamera {

    static final float MIN = 0.2f, MAX = 8f;

    private float cx = SketchView.W / 2, cy = SketchView.H / 2, zoom = 1;
    private float width, height;

    void size(float w, float h) { width = w; height = h; }

    float zoom() { return zoom; }
    float scale() {
        float fit = Math.min(width / SketchView.W, height / SketchView.H);
        return (fit > 0 ? fit : 1) * zoom;
    }
    float left() { return width / 2 - cx * scale(); }
    float top() { return height / 2 - cy * scale(); }
    float toCanvasX(float x) { return (x - left()) / scale(); }
    float toCanvasY(float y) { return (y - top()) / scale(); }

    /** Move the drawing by this many pixels. */
    void pan(float dx, float dy) {
        cx -= dx / scale();
        cy -= dy / scale();
    }

    /** Zoom so that whatever is under pixel (x, y) stays there. */
    void zoomAt(float x, float y, float factor) {
        float keepX = toCanvasX(x), keepY = toCanvasY(y);
        zoom = clamp(zoom * factor);
        cx += keepX - toCanvasX(x);
        cy += keepY - toCanvasY(y);
    }

    boolean atStart() { return zoom == 1 && cx == SketchView.W / 2 && cy == SketchView.H / 2; }

    /** Show all of {left, top, right, bottom}; the starting page when that holds it, or for null. */
    void frame(float[] b) {
        zoom = 1;
        cx = SketchView.W / 2;
        cy = SketchView.H / 2;
        if (b == null || b[0] >= 0 && b[1] >= 0 && b[2] <= SketchView.W && b[3] <= SketchView.H) return;
        cx = (b[0] + b[2]) / 2;
        cy = (b[1] + b[3]) / 2;
        float pad = 16, w = b[2] - b[0] + 2 * pad, h = b[3] - b[1] + 2 * pad, one = scale();
        if (width > 0 && height > 0) zoom = clamp(Math.min(1, Math.min(width / w, height / h) / one));
    }

    private static float clamp(float z) { return Math.max(MIN, Math.min(MAX, z)); }
}
