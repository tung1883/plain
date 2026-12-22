package com.plainphone.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/** Notification access as a full screen. Hidden from screenshots: it shows message text. */
public class NotifActivity extends Activity {

    private static final int REQ_UNLOCK = 1;
    private NotifView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        view = new NotifView(this);
        UiKit.screen(this, "Notifications", view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (FeatureUi.gateIfLocked(this, Lock.NOTIFS, REQ_UNLOCK)) return;
        view.onShown();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_UNLOCK && resultCode != RESULT_OK) finish();
    }
}
