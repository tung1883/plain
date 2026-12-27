package com.plainphone.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Posts the digest of held notifications at the chosen times. */
public final class NotifDigest {

    private static final String ACTION = "com.plainphone.app.notif.DIGEST";
    private static final String CHANNEL = "digest";
    private static final long TICK_MS = 15L * 60 * 1000;

    private NotifDigest() {}

    /**
     * True when one of {@code times} (minutes after midnight) has passed today since the digest was
     * last posted at {@code lastAt}. A digest that was due while the phone was off comes once, late.
     */
    static boolean due(List<Integer> times, long nowMs, long lastAt, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate();
        for (int minute : times) {
            long at = today.atStartOfDay(zone).plusMinutes(minute).toInstant().toEpochMilli();
            if (nowMs >= at && lastAt < at) return true;
        }
        return false;
    }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + TICK_MS, TICK_MS, pending(c));
    }

    private static PendingIntent pending(Context c) {
        return PendingIntent.getBroadcast(c, 4220, new Intent(c, Receiver.class).setAction(ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** One line per app: "Zalo 7, Facebook 3". */
    static String summary(List<NotifHistory.Entry> held) {
        Map<String, Integer> per = new LinkedHashMap<>();
        for (NotifHistory.Entry e : held) per.merge(e.app.isEmpty() ? e.pkg : e.app, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : per.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(' ').append(e.getValue());
        }
        return sb.toString();
    }

    /** Posts the digest now if one is due. */
    static void postIfDue(Context c) {
        NotifRules rules = NotifRules.load(c);
        if (rules.held.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (!due(rules.digestTimes, now, rules.lastDigestAt, ZoneId.systemDefault())) return;
        rules.lastDigestAt = now;
        NotifRules.save(c, rules);
        List<NotifHistory.Entry> held = NotifHistory.held(c);
        if (held.isEmpty()) return;
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Notification digest", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(c, NotifActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setContentTitle(held.size() + (held.size() == 1 ? " notification held" : " notifications held"))
                .setContentText(summary(held))
                .setStyle(new Notification.BigTextStyle().bigText(summary(held)))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(PendingIntent.getActivity(c, 4221, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build();
        nm.notify(4222, n);
        NotifHistory.releaseHeld(c);
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent intent) {
            NotifRules rules = NotifRules.load(c);
            if (rules.held.isEmpty() && !rules.historyOn) return;
            schedule(c);
            postIfDue(c);
            if (rules.historyOn) NotifHistory.prune(c, rules.retentionDays);
        }
    }
}
