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

import java.time.LocalDate;
import java.util.List;

/**
 * A daily check that notifies about a subscription renewing in the next few days. Same alarm shape
 * as {@link DevSyncScheduler}. Does nothing, and asks for nothing, until a subscription exists.
 */
public final class SubReminder {

    private static final String ACTION = "com.plainphone.app.money.SUB_REMINDER";
    private static final String CHANNEL = "subscriptions";
    private static final long TICK_MS = 6L * 60 * 60 * 1000;

    private SubReminder() {}

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + TICK_MS,
                TICK_MS, pending(c));
    }

    private static PendingIntent pending(Context c) {
        return PendingIntent.getBroadcast(c, 4210, new Intent(c, Receiver.class).setAction(ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent intent) {
            List<Subscriptions.Sub> subs = Subscriptions.load(c);
            if (subs.isEmpty()) return;
            schedule(c);
            LocalDate today = LocalDate.now();
            List<Subscriptions.Sub> due = Subscriptions.dueReminders(subs, today);
            if (due.isEmpty()) return;
            if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Subscription reminders",
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            for (Subscriptions.Sub s : due) {
                LocalDate when = Subscriptions.next(s, today);
                long days = java.time.temporal.ChronoUnit.DAYS.between(today, when);
                Notification n = new Notification.Builder(c, CHANNEL)
                        .setContentTitle(s.name + " renews " + (days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days + " days"))
                        .setContentText(MoneyAmount.format(s.price))
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setAutoCancel(true)
                        .build();
                nm.notify(s.id.hashCode(), n);
                s.lastRemindedFor = when.toString();
            }
            Subscriptions.save(c, subs);
        }
    }
}
