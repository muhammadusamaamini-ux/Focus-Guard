package com.usama.focusguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The study plan: what to study, for how long, and when to be reminded. */
public class StudyActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private TextView countdown;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (countdown != null) {
                if (!Study.running(StudyActivity.this)) refresh();
                else countdown.setText(Prefs.format(Study.left(StudyActivity.this)) + " left");
            }
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        LinearLayout col = Ui.page(this);
        col.addView(Ui.text(this, "Study plan", 26, Ui.INK, true));
        col.addView(Ui.text(this, "A reminder opens the right app, course or video and starts the timer.",
                14, Ui.MUTED, false), Ui.top(this, 4));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body, Ui.top(this, 4));
        if (savedInstanceState == null) receiveShare(getIntent());
    }

    @Override
    protected void onResume() {
        super.onResume();
        Study.checkReminders(this);
        refresh();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        body.removeAllViews();
        countdown = null;

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && !nm.areNotificationsEnabled()) {
            hint("Notifications are off, so reminders can't appear.", "Allow notifications",
                    new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
        }

        StudyTask cur = Study.find(this, Study.currentId(this));
        if (cur != null) {
            LinearLayout card = Ui.card(this, Ui.WARN);
            card.addView(Ui.text(this, cur.emoji() + " " + cur.name, 17, Ui.INK, true));
            TextView state = Ui.text(this, Study.isOver(this) ? "Your time is over"
                    : Prefs.format(Study.left(this)) + " left", 15, Ui.INK, false);
            card.addView(state, Ui.top(this, 2));
            if (!Study.isOver(this)) countdown = state;
            LinearLayout r = Ui.row(this);
            if (!Study.isOver(this)) {
                Button go = Ui.button(this, "Go back to it", false);
                go.setOnClickListener(v -> Study.start(this, cur.id));
                r.addView(go, Ui.weight(this, 1f, 0));
            }
            Button stop = Ui.button(this, Study.isOver(this) ? "Finish" : "Stop", false);
            stop.setOnClickListener(v -> {
                Study.finish(this);
                refresh();
            });
            r.addView(stop, Ui.weight(this, 1f, Study.isOver(this) ? 0 : 8));
            card.addView(r, Ui.top(this, 10));
            body.addView(card, Ui.top(this, 12));
        }

        LinearLayout wake = Ui.card(this, Ui.CARD);
        boolean up = Study.awakeToday(this);
        wake.addView(Ui.text(this, up ? "☀️ Awake since " + android.text.format.DateFormat.getTimeFormat(this)
                .format(new java.util.Date(Study.wokeAt(this))) : "☀️ Just woke up?", 17, Ui.INK, true));
        wake.addView(Ui.text(this, "Tap this when you wake up. Tasks set to \"after waking\" are timed from it.",
                13, Ui.MUTED, false), Ui.top(this, 2));
        Button awake = Ui.button(this, up ? "I woke up just now (restart)" : "I'm awake", !up);
        awake.setOnClickListener(v -> {
            Study.awake(this);
            Rules.toast(this, "Good to see you. Today's reminders are set.");
            refresh();
        });
        wake.addView(awake, Ui.top(this, 10));
        body.addView(wake, Ui.top(this, 12));

        for (StudyTask t : Study.tasks(this)) body.addView(taskCard(t), Ui.top(this, 12));

        Button add = Ui.button(this, "+ Add a study task", false);
        add.setOnClickListener(v -> startActivity(new Intent(this, StudyEditActivity.class)));
        body.addView(add, Ui.top(this, 16));
        body.addView(Ui.text(this, "Tip: in YouTube, open a playlist, tap Share and choose Focus Guard to use it "
                + "for a language.", 13, Ui.MUTED, false), Ui.top(this, 12));
    }

    private LinearLayout taskCard(StudyTask t) {
        boolean ready = Study.ready(this, t);
        LinearLayout card = Ui.card(this, Ui.CARD);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, t.emoji() + " " + t.name, 17, Ui.INK, true), Ui.weight(this, 1f, 0));
        if (Study.doneToday(this, t.id)) head.addView(Ui.text(this, "✅ Done", 14, Ui.MUTED, true));
        card.addView(head);
        card.addView(Ui.text(this, t.minutes + " min · " + Study.when(this, t), 14, Ui.MUTED, false),
                Ui.top(this, 2));
        if (!ready) {
            card.addView(Ui.text(this, StudyTask.VIDEO.equals(t.type) ? "⚠️ Add a YouTube playlist or video"
                    : StudyTask.LINK.equals(t.type) ? "⚠️ Add the website link"
                    : "⚠️ Install the app, or choose which app to open", 14, Ui.INK, false), Ui.top(this, 4));
        }
        LinearLayout r = Ui.row(this);
        Button go = Ui.button(this, ready ? "Start" : "Set up", false);
        go.setOnClickListener(v -> {
            if (ready) Study.start(this, t.id);
            else edit(t.id);
        });
        r.addView(go, Ui.weight(this, 1f, 0));
        Button edit = Ui.chip(this, "Edit");
        edit.setOnClickListener(v -> edit(t.id));
        r.addView(edit, Ui.weight(this, 1f, 8));
        card.addView(r, Ui.top(this, 10));
        return card;
    }

    private void edit(String id) {
        startActivity(new Intent(this, StudyEditActivity.class).putExtra("id", id));
    }

    private void hint(String text, String button, Intent open) {
        LinearLayout card = Ui.card(this, Ui.WARN);
        card.addView(Ui.text(this, text, 14, Ui.INK, false));
        Button b = Ui.button(this, button, false);
        b.setOnClickListener(v -> startActivity(open));
        card.addView(b, Ui.top(this, 8));
        body.addView(card, Ui.top(this, 12));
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
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
