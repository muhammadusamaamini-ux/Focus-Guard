package com.usama.focusguard;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.widget.Toast;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** The rules: when blocking is on, emergency minutes, the weekly lock. */
public final class Rules {

    private Rules() {}

    public static final String FOCUS = "focus";
    public static final String SLEEP = "sleep";

    public static final long MIN = 60_000L;
    public static final long WEEK = 7L * 24L * 60L * MIN;

    // Emergency: 2 minutes per 20 minutes during focus, 5 minutes per hour at bedtime.
    /** A timed app's 1-hour break between sessions. */
    public static final String BREAK = "break";

    // Emergency: 2 min per 20 min in focus, 5 min per hour at bedtime, 2 min per hour during a session break.
    public static long emLength(String mode) { return SLEEP.equals(mode) ? 5 * MIN : 2 * MIN; }

    public static long emPeriod(String mode) {
        return SLEEP.equals(mode) || BREAK.equals(mode) ? 60 * MIN : 20 * MIN;
    }

    /** Emergency minutes during an app's session break: open for just that app. */
    public static boolean breakEmergencyOn(Context c, String pkg) {
        return pkg != null && pkg.equals(Prefs.sp(c).getString("embrk_pkg", null))
                && System.currentTimeMillis() < Prefs.getLong(c, "embrk_until");
    }

    public static void useBreakEmergency(Context c, String pkg) {
        long now = System.currentTimeMillis();
        Prefs.putLong(c, "em_last_" + BREAK, now);
        Prefs.putLong(c, "embrk_until", now + emLength(BREAK));
        Prefs.sp(c).edit().putString("embrk_pkg", pkg).commit();
    }

    // ---------- time windows ----------

    private static boolean dayOn(int days, int dow) { return (days & (1 << dow)) != 0; }

    /** Is "now" inside start..end (minutes of day) on one of the chosen days? Handles midnight. */
    static boolean inWindow(int start, int end, int days) {
        if (start == end) return false;
        Calendar cal = Calendar.getInstance();
        int m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        int dow = cal.get(Calendar.DAY_OF_WEEK) - 1;
        if (start < end) return m >= start && m < end && dayOn(days, dow);
        if (m >= start) return dayOn(days, dow);
        if (m < end) return dayOn(days, (dow + 6) % 7);   // after midnight: counts for yesterday
        return false;
    }

    /** Next time the clock reaches the given minute of day. */
    static long nextAt(int minuteOfDay) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        cal.set(Calendar.MINUTE, minuteOfDay % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_MONTH, 1);
        return cal.getTimeInMillis();
    }

    // ---------- focus & bedtime ----------

    /** A focus session started by hand (app, notification, tile or shortcut). */
    public static boolean focusOn(Context c) { return Prefs.remaining(c) > 0L; }

    /** Inside the scheduled focus hours from the weekly plan. */
    public static boolean scheduleNow(Context c) {
        return Prefs.schedOn(c) && planLocked(c)
                && inWindow(Prefs.schedStart(c), Prefs.schedEnd(c), Prefs.schedDays(c));
    }

    /** Focus blocking is on, from either a manual session or the schedule. */
    public static boolean focusActive(Context c) { return focusOn(c) || scheduleNow(c); }

    public static long focusEndsAt(Context c) {
        long end = focusOn(c) ? Prefs.getEnd(c) : 0L;
        if (scheduleNow(c)) end = Math.max(end, nextAt(Prefs.schedEnd(c)));
        return end;
    }

    /** How much of the current focus is still left, from 1 (just started) to 0 (done). */
    public static float focusProgress(Context c) {
        long left = focusLeft(c);
        long total;
        if (focusOn(c) && focusEndsAt(c) == Prefs.getEnd(c)) {
            total = Prefs.getLong(c, "focus_total");
        } else {
            int s = Prefs.schedStart(c), e = Prefs.schedEnd(c);
            total = ((e - s + 24 * 60) % (24 * 60)) * MIN;
        }
        if (total <= 0) return left > 0 ? 1f : 0f;
        return Math.max(0f, Math.min(1f, left / (float) total));
    }

    public static long focusLeft(Context c) {
        return Math.max(0L, focusEndsAt(c) - System.currentTimeMillis());
    }

    public static boolean sleepNow(Context c) {
        return Prefs.sleepOn(c) && planLocked(c)
                && inWindow(Prefs.sleepStart(c), Prefs.sleepEnd(c), Prefs.sleepDays(c));
    }

    /**
     * App timers in force right now. The plan only applies during its locked week: when the week
     * ends, everything pauses until you choose to keep last week's settings or set new ones.
     */
    public static java.util.Map<String, Integer> activeLimits(Context c) {
        return planLocked(c) ? Prefs.getLimits(c) : new java.util.TreeMap<>();
    }

    // ---------- split timers: 3 sessions a day, 1-hour break after each ----------

    public static final int SESSIONS = 3;
    public static final long SESSION_BREAK = 60 * MIN;

    public static boolean splitOn(Context c) { return Prefs.sp(c).getBoolean("split_timers", true); }

    /** e.g. a 60-minute timer gives 20-minute sessions. */
    public static long sessionLength(int limitMin) { return limitMin * MIN / SESSIONS; }

    /** When the app's 1-hour break ends, or 0 if it isn't on a break. */
    public static long breakUntil(Context c, String pkg) {
        if (!splitOn(c) || !planLocked(c)) return 0L;
        long until = Prefs.getLong(c, "cool_" + pkg);
        return until > System.currentTimeMillis() ? until : 0L;
    }

    /** Counts session time. Returns true when this session has just run out (break starts). */
    public static boolean countSession(Context c, String pkg, long delta, int limitMin) {
        if (!splitOn(c)) return false;
        long chunk = Prefs.addChunk(c, pkg, delta);
        if (chunk >= sessionLength(limitMin)) {
            Prefs.putLong(c, "cool_" + pkg, System.currentTimeMillis() + SESSION_BREAK);
            Prefs.resetChunk(c, pkg);
            return true;
        }
        return false;
    }

    public static long sessionLeft(Context c, String pkg, int limitMin) {
        return Math.max(0L, sessionLength(limitMin) - Prefs.getChunk(c, pkg));
    }

    public static long sleepEndsAt(Context c) { return nextAt(Prefs.sleepEnd(c)); }

    /** FOCUS, SLEEP, or null when nothing is blocking right now. */
    public static String mode(Context c) {
        if (focusActive(c)) return FOCUS;
        if (sleepNow(c)) return SLEEP;
        return null;
    }

    // ---------- emergency ----------

    public static boolean emergencyOn(Context c) {
        return System.currentTimeMillis() < Prefs.getLong(c, "em_until");
    }

    public static long emAvailableAt(Context c, String mode) {
        return Prefs.getLong(c, "em_last_" + mode) + emPeriod(mode);
    }

    public static boolean emAvailable(Context c, String mode) {
        return System.currentTimeMillis() >= emAvailableAt(c, mode);
    }

    public static void useEmergency(Context c, String mode) {
        long now = System.currentTimeMillis();
        Prefs.putLong(c, "em_last_" + mode, now);
        Prefs.putLong(c, "em_until", now + emLength(mode));
        Notifier.update(c, true);
    }

    // ---------- weekly plan ----------

    public static boolean hasPlan(Context c) {
        return !Prefs.getLimits(c).isEmpty() || Prefs.sleepOn(c) || Prefs.schedOn(c);
    }

    public static boolean planLocked(Context c) {
        return hasPlan(c) && System.currentTimeMillis() < Prefs.getLong(c, "plan_lock");
    }

    public static boolean weekOver(Context c) {
        long lock = Prefs.getLong(c, "plan_lock");
        return hasPlan(c) && lock > 0L && System.currentTimeMillis() >= lock;
    }

    /** Locks the plan for 7 days, and freezes the current distracting list so it can't shrink. */
    public static void lockPlan(Context c) {
        Prefs.putLong(c, "plan_lock", System.currentTimeMillis() + WEEK);
        Prefs.putSet(c, "plan_apps", Prefs.getApps(c));
        Prefs.putSet(c, "plan_sites", Prefs.getSites(c));
    }

    public static Set<String> lockedApps(Context c) {
        return planLocked(c) ? Prefs.getSet(c, "plan_apps") : new HashSet<>();
    }

    public static Set<String> lockedSites(Context c) {
        return planLocked(c) ? Prefs.getSet(c, "plan_sites") : new HashSet<>();
    }

    public static Set<String> blockedApps(Context c) {
        Set<String> s = Prefs.getApps(c);
        s.addAll(lockedApps(c));
        return s;
    }

    public static Set<String> blockedSites(Context c) {
        Set<String> s = Prefs.getSites(c);
        s.addAll(lockedSites(c));
        return s;
    }

    /** While true, Focus Guard's own settings, Accessibility switch and uninstall are blocked. */
    public static boolean guardOn(Context c) {
        return focusActive(c) || sleepNow(c) || planLocked(c);
    }

    // ---------- starting focus ----------

    /** The blocker can work: Usage access (to see the open app) and Display over other apps (block screen). */
    public static boolean blockerOn(Context c) {
        return UsageData.hasAccess(c) && canOverlay(c);
    }

    public static boolean canOverlay(Context c) {
        return android.os.Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    /** Starts focus from anywhere (app, notification, tile, home-screen shortcut). */
    public static boolean startFocus(Context c, int minutes) {
        if (focusActive(c)) {
            toast(c, "Focus is already on · " + Prefs.format(focusLeft(c)) + " left");
            return false;
        }
        if (!blockerOn(c)) {
            toast(c, "Open Focus Guard and turn on the blocker first.");
            return false;
        }
        GuardService.start(c);
        if (blockedApps(c).isEmpty()) {
            toast(c, "Open Focus Guard and choose your distracting apps first.");
            return false;
        }
        if (minutes < 1 || minutes > 720) {
            toast(c, "Choose between 1 and 720 minutes.");
            return false;
        }
        Prefs.putLong(c, "focus_total", minutes * MIN);
        Prefs.setEnd(c, System.currentTimeMillis() + minutes * MIN);
        Notifier.update(c, true);
        refreshTile(c);
        toast(c, "Focus started · " + minutes + " min. Good luck!");
        return true;
    }

    public static void refreshTile(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, FocusTileService.class));
        } catch (Exception ignored) {
        }
    }

    static void toast(Context c, String s) {
        Toast.makeText(c.getApplicationContext(), s, Toast.LENGTH_LONG).show();
    }
}
