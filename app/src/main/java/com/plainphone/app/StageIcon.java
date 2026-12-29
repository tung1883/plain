package com.plainphone.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

/**
 * Stroke icons on a 24-unit grid (lucide style), drawn from the same SVG path data the
 * Stage mockup uses. Spec items are separated by '|': {@code P:<path d>}, {@code R:x,y,w,h,r},
 * {@code C:cx,cy,r}. {@code F:<path d>} is filled instead of stroked and {@code H:<path d>} is a shaded
 * part of a filled shape.
 */
final class StageIcon extends Drawable {

    static final String TERMINAL = "P:M4 6l6 6-6 6M12 18h8";
    static final String MONITOR = "R:3,4,18,12,2|P:M8 20h8M12 16v4";
    static final String PULSE = "P:M3 12h4l3-8 4 16 3-8h4";
    static final String BARS = "P:M4 20h16M7 16v-5M12 16V5M17 16V8";
    static final String GLOBE = "C:12,12,9|P:M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18";
    static final String SYNC = "P:M20 7a8 8 0 00-14-2M4 4v4h4M4 17a8 8 0 0014 2M20 20v-4h-4";
    static final String PLUS = "P:M12 5v14M5 12h14";
    static final String MINUS = "P:M5 12h14";
    static final String CHEVRON_DOWN = "P:M6 9l6 6 6-6";
    static final String KEYBOARD = "R:2.5,6,19,12,2.5|P:M6.5 10h.01M10 10h.01M14 10h.01M17.5 10h.01M8 14h8";
    static final String COMMAND = "P:M9 9V6a3 3 0 10-3 3h12a3 3 0 10-3-3v12a3 3 0 103-3H6a3 3 0 103 3z";
    static final String LAYOUT = "R:3,4,18,16,2|P:M12 4v16";
    static final String LAYOUT_STACK = "R:3,4,18,16,2|P:M3 12h18";
    static final String LAYOUT_SINGLE = "R:3,4,18,16,2";
    static final String ARROW_LEFT = "P:M19 12H5M11 6l-6 6 6 6";
    static final String BACK = "P:M20 12H4.5M11 5.5L4.5 12l6.5 6.5";
    static final String FULLSCREEN = "P:M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5";
    static final String FULLSCREEN_EXIT = "P:M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5";
    static final String ARROW_DOWN = "P:M12 5v14M6 13l6 6 6-6";
    static final String ARROW_UP = "P:M12 19V5M6 11l6-6 6 6";
    static final String ALERT = "P:M12 4L2.5 20h19zM12 10v4.5M12 17.5h.01";
    static final String CROSS_CIRCLE = "C:12,12,9|P:M9 9l6 6M15 9l-6 6";
    static final String MINUS_CIRCLE = "C:12,12,9|P:M8 12h8";
    static final String PLAY = "P:M7 5l12 7-12 7z";
    static final String CLOUD = "P:M7 18a4 4 0 01-.5-7.97A6 6 0 0118 9.5a4.25 4.25 0 01-.5 8.5z";
    static final String SERVER = "R:3,4,18,7,2|R:3,13,18,7,2|P:M7 7.5h.01M7 16.5h.01";
    static final String CHECK = "P:M5 12l5 5L20 7";
    static final String PENCIL = "P:M4 20h4L19 9l-4-4L4 16z|P:M13 7l4 4";
    static final String CHECK_CIRCLE = "C:12,12,9|P:M8 12l3 3 5-6";
    static final String SHIELD = "P:M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z|P:M9 12l2 2 4-4";
    static final String WALLET = "R:3,6,18,13,2.5|P:M3 10h18M16 14.5h2";
    static final String BELL = "P:M6 17V11a6 6 0 0112 0v6l1.5 2h-15zM10 21h4";
    static final String LOCK = "R:5,11,14,10,2|P:M8 11V8a4 4 0 018 0v3";
    static final String CODE = "P:M8 7l-5 5 5 5M16 7l5 5-5 5M13.5 5l-3 14";
    /** A solid pawn whose right half is shaded. */
    static final String PAWN = "F:M12 1.8a4.3 4.3 0 00-2.9 7.500H8.300a1.100 1.100 0 000 2.200h1.500c-.2 3-1.500 5.100-3.900 6.900-.8.6-1.200 1.400-1.200 2.400 0 .8.500 1.400 1.300 1.400h12c.8 0 1.300-.6 1.300-1.400 0-1-.4-1.800-1.200-2.400-2.400-1.800-3.700-3.900-3.900-6.900h1.500a1.100 1.100 0 000-2.200h-.8A4.300 4.300 0 0012 1.800Z|H:M12 1.8V22.200h6c.8 0 1.300-.6 1.300-1.400 0-1-.4-1.800-1.200-2.400-2.400-1.800-3.700-3.900-3.900-6.900h1.500a1.100 1.100 0 000-2.200h-.8A4.300 4.300 0 0012 1.800Z";
    /** The solid gear on the settings tile; {@link #GEAR} is the outline one for title bars. */
    static final String GEAR_SOLID = "F:M8.15 5.19Q9.53 4.39 9.73 2.90L9.75 2.78Q9.96 1.29 11.56 1.29L12.44 1.29Q14.04 1.29 14.25 2.78L14.27 2.90Q14.47 4.39 15.85 5.19L15.97 5.26Q17.35 6.05 18.74 5.49L18.86 5.44Q20.25 4.88 21.05 6.26L21.49 7.03Q22.29 8.42 21.11 9.34L21.01 9.41Q19.83 10.34 19.83 11.93L19.83 12.07Q19.83 13.66 21.01 14.59L21.11 14.66Q22.29 15.58 21.49 16.97L21.05 17.74Q20.25 19.12 18.86 18.56L18.74 18.51Q17.35 17.95 15.97 18.74L15.85 18.81Q14.47 19.61 14.27 21.10L14.25 21.22Q14.04 22.71 12.44 22.71L11.56 22.71Q9.96 22.71 9.75 21.22L9.73 21.10Q9.53 19.61 8.15 18.81L8.03 18.74Q6.65 17.95 5.26 18.51L5.14 18.56Q3.75 19.12 2.95 17.74L2.51 16.97Q1.71 15.58 2.89 14.66L2.99 14.59Q4.17 13.66 4.17 12.07L4.17 11.93Q4.17 10.34 2.99 9.41L2.89 9.34Q1.71 8.42 2.51 7.03L2.95 6.26Q3.75 4.88 5.14 5.44L5.26 5.49Q6.65 6.05 8.03 5.26ZM15.6 12a3.6 3.6 0 10-7.2 0 3.6 3.6 0 107.2 0Z";
    static final String MIC = "R:9,3,6,11,3|P:M5 11a7 7 0 0014 0M12 18v3";
    static final String FILE = "P:M6 3h8l4 4v14H6z|P:M14 3v4h4";
    static final String FILE_CODE = "P:M6 3h8l4 4v14H6z|P:M14 3v4h4M10 12l-2 2 2 2M14 12l2 2-2 2";
    static final String IMAGE = "R:3,4,18,16,2|C:9,10,1.6|P:M4 18l5-5 4 4 3-3 4 4";
    static final String CHIP = "R:7,7,10,10,1.5|P:M10 3v4M14 3v4M10 17v4M14 17v4M3 10h4M3 14h4M17 10h4M17 14h4";

    static final String GRID = "R:4,4,6,6,1.5|R:14,4,6,6,1.5|R:4,14,6,6,1.5|R:14,14,6,6,1.5";
    static final String POWER = "P:M12 3v9M6.5 7a8 8 0 1011 0";
    static final String SEARCH = "C:11,11,7|P:M21 21l-4.3-4.3";
    static final String CLOSE = "P:M6 6l12 12M18 6L6 18";
    static final String CHEVRON_LEFT = "P:M15 6l-6 6 6 6";
    static final String HAND = "P:M18 11V6a2 2 0 0 0-4 0M14 10V4a2 2 0 0 0-4 0v2M10 10.5V6a2 2 0 0 0-4 0v8M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15";
    static final String CURSOR = "P:M5 3l14 7-6 2-2 6z";
    static final String RECT = "R:4,6,16,12,2";
    static final String ELLIPSE = "P:M20 12a8 6 0 11-16 0 8 6 0 0116 0z";
    static final String ARROW_DIAG = "P:M5 19L19 5M10 5h9v9";
    static final String TYPE = "P:M5 6V4h14v2M12 4v16M9 20h6";
    static final String ERASER = "P:M4 16l9-9 6 6-6 6H8zM9 11l6 6";
    static final String UNDO = "P:M4 8h11a5 5 0 010 10h-4M8 4L4 8l4 4";
    static final String REDO = "P:M20 8H9a5 5 0 000 10h4M16 4l4 4-4 4";
    static final String COMPASS = "C:12,12,9|P:M15.5 8.5l-2 5-5 2 2-5z";
    static final String DOWNLOAD = "P:M12 4v11M7 11l5 5 5-5M5 20h14";
    static final String BOLT_ICON = "P:M13 3L5 13h6l-1 8 8-10h-6z";
    static final String GEAR = "C:12,12,3|P:M19.4 15a1.65 1.65 0 00.33 1.82l.06.06a2 2 0 010 2.83 2 2 0 01-2.83 0l-.06-.06a1.65 1.65 0 00-1.82-.33 1.65 1.65 0 00-1 1.51V21a2 2 0 01-2 2 2 2 0 01-2-2v-.09A1.65 1.65 0 009 19.4a1.65 1.65 0 00-1.82.33l-.06.06a2 2 0 01-2.83 0 2 2 0 010-2.83l.06-.06a1.65 1.65 0 00.33-1.82 1.65 1.65 0 00-1.51-1H3a2 2 0 01-2-2 2 2 0 012-2h.09A1.65 1.65 0 004.6 9a1.65 1.65 0 00-.33-1.82l-.06-.06a2 2 0 010-2.83 2 2 0 012.83 0l.06.06a1.65 1.65 0 001.82.33H9a1.65 1.65 0 001-1.51V3a2 2 0 012-2 2 2 0 012 2v.09a1.65 1.65 0 001 1.51 1.65 1.65 0 001.82-.33l.06-.06a2 2 0 012.83 0 2 2 0 010 2.83l-.06.06a1.65 1.65 0 00-.33 1.82V9a1.65 1.65 0 001.51 1H21a2 2 0 012 2 2 2 0 01-2 2h-.09a1.65 1.65 0 00-1.51 1z";
    static final String LAYERS = "P:M12 2L2 7l10 5 10-5-10-5zM2 17l10 5 10-5M2 12l10 5 10-5";
    static final String SKIP_FIRST = "P:M6 5v14M18 6l-8 6 8 6";
    static final String SKIP_LAST = "P:M18 5v14M6 6l8 6-8 6";
    static final String HINT = "P:M9 18h6M10 21h4M12 3a6 6 0 00-3.5 10.900c.6.5 1 1.200 1 2.100h5c0-.9.4-1.600 1-2.100A6 6 0 0012 3z";
    static final String PIN = "P:M12 17v5M8 3h8l-1 6 3 3v2H6v-2l3-3z";
    static final String MORE = "C:5,12,1.4|C:12,12,1.4|C:19,12,1.4";
    static final String SHARE = "C:6,12,2.5|C:18,6,2.5|C:18,18,2.5|P:M8.2 10.8l7.6-3.6M8.2 13.2l7.6 3.6";
    static final String TRASH = "P:M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13";
    static final String FOLDER = "P:M3 6h6l2 2h10v11H3z";
    static final String CHEVRON_RIGHT = "P:M9 6l6 6-6 6";

    private final List<Object[]> ops = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float strokeUnits;
    /** How strongly the shaded part of a solid icon is darkened, of 255. */
    private static final int SHADE = 51, SHADE_COLOUR = 0x3F6B22;
    private final Path scratch = new Path();

    StageIcon(String spec, int color, float strokeUnits) {
        this.strokeUnits = strokeUnits;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        for (String item : spec.split("\\|")) {
            char kind = item.charAt(0);
            String body = item.substring(2);
            if (kind == 'P' || kind == 'F' || kind == 'H') {
                ops.add(new Object[]{kind, parsePath(body)});
            } else {
                String[] f = body.split(",");
                float[] v = new float[f.length];
                for (int i = 0; i < f.length; i++) v[i] = Float.parseFloat(f[i]);
                ops.add(new Object[]{kind, v});
            }
        }
    }

    void setColor(int color) {
        paint.setColor(color);
        invalidateSelf();
    }

    @Override
    public void draw(Canvas c) {
        android.graphics.Rect b = getBounds();
        float sc = Math.min(b.width(), b.height()) / 24f;
        c.save();
        c.translate(b.left, b.top);
        c.scale(sc, sc);
        paint.setStrokeWidth(strokeUnits);
        for (Object[] op : ops) {
            char k = (Character) op[0];
            if (k == 'P') {
                c.drawPath((Path) op[1], paint);
            } else if (k == 'F' || k == 'H') {
                int colour = paint.getColor();
                if (k == 'H') paint.setColor((colour >>> 24) * SHADE / 255 << 24 | SHADE_COLOUR);
                paint.setStyle(Paint.Style.FILL);
                c.drawPath((Path) op[1], paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(colour);
            } else if (k == 'R') {
                float[] v = (float[]) op[1];
                c.drawRoundRect(new RectF(v[0], v[1], v[0] + v[2], v[1] + v[3]), v[4], v[4], paint);
            } else {
                float[] v = (float[]) op[1];
                c.drawCircle(v[0], v[1], v[2], paint);
            }
        }
        c.restore();
    }

    @Override public void setAlpha(int a) { paint.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    // --- tiny SVG path parser (M L H V C S Q A Z, absolute + relative) ---------------

    private static Path parsePath(String d) {
        Path p = new Path();
        int[] pos = {0};
        char cmd = 0;
        float cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char prev = 0;
        int n = d.length();
        while (true) {
            skip(d, pos);
            if (pos[0] >= n) break;
            char ch = d.charAt(pos[0]);
            if (Character.isLetter(ch)) { cmd = ch; pos[0]++; }
            else if (cmd == 'M') cmd = 'L';
            else if (cmd == 'm') cmd = 'l';
            boolean rel = Character.isLowerCase(cmd);
            switch (Character.toUpperCase(cmd)) {
                case 'M': {
                    float x = num(d, pos), y = num(d, pos);
                    if (rel) { x += cx; y += cy; }
                    p.moveTo(x, y); cx = sx = x; cy = sy = y;
                    break;
                }
                case 'L': {
                    float x = num(d, pos), y = num(d, pos);
                    if (rel) { x += cx; y += cy; }
                    p.lineTo(x, y); cx = x; cy = y;
                    break;
                }
                case 'H': {
                    float x = num(d, pos); if (rel) x += cx;
                    p.lineTo(x, cy); cx = x;
                    break;
                }
                case 'V': {
                    float y = num(d, pos); if (rel) y += cy;
                    p.lineTo(cx, y); cy = y;
                    break;
                }
                case 'C': {
                    float x1 = num(d, pos), y1 = num(d, pos), x2 = num(d, pos), y2 = num(d, pos),
                            x = num(d, pos), y = num(d, pos);
                    if (rel) { x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy; }
                    p.cubicTo(x1, y1, x2, y2, x, y);
                    lcx = x2; lcy = y2; cx = x; cy = y;
                    break;
                }
                case 'S': {
                    float x2 = num(d, pos), y2 = num(d, pos), x = num(d, pos), y = num(d, pos);
                    if (rel) { x2 += cx; y2 += cy; x += cx; y += cy; }
                    char pu = Character.toUpperCase(prev);
                    float x1 = (pu == 'C' || pu == 'S') ? 2 * cx - lcx : cx;
                    float y1 = (pu == 'C' || pu == 'S') ? 2 * cy - lcy : cy;
                    p.cubicTo(x1, y1, x2, y2, x, y);
                    lcx = x2; lcy = y2; cx = x; cy = y;
                    break;
                }
                case 'Q': {
                    float x1 = num(d, pos), y1 = num(d, pos), x = num(d, pos), y = num(d, pos);
                    if (rel) { x1 += cx; y1 += cy; x += cx; y += cy; }
                    p.quadTo(x1, y1, x, y); cx = x; cy = y;
                    break;
                }
                case 'A': {
                    float rx = num(d, pos), ry = num(d, pos), rot = num(d, pos);
                    int large = (int) flag(d, pos), sweep = (int) flag(d, pos);
                    float x = num(d, pos), y = num(d, pos);
                    if (rel) { x += cx; y += cy; }
                    arc(p, cx, cy, rx, ry, rot, large != 0, sweep != 0, x, y);
                    cx = x; cy = y;
                    break;
                }
                case 'Z': {
                    p.close(); cx = sx; cy = sy;
                    break;
                }
                default:
                    return p;
            }
            prev = cmd;
        }
        return p;
    }

    private static void skip(String d, int[] pos) {
        while (pos[0] < d.length() && (d.charAt(pos[0]) == ' ' || d.charAt(pos[0]) == ',')) pos[0]++;
    }

    private static float flag(String d, int[] pos) {
        skip(d, pos);
        return d.charAt(pos[0]++) == '1' ? 1 : 0;
    }

    private static float num(String d, int[] pos) {
        skip(d, pos);
        int s = pos[0], i = s;
        int n = d.length();
        if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
        boolean dot = false;
        while (i < n) {
            char c = d.charAt(i);
            if (c >= '0' && c <= '9') i++;
            else if (c == '.' && !dot) { dot = true; i++; }
            else break;
        }
        pos[0] = i;
        return Float.parseFloat(d.substring(s, i));
    }

    /** SVG endpoint arc -> Path.arcTo via the centre parameterisation. */
    private static void arc(Path p, float x0, float y0, float rx, float ry, float rotDeg,
                            boolean large, boolean sweep, float x, float y) {
        if (rx == 0 || ry == 0 || (x0 == x && y0 == y)) { p.lineTo(x, y); return; }
        rx = Math.abs(rx); ry = Math.abs(ry);
        double phi = Math.toRadians(rotDeg), cp = Math.cos(phi), sp = Math.sin(phi);
        double dx = (x0 - x) / 2.0, dy = (y0 - y) / 2.0;
        double x1 = cp * dx + sp * dy, y1 = -sp * dx + cp * dy;
        double lam = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry);
        if (lam > 1) { double s = Math.sqrt(lam); rx *= s; ry *= s; }
        double num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1;
        double den = rx * rx * y1 * y1 + ry * ry * x1 * x1;
        double co = Math.sqrt(Math.max(0, num / den)) * (large == sweep ? -1 : 1);
        double cxp = co * rx * y1 / ry, cyp = -co * ry * x1 / rx;
        double cx = cp * cxp - sp * cyp + (x0 + x) / 2.0, cy = sp * cxp + cp * cyp + (y0 + y) / 2.0;
        double th1 = Math.atan2((y1 - cyp) / ry, (x1 - cxp) / rx);
        double th2 = Math.atan2((-y1 - cyp) / ry, (-x1 - cxp) / rx);
        double dth = th2 - th1;
        if (sweep && dth < 0) dth += 2 * Math.PI;
        else if (!sweep && dth > 0) dth -= 2 * Math.PI;
        // Ellipse arcs with rotation are not used by the icon set; rotation is ignored by arcTo.
        RectF oval = new RectF((float) (cx - rx), (float) (cy - ry), (float) (cx + rx), (float) (cy + ry));
        p.arcTo(oval, (float) Math.toDegrees(th1), (float) Math.toDegrees(dth), false);
    }
}
