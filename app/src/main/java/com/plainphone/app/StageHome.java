package com.plainphone.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Stage home screen: a menu bar, the rail of parked windows, a glance card, the free windows
 * and the dock. It lives inside {@link MainActivity}, the launcher activity, so pressing Home never
 * stacks or rebuilds it.
 *
 * <p>Views are updated in place. Nothing here rebuilds the screen from an insets or service
 * callback.
 */
final class StageHome implements DevService.StateListener, StageLibrary.Host, StageSearch.Host {

    /** One open window: its content and its frame. */
    private static final class Window {
        final PanelContent content;
        final StageWindowView frame;
        boolean shown;

        Window(PanelContent content, StageWindowView frame) {
            this.content = content;
            this.frame = frame;
        }
    }

    /** The side of a rail tile: parked windows and the add button are squares. */
    private static final int RAIL_DP = 56;

    private final MainActivity activity;
    private final StageModel model;
    private final Map<String, Window> windows = new LinkedHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private FrameLayout wallpaperLayer;
    private String wallpaperArt;
    private FrameLayout safe;
    private LinearLayout hostPill;
    private View hostDot;
    private TextView hostName;
    private FrameLayout screenOff;
    private ImageView layoutIcon;
    private FrameLayout railArea;
    private HorizontalScrollView railScroll;
    private LinearLayout rail;
    private View arrowLeft;
    private View arrowRight;
    private StageGlance glance;
    private StageTiles tiles;
    /** Fills the stage while there is no window on it. */
    private View emptyTile;
    /** The window being dragged, where it started and where it is now. */
    private StageModel.Box dragFrom, dragTo;
    private LinearLayout dock;
    private StagePopups popups;
    /** The workspace itself, blurred while an overlay or a card is over it. */
    private View workspace;
    /** Holds the app library or search, over the workspace and under the popups. */
    private FrameLayout overlays;
    private StageLibrary library;
    private StageSearch search;
    private final AppRepository apps;

    private boolean started;
    private boolean resumed;
    private boolean keyboardUp;
    /** The window covering the whole screen, or null. Static so that turning the phone keeps it. */
    private static String fullscreen;
    /** The chess page is up; static so that turning the phone brings it back. */
    private static boolean chessOpen;
    private View chessPage;
    private View menu;
    /** Only the windows show: no menu bar, rail, tip or dock. Remembered until turned off. */
    private boolean onlyWindows;
    /** The strip under the windows that brings the bars up while {@link #onlyWindows}. */
    private View handle;
    /** Holds the rail and dock over the windows after the handle was used; null while they are away. */
    private FrameLayout barsLayer;
    /** Puts the rail and dock back where {@link #showBars} took them from. */
    private Runnable returnBars;
    /** Another screen or app was in front since home last settled: that Home press only comes back. */
    private boolean wasAway;
    /** Short and wide: the rail shares the menu bar, the card goes, and the windows sit side by side. */
    private boolean landscape;

    private DevService service;
    private boolean bound;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((DevService.LocalBinder) binder).service();
            syncConnections();
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    StageHome(MainActivity activity) {
        this.activity = activity;
        this.model = StageStore.load(activity);
        this.onlyWindows = StageStore.onlyWindows(activity);
        this.apps = new AppRepository(activity);
    }

    // ------------------------------------------------------------------ screen

    void create() {
        android.view.Window window = activity.getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        StageUi.clearBars(window);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        landscape = activity.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;

        FrameLayout root = new FrameLayout(activity);
        wallpaperLayer = new FrameLayout(activity);
        root.addView(wallpaperLayer, match());

        safe = new FrameLayout(activity);
        safe.setOnApplyWindowInsetsListener((v, insets) -> {
            applyInsets(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        root.addView(safe, match());

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(9), dp(4), dp(9), dp(6));
        safe.addView(column, match());
        workspace = column;

        LinearLayout bar = menuBar();
        menu = bar;
        column.addView(bar, new LinearLayout.LayoutParams(StageViews.MATCH, dp(landscape ? RAIL_DP : 36)));
        glance = new StageGlance(activity, () -> open(StageKind.ART.id, null));
        if (landscape) {
            // The spacer after the computer pill makes way for the rail.
            bar.removeViewAt(1);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, StageViews.MATCH, 1f);
            p.leftMargin = p.rightMargin = dp(8);
            bar.addView(rail(), 1, p);
            glance.setVisibility(View.GONE);
        } else {
            column.addView(rail(), spaced(new LinearLayout.LayoutParams(StageViews.MATCH, dp(RAIL_DP))));
            column.addView(glance, spaced(new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP)));
        }

        tiles = new StageTiles(activity);
        tiles.setTurned(landscape);
        column.addView(tiles, spaced(new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f)));

        dock = new LinearLayout(activity);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setBackground(StageUi.glass(activity, Skin.cur().light ? 0x8CFFFFFF : 0x33FFFFFF, Tone.fill(0x4DFFFFFF), 26));
        dock.setPadding(dp(4), 0, dp(4), 0);
        column.addView(dock, spaced(new LinearLayout.LayoutParams(StageViews.MATCH, dp(landscape ? 56 : 70))));

        handle = barsHandle();
        column.addView(handle, new LinearLayout.LayoutParams(StageViews.MATCH, dp(20)));

        overlays = new FrameLayout(activity);
        safe.addView(overlays, match());
        popups = new StagePopups(safe);
        popups.onChange(this::blurBehind);
        activity.setContentView(root);
        if (chessOpen) safe.post(this::openChess);
    }

    private LinearLayout menuBar() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        hostPill = new LinearLayout(activity);
        hostPill.setGravity(Gravity.CENTER_VERTICAL);
        hostPill.setPadding(dp(12), 0, dp(10), 0);
        hostPill.setBackground(StageViews.pressable(activity, StageViews.glass(), Skin.cur().outline, 17));
        hostDot = StageViews.dot(activity, StageViews.OFFLINE, 8);
        hostPill.addView(hostDot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        hostName = StageViews.line(activity, "", 15, Tone.text(0xFFFFFFFF), 700);
        hostName.setMaxWidth(dp(150));
        LinearLayout.LayoutParams name = new LinearLayout.LayoutParams(StageViews.WRAP, StageViews.WRAP);
        name.leftMargin = name.rightMargin = dp(7);
        hostPill.addView(hostName, name);
        hostPill.addView(StageViews.icon(activity, StageIcon.CHEVRON_DOWN, Tone.text(0xFFFFFFFF), 2.4f, 13),
                new LinearLayout.LayoutParams(dp(13), dp(13)));
        hostPill.setOnClickListener(v -> showComputers());
        hostPill.setOnLongClickListener(v -> {
            settings();
            return true;
        });
        bar.addView(hostPill, new LinearLayout.LayoutParams(StageViews.WRAP, dp(34)));
        bar.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));

        screenOff = StageViews.roundButton(activity, StageIcon.POWER, "Turn the screen off",
                () -> ScreenLock.lock(activity));
        bar.addView(screenOff, barButton());
        bar.addView(StageViews.roundButton(activity, StageIcon.SEARCH, "Search", this::openSearch), barButton());
        FrameLayout layout = StageViews.roundButton(activity, StageIcon.LAYOUT_STACK, "Change layout", () -> {
            model.cycleLayout();
            render();
        });
        layout.setOnLongClickListener(v -> {
            StageMenu.show(v, new String[]{"Stacked", "Side by side", "One window", "Only windows"},
                    new String[]{StageIcon.LAYOUT_STACK, StageIcon.LAYOUT, StageIcon.LAYOUT_SINGLE, StageIcon.FULLSCREEN},
                    i -> {
                        if (i == 3) {
                            setOnlyWindows(true);
                            return;
                        }
                        model.arrange(i);
                        render();
                        connectShown();
                    });
            return true;
        });
        layoutIcon = (ImageView) layout.getChildAt(0);
        bar.addView(layout, barButton());
        return bar;
    }

    private LinearLayout.LayoutParams barButton() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(34), dp(34));
        p.leftMargin = dp(7);
        return p;
    }

    private View rail() {
        railArea = new FrameLayout(activity);
        rail = new LinearLayout(activity);
        railScroll = new HorizontalScrollView(activity) {
            @Override public boolean onTouchEvent(MotionEvent ev) {
                int action = ev.getActionMasked();
                showArrows(action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL);
                return super.onTouchEvent(ev);
            }
        };
        railScroll.setHorizontalScrollBarEnabled(false);
        railScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        railScroll.setFillViewport(true);
        railScroll.setHorizontalFadingEdgeEnabled(true);
        railScroll.setFadingEdgeLength(dp(34));
        railScroll.addView(rail, new ViewGroup.LayoutParams(StageViews.WRAP, StageViews.MATCH));
        railScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            showArrows(false);
            updateArrows();
        });
        railScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.post(this::updateArrows));
        railArea.addView(railScroll, match());
        arrowLeft = arrow(StageIcon.CHEVRON_LEFT, -1, Gravity.START);
        arrowRight = arrow(StageIcon.CHEVRON_RIGHT, 1, Gravity.END);
        return railArea;
    }

    private View arrow(String icon, int direction, int side) {
        FrameLayout a = StageViews.iconButton(activity, icon, Tone.text(0xFFFFFFFF), 13,
                direction < 0 ? "Earlier windows" : "More windows",
                () -> {
                    showArrows(false);
                    railScroll.smoothScrollBy(direction * railScroll.getWidth() * 2 / 3, 0);
                });
        a.setBackground(StageViews.pressable(activity, Tone.fill(0xD1141A30), Tone.fill(0x4DFFFFFF), 12));
        a.setAlpha(0.28f);
        a.setVisibility(View.GONE);
        railArea.addView(a, new FrameLayout.LayoutParams(dp(24), dp(32), side | Gravity.CENTER_VERTICAL));
        return a;
    }

    private final Runnable fadeArrows = () -> {
        arrowLeft.animate().alpha(0.28f).setDuration(450).start();
        arrowRight.animate().alpha(0.28f).setDuration(450).start();
    };

    /** Bring the arrows up while the rail is in use; they fade back shortly after. */
    private void showArrows(boolean held) {
        handler.removeCallbacks(fadeArrows);
        arrowLeft.animate().alpha(1f).setDuration(120).start();
        arrowRight.animate().alpha(1f).setDuration(120).start();
        if (!held) handler.postDelayed(fadeArrows, 900);
    }

    private void updateArrows() {
        setShown(arrowLeft, railScroll.canScrollHorizontally(-1));
        setShown(arrowRight, railScroll.canScrollHorizontally(1));
    }

    private static void setShown(View v, boolean shown) {
        int wanted = shown ? View.VISIBLE : View.GONE;
        if (v.getVisibility() != wanted) v.setVisibility(wanted);
    }

    private void applyInsets(int left, int top, int right, int bottom) {
        if (safe.getPaddingLeft() != left || safe.getPaddingTop() != top
                || safe.getPaddingRight() != right || safe.getPaddingBottom() != bottom) {
            safe.setPadding(left, top, right, bottom);
        }
        boolean up = bottom > activity.getResources().getDisplayMetrics().heightPixels / 5;
        if (up != keyboardUp) {
            keyboardUp = up;
            arrangeTiles();
        }
    }

    // ------------------------------------------------------------------ lifecycle

    void start() {
        if (started) return;
        started = true;
        DevService.addStateListener(this);
    }

    /** Home came to the front. */
    void resume() {
        resumed = true;
        Tips.maybeAutoAdvance(activity);
        for (Window w : windows.values()) if (w.shown) w.content.onShow();
        render();   // shows any window not on screen yet
        if (chessPage != null) activity.stageChessShown();
        loadApps();
        connectShown();
        syncConnections();
        scheduleRotation();
        // After any Home press that brought us here has been delivered.
        safe.post(() -> { if (resumed) wasAway = false; });
    }

    void pause() {
        resumed = false;
        handler.removeCallbacksAndMessages(null);
        for (Window w : windows.values()) if (w.content instanceof StageMapContent) w.content.onHide();
        save();
    }

    void stop() {
        if (!started) return;
        started = false;
        wasAway = true;
        hideBars();
        DevService.removeStateListener(this);
        if (service != null) service.clearActivities(activity);
        for (Window w : windows.values()) w.content.onLeave();
        unbind();
        save();
    }

    void destroy() {
        boolean chess = chessOpen;
        closeOverlay();
        chessOpen = chess;
        stop();
        handler.removeCallbacksAndMessages(null);
        for (Window w : windows.values()) {
            // Closing a shell or a mirror ends its session, which leaving the screen must not do.
            if (!w.content.needsConnection()) w.content.onClose();
        }
        windows.clear();
    }

    /** Home was pressed while already on screen: return to the base view. */
    void homePressed() {
        if (fullscreen != null) {
            fullscreen = null;
            arrangeTiles();
        }
        hideBars();
        if (!wasAway) setOnlyWindows(false);
        popups.dismiss();
        Sheet.dismissTop(activity);
        closeOverlay();
        hideKeyboard();
    }

    /** Back closes whatever is on top; the home screen itself is the floor. */
    void back() {
        if (popups.dismiss()) return;
        if (Sheet.dismissTop(activity)) return;
        if (hideBars()) return;
        if (fullscreen != null && overlays.getChildCount() == 0) {
            toggleFullscreen(fullscreen);
            return;
        }
        if (onlyWindows && overlays.getChildCount() == 0) {
            setOnlyWindows(false);
            return;
        }
        closeOverlay();
    }

    void activityResult(int request, int result, Intent data) {
        SectionImports.onResult(activity, request, result, data, () -> {
            for (Window w : windows.values()) if (w.shown) w.content.onShow();
        });
    }

    void permissionResult(int request, int[] results) {
        if (search != null && (request == DeviceSearch.REQUEST_FILES || request == DeviceSearch.REQUEST_CONTACTS)) {
            search.permissionsChanged();
            return;
        }
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        for (Window w : windows.values()) {
            if (request == RecorderPanel.REQ_MIC && w.content instanceof RecorderPanel) {
                ((RecorderPanel) w.content).onMicResult(granted);
            } else if (request == MapPanel.REQUEST_LOCATION && w.content instanceof StageMapContent) {
                ((StageMapContent) w.content).onPermissionResult(request, granted);
            }
        }
    }

    void lowMemory() {
        for (Window w : windows.values()) {
            if (w.content instanceof StageMapContent) ((StageMapContent) w.content).onLowMemory();
        }
    }

    private void scheduleRotation() {
        handler.removeCallbacksAndMessages(null);
        int tipMinutes = Config.getTipRotateMinutes(activity);
        if (tipMinutes > 0) {
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    Tips.advance(activity);
                    refreshGlance();
                    handler.postDelayed(this, tipMinutes * 60_000L);
                }
            }, tipMinutes * 60_000L);
        }
        int artMinutes = Config.getArtSlideshowMinutes(activity);
        if (artMinutes > 0 && ArtGallery.selectedIds(activity).size() >= 2
                && !StageStore.ART_OFF.equals(StageStore.artPlace(activity))) {
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    ArtGallery.advance(activity);
                    refreshGlance();
                    refreshWallpaper();
                    handler.postDelayed(this, artMinutes * 60_000L);
                }
            }, artMinutes * 60_000L);
        }
    }

    // ------------------------------------------------------------------ windows

    /** Show a window of {@code kind}, at {@code where} or wherever there is room. */
    private void open(String kind, StageModel.Box where) {
        StageKind info = StageKind.of(kind);
        if (info == null) return;
        hideBars();
        if (!kind.equals(fullscreen)) fullscreen = null;
        if (model.windows().contains(kind)) {
            model.open(kind, where);
            render();
            connectShown();
            return;
        }
        if (info.needsHost()) {
            chooseComputer("Open " + info.label + " on", host -> openOn(kind, host, where));
        } else if (info.accountKind() != null) {
            chooseAccount(info, account -> {
                model.extras.put(kind, account);
                model.open(kind, where);
                render();
            });
        } else {
            model.open(kind, where);
            render();
        }
    }

    private void openOn(String kind, String hostId, StageModel.Box where) {
        boolean move = model.windows().contains(kind) && !hostId.equals(model.hosts.get(kind));
        if (move) {
            // A shell keeps running on the computer it was on.
            Window old = windows.remove(kind);
            if (old != null) {
                old.content.onLeave();
                detach(old.frame);
            }
            model.extras.remove(kind);
        }
        model.hosts.put(kind, hostId);
        StageStore.setLastHost(activity, hostId);
        model.open(kind, where);
        render();
        connectShown();
        syncConnections();
    }

    private void minimize(String kind) {
        hideKeyboard();
        model.minimize(kind);
        render();
    }

    private void close(String kind) {
        Window w = windows.get(kind);
        Runnable remove = () -> {
            Window gone = windows.remove(kind);
            if (gone != null) {
                gone.content.onClose();
                detach(gone.frame);
            }
            model.close(kind);
            render();
            syncConnections();
        };
        hideKeyboard();
        if (StageKind.SHELL.id.equals(kind)) {
            VaultUi.confirm(activity, "Close the shell?", "This ends the shell session.",
                    "Close", remove::run, "Keep", null);
        } else if (w == null || w.content.confirmClose()) {
            remove.run();
        } else VaultUi.confirm(activity, "Close " + StageKind.of(kind).label + "?",
                "It has unsaved changes.", "Close", remove::run, "Keep", null);
    }

    /** The window for {@code kind}, built on first use; null when it can no longer exist. */
    private Window window(String kind) {
        Window existing = windows.get(kind);
        if (existing != null) return existing;
        StageKind info = StageKind.of(kind);
        if (info == null) return null;
        String hostId = model.hosts.get(kind);
        if (info.needsHost() && (hostId == null || DevHost.find(activity, hostId) == null)) return null;
        String extra = model.extras.containsKey(kind) ? model.extras.get(kind) : "";
        PanelContent content;
        if (info == StageKind.MAP) {
            content = new StageMapContent();
        } else if (info == StageKind.STATS) {
            content = new StageStatsContent();
        } else if (info == StageKind.ART) {
            content = new StageArtContent(() -> {
                refreshGlance();
                refreshWallpaper();
            });
        } else {
            content = PanelKind.byId(kind).factory.create(activity, hostId, extra);
        }

        View body = content.onCreate(activity);
        StageWindowView frame = new StageWindowView(activity, info, content, body, new StageWindowView.Listener() {
            @Override public void onFocusWindow() { focus(kind); }
            @Override public void onMinimize() { minimize(kind); }
            @Override public void onMaximize() { maximize(kind); }
            @Override public void onFullscreen() { toggleFullscreen(kind); }
            @Override public void onClose() { close(kind); }
            @Override public void onDrag(int grab, float dx, float dy) { drag(kind, grab, dx, dy); }
            @Override public void onDragEnd() { dragEnd(kind); }
            @Override public void onTitleHeld() { showWindowMenu(kind); }
            @Override public void onHostChip() {
                chooseComputer("Move " + info.label + " to", host -> openOn(kind, host, null));
            }
        });
        Window w = new Window(content, frame);
        windows.put(kind, w);
        content.setTitleListener(() -> frame.post(() -> refreshTitle(kind)));
        refreshTitle(kind);
        return w;
    }

    private void refreshTitle(String kind) {
        Window w = windows.get(kind);
        if (w == null) return;
        String hostId = model.hosts.get(kind);
        DevHost host = hostId == null ? null : DevHost.find(activity, hostId);
        w.frame.setTitle(w.content.title(), host == null ? null : host.label);
        w.frame.setHost(host == null ? null : host.label, host != null && DevService.isConnected(hostId));
    }

    private void focus(String kind) {
        if (kind.equals(model.focus)) return;
        model.focus(kind);
        for (Map.Entry<String, Window> e : windows.entrySet()) {
            e.getValue().frame.setFocusedWindow(e.getKey().equals(model.focus));
        }
        Window w = windows.get(kind);
        if (w != null) {
            w.frame.bringToFront();
            w.content.onFocus();
        }
        refreshPill();
    }

    private void toggleFullscreen(String kind) {
        fullscreen = kind.equals(fullscreen) ? null : kind;
        if (fullscreen != null) focus(kind);
        arrangeTiles();
    }

    private void maximize(String kind) {
        if (fullscreen != null) {   // a double tap on the bar leaves full screen
            toggleFullscreen(fullscreen);
            return;
        }
        model.maximize(kind);
        render();
        connectShown();
    }

    /** Follow the finger; the model hears about it when the finger lifts. */
    private void drag(String kind, int grab, float dx, float dy) {
        Window w = windows.get(kind);
        if (w == null || keyboardUp || fullscreen != null || !model.onStage(kind)) return;
        if (dragFrom == null) dragFrom = model.box(kind);
        dragTo = tiles.drag(w.frame, dragFrom, grab, dx, dy);
        tiles.put(w.frame, dragTo);
    }

    private void dragEnd(String kind) {
        if (dragFrom == null) return;
        StageModel.Box to = dragTo;
        dragFrom = dragTo = null;
        model.place(kind, to);
        render();
        connectShown();
    }

    // ------------------------------------------------------------------ drawing

    /** Bring every part of the screen in line with the model. */
    private void render() {
        for (String kind : model.windows()) {
            StageKind info = StageKind.of(kind);
            boolean gone = info == null || (info.needsHost()
                    && (model.hosts.get(kind) == null || DevHost.find(activity, model.hosts.get(kind)) == null));
            if (gone) model.close(kind);   // its computer was unpaired
        }
        List<String> onStage = model.shown();
        // With no window left there is nothing to show alone, and no way to open one without the bars.
        if (onlyWindows && onStage.isEmpty()) {
            onlyWindows = false;
            StageStore.setOnlyWindows(activity, false);
            hideBars();
        }

        // Take parked windows off the stage.
        for (Map.Entry<String, Window> e : windows.entrySet()) {
            Window w = e.getValue();
            if (!onStage.contains(e.getKey()) && w.shown) {
                w.shown = false;
                w.content.onHide();
                detach(w.frame);
            }
        }
        if (emptyTile != null) tiles.removeView(emptyTile);
        emptyTile = null;
        if (onStage.isEmpty()) {
            emptyTile = emptyWindow();
            tiles.put(emptyTile, StageModel.FULL);
        }
        List<View> order = new ArrayList<>();
        for (String kind : onStage) {
            Window w = window(kind);
            if (w == null) continue;
            tiles.put(w.frame, model.box(kind));
            order.add(w.frame);
            w.frame.setFocusedWindow(kind.equals(model.focus));
            w.frame.setFilling(model.fills(kind));
            if (!w.shown) {
                w.shown = true;
                if (resumed) w.content.onShow();
                if (w.content.needsConnection()) {
                    String host = w.content.hostId();
                    if (service != null && DevService.isConnected(host)) w.content.onConnection(service.connection(host));
                }
            }
        }
        tiles.order(order);
        arrangeTiles();
        renderRail();
        renderDock();
        refreshPill();
        setShown(screenOff, ScreenLock.available(activity));
        layoutIcon.setImageDrawable(new StageIcon(model.layout == StageModel.STACKED ? StageIcon.LAYOUT_STACK
                : model.layout == StageModel.SIDE_BY_SIDE ? StageIcon.LAYOUT : StageIcon.LAYOUT_SINGLE,
                Tone.text(0xFFFFFFFF), 2.1f));
        refreshGlance();
        refreshWallpaper();
        if (started) bindIfNeeded();
        save();
    }

    /** Clear the way while the keyboard is up: the focused window takes the whole stage. */
    private void arrangeTiles() {
        Window focused = model.focus == null ? null : windows.get(model.focus);
        if (fullscreen != null && !model.onStage(fullscreen)) fullscreen = null;
        Window full = fullscreen == null ? null : windows.get(fullscreen);
        boolean whole = full != null && full.shown;
        for (Window w : windows.values()) w.frame.setFullscreen(whole && w == full);
        tiles.setSolo(whole ? full.frame
                : keyboardUp && focused != null && focused.shown ? focused.frame : null);
        boolean bare = onlyWindows && !whole;
        boolean called = barsLayer != null;
        setShown(menu, !whole && !bare);
        setShown(railArea, called || !keyboardUp && !whole && !bare);
        setShown(dock, called || !keyboardUp && !whole && !bare);
        setShown(handle, bare && !keyboardUp);
        workspace.setPadding(whole ? 0 : dp(9), whole ? 0 : dp(4), whole ? 0 : dp(9), whole || bare && !keyboardUp ? 0 : dp(6));
        LinearLayout.LayoutParams stage = (LinearLayout.LayoutParams) tiles.getLayoutParams();
        int gap = whole || bare ? 0 : spaced(new LinearLayout.LayoutParams(0, 0)).topMargin;
        if (stage.topMargin != gap) {
            stage.topMargin = gap;
            tiles.setLayoutParams(stage);
        }
        systemBars(true);   // a full-screen window keeps the status and navigation bars: hiding them popped back whenever a menu or dialog opened
        refreshGlance();
    }

    // ------------------------------------------------------------------ only windows

    private void setOnlyWindows(boolean on) {
        if (on == onlyWindows) return;
        if (on && model.shown().isEmpty()) {
            Toast.makeText(activity, "Open a window first", Toast.LENGTH_SHORT).show();
            return;
        }
        onlyWindows = on;
        StageStore.setOnlyWindows(activity, on);
        hideBars();
        arrangeTiles();
    }

    /** The strip under the windows: a tap or a swipe up brings the bars. */
    private View barsHandle() {
        FrameLayout strip = new FrameLayout(activity);
        View grip = new View(activity);
        grip.setBackground(StageUi.glass(activity, Tone.fill(0x99FFFFFF), 0, 2));
        strip.addView(grip, new FrameLayout.LayoutParams(dp(44), dp(4), Gravity.CENTER));
        strip.setContentDescription("Show the rail and dock");
        strip.setOnClickListener(v -> showBars());
        final float[] from = new float[1];
        strip.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) from[0] = e.getRawY();
            else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && from[0] - e.getRawY() > dp(14)) showBars();
            return false;   // a tap is still a click
        });
        return strip;
    }

    /** Lay the rail and dock over the windows. The views themselves move, so both keep working as they do in place. */
    private void showBars() {
        if (barsLayer != null || !onlyWindows) return;
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setBackground(StageUi.popup(activity, 26));
        card.setPadding(dp(10), dp(12), dp(10), dp(10));

        ViewGroup railHome = (ViewGroup) railArea.getParent(), dockHome = (ViewGroup) dock.getParent();
        ViewGroup.LayoutParams railPlace = railArea.getLayoutParams(), dockPlace = dock.getLayoutParams();
        int railAt = railHome.indexOfChild(railArea);
        railHome.removeView(railArea);
        int dockAt = dockHome.indexOfChild(dock);
        dockHome.removeView(dock);
        android.graphics.drawable.Drawable dockGlass = dock.getBackground();
        dock.setBackground(null);

        LinearLayout line = new LinearLayout(activity);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(railArea, new LinearLayout.LayoutParams(0, StageViews.MATCH, 1f));
        line.addView(StageViews.roundButton(activity, StageIcon.SEARCH, "Search", this::openSearch), barButton());
        card.addView(line, new LinearLayout.LayoutParams(StageViews.MATCH, dp(RAIL_DP)));
        card.addView(dock, spaced(new LinearLayout.LayoutParams(StageViews.MATCH, dp(58))));
        TextView keep = StageViews.text(activity, "Keep the bars on", 14, Tone.text(0xFFFFFFFF), 700);
        keep.setGravity(Gravity.CENTER);
        keep.setBackground(StageViews.pressable(activity, 0, Tone.fill(0x47FFFFFF), 14));
        keep.setOnClickListener(v -> setOnlyWindows(false));
        card.addView(keep, spaced(new LinearLayout.LayoutParams(StageViews.MATCH, dp(42))));

        returnBars = () -> {
            line.removeView(railArea);
            card.removeView(dock);
            dock.setBackground(dockGlass);
            dockHome.addView(dock, dockAt, dockPlace);
            railHome.addView(railArea, railAt, railPlace);
        };
        barsLayer = new FrameLayout(activity);
        barsLayer.setBackgroundColor(Tone.scrim(0x80080C1C));
        barsLayer.setOnClickListener(v -> hideBars());
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP, Gravity.BOTTOM);
        p.leftMargin = p.rightMargin = dp(9);
        p.bottomMargin = dp(9);
        barsLayer.addView(card, p);
        safe.addView(barsLayer, match());
        arrangeTiles();
        barsLayer.setAlpha(0f);
        barsLayer.animate().alpha(1f).setDuration(140).start();
        card.setTranslationY(dp(40));
        card.animate().translationY(0).setDuration(180).start();
    }

    /** @return true when the bars were up over the windows. */
    private boolean hideBars() {
        if (barsLayer == null) return false;
        safe.removeView(barsLayer);
        barsLayer = null;
        returnBars.run();
        returnBars = null;
        arrangeTiles();
        return true;
    }

    /** Show or hide the status and navigation bars; a swipe from the edge brings hidden ones back. */
    private void systemBars(boolean shown) {
        View decor = activity.getWindow().getDecorView();
        int under = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        int wanted = shown ? under | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                : under | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if (decor.getSystemUiVisibility() != wanted) decor.setSystemUiVisibility(wanted);
    }

    private void refreshGlance() {
        if (keyboardUp || landscape || onlyWindows || fullscreen != null) setShown(glance, false);
        else glance.refresh();
    }

    /** The tile that stands in for a window when the stage has none. */
    private View emptyWindow() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.graphics.drawable.GradientDrawable dashed = new android.graphics.drawable.GradientDrawable();
        dashed.setColor(Tone.fill(0x12FFFFFF));
        dashed.setCornerRadius(dp(16));
        dashed.setStroke(dp(1.5f), Tone.fill(0x59FFFFFF), dp(6), dp(4));
        box.setBackground(dashed);
        box.setOnClickListener(v -> showAddMenu());

        TextView title = StageViews.text(activity, "Empty window", 16, Tone.text(0xFFFFFFFF), 700);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        TextView hint = StageViews.text(activity, "Pick what goes here", 12.5f, Tone.text(0xA6FFFFFF), 500);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(5), 0, dp(12));
        box.addView(hint);

        List<String> offers = new ArrayList<>(model.rail);
        for (StageKind k : new StageKind[]{StageKind.SHELL, StageKind.PERF, StageKind.NOTES, StageKind.TODO}) {
            if (!model.windows().contains(k.id)) offers.add(k.id);
        }
        FlowLayout chips = new FlowLayout(activity, dp(7), dp(7));
        for (String id : offers.subList(0, Math.min(6, offers.size()))) {
            StageKind k = StageKind.of(id);
            if (k == null) continue;
            TextView chip = StageViews.text(activity, k.label, 12.5f, Tone.text(0xFFFFFFFF), 700);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(13), dp(8), dp(13), dp(8));
            chip.setBackground(StageViews.pressable(activity, chipFill(), Tone.fill(0x40FFFFFF), 16));
            chip.setOnClickListener(v -> open(id, null));
            chips.addView(chip);
        }
        box.addView(chips, new LinearLayout.LayoutParams(StageViews.WRAP, StageViews.WRAP));
        return box;
    }

    private void renderRail() {
        rail.removeAllViews();
        List<String> parked = model.rail;
        // Beyond seven the rest tuck behind a +N chip that opens them as a list.
        final int visible = 7;
        int shownCount = 0;
        for (String id : parked) {
            StageKind k = StageKind.of(id);
            if (k == null) continue;
            if (shownCount++ >= visible) continue;
            rail.addView(thumb(k), thumbParams(RAIL_DP));
        }
        if (parked.size() > visible) {
            final List<String> more = new ArrayList<>(parked.subList(visible, parked.size()));
            TextView chip = StageViews.text(activity, "+" + more.size(), 14, Tone.text(0xFFFFFFFF), 800);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(StageViews.pressable(activity, chipFill(), Tone.fill(0x47FFFFFF), 12));
            chip.setContentDescription(more.size() + " more windows");
            chip.setTag("more");
            chip.setOnClickListener(v -> {
                List<StageKind> kinds = new ArrayList<>();
                for (String id : more) {
                    StageKind k = StageKind.of(id);
                    if (k != null) kinds.add(k);
                }
                StageMenu.tiles(chip, kinds, k -> open(k.id, null));
            });
            rail.addView(chip, thumbParams(RAIL_DP));
        }
        if (parked.isEmpty()) {
            TextView none = StageViews.text(activity, "Nothing in the rail yet  +", 12, Tone.text(0xCCFFFFFF), 700);
            none.setGravity(Gravity.CENTER);
            none.setBackground(addTile());
            none.setOnClickListener(v -> showAddMenu());
            rail.addView(none, new LinearLayout.LayoutParams(0, StageViews.MATCH, 1f));
        } else {
            FrameLayout add = StageViews.iconButton(activity, StageIcon.PLUS, Tone.text(0xFFFFFFFF), 17, "Add a window",
                    () -> showAddMenu());
            add.setBackground(addTile());
            rail.addView(add, thumbParams(RAIL_DP));
        }
    }

    private android.graphics.drawable.Drawable addTile() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Tone.fill(0x1AFFFFFF));
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), Tone.fill(0x47FFFFFF), dp(5), dp(3));
        return g;
    }

    private LinearLayout.LayoutParams thumbParams(int widthDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(widthDp), StageViews.MATCH);
        p.rightMargin = dp(8);
        return p;
    }

    private View thumb(StageKind kind) {
        FrameLayout t = new FrameLayout(activity);
        t.setBackground(StageViews.pressable(activity, chipFill(), Tone.fill(0x47FFFFFF), 12));
        t.setClipToOutline(true);
        View picture = new View(activity);
        picture.setBackground(new StageThumb(activity, kind));
        // The picture sits in the middle of the square; the name takes the strip under it.
        t.addView(picture, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        TextView label = StageViews.line(activity, kind.label, 9.5f, Tone.text(0xFFFFFFFF), 700);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(3), 0, dp(3), dp(3));
        t.addView(label, new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP, Gravity.BOTTOM));
        FrameLayout cross = StageViews.iconButton(activity, StageIcon.CLOSE, Tone.text(0xFFFFFFFF), 8,
                "Close " + kind.label, () -> close(kind.id));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END);
        View badge = new View(activity);
        badge.setBackground(StageUi.glass(activity, Tone.fill(0x80141A30), Tone.fill(0x40FFFFFF), 8));
        FrameLayout.LayoutParams disc = new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER);
        cross.addView(badge, 0, disc);
        t.addView(cross, corner);
        t.setContentDescription(kind.label + " window");
        t.setOnClickListener(v -> open(kind.id, null));
        // Hold, then drag along the rail to reorder; hold and let go to get the window menu.
        final float[] down = new float[2];
        final boolean[] armed = {false};
        final boolean[] moved = {false};
        final Runnable arm = () -> {
            armed[0] = true;
            t.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            t.animate().scaleX(1.12f).scaleY(1.12f).setDuration(90).start();
            railScroll.requestDisallowInterceptTouchEvent(true);
        };
        t.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    armed[0] = false;
                    moved[0] = false;
                    v.postDelayed(arm, 420);
                    return false;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (!armed[0]) {
                        if (Math.hypot(e.getRawX() - down[0], e.getRawY() - down[1]) > dp(10)) v.removeCallbacks(arm);
                        return false;
                    }
                    if (Math.abs(e.getRawX() - down[0]) > dp(8)) moved[0] = true;
                    v.setTranslationX(e.getRawX() - down[0]);
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.removeCallbacks(arm);
                    if (!armed[0]) return false;
                    v.animate().scaleX(1f).scaleY(1f).translationX(0).setDuration(90).start();
                    armed[0] = false;
                    if (moved[0] && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                        float centre = v.getX() + v.getWidth() / 2f + (e.getRawX() - down[0]);
                        // Dropped on the +N chip: tuck it away behind the chip.
                        for (int i = 0; i < rail.getChildCount(); i++) {
                            View c = rail.getChildAt(i);
                            if ("more".equals(c.getTag()) && centre >= c.getX() && centre <= c.getX() + c.getWidth()) {
                                model.moveRail(kind.id, model.rail.size() - 1);
                                render();
                                return true;
                            }
                        }
                        int target = 0;
                        for (int i = 0; i < rail.getChildCount(); i++) {
                            View c = rail.getChildAt(i);
                            if (c == v) continue;
                            if (c.getX() + c.getWidth() / 2f < centre) target++;
                        }
                        int own = model.rail.indexOf(kind.id);
                        if (own >= 0 && own < target) target = Math.max(0, target);
                        model.moveRail(kind.id, target);
                        render();
                    } else {
                        showWindowMenu(kind.id);
                    }
                    return true;
                default:
                    return false;
            }
        });
        return t;
    }

    /** The fill of a chip that sits on the wallpaper. */
    private static int chipFill() {
        return Skin.cur().light ? StageViews.glass() : 0x29FFFFFF;
    }

    private void renderDock() {
        dock.removeAllViews();
        List<String> entries = StageStore.dock(activity);
        entries.add(StageStore.DOCK_APPS);
        int size = entries.size() > 6 ? 42 : 46;
        for (String id : entries) {
            View tile;
            StageKind kind = StageKind.of(id);
            if (id.startsWith(StageStore.DOCK_APP)) {
                tile = dockApp(id.substring(StageStore.DOCK_APP.length()));
                if (tile == null) continue;   // uninstalled
            } else if (kind != null) {
                tile = StageViews.tile(activity, kind.top, kind.bottom, kind.icon, size);
                tile.setContentDescription(kind.label);
                tile.setOnClickListener(v -> open(id, null));
                tile.setOnLongClickListener(v -> {
                    if (model.windows().contains(id)) showWindowMenu(id);
                    else showDockMenu(id, kind.label);
                    return true;
                });
            } else if (StageStore.DOCK_SYNC.equals(id)) {
                tile = StageViews.tile(activity, 0xFFFFD25A, 0xFFF0A100, StageIcon.SYNC, size);
                tile.setContentDescription("Sync folders");
                tile.setOnClickListener(v -> sync());
                tile.setOnLongClickListener(v -> {
                    showDockMenu(id, "Sync folders");
                    return true;
                });
            } else {
                tile = Skin.cur().light ? StageViews.tile(activity, 0xFF8A94A6, 0xFF4B5565, StageIcon.GRID, size)
                        : StageViews.tile(activity, 0x66FFFFFF, 0x2EFFFFFF, StageIcon.GRID, size);
                tile.setContentDescription("Apps");
                tile.setOnClickListener(v -> openLibrary());
            }
            FrameLayout cell = new FrameLayout(activity);
            cell.addView(tile, new FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER));
            if (model.windows().contains(id)) {
                View running = StageViews.dot(activity, Skin.cur().ink, 4);
                FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(dp(4), dp(4),
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                at.bottomMargin = dp(4);
                cell.addView(running, at);
            }
            dock.addView(cell, new LinearLayout.LayoutParams(0, StageViews.MATCH, 1f));
        }
    }

    /** The computer the menu bar names: the focused window's, else the last one used. */
    private DevHost currentHost() {
        DevHost host = null;
        if (model.focus != null && model.hosts.get(model.focus) != null) {
            host = DevHost.find(activity, model.hosts.get(model.focus));
        }
        if (host == null && StageStore.lastHost(activity) != null) {
            host = DevHost.find(activity, StageStore.lastHost(activity));
        }
        if (host == null) {
            List<DevHost> all = DevHost.all(activity);
            if (!all.isEmpty()) host = all.get(0);
        }
        return host;
    }

    private void refreshPill() {
        DevHost host = currentHost();
        StageViews.setTextIfChanged(hostName, host == null ? "No computer" : host.label);
        StageViews.setDotColour(hostDot,
                host != null && DevService.isConnected(host.id) ? StageViews.LIVE : StageViews.OFFLINE);
    }

    private void refreshWallpaper() {
        String id = StageStore.ART_WALLPAPER.equals(StageStore.artPlace(activity))
                ? ArtGallery.currentId(activity) : null;
        if (java.util.Objects.equals(id, wallpaperArt)) return;
        wallpaperArt = id;
        wallpaperLayer.removeAllViews();
        View art = id == null ? null : ArtKit.viewFor(activity, id);
        if (art == null) return;
        wallpaperLayer.addView(art, match());
        View shade = new View(activity);
        shade.setBackgroundColor(Tone.fill(0x730E1630));
        wallpaperLayer.addView(shade, match());
    }

    // ------------------------------------------------------------------ menus

    private void showComputers() {
        if (safe.getHeight() == 0) {
            safe.post(this::showComputers);
            return;
        }
        hideKeyboard();
        List<DevHost> hosts = DevHost.all(activity);
        DevHost current = currentHost();
        int[] at = new int[2];
        int[] origin = new int[2];
        hostPill.getLocationInWindow(at);
        safe.getLocationInWindow(origin);
        StagePopups.Card card = popups.drop(hosts.isEmpty() ? "No computer paired yet"
                : "Computers · tap one to open a shell on it", at[1] - origin[1] - safe.getPaddingTop() + dp(42));
        for (int i = 0; i < hosts.size(); i++) {
            DevHost h = hosts.get(i);
            boolean live = DevService.isConnected(h.id);
            String detail = h.address() + (current != null && current.id.equals(h.id) ? " · current" : "");
            card.computer(h.label, detail, live ? "connected" : null, live, StageViews.hostColours(i),
                    () -> openOn(StageKind.SHELL.id, h.id, null));
        }
        card.divider();
        card.action(StageIcon.PLUS, "Pair a computer", null, false,
                () -> activity.startActivity(new Intent(activity, DevPairActivity.class)));
        if (!hosts.isEmpty()) card.action(StageIcon.SYNC, "Sync folders", null, false, this::sync);
        card.action(StageIcon.GEAR, "Plain settings", null, false, this::settings);
    }

    private interface Chosen {
        void on(String id);
    }

    /** Ask which computer, unless there is only one. */
    private void chooseComputer(String heading, Chosen then) {
        hideKeyboard();
        List<DevHost> hosts = DevHost.all(activity);
        if (hosts.size() == 1) {
            then.on(hosts.get(0).id);
            return;
        }
        StagePopups.Card card = popups.bottom(heading, null);
        for (int i = 0; i < hosts.size(); i++) {
            DevHost h = hosts.get(i);
            boolean live = DevService.isConnected(h.id);
            card.computer(h.label, h.address(), live ? "connected" : null, live, StageViews.hostColours(i),
                    () -> then.on(h.id));
        }
        card.action(StageIcon.PLUS, "Pair a computer",
                hosts.isEmpty() ? "Needed for shell, screen and processes" : null, false,
                () -> activity.startActivity(new Intent(activity, DevPairActivity.class)));
    }

    private void chooseAccount(StageKind kind, Chosen then) {
        List<DevAccount> accounts = DevAccount.ofKind(activity, kind.accountKind());
        if (accounts.isEmpty()) {
            activity.startActivity(new Intent(activity, DevAccountsActivity.class));
            return;
        }
        if (accounts.size() == 1) {
            then.on(accounts.get(0).id);
            return;
        }
        StagePopups.Card card = popups.bottom("Open " + kind.label + " with", null);
        for (DevAccount a : accounts) card.action(kind.icon, a.label, null, false, () -> then.on(a.id));
    }

    private void showAddMenu() {
        hideKeyboard();
        hideBars();
        StagePopups.Card card = popups.middle("Open a window", 420);
        if (StageGlance.isClosed()) {
            card.action(StageIcon.IMAGE, "Show the home card", "Tips and art under the rail", false, () -> {
                StageGlance.reopen();
                refreshGlance();
            });
            card.divider();
        }
        LinearLayout[] holder = new LinearLayout[1];
        Runnable[] refill = new Runnable[1];
        String[] query = {""};
        card.searchBox("Search windows", q -> { query[0] = q; refill[0].run(); });
        holder[0] = card.section();
        refill[0] = () -> {
            // Fewer matches must not shrink the centred card, or the search box would move while typing.
            holder[0].setMinimumHeight(holder[0].getHeight());
            holder[0].removeAllViews();
            String q = query[0].toLowerCase(java.util.Locale.US);
            List<StageKind> all = new ArrayList<>();
            for (StageKind k : StageKind.values()) {
                if (k.legacy() || model.onStage(k.id)) continue;
                if (!q.isEmpty() && !k.label.toLowerCase(java.util.Locale.US).contains(q)
                        && !k.id.contains(q) && !keywords(k).contains(q)) continue;
                all.add(k);
            }
            if (q.isEmpty()) {
                List<StageKind> recent = new ArrayList<>();
                for (String id : model.rail) {
                    StageKind k = StageKind.of(id);
                    if (k != null && !k.legacy()) recent.add(k);
                }
                if (!recent.isEmpty()) {
                    card.label("OPEN");
                    card.tiles(recent, k -> open(k.id, null));
                    card.label("ALL WINDOWS");
                }
            }
            if (all.isEmpty()) {
                TextView none = StageViews.text(activity, "No window matches “" + query[0] + "”.", 13, Tone.text(0xA6FFFFFF), 500);
                none.setPadding(dp(12), dp(14), dp(12), dp(14));
                holder[0].addView(none);
            } else {
                card.tiles(all, k -> open(k.id, null));
            }
        };
        refill[0].run();
    }

    /** Words that find a window besides its name: "2fa" finds Authenticator, "voice" the Recorder. */
    static String keywords(StageKind k) {
        switch (k) {
            case AUTH: return "2fa otp code login";
            case RECORDER: return "voice audio mic memo recording";
            case NOTES: return "write text sketch draw";
            case TODO: return "task checklist calendar";
            case VAULT: return "private encrypted secret files";
            case CLOUD: return "github vercel supabase deploy server";
            case MAP: return "places navigate offline compass";
            case CHESS: return "game puzzles";
            case MONEY: return "spend bank qr subscription";
            case NOTIFS: return "digest history mute";
            case SHELL: return "terminal computer";
            case SCREEN: return "mirror remote computer";
            case WEB: return "browser internet";
            default: return "";
        }
    }

    private void showWindowMenu(String kind) {
        hideKeyboard();
        hideBars();
        StageKind info = StageKind.of(kind);
        StagePopups.Card card = popups.bottom(info.label, null);
        if (model.onStage(kind)) {
            card.action(StageIcon.LAYOUT_SINGLE, model.fills(kind) ? "Restore size" : "Maximise",
                    model.fills(kind) ? null : "The other windows go to the rail", false, () -> maximize(kind));
            card.action(StageIcon.MINUS, "Minimise", "Keeps running in the rail", false, () -> minimize(kind));
            card.action(onlyWindows ? StageIcon.FULLSCREEN_EXIT : StageIcon.FULLSCREEN,
                    onlyWindows ? "Show the bars" : "Only windows",
                    onlyWindows ? null : "Hides the top bar, rail and dock", false, () -> setOnlyWindows(!onlyWindows));
        } else {
            card.action(info.icon, "Show", null, false, () -> open(kind, null));
        }
        if (info.needsHost() && DevHost.all(activity).size() > 1) {
            card.action(StageIcon.SERVER, "Move to another computer", null, false,
                    () -> chooseComputer("Move " + info.label + " to", host -> openOn(kind, host, null)));
        }
        if (StageStore.dock(activity).contains(kind)) {
            card.action(StageIcon.GRID, "Remove from dock", null, false, () -> unpin(kind));
        }
        card.action(StageIcon.CLOSE, "Close window",
                info == StageKind.SHELL ? "Ends the shell session" : null, true, () -> close(kind));
    }

    // ------------------------------------------------------------------ apps and search

    private void loadApps() {
        new Thread(() -> {
            List<ResolveInfo> loaded = apps.load();
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed()) return;
                boolean changed = !packages(loaded).equals(packages(apps.all()));
                apps.set(loaded);
                if (!changed) return;
                renderDock();
                if (library != null) library.render();
                if (search != null) search.render();
            });
        }, "stage-apps").start();
    }

    private static List<String> packages(List<ResolveInfo> list) {
        List<String> out = new ArrayList<>();
        for (ResolveInfo info : list) out.add(info.activityInfo.packageName);
        return out;
    }

    private void openLibrary() {
        hideBars();
        closeOverlay();
        hideKeyboard();
        library = new StageLibrary(activity, apps, this);
        showOverlay(library);
        loadApps();
    }

    private void openSearch() {
        hideBars();
        closeOverlay();
        search = new StageSearch(activity, apps, this);
        showOverlay(search);
    }

    /** The chess board, puzzles and library on a page over the home screen. */
    void openChess() {
        closeOverlay();
        hideKeyboard();
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setClickable(true);
        page.addView(UiKit.header(activity, "Chess"));
        page.addView(activity.stageChessPage(), new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f));
        chessPage = page;
        chessOpen = true;
        workspace.setVisibility(View.INVISIBLE);
        showOverlay(page);
        activity.stageChessShown();
    }

    private void showOverlay(View view) {
        overlays.addView(view, match());
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(140).start();
        blurBehind();
    }

    private void blurBehind() {
        boolean card = popups.isOpen();
        StageUi.blur(workspace, card || library != null || search != null);
        StageUi.blur(overlays, card);
    }

    @Override public void closeOverlay() {
        if (library == null && search == null && chessPage == null) return;
        hideKeyboard();
        if (chessPage != null) {
            chessPage = null;
            chessOpen = false;
            workspace.setVisibility(View.VISIBLE);
        }
        if (search != null) search.close();
        overlays.removeAllViews();
        library = null;
        search = null;
        blurBehind();
    }

    @Override public void openWindow(StageKind kind) {
        closeOverlay();
        open(kind.id, null);
    }

    @Override public void openOnComputer(StageKind kind, String hostId) {
        closeOverlay();
        openOn(kind.id, hostId, null);
    }

    @Override public void showPlace(Place place) {
        openWindow(StageKind.MAP);
        Window w = windows.get(StageKind.MAP.id);
        if (w != null && w.content instanceof StageMapContent) ((StageMapContent) w.content).showPlace(place);
    }

    @Override public void openSettings() {
        closeOverlay();
        settings();
    }

    @Override public void openFloatingWindows() {
        closeOverlay();
        activity.startActivity(new Intent(activity, WorkspaceActivity.class));
    }

    @Override public void openCloud() {
        closeOverlay();
        activity.startActivity(new Intent(activity, CloudActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override public void openAutomation() {
        closeOverlay();
        activity.startActivity(new Intent(activity, AutomationActivity.class));
    }

    @Override public void openSandbox() {
        closeOverlay();
        // The sandbox sits in the Dev section, so its lock covers it here too.
        activity.startActivity(Lock.DEV.gateActive(activity) ? Lock.DEV.pinGate(activity)
                : new Intent(activity, SandboxActivity.class));
    }

    @Override public void lockAll() {
        closeOverlay();
        PluginLock.requestLockAll(activity, () -> Lock.lockAllSections(activity), () -> {
            for (Window w : windows.values()) if (w.shown) w.content.onShow();
            Toast.makeText(activity, Config.isPinSet(activity) ? "Locked"
                    : "Locked - set a master PIN to take effect", Toast.LENGTH_SHORT).show();
        });
    }

    /** Show what the Minimal list would show under {@code section}. */
    void openSection(HomeMode section) {
        switch (section) {
            case NOTES: openWindow(StageKind.NOTES); break;
            case TODOS: openWindow(StageKind.TODO); break;
            case STATS: openWindow(StageKind.STATS); break;
            case RECORDER: openWindow(StageKind.RECORDER); break;
            case VAULT: openWindow(StageKind.VAULT); break;
            case CHESS: openWindow(StageKind.CHESS); break;
            case NAV: openWindow(StageKind.MAP); break;
            case DEV: closeOverlay(); showComputers(); break;
            case WORKSPACE: openFloatingWindows(); break;
            default: openLibrary(); break;
        }
    }

    @Override public void launchApp(ResolveInfo info) {
        closeOverlay();
        StageStore.addRecent(activity, info.activityInfo.packageName);
        apps.launch(activity, info);
    }

    @Override public void resultMenu(String heading, List<ResultActions.Option> options) {
        hideKeyboard();
        StagePopups.Card card = popups.center(null, heading);
        for (ResultActions.Option option : options) {
            card.action(StageIcon.CHEVRON_RIGHT, option.label, option.detail, false, option.run);
        }
    }

    @Override public void appMenu(ResolveInfo info) {
        hideKeyboard();
        String pkg = info.activityInfo.packageName;
        CharSequence label = apps.label(info);
        ImageView face = new ImageView(activity);
        StageIcons.into(face, pkg);
        StagePopups.Card card = popups.center(face, label);
        card.action(StageIcon.CHEVRON_RIGHT, "Open", null, false, () -> launchApp(info));

        String entry = StageStore.DOCK_APP + pkg;
        if (StageStore.dock(activity).contains(entry)) {
            card.action(StageIcon.GRID, "Remove from dock", null, false, () -> unpin(entry));
        } else {
            card.action(StageIcon.GRID, "Pin to dock", null, false, () -> pin(entry));
        }
        if (Config.getFlaggedPackages(activity).contains(pkg)) {
            // Taking the wait away goes through the same friction as in Settings.
            card.action(StageIcon.LOCK, "Remove the flag", null, false, () -> activity.startActivity(
                    new Intent(activity, FlaggedAppChangeActivity.class)
                            .putExtra("package", pkg).putExtra("label", label.toString())));
        } else {
            card.action(StageIcon.LOCK, "Flag, wait " + Config.getWaitSeconds(activity) + " s", null, false, () -> {
                java.util.Set<String> flagged = Config.getFlaggedPackages(activity);
                flagged.add(pkg);
                Config.setFlaggedPackages(activity, flagged);
                if (library != null) library.render();
            });
        }
        card.action(StageIcon.CLOSE, "Hide from list", "Undo in Settings", false, () -> {
            java.util.Set<String> hidden = Config.getHiddenPackages(activity);
            hidden.add(pkg);
            Config.setHiddenPackages(activity, hidden);
            loadApps();
        });
        // App info and uninstall come from the list every home style offers.
        for (ResultActions.Option option : apps.options(activity, info, () -> {})) {
            boolean uninstall = "Uninstall".equals(option.label);
            if (uninstall || "App info".equals(option.label)) {
                card.action(uninstall ? StageIcon.CLOSE : StageIcon.CHIP, option.label, null, uninstall, option.run);
            }
        }
    }

    private void showDockMenu(String entry, String label) {
        hideKeyboard();
        hideBars();
        popups.bottom(label, null).action(StageIcon.GRID, "Remove from dock", null, false, () -> unpin(entry));
    }

    private void pin(String entry) {
        List<String> dockEntries = StageStore.dock(activity);
        if (dockEntries.size() >= StageStore.DOCK_LIMIT) {
            Toast.makeText(activity, "The dock is full. Hold a dock icon to remove one.", Toast.LENGTH_LONG).show();
            return;
        }
        dockEntries.add(entry);
        StageStore.setDock(activity, dockEntries);
        renderDock();
    }

    private void unpin(String entry) {
        List<String> dockEntries = StageStore.dock(activity);
        dockEntries.remove(entry);
        StageStore.setDock(activity, dockEntries);
        renderDock();
    }

    /** The dock tile of a pinned app, or null when it is no longer installed. */
    private View dockApp(String pkg) {
        if (activity.getPackageManager().getLaunchIntentForPackage(pkg) == null) return null;
        ImageView icon = new ImageView(activity);
        StageIcons.into(icon, pkg);
        ResolveInfo found = null;
        for (ResolveInfo candidate : apps.all()) {
            if (candidate.activityInfo.packageName.equals(pkg)) found = candidate;
        }
        ResolveInfo app = found;
        if (app == null) return icon;   // the list is still loading, or the app is hidden
        icon.setContentDescription(apps.label(app));
        icon.setOnClickListener(v -> {
            if (Lock.APPS.gateActive(activity)) activity.startActivity(Lock.APPS.pinGate(activity));
            else launchApp(app);
        });
        icon.setOnLongClickListener(v -> {
            appMenu(app);
            return true;
        });
        return icon;
    }

    // ------------------------------------------------------------------ leaving

    private void settings() {
        activity.startActivity(new Intent(activity, SettingsGateActivity.class));
    }

    private void sync() {
        hideBars();
        chooseComputer("Sync folders with", host -> activity.startActivity(
                new Intent(activity, DevSyncActivity.class).putExtra(DevHostActivity.EXTRA_HOST_ID, host)));
    }

    private void hideKeyboard() {
        View focused = activity.getCurrentFocus();
        if (focused == null) return;
        InputMethodManager ime = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (ime != null) ime.hideSoftInputFromWindow(focused.getWindowToken(), 0);
    }

    // ------------------------------------------------------------------ computers

    @Override
    public void onDevState() {
        activity.runOnUiThread(this::syncConnections);
    }

    private void bindIfNeeded() {
        if (bound) return;
        for (String kind : model.windows()) {
            if (model.hosts.get(kind) != null) {
                bound = activity.bindService(new Intent(activity, DevService.class), connection,
                        Context.BIND_AUTO_CREATE);
                return;
            }
        }
    }

    private void unbind() {
        if (!bound) return;
        bound = false;
        service = null;
        activity.unbindService(connection);
    }

    /** Connect to the computers of the windows on stage. Parked windows connect when shown. */
    private void connectShown() {
        if (!resumed || Lock.DEV.gateActive(activity)) return;
        List<String> done = new ArrayList<>();
        for (Window w : windows.values()) {
            String host = w.shown ? w.content.hostId() : null;
            if (host != null && !done.contains(host)) {
                done.add(host);
                DevService.connect(activity, host);
            }
        }
    }

    private void syncConnections() {
        if (!started) return;
        for (Map.Entry<String, Window> e : windows.entrySet()) {
            PanelContent content = e.getValue().content;
            if (content.needsConnection()) {
                String host = content.hostId();
                content.onConnection(service != null && DevService.isConnected(host)
                        ? service.connection(host) : null);
            }
            refreshTitle(e.getKey());
        }
        refreshPill();
        reportActivity();
    }

    /** Tell the dev notification which live windows are open, so a tap on it comes back here. */
    private void reportActivity() {
        if (service == null) return;
        List<String[]> items = new ArrayList<>();
        for (Window w : windows.values()) {
            String kind = w.content.kind();
            String host = w.content.hostId();
            if (host == null || !DevService.isConnected(host)) continue;
            if (kind.equals("screen") || kind.equals("perf") || kind.equals("shell")) {
                items.add(new String[]{host, kind});
            }
        }
        service.setActivities(activity, new Intent(activity, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), items);
    }

    // ------------------------------------------------------------------ helpers

    private void save() {
        for (Map.Entry<String, Window> e : windows.entrySet()) {
            String extra = e.getValue().content.saveExtra();
            if (extra != null && !extra.isEmpty()) model.extras.put(e.getKey(), extra);
        }
        StageStore.save(activity, model);
    }

    private static void detach(View v) {
        if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.MATCH);
    }

    private LinearLayout.LayoutParams spaced(LinearLayout.LayoutParams p) {
        p.topMargin = dp(8);
        return p;
    }

    private int dp(float v) {
        return StageViews.dp(activity, v);
    }
}
