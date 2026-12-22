package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.WindowManager;

/** Notification access in a Stage window. */
final class NotifPanel implements PanelContent {

    private Activity activity;
    private NotifView view;

    @Override public String kind() { return "notifs"; }
    @Override public String title() { return "Notifications"; }

    @Override
    public View onCreate(Context ctx) {
        activity = (Activity) ctx;
        view = new NotifView(activity);
        return view;
    }

    @Override public void onShow() { secure(true); view.onShown(); }
    @Override public void onFocus() { view.onShown(); }
    @Override public void onHide() { secure(false); }
    @Override public void onLeave() { secure(false); }
    @Override public void onClose() { secure(false); }

    private void secure(boolean on) {
        if (activity == null) return;
        if (on) activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
