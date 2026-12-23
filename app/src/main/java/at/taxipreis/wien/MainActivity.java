package at.taxipreis.wien;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_LOCATION = 42;
    private static final int REQ_INSTALL = 43;
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/assets/index.html";
    // Updates nur aus dem eigenen GitHub-Repo erlauben
    private static final String UPDATE_PREFIX = "https://github.com/foragario4-collab/TaxiPreisWien/releases/download/";

    private WebView webView;
    private GeolocationPermissions.Callback pendingCallback;
    private String pendingOrigin;
    private File pendingApk;
    private volatile boolean downloading = false;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        webView.setBackgroundColor(night ? Color.BLACK : Color.parseColor("#F2F2F5"));
        setContentView(webView);

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage = Speicherfunktion
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);  // Ton bei neuem Auftrag
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);

        // Sprachansage für die Navigation (Deutsch)
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int r = tts.setLanguage(Locale.GERMAN);
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });

        webView.addJavascriptInterface(new AppBridge(), "AndroidApp");

        webView.setWebViewClient(new WebViewClient() {
            // Android beendet bei wenig Speicher den Karten-Prozess: App neu aufbauen statt abstürzen,
            // die laufende Fahrt wird danach aus dem Speicher fortgesetzt
            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (view == webView) {
                    setContentView(new View(MainActivity.this));
                    webView = null;
                    view.destroy();
                    if (!isFinishing()) recreate();
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (HOST.equals(uri.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {
                }
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (hasLocationPermission()) {
                    callback.invoke(origin, true, false);
                } else {
                    pendingOrigin = origin;
                    pendingCallback = callback;
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }, REQ_LOCATION);
                }
            }
        });

        // Immer frisch laden – Fahrt und Einstellungen liegen im App-Speicher
        webView.loadUrl(START_URL);
    }

    /* ---------- Brücke zur Web-App (In-App-Update) ---------- */
    private class AppBridge {
        @JavascriptInterface
        public int versionCode() {
            try {
                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                if (Build.VERSION.SDK_INT >= 28) return (int) pi.getLongVersionCode();
                //noinspection deprecation
                return pi.versionCode;
            } catch (Exception e) {
                return 0;
            }
        }

        @JavascriptInterface
        public String versionName() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean speak(String text) {
            if (!ttsReady || tts == null || text == null) return false;
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav");
            return true;
        }

        @JavascriptInterface
        public void stopSpeak() {
            if (tts != null) tts.stop();
        }

        @JavascriptInterface
        public void setDarkBars(final boolean dark) {
            runOnUiThread(() -> {
                int bg = dark ? Color.BLACK : Color.parseColor("#F2F2F5");
                Window w = getWindow();
                w.setStatusBarColor(bg);
                w.setNavigationBarColor(bg);
                View v = w.getDecorView();
                int f = v.getSystemUiVisibility();
                int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                v.setSystemUiVisibility(dark ? (f & ~light) : (f | light));
                if (webView != null) webView.setBackgroundColor(bg);
            });
        }

        @JavascriptInterface
        public void keepScreenOn(final boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        @JavascriptInterface
        public void download(final String url) {
            if (url == null || !url.startsWith(UPDATE_PREFIX) || !url.endsWith(".apk")) {
                js("window.__updError&&window.__updError('Ungültige Update-Adresse.')");
                return;
            }
            if (downloading) return;
            downloading = true;
            new Thread(() -> downloadApk(url)).start();
        }
    }

    private void downloadApk(String address) {
        HttpURLConnection con = null;
        try {
            File dir = new File(getCacheDir(), "updates");
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Speicher nicht verfügbar");
            File out = new File(dir, "update.apk");
            if (out.exists()) //noinspection ResultOfMethodCallIgnored
                out.delete();

            // GitHub leitet auf einen Download-Server weiter – Weiterleitungen selbst folgen
            URL url = new URL(address);
            int hops = 0;
            while (true) {
                con = (HttpURLConnection) url.openConnection();
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(15000);
                con.setReadTimeout(30000);
                con.setRequestProperty("User-Agent", "TaxiPreisWien-Android");
                int code = con.getResponseCode();
                if (code >= 300 && code < 400 && hops < 5) {
                    String loc = con.getHeaderField("Location");
                    con.disconnect();
                    if (loc == null) throw new Exception("Weiterleitung fehlerhaft");
                    url = new URL(url, loc);
                    if (!"https".equals(url.getProtocol())) throw new Exception("Unsichere Weiterleitung");
                    hops++;
                    continue;
                }
                if (code != 200) throw new Exception("Server-Fehler " + code);
                break;
            }

            long total = con.getContentLengthLong();
            long done = 0;
            int lastPct = -1;
            try (InputStream in = con.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    os.write(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int pct = (int) (done * 100 / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            js("window.__updProgress&&window.__updProgress(" + pct + ")");
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw new Exception("Download unvollständig");

            downloading = false;
            runOnUiThread(() -> installApk(out));
        } catch (Exception e) {
            downloading = false;
            String msg = e.getMessage() == null ? "Download fehlgeschlagen" : e.getMessage();
            js("window.__updError&&window.__updError(" + jsString(msg) + ")");
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private void installApk(File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            pendingApk = apk;
            js("window.__updNeedPerm&&window.__updNeedPerm()");
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())), REQ_INSTALL);
            } catch (ActivityNotFoundException e) {
                js("window.__updError&&window.__updError('Einstellung nicht gefunden.')");
            }
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            js("window.__updDone&&window.__updDone()");
        } catch (Exception e) {
            js("window.__updError&&window.__updError('Installation konnte nicht gestartet werden.')");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_INSTALL && pendingApk != null) {
            File apk = pendingApk;
            pendingApk = null;
            if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                installApk(apk);
            } else {
                js("window.__updError&&window.__updError('Ohne Erlaubnis kann das Update nicht installiert werden.')");
            }
        }
    }

    private void js(final String code) {
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(code, null);
        });
    }

    private static String jsString(String s) {
        StringBuilder b = new StringBuilder("'");
        for (char c : s.toCharArray()) {
            if (c == '\'' || c == '\\') b.append('\\').append(c);
            else if (c == '\n' || c == '\r') b.append(' ');
            else if (c == '<') b.append("\\u003c");
            else b.append(c);
        }
        return b.append("'").toString();
    }

    /* ---------- Standort ---------- */
    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION && pendingCallback != null) {
            pendingCallback.invoke(pendingOrigin, hasLocationPermission(), false);
            pendingCallback = null;
            pendingOrigin = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    // Zurück-Taste: zuerst entscheidet die App (Fenster schließen, Ziel zurücksetzen …),
    // erst wenn nichts mehr offen ist, wird die App verlassen
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (webView == null) {
            finish();
            return;
        }
        webView.evaluateJavascript("(window.__back&&window.__back())?'1':'0'", value -> {
            if (value == null || !value.contains("1")) finish();
        });
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
