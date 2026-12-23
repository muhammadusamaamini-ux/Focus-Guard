package com.usama.focusguard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Your time is over", shown on top of the book, notes or course. Finish closes it. */
final class StudyOverlay {

    private StudyOverlay() {}

    private static View root;
    private static WindowManager wm;

    static void show(Context context) {
        hide();
        final Context c = context.getApplicationContext();
        StudyTask t = Study.find(c, Study.currentId(c));
        if (t == null) return;

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.parseColor(Ui.DARK));
        int pad = Ui.dp(c, 32);
        box.setPadding(pad, pad, pad, pad);
        box.setFocusableInTouchMode(true);
        box.setOnKeyListener((v, code, e) -> {
            if (code != KeyEvent.KEYCODE_BACK) return false;
            if (e.getAction() == KeyEvent.ACTION_UP) hide();
            return true;
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 64));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(Ui.icon(c, R.drawable.i_alarm_clock, Ui.GOLD), ilp);
        add(box, Ui.text(c, "Your time is over", 28, Ui.LIGHT, true), 12);
        add(box, Ui.text(c, t.name + ": well done.", 17, Ui.SOFT, false), 10);

        Button finish = Ui.goldButton(c, "Finish");
        finish.setOnClickListener(v -> {
            Study.finish(c);
            Study.goHome(c);
        });
        add(box, finish, 30);
        int more = Math.min(Study.STEP, Study.extraLeft(c));
        if (more > 0) {
            Button extend = Ui.darkButton(c, "+" + more + " min");
            extend.setOnClickListener(v -> Study.extend(c));
            add(box, extend, 16);
        }

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE);
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        try {
            wm.addView(box, lp);
            root = box;
            box.requestFocus();
        } catch (Exception e) {
            root = null;   // the notification still says that time is over
        }
    }

    static void hide() {
        if (root == null) return;
        try {
            wm.removeView(root);
        } catch (Exception ignored) {
        }
        root = null;
    }

    private static void add(LinearLayout box, TextView v, int topDp) {
        v.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(box.getContext(), topDp);
        box.addView(v, lp);
    }
}
