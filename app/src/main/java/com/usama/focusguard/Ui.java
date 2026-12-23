package com.usama.focusguard;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared look for every screen. */
public final class Ui {

    private Ui() {}

    // Fixed colours (same in light and dark)
    public static final String DARK = "#17503F";     // block screen, "next up" card
    public static final String LIGHT = "#FFFFFF";
    public static final String GOLD = "#F2B93B";
    public static final String ON_GOLD = "#1B2A24";
    public static final String SOFT = "#BFD8CE";
    public static final String DARK_BUTTON = "#2A6552";

    // Theme colours (set by applyTheme)
    public static String INK = "#12211C";     // main text
    public static String PAPER = "#F2F5F3";   // page background
    public static String MUTED = "#62716B";   // secondary text
    public static String CARD = "#FFFFFF";    // card background
    public static String WARN = "#FFF1CF";    // warning card
    public static String RED = "#B3261E";
    public static String TRACK = "#E4E9E6";   // empty part of bars and rings, thin lines
    public static String ACCENT = "#17694F";  // main buttons, selected things
    public static String ON_ACCENT = "#FFFFFF";
    public static String TINT = "#E0EFE8";    // soft background behind icons and light buttons
    public static boolean dark;

    /** 0 = follow phone, 1 = light, 2 = dark */
    public static int themeChoice(Context c) { return Prefs.sp(c).getInt("theme", 0); }

    public static boolean isDark(Context c) {
        int t = themeChoice(c);
        if (t == 1) return false;
        if (t == 2) return true;
        int night = c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** Call at the very start of onCreate, before super.onCreate. */
    public static void applyTheme(Activity a) {
        dark = isDark(a);
        if (dark) {
            INK = "#E9F0EC";
            PAPER = "#0E1513";
            MUTED = "#9AABA4";
            CARD = "#19221F";
            WARN = "#3D3420";
            RED = "#F2867B";
            TRACK = "#2A3531";
            ACCENT = "#6FCBA9";
            ON_ACCENT = "#0E1513";
            TINT = "#21372F";
            a.setTheme(R.style.AppDark);
        } else {
            INK = "#12211C";
            PAPER = "#F2F5F3";
            MUTED = "#62716B";
            CARD = "#FFFFFF";
            WARN = "#FFF1CF";
            RED = "#B3261E";
            TRACK = "#E4E9E6";
            ACCENT = "#17694F";
            ON_ACCENT = "#FFFFFF";
            TINT = "#E0EFE8";
            a.setTheme(R.style.AppLight);
        }
    }

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Creates a scrolling page, shows it, and returns the column to add views to. */
    public static LinearLayout page(Activity a) {
        a.getWindow().setStatusBarColor(Color.parseColor(PAPER));
        if (!dark) a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(Color.parseColor(PAPER));
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 16), dp(a, 20), dp(a, 16), dp(a, 40));
        scroll.addView(col);
        a.setContentView(scroll);
        return col;
    }

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static TextView text(Context c, CharSequence s, int sp, String color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Color.parseColor(color));
        if (bold) t.setTypeface(sp >= 20 ? Typeface.DEFAULT_BOLD : MEDIUM);
        t.setLineSpacing(0f, 1.15f);
        return t;
    }

    /** Main button (filled) or secondary button (soft). */
    public static Button button(Context c, String text, boolean primary) {
        Button b = plainButton(c, text, 16);
        b.setMinHeight(dp(c, primary ? 52 : 46));
        paint(c, b, primary ? ACCENT : TINT, primary ? ON_ACCENT : ACCENT, 14);
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        return b;
    }

    /** The yellow button used on dark green. */
    public static Button goldButton(Context c, String text) {
        Button b = button(c, text, true);
        paint(c, b, GOLD, ON_GOLD, 14);
        return b;
    }

    /** The quiet button used on dark green. */
    public static Button darkButton(Context c, String text) {
        Button b = button(c, text, true);
        paint(c, b, DARK_BUTTON, LIGHT, 14);
        return b;
    }

    /** A small button, e.g. "Allow" or a time. */
    public static Button chip(Context c, String text) {
        Button b = plainButton(c, text, 14);
        b.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        setChip(c, b, false);
        return b;
    }

    public static void setChip(Context c, Button b, boolean on) {
        paint(c, b, on ? ACCENT : TINT, on ? ON_ACCENT : ACCENT, 12);
    }

    private static Button plainButton(Context c, String text, int sp) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTypeface(MEDIUM);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);
        return b;
    }

    static void paint(Context c, Button b, String back, String front, int radiusDp) {
        b.setBackground(ripple(round(c, back, radiusDp), front));
        b.setTextColor(Color.parseColor(front));
    }

    private static RippleDrawable ripple(Drawable d, String color) {
        int touch = (Color.parseColor(color) & 0x00FFFFFF) | 0x33000000;
        return new RippleDrawable(ColorStateList.valueOf(touch), d, null);
    }

    // ---------- icons ----------

    public static ImageView icon(Context c, int res, String color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(Color.parseColor(color)));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    /** An icon on a soft rounded square. */
    public static ImageView iconTile(Context c, int res, String back, String front) {
        ImageView v = icon(c, res, front);
        int p = dp(c, 10);
        v.setPadding(p, p, p, p);
        v.setBackground(round(c, back, 13));
        return v;
    }

    /** A round or square button with only an icon. The label is read out by screen readers. */
    public static ImageView iconButton(Context c, int res, String label, String back, String front, int radiusDp) {
        ImageView v = icon(c, res, front);
        int p = dp(c, 12);
        v.setPadding(p, p, p, p);
        v.setBackground(ripple(round(c, back, radiusDp), front));
        v.setContentDescription(label);
        return v;
    }

    public static LinearLayout.LayoutParams square(Context c, int sizeDp, int startDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        lp.setMarginStart(dp(c, startDp));
        return lp;
    }

    // ---------- choosing one of a few, and changing a number ----------

    public interface Pick { void on(int index); }

    /** Two to four choices in one bar, with the chosen one filled. */
    public static final class Segments extends LinearLayout {
        private final Button[] parts;

        public Segments(Context c, String[] labels, Pick pick) {
            super(c);
            setOrientation(HORIZONTAL);
            int p = dp(c, 4);
            setPadding(p, p, p, p);
            setBackground(round(c, PAPER, 14));
            parts = new Button[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int k = i;
                Button b = plainButton(c, labels[i], 14);
                b.setMaxLines(1);
                b.setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 10));
                b.setOnClickListener(v -> pick.on(k));
                parts[i] = b;
                addView(b, weight(c, 1f, 0));
            }
            select(-1);
        }

        public void select(int k) {
            for (int i = 0; i < parts.length; i++) {
                paint(getContext(), parts[i], i == k ? ACCENT : "#00000000", i == k ? ON_ACCENT : MUTED, 11);
            }
        }

        @Override
        public void setEnabled(boolean on) {
            super.setEnabled(on);
            if (parts != null) for (Button b : parts) b.setEnabled(on);
        }
    }

    public interface Words { String of(int value); }

    /** "Study time   −  10 min  +" */
    public static final class Stepper extends LinearLayout {
        private final TextView shown;
        private final Words words;
        private final int min, max, step;
        private int value;

        /** With step 5, small numbers (under 10) still move one at a time. */
        public Stepper(Context c, String label, int value, int min, int max, int step, Words words) {
            super(c);
            this.min = min;
            this.max = max;
            this.step = step;
            this.words = words;
            setOrientation(HORIZONTAL);
            setGravity(android.view.Gravity.CENTER_VERTICAL);
            addView(text(c, label, 15, Ui.INK, false), weight(c, 1f, 0));
            ImageView less = iconButton(c, R.drawable.i_minus, "Less: " + label, TINT, ACCENT, 13);
            less.setOnClickListener(v -> set(this.value - (this.step == 5 && this.value <= 10 ? 1 : this.step)));
            addView(less, square(c, 44, 8));
            shown = text(c, "", 15, Ui.INK, true);
            shown.setGravity(android.view.Gravity.CENTER);
            addView(shown, new LayoutParams(dp(c, 84), LayoutParams.WRAP_CONTENT));
            ImageView more = iconButton(c, R.drawable.i_plus, "More: " + label, TINT, ACCENT, 13);
            more.setOnClickListener(v -> set(this.value + (this.step == 5 && this.value < 10 ? 1 : this.step)));
            addView(more, square(c, 44, 0));
            set(value);
        }

        public void set(int v) {
            value = Math.max(min, Math.min(max, v));
            shown.setText(words.of(value));
        }

        public int get() { return value; }
    }

    public static GradientDrawable round(Context c, String color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(color));
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static LinearLayout card(Context c, String color) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
        l.setBackground(round(c, color, 20));
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams top(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    public static LinearLayout.LayoutParams weight(Context c, float w, int startDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        lp.setMarginStart(dp(c, startDp));
        return lp;
    }

    public static void styleInput(Context c, EditText e) {
        e.setBackground(round(c, PAPER, 12));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        e.setTextColor(Color.parseColor(INK));
    }

    public static void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.45f);
    }

    /** Small grey heading above a group, e.g. "Blocking". */
    public static TextView section(Context c, String s) {
        TextView t = text(c, s, 14, MUTED, true);
        t.setPadding(dp(c, 6), 0, 0, 0);
        return t;
    }

    /** Card with no inner padding, for lists of rows. */
    public static LinearLayout listCard(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, CARD, 20));
        l.setClipToOutline(true);
        return l;
    }

    /** A tappable row: round icon, title, subtitle and an arrow. */
    public static LinearLayout listRow(Context c, int icon, String title, String sub,
                                       View.OnClickListener click) {
        LinearLayout row = row(c);
        row.setPadding(dp(c, 14), dp(c, 12), dp(c, 12), dp(c, 12));
        row.addView(iconTile(c, icon, TINT, ACCENT), new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)));

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(text(c, title, 16, INK, true));
        if (sub != null && !sub.isEmpty()) mid.addView(text(c, sub, 13, MUTED, false));
        row.addView(mid, weight(c, 1f, 14));

        if (click != null) {
            row.addView(icon(c, R.drawable.i_chevron_right, MUTED), square(c, 20, 6));
            tappable(row, click);
        }
        return row;
    }

    /** Makes any view respond to taps, with the usual touch effect. */
    public static void tappable(View row, View.OnClickListener click) {
        Context c = row.getContext();
        row.setOnClickListener(click);
        TypedValue tv = new TypedValue();
        if (c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            row.setForeground(c.getDrawable(tv.resourceId));
        }
    }

    /** Thin line between rows of a list card. */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Color.parseColor(TRACK));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1) / 2 + 1));
        lp.setMarginStart(dp(c, 70));
        v.setLayoutParams(lp);
        return v;
    }
}
