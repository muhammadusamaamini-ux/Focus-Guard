package com.usama.focusguard;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/** Study time by month and by year, compared with the one before. */
public class StudyStatsActivity extends Activity {

    private Map<String, Long> log;
    private boolean yearly;
    private int year;
    private int month;       // 1 to 12
    private int nowYear;
    private int nowMonth;
    private int picked = -1; // a tapped day
    private Ui.Segments modes;
    private TextView label;
    private ImageView next;
    private LinearLayout body;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(StudyLogic.dayStart(System.currentTimeMillis()));
        nowYear = year = cal.get(Calendar.YEAR);
        nowMonth = month = cal.get(Calendar.MONTH) + 1;
        if (savedInstanceState != null) {
            yearly = savedInstanceState.getBoolean("yearly");
            year = savedInstanceState.getInt("year", year);
            month = savedInstanceState.getInt("month", month);
        }

        LinearLayout col = Ui.page(this);
        LinearLayout head = Ui.row(this);
        ImageView back = Ui.iconButton(this, R.drawable.i_arrow_left, "Back", Ui.PAPER, Ui.INK, 22);
        back.setOnClickListener(v -> finish());
        head.addView(back, Ui.square(this, 46, 0));
        head.addView(Ui.text(this, "Study stats", 22, Ui.INK, true), Ui.weight(this, 1f, 4));
        col.addView(head);

        modes = new Ui.Segments(this, new String[]{"Month", "Year"}, k -> {
            yearly = k == 1;
            picked = -1;
            show();
        });
        modes.setBackground(Ui.round(this, Ui.CARD, 14));
        col.addView(modes, Ui.top(this, 12));

        LinearLayout nav = Ui.row(this);
        ImageView prev = Ui.iconButton(this, R.drawable.i_arrow_left, "Earlier", Ui.TINT, Ui.ACCENT, 13);
        prev.setOnClickListener(v -> move(-1));
        label = Ui.text(this, "", 17, Ui.INK, true);
        label.setGravity(Gravity.CENTER);
        next = Ui.iconButton(this, R.drawable.i_arrow_left, "Later", Ui.TINT, Ui.ACCENT, 13);
        next.setRotation(180f);
        next.setOnClickListener(v -> move(1));
        nav.addView(prev, Ui.square(this, 44, 0));
        nav.addView(label, Ui.weight(this, 1f, 8));
        nav.addView(next, Ui.square(this, 44, 8));
        col.addView(nav, Ui.top(this, 14));

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("yearly", yearly);
        out.putInt("year", year);
        out.putInt("month", month);
    }

    @Override
    protected void onResume() {
        super.onResume();
        log = StudyLog.all(this);
        show();
    }

    private void move(int by) {
        picked = -1;
        if (yearly) {
            year += by;
        } else {
            month += by;
            if (month < 1) {
                month = 12;
                year--;
            } else if (month > 12) {
                month = 1;
                year++;
            }
        }
        if (year > nowYear || year == nowYear && month > nowMonth) {
            year = nowYear;
            month = nowMonth;
        }
        show();
    }

    private static String monthName(int m) { return new DateFormatSymbols().getMonths()[m - 1]; }

    private void show() {
        modes.select(yearly ? 1 : 0);
        label.setText(yearly ? String.valueOf(year) : monthName(month) + " " + year);
        Ui.enable(next, yearly ? year < nowYear : year < nowYear || month < nowMonth);
        body.removeAllViews();

        StudyLogic.Totals t = StudyLogic.totals(log, year, yearly ? 0 : month);
        int prevYear = yearly || month == 1 ? year - 1 : year;
        int prevMonth = yearly ? 0 : month == 1 ? 12 : month - 1;
        StudyLogic.Totals before = StudyLogic.totals(log, prevYear, prevMonth);
        String beforeName = yearly ? String.valueOf(prevYear) : monthName(prevMonth);

        LinearLayout sum = Ui.card(this, Ui.CARD);
        sum.addView(Ui.text(this, "Study time", 13, Ui.MUTED, false));
        sum.addView(Ui.text(this, Prefs.duration(t.total), 28, Ui.INK, true));
        String line = t.days == 0 ? "No study recorded yet" : "Studied on " + t.days + (t.days == 1 ? " day" : " days")
                + ", about " + Prefs.duration(t.total / t.days) + " each";
        sum.addView(Ui.text(this, line, 14, Ui.MUTED, false), Ui.top(this, 2));
        if (before.total > 0L) {
            long diff = t.total - before.total;
            sum.addView(Ui.text(this, Math.abs(diff) < Rules.MIN ? "Same as " + beforeName
                    : Prefs.duration(Math.abs(diff)) + (diff > 0 ? " more than " : " less than ") + beforeName,
                    14, diff >= 0 ? Ui.ACCENT : Ui.MUTED, true), Ui.top(this, 6));
        }
        body.addView(sum, Ui.top(this, 14));

        LinearLayout chart = Ui.card(this, Ui.CARD);
        chart.addView(Ui.text(this, yearly ? "Each month" : "Each day", 16, Ui.INK, true));
        int n = 12;
        if (!yearly) {
            Calendar cal = Calendar.getInstance();
            cal.clear();
            cal.set(year, month - 1, 1);
            n = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        }
        long[] vals = new long[n];
        String[] names = new String[n];
        String[] shortMonths = new DateFormatSymbols().getShortMonths();
        for (int i = 0; i < n; i++) {
            vals[i] = t.slots[i];
            if (yearly) names[i] = shortMonths[i].substring(0, Math.min(1, shortMonths[i].length()));
            else if (i == 0 || (i + 1) % 5 == 0) names[i] = String.valueOf(i + 1);
        }
        TextView note = Ui.text(this, yearly ? "Tap a month to open it"
                : picked >= 0 && picked < n ? (picked + 1) + " " + monthName(month) + ": " + Prefs.duration(vals[picked])
                : "Tap a day to see its time", 13, Ui.MUTED, false);
        chart.addView(note, Ui.top(this, 2));
        BarView bars = new BarView(this, 170);
        bars.setFormat(v -> "");
        bars.setData(vals, names, yearly ? -1 : picked);
        bars.setOnPick(i -> {
            if (yearly) {
                if (year == nowYear && i + 1 > nowMonth) return;
                yearly = false;
                month = i + 1;
                picked = -1;
            } else {
                picked = i;
            }
            show();
        });
        chart.addView(bars, Ui.top(this, 8));
        body.addView(chart, Ui.top(this, 12));

        if (!t.perTask.isEmpty()) {
            body.addView(Ui.section(this, "By task"), Ui.top(this, 20));
            LinearLayout list = Ui.card(this, Ui.CARD);
            List<Map.Entry<String, Long>> rows = new ArrayList<>(t.perTask.entrySet());
            rows.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
            long max = Math.max(1L, rows.get(0).getValue());
            for (int i = 0; i < rows.size(); i++) {
                list.addView(taskRow(rows.get(i), t, max), Ui.top(this, i == 0 ? 0 : 16));
            }
            body.addView(list, Ui.top(this, 8));
        }
        body.addView(Ui.text(this, "Recording started when this version was installed. Uninstalling Focus Guard "
                + "deletes these stats; updating keeps them.", 13, Ui.MUTED, false), Ui.top(this, 16));
    }

    private View taskRow(Map.Entry<String, Long> e, StudyLogic.Totals t, long max) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.text(this, StudyLog.name(this, e.getKey()), 15, Ui.INK, true), Ui.weight(this, 1f, 0));
        Integer d = t.daysPerTask.get(e.getKey());
        int days = d == null ? 0 : d;
        top.addView(Ui.text(this, Prefs.duration(e.getValue()) + " · " + days + (days == 1 ? " day" : " days"),
                13, Ui.MUTED, false));
        box.addView(top);
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Ui.round(this, Ui.TRACK, 4));
        float f = Math.max(0.02f, e.getValue() / (float) max);
        View fill = new View(this);
        fill.setBackground(Ui.round(this, Ui.ACCENT, 4));
        track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(this, 6), f));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, Ui.dp(this, 6), 1f - f + 0.0001f));
        box.addView(track, Ui.top(this, 7));
        return box;
    }
}
