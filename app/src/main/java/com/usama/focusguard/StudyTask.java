package com.usama.focusguard;

import org.json.JSONException;
import org.json.JSONObject;

/** One item of the study plan. */
final class StudyTask {

    static final String APP = "app";
    static final String LINK = "link";
    static final String VIDEO = "video";

    String id = "t" + System.currentTimeMillis();
    String name = "";
    String type = APP;
    String pkg = "";         // the app to open
    String find = "";        // app name to look for while pkg isn't chosen yet
    String link = "";        // website or YouTube link
    int minutes = 20;
    int extra = 4;           // most extra minutes allowed after the time is up
    boolean afterWake;       // remind some minutes after "I'm awake" instead of at a clock time
    int at = -1;             // minute of day, or minutes after waking; -1 = not set
    int days = 127;
    boolean remind = true;
    boolean block;           // also start focus mode

    StudyTask() {}

    StudyTask(String id, String name, String type, int minutes, int extra, boolean afterWake, int at, int days) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.minutes = minutes;
        this.extra = extra;
        this.afterWake = afterWake;
        this.at = at;
        this.days = days;
    }

    String emoji() { return VIDEO.equals(type) ? "▶️" : LINK.equals(type) ? "🎓" : "📖"; }

    int icon() {
        if (VIDEO.equals(type)) return R.drawable.i_languages;
        if (LINK.equals(type)) return R.drawable.i_graduation_cap;
        return "book".equals(id) ? R.drawable.i_book_marked : R.drawable.i_book_open;
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("name", name).put("type", type).put("pkg", pkg)
                .put("find", find).put("link", link).put("minutes", minutes).put("extra", extra)
                .put("afterWake", afterWake).put("at", at).put("days", days).put("remind", remind)
                .put("block", block);
    }

    static StudyTask fromJson(JSONObject j) {
        StudyTask t = new StudyTask(j.optString("id"), j.optString("name"), j.optString("type", APP),
                j.optInt("minutes", 20), j.optInt("extra", 4), j.optBoolean("afterWake"),
                j.optInt("at", -1), j.optInt("days", 127));
        t.pkg = j.optString("pkg");
        t.find = j.optString("find");
        t.link = j.optString("link");
        t.remind = j.optBoolean("remind", true);
        t.block = j.optBoolean("block");
        return t;
    }
}
