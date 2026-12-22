package com.bilel.objectos;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.util.List;

/** Warranty-expiry and maintenance reminders via inexact alarms (no exact-alarm permission). */
public final class Reminders {
    static final String CHANNEL = "objectos_reminders";
    private Reminders() {}

    /** (Re)schedule one daily check; the receiver decides what is due. */
    public static void scheduleDaily(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(ctx, ReminderReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 42, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long first = System.currentTimeMillis() + 60_000;
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, first, AlarmManager.INTERVAL_DAY, pi);
    }

    static void checkAndNotify(Context ctx) {
        List<Item> items = new Db(ctx).all();
        long now = System.currentTimeMillis();
        long day = 24L * 3600 * 1000;
        StringBuilder msg = new StringBuilder();
        for (Item i : items) {
            long w = i.warrantyEnd();
            if (w > 0 && w - now < 30 * day && w - now > -day) {
                msg.append("Warranty ending soon: ").append(i.displayName()).append('\n');
            }
            long m = i.nextMaintenance();
            if (m > 0 && m <= now + day) {
                msg.append("Maintenance due: ").append(i.displayName()).append('\n');
            }
        }
        if (msg.length() == 0) return;

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Warranty & maintenance", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(ctx, 7, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("ObjectOS")
                .setContentText(msg.toString().trim().split("\n")[0])
                .setStyle(new NotificationCompat.BigTextStyle().bigText(msg.toString().trim()))
                .setContentIntent(pi)
                .setAutoCancel(true);
        try { nm.notify(1001, b.build()); } catch (SecurityException ignored) { }
    }
}

