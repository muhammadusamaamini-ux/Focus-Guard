package com.usama.focusguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the blocker and study reminders again after a restart, an update, or a clock change. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        GuardService.start(c);
        Study.restore(c);
    }
}
