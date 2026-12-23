package com.usama.focusguard;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

/** Plays a YouTube course with YouTube's own player and remembers the exact place for next time. */
public class StudyPlayerActivity extends Activity {

    static StudyPlayerActivity open;      // exists, maybe in the background
    static StudyPlayerActivity showing;   // on the screen now

    private final Handler handler = new Handler(Looper.getMainLooper());
    private StudyTask task;
    private String list = "";
    private String video = "";
    private int index;
    private double time;

    private WebView web;
    private LinearLayout page;
    private LinearLayout info;
    private TextView timer;
    private TextView note;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullDone;
    private AlertDialog overDialog;

    private boolean ready;
    private boolean playing;
    private double duration;
    private double rate = 1;
    private long heardAt;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        open = this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        load(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String id = intent.getStringExtra("id");
        StudyTask now = Study.find(this, String.valueOf(id));
        if (task != null && now != null && task.id.equals(id) && task.link.equals(now.link)) {
            return;   // same course: carry on where it is
        }
        setIntent(intent);
        load(intent);
    }

    private void load(Intent intent) {
        task = Study.find(this, String.valueOf(intent.getStringExtra("id")));
        String[] yt = task == null ? null : StudyLogic.youtube(task.link);
        if (yt == null) {
            finish();
            return;
        }
        list = yt[0];
        video = yt[1];
        index = Integer.parseInt(yt[2]);
        time = 0;
        try {
            JSONObject p = new JSONObject(Prefs.sp(this).getString("st_pos_" + task.id, "{}"));
            if (task.link.equals(p.optString("link"))) {   // a new link starts from its beginning
                index = p.optInt("index");
                time = p.optDouble("time", 0);
                if (list.isEmpty() || !p.optString("video").isEmpty()) video = p.optString("video", video);
            }
        } catch (JSONException ignored) {
        }
        if (list.isEmpty()) video = yt[1];
        build();
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void build() {
        if (web != null) web.destroy();
        ready = false;
        playing = false;
        duration = 0;
        getWindow().setStatusBarColor(Color.BLACK);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.parseColor(Ui.PAPER));

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(web), "FG");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                openOutside(r.getUrl());
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View v, CustomViewCallback cb) { enterFull(v, cb); }

            @Override
            public void onHideCustomView() { leaveFull(); }
        });
        page.addView(web);

        info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        info.addView(Ui.text(this, task.name, 24, Ui.INK, true));
        timer = Ui.text(this, "", 17, Ui.MUTED, false);
        info.addView(timer, Ui.top(this, 4));
        note = Ui.text(this, time > 1 ? "Continuing from " + Prefs.format((long) (time * 1000)) + "."
                : "Your place is saved automatically.", 14, Ui.MUTED, false);
        info.addView(note, Ui.top(this, 12));
        Button yt = Ui.button(this, "Open in YouTube instead", false);
        yt.setOnClickListener(v -> openInYouTube());
        info.addView(yt, Ui.top(this, 18));
        Button stop = Ui.button(this, "Stop for now", false);
        stop.setOnClickListener(v -> {
            if (task.id.equals(Study.currentId(this))) Study.finish(this);
            finish();
        });
        info.addView(stop, Ui.top(this, 10));
        page.addView(info);
        setContentView(page);
        shape(getResources().getConfiguration());

        // YouTube asks apps to identify themselves with an address made from the app's name.
        web.loadDataWithBaseURL("https://" + getPackageName(), html(), "text/html", "utf-8", null);
        final WebView thisWeb = web;
        handler.postDelayed(() -> {
            if (web == thisWeb && !ready) note.setText("The video didn't load. Check your internet, then open it again.");
        }, 20_000L);
    }

    private String html() {
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<meta name='referrer' content='strict-origin-when-cross-origin'>"
                + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}</style></head><body>"
                + "<div id='p'></div><script>"
                + "var LIST='" + list + "',VIDEO='" + video + "',INDEX=" + index + ",TIME=" + Math.max(0, (int) time) + ";"
                + "var player,hold=false,ok=false;"
                + "function idx(){return LIST?Math.max(0,player.getPlaylistIndex()):0}"
                + "function vid(){try{return player.getVideoData().video_id||''}catch(e){return ''}}"
                + "function onYouTubeIframeAPIReady(){player=new YT.Player('p',{width:'100%',height:'100%',"
                + "playerVars:{playsinline:1,rel:0,fs:1,origin:location.origin},events:{"
                + "onReady:function(){ok=true;FG.ready();"
                + "if(LIST)player.loadPlaylist({list:LIST,listType:'playlist',index:INDEX,startSeconds:TIME});"
                + "else player.loadVideoById({videoId:VIDEO,startSeconds:TIME})},"
                + "onStateChange:function(e){if(e.data==1&&hold)player.pauseVideo();"
                + "if(e.data==0){var l=LIST?player.getPlaylist():null;var i=idx();"
                + "FG.ended(!l||i>=l.length-1,i+1)}},"
                + "onError:function(e){FG.error(e.data)}}})}"
                + "setInterval(function(){if(!ok)return;var s=player.getPlayerState();"
                + "if(s==1||s==2)FG.at(idx(),vid(),player.getCurrentTime(),player.getDuration(),"
                + "player.getPlaybackRate(),s==1)},1000);"
                + "</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
    }

    /** What the player page tells the app. Messages from a page that was replaced are ignored. */
    private final class Bridge {
        private final WebView from;

        Bridge(WebView from) { this.from = from; }

        private void run(Runnable r) {
            handler.post(() -> {
                if (web == from && !isDestroyed()) r.run();
            });
        }

        @JavascriptInterface
        public void ready() { run(() -> ready = true); }

        @JavascriptInterface
        public void at(int i, String v, double t, double d, double r, boolean on) {
            run(() -> {
                playing = on;
                duration = d;
                rate = r > 0 ? r : 1;
                heardAt = System.currentTimeMillis();
                index = i;
                time = t;
                if (v != null && v.matches("[A-Za-z0-9_-]{11}")) video = v;
                savePlace();
            });
        }

        @JavascriptInterface
        public void ended(boolean last, int nextIndex) {
            run(() -> {
                playing = false;
                index = last ? 0 : nextIndex;
                time = 0;
                savePlace();
                if (last) {
                    note.setText(list.isEmpty() ? "You finished this video 🎉 Add the next one in your study plan."
                            : "You finished the whole playlist 🎉 Add a new one in your study plan.");
                }
                // If the time was stretched for this video, it's over now.
                if (Study.running(StudyPlayerActivity.this) && holding) {
                    Prefs.putLong(StudyPlayerActivity.this, "st_end", System.currentTimeMillis());
                    Study.timeUp(StudyPlayerActivity.this);
                }
            });
        }

        @JavascriptInterface
        public void error(int code) {
            run(() -> note.setText((code == 101 || code == 150
                    ? "The owner of this video doesn't allow it to play inside other apps."
                    : code == 100 ? "This video was removed or is private."
                    : "YouTube couldn't play this here (error " + code + ").")
                    + " Tap \"Open in YouTube instead\". Your timer keeps running."));
        }
    }

    private boolean holding;

    private void savePlace() {
        try {
            Prefs.sp(this).edit().putString("st_pos_" + task.id, new JSONObject().put("link", task.link)
                    .put("index", index).put("time", time).put("video", video).toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    // ---------- called by the timer ----------

    boolean isPlaying() { return playing && System.currentTimeMillis() - heardAt < 5_000L; }

    /** Real time until this video ends, or 0 if unknown. */
    long videoLeft() { return duration <= 0 ? 0L : (long) (Math.max(0, duration - time) * 1000 / rate); }

    void stopAfterThisVideo() {
        holding = true;
        js("hold=true");
    }

    void showTimeOver() {
        holding = true;
        js("hold=true;if(ok)player.pauseVideo()");
        if (fullView != null) leaveFull();
        if (overDialog != null) overDialog.dismiss();
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("⏰ Your time is over")
                .setMessage("Well done. Next time, " + task.name + " starts from this exact place.")
                .setCancelable(false)
                .setPositiveButton("Finish", (d, w) -> {
                    Study.finish(this);
                    finish();
                });
        int more = Math.min(Study.STEP, Study.extraLeft(this));
        if (more > 0) b.setNegativeButton("+" + more + " min", (d, w) -> Study.extend(this));
        overDialog = b.show();
    }

    void carryOn() {
        holding = false;
        if (overDialog != null) overDialog.dismiss();
        js("hold=false;if(ok)player.playVideo()");
    }

    private void js(String s) { if (web != null) web.evaluateJavascript(s, null); }

    private void refresh() {
        if (task == null || timer == null) return;
        if (!task.id.equals(Study.currentId(this))) {
            timer.setText("No timer running");
        } else if (Study.isOver(this)) {
            timer.setText("Your time is over");
        } else {
            timer.setText(Prefs.format(Study.left(this)) + " left");
            if (Study.left(this) == 0L) Study.timeUp(this);
        }
    }

    // ---------- opening elsewhere, full screen ----------

    private void openInYouTube() {
        String u = "https://www.youtube.com/" + (video.isEmpty() ? "playlist?list=" + list
                : "watch?v=" + video + "&t=" + (int) time + "s" + (list.isEmpty() ? "" : "&list=" + list));
        if (task.id.equals(Study.currentId(this))) {
            Prefs.sp(this).edit().putString("st_pkg", "com.google.android.youtube").commit();
        }
        openOutside(Uri.parse(u));
    }

    private void openOutside(Uri u) {
        String s = String.valueOf(u.getScheme());
        if (!s.equals("https") && !s.equals("http")) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (Exception e) {
            Rules.toast(this, "Couldn't open YouTube.");
        }
    }

    private void enterFull(View v, WebChromeClient.CustomViewCallback cb) {
        if (fullView != null) {
            cb.onCustomViewHidden();
            return;
        }
        fullView = v;
        fullDone = cb;
        v.setBackgroundColor(Color.BLACK);
        ((ViewGroup) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private void leaveFull() {
        if (fullView == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(fullView);
        fullView = null;
        getWindow().getDecorView().setSystemUiVisibility(0);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (fullDone != null) fullDone.onCustomViewHidden();
        fullDone = null;
    }

    /** Upright: video on top, details below. Sideways: only the video. */
    private void shape(Configuration cfg) {
        if (web == null) return;
        boolean wide = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int h = wide ? ViewGroup.LayoutParams.MATCH_PARENT : Ui.dp(this, cfg.screenWidthDp * 9 / 16);
        web.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        info.setVisibility(wide ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onConfigurationChanged(Configuration cfg) {
        super.onConfigurationChanged(cfg);
        shape(cfg);
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) leaveFull();
        else super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showing = this;
        if (web != null) web.onResume();
        handler.removeCallbacks(tick);
        handler.post(tick);
        if (task == null || isFinishing()) return;
        if (task.id.equals(Study.currentId(this)) && Study.isOver(this)) {
            if (overDialog == null || !overDialog.isShowing()) showTimeOver();
        } else if (holding && Study.running(this) && Study.left(this) > 0L) {
            carryOn();   // time was added, or a new session started, while this was in the background
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (showing == this) showing = null;
        handler.removeCallbacks(tick);
        playing = false;
        if (web != null) web.onPause();
    }

    @Override
    protected void onDestroy() {
        if (open == this) open = null;
        handler.removeCallbacksAndMessages(null);
        if (overDialog != null) overDialog.dismiss();
        if (web != null) web.destroy();
        web = null;
        super.onDestroy();
    }
}
