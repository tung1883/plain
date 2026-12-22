package com.plainphone.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * A sketch canvas in the spirit of Excalidraw: pen, rectangle, ellipse, arrow, text and eraser,
 * a select tool that moves what you tap, undo and redo. Shapes live in a 320 x 440 logical space
 * and are stored as JSON on the note. Edges of boxes and ellipses wobble a little, like marker.
 */
final class SketchView extends View {

    static final String SELECT = "select", PEN = "pen", RECT = "rect", ELLIPSE = "ellipse",
            ARROW = "arrow", TEXT = "text", ERASER = "eraser";

    static final float W = 320, H = 440;

    interface Listener {
        void onChanged();
        /** The text tool was tapped at a logical point; the host asks for the words and calls {@link #addText}. */
        void onTextRequest(float x, float y);
    }

    static final class Shape {
        String t;
        int c = Color.BLACK;
        float w = 2;
        float x1, y1, x2, y2;
        List<float[]> pts;
        String s;

        Shape copy() {
            Shape o = new Shape();
            o.t = t; o.c = c; o.w = w; o.x1 = x1; o.y1 = y1; o.x2 = x2; o.y2 = y2; o.s = s;
            if (pts != null) { o.pts = new ArrayList<>(); for (float[] p : pts) o.pts.add(p.clone()); }
            return o;
        }
    }

    private List<Shape> shapes = new ArrayList<>();
    private final List<String> undo = new ArrayList<>();
    private final List<String> redo = new ArrayList<>();
    private Shape live;
    private int selected = -1;
    private float lastX, lastY;
    private boolean erasing, moving;

    private String tool = PEN;
    private int color = 0xFF1E1E1E;
    private float width = 2;
    private Listener listener;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float scale = 1, offX, offY;

    SketchView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        dots.setColor(0x1A000000);
        box.setStyle(Paint.Style.STROKE);
        box.setColor(StageUi.VIOLET);
        box.setStrokeWidth(2);
        box.setPathEffect(new android.graphics.DashPathEffect(new float[]{10, 8}, 0));
        setBackgroundColor(Color.WHITE);
    }

    void setListener(Listener l) { listener = l; }
    void setTool(String t) { tool = t; if (!SELECT.equals(t)) selected = -1; invalidate(); }
    String tool() { return tool; }
    void setColor(int c) {
        color = c;
        if (selected >= 0 && selected < shapes.size()) { snap(); shapes.get(selected).c = c; changed(); }
    }
    int color() { return color; }
    void setWidth(float w) {
        width = w;
        if (selected >= 0 && selected < shapes.size()) { snap(); shapes.get(selected).w = w; changed(); }
    }
    float width() { return width; }
    boolean canUndo() { return !undo.isEmpty(); }
    boolean canRedo() { return !redo.isEmpty(); }
    boolean hasSelection() { return selected >= 0 && selected < shapes.size(); }

    void undo() {
        if (undo.isEmpty()) return;
        redo.add(toJson());
        load(undo.remove(undo.size() - 1));
        selected = -1;
        changed();
    }

    void redo() {
        if (redo.isEmpty()) return;
        undo.add(toJson());
        load(redo.remove(redo.size() - 1));
        selected = -1;
        changed();
    }

    /** Remove the selected shape, or everything when nothing is selected. */
    void clearOrDelete() {
        snap();
        if (hasSelection()) shapes.remove(selected);
        else shapes.clear();
        selected = -1;
        changed();
    }

    void addText(float x, float y, String words) {
        if (words == null || words.trim().isEmpty()) return;
        snap();
        Shape s = new Shape();
        s.t = TEXT; s.c = color; s.w = width; s.x1 = x; s.y1 = y; s.s = words.trim();
        shapes.add(s);
        changed();
    }

    private void snap() {
        undo.add(toJson());
        if (undo.size() > 60) undo.remove(0);
        redo.clear();
    }

    private void changed() {
        invalidate();
        if (listener != null) listener.onChanged();
    }

    // --- storage ---------------------------------------------------

    String toJson() {
        JSONArray arr = new JSONArray();
        try {
            for (Shape s : shapes) {
                JSONObject o = new JSONObject().put("t", s.t).put("c", s.c).put("w", s.w);
                if ("pen".equals(s.t)) {
                    JSONArray pts = new JSONArray();
                    for (float[] p : s.pts) pts.put(Math.round(p[0] * 10) / 10.0).put(Math.round(p[1] * 10) / 10.0);
                    o.put("p", pts);
                } else if (TEXT.equals(s.t)) {
                    o.put("x", s.x1).put("y", s.y1).put("s", s.s);
                } else {
                    o.put("a", s.x1).put("b", s.y1).put("d", s.x2).put("e", s.y2);
                }
                arr.put(o);
            }
        } catch (JSONException ignored) { }
        return arr.toString();
    }

    void load(String json) {
        shapes = parse(json);
        invalidate();
    }

    static List<Shape> parse(String json) {
        List<Shape> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Shape s = new Shape();
                s.t = o.getString("t");
                s.c = o.optInt("c", Color.BLACK);
                s.w = (float) o.optDouble("w", 2);
                if (PEN.equals(s.t)) {
                    JSONArray p = o.getJSONArray("p");
                    s.pts = new ArrayList<>();
                    for (int k = 0; k + 1 < p.length(); k += 2) s.pts.add(new float[]{(float) p.getDouble(k), (float) p.getDouble(k + 1)});
                } else if (TEXT.equals(s.t)) {
                    s.x1 = (float) o.optDouble("x"); s.y1 = (float) o.optDouble("y"); s.s = o.optString("s");
                } else {
                    s.x1 = (float) o.optDouble("a"); s.y1 = (float) o.optDouble("b");
                    s.x2 = (float) o.optDouble("d"); s.y2 = (float) o.optDouble("e");
                }
                out.add(s);
            }
        } catch (JSONException ignored) { }
        return out;
    }

    static int count(String json) { return parse(json).size(); }

    // --- drawing ---------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        scale = Math.min(getWidth() / W, getHeight() / H);
        offX = (getWidth() - W * scale) / 2;
        offY = (getHeight() - H * scale) / 2;
        float step = 16 * scale;
        for (float x = step / 2; x < getWidth(); x += step)
            for (float y = step / 2; y < getHeight(); y += step) canvas.drawCircle(x, y, 1.2f, dots);
        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);
        draw(canvas, shapes, true);
        if (live != null) drawShape(canvas, live, 99);
        if (hasSelection()) {
            float[] b = bounds(shapes.get(selected));
            box.setStrokeWidth(1.5f / scale);
            canvas.drawRoundRect(new RectF(b[0] - 6, b[1] - 6, b[2] + 6, b[3] + 6), 4, 4, box);
        }
        canvas.restore();
    }

    private void draw(Canvas canvas, List<Shape> list, boolean seeded) {
        for (int i = 0; i < list.size(); i++) drawShape(canvas, list.get(i), i + 1);
    }

    /** Draws a whole sketch into {@code into}, for a card thumbnail. */
    static void drawThumb(Canvas canvas, String json, RectF into) {
        List<Shape> list = parse(json);
        Paint bg = new Paint();
        bg.setColor(Color.WHITE);
        canvas.drawRect(into, bg);
        if (list.isEmpty()) return;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Shape s : list) {
            float[] b = bounds(s);
            minX = Math.min(minX, b[0]); minY = Math.min(minY, b[1]); maxX = Math.max(maxX, b[2]); maxY = Math.max(maxY, b[3]);
        }
        float pad = 10;
        float sw = Math.max(20, maxX - minX + 2 * pad), sh = Math.max(20, maxY - minY + 2 * pad);
        float sc = Math.min(into.width() / sw, into.height() / sh);
        canvas.save();
        canvas.clipRect(into);
        canvas.translate(into.left + (into.width() - sw * sc) / 2 - (minX - pad) * sc,
                into.top + (into.height() - sh * sc) / 2 - (minY - pad) * sc);
        canvas.scale(sc, sc);
        SketchView helper = null;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < list.size(); i++) drawShapeStatic(canvas, list.get(i), i + 1, p);
        canvas.restore();
    }

    private void drawShape(Canvas canvas, Shape s, int seed) {
        drawShapeStatic(canvas, s, seed, stroke);
    }

    private static float jitter(float v, int k) {
        double x = Math.sin(k * 9301 + 49297) * 233280;
        return (float) (v + ((x - Math.floor(x)) - 0.5) * 2.6);
    }

    private static void drawShapeStatic(Canvas canvas, Shape s, int seed, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(s.c);
        p.setStrokeWidth(s.w);
        if (PEN.equals(s.t)) {
            Path path = new Path();
            List<float[]> pts = s.pts;
            if (pts.size() == 1) {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(pts.get(0)[0], pts.get(0)[1], s.w / 2, p);
                p.setStyle(Paint.Style.STROKE);
                return;
            }
            path.moveTo(pts.get(0)[0], pts.get(0)[1]);
            for (int i = 1; i < pts.size() - 1; i++) {
                float[] a = pts.get(i), b = pts.get(i + 1);
                path.quadTo(a[0], a[1], (a[0] + b[0]) / 2, (a[1] + b[1]) / 2);
            }
            float[] last = pts.get(pts.size() - 1);
            path.lineTo(last[0], last[1]);
            canvas.drawPath(path, p);
            return;
        }
        if (TEXT.equals(s.t)) {
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(18);
            p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC));
            p.setStrokeWidth(0);
            canvas.drawText(s.s, s.x1, s.y1, p);
            p.setStyle(Paint.Style.STROKE);
            p.setTypeface(null);
            return;
        }
        float[] b = bounds(s);
        for (int pass = 0; pass < 2; pass++) {
            int q = seed * 11 + pass * 5;
            Path path = new Path();
            if (RECT.equals(s.t)) {
                path.moveTo(jitter(b[0], q), jitter(b[1], q + 1));
                path.lineTo(jitter(b[2], q + 2), jitter(b[1], q + 3));
                path.lineTo(jitter(b[2], q + 4), jitter(b[3], q + 5));
                path.lineTo(jitter(b[0], q + 6), jitter(b[3], q + 7));
                path.close();
            } else if (ELLIPSE.equals(s.t)) {
                float cx = (b[0] + b[2]) / 2, cy = (b[1] + b[3]) / 2, rx = (b[2] - b[0]) / 2, ry = (b[3] - b[1]) / 2;
                for (int i = 0; i <= 30; i++) {
                    double th = i / 30.0 * Math.PI * 2 + pass * 0.15;
                    float x = (float) (cx + Math.cos(th) * rx), y = (float) (cy + Math.sin(th) * ry);
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
            } else {
                path.moveTo(jitter(s.x1, q), jitter(s.y1, q + 1));
                path.lineTo(jitter(s.x2, q + 2), jitter(s.y2, q + 3));
                if (ARROW.equals(s.t) && pass == 0) {
                    double an = Math.atan2(s.y2 - s.y1, s.x2 - s.x1);
                    float len = 12 + s.w * 2;
                    path.moveTo((float) (s.x2 - Math.cos(an - .45) * len), (float) (s.y2 - Math.sin(an - .45) * len));
                    path.lineTo(s.x2, s.y2);
                    path.lineTo((float) (s.x2 - Math.cos(an + .45) * len), (float) (s.y2 - Math.sin(an + .45) * len));
                }
            }
            canvas.drawPath(path, p);
        }
    }

    private static float[] bounds(Shape s) {
        if (PEN.equals(s.t)) {
            float a = Float.MAX_VALUE, b = Float.MAX_VALUE, c = -Float.MAX_VALUE, d = -Float.MAX_VALUE;
            for (float[] p : s.pts) { a = Math.min(a, p[0]); b = Math.min(b, p[1]); c = Math.max(c, p[0]); d = Math.max(d, p[1]); }
            return new float[]{a, b, c, d};
        }
        if (TEXT.equals(s.t)) return new float[]{s.x1, s.y1 - 18, s.x1 + s.s.length() * 9.5f, s.y1 + 5};
        return new float[]{Math.min(s.x1, s.x2), Math.min(s.y1, s.y2), Math.max(s.x1, s.x2), Math.max(s.y1, s.y2)};
    }

    private boolean hit(Shape s, float x, float y) {
        float pad = 9 / Math.max(.4f, scale) + 2;
        float[] b = bounds(s);
        if (PEN.equals(s.t)) {
            for (float[] p : s.pts) if (Math.hypot(p[0] - x, p[1] - y) < pad + s.w) return true;
            return false;
        }
        if (TEXT.equals(s.t)) return x >= b[0] - pad && x <= b[2] + pad && y >= b[1] - pad && y <= b[3] + pad;
        if (RECT.equals(s.t) || ELLIPSE.equals(s.t)) {
            boolean inside = x >= b[0] - pad && x <= b[2] + pad && y >= b[1] - pad && y <= b[3] + pad;
            boolean core = x > b[0] + pad && x < b[2] - pad && y > b[1] + pad && y < b[3] - pad;
            return inside && !core;
        }
        float dx = s.x2 - s.x1, dy = s.y2 - s.y1, l = dx * dx + dy * dy;
        float t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - s.x1) * dx + (y - s.y1) * dy) / l));
        return Math.hypot(s.x1 + t * dx - x, s.y1 + t * dy - y) < pad + s.w;
    }

    // --- touch -----------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = (e.getX() - offX) / scale, y = (e.getY() - offY) / scale;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                lastX = x; lastY = y;
                if (PEN.equals(tool)) {
                    live = new Shape(); live.t = PEN; live.c = color; live.w = width;
                    live.pts = new ArrayList<>(); live.pts.add(new float[]{x, y});
                } else if (RECT.equals(tool) || ELLIPSE.equals(tool) || ARROW.equals(tool)) {
                    live = new Shape(); live.t = tool; live.c = color; live.w = width;
                    live.x1 = live.x2 = x; live.y1 = live.y2 = y;
                } else if (ERASER.equals(tool)) {
                    snap(); erasing = true; eraseAt(x, y);
                } else if (SELECT.equals(tool)) {
                    selected = -1;
                    for (int i = shapes.size() - 1; i >= 0; i--) if (hit(shapes.get(i), x, y)) { selected = i; break; }
                    if (selected >= 0) { snap(); moving = true; }
                    invalidate();
                } else if (TEXT.equals(tool)) {
                    if (listener != null) listener.onTextRequest(x, y);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (live != null) {
                    if (PEN.equals(live.t)) {
                        float[] l = live.pts.get(live.pts.size() - 1);
                        if (Math.hypot(x - l[0], y - l[1]) > 1.5f) live.pts.add(new float[]{x, y});
                    } else { live.x2 = x; live.y2 = y; }
                    invalidate();
                } else if (erasing) {
                    eraseAt(x, y);
                } else if (moving && hasSelection()) {
                    Shape s = shapes.get(selected);
                    float dx = x - lastX, dy = y - lastY;
                    lastX = x; lastY = y;
                    if (PEN.equals(s.t)) { for (float[] p : s.pts) { p[0] += dx; p[1] += dy; } }
                    else { s.x1 += dx; s.x2 += dx; s.y1 += dy; s.y2 += dy; }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (live != null) {
                    boolean big = PEN.equals(live.t) || Math.hypot(live.x2 - live.x1, live.y2 - live.y1) > 4;
                    if (big) { snap(); shapes.add(live); }
                    live = null;
                    changed();
                } else if (erasing || moving) {
                    erasing = false; moving = false;
                    changed();
                }
                return true;
            default:
                return true;
        }
    }

    private void eraseAt(float x, float y) {
        boolean any = false;
        for (int i = shapes.size() - 1; i >= 0; i--) {
            if (hit(shapes.get(i), x, y)) { shapes.remove(i); any = true; }
        }
        if (any) invalidate();
    }
}
