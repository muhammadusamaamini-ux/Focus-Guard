package com.usama.focusguard;

import android.app.KeyguardManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/**
 * The blocker. Like Digital Wellbeing, it doesn't use Accessibility: it reads which app is open
 * from Android's usage records (Usage access) and shows the block screen on top
 * (Display over other apps). Banking apps don't see anything unusual and open normally.
 */
public class GuardService extends Service {

    private static final String UNINSTALL = "Uninstall";
    private static final String[] PERMISSION_PAGES = {"UsageAccess", "Overlay", "DrawOverlay",
            "AccessibilitySettings", "DeviceAdmin"};
    private static final String[] APP_INFO_PAGES = {"InstalledAppDetails", "AppInfoDashboard", "AppInfo"};

    static volatile GuardService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> ignored = new HashSet<>();
    private final Set<String> warned = new HashSet<>();
    private final Set<String> sessionWarned = new HashSet<>();
    private String warnedDay = "";
    private BlockOverlay overlay;

    private String fgPkg;
    private String fgClass;
    private long lastQuery;
    private long lastTickAt;
    private long lastBlock;
    private long lastSync;
    private volatile boolean syncing;
    private String lastFgForSync;
    private String lastBlockKey;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long next = 10_000L;
            try {
                next = onTick();
            } catch (Exception ignoredErr) {
                // Never let one bad tick stop the blocker.
            }
            handler.postDelayed(this, next);
        }
    };

    /** Starts the blocker if its permissions are in place. Safe to call often. */
    public static void start(Context c) {
        if (!Rules.blockerOn(c)) return;
        Watchdog.schedule(c);
        Intent i = new Intent(c, GuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception ignoredErr) {
            // Android refused (e.g. started from the background): it starts next time the app opens.
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        goForeground();
        ignored.add("com.android.systemui");
        ignored.add("android");
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) for (InputMethodInfo i : imm.getEnabledInputMethodList()) ignored.add(i.getPackageName());
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo ri : getPackageManager().queryIntentActivities(home, 0)) {
                ignored.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignoredErr) {
        }
        overlay = new BlockOverlay(this);
        lastQuery = System.currentTimeMillis() - 60_000L;
        lastTickAt = SystemClock.elapsedRealtime();
        handler.post(tick);
        Watchdog.schedule(this);
        new Thread(() -> Bank.detect(getApplicationContext())).start();
    }

    /** Swiping Focus Guard away from recent apps can stop it on some phones: come back in a few seconds. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Watchdog.schedule(this, 3_000L);
        super.onTaskRemoved(rootIntent);
    }

    private void goForeground() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notifier.ID_STATUS, Notifier.build(this),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(Notifier.ID_STATUS, Notifier.build(this));
            }
        } catch (Exception ignoredErr) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        if (Rules.blockerOn(this)) Watchdog.schedule(this, 5_000L);
        handler.removeCallbacks(tick);
        if (overlay != null) overlay.hide();
        super.onDestroy();
    }

    // ---------- which app is open ----------

    /** Reads new usage events and remembers the app (and screen) most recently opened. */
    private void readForeground() {
        UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return;
        long now = System.currentTimeMillis();
        UsageEvents ev = usm.queryEvents(lastQuery, now);
        UsageEvents.Event e = new UsageEvents.Event();
        long newest = lastQuery;
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            if (e.getEventType() == 1) {   // an app or screen came to the front
                String p = e.getPackageName();
                if (p == null || ignored.contains(p) && !isHome(p)) continue;
                fgPkg = p;
                fgClass = e.getClassName();
            }
            newest = Math.max(newest, e.getTimeStamp());
        }
        lastQuery = Math.max(lastQuery, Math.min(now, newest + 1));
    }

    /** The app on the screen, as far as the blocker knows. */
    static String openApp() {
        GuardService s = instance;
        return s == null ? null : s.fgPkg;
    }

    private boolean isHome(String p) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = getPackageManager().resolveActivity(home, 0);
        return ri != null && p.equals(ri.activityInfo.packageName);
    }

    // ---------- every second ----------

    private long onTick() {
        long nowUp = SystemClock.elapsedRealtime();
        long delta = Math.min(nowUp - lastTickAt, 5_000L);
        lastTickAt = nowUp;

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean screenOn = pm != null && pm.isInteractive() && (km == null || !km.isKeyguardLocked());

        if (screenOn && UsageData.hasAccess(this)) {
            readForeground();
            // App timers use Android's own usage records for the whole day (like Digital Wellbeing),
            // refreshed every 30 seconds and whenever you switch apps.
            if (fgPkg != null && !fgPkg.equals(lastFgForSync)) {
                lastFgForSync = fgPkg;
                lastSync = 0L;
            }
            syncUsage();
            String pkg = fgPkg;
            if (pkg != null && !ignored.contains(pkg) && !pkg.equals(getPackageName())) {
                Integer lim = Rules.activeLimits(this).get(pkg);
                if (lim != null && delta > 0 && Rules.breakUntil(this, pkg) == 0L && !overlay.isShowing()) {
                    long used = Prefs.addUsage(this, pkg, delta);
                    warnIfNearLimit(pkg, used, lim);
                    if (used < lim * Rules.MIN) {
                        Rules.countSession(this, pkg, delta, lim);
                        warnIfSessionEnding(pkg, lim);
                    }
                }
                evaluate(pkg, fgClass);
            }
            Gray.apply(this, overlay.isShowing() ? getPackageName() : pkg);
        }

        Study.tick(this);
        Notifier.update(this);
        Updater.backgroundCheck(this);
        Dnd.apply(this);
        if (Rules.weekOver(this)) {
            long lock = Prefs.getLong(this, "plan_lock");
            if (Prefs.getLong(this, "week_notified") != lock) {
                Prefs.putLong(this, "week_notified", lock);
                Notifier.weekOver(this);
            }
        }
        return screenOn ? 1_000L : 10_000L;
    }

    private void syncUsage() {
        long now = SystemClock.elapsedRealtime();
        if (syncing || now - lastSync < 30_000L) return;
        final java.util.Map<String, Integer> limits = Rules.activeLimits(this);
        if (limits.isEmpty()) return;
        lastSync = now;
        syncing = true;
        final Context app = getApplicationContext();
        new Thread(() -> {
            try {
                UsageData.Day d = UsageData.day(app, 0, UsageData.excluded(app));
                for (String pkg : limits.keySet()) {
                    Long ms = d.perApp.get(pkg);
                    if (ms != null) Prefs.setUsageAtLeast(app, pkg, ms);
                }
            } catch (Exception ignoredErr) {
            } finally {
                syncing = false;
            }
        }).start();
    }

    private void warnIfNearLimit(String pkg, long used, int limitMin) {
        String today = Prefs.today();
        if (!today.equals(warnedDay)) {
            warned.clear();
            warnedDay = today;
        }
        long limit = limitMin * Rules.MIN;
        if (used >= limit - Rules.MIN && used < limit && warned.add(pkg)) {
            Toast.makeText(this, "⏳ " + Apps.label(this, pkg) + ": 1 minute left today", Toast.LENGTH_LONG).show();
        }
    }

    private void warnIfSessionEnding(String pkg, int limitMin) {
        if (!Rules.splitOn(this)) return;
        long left = Rules.sessionLeft(this, pkg, limitMin);
        String key = pkg + "@" + Prefs.getLong(this, "cool_" + pkg);
        if (left > 0 && left <= Rules.MIN && sessionWarned.add(key)) {
            Toast.makeText(this, "⏳ " + Apps.label(this, pkg) + ": 1 minute left in this session",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------- the rules ----------

    private static boolean hasAny(String cls, String[] parts) {
        if (cls == null) return false;
        for (String p : parts) if (cls.contains(p)) return true;
        return false;
    }

    private void evaluate(String pkg, String cls) {
        // 0. Banking apps are never blocked.
        if (Bank.apps(this).contains(pkg)) return;

        // 1. Protect Focus Guard while anything is locked: no uninstalling, and no switching off
        //    its permissions. App info pages are blocked only during focus and bedtime.
        boolean guardPaused = System.currentTimeMillis() < Prefs.getLong(this, "guard_pause_until");
        if (Rules.guardOn(this) && cls != null && !guardPaused) {
            boolean installer = pkg.contains("packageinstaller") && cls.contains(UNINSTALL);
            boolean settings = pkg.contains("settings") || pkg.contains("permissioncontroller")
                    || pkg.contains("securitycenter") || pkg.contains("safecenter");
            boolean permPage = settings && hasAny(cls, PERMISSION_PAGES);
            boolean appInfo = settings && hasAny(cls, APP_INFO_PAGES)
                    && (Rules.focusActive(this) || Rules.sleepNow(this));
            if (installer || permPage || appInfo) {
                block("guard", pkg);
                return;
            }
        }

        // 2. App timers (emergencies don't apply).
        Integer lim = Rules.activeLimits(this).get(pkg);
        if (lim != null && Prefs.getUsage(this, pkg) >= lim * Rules.MIN) {
            block("limit", pkg);
            return;
        }
        if (lim != null && Rules.breakUntil(this, pkg) > 0L && !Rules.breakEmergencyOn(this, pkg)) {
            block("break", pkg);
            return;
        }

        // 3. Focus time and bedtime.
        String mode = Rules.mode(this);
        if (mode == null || Rules.emergencyOn(this)) return;
        if (Rules.blockedApps(this).contains(pkg)) block(mode, pkg);
    }

    private void block(String reason, String pkg) {
        long now = SystemClock.uptimeMillis();
        String key = reason + pkg;
        if (overlay.isShowing() && key.equals(lastBlockKey)) return;
        if (key.equals(lastBlockKey) && now - lastBlock < 1500L) return;
        lastBlock = now;
        lastBlockKey = key;

        overlay.show(reason, pkg);
        // Send the blocked app to the background, behind the block screen.
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(home);
        } catch (Exception ignoredErr) {
        }
        fgPkg = null;
    }
}
