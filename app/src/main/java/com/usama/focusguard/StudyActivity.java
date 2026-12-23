package com.usama.focusguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/** The study plan as its own screen: opened from YouTube's Share menu to save a playlist. */
public class StudyActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private StudyPanel panel;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            panel.tick();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        panel = new StudyPanel(this, Ui.page(this));
        if (savedInstanceState == null) receiveShare(getIntent());
    }

    @Override
    protected void onResume() {
        super.onResume();
        Study.checkReminders(this);
        panel.refresh();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 1000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    /** YouTube > Share > Focus Guard: ask which task the playlist or video is for. */
    private void receiveShare(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        final String link = StudyLogic.firstUrl(i.getStringExtra(Intent.EXTRA_TEXT));
        if (StudyLogic.youtube(link) == null) {
            Rules.toast(this, "That isn't a YouTube playlist or video that can be used here.");
            return;
        }
        final List<StudyTask> videos = new ArrayList<>();
        for (StudyTask t : Study.tasks(this)) if (StudyTask.VIDEO.equals(t.type)) videos.add(t);
        String[] names = new String[videos.size() + 1];
        for (int k = 0; k < videos.size(); k++) names[k] = videos.get(k).name;
        names[videos.size()] = "+ New task";
        new AlertDialog.Builder(this)
                .setTitle("Use this for which task?")
                .setItems(names, (d, w) -> {
                    if (w == videos.size()) {
                        startActivity(new Intent(this, StudyEditActivity.class).putExtra("link", link));
                        return;
                    }
                    StudyTask t = videos.get(w);
                    t.link = link;
                    Study.put(this, t);
                    Rules.toast(this, "Saved for " + t.name + ".");
                    panel.refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
