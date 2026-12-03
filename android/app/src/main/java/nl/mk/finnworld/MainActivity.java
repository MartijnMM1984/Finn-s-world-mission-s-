package nl.mk.finnworld;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.Locale;

/**
 * Finn World Mission's als Android-app.
 * - Opent het spel van GitHub Pages, dus updates van het spel komen er vanzelf in.
 * - Eerst het M|K productions-logo (eigen scherm), daarna de openingsplaat van het spel.
 * - De ingebouwde browser van Android kan niet praten; de stem loopt daarom via Android zelf (FinnTTS).
 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    static final String URL = "https://martijnmm1984.github.io/Finn-s-world-mission-s-/";
    static final String HOST = "martijnmm1984.github.io";
    static final long LOGO_MIN_MS = 2300;

    WebView web;
    ImageView logo;
    TextToSpeech tts;
    volatile boolean ttsOk = false;
    boolean pageReady = false, logoDone = false;
    long t0;
    final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        t0 = System.currentTimeMillis();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString(s.getUserAgentString() + " FinnWorldApp/" + appVersie());
        web.addJavascriptInterface(new Spraak(), "FinnTTS");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
            @Override
            public void onPageCommitVisible(WebView v, String url) { pageReady = true; tryHideLogo(); }
            @Override
            public void onPageFinished(WebView v, String url) { pageReady = true; tryHideLogo(); }
        });
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // eigen opstartscherm: gouden M|K productions-logo op zwart
        logo = new ImageView(this);
        logo.setBackgroundColor(Color.BLACK);
        logo.setImageResource(R.drawable.mk_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = (int) (getResources().getDisplayMetrics().widthPixels * 0.14f);
        logo.setPadding(pad, 0, pad, 0);
        logo.setAlpha(0f);
        root.addView(logo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        logo.animate().alpha(1f).setDuration(450).start();

        setContentView(root);
        ui.postDelayed(() -> { logoDone = true; tryHideLogo(); }, LOGO_MIN_MS);
        ui.postDelayed(() -> { pageReady = true; tryHideLogo(); }, 9000); // nooit langer dan nodig blijven hangen

        tts = new TextToSpeech(this, this);
        if (saved == null) web.loadUrl(URL); else web.restoreState(saved);
    }

    String appVersie() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "1"; }
    }

    void tryHideLogo() {
        if (!pageReady || !logoDone || logo == null || logo.getVisibility() != View.VISIBLE) return;
        logo.animate().alpha(0f).setDuration(450).withEndAction(() -> logo.setVisibility(View.GONE)).start();
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) return;
        int r = tts.setLanguage(new Locale("nl", "NL"));
        ttsOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { js("start", id); }
            @Override public void onDone(String id) { js("end", id); }
            @Override public void onError(String id) { js("end", id); }
            @Override public void onStop(String id, boolean interrupted) { js("end", id); }
        });
    }

    void js(String ev, String id) {
        final String code = "window.__finnTtsEv&&window.__finnTtsEv('" + ev + "','" + (id == null ? "" : id.replace("'", "")) + "')";
        ui.post(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    /** Brug voor de stem: het spel roept dit aan via een kleine vervanger van speechSynthesis. */
    class Spraak {
        @JavascriptInterface public boolean ok() { return ttsOk; }
        @JavascriptInterface public String version() { return appVersie(); }
        @JavascriptInterface public void speak(String text, String lang, float rate, float pitch, String id) {
            if (tts == null || !ttsOk) { js("end", id); return; }
            try {
                if (lang != null && !lang.isEmpty()) tts.setLanguage(Locale.forLanguageTag(lang));
                tts.setSpeechRate(rate > 0 ? rate : 1f);
                tts.setPitch(pitch > 0 ? pitch : 1f);
                Bundle b = new Bundle();
                tts.speak(text, TextToSpeech.QUEUE_ADD, b, id);
            } catch (Exception e) { js("end", id); }
        }
        @JavascriptInterface public void cancel() { if (tts != null) tts.stop(); }
        @JavascriptInterface public boolean speaking() { return tts != null && tts.isSpeaking(); }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else stopHelemaal();
    }

    /** Geluid en spel meteen stil zetten (muziek, motor, stem). */
    void stil() {
        if (tts != null) tts.stop();
        if (web != null) { web.evaluateJavascript("window.__finnPause&&window.__finnPause()", null); web.onPause(); web.pauseTimers(); }
    }

    /** De app echt afsluiten: weg uit de lijst met recente apps en het proces stoppen. */
    void stopHelemaal() {
        stil();
        finishAndRemoveTask();
    }

    @Override protected void onPause() { super.onPause(); stil(); }
    @Override protected void onResume() { super.onResume(); if (web != null) { web.onResume(); web.resumeTimers(); } }
    // Verlaat je de app (thuisknop, andere app, scherm uit), dan sluit hij helemaal af.
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations() && !isFinishing()) stopHelemaal(); }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); if (web != null) web.saveState(out); }
    @Override protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (web != null) { web.stopLoading(); web.destroy(); web = null; }
        super.onDestroy();
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }
}
