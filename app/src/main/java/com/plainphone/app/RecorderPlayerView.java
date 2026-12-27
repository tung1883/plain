package com.plainphone.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Plays one recording. The {@link android.media.MediaPlayer} lives in
 * {@link RecorderService}, so playback keeps going — with lock-screen and shade
 * controls — after this screen is gone. A vaulted recording plays through
 * screen-off; it only pauses when the vault actually locks, and resumes on unlock.
 */
final class RecorderPlayerView extends FrameLayout {

    private Typeface font;
    private String recId;
    private String docId;
    private String name;
    private String format;

    private RecorderService svc;
    private boolean bound;
    private String shownKey;

    private WaveformView wave;
    private TextView playBtn;
    private TextView elapsed;
    private TextView total;
    private TextView meta;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progress = new Runnable() {
        @Override
        public void run() {
            if (svc == null) return;
            if (!svc.playbackActive()) {
                onClose.run();
                return;
            }
            String key = svc.currentKey();
            if (!key.isEmpty() && !key.equals(shownKey)) {
                shownKey = key;
                buildUi();                     // first frame, or the queue advanced
            }
            if (shownKey == null) {
                handler.postDelayed(this, 60);
                return;
            }
            int dur = Math.max(1, svc.duration());
            int pos = svc.position();
            wave.setProgress(pos / (float) dur);
            elapsed.setText(fmt(pos));
            total.setText(fmt(svc.duration()));
            playBtn.setText(svc.isPlayingNow() ? "❚❚" : "▶");
            meta.setText(svc.vaultPaused()
                    ? "Vault locked - unlock to resume"
                    : metaLine());
            handler.postDelayed(this, 60);
        }
    };

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName n, IBinder service) {
            svc = ((RecorderService.LocalBinder) service).service();
            bound = true;
            if (svc.recording()) {
                Toast.makeText(host,
                        "Stop the recording first", Toast.LENGTH_SHORT).show();
                onClose.run();
                return;
            }
            handler.post(progress);
        }

        @Override
        public void onServiceDisconnected(ComponentName n) {
            svc = null;
            bound = false;
        }
    };

    private final Activity host;
    private final Runnable onClose;
    private final boolean inWindow;
    /** Colours: a Stage window's when played inside one, otherwise the screen's. */
    private final int INK, DIM, CARD, EDGE, SOFT, BG, HAIR;

    /** {@code onClose} runs when playback ends or the back arrow is tapped. */
    RecorderPlayerView(Activity host, String recId, String docId, String name, String format,
                       boolean inWindow, Runnable onClose) {
        super(host);
        this.host = host;
        this.onClose = onClose;
        this.inWindow = inWindow;
        StagePalette window = StagePalette.cur();
        INK = inWindow ? window.ink : Skin.cur().ink;
        DIM = inWindow ? window.dim : Skin.cur().dim;
        CARD = inWindow ? window.box : Skin.cur().card;
        EDGE = inWindow ? window.edge : Skin.cur().outline;
        SOFT = inWindow ? window.soft : Skin.cur().press;
        BG = inWindow ? window.page : Skin.cur().bg;
        HAIR = inWindow ? window.hair : Skin.cur().hair;
        font = Fonts.current(host);
        this.recId = recId;
        this.docId = docId;
        this.name = name;
        this.format = format == null ? "m4a" : format;

        if (docId == null && recId == null) { onClose.run(); return; }
        if (docId != null && !VaultSession.get().isUnlocked()) { onClose.run(); return; }

        boolean alreadyPlayingThis = RecorderService.isActive(host)
                && "playing a recording".equals(RecorderService.activeDetail())
                && java.util.Objects.equals(RecorderService.activePlayRecId(), recId)
                && java.util.Objects.equals(RecorderService.activePlayDocId(), docId);
        if (!alreadyPlayingThis) {
            RecorderService.startPlayback(host, recId, docId, this.name, this.format);
        }
        host.bindService(new Intent(host, RecorderService.class), conn, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(progress);
        if (bound) {
            try {
                host.unbindService(conn);
            } catch (IllegalArgumentException ignored) {
            }
            bound = false;
        }
    }

    private Recording recording() {
        return recId == null ? null : Recording.findById(Recorder.all(host), recId);
    }

    /** Stage: a back arrow, the title, and a pencil to rename. */
    private LinearLayout playerHeader(String title) {
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(UiKit.dp(host, 6), UiKit.dp(host, 6), UiKit.dp(host, 6), UiKit.dp(host, 2));
        bar.addView(StageViews.iconButton(host, StageIcon.BACK, INK, 20, "Back", onClose),
                new LinearLayout.LayoutParams(UiKit.dp(host, 44), UiKit.dp(host, 44)));
        TextView t = StageViews.line(host, title, 16, INK, 700);
        bar.addView(t, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        if (recording() != null) {
            bar.addView(StageViews.iconButton(host, StageIcon.PENCIL, INK, 17, "Rename", () ->
                    UiKit.textPrompt(host, "Rename recording", recording().displayName(), "Save", n -> {
                        Recorder.rename(host, recId, n);
                        t.setText(n);
                    })), new LinearLayout.LayoutParams(UiKit.dp(host, 40), UiKit.dp(host, 40)));
        }
        return bar;
    }

    private TextView chip(String label, String icon, boolean danger, Runnable run) {
        int ink = danger ? 0xFFD83A4A : INK;
        TextView t = StageViews.text(host, label, 12.5f, ink, 700);
        t.setGravity(Gravity.CENTER);
        t.setPadding(UiKit.dp(host, 4), UiKit.dp(host, 10), UiKit.dp(host, 4), UiKit.dp(host, 10));
        t.setBackground(StageViews.pressable(host, SOFT, EDGE, 15));
        t.setOnClickListener(v -> run.run());
        t.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = UiKit.dp(host, 8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Trim, Share, To Vault and Delete under the tabs. */
    private void addActions(LinearLayout content) {
        Recording rec = recording();
        // One row, the buttons sharing its whole width equally.
        LinearLayout flow = new LinearLayout(host);
        flow.setPadding(0, UiKit.dp(host, 10), 0, UiKit.dp(host, 4));
        if (rec != null) {
            flow.addView(chip("Trim", null, false, () -> StageMenu.show(flow, new String[]{"Cut before this point", "Cut after this point"}, i -> trim(rec, i == 0))));
            flow.addView(chip("Share", null, false, () -> {
                java.io.File f = Recorder.fileFor(host, rec);
                if (f.isFile()) Sharing.sendFiles(host, java.util.Collections.singletonList(
                        PlainFileProvider.uriFor(host.getPackageName() + ".files", f)), "audio/*", "Send recording");
            }));
            flow.addView(chip("To Vault", null, false, () -> {
                if (!VaultSession.get().isUnlocked()) { Toast.makeText(host, "Unlock the vault first.", Toast.LENGTH_SHORT).show(); return; }
                if (svc != null) svc.stop();
                SectionJobs.startRecorderToVault(host, java.util.Collections.singletonList(rec.id));
                Toast.makeText(host, "Move queued", Toast.LENGTH_SHORT).show();
                onClose.run();
            }));
        }
        flow.addView(chip("Delete", null, true, () -> VaultUi.confirm(host, "Delete this recording?", null, "Delete", () -> {
            if (svc != null) svc.stop();
            if (rec != null) Recorder.deleteLocal(host, rec);
            else if (docId != null) Recorder.deleteVaultRecording(host, Recorder.idOfDoc(docId));
            onClose.run();
        }, "Cancel", null)));
        if (flow.getChildCount() > 0) ((LinearLayout.LayoutParams) flow.getChildAt(flow.getChildCount() - 1).getLayoutParams()).rightMargin = 0;
        content.addView(flow, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Keep the part of the recording after (or before) where the player is, as a new recording. */
    private void trim(Recording rec, boolean cutBefore) {
        if (svc == null || svc.duration() <= 0) return;
        long at = svc.position() * 1000L, end = svc.duration() * 1000L;
        java.io.File in = Recorder.fileFor(host, rec);
        Recording out = Recording.create(rec.displayName() + (cutBefore ? " (from " : " (to ") + fmt(svc.position()) + ")",
                rec.format, rec.sampleRate, (cutBefore ? end - at : at) / 1000, "");
        Toast.makeText(host, "Trimming…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok = RecorderMerge.trim(in, Recorder.fileFor(host, out), cutBefore ? at : 0, cutBefore ? end : at);
            host.runOnUiThread(() -> {
                if (ok) { Recorder.add(host, out); Toast.makeText(host, "Saved as a new recording", Toast.LENGTH_SHORT).show(); }
                else { Recorder.fileFor(host, out).delete(); Toast.makeText(host, "Could not trim this one.", Toast.LENGTH_LONG).show(); }
            });
        }).start();
    }

    private String metaLine() {
        String m = svc != null ? svc.playMeta() : "";
        return m == null ? "" : m;
    }

    private void buildUi() {
        String title = svc != null && svc.playName() != null ? svc.playName()
                : (name == null || name.isEmpty() ? "Recording" : name);

        LinearLayout outer = new LinearLayout(host);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        LinearLayout headerBar = Skin.cur().stage ? playerHeader(title) : UiKit.header(host, title);
        TextView stopBtn = new TextView(host);
        stopBtn.setText("■");
        stopBtn.setTextColor(Tone.text(0xFFE84C3D));
        stopBtn.setTextSize(18);
        stopBtn.setTypeface(font);
        stopBtn.setGravity(Gravity.CENTER);
        stopBtn.setContentDescription("Stop playback");
        stopBtn.setOnClickListener(v -> {
            if (svc != null) svc.stop();
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                UiKit.dp(host, 44), LinearLayout.LayoutParams.MATCH_PARENT);
        sp.rightMargin = UiKit.dp(host, 8);
        headerBar.addView(stopBtn, sp);
        outer.addView(headerBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        View hair = new View(host);
        hair.setBackgroundColor(HAIR);
        outer.addView(hair, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1));

        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(BG);
        content.setPadding(48, 24, 48, 44);
        outer.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        meta = new TextView(host);
        meta.setText(metaLine());
        meta.setTextColor(Tone.text(0xFF7C7C7C));
        meta.setTextSize(11);
        meta.setTypeface(font);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.topMargin = 4;
        content.addView(meta, mp);

        playBtn = new TextView(host);
        playBtn.setText("❚❚");
        playBtn.setTextColor(Tone.text(Color.WHITE));
        playBtn.setTextSize(30);
        playBtn.setTypeface(font);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setOnClickListener(v -> {
            if (svc != null) svc.playToggle();
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        pp.gravity = Gravity.CENTER;
        content.addView(playBtn, pp);

        wave = new WaveformView(host);
        int[] envelope = svc != null ? svc.playEnvelope() : new int[0];
        wave.setEnvelope(envelope != null && envelope.length > 0 ? envelope : placeholderEnvelope());
        wave.setOnSeek(f -> {
            if (svc != null) svc.playSeekFraction(f);
        });
        content.addView(wave, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (host.getResources().getDisplayMetrics().density * 84)));

        LinearLayout times = new LinearLayout(host);
        times.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.topMargin = 8;
        elapsed = smallTime("0:00");
        total = smallTime("0:00");
        total.setGravity(Gravity.END);
        times.addView(elapsed, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        times.addView(total, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(times, tp);

        if (Skin.cur().stage) arrangeForStage(outer, content, times);
        removeAllViews();
        addView(outer, new LayoutParams(-1, -1));
    }

    /** Stage: the waveform on glass at the top, the times large, and a round play button under them. */
    private void arrangeForStage(LinearLayout outer, LinearLayout content, LinearLayout times) {
        if (!inWindow) outer.setFitsSystemWindows(true);
        int gap = UiKit.dp(host, 14);
        content.setPadding(gap, gap / 2, gap, gap);
        content.removeView(playBtn);
        meta.setTextColor(DIM);
        meta.setTextSize(12);
        meta.setTypeface(StageUi.font(host, 600));
        meta.setPadding(0, 0, 0, gap / 2);
        wave.setBackground(StageUi.glass(host, CARD, EDGE, 16));
        wave.setPadding(gap, gap / 2, gap, gap / 2);
        wave.getLayoutParams().height = UiKit.dp(host, 130);
        for (int i = 0; i < times.getChildCount(); i++) {
            TextView t = (TextView) times.getChildAt(i);
            t.setTextSize(i == 0 ? 28 : 14);
            t.setTextColor(i == 0 ? INK : DIM);
            t.setTypeface(StageUi.mono(host, 700));
        }
        playBtn.setTextSize(24);
        playBtn.setBackground(StageViews.pressable(host, StageUi.VIOLET, StageUi.VIOLET, 30));
        LinearLayout transport = new LinearLayout(host);
        transport.setGravity(Gravity.CENTER);
        transport.addView(roundText(speedLabel(), 13, v -> {
            float[] steps = {1f, 1.5f, 2f, 0.75f};
            speedIndex = (speedIndex + 1) % steps.length;
            if (svc != null) svc.playSpeed(steps[speedIndex]);
            ((TextView) v).setText(speedLabel());
        }), tp(52, 38, 0));
        transport.addView(roundText("−10", 12, v -> { if (svc != null) svc.playSeekBy(-10000); }), tp(46, 46, 10));
        transport.addView(playBtn, tp(66, 66, 10));
        transport.addView(roundText("+10", 12, v -> { if (svc != null) svc.playSeekBy(10000); }), tp(46, 46, 10));
        transport.addView(roundText("⚑", 15, v -> addBookmark()), tp(42, 38, 10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
        p.topMargin = UiKit.dp(host, 16);
        content.addView(transport, p);
        addTabs(content, gap);
    }

    private int speedIndex;

    private String speedLabel() {
        return new String[]{"1×", "1.5×", "2×", "0.75×"}[speedIndex];
    }

    private LinearLayout.LayoutParams tp(int w, int h, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(UiKit.dp(host, w), UiKit.dp(host, h));
        p.leftMargin = UiKit.dp(host, left);
        return p;
    }

    private TextView roundText(String s, float sp, View.OnClickListener click) {
        TextView t = StageViews.text(host, s, sp, INK, 700);
        t.setGravity(Gravity.CENTER);
        t.setBackground(StageViews.pressable(host, SOFT, EDGE, 23));
        t.setOnClickListener(click);
        return t;
    }

    private String bookmarkKey() { return "bm_" + (recId != null ? recId : String.valueOf(docId)); }

    private java.util.List<Integer> bookmarks() {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        String raw = host.getSharedPreferences("recorder_marks", Context.MODE_PRIVATE).getString(bookmarkKey(), "");
        for (String part : raw.split(",")) {
            try { if (!part.isEmpty()) out.add(Integer.parseInt(part)); } catch (NumberFormatException ignored) { }
        }
        java.util.Collections.sort(out);
        return out;
    }

    private void addBookmark() {
        if (svc == null) return;
        java.util.List<Integer> all = bookmarks();
        all.add(svc.position());
        StringBuilder sb = new StringBuilder();
        for (int ms : all) sb.append(sb.length() == 0 ? "" : ",").append(ms);
        host.getSharedPreferences("recorder_marks", Context.MODE_PRIVATE).edit().putString(bookmarkKey(), sb.toString()).apply();
        Toast.makeText(host, "Bookmark at " + fmt(svc.position()), Toast.LENGTH_SHORT).show();
        if (tabBody != null) showTab(tabIndex);
    }

    private LinearLayout tabBody;
    private int tabIndex;
    private LinearLayout tabRow;

    /** Bookmarks and Info under the controls. */
    private void addTabs(LinearLayout content, int gap) {
        tabRow = new LinearLayout(host);
        tabRow.setBackground(StageUi.glass(host, CARD, EDGE, 12));
        tabRow.setPadding(UiKit.dp(host, 3), UiKit.dp(host, 3), UiKit.dp(host, 3), UiKit.dp(host, 3));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
        rp.topMargin = UiKit.dp(host, 16);
        content.addView(tabRow, rp);
        tabBody = new LinearLayout(host);
        tabBody.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView scroll = new android.widget.ScrollView(host);
        scroll.addView(tabBody);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f);
        bp.topMargin = UiKit.dp(host, 8);
        content.addView(scroll, bp);
        showTab(0);
        addActions(content);
    }

    private void showTab(int index) {
        tabIndex = index;
        tabRow.removeAllViews();
        String[] names = {"Bookmarks", "Info"};
        for (int i = 0; i < names.length; i++) {
            final int at = i;
            TextView t = StageViews.text(host, names[i], 12.5f, i == index ? 0xFFFFFFFF : INK, 700);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, UiKit.dp(host, 8), 0, UiKit.dp(host, 8));
            if (i == index) t.setBackground(StageViews.pressable(host, StageUi.VIOLET, StageUi.VIOLET, 9));
            t.setOnClickListener(v -> showTab(at));
            tabRow.addView(t, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        }
        tabBody.removeAllViews();
        if (index == 0) {
            java.util.List<Integer> marks = bookmarks();
            if (marks.isEmpty()) tabBody.addView(StageViews.text(host, "Tap ⚑ while playing to mark a moment.", 13, DIM, 500));
            for (int ms : marks) {
                TextView row = StageViews.text(host, "⚑  " + fmt(ms), 14.5f, INK, 600);
                row.setPadding(0, UiKit.dp(host, 10), 0, UiKit.dp(host, 10));
                row.setOnClickListener(v -> {
                    if (svc != null && svc.duration() > 0) svc.playSeekFraction(ms / (float) svc.duration());
                });
                tabBody.addView(row);
            }
        } else {
            String[] kv = {"Length", svc != null ? fmt(svc.duration()) : "", "Details", metaLine()};
            for (int i = 0; i < kv.length; i += 2) {
                LinearLayout line = new LinearLayout(host);
                line.setPadding(0, UiKit.dp(host, 8), 0, UiKit.dp(host, 8));
                line.addView(StageViews.text(host, kv[i], 13, DIM, 600), new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
                line.addView(StageViews.text(host, kv[i + 1], 13, INK, 600));
                tabBody.addView(line);
            }
        }
    }

    private TextView smallTime(String s) {
        TextView t = new TextView(host);
        t.setText(s);
        t.setTextColor(Tone.text(0xFF8A8A8A));
        t.setTextSize(11);
        t.setTypeface(font);
        return t;
    }

    private static int[] placeholderEnvelope() {
        int[] out = new int[60];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) (30 + 25 * Math.abs(Math.sin(i * 0.5)));
        }
        return out;
    }

    private static String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60);
    }
}
