package com.usama.focusguard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

/** How long you studied each task on each day. Kept for good, so months and years can be compared. */
final class StudyLog {

    private StudyLog() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("study_log", Context.MODE_PRIVATE);
    }

    /** Keys look like "20261223|notes"; names are kept apart, so deleted tasks can still be shown. */
    static void add(Context c, StudyTask t, long when, long ms) {
        if (ms < 1_000L) return;
        String key = StudyLogic.studyDay(when) + "|" + t.id;
        sp(c).edit().putLong(key, sp(c).getLong(key, 0L) + ms).putString("name|" + t.id, t.name).commit();
    }

    static Map<String, Long> all(Context c) {
        Map<String, Long> m = new HashMap<>();
        for (Map.Entry<String, ?> e : sp(c).getAll().entrySet()) {
            if (e.getValue() instanceof Long) m.put(e.getKey(), (Long) e.getValue());
        }
        return m;
    }

    static String name(Context c, String id) {
        StudyTask t = Study.find(c, id);
        return t != null ? t.name : sp(c).getString("name|" + id, "Removed task");
    }
}
