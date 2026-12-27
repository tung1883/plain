package com.plainphone.app;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.os.ParcelFileDescriptor;

/**
 * The plain black wallpaper set on first run.
 *
 * <p>It used to be 2x2 pixels. Samsung's system UI filters the wallpaper on four threads and gives each
 * {@code (height + 3) / 4} rows, so an image 1, 2 or 5 rows high is written past its end and the system UI
 * crashes some time later, which drops the user on the lock screen. Phones that still have the old one
 * get the new one; a wallpaper the user chose is left alone.
 */
final class BlackWallpaper {

    static final int SIZE = 256;
    private static final int OLD_SIZE = 2;

    private static final String SET = "wallpaper_set";
    private static final String REPLACED = "wallpaper_enlarged";

    private BlackWallpaper() { }

    /**
     * Replaces the old wallpaper, or sets one for the first time if {@code first}, when that is still to do.
     * Stage draws a wallpaper of its own, so it only replaces.
     */
    static void ensure(Context context, boolean first) {
        Context app = context.getApplicationContext();
        new Thread(() -> run(app, first)).start();
    }

    private static synchronized void run(Context context, boolean first) {
        SharedPreferences prefs = context.getSharedPreferences("plain", Context.MODE_PRIVATE);
        if (prefs.getBoolean(REPLACED, false) || !first && !prefs.getBoolean(SET, false)) return;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context);
            int which = prefs.getBoolean(SET, false)
                    ? ours(wm) : WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK;
            if (which != 0) {
                Bitmap black = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
                black.eraseColor(Color.BLACK);
                wm.setBitmap(black, null, true, which);
            }
            prefs.edit().putBoolean(SET, true).putBoolean(REPLACED, true).apply();
        } catch (Exception ignored) {
            // Tried again on the next start.
        }
    }

    /** The screens that show a wallpaper of Plain's, as WallpaperManager flags. */
    private static int ours(WallpaperManager wm) throws Exception {
        if (wm.getWallpaperInfo() != null) return 0;   // a live wallpaper, so the user's own
        Boolean home = isOurs(wm, WallpaperManager.FLAG_SYSTEM);
        Boolean lock = isOurs(wm, WallpaperManager.FLAG_LOCK);
        if (lock == null) lock = home;   // none of its own: it shows the home screen's
        return (Boolean.TRUE.equals(home) ? WallpaperManager.FLAG_SYSTEM : 0)
                | (Boolean.TRUE.equals(lock) ? WallpaperManager.FLAG_LOCK : 0);
    }

    /** Whether that screen's wallpaper is the 2x2 one or all black; null if it has none of its own. */
    private static Boolean isOurs(WallpaperManager wm, int which) throws Exception {
        try (ParcelFileDescriptor file = wm.getWallpaperFile(which)) {
            if (file == null) return null;
            BitmapFactory.Options size = new BitmapFactory.Options();
            size.inJustDecodeBounds = true;
            BitmapFactory.decodeFileDescriptor(file.getFileDescriptor(), null, size);
            if (size.outWidth == OLD_SIZE && size.outHeight == OLD_SIZE) return true;
        } catch (SecurityException noFileAccess) {
            // Its size cannot be read; the colours below can.
        }
        // Swapping one all-black picture for another changes nothing for the user.
        if (Build.VERSION.SDK_INT < 27) return false;
        WallpaperColors colors = wm.getWallpaperColors(which);
        if (colors == null) return null;
        return colors.getSecondaryColor() == null && colors.getPrimaryColor().toArgb() == Color.BLACK;
    }
}
