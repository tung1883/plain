package com.plainphone.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.List;

/**
 * A recorder window: the full home Recorder section, in a panel. A take runs inline above the
 * list ({@link RecordingSurface}), so recording never leaves the workspace.
 */
final class RecorderPanel extends PluginPanel implements StageLight {

    static final int REQ_MIC = 7702;

    private RecordingSurface take;
    private RecorderPlayerView player;
    /** The recordings that existed when the take began, so only what it made is touched afterwards. */
    private java.util.Set<String> before = new java.util.HashSet<>();
    private boolean beginAfterMic;

    @Override public String kind() { return "recorder"; }
    @Override public String title() { return "Recorder"; }
    @Override HomeMode section() { return HomeMode.RECORDER; }
    @Override Class<?> settingsPage() { return RecorderSettingsActivity.class; }

    @Override void renderNormal(List<Object> rows) { RecorderSection.render(this, rows); }
    @Override void renderSelectionRows(List<Object> rows) { RecorderSection.renderSelection(this, rows); }
    @Override String selectionIdOf(Object payload) { return RecorderSection.selectionId(payload); }

    @Override
    void afterRoot() {
        // Take surface goes on top of the column (hidden until a take starts), above the bar and list.
        take = new RecordingSurface(ctx, this::onTakeDone);
        int pad = (int) (ctx.getResources().getDisplayMetrics().density * 16);
        take.setPadding(pad, pad, pad, pad);
        take.setVisibility(View.GONE);
        ((LinearLayout) list.getParent()).addView(take, 0, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** The take surface keeps its dark dials, on a panel of its own. */
    @Override
    public void useLightWindow() {
        take.setBackgroundColor(0xFFF1F2F8);
        take.setLight(true);
    }

    /** "+ New recording" or the live card: show the take here instead of opening a screen. */
    @Override
    public void startTake() {
        if (activity().checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            beginAfterMic = true;
            activity().requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        showTake();
    }

    /** Routed from {@link WorkspaceActivity} when the mic permission prompt returns. */
    void onMicResult(boolean granted) {
        if (!beginAfterMic) return;
        beginAfterMic = false;
        if (granted) showTake();
        else Toast.makeText(ctx, "plainphone needs microphone access to record.", Toast.LENGTH_SHORT).show();
    }

    /** Stage: play a recording inside the window, over the list. */
    @Override
    public boolean openRecordingInline(String id) {
        if (!Skin.cur().stage) return false;
        closePlayer();
        String[] a = RecorderSection.playerArgs(activity(), id);
        player = new RecorderPlayerView(activity(), a[0], a[1], a[2], a[3], true, this::closePlayer);
        player.setBackgroundColor(0xFFF1F2F8);
        root.addView(player, new android.widget.FrameLayout.LayoutParams(-1, -1));
        return true;
    }

    private void closePlayer() {
        if (player != null) {
            root.removeView(player);
            player = null;
            refresh();
        }
    }

    private void showTake() {
        before = new java.util.HashSet<>();
        for (Recording r : Recorder.all(ctx)) before.add(r.id);
        take.setVisibility(View.VISIBLE);
        if (takeRunning()) take.attach();
        else take.begin();
    }

    private boolean takeRunning() {
        return RecorderService.isActive(ctx) && "recording".equals(RecorderService.activeDetail());
    }

    @Override public void onShow() {
        super.onShow();
        if (takeRunning()) showTake(); // a take started elsewhere (home, notification) stays visible
    }

    @Override public void onLeave() {
        closePlayer();
        super.onLeave();
        if (take != null) take.release();
    }

    @Override public void onClose() {
        super.onClose();
        if (take != null) take.release();
    }

    private void onTakeDone() {
        if (take.wasDiscarded()) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                for (Recording r : Recorder.all(ctx)) if (!before.contains(r.id)) Recorder.deleteLocal(ctx, r);
                refresh();
            }, 1200);
        }
        java.util.List<Long> marks = take.wasDiscarded() ? new java.util.ArrayList<>() : take.marks();
        if (!marks.isEmpty()) {
            // The service saves the take a moment later; hang the flags on the newest recording then.
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                Recording newest = null;
                for (Recording r : Recorder.all(ctx)) if (!before.contains(r.id) && (newest == null || r.createdAt > newest.createdAt)) newest = r;
                if (newest == null) return;
                StringBuilder sb = new StringBuilder();
                for (long ms : marks) sb.append(sb.length() == 0 ? "" : ",").append(ms);
                ctx.getSharedPreferences("recorder_marks", Context.MODE_PRIVATE).edit()
                        .putString("bm_" + newest.id, sb.toString()).apply();
            }, 1200);
        }
        take.release();
        take.setVisibility(View.GONE);
        RecorderSection.suppressCard();
        refresh();
        // The service persists the take asynchronously; re-list once it lands (as stopActive does).
        new Handler(Looper.getMainLooper()).postDelayed(this::refresh, 400);
    }
}
