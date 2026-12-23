package com.usama.focusguard;

import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The study plan's calculations: when a reminder is due, and what a YouTube link points to. */
final class StudyLogic {

    private StudyLogic() {}

    static final long MIN = 60_000L;
    /** A study day runs from 6 AM to 6 AM, so work done after midnight counts for the day before. */
    private static final long DAY_STARTS = 6 * 60 * MIN;

    private static final Pattern URL = Pattern.compile("https?://\\S+");
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{5,80}");
    private static final Pattern PATH_ID =
            Pattern.compile("(?:youtu\\.be|/shorts|/live|/embed)/([A-Za-z0-9_-]{11})");

    static boolean dayOn(int days, long when) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(when);
        return (days & (1 << (cal.get(Calendar.DAY_OF_WEEK) - 1))) != 0;
    }

    /**
     * The first reminder after a moment, or 0 if there is none.
     * at = minute of the day, or minutes after waking when afterWake is true; -1 = not set.
     */
    static long nextDue(long after, boolean afterWake, int at, int days, long wokeAt) {
        if (at < 0 || days == 0) return 0L;
        if (afterWake) {
            if (wokeAt <= 0L || !dayOn(days, wokeAt)) return 0L;
            long due = wokeAt + at * MIN;
            return due > after ? due : 0L;
        }
        for (int d = 0; d <= 8; d++) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(after);
            cal.add(Calendar.DAY_OF_MONTH, d);
            cal.set(Calendar.HOUR_OF_DAY, at / 60);
            cal.set(Calendar.MINUTE, at % 60);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long due = cal.getTimeInMillis();
            if (due > after && dayOn(days, due)) return due;
        }
        return 0L;
    }

    /** 6 AM on the study day that this moment belongs to. */
    static long dayStart(long when) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(when - DAY_STARTS);
        cal.set(Calendar.HOUR_OF_DAY, 6);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    /** When a task is due in the current study day, even if that has passed; 0 if it has no time today. */
    static long dueToday(long now, boolean afterWake, int at, int days, long wokeAt) {
        long start = dayStart(now);
        if (afterWake && wokeAt < start) return 0L;
        long due = nextDue(start - 1, afterWake, at, days, wokeAt);
        return due > 0L && (afterWake || due < start + 24 * 60 * MIN) ? due : 0L;
    }

    /** 20261223 for any time between 6 AM on the 23rd and 6 AM on the 24th. */
    static long studyDay(long when) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(when - DAY_STARTS);
        return cal.get(Calendar.YEAR) * 10_000L + (cal.get(Calendar.MONTH) + 1) * 100L
                + cal.get(Calendar.DAY_OF_MONTH);
    }

    /**
     * Adds up the study log. month is 1 to 12, or 0 for the whole year.
     * slots: time per day of the month (31), or per month of the year (12).
     */
    static Totals totals(Map<String, Long> log, int year, int month) {
        Totals t = new Totals(month == 0 ? 12 : 31);
        Set<String> days = new HashSet<>();
        for (Map.Entry<String, Long> e : log.entrySet()) {
            String key = e.getKey();
            if (!key.matches("\\d{8}\\|.+")) continue;
            int y = Integer.parseInt(key.substring(0, 4));
            int m = Integer.parseInt(key.substring(4, 6));
            int d = Integer.parseInt(key.substring(6, 8));
            if (y != year || (month != 0 && m != month)) continue;
            int slot = (month == 0 ? m : d) - 1;
            if (slot < 0 || slot >= t.slots.length) continue;
            long ms = e.getValue();
            String id = key.substring(9);
            t.slots[slot] += ms;
            t.total += ms;
            Long old = t.perTask.get(id);
            t.perTask.put(id, (old == null ? 0L : old) + ms);
            Integer n = t.daysPerTask.get(id);
            t.daysPerTask.put(id, (n == null ? 0 : n) + 1);
            days.add(key.substring(0, 8));
        }
        t.days = days.size();
        return t;
    }

    static final class Totals {
        final long[] slots;
        long total;
        int days;
        final Map<String, Long> perTask = new HashMap<>();
        final Map<String, Integer> daysPerTask = new HashMap<>();

        Totals(int n) { slots = new long[n]; }
    }

    /** The first web address in some text (YouTube's Share button can add words around it). */
    static String firstUrl(String text) {
        if (text == null) return "";
        Matcher m = URL.matcher(text);
        return m.find() ? m.group() : "";
    }

    /** {playlist id, video id, position in the playlist from 0}, or null if it isn't a YouTube link. */
    static String[] youtube(String link) {
        String u = firstUrl(link);
        if (!u.matches("https?://([a-z]+\\.)?(youtube\\.com|youtu\\.be)/.*")) return null;
        String list = param(u, "list");
        String video = param(u, "v");
        if (video.isEmpty()) {
            Matcher m = PATH_ID.matcher(u);
            if (m.find()) video = m.group(1);
        }
        // Automatic mixes and private lists (Watch later, Liked) can't play outside YouTube.
        if (list.startsWith("RD") || list.equals("WL") || list.equals("LL")) list = "";
        if (list.isEmpty() && video.isEmpty()) return null;
        int index = 0;
        String i = param(u, "index");
        if (i.matches("\\d{1,4}")) index = Math.max(0, Integer.parseInt(i) - 1);
        return new String[]{list, video, String.valueOf(index)};
    }

    private static String param(String url, String name) {
        Matcher m = Pattern.compile("[?&]" + name + "=([^&#]*)").matcher(url);
        if (!m.find()) return "";
        String v = m.group(1);
        return ID.matcher(v).matches() || v.matches("\\d{1,4}|WL|LL") ? v : "";
    }

    /** Extra minutes needed to let a video finish, or 0 if that is more than what's allowed. */
    static int minutesToFinish(long videoLeftMs, int extraLeft) {
        if (videoLeftMs <= 0L) return 0;
        long need = (videoLeftMs + MIN - 1) / MIN;
        return need <= extraLeft ? (int) need : 0;
    }
}
