package com.plainphone.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/** The authenticator as a full screen (Minimal home, or opened from search). */
public class AuthActivity extends Activity {

    private static final int REQ_UNLOCK = 1;
    private AuthView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Codes must not end up in screenshots or the recents thumbnail.
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        view = new AuthView(this);
        UiKit.screen(this, "Authenticator", view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (FeatureUi.gateIfLocked(this, Lock.CODES, REQ_UNLOCK)) return;
        view.onShown();
    }

    @Override
    protected void onPause() {
        super.onPause();
        view.onHidden();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_UNLOCK && resultCode != RESULT_OK) finish();
    }
}
