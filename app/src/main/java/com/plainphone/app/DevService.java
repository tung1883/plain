package com.plainphone.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Owns the live {@link DevConnection}s while the Dev plugin is in use — one per
 * paired device — so shells and screen sessions survive an activity leaving the
 * screen, and a workspace can hold panels from several devices at once. Modelled
 * on {@link RecorderService}: {@code volatile static} state the UI and
 * {@link PluginTasks} read, an ongoing notification, and a binder the Dev
 * activities grab to open channels.
 *
 * <p>Never auto-connects on a cold process start — the user re-opens a Dev
 * screen. Reconnects with backoff while a link is wanted and the section is
 * unlocked.
 */
public class DevService extends Service {

    static final String ACTION_CONNECT = "com.plainphone.app.dev.CONNECT";
    static final String ACTION_DISCONNECT = "com.plainphone.app.dev.DISCONNECT";
    static final String EXTRA_HOST_ID = "hostId";

    private static final String CHANNEL_ID = "dev";
    private static final int NOTIF_ID = 0x4445; // 'DE'
    private static final long[] BACKOFF_MS = {1000, 2000, 4000, 8000, 15000, 30000};

    enum State { DISCONNECTED, CONNECTING, CONNECTED }

    interface StateListener {
        void onDevState();
    }

    // Snapshot of link state for the UI (host id -> connected?).
    private static volatile Map<String, Boolean> linkState = Collections.emptyMap();
    private static volatile String primaryId;   // a connected host, for legacy single-host screens
    private static volatile String primaryLabel;
    private static volatile String detail;
    private static volatile String lastError;
    private static final CopyOnWriteArrayList<StateListener> listeners = new CopyOnWriteArrayList<>();

    static boolean isConnected() {
        for (Boolean v : linkState.values()) if (Boolean.TRUE.equals(v)) return true;
        return false;
    }

    static boolean isConnected(String hostId) {
        return hostId != null && Boolean.TRUE.equals(linkState.get(hostId));
    }

    /** A link for this device exists (connected or reconnecting). */
    static boolean isLinked(String hostId) {
        return hostId != null && linkState.containsKey(hostId);
    }

    static List<String> connectedHostIds() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : linkState.entrySet()) {
            if (Boolean.TRUE.equals(e.getValue())) out.add(e.getKey());
        }
        return out;
    }

    /** Any connected host id (or null) — for the older single-host Dev screens. */
    static String connectedHostId() {
        return primaryId;
    }

    static String connectedHostLabel() {
        return primaryLabel;
    }

    static String activeDetail() {
        return detail != null ? detail : primaryLabel;
    }

    static String lastError() {
        return lastError;
    }

    static void addStateListener(StateListener l) {
        listeners.addIfAbsent(l);
    }

    static void removeStateListener(StateListener l) {
        listeners.remove(l);
    }

    static void connect(Context context, String hostId) {
        context.getApplicationContext().startForegroundService(
                new Intent(context, DevService.class)
                        .setAction(ACTION_CONNECT)
                        .putExtra(EXTRA_HOST_ID, hostId));
    }

    /** Drop one device's link. */
    static void disconnect(Context context, String hostId) {
        context.getApplicationContext().startService(
                new Intent(context, DevService.class)
                        .setAction(ACTION_DISCONNECT)
                        .putExtra(EXTRA_HOST_ID, hostId));
    }

    /** Drop every link and stop the service. */
    static void disconnect(Context context) {
        if (linkState.isEmpty()) return;
        context.getApplicationContext().startService(
                new Intent(context, DevService.class).setAction(ACTION_DISCONNECT));
    }

    // --- instance -------------------------------------------------------

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Binder binder = new LocalBinder();
    private final Map<String, Link> links = new LinkedHashMap<>();

    private static final class Link {
        final DevHost host;
        DevConnection conn;
        State state = State.CONNECTING;
        int backoff;
        boolean stopped;
        Long clipCh;
        List<Object> caps;

        Link(DevHost host) { this.host = host; }
    }

    class LocalBinder extends Binder {
        DevService service() {
            return DevService.this;
        }
    }

    /** Any connected link (legacy). */
    DevConnection connection() {
        for (Link l : links.values()) {
            if (l.state == State.CONNECTED && l.conn != null) return l.conn;
        }
        return null;
    }

    DevConnection connection(String hostId) {
        Link l = links.get(hostId);
        return (l != null && l.state == State.CONNECTED) ? l.conn : null;
    }

    /** The daemon's advertised capabilities for this host, or {@code null} if not connected. */
    List<Object> caps(String hostId) {
        Link l = links.get(hostId);
        return l != null ? l.caps : null;
    }

    State state() {
        Link l = primaryId != null ? links.get(primaryId) : null;
        if (l != null) return l.state;
        return links.isEmpty() ? State.DISCONNECTED : State.CONNECTING;
    }

    /** One screen (or workspace) that is open on the PC link(s): what it shows and where a tap should go. */
    private static final class ActGroup {
        final Intent reopen;
        final List<String[]> items; // {hostId, kind}
        final long seq;
        ActGroup(Intent reopen, List<String[]> items, long seq) {
            this.reopen = reopen;
            this.items = items;
            this.seq = seq;
        }
    }

    private final Map<Object, ActGroup> acts = new LinkedHashMap<>();
    private final Map<Object, Long> actSeqs = new java.util.HashMap<>();
    private long actSeq;

    /**
     * Declare what {@code owner} (an activity) currently has open, as {hostId, kind} pairs with kind one of
     * "screen" / "perf" / "shell". Replaces the owner's previous declaration; a null or empty list clears it.
     * {@code reopen} is what tapping the notification should launch.
     */
    void setActivities(Object owner, Intent reopen, List<String[]> items) {
        // publish() makes every listener report again, so passing on a report that changes nothing never ends.
        synchronized (acts) {
            ActGroup was = acts.get(owner);
            if (items == null || items.isEmpty()) {
                if (was == null) return;
                acts.remove(owner);
                actSeqs.remove(owner);
            } else {
                if (was != null && sameItems(was.items, items) && link(was.reopen).equals(link(reopen))) return;
                Long seq = actSeqs.get(owner);
                if (seq == null) { seq = ++actSeq; actSeqs.put(owner, seq); }
                acts.put(owner, new ActGroup(reopen, items, seq));
            }
        }
        publish();
    }

    static boolean sameItems(List<String[]> a, List<String[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!Arrays.equals(a.get(i), b.get(i))) return false;
        return true;
    }

    /** An intent as text, extras included, to compare by. */
    private static String link(Intent intent) {
        return intent == null ? "" : intent.toUri(Intent.URI_INTENT_SCHEME);
    }

    void clearActivities(Object owner) {
        setActivities(owner, null, null);
    }

    private static final String[] ACT_KINDS = {"screen", "perf", "shell"};

    /** "screen · perf · 2 shells" style summary of what is open on one host, or null. */
    private static String summarize(Map<String, Integer> counts, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String k : ACT_KINDS) {
            Integer n = counts.get(k);
            if (n == null || n == 0) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(n > 1 ? n + " " + k + "s" : k);
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        String id = intent == null ? null : intent.getStringExtra(EXTRA_HOST_ID);

        if (ACTION_DISCONNECT.equals(action) || action == null) {
            if (id != null) {
                stopLink(id);
                if (links.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
                else publish();
            } else {
                for (String k : new ArrayList<>(links.keySet())) stopLink(k);
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
            return START_NOT_STICKY;
        }

        if (ACTION_CONNECT.equals(action)) {
            DevHost host = DevHost.find(this, id);
            if (host == null) {
                // startForegroundService() was called, so startForeground() must follow even with nothing to do
                goForeground();
                if (links.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE);
                    stopSelf();
                }
                return START_NOT_STICKY;
            }
            Link existing = links.get(host.id);
            if (existing != null && !existing.stopped) {
                goForeground();
                return START_NOT_STICKY; // already on it
            }
            Link link = new Link(host);
            links.put(host.id, link);
            Config.setDevLastHostId(this, host.id);
            goForeground();
            openLink(link);
        }
        return START_NOT_STICKY;
    }

    private void openLink(Link link) {
        if (link.stopped) return;
        String token = link.host.token(this);
        if (token == null) {
            lastError = "no saved key for " + link.host.label + " - pair again";
            links.remove(link.host.id);
            if (links.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
            publish();
            return;
        }
        link.state = State.CONNECTING;
        publish();
        link.conn = new DevConnection(link.host.host, link.host.port, token,
                Build.MODEL == null ? "phone" : Build.MODEL,
                new DevConnection.Listener() {
                    @Override
                    public void onConnected(String host, String os, List<Object> caps) {
                        link.backoff = 0;
                        lastError = null;
                        link.state = State.CONNECTED;
                        link.caps = caps;
                        ChessPcRunner.onLinkUp(DevService.this, link.host.id, link.conn, caps);
                        if (DevHost.CLIP_AUTO.equals(link.host.clipMode)
                                && caps != null && caps.contains(DevProtocol.CAP_CLIP)) {
                            startClipWatch(link);
                        }
                        publish();
                    }

                    @Override
                    public void onDisconnected(String reason) {
                        ChessPcRunner.onLinkDown(DevService.this, link.host.id);
                        lastError = reason;
                        if (link.stopped || !links.containsKey(link.host.id)) {
                            publish();
                            return;
                        }
                        link.state = State.CONNECTING;
                        publish();
                        scheduleRetry(link);
                    }
                });
        link.conn.start();
    }

    private void scheduleRetry(Link link) {
        long delay = BACKOFF_MS[Math.min(link.backoff, BACKOFF_MS.length - 1)];
        link.backoff++;
        main.postDelayed(() -> {
            if (!link.stopped && links.containsKey(link.host.id)) openLink(link);
        }, delay);
    }

    private void stopLink(String hostId) {
        Link l = links.remove(hostId);
        if (l == null) return;
        l.stopped = true;
        stopClipWatch(l);
        if (l.conn != null) l.conn.close();
    }

    /** Apply a live clipboard-mode change to an already-open link, if any —
     *  takes effect immediately rather than waiting for the next reconnect. */
    void setClipMode(String hostId, String mode) {
        Link l = links.get(hostId);
        if (l == null) return;
        l.host.clipMode = mode;
        if (DevHost.CLIP_AUTO.equals(mode) && l.state == State.CONNECTED) startClipWatch(l);
        else stopClipWatch(l);
    }

    /** Manual mode, one shot: pull the PC's current clipboard text into this phone's. */
    void pullClipboardOnce(String hostId) {
        Link l = links.get(hostId);
        if (l == null || l.conn == null || l.state != State.CONNECTED) return;
        final DevConnection conn = l.conn;
        final long[] chHolder = new long[1];
        chHolder[0] = conn.openChannel(msg -> {
            String text = DevProtocol.str(msg, "text");
            if (text != null) {
                clipLastKnown = text;
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("plaind", text));
            }
            conn.closeChannel(chHolder[0]);
        });
        conn.send(DevProtocol.clipGet(chHolder[0]));
    }

    /** Manual mode, one shot: push this phone's current clipboard text to the PC. */
    void pushClipboardOnce(String hostId) {
        Link l = links.get(hostId);
        if (l == null || l.conn == null || l.state != State.CONNECTED) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        String text;
        try {
            if (!cm.hasPrimaryClip()) return;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            text = t == null ? null : t.toString();
        } catch (Exception e) {
            return;
        }
        if (text == null) return;
        clipLastKnown = text;
        l.conn.send(DevProtocol.clipSet(0, text));
    }

    // --- clipboard sync --------------------------------------------------
    //
    // PC->phone: the daemon pushes over a long-lived `clip.watch` channel;
    // writing the phone's clipboard has no restriction, so this works even
    // while backgrounded.
    //
    // Phone->PC: Android 10+ only lets the app the user is currently looking
    // at read the clipboard, so this direction is a poll gated on
    // PlainApp.isForeground() rather than a change listener — a background
    // service can't reliably read clipboard changes at all.

    private static final long CLIP_POLL_MS = 1500;

    private final Handler clipHandler = new Handler(Looper.getMainLooper());
    private String clipLastKnown; // last text this phone's clipboard is believed to hold
    private boolean clipPolling;

    private void startClipWatch(Link link) {
        if (link.clipCh != null || link.conn == null) return;
        long ch = link.conn.openChannel(msg -> onClipMessage(msg));
        link.clipCh = ch;
        link.conn.send(DevProtocol.clipWatch(ch));
        ensureClipPoll();
    }

    private void stopClipWatch(Link link) {
        if (link.clipCh != null) {
            if (link.conn != null) {
                link.conn.send(DevProtocol.clipStop(link.clipCh));
                link.conn.closeChannel(link.clipCh);
            }
            link.clipCh = null;
        }
    }

    private void onClipMessage(Map<String, Object> msg) {
        String text = DevProtocol.str(msg, "text");
        if (text == null || text.equals(clipLastKnown)) return;
        clipLastKnown = text;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("plaind", text));
    }

    private void ensureClipPoll() {
        if (clipPolling) return;
        clipPolling = true;
        clipHandler.postDelayed(clipPollTick, CLIP_POLL_MS);
    }

    private final Runnable clipPollTick = new Runnable() {
        @Override public void run() {
            pollLocalClipboard();
            boolean any = false;
            for (Link l : links.values()) if (l.clipCh != null) { any = true; break; }
            if (any) clipHandler.postDelayed(this, CLIP_POLL_MS);
            else clipPolling = false;
        }
    };

    private void pollLocalClipboard() {
        if (!PlainApp.isForeground()) return; // background reads are unreliable/blocked anyway
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        String text;
        try {
            if (!cm.hasPrimaryClip()) return;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            text = t == null ? null : t.toString();
        } catch (Exception e) {
            return;
        }
        if (text == null || text.equals(clipLastKnown)) return;
        clipLastKnown = text;
        for (Link l : links.values()) {
            if (l.clipCh != null && l.conn != null) l.conn.send(DevProtocol.clipSet(l.clipCh, text));
        }
    }

    private Intent reopenIntent;

    private void publish() {
        Map<String, Boolean> snap = new LinkedHashMap<>();
        String pId = null, pLabel = null;
        StringBuilder d = new StringBuilder();
        Intent ro = null;
        for (Link l : links.values()) {
            boolean up = l.state == State.CONNECTED;
            snap.put(l.host.id, up);
            if (up && pId == null) { pId = l.host.id; pLabel = l.host.label; }
        }
        synchronized (acts) {
            long best = -1;
            for (ActGroup g : acts.values()) {
                boolean any = false;
                for (String[] it : g.items) if (Boolean.TRUE.equals(snap.get(it[0]))) any = true;
                if (any && g.seq > best) { best = g.seq; ro = g.reopen; }
            }
            boolean multi = links.size() > 1;
            for (Link l : links.values()) {
                if (!Boolean.TRUE.equals(snap.get(l.host.id))) continue;
                Map<String, Integer> counts = new java.util.HashMap<>();
                for (ActGroup g : acts.values()) {
                    for (String[] it : g.items) {
                        if (it[0].equals(l.host.id)) counts.merge(it[1], 1, Integer::sum);
                    }
                }
                String sum = summarize(counts, multi ? ", " : " · ");
                if (sum == null) continue;
                if (d.length() > 0) d.append("  ·  ");
                // With a single link the title already names the device.
                d.append(multi ? l.host.label + " - " + sum : "Viewing " + sum);
            }
        }
        linkState = snap;
        primaryId = pId;
        primaryLabel = pLabel;
        detail = d.length() > 0 ? d.toString() : null;
        reopenIntent = ro;
        updateNotification();
        main.post(() -> {
            for (StateListener l : listeners) l.onDevState();
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        for (String k : new ArrayList<>(links.keySet())) stopLink(k);
        clipHandler.removeCallbacks(clipPollTick);
        publish();
    }

    // --- notification --------------------------------------------------

    private void goForeground() {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void updateNotification() {
        if (links.isEmpty()) return;
        String before = shown;
        Notification n = buildNotification();
        if (!shown.equals(before)) getSystemService(NotificationManager.class).notify(NOTIF_ID, n);
    }

    /** What the notification says and opens, as last built. */
    private String shown = "";

    private Notification buildNotification() {
        NotificationManager m = getSystemService(NotificationManager.class);
        if (m.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Dev",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            m.createNotificationChannel(channel);
        }
        int total = links.size();
        int up = connectedHostIds().size();
        String title;
        if (total == 1) {
            Link only = links.values().iterator().next();
            title = only.state == State.CONNECTED
                    ? "Connected · " + only.host.label
                    : "Connecting to " + only.host.label + "…";
        } else {
            title = up + " of " + total + " devices connected";
        }
        String text = detail != null ? detail : "Dev";
        Intent open = reopenIntent != null ? reopenIntent : new Intent(this, DevHostsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        shown = title + '\n' + text + '\n' + link(open);
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_stat_dev)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, open,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null,
                "Disconnect all",
                PendingIntent.getService(this, 1,
                        new Intent(this, DevService.class).setAction(ACTION_DISCONNECT),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build());
        return b.build();
    }
}
