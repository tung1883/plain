package com.plainphone.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.List;

/**
 * Sees notifications once the user turns Plain on in the system's notification-access list. It
 * holds chosen apps for the digest, keeps the sealed history, offers bookkeeping suggestions and
 * offers to run flows for triggers. Nothing leaves the phone. It does nothing for Plain's own
 * notifications, or for calls, alarms, ongoing or progress notifications.
 */
public class NotifListener extends NotificationListenerService {

    private static final String CHANNEL = "triggers";

    static boolean enabled(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        String mine = new ComponentName(c, NotifListener.class).flattenToString();
        for (String s : flat.split(":")) if (s.equals(mine)) return true;
        return false;
    }

    static Intent accessSettings() {
        return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override
    public void onListenerConnected() {
        NotifDigest.schedule(this);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            handle(sbn);
        } catch (RuntimeException e) {
            android.util.Log.w("Notif", "could not handle a notification", e);
        }
    }

    private void handle(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null) return;
        NotifRules rules = NotifRules.load(this);
        boolean ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        boolean fgs = (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
        boolean noClear = (n.flags & Notification.FLAG_NO_CLEAR) != 0 || !sbn.isClearable();
        boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        String pkg = sbn.getPackageName();
        CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence x = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        String title = t == null ? "" : t.toString();
        String text = x == null ? "" : x.toString();

        NotifRules.Action action = rules.decide(pkg, title, n.category, ongoing, fgs, noClear, summary);
        boolean hold = action == NotifRules.Action.HOLD;
        boolean skipAll = NotifRules.neverHold(n.category, ongoing, fgs, noClear, summary);

        if (!skipAll) {
            if (hold || rules.keepsHistoryFor(pkg)) {
                NotifHistory.Entry e = new NotifHistory.Entry();
                e.pkg = pkg;
                e.app = label(pkg);
                e.title = title;
                e.text = text;
                e.time = sbn.getPostTime();
                e.held = hold;
                NotifHistory.add(this, e);
            }
            if (!rules.patterns.isEmpty()) {
                NotifParsers.Pending p = NotifParsers.match(rules.patterns, pkg, title, text);
                if (p != null) NotifParsers.add(this, p);
            }
        }
        if (hold) cancelNotification(sbn.getKey());

        if (!skipAll && !rules.triggers.isEmpty() && !Config.isA11ySuspended(this)) {
            List<NotifRules.Trigger> fired = rules.fire(pkg, title, System.currentTimeMillis());
            if (!fired.isEmpty()) {
                NotifRules.save(this, rules);   // keeps the rate limit across restarts
                for (NotifRules.Trigger tr : fired) offerFlow(tr, title);
            }
        }
    }

    /**
     * A flow is never started from here: anyone who can message the user could otherwise set one
     * off. The trigger posts a notification, and the flow runs only if the user taps it and confirms.
     */
    private void offerFlow(NotifRules.Trigger tr, String sender) {
        AutoScript flow = AutoStore.find(this, tr.flowId);
        if (flow == null) return;
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new android.app.NotificationChannel(CHANNEL, "Flow triggers",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(this, AutoScriptActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AutoScriptActivity.EXTRA_ID, flow.id);
        Notification note = new Notification.Builder(this, CHANNEL)
                .setContentTitle("Run " + flow.name + "?")
                .setContentText(label(tr.pkg) + (sender.isEmpty() ? "" : ": " + sender) + ". Tap to review and run.")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(PendingIntent.getActivity(this, tr.id.hashCode(), open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000L)
                .build();
        nm.notify(tr.id.hashCode(), note);
    }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
