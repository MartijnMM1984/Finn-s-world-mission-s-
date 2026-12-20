package nl.mk.finnworld;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.Manifest;
import android.content.pm.PackageManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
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
 * - Bij het opstarten alleen de openingsplaat van het spel (zwart tot de pagina er is).
 * - Terugknop: eerst terug in het spel, in het hoofdmenu vragen of je wilt stoppen; de app blijft dan in het geheugen.
 * - De ingebouwde browser van Android kan niet praten; de stem loopt daarom via Android zelf (FinnTTS).
 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    static final String URL = "https://martijnmm1984.github.io/Finn-s-world-mission-s-/";
    static final String HOST = "martijnmm1984.github.io";
    static final long LOGO_MIN_MS = 0;

    WebView web;
    PermissionRequest micReq;
    ValueCallback<Uri[]> fileCb;
    String saveText;
    volatile boolean weg = false; // even naar een kiesscherm van Android (niet afsluiten)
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
        web.setWebChromeClient(new WebChromeClient() {
            // microfoon voor 'Zelf inspreken'
            @Override public void onPermissionRequest(final PermissionRequest req) {
                ui.post(() -> {
                    boolean mic = false;
                    for (String r : req.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) mic = true;
                    if (!mic) { req.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else { micReq = req; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7); }
                });
            }
            // bestand kiezen voor 'Backup terugzetten'
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams fp) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try { Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
                    weg = true; startActivityForResult(Intent.createChooser(i, "Kies de backup"), 21); }
                catch (Exception e) { weg = false; fileCb = null; return false; }
                return true;
            }
        });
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

        // zwart scherm tot de openingsplaat van het spel zichtbaar is (geen logo meer)
        logo = new ImageView(this);
        logo.setBackgroundColor(Color.BLACK);
        root.addView(logo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
        logo.animate().alpha(0f).setDuration(250).withEndAction(() -> logo.setVisibility(View.GONE)).start();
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

    void jsRaw(String code) { ui.post(() -> { if (web != null) web.evaluateJavascript(code, null); }); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        weg = false;
        if (req == 21) {
            Uri[] r = null;
            if (res == RESULT_OK && data != null && data.getData() != null) r = new Uri[]{data.getData()};
            if (fileCb != null) fileCb.onReceiveValue(r);
            fileCb = null;
        } else if (req == 22) {
            boolean ok = false;
            if (res == RESULT_OK && data != null && data.getData() != null && saveText != null) {
                try (OutputStream o = getContentResolver().openOutputStream(data.getData())) { o.write(saveText.getBytes(StandardCharsets.UTF_8)); ok = true; }
                catch (Exception e) { ok = false; }
            }
            saveText = null;
            jsRaw("window.__finnSaved&&window.__finnSaved(" + ok + ")");
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == 7 && micReq != null) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) micReq.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else micReq.deny();
            micReq = null;
        }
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
        /** Backup bewaren: Android laat je kiezen waar (Downloads, Drive, ...). */
        @JavascriptInterface public void saveFile(String name, String text) {
            saveText = text;
            ui.post(() -> {
                try { Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, name); weg = true; startActivityForResult(i, 22); }
                catch (Exception e) { weg = false; saveText = null; jsRaw("window.__finnSaved&&window.__finnSaved(false)"); }
            });
        }
        /** 'Ja, stoppen' in het spel: spel stil en de app naar de achtergrond (blijft in het geheugen). */
        @JavascriptInterface public void quit() { ui.post(() -> naarAchtergrond()); }
        @JavascriptInterface public boolean speaking() { return tts != null && tts.isSpeaking(); }
    }

    /** Terugknop: eerst een stap terug in het spel; in het hoofdmenu vragen of je wilt stoppen. */
    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("(window.__finnBack?window.__finnBack():false)", r -> {
            if ("true".equals(r)) return;
            vraagStoppen();
        });
    }

    AlertDialog vraag;
    void vraagStoppen() {
        if (vraag != null && vraag.isShowing()) return;
        vraag = new AlertDialog.Builder(this)
            .setTitle("Stoppen met spelen?")
            .setMessage("Het spel blijft klaarstaan. Open je de app weer, dan speel je meteen verder.")
            .setPositiveButton("Ja, stoppen", (d, w) -> naarAchtergrond())
            .setNegativeButton("Nee, verder spelen", null)
            .create();
        vraag.show();
    }

    /** Spel stil zetten en de app naar de achtergrond: hij blijft in het geheugen, zodat je direct verder kunt. */
    void naarAchtergrond() {
        stil();
        moveTaskToBack(true);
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
    @Override protected void onResume() { super.onResume(); if (web != null) { web.onResume(); web.resumeTimers(); jsRaw("window.__finnResume&&window.__finnResume()"); } }
    // Verlaat je de app (thuisknop, andere app, scherm uit), dan staat het spel stil (geluid uit) maar blijft het in het geheugen.
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); if (web != null) web.saveState(out); }
    @Override protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (web != null) { web.stopLoading(); web.destroy(); web = null; }
        super.onDestroy();
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }
}
