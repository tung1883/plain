package com.plainphone.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.view.WindowManager;

import java.util.List;

/** Draws one sketch note full screen, for the Minimal home (Stage edits sketches in its Notes window). */
public class SketchActivity extends Activity {

    private final Handler save = new Handler(Looper.getMainLooper());
    private SketchEditor editor;
    private String noteId;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        noteId = getIntent().getStringExtra("noteId");
        Note n = Note.findById(Config.getNotes(this), noteId);
        if (n == null || !n.isSketch()) { finish(); return; }
        editor = new SketchEditor(this, n.title(), n.sketch, () -> {
            save.removeCallbacksAndMessages(null);
            save.postDelayed(this::persist, 400);
        }, this::finish);
        editor.setFitsSystemWindows(true);
        setContentView(editor, new ViewGroup.LayoutParams(-1, -1));
    }

    private void persist() {
        if (editor == null) return;
        List<Note> all = Config.getNotes(this);
        Note n = Note.findById(all, noteId);
        if (n == null) return;
        n.sketch = editor.json();
        n.updatedAt = System.currentTimeMillis();
        Config.setNotes(this, all);
    }

    @Override
    protected void onPause() {
        save.removeCallbacksAndMessages(null);
        persist();
        super.onPause();
    }
}
