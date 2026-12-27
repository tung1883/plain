package com.plainphone.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/** Plays one recording full screen; the player itself is {@link RecorderPlayerView}, which a Stage window also hosts. */
public class RecordingPlayerActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(new RecorderPlayerView(this, getIntent().getStringExtra("recId"),
                getIntent().getStringExtra("docId"), getIntent().getStringExtra("name"),
                getIntent().getStringExtra("format"), false, this::finish));
    }
}
