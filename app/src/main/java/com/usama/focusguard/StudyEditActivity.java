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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

/** Add or change one study task. */
public class StudyEditActivity extends Activity {

    private static final String[] TYPES = {StudyTask.APP, StudyTask.LINK, StudyTask.VIDEO};

    private StudyTask task;
    private boolean isNew;
    private EditText name;
    private Ui.Segments types;
    private LinearLayout openBox;
    private Ui.Stepper minutes;
    private Ui.Stepper extra;
    private Switch remind;
    private LinearLayout remindBox;
    private Ui.Segments modes;
    private LinearLayout timeRow;
    private TextView timeText;
    private Ui.Stepper wakeMin;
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
            Study.ready(this, task);   // fills in Engineer's Desk or Book Shelf if installed
        }

        LinearLayout col = Ui.page(this);
        LinearLayout head = Ui.row(this);
        ImageView back = Ui.iconButton(this, R.drawable.i_arrow_left, "Back", Ui.PAPER, Ui.INK, 22);
        back.setOnClickListener(v -> finish());
        head.addView(back, Ui.square(this, 46, 0));
        head.addView(Ui.text(this, isNew ? "New task" : task.name, 22, Ui.INK, true), Ui.weight(this, 1f, 4));
        if (!isNew) {
            ImageView del = Ui.iconButton(this, R.drawable.i_trash_2, "Delete this task", Ui.PAPER, Ui.RED, 22);
            del.setOnClickListener(v -> confirmDelete());
            head.addView(del, Ui.square(this, 46, 4));
        }
        col.addView(head);

        col.addView(Ui.section(this, "Name"), Ui.top(this, 12));
        name = new EditText(this);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(task.name);
        name.setHint("For example, Arabic");
        name.setHintTextColor(Color.parseColor(Ui.MUTED));
        Ui.styleInput(this, name);
        name.setBackground(Ui.round(this, Ui.CARD, 16));
        col.addView(name, Ui.top(this, 8));

        col.addView(Ui.section(this, "Opens"), Ui.top(this, 20));
        LinearLayout what = Ui.card(this, Ui.CARD);
        types = new Ui.Segments(this, new String[]{"App", "Website", "YouTube"}, k -> {
            if (!task.type.equals(TYPES[k])) task.link = "";
            task.type = TYPES[k];
            refresh();
        });
        what.addView(types);
        openBox = new LinearLayout(this);
        openBox.setOrientation(LinearLayout.VERTICAL);
        what.addView(openBox, Ui.top(this, 8));
        col.addView(what, Ui.top(this, 8));

        col.addView(Ui.section(this, "Time"), Ui.top(this, 20));
        LinearLayout time = Ui.card(this, Ui.CARD);
        minutes = new Ui.Stepper(this, "Study time", task.minutes, 1, 600, 5, v -> Prefs.duration(v * Rules.MIN));
        time.addView(minutes);
        extra = new Ui.Stepper(this, "Extra time allowed", task.extra, 0, 60, 1, v -> v == 0 ? "None" : v + " min");
        time.addView(extra, Ui.top(this, 12));
        time.addView(Ui.text(this, "When time is over, you can add 2 minutes at a time up to this much.", 13,
                Ui.MUTED, false), Ui.top(this, 10));
        col.addView(time, Ui.top(this, 8));

        col.addView(Ui.section(this, "Reminder"), Ui.top(this, 20));
        LinearLayout when = Ui.card(this, Ui.CARD);
        remind = toggle("Remind me", task.remind);
        remind.setOnCheckedChangeListener((b, on) -> refresh());
        when.addView(remind);
        remindBox = new LinearLayout(this);
        remindBox.setOrientation(LinearLayout.VERTICAL);
        modes = new Ui.Segments(this, new String[]{"Set time", "After waking"}, k -> setMode(k == 1));
        remindBox.addView(modes);
        timeRow = Ui.row(this);
        timeRow.setMinimumHeight(Ui.dp(this, 48));
        timeRow.addView(Ui.text(this, "Time", 15, Ui.INK, false), Ui.weight(this, 1f, 0));
        timeText = Ui.text(this, "", 15, Ui.ACCENT, true);
        timeRow.addView(timeText);
        Ui.tappable(timeRow, v -> pickTime());
        remindBox.addView(timeRow, Ui.top(this, 10));
        wakeMin = new Ui.Stepper(this, "Wait after waking", task.afterWake && task.at >= 0 ? task.at : 30,
                0, 1200, 15, v -> v == 0 ? "None" : Prefs.duration(v * Rules.MIN));
        remindBox.addView(wakeMin, Ui.top(this, 12));
        days = new DayPicker(this, task.days);
        remindBox.addView(days, Ui.top(this, 14));
        when.addView(remindBox, Ui.top(this, 14));
        col.addView(when, Ui.top(this, 8));

        LinearLayout more = Ui.card(this, Ui.CARD);
        block = toggle("Block distracting apps too", task.block);
        more.addView(block);
        more.addView(Ui.text(this, "Starts focus for the same time, and it can't be stopped early. For a website, "
                + "keep your browser off the distracting list.", 13, Ui.MUTED, false), Ui.top(this, 6));
        col.addView(more, Ui.top(this, 12));

        Button save = Ui.button(this, "Save", true);
        save.setOnClickListener(v -> save());
        col.addView(save, Ui.top(this, 20));
        refresh();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + task.name + "?")
                .setMessage("Its reminder and saved video position are removed.")
                .setPositiveButton("Delete", (d, w) -> {
                    Study.remove(this, task.id);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private Switch toggle(String label, boolean on) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        s.setTextColor(Color.parseColor(Ui.INK));
        s.setChecked(on);
        return s;
    }

    private void refresh() {
        int k = StudyTask.APP.equals(task.type) ? 0 : StudyTask.LINK.equals(task.type) ? 1 : 2;
        types.select(k);
        openBox.removeAllViews();
        boolean set = k == 0 ? !task.pkg.isEmpty() : !task.link.isEmpty();
        String title = !set ? new String[]{"Choose the app", "Add the link", "Add a playlist or video"}[k]
                : k == 0 ? Apps.label(this, task.pkg) : k == 1 ? Prefs.cleanDomain(task.link)
                : StudyLogic.youtube(task.link) != null && !StudyLogic.youtube(task.link)[0].isEmpty()
                ? "YouTube playlist" : "YouTube video";
        String sub = new String[]{"Tap to choose from your apps", "Opens in your browser",
                "Continues where you stopped"}[k];
        int icon = new int[]{R.drawable.i_smartphone, R.drawable.i_globe, R.drawable.i_list_video}[k];
        LinearLayout row = Ui.listRow(this, icon, title, sub, v -> {
            if (StudyTask.APP.equals(task.type)) pickApp();
            else askLink();
        });
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        openBox.addView(row);

        show(remindBox, remind.isChecked());
        modes.select(task.afterWake ? 1 : 0);
        show(timeRow, !task.afterWake);
        show(wakeMin, task.afterWake);
        timeText.setText(task.at < 0 || task.afterWake ? "Choose" : Prefs.clock(this, task.at));
    }

    private void show(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.GONE); }

    private void setMode(boolean afterWake) {
        if (task.afterWake == afterWake) return;
        task.afterWake = afterWake;
        task.at = -1;
        refresh();
    }

    private void askLink() {
        final boolean yt = StudyTask.VIDEO.equals(task.type);
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(task.link);
        input.setHint("Paste the link here");
        input.setHintTextColor(Color.parseColor(Ui.MUTED));
        Ui.styleInput(this, input);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), 0);
        wrap.addView(input, Ui.top(this, 0));
        new AlertDialog.Builder(this)
                .setTitle(yt ? "YouTube playlist or video" : "Website link")
                .setView(wrap)
                .setPositiveButton("OK", (d, w) -> {
                    String typed = input.getText().toString().trim();
                    if (!typed.isEmpty() && !typed.contains("://")) typed = "https://" + typed;
                    String url = StudyLogic.firstUrl(typed);
                    if (!typed.isEmpty() && (url.isEmpty() || yt && StudyLogic.youtube(url) == null)) {
                        Rules.toast(this, yt ? "That isn't a YouTube playlist or video link that can be used here."
                                : "That link doesn't look right.");
                        return;
                    }
                    task.link = url;
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
        input.requestFocus();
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

    private void save() {
        String n = name.getText().toString().trim();
        if (n.isEmpty()) {
            Rules.toast(this, "Give the task a name.");
            return;
        }
        task.remind = remind.isChecked();
        if (task.remind) {
            if (task.afterWake) task.at = wakeMin.get();
            if (task.at < 0) {
                Rules.toast(this, "Choose the reminder time, or turn the reminder off.");
                return;
            }
            if (days.getDays() == 0) {
                Rules.toast(this, "Pick at least one day.");
                return;
            }
        }
        task.name = n;
        task.minutes = minutes.get();
        task.extra = extra.get();
        task.days = days.getDays();
        task.block = block.isChecked();
        Study.put(this, task);
        Rules.toast(this, "Saved.");
        finish();
    }
}
