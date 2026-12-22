package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.WindowManager;

/** The authenticator in a Stage window. The workspace window is hidden from screenshots while it is open. */
final class AuthPanel implements PanelContent {

    private Activity activity;
    private AuthView view;

    @Override public String kind() { return "auth"; }
    @Override public String title() { return "Authenticator"; }

    @Override
    public View onCreate(Context ctx) {
        activity = (Activity) ctx;
        view = new AuthView(activity);
        return view;
    }

    @Override public void onShow() { secure(true); view.onShown(); }
    @Override public void onFocus() { view.onShown(); }
    @Override public void onHide() { secure(false); view.onHidden(); }
    @Override public void onLeave() { secure(false); view.onHidden(); }
    @Override public void onClose() { secure(false); view.onHidden(); }

    private void secure(boolean on) {
        if (activity == null) return;
        if (on) activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
