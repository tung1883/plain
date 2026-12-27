package com.plainphone.app;

/**
 * Turns a colour written for one mode into its counterpart in the other, so a colour is written down
 * once and works in both.
 *
 * <p>Most of the app is written for dark: {@link #fill} (backgrounds, edges, bars) and {@link #text}
 * (words, icons, lines) take the dark colour. A few Stage screens were drawn pale first:
 * {@link #pale} takes the light colour. Colours that must not change, such as white words on a violet
 * button, are left as plain literals.
 */
final class Tone {

    /** The palest ground text sits on in light mode. */
    static final int LIGHT_GROUND = 0xFFF1F2F8;
    private static final double READABLE = 4.6;
    /** Above this spread between its channels a colour has a hue of its own and is not a grey. */
    private static final int HUE = 52;

    /** Dark grey levels and what each becomes in light mode. */
    private static final int[] DARK_LEVEL = {0, 0x1C, 0x2C, 0x4A, 0x5C, 0x66, 0x88, 0xB5, 0xD2, 0xFF};
    private static final int[] LIGHT_LEVEL = {0xFF, 0xE4, 0xCF, 0xA8, 0x8C, 0x80, 0x60, 0x4A, 0x30, 0x11};

    private Tone() {}

    /** A dark-mode background, edge or bar in the current mode. */
    static int fill(int dark) {
        return fill(dark, Skin.cur());
    }

    /** A dark-mode text, icon or line colour in the current mode. */
    static int text(int dark) {
        return text(dark, Skin.cur());
    }

    static int fill(int dark, Skin skin) {
        return skin.light ? map(dark, skin.stage, false) : dark;
    }

    static int text(int dark, Skin skin) {
        return skin.light ? map(dark, skin.stage, true) : dark;
    }

    /** A colour written for a pale Stage window in the current mode. Minimal keeps the pale one. */
    static int pale(int light) {
        Skin skin = Skin.cur();
        return skin.light || !skin.stage ? light : darkOf(light);
    }

    /** The veil over what is behind a pop-up: a pale screen needs less of one to step back. */
    static int scrim(int dark) {
        return Skin.cur().light ? (dark >>> 24) * 5 / 8 << 24 | 0x2A3052 : dark;
    }

    private static int map(int c, boolean stage, boolean text) {
        int a = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        if (a == 0) return c;
        if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > HUE) {
            return text ? readable(c, LIGHT_GROUND) : c;
        }
        int level = (r * 299 + g * 587 + b * 114) / 1000;
        if (a == 255) return grey(lightLevel(level), stage);
        int ink = stage ? 0x283250 : 0x111111;
        if (level > 127) {
            // Faint white over dark reads weaker than faint ink over white, except as words.
            int alpha = text ? Math.min(255, a + 0x24) : a * 5 / 8;
            return alpha << 24 | (text && stage ? 0x1B2030 : ink);
        }
        if (a <= 0x40) return a / 3 << 24 | ink;
        return 255 - (255 - a) / 2 << 24 | (stage ? 0xFBFBFF : 0xFFFFFF);
    }

    private static int lightLevel(int level) {
        int i = 1;
        while (level > DARK_LEVEL[i]) i++;
        int from = DARK_LEVEL[i - 1], span = DARK_LEVEL[i] - from;
        return LIGHT_LEVEL[i - 1] + (LIGHT_LEVEL[i] - LIGHT_LEVEL[i - 1]) * (level - from) / span;
    }

    /** Neutral in Minimal; in Stage the dark end is its blue-black ink. */
    private static int grey(int level, boolean stage) {
        if (!stage) return 0xFF000000 | level << 16 | level << 8 | level;
        float t = (level - 0x11) / (float) (0xFF - 0x11);
        return 0xFF000000 | mix(0x1B, t) << 16 | mix(0x20, t) << 8 | mix(0x30, t);
    }

    private static int mix(int from, float t) {
        return Math.round(from + (255 - from) * t);
    }

    /** {@code c} with its hue kept, darkened until words in it can be read on {@code ground}. */
    static int readable(int c, int ground) {
        int out = c;
        for (int i = 0; i < 40 && contrast(out, ground) < READABLE; i++) out = darker(out);
        return out;
    }

    /** One step less light, at the same hue and saturation. */
    private static int darker(int c) {
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float light = (max + min) / 2, spread = 1 - Math.abs(2 * light - 1);
        float next = Math.max(0, light - 0.02f);
        float scale = spread < 0.001f ? 0 : (1 - Math.abs(2 * next - 1)) / spread;
        return c & 0xFF000000 | channel(next + (r - light) * scale) << 16
                | channel(next + (g - light) * scale) << 8 | channel(next + (b - light) * scale);
    }

    private static int channel(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    /** The contrast ratio of two opaque colours, 1 to 21. */
    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(int c) {
        return 0.2126 * linear(c >> 16 & 255) + 0.7152 * linear(c >> 8 & 255) + 0.0722 * linear(c & 255);
    }

    private static double linear(int channel) {
        double v = channel / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** The dark-window counterpart of a pale-window colour. */
    static int darkOf(int light) {
        int a = light >>> 24, rgb = light & 0xFFFFFF;
        switch (rgb) {
            case 0x1B2030: case 0x283250: case 0x000000:
                if (a == 255) return 0xFFFFFFFF;
                // The other way round from fill(): ink at this strength needs a stronger white.
                return Math.min(255, a * 8 / 5) << 24 | 0xFFFFFF;
            case 0x4F596D: case 0x6A7488: return 0xA6FFFFFF;
            case 0x8A94A6: return 0x99FFFFFF;
            case 0x5B6478: return 0xFF9FB0CF;
            case 0xFFFFFF: return a == 255 ? 0xFF252C46 : a << 24 | 0x1C2238;
            case 0xBBBBBB: return 0xFF4A5170;
            case 0xE0E0E0: return 0xFF343B54;
            case 0xF2F2F2: return 0xFF2E3654;
            case 0x555555: return 0xD9FFFFFF;
            case 0x777777: case 0x888888: return 0xA6FFFFFF;
            case 0x999999: return 0x80FFFFFF;
            case 0x2D7FF9: return 0xFF8DB8FF;
            case 0xF1F2F8: case 0xEDEFF7: return 0xFF161C31;
            case 0xF8F9FD: case 0xEBEEFA: return 0xFF1C2238;
            case 0xD83A4A: case 0xE0445A: case 0xC4304A: return 0xFFFF8A8A;
            default: return light;
        }
    }
}
