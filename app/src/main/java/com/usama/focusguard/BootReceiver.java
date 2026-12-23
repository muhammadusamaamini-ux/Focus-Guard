package com.usama.focusguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the blocker again after the phone restarts or Focus Guard is updated. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        GuardService.start(c);
    }
}
