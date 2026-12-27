package com.plainphone.app;

import android.content.Context;
import android.content.res.Configuration;

/** Whether the app is drawn light or dark: a fixed choice, or whatever the phone is set to. */
enum Mode {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    final String label;

    Mode(String label) {
        this.label = label;
    }

    /** The stored name back to a mode; anything unknown follows the phone. */
    static Mode parse(String stored) {
        for (Mode m : values()) if (m.name().equals(stored)) return m;
        return SYSTEM;
    }

    static boolean isLight(Context context) {
        int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return Config.getMode(context).light(night == Configuration.UI_MODE_NIGHT_YES);
    }

    boolean light(boolean phoneIsDark) {
        return this == LIGHT || this == SYSTEM && !phoneIsDark;
    }
}
