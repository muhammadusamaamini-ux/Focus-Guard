package com.usama.focusguard;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The Study tab, and the green "next up" card that Home shows too. */
final class StudyPanel {

    private final Activity a;
    private final LinearLayout hero;
    private final LinearLayout body;

    StudyPanel(Activity a, LinearLayout col) {
        this.a = a;
        LinearLayout head = Ui.row(a);
        head.addView(Ui.text(a, "Study plan", 26, Ui.INK, true), Ui.weight(a, 1f, 0));
        ImageView add = Ui.iconButton(a, R.drawable.i_plus, "Add a study task", Ui.TINT, Ui.ACCENT, 13);
        add.setOnClickListener(v -> a.startActivity(new Intent(a, StudyEditActivity.class)));
        head.addView(add, Ui.square(a, 46, 8));
        col.addView(head);
        hero = new LinearLayout(a);
        hero.setOrientation(LinearLayout.VERTICAL);
        col.addView(hero, Ui.top(a, 14));
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body);
    }

    void tick() {
        if (tickHero(a, hero)) refresh();
    }

    void refresh() {
        hero(a, hero, this::refresh);
        body.removeAllViews();

        NotificationManager nm = a.getSystemService(NotificationManager.class);
        if (nm != null && !nm.areNotificationsEnabled()) {
            LinearLayout card = Ui.card(a, Ui.WARN);
            card.addView(Ui.text(a, "Notifications are off, so reminders can't appear.", 14, Ui.INK, false));
            Button b = Ui.button(a, "Allow notifications", false);
            b.setOnClickListener(v -> a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + a.getPackageName()))));
            card.addView(b, Ui.top(a, 10));
            body.addView(card, Ui.top(a, 12));
        }
        body.addView(wakeCard(), Ui.top(a, 12));

        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(StudyLogic.dayStart(System.currentTimeMillis()));
        StudyLogic.Totals month = StudyLogic.totals(StudyLog.all(a), cal.get(java.util.Calendar.YEAR),
                cal.get(java.util.Calendar.MONTH) + 1);
        LinearLayout stats = Ui.listCard(a);
        stats.addView(Ui.listRow(a, R.drawable.i_chart_column, "Study stats", month.total == 0L
                        ? "Your time by month and year"
                        : "This month: " + Prefs.duration(month.total) + " on " + month.days
                        + (month.days == 1 ? " day" : " days"),
                v -> a.startActivity(new Intent(a, StudyStatsActivity.class))));
        body.addView(stats, Ui.top(a, 12));

        List<StudyTask> today = new ArrayList<>();
        List<StudyTask> other = new ArrayList<>();
        for (StudyTask t : Study.tasks(a)) (Study.isToday(a, t) ? today : other).add(t);
        group("Today", today, true);
        group("Other days", other, false);

        body.addView(Ui.text(a, "In YouTube, open a playlist, tap Share and choose Focus Guard to add it here.",
                13, Ui.MUTED, false), Ui.top(a, 18));
    }

    private void group(String title, List<StudyTask> tasks, boolean today) {
        if (tasks.isEmpty()) return;
        body.addView(Ui.section(a, title), Ui.top(a, 20));
        for (int i = 0; i < tasks.size(); i++) {
            body.addView(taskRow(tasks.get(i), today), Ui.top(a, i == 0 ? 8 : 10));
        }
    }

    private View wakeCard() {
        boolean up = Study.awakeToday(a);
        LinearLayout row = Ui.row(a);
        row.setBackground(Ui.round(a, Ui.CARD, 20));
        row.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
        row.addView(Ui.iconTile(a, R.drawable.i_sun, Ui.WARN, Ui.dark ? Ui.GOLD : "#8A5F00"), Ui.square(a, 42, 0));
        row.addView(words(up ? "Awake since " + time(Study.wokeAt(a)) : "Just woke up?",
                up ? "Reminders are timed from this" : "Tap to set today's reminders"), Ui.weight(a, 1f, 12));
        Button b = Ui.chip(a, up ? "Reset" : "I'm awake");
        if (!up) Ui.setChip(a, b, true);
        b.setOnClickListener(v -> {
            if (!up) {
                wake();
                return;
            }
            new android.app.AlertDialog.Builder(a)
                    .setTitle("Did you wake up just now?")
                    .setMessage("Reminders set to \"after waking\" will be timed from now.")
                    .setPositiveButton("Yes, just now", (d, w) -> wake())
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        row.addView(b);
        return row;
    }

    private void wake() {
        Study.awake(a);
        Rules.toast(a, "Today's reminders are set.");
        refresh();
    }

    private View taskRow(StudyTask t, boolean today) {
        boolean ready = Study.ready(a, t);
        boolean done = Study.doneToday(a, t.id);
        LinearLayout row = Ui.row(a);
        row.setBackground(Ui.round(a, Ui.CARD, 20));
        row.setClipToOutline(true);
        row.setPadding(Ui.dp(a, 14), Ui.dp(a, 13), Ui.dp(a, 14), Ui.dp(a, 13));
        row.addView(Ui.iconTile(a, t.icon(), Ui.TINT, Ui.ACCENT), Ui.square(a, 42, 0));

        long due = Study.dueToday(a, t);
        String sub = !ready ? missing(t)
                : Prefs.duration(t.minutes * Rules.MIN) + " · " + (done ? "done"
                : today && due > 0L ? time(due) : Study.when(a, t));
        row.addView(words(t.name, sub), Ui.weight(a, 1f, 12));

        ImageView go;
        if (!ready) go = Ui.iconButton(a, R.drawable.i_settings, "Set up " + t.name, Ui.WARN, Ui.INK, 22);
        else if (done) go = Ui.iconButton(a, R.drawable.i_check, "Done. Start " + t.name + " again", Ui.TINT, Ui.ACCENT, 22);
        else go = Ui.iconButton(a, R.drawable.i_play, "Start " + t.name, Ui.ACCENT, Ui.ON_ACCENT, 22);
        go.setOnClickListener(v -> open(a, t, ready));
        row.addView(go, Ui.square(a, 44, 10));
        Ui.tappable(row, v -> edit(a, t));
        return row;
    }

    private LinearLayout words(String title, String sub) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(a, title, 16, Ui.INK, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        l.addView(t);
        l.addView(Ui.text(a, sub, 13, Ui.MUTED, false));
        return l;
    }

    private String time(long when) { return clock(a, when); }

    // ---------- shared with Home ----------

    private static String clock(Activity a, long when) {
        return android.text.format.DateFormat.getTimeFormat(a).format(new Date(when));
    }

    private static String missing(StudyTask t) {
        return StudyTask.VIDEO.equals(t.type) ? "Add a YouTube playlist"
                : StudyTask.LINK.equals(t.type) ? "Add the website link" : "Choose which app to open";
    }

    private static void edit(Activity a, StudyTask t) {
        a.startActivity(new Intent(a, StudyEditActivity.class).putExtra("id", t.id));
    }

    private static void open(Activity a, StudyTask t, boolean ready) {
        if (ready) Study.start(a, t.id);
        else edit(a, t);
    }

    /** Updates the countdown on the green card. Returns true when the card has to be drawn again. */
    static boolean tickHero(Activity a, LinearLayout box) {
        View v = box.findViewWithTag("left");
        if (v == null) return !Study.currentId(a).isEmpty() && Study.running(a);
        if (!Study.running(a)) return true;
        ((TextView) v).setText(Prefs.format(Study.left(a)));
        return false;
    }

    /** The green card: what's running now, or what to do next. */
    static void hero(Activity a, LinearLayout box, Runnable changed) {
        box.removeAllViews();
        LinearLayout card = Ui.card(a, Ui.DARK);
        card.setBackground(Ui.round(a, Ui.DARK, 24));
        int p = Ui.dp(a, 18);
        card.setPadding(p, p, p, p);

        StudyTask cur = Study.find(a, Study.currentId(a));
        StudyTask next = cur == null ? Study.next(a) : null;
        if (cur != null) {
            boolean over = Study.isOver(a);
            card.addView(Ui.text(a, over ? "Your time is over" : "Studying now", 13, Ui.SOFT, false));
            card.addView(Ui.text(a, cur.name, 22, Ui.LIGHT, true), Ui.top(a, 2));
            if (!over) {
                TextView left = Ui.text(a, Prefs.format(Study.left(a)), 34, Ui.GOLD, true);
                left.setTag("left");
                card.addView(left, Ui.top(a, 4));
            }
            LinearLayout r = Ui.row(a);
            Button first = Ui.goldButton(a, over ? "Finish" : "Go back to it");
            first.setOnClickListener(v -> {
                if (over) {
                    Study.finish(a);
                    changed.run();
                } else {
                    Study.start(a, cur.id);
                }
            });
            r.addView(first, Ui.weight(a, 1f, 0));
            int more = Math.min(Study.STEP, Study.extraLeft(a));
            if (!over || more > 0) {
                Button second = Ui.darkButton(a, over ? "+" + more + " min" : "Stop");
                second.setOnClickListener(v -> {
                    if (over) Study.extend(a);
                    else Study.finish(a);
                    changed.run();
                });
                r.addView(second, Ui.weight(a, 1f, 8));
            }
            card.addView(r, Ui.top(a, 14));
        } else if (next != null) {
            boolean ready = Study.ready(a, next);
            long due = Study.dueToday(a, next);
            card.addView(Ui.text(a, due <= 0L ? "Next up" : due <= System.currentTimeMillis()
                    ? "Ready now" : "Next up · " + clock(a, due), 13, Ui.SOFT, false));
            card.addView(Ui.text(a, next.name, 22, Ui.LIGHT, true), Ui.top(a, 2));
            String place = Study.place(a, next);
            card.addView(Ui.text(a, ready ? Prefs.duration(next.minutes * Rules.MIN)
                    + (place.isEmpty() ? "" : " · " + place) : missing(next), 13, Ui.SOFT, false), Ui.top(a, 2));
            Button go = Ui.goldButton(a, ready ? "Start now" : "Set up");
            go.setOnClickListener(v -> open(a, next, ready));
            card.addView(go, Ui.top(a, 14));
        } else {
            card.addView(Ui.text(a, "All done for today", 22, Ui.LIGHT, true));
            card.addView(Ui.text(a, "Well done. Rest, or start any task again from the Study tab.", 13,
                    Ui.SOFT, false), Ui.top(a, 4));
        }
        card.addView(progress(a), Ui.top(a, 14));
        box.addView(card);
    }

    private static View progress(Activity a) {
        int all = 0, done = 0;
        for (StudyTask t : Study.tasks(a)) {
            if (!Study.isToday(a, t)) continue;
            all++;
            if (Study.doneToday(a, t.id)) done++;
        }
        LinearLayout row = Ui.row(a);
        LinearLayout track = new LinearLayout(a);
        track.setBackground(Ui.round(a, Ui.DARK_BUTTON, 3));
        View fill = new View(a);
        fill.setBackground(Ui.round(a, Ui.GOLD, 3));
        track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(a, 6), done));
        track.addView(new View(a), new LinearLayout.LayoutParams(0, Ui.dp(a, 6), Math.max(all - done, all == 0 ? 1 : 0)));
        row.addView(track, Ui.weight(a, 1f, 0));
        TextView t = Ui.text(a, done + " of " + all + " today", 13, Ui.SOFT, false);
        t.setGravity(Gravity.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Ui.dp(a, 10));
        row.addView(t, lp);
        return row;
    }
}
