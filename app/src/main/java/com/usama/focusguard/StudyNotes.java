package com.usama.focusguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;

/** The study plan's notifications: reminder, countdown, and "time is over". */
final class StudyNotes {

    private StudyNotes() {}

    private static final String LOUD = "study";
    private static final String QUIET = "study_timer";
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

    static void reminder(Context c, StudyTask t) {
        Notification n = builder(c, LOUD)
                .setContentTitle(t.emoji() + " Time for " + t.name)
                .setContentText("Tap to start · " + t.minutes + " min")
                .setAutoCancel(true)
                .setContentIntent(launch(c, t.id, false))
                .addAction(action(c, "Start", launch(c, t.id, false)))
                .addAction(action(c, "In 30 min", send(c, StudyReceiver.SNOOZE, t.id)))
                .build();
        post(c, t.id, 20, n);
    }

    static void running(Context c) {
        StudyTask t = Study.find(c, Study.currentId(c));
        if (t == null) return;
        Notification n = builder(c, QUIET)
                .setContentTitle(t.emoji() + " " + t.name)
                .setContentText("Tap to go back to it.")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(Study.endsAt(c)).setShowWhen(true)
                .setUsesChronometer(true).setChronometerCountDown(true)
                .setContentIntent(launch(c, t.id, false))
                .addAction(action(c, "Stop", send(c, StudyReceiver.STOP, t.id)))
                .build();
        post(c, null, 21, n);
    }

    static void over(Context c) {
        StudyTask t = Study.find(c, Study.currentId(c));
        cancelRunning(c);
        if (t == null) return;
        Notification.Builder b = builder(c, LOUD)
                .setContentTitle("⏰ Your time is over")
                .setContentText(t.name + ": well done.")
                .setContentIntent(launch(c, t.id, true))
                .setAutoCancel(true)
                .addAction(action(c, "Finish", launch(c, t.id, true)));
        int more = Math.min(Study.STEP, Study.extraLeft(c));
        if (more > 0) b.addAction(action(c, "+" + more + " min", send(c, StudyReceiver.EXTEND, t.id)));
        post(c, null, 22, b.build());
    }

    static void cancelReminder(Context c, String id) { cancel(c, id, 20); }

    static void cancelRunning(Context c) { cancel(c, null, 21); }

    static void cancelOver(Context c) { cancel(c, null, 22); }

    // ---------- helpers ----------

    private static Notification.Builder builder(Context c, String channel) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(channel) == null) {
                boolean loud = LOUD.equals(channel);
                nm.createNotificationChannel(new NotificationChannel(channel,
                        loud ? "Study reminders" : "Study timer",
                        loud ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW));
            }
            b = new Notification.Builder(c, channel);
        } else {
            b = new Notification.Builder(c);
            if (LOUD.equals(channel)) {
                b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            }
        }
        return b.setSmallIcon(R.drawable.ic_tile).setColor(Color.parseColor(Ui.DARK));
    }

    private static Uri uri(String id) { return Uri.parse("focusguard://study/" + Uri.encode(id)); }

    private static PendingIntent launch(Context c, String id, boolean finish) {
        Intent i = new Intent(c, StudyLaunchActivity.class).setData(uri(id)).putExtra("finish", finish)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, finish ? 41 : 40, i, FLAGS);
    }

    private static PendingIntent send(Context c, String action, String id) {
        return PendingIntent.getBroadcast(c, 42,
                new Intent(c, StudyReceiver.class).setAction(action).setData(uri(id)), FLAGS);
    }

    private static Notification.Action action(Context c, String label, PendingIntent pi) {
        return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_tile), label, pi).build();
    }

    private static void post(Context c, String tag, int id, Notification n) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        try {
            nm.notify(tag, id, n);
        } catch (SecurityException ignored) {
        }
    }

    private static void cancel(Context c, String tag, int id) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(tag, id);
    }
}
