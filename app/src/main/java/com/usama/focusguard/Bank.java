package com.usama.focusguard;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Banking apps. Focus Guard never blocks them. Because it no longer uses Accessibility,
 * they open normally without anything to switch off.
 */
public final class Bank {

    private Bank() {}

    private static final String KEY_APPS = "bank_apps";

    /** Your banking apps: the ones you added plus the ones found automatically. */
    public static Set<String> apps(Context c) {
        Set<String> s = Prefs.getSet(c, KEY_APPS);
        Set<String> hidden = Prefs.getSet(c, "bank_hidden");
        for (String p : Prefs.getSet(c, "bank_auto")) if (!hidden.contains(p)) s.add(p);
        return s;
    }

    public static boolean foundAutomatically(Context c, String pkg) {
        return Prefs.getSet(c, "bank_auto").contains(pkg) && !Prefs.getSet(c, KEY_APPS).contains(pkg);
    }

    public static void add(Context c, String pkg) {
        Set<String> s = Prefs.getSet(c, KEY_APPS);
        s.add(pkg);
        Prefs.putSet(c, KEY_APPS, s);
        Set<String> h = Prefs.getSet(c, "bank_hidden");
        h.remove(pkg);
        Prefs.putSet(c, "bank_hidden", h);
    }

    public static void remove(Context c, String pkg) {
        Set<String> s = Prefs.getSet(c, KEY_APPS);
        s.remove(pkg);
        Prefs.putSet(c, KEY_APPS, s);
        if (Prefs.getSet(c, "bank_auto").contains(pkg)) {
            Set<String> h = Prefs.getSet(c, "bank_hidden");
            h.add(pkg);
            Prefs.putSet(c, "bank_hidden", h);
        }
    }

    /** Why an app can't be added as a banking app, or null if it can. Stops it becoming a loophole. */
    public static String notAllowed(Context c, String pkg) {
        if (Rules.blockedApps(c).contains(pkg)) return "It's on your distracting list.";
        if (Prefs.getLimits(c).containsKey(pkg)) return "It has an app timer.";
        if (browsers(c).contains(pkg)) return "Browsers can't be banking apps.";
        if (pkg.equals(c.getPackageName()) || pkg.contains("settings") || pkg.contains("packageinstaller")) {
            return "This app can't be added.";
        }
        return null;
    }

    public static Set<String> browsers(Context c) {
        Set<String> s = new HashSet<>();
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com"));
            for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(web, 0)) {
                s.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignored) {
        }
        return s;
    }

    // Banks and wallets, by name. Short codes must match a whole word ("UBL", not "pUBLic").
    private static final String[] WORDS = {"hbl", "ubl", "mcb", "abl", "nbp", "bop", "bahl", "bafl", "js",
            "raast", "upaisa"};
    private static final String[] PARTS = {"bank", "wallet", "easypaisa", "jazzcash", "nayapay", "sadapay",
            "meezan", "alfalah", "askari", "faysal", "habib", "myabl", "allied", "paypal", "payoneer",
            "keenu", "simpaisa", "konnect", "finja"};

    static boolean looksLikeBank(String label, String pkg) {
        String l = (label + " " + pkg).toLowerCase(Locale.US);
        for (String p : PARTS) if (l.contains(p)) return true;
        for (String w : l.split("[^a-z0-9]+")) {
            for (String x : WORDS) if (w.equals(x)) return true;
        }
        return false;
    }

    /** Finds banking and wallet apps on the phone. Call from a background thread. */
    public static void detect(Context c) {
        Set<String> found = new HashSet<>();
        try {
            PackageManager pm = c.getPackageManager();
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Set<String> browsers = browsers(c);
            for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (looksLikeBank(String.valueOf(ri.loadLabel(pm)), pkg) && !browsers.contains(pkg)
                        && !pkg.equals(c.getPackageName()) && !pkg.contains("settings")) {
                    found.add(pkg);
                }
            }
        } catch (Exception ignored) {
        }
        Prefs.putSet(c, "bank_auto", found);
    }
}
