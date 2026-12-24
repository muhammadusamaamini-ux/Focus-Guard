package com.usama.focusguard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Keeps the blocker alive. Some phones stop background apps to save battery; this wakes up
 * every 2 minutes and starts the blocker again if it was stopped. An exact alarm is one of the
 * few things Android allows to restart a background service.
 */
public class Watchdog extends BroadcastReceiver {

    private static final long EVERY = 2 * 60_000L;

    @Override
    public void onReceive(Context c, Intent i) {
        if (GuardService.instance == null) GuardService.start(c);
        schedule(c);
    }

    private static PendingIntent intent(Context c) {
        Intent i = new Intent(c, Watchdog.class).setAction("com.usama.focusguard.WATCHDOG");
        return PendingIntent.getBroadcast(c, 31, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Sets the next check. delayMs = 0 means the usual 2 minutes. */
    public static void schedule(Context c, long delayMs) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + (delayMs > 0 ? delayMs : EVERY);
        PendingIntent pi = intent(c);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Exception e) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    public static void schedule(Context c) { schedule(c, 0L); }
}
