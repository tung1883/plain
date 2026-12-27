package com.plainphone.app;

import android.app.Activity;
import android.graphics.Color;

/**
 * The colours of the home style and mode the visible screen is drawn in. Shared widgets read from
 * {@link #cur()} instead of using literals; a shade only one widget uses goes through {@link Tone}.
 * {@link #MINIMAL} holds exactly the values the app has always used, so that look does not change.
 */
final class Skin {

    final boolean stage;
    /** Dark words on pale grounds. */
    final boolean light;
    /** Screen and row background; transparent in Stage so the wallpaper shows through. */
    final int bg;
    /** Dialogs and sheets, which must hide what is behind them. */
    final int surface;
    /** Grouped containers and quiet buttons. */
    final int card;
    final int ink;
    /** Secondary text. */
    final int dim;
    /** Divider lines. */
    final int hair;
    /** Container borders. */
    final int outline;
    /** Borders of inputs and buttons. */
    final int stroke;
    /** The pill behind a pressed row. */
    final int press;
    /** The pressed fill of a button. */
    final int buttonPress;
    /** Fill of a selected chip or main button, and the text drawn on it. */
    final int accent;
    final int onAccent;

    private Skin(boolean stage, boolean light, int bg, int surface, int card, int ink, int dim, int hair, int outline,
                 int stroke, int press, int buttonPress, int accent, int onAccent) {
        this.stage = stage;
        this.light = light;
        this.bg = bg;
        this.surface = surface;
        this.card = card;
        this.ink = ink;
        this.dim = dim;
        this.hair = hair;
        this.outline = outline;
        this.stroke = stroke;
        this.press = press;
        this.buttonPress = buttonPress;
        this.accent = accent;
        this.onAccent = onAccent;
    }

    static final Skin MINIMAL = new Skin(false, false,
            Color.BLACK, Color.BLACK, Color.BLACK, Color.WHITE, 0xFF888888, 0xFF1C1C1C, 0xFF2C2C2C,
            Color.WHITE, 0xFF262626, Color.DKGRAY, Color.WHITE, Color.BLACK);

    static final Skin STAGE = new Skin(true, false,
            Color.TRANSPARENT, 0xF51E243C, 0x8C141A30, Color.WHITE, 0xA6FFFFFF, 0x1FFFFFFF, 0x38FFFFFF,
            0x47FFFFFF, 0x24FFFFFF, 0xFF6D5EF5, 0xFF6D5EF5, Color.WHITE);

    static final Skin MINIMAL_LIGHT = new Skin(false, true,
            Color.WHITE, Color.WHITE, Color.WHITE, 0xFF111111, 0xFF666666, 0xFFE4E4E4, 0xFFCFCFCF,
            0xFF111111, 0xFFEBEBEB, 0xFFD0D0D0, 0xFF111111, Color.WHITE);

    static final Skin STAGE_LIGHT = new Skin(true, true,
            Color.TRANSPARENT, 0xFFFBFBFF, 0xC4FFFFFF, 0xFF1B2030, 0xFF4F596D, 0x14283250, 0x26283250,
            0x40283250, 0x17283250, 0x336D5EF5, 0xFF6D5EF5, Color.WHITE);

    private static volatile Skin current = MINIMAL;

    static Skin cur() {
        return current;
    }

    static void activate(Skin skin) {
        current = skin;
    }

    /** {@code minimal} in the Minimal look, {@code stage} in Stage; for shades only one widget uses. */
    static int pick(int minimal, int stage) {
        return current.stage ? stage : minimal;
    }

    static Skin of(boolean stage, boolean light) {
        return stage ? (light ? STAGE_LIGHT : STAGE) : (light ? MINIMAL_LIGHT : MINIMAL);
    }

    /** This home style's dark skin, for content that is dark in either mode (a terminal, a remote screen). */
    static Skin dark() {
        return of(current.stage, false);
    }

    /** The chosen home style and mode: the same for every screen but the ones that are always dark. */
    static Skin forActivity(Activity activity) {
        return of(HomeSwitch.showsStage(activity), !ALWAYS_DARK.contains(activity.getClass()) && Mode.isLight(activity));
    }

    /** Terminals, a computer's screen, and viewers and cameras, whose picture wants a dark surround. */
    private static final java.util.Set<Class<?>> ALWAYS_DARK = new java.util.HashSet<>(java.util.Arrays.asList(
            TerminalActivity.class, DevTerminalActivity.class, DocsShellActivity.class, DevScreenActivity.class,
            ArtViewerActivity.class, VaultImageViewerActivity.class, PhotoCropActivity.class, QrScanActivity.class,
            ViewerActivity.class, ArtSlideshowActivity.class));
}
