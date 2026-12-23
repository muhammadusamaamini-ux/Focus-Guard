package com.usama.focusguard;

import android.app.Activity;
import android.os.Bundle;

/** Invisible: a study notification was tapped. Opens the task, or closes it when the time is over. */
public class StudyLaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            if (getIntent().getBooleanExtra("finish", false)) {
                if (StudyPlayerActivity.open != null) StudyPlayerActivity.open.finish();
                Study.finish(this);
                Study.goHome(this);
            } else if (getIntent().getData() != null) {
                Study.start(this, getIntent().getData().getLastPathSegment());
            }
        }
        finish();
    }
}
