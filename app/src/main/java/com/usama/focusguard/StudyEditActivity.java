package com.usama.focusguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

/** Add or change one study task. */
public class StudyEditActivity extends Activity {

    private static final String[] TYPES = {StudyTask.APP, StudyTask.LINK, StudyTask.VIDEO};
    private static final String[] TYPE_NAMES = {"App", "Website", "YouTube"};

    private StudyTask task;
    private boolean isNew;
    private final Button[] typeChips = new Button[3];
    private EditText name;
    private Button appBtn;
    private EditText link;
    private TextView openNote;
    private EditText minutes;
    private EditText extra;
    private Switch remind;
    private Button fixedChip;
    private Button wakeChip;
    private Button timeBtn;
    private EditText wakeMin;
    private TextView wakeLabel;
    private DayPicker days;
    private Switch block;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra("id");
        task = id == null ? null : Study.find(this, id);
        isNew = task == null;
        if (isNew) {
            task = new StudyTask();
            String shared = getIntent().getStringExtra("link");
            if (shared != null) {
                task.type = StudyTask.VIDEO;
                task.link = shared;
            }
        } else {
            Study.ready(this, task);   // fills in Engineer's Desk or Shelfmark if installed
        }

        LinearLayout col = Ui.page(this);
        col.addView(Ui.text(this, isNew ? "New study task" : task.name, 26, Ui.INK, true));

        LinearLayout what = Ui.card(this, Ui.CARD);
        what.addView(Ui.text(this, "Name", 14, Ui.MUTED, false));
        name = input(task.name, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        what.addView(name, Ui.top(this, 4));
        what.addView(Ui.text(this, "What should open?", 14, Ui.MUTED, false), Ui.top(this, 14));
        LinearLayout types = Ui.row(this);
        for (int i = 0; i < 3; i++) {
            final String t = TYPES[i];
            typeChips[i] = Ui.chip(this, TYPE_NAMES[i]);
            typeChips[i].setOnClickListener(v -> {
                task.type = t;
                refresh();
            });
            types.addView(typeChips[i], Ui.weight(this, 1f, i == 0 ? 0 : 6));
        }
        what.addView(types, Ui.top(this, 6));
        appBtn = Ui.button(this, "", false);
        appBtn.setOnClickListener(v -> pickApp());
        what.addView(appBtn, Ui.top(this, 10));
        link = input(task.link, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        link.setHint("Paste the link here");
        link.setHintTextColor(Color.parseColor(Ui.MUTED));
        what.addView(link, Ui.top(this, 10));
        openNote = Ui.text(this, "", 13, Ui.MUTED, false);
        what.addView(openNote, Ui.top(this, 6));
        col.addView(what, Ui.top(this, 14));

        LinearLayout time = Ui.card(this, Ui.CARD);
        time.addView(Ui.text(this, "Study time (minutes)", 14, Ui.MUTED, false));
        minutes = input(String.valueOf(task.minutes), InputType.TYPE_CLASS_NUMBER);
        time.addView(minutes, Ui.top(this, 4));
        time.addView(Ui.text(this, "Extra time allowed (minutes)", 14, Ui.MUTED, false), Ui.top(this, 14));
        extra = input(String.valueOf(task.extra), InputType.TYPE_CLASS_NUMBER);
        time.addView(extra, Ui.top(this, 4));
        time.addView(Ui.text(this, "When the time is over you can add 2 minutes at a time, up to this much. A "
                + "YouTube video that can finish within it plays to its end.", 13, Ui.MUTED, false), Ui.top(this, 6));
        col.addView(time, Ui.top(this, 12));

        LinearLayout when = Ui.card(this, Ui.CARD);
        remind = toggle("Remind me", task.remind);
        remind.setOnCheckedChangeListener((b, on) -> refresh());
        when.addView(remind);
        LinearLayout modes = Ui.row(this);
        fixedChip = Ui.chip(this, "At a set time");
        fixedChip.setOnClickListener(v -> setMode(false));
        wakeChip = Ui.chip(this, "After waking");
        wakeChip.setOnClickListener(v -> setMode(true));
        modes.addView(fixedChip, Ui.weight(this, 1f, 0));
        modes.addView(wakeChip, Ui.weight(this, 1f, 6));
        when.addView(modes, Ui.top(this, 10));
        timeBtn = Ui.button(this, "", false);
        timeBtn.setOnClickListener(v -> pickTime());
        when.addView(timeBtn, Ui.top(this, 10));
        wakeLabel = Ui.text(this, "Minutes after you tap \"I'm awake\"", 14, Ui.MUTED, false);
        when.addView(wakeLabel, Ui.top(this, 12));
        wakeMin = input(String.valueOf(task.afterWake && task.at >= 0 ? task.at : 30), InputType.TYPE_CLASS_NUMBER);
        when.addView(wakeMin, Ui.top(this, 4));
        days = new DayPicker(this, task.days);
        when.addView(days, Ui.top(this, 12));
        col.addView(when, Ui.top(this, 12));

        LinearLayout more = Ui.card(this, Ui.CARD);
        block = toggle("Block distracting apps too", task.block);
        more.addView(block);
        more.addView(Ui.text(this, "Starts focus mode for the same minutes. Focus can't be stopped early. If this "
                + "task opens a website, your browser must not be on the distracting list.", 13, Ui.MUTED, false),
                Ui.top(this, 4));
        col.addView(more, Ui.top(this, 12));

        Button save = Ui.button(this, "Save", true);
        save.setOnClickListener(v -> save());
        col.addView(save, Ui.top(this, 18));
        if (!isNew) {
            Button del = Ui.button(this, "Delete this task", false);
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Delete " + task.name + "?")
                    .setMessage("Its reminder and saved video position are removed.")
                    .setPositiveButton("Delete", (d, w) -> {
                        Study.remove(this, task.id);
                        finish();
                    })
                    .setNegativeButton("Cancel", null)
                    .show());
            col.addView(del, Ui.top(this, 12));
        }
        refresh();
    }

    private EditText input(String value, int type) {
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        Ui.styleInput(this, e);
        return e;
    }

    private Switch toggle(String label, boolean on) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        s.setTextColor(Color.parseColor(Ui.INK));
        s.setChecked(on);
        return s;
    }

    private void refresh() {
        for (int i = 0; i < 3; i++) Ui.setChip(this, typeChips[i], TYPES[i].equals(task.type));
        boolean app = StudyTask.APP.equals(task.type);
        show(appBtn, app);
        show(link, !app);
        appBtn.setText(task.pkg.isEmpty() ? "Choose the app" : Apps.label(this, task.pkg) + " · change");
        openNote.setText(app ? "The app opens from its start. Whether it returns to your last page depends on that app."
                : StudyTask.VIDEO.equals(task.type)
                ? "A playlist or a single video. It plays inside Focus Guard and continues from where you stopped."
                : "Opens in your browser. The website keeps your course progress.");
        boolean on = remind.isChecked();
        show(fixedChip, on);
        show(wakeChip, on);
        show(timeBtn, on && !task.afterWake);
        show(wakeLabel, on && task.afterWake);
        show(wakeMin, on && task.afterWake);
        show(days, on);
        Ui.setChip(this, fixedChip, !task.afterWake);
        Ui.setChip(this, wakeChip, task.afterWake);
        timeBtn.setText(task.at < 0 || task.afterWake ? "Choose the time" : Prefs.clock(this, task.at));
    }

    private void show(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.GONE); }

    private void setMode(boolean afterWake) {
        if (task.afterWake == afterWake) return;
        task.afterWake = afterWake;
        task.at = -1;
        refresh();
    }

    private void pickTime() {
        int cur = task.at >= 0 ? task.at : 12 * 60;
        new TimePickerDialog(this, (view, h, m) -> {
            task.at = h * 60 + m;
            refresh();
        }, cur / 60, cur % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void pickApp() {
        Rules.toast(this, "Loading your apps…");
        new Thread(() -> {
            final List<Apps.Item> all = Apps.load(this);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                String[] names = new String[all.size()];
                for (int i = 0; i < names.length; i++) names[i] = all.get(i).label;
                new AlertDialog.Builder(this)
                        .setTitle("Which app?")
                        .setItems(names, (d, w) -> {
                            task.pkg = all.get(w).pkg;
                            refresh();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }).start();
    }

    private static int number(EditText e) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private void save() {
        String n = name.getText().toString().trim();
        int m = number(minutes);
        int x = number(extra);
        if (n.isEmpty()) {
            Rules.toast(this, "Give the task a name.");
            return;
        }
        if (m < 1 || m > 600 || x < 0 || x > 60) {
            Rules.toast(this, "Study time must be 1 to 600 minutes, and extra time 0 to 60.");
            return;
        }
        if (!StudyTask.APP.equals(task.type)) {
            String typed = link.getText().toString().trim();
            if (!typed.isEmpty() && !typed.contains("://")) typed = "https://" + typed;
            String url = StudyLogic.firstUrl(typed);
            if (!typed.isEmpty() && (url.isEmpty()
                    || StudyTask.VIDEO.equals(task.type) && StudyLogic.youtube(url) == null)) {
                Rules.toast(this, StudyTask.VIDEO.equals(task.type)
                        ? "That isn't a YouTube playlist or video link that can be used here."
                        : "That link doesn't look right.");
                return;
            }
            task.link = url;
        }
        task.remind = remind.isChecked();
        if (task.remind) {
            if (task.afterWake) task.at = number(wakeMin);
            if (task.at < 0 || task.afterWake && task.at > 1200) {
                Rules.toast(this, "Choose when to be reminded.");
                return;
            }
            if (days.getDays() == 0) {
                Rules.toast(this, "Pick at least one day.");
                return;
            }
        }
        task.name = n;
        task.minutes = m;
        task.extra = x;
        task.days = days.getDays();
        task.block = block.isChecked();
        Study.put(this, task);
        Rules.toast(this, "Saved.");
        finish();
    }
}
