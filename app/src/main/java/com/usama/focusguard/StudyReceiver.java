package com.usama.focusguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Study plan alarms, and the notification buttons that don't open a screen. */
public class StudyReceiver extends BroadcastReceiver {

    static final String REMIND = "study.remind";
    static final String END = "study.end";
    static final String SNOOZE = "study.snooze";
    static final String EXTEND = "study.extend";
    static final String STOP = "study.stop";

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (REMIND.equals(a)) Study.checkReminders(c);
        else if (END.equals(a)) Study.timeUp(c);
        else if (EXTEND.equals(a)) Study.extend(c);
        else if (STOP.equals(a)) Study.finish(c);
        else if (SNOOZE.equals(a) && i.getData() != null) Study.snooze(c, i.getData().getLastPathSegment());
    }
}
