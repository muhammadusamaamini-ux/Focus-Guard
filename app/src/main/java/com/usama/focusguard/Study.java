package com.usama.focusguard;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The study plan: reminders that open the right app, course or video, and a timer that says when
 * the time is over. Everything here runs on the main thread.
 */
final class Study {

    private Study() {}

    private static final String BOOKS = "book shelf";
    private static final String BOOKS_PKG = "com.usama.bookshelf";
    static final int STEP = 2;   // minutes added by the "+2 min" button
    private static final long MISSED = 2 * 60 * Rules.MIN;   // reminders this late are still shown

    private static final java.util.Map<String, Long> MISSES = new java.util.HashMap<>();

    // ---------- the plan ----------

    static List<StudyTask> tasks(Context c) {
        String raw = Prefs.sp(c).getString("st_tasks", null);
        if (raw == null) {
            List<StudyTask> first = starterPlan();
            save(c, first);
            return first;
        }
        List<StudyTask> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) out.add(StudyTask.fromJson(a.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        return out;
    }

    private static List<StudyTask> starterPlan() {
        List<StudyTask> l = new ArrayList<>();
        StudyTask notes = new StudyTask("notes", "Civil engineering notes", StudyTask.APP, 40, 4, true, 30, 127);
        notes.find = "engineer's desk";
        l.add(notes);
        l.add(new StudyTask("punjabi", "Punjabi", StudyTask.VIDEO, 10, 4, true, 120, 42));   // Mon Wed Fri
        l.add(new StudyTask("persian", "Persian", StudyTask.VIDEO, 10, 4, true, 120, 84));   // Tue Thu Sat
        StudyTask course = new StudyTask("courses", "Courses", StudyTask.LINK, 60, 10, true, 240, 127);
        course.link = "https://academy.claude.com/";
        l.add(course);
        StudyTask book = new StudyTask("book", "Book reading", StudyTask.APP, 20, 4, false, -1, 127);
        book.find = BOOKS;
        l.add(book);
        return l;
    }

    static void save(Context c, List<StudyTask> tasks) {
        JSONArray a = new JSONArray();
        try {
            for (StudyTask t : tasks) a.put(t.toJson());
        } catch (JSONException e) {
            return;
        }
        Prefs.sp(c).edit().putString("st_tasks", a.toString()).commit();
    }

    /** Adds or replaces one task. Reminder times that have already passed aren't shown for it. */
    static void put(Context c, StudyTask t) {
        List<StudyTask> l = tasks(c);
        boolean found = false;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id.equals(t.id)) {
                l.set(i, t);
                found = true;
            }
        }
        if (!found) l.add(t);
        save(c, l);
        Prefs.putLong(c, "st_checked", System.currentTimeMillis());
        checkReminders(c);
    }

    static void remove(Context c, String id) {
        if (id.equals(currentId(c))) finish(c);
        List<StudyTask> l = tasks(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(id)) l.remove(i);
        save(c, l);
        Prefs.sp(c).edit().remove("st_snz_" + id).remove("st_done_" + id).remove("st_pos_" + id).commit();
        StudyNotes.cancelReminder(c, id);
        checkReminders(c);
    }

    static StudyTask find(Context c, String id) {
        for (StudyTask t : tasks(c)) if (t.id.equals(id)) return t;
        return null;
    }

    static boolean doneToday(Context c, String id) {
        return Prefs.getLong(c, "st_done_" + id) == StudyLogic.studyDay(System.currentTimeMillis());
    }

    // ---------- reminders ----------

    static long wokeAt(Context c) { return Prefs.getLong(c, "st_wake"); }

    static boolean awakeToday(Context c) {
        long w = wokeAt(c);
        return w > 0L && StudyLogic.studyDay(w) == StudyLogic.studyDay(System.currentTimeMillis());
    }

    static void awake(Context c) {
        Prefs.putLong(c, "st_wake", System.currentTimeMillis());
        checkReminders(c);
    }

    static void snooze(Context c, String id) {
        Prefs.putLong(c, "st_snz_" + id, System.currentTimeMillis() + 30 * Rules.MIN);
        StudyNotes.cancelReminder(c, id);
        checkReminders(c);
    }

    /** Shows the reminders that are due and sets the alarm for the next one. Safe to call often. */
    static void checkReminders(Context c) {
        long now = System.currentTimeMillis();
        long checked = Prefs.getLong(c, "st_checked");
        long from = checked <= 0L || checked > now ? now : Math.max(checked, now - MISSED);
        long next = 0L;
        for (StudyTask t : tasks(c)) {
            boolean due = false;
            long snoozed = Prefs.getLong(c, "st_snz_" + t.id);
            if (snoozed > 0L && snoozed <= now) {
                Prefs.putLong(c, "st_snz_" + t.id, 0L);
                due = true;
            } else if (snoozed > now) {
                next = earliest(next, snoozed);
            }
            if (t.remind) {
                long d = StudyLogic.nextDue(from, t.afterWake, t.at, t.days, wokeAt(c));
                if (d > 0L && d <= now) due = true;
                next = earliest(next, StudyLogic.nextDue(now, t.afterWake, t.at, t.days, wokeAt(c)));
            }
            if (due && !doneToday(c, t.id) && !t.id.equals(currentId(c))) StudyNotes.reminder(c, t);
        }
        Prefs.putLong(c, "st_checked", now);
        Prefs.putLong(c, "st_next", next);
        alarm(c, StudyReceiver.REMIND, next);
    }

    private static long earliest(long a, long b) { return a == 0L ? b : b == 0L ? a : Math.min(a, b); }

    /** Called by the blocker every second, in case the phone delayed an alarm. */
    static void tick(Context c) {
        long now = System.currentTimeMillis();
        long next = Prefs.getLong(c, "st_next");
        if (next > 0L && now >= next) checkReminders(c);
        if (running(c) && now >= endsAt(c)) timeUp(c);
    }

    /** After a restart, an update, or a clock change. */
    static void restore(Context c) {
        checkReminders(c);
        if (running(c)) {
            if (System.currentTimeMillis() >= endsAt(c)) {
                timeUp(c);
            } else {
                alarm(c, StudyReceiver.END, endsAt(c));
                StudyNotes.running(c);
            }
        }
    }

    private static void alarm(Context c, String action, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, StudyReceiver.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (when <= 0L) return;
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    // ---------- the session ----------

    static String currentId(Context c) { return Prefs.sp(c).getString("st_id", ""); }

    static long endsAt(Context c) { return Prefs.getLong(c, "st_end"); }

    static boolean isOver(Context c) { return Prefs.getBool(c, "st_over"); }

    /** A session is counting down (not yet over). */
    static boolean running(Context c) { return !currentId(c).isEmpty() && !isOver(c); }

    static long left(Context c) { return Math.max(0L, endsAt(c) - System.currentTimeMillis()); }

    static int extraLeft(Context c) {
        StudyTask t = find(c, currentId(c));
        return t == null ? 0 : Math.max(0, t.extra - (int) Prefs.getLong(c, "st_extra"));
    }

    /** Opens the task and starts its timer. If it's already running, just goes back to it. */
    static void start(Context c, String id) {
        StudyTask t = find(c, id);
        if (t == null) {
            Rules.toast(c, "That study task was removed.");
            return;
        }
        if (!ready(c, t)) {
            Rules.toast(c, StudyTask.APP.equals(t.type) ? "Choose which app to open for " + t.name + "."
                    : "Add the link for " + t.name + " first.");
            c.startActivity(new Intent(c, StudyEditActivity.class).putExtra("id", id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        boolean again = running(c) && id.equals(currentId(c));
        Intent target = target(c, t);
        String pkg = targetPackage(c, target);
        try {
            c.startActivity(target);
        } catch (Exception e) {
            Rules.toast(c, "Couldn't open " + t.name + ". Check it in your study plan.");
            return;
        }
        StudyNotes.cancelReminder(c, id);
        if (!again) {
            logTime(c);   // time from a session this one replaces
            StudyOverlay.hide();
            StudyNotes.cancelOver(c);
            long begin = System.currentTimeMillis();
            long end = begin + t.minutes * Rules.MIN;
            Prefs.sp(c).edit().putString("st_id", id).putLong("st_begin", begin).putLong("st_end", end).putLong("st_extra", 0L)
                    .putBoolean("st_over", false).putString("st_pkg", pkg)
                    .putLong("st_snz_" + id, 0L).commit();
            alarm(c, StudyReceiver.END, end);
            StudyNotes.running(c);
            if (t.block) Rules.startFocus(c, t.minutes);
        }
        if (Rules.mode(c) != null && !Rules.emergencyOn(c) && Rules.blockedApps(c).contains(pkg)) {
            Rules.toast(c, Apps.label(c, pkg) + " is on your distracting list, so it's blocked right now.");
        }
    }

    /** True if the task has something to open. Finds Engineer's Desk and Book Shelf by name. */
    static boolean ready(Context c, StudyTask t) {
        if (StudyTask.VIDEO.equals(t.type)) return StudyLogic.youtube(t.link) != null;
        if (StudyTask.LINK.equals(t.type)) return !StudyLogic.firstUrl(t.link).isEmpty();
        PackageManager pm = c.getPackageManager();
        if (!t.pkg.isEmpty()) return pm.getLaunchIntentForPackage(t.pkg) != null;
        if (t.find.isEmpty()) return false;
        if (t.find.equals("shelfmark")) t.find = BOOKS;   // the app's older name
        if (t.find.equals(BOOKS) && pm.getLaunchIntentForPackage(BOOKS_PKG) != null) {
            t.pkg = BOOKS_PKG;
            return true;
        }
        // Looking through every app is slow, so a miss is remembered for a few seconds.
        Long missed = MISSES.get(t.find);
        if (missed != null && System.currentTimeMillis() - missed < 20_000L) return false;
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
            String label = String.valueOf(ri.loadLabel(pm)).replace('’', '\'').toLowerCase(Locale.ROOT);
            if (label.contains(t.find)) {
                t.pkg = ri.activityInfo.packageName;
                List<StudyTask> l = tasks(c);
                for (StudyTask x : l) if (x.id.equals(t.id)) x.pkg = t.pkg;
                save(c, l);
                return true;
            }
        }
        MISSES.put(t.find, System.currentTimeMillis());
        return false;
    }

    private static Intent target(Context c, StudyTask t) {
        Intent i;
        if (StudyTask.VIDEO.equals(t.type)) {
            i = new Intent(c, StudyPlayerActivity.class).putExtra("id", t.id)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        } else if (StudyTask.LINK.equals(t.type)) {
            i = new Intent(Intent.ACTION_VIEW, Uri.parse(StudyLogic.firstUrl(t.link)));
        } else {
            i = c.getPackageManager().getLaunchIntentForPackage(t.pkg);
            if (BOOKS_PKG.equals(t.pkg)) i.putExtra("bookshelf_keep_reading", true);   // straight to the last book
        }
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private static String targetPackage(Context c, Intent i) {
        if (i.getComponent() != null) return i.getComponent().getPackageName();
        ResolveInfo ri = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        String p = ri == null ? "" : ri.activityInfo.packageName;
        return "android".equals(p) ? "" : p;
    }

    /** The time has run out: let a nearly finished video end, otherwise say that time is over. */
    static void timeUp(Context c) {
        if (!running(c)) return;
        long now = System.currentTimeMillis();
        if (now < endsAt(c) - 500L) {
            alarm(c, StudyReceiver.END, endsAt(c));
            return;
        }
        StudyPlayerActivity player = StudyPlayerActivity.showing;
        if (player != null && player.isPlaying()) {
            long videoLeft = player.videoLeft();
            int need = StudyLogic.minutesToFinish(videoLeft, extraLeft(c));
            if (need > 0) {
                addTime(c, need, now + videoLeft + 5_000L);
                player.stopAfterThisVideo();
                Rules.toast(c, "Time's up, but this video is almost done. It will stop when it ends.");
                return;
            }
        }
        logTime(c);
        Prefs.sp(c).edit().putBoolean("st_over", true)
                .putLong("st_done_" + currentId(c), StudyLogic.studyDay(now)).commit();
        alarm(c, StudyReceiver.END, 0L);
        StudyNotes.over(c);
        if (player != null) player.showTimeOver();
        else if (canCover(c)) StudyOverlay.show(c);
    }

    /** Show the full "time is over" screen only while the study app is actually open. */
    private static boolean canCover(Context c) {
        if (!Rules.canOverlay(c) || GuardService.instance == null) return false;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        if (pm == null || !pm.isInteractive() || (km != null && km.isKeyguardLocked())) return false;
        String pkg = Prefs.sp(c).getString("st_pkg", "");
        return pkg.isEmpty() || pkg.equals(GuardService.openApp());
    }

    private static void addTime(Context c, int minutes, long end) {
        Prefs.sp(c).edit().putLong("st_extra", Prefs.getLong(c, "st_extra") + minutes)
                .putLong("st_end", end).putBoolean("st_over", false).commit();
        alarm(c, StudyReceiver.END, end);
        StudyNotes.cancelOver(c);
        StudyNotes.running(c);
    }

    static void extend(Context c) {
        if (currentId(c).isEmpty() || !isOver(c)) return;
        int add = Math.min(STEP, extraLeft(c));
        if (add < 1) return;
        StudyOverlay.hide();
        Prefs.putLong(c, "st_begin", System.currentTimeMillis());
        addTime(c, add, System.currentTimeMillis() + add * Rules.MIN);
        if (StudyPlayerActivity.showing != null) StudyPlayerActivity.showing.carryOn();
    }

    /** Saves the time studied since the session (or its extra time) began. Never more than was planned. */
    private static void logTime(Context c) {
        long begin = Prefs.getLong(c, "st_begin");
        if (begin <= 0L) return;
        Prefs.putLong(c, "st_begin", 0L);
        StudyTask t = find(c, currentId(c));
        if (t != null) StudyLog.add(c, t, begin, Math.min(System.currentTimeMillis(), endsAt(c)) - begin);
    }

    /** Ends the session, whether the time was over or stopped early. */
    static void finish(Context c) {
        logTime(c);
        StudyOverlay.hide();
        alarm(c, StudyReceiver.END, 0L);
        Prefs.sp(c).edit().putString("st_id", "").putLong("st_end", 0L).putBoolean("st_over", false).commit();
        StudyNotes.cancelOver(c);
        StudyNotes.cancelRunning(c);
    }

    static void goHome(Context c) {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    // ---------- words for the screens ----------

    static String when(Context c, StudyTask t) {
        if (!t.remind) return "No reminder";
        if (t.at < 0) return "choose a reminder time";
        return (t.afterWake ? Prefs.duration(Math.max(1, t.at) * Rules.MIN) + " after waking" : Prefs.clock(c, t.at))
                + " · " + Prefs.days(t.days);
    }

    /** Today's time for a task, or 0 if it has none. */
    static long dueToday(Context c, StudyTask t) {
        return t.remind ? StudyLogic.dueToday(System.currentTimeMillis(), t.afterWake, t.at, t.days, wokeAt(c)) : 0L;
    }

    static boolean isToday(Context c, StudyTask t) {
        if (dueToday(c, t) > 0L || doneToday(c, t.id)) return true;
        if (t.remind && !t.afterWake && t.at >= 0) return false;
        return StudyLogic.dayOn(t.days, StudyLogic.dayStart(System.currentTimeMillis()));
    }

    /** The undone task to do next today: the earliest time first, then tasks without a time. */
    static StudyTask next(Context c) {
        StudyTask best = null;
        long bestDue = 0L;
        for (StudyTask t : tasks(c)) {
            if (!isToday(c, t) || doneToday(c, t.id)) continue;
            long due = dueToday(c, t);
            if (best == null || due > 0L && (bestDue == 0L || due < bestDue)) {
                best = t;
                bestDue = due;
            }
        }
        return best;
    }

    /** "Continues at video 3, 04:12", or "" when a course hasn't been started. */
    static String place(Context c, StudyTask t) {
        if (!StudyTask.VIDEO.equals(t.type)) return "";
        try {
            org.json.JSONObject p = new org.json.JSONObject(Prefs.sp(c).getString("st_pos_" + t.id, "{}"));
            String[] yt = StudyLogic.youtube(t.link);
            if (yt == null || !t.link.equals(p.optString("link"))) return "";
            String at = Prefs.format((long) (p.optDouble("time", 0) * 1000));
            return yt[0].isEmpty() ? "Continues at " + at : "Continues at video " + (p.optInt("index") + 1) + ", " + at;
        } catch (JSONException e) {
            return "";
        }
    }
}
