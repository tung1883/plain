package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.ComponentName;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * The take UI: timer, waveform, Pause/Resume, Stop. Shown full-screen by {@link RecordActivity}
 * and inline in the Recorder workspace window ({@link RecorderPanel}). The capture lives in
 * {@link RecorderService}; this view only binds to it and polls it.
 */
final class RecordingSurface extends LinearLayout {

    interface Listener {
        /** The take is over: Stop was tapped, or the service ended it. */
        void onDone();
    }

    private final Context ctx;
    private final Listener listener;
    private final Typeface font;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView timeView;
    private TextView sub;
    private Button pauseBtn;
    private WaveformView wave;

    private RecorderService svc;
    private boolean bound;
    private boolean uiBuilt;
    private long boundAt;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (svc == null) return;
            if (!svc.recording()) {
                if (SystemClock.uptimeMillis() - boundAt > 2500) {
                    listener.onDone();
                    return;
                }
                handler.postDelayed(this, 80);
                return;
            }
            if (!uiBuilt) buildRecordingUi();
            if (Skin.cur().stage) {
                long ms = svc.recElapsedMs();
                timeView.setText(fmt(ms) + "." + (ms / 100) % 10);
                if (levelFill != null) {
                    ViewGroup.LayoutParams lp = levelFill.getLayoutParams();
                    int full = ((View) levelFill.getParent()).getWidth();
                    lp.width = svc.recPaused() ? 0 : Math.round(full * Math.min(1f, svc.recLevel() / 100f));
                    levelFill.setLayoutParams(lp);
                }
            } else {
                timeView.setText(fmt(svc.recElapsedMs()));
            }
            boolean paused = svc.recPaused();
            if (!paused) wave.pushLevel(svc.recLevel());
            if (pauseBtn != null) pauseBtn.setText(paused ? "Resume" : "Pause");
            if (stagePause != null) stagePause.setText(paused ? "▶" : "❚❚");
            sub.setText(paused ? "Paused" : (Skin.cur().stage ? "● RECORDING" : "Recording…"));
            if (Skin.cur().stage) {
                sub.setTextColor(paused ? 0xFF8A94A6 : 0xFFFF6B6B);
                sub.setAlpha(paused ? 1f : (SystemClock.uptimeMillis() / 500) % 2 == 0 ? 1f : 0.35f);
            }
            handler.postDelayed(this, 60);
        }
    };

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            svc = ((RecorderService.LocalBinder) service).service();
            boundAt = SystemClock.uptimeMillis();
            handler.post(tick);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            svc = null;
        }
    };

    RecordingSurface(Context ctx, Listener listener) {
        super(ctx);
        this.ctx = ctx;
        this.listener = listener;
        this.font = Fonts.current(ctx);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
    }

    /** Start a new take (mic permission must already be granted) and attach to it. */
    void begin() {
        RecorderService.startRecording(ctx);
        attach();
    }

    /** Attach to a take already running in the service. Safe to call twice. */
    void attach() {
        if (bound) return;
        bound = ctx.bindService(new Intent(ctx, RecorderService.class), conn, Context.BIND_AUTO_CREATE);
    }

    /** Detach and stop polling. The service keeps recording. */
    void release() {
        handler.removeCallbacks(tick);
        if (bound) {
            try {
                ctx.unbindService(conn);
            } catch (IllegalArgumentException ignored) {
            }
            bound = false;
        }
        svc = null;
    }

    private void stop() {
        if (svc != null) svc.recStop();
        listener.onDone();
    }

    private void buildRecordingUi() {
        removeAllViews();
        setGravity(Gravity.CENTER);
        uiBuilt = true;
        float density = ctx.getResources().getDisplayMetrics().density;

        TextView fmt = new TextView(ctx);
        String format = svc.recFormat() != null ? svc.recFormat() : Config.getRecorderFormat(ctx);
        int rate = svc.recSampleRate() > 0 ? svc.recSampleRate() : Config.getRecorderSampleRate(ctx);
        String label = format + " · " + rate + " Hz";
        if (Config.isRecorderNoiseReduction(ctx)) label += " · NR";
        fmt.setText(label.toUpperCase(Locale.US));
        fmt.setTextColor(0xFF666666);
        fmt.setTextSize(11);
        fmt.setTypeface(font);
        fmt.setLetterSpacing(0.1f);
        fmt.setGravity(Gravity.CENTER);
        addView(fmt);

        timeView = new TextView(ctx);
        timeView.setText("0:00");
        timeView.setTextColor(ink());
        timeView.setTextSize(44);
        timeView.setTypeface(font);
        timeView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.topMargin = 28;
        tp.bottomMargin = 28;
        addView(timeView, tp);

        wave = new WaveformView(ctx);
        if (light) wave.setColors(0xFFD83A4A, 0x33283250, 0xFF1B2030);
        addView(wave, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (density * 76)));

        sub = new TextView(ctx);
        sub.setText("Recording…");
        sub.setTextColor(0xFF8A8A8A);
        sub.setTextSize(12);
        sub.setTypeface(font);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = 20;
        addView(sub, sp);

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = 36;
        addView(buttons, bp);

        if (Skin.cur().stage) {
            buildStageButtons(buttons);
            return;
        }
        pauseBtn = new Button(ctx);
        pauseBtn.setText("Pause");
        UiKit.style(ctx, pauseBtn);
        pauseBtn.setOnClickListener(v -> {
            if (svc != null) svc.recTogglePause();
        });
        buttons.addView(pauseBtn);

        Button stopBtn = new Button(ctx);
        stopBtn.setText("Stop");
        UiKit.style(ctx, stopBtn);
        stopBtn.setOnClickListener(v -> stop());
        LinearLayout.LayoutParams stopParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stopParams.leftMargin = 20;
        buttons.addView(stopBtn, stopParams);
    }

    /** The moments flagged during this take, in milliseconds. */
    java.util.List<Long> marks() { return new java.util.ArrayList<>(flagged); }

    private boolean light;

    /** Draw for a pale Stage window: dark text, a red waveform, quiet grey buttons. */
    void setLight(boolean on) {
        light = on;
        if (uiBuilt) { uiBuilt = false; flagged.clear(); }
    }

    private int ink() { return light ? 0xFF1B2030 : 0xFFFFFFFF; }
    private int soft() { return light ? 0x14283250 : 0x33FFFFFF; }
    private int edge() { return light ? 0x24283250 : 0x40FFFFFF; }

    private View levelFill;
    private boolean discarded;

    boolean wasDiscarded() { return discarded; }

    private TextView stagePause;
    private TextView marks;
    private final java.util.List<Long> flagged = new java.util.ArrayList<>();

    /** Stage: a flag, a big red Stop and Pause, all round and flat. */
    private void buildStageButtons(LinearLayout buttons) {
        pauseBtn = null;
        TextView flag = round("⚑", 16, 0xFF283250, 46, false, v -> {
            if (svc == null) return;
            flagged.add(svc.recElapsedMs());
            StringBuilder sb = new StringBuilder();
            for (long ms : flagged) sb.append(sb.length() == 0 ? "⚑ " : "     ⚑ ").append(fmt(ms));
            marks.setText(sb);
            marks.setTextColor(ink());
        });
        TextView stop = round("■", 24, 0xFFFFFFFF, 68, true, v -> stop());
        stagePause = round("❚❚", 15, 0xFF283250, 46, false, v -> {
            if (svc != null) svc.recTogglePause();
        });
        buttons.addView(flag, size(46, 0));
        buttons.addView(stop, size(68, 22));
        buttons.addView(stagePause, size(46, 22));
        // the input level, under the waveform
        LinearLayout track = new LinearLayout(ctx);
        track.setBackground(StageUi.glass(ctx, soft(), 0x00000000, 4));
        levelFill = new View(ctx);
        levelFill.setBackground(StageUi.glass(ctx, 0xFF2FCB8E, 0, 4));
        track.addView(levelFill, new LinearLayout.LayoutParams(0, UiKit.dp(ctx, 7)));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 7));
        trackLp.topMargin = UiKit.dp(ctx, 14);
        trackLp.bottomMargin = UiKit.dp(ctx, 2);
        addView(track, indexOfChild(buttons) , trackLp);
        marks = StageViews.text(ctx, "Tap ⚑ to mark a moment while you record.", 12, 0xFF6A7488, 500);
        marks.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.topMargin = UiKit.dp(ctx, 16);
        addView(marks, mp);
        TextView keeps = StageViews.text(ctx, "Keeps recording with the screen off.", 11.5f, 0xFF8A94A6, 500);
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        kp.topMargin = UiKit.dp(ctx, 8);
        addView(keeps, kp);
        timeView.setTextColor(ink());
        TextView discard = StageViews.text(ctx, "Discard", 13, ink(), 700);
        discard.setGravity(Gravity.CENTER);
        discard.setPadding(UiKit.dp(ctx, 18), UiKit.dp(ctx, 9), UiKit.dp(ctx, 18), UiKit.dp(ctx, 9));
        discard.setBackground(StageViews.pressable(ctx, soft(), edge(), 16));
        discard.setOnClickListener(v -> { discarded = true; stop(); });
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = UiKit.dp(ctx, 14);
        addView(discard, dp);
    }

    private LinearLayout.LayoutParams size(int dp, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(UiKit.dp(ctx, dp), UiKit.dp(ctx, dp));
        p.leftMargin = UiKit.dp(ctx, left);
        return p;
    }

    private TextView round(String label, float sp, int ink, int dp, boolean red, OnClickListener click) {
        TextView t = StageViews.text(ctx, label, sp, red ? 0xFFFFFFFF : ink(), 700);
        t.setGravity(Gravity.CENTER);
        t.setBackground(StageViews.pressable(ctx, red ? 0xFFD83A4A : soft(), red ? 0xFFD83A4A : edge(), dp / 2f));
        t.setOnClickListener(click);
        return t;
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60);
    }
}
