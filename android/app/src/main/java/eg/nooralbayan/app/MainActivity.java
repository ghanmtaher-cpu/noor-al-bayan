package eg.nooralbayan.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * نور البيان — a plain WebView shell around the offline copy of the book.
 *
 * <p>The whole web app (index.html, assets/app.js, style.css, images, audio) is packaged inside
 * the APK under {@code assets/}. Nothing is fetched from the network: the app declares no
 * INTERNET permission, and every request the page makes is answered from the APK by
 * {@link #serve}. The page is loaded from {@code https://appassets.androidplatform.net/}, a
 * private origin the shell answers itself, so {@code fetch()}, {@code localStorage},
 * {@code AudioContext} and the web fonts all behave exactly as they do on a real server.
 */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";

    /** The app's own back control; its label starts with this word («ارجع للمشهد» / «ارجع للصفحة»). */
    private static final String BACK_LABEL = "\u0627\u0631\u062c\u0639";

    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);

        web = new WebView(this);
        web.setBackgroundColor(0xFFFAF6EA);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serve(request.getUrl(), request.getRequestHeaders());
            }

            @SuppressWarnings("deprecation")
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                return serve(Uri.parse(url), null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true; // nothing leaves the app
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }
        });

        setContentView(web);
        web.loadUrl(START_URL);
    }

    /** Answers a request from the APK's assets, with Range support so audio can seek. */
    private WebResourceResponse serve(Uri uri, Map<String, String> headers) {
        if (uri == null || !HOST.equals(uri.getHost())) {
            return empty(403, "Forbidden");
        }

        String path = uri.getPath();
        if (path == null || path.length() == 0) {
            path = "/index.html";
        }
        if (path.endsWith("/")) {
            path = path + "index.html";
        }
        String asset = path.startsWith("/") ? path.substring(1) : path;
        try {
            asset = Uri.decode(asset);
        } catch (RuntimeException ignored) {
            // keep the raw path
        }
        if (asset.contains("..")) {
            return empty(404, "Not Found");
        }

        byte[] data;
        try {
            data = readAll(getAssets().open(asset));
        } catch (IOException e) {
            return empty(404, "Not Found");
        }

        String mime = mimeOf(asset);
        Map<String, String> out = new HashMap<String, String>();
        out.put("Accept-Ranges", "bytes");

        String range = headers == null ? null : headers.get("Range");
        if (range != null && range.startsWith("bytes=")) {
            int dash = range.indexOf('-');
            if (dash > "bytes=".length() - 1) {
                try {
                    int start = Integer.parseInt(range.substring("bytes=".length(), dash).trim());
                    int end = dash + 1 < range.length()
                            ? Integer.parseInt(range.substring(dash + 1).trim())
                            : data.length - 1;
                    if (start < 0) {
                        start = 0;
                    }
                    if (end > data.length - 1) {
                        end = data.length - 1;
                    }
                    if (start <= end) {
                        int len = end - start + 1;
                        byte[] part = new byte[len];
                        System.arraycopy(data, start, part, 0, len);
                        out.put("Content-Range", "bytes " + start + "-" + end + "/" + data.length);
                        out.put("Content-Length", Integer.toString(len));
                        return new WebResourceResponse(mime, encodingOf(mime), 206, "Partial Content",
                                out, new ByteArrayInputStream(part));
                    }
                } catch (NumberFormatException ignored) {
                    // fall through to the full response
                }
            }
        }

        out.put("Content-Length", Integer.toString(data.length));
        return new WebResourceResponse(mime, encodingOf(mime), 200, "OK", out,
                new ByteArrayInputStream(data));
    }

    private static WebResourceResponse empty(int code, String reason) {
        return new WebResourceResponse("text/plain", "utf-8", code, reason,
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private static String encodingOf(String mime) {
        return mime.startsWith("text/") || mime.endsWith("javascript") || mime.endsWith("json")
                || mime.endsWith("svg+xml") ? "utf-8" : null;
    }

    private static String mimeOf(String asset) {
        int dot = asset.lastIndexOf('.');
        String ext = dot < 0 ? "" : asset.substring(dot + 1).toLowerCase(Locale.US);
        if (ext.equals("html") || ext.equals("htm")) return "text/html";
        if (ext.equals("css")) return "text/css";
        if (ext.equals("js") || ext.equals("mjs")) return "application/javascript";
        if (ext.equals("json")) return "application/json";
        if (ext.equals("webp")) return "image/webp";
        if (ext.equals("png")) return "image/png";
        if (ext.equals("jpg") || ext.equals("jpeg")) return "image/jpeg";
        if (ext.equals("gif")) return "image/gif";
        if (ext.equals("svg")) return "image/svg+xml";
        if (ext.equals("mp3")) return "audio/mpeg";
        if (ext.equals("m4a") || ext.equals("aac")) return "audio/mp4";
        if (ext.equals("wav")) return "audio/wav";
        if (ext.equals("ogg") || ext.equals("opus")) return "audio/ogg";
        if (ext.equals("woff2")) return "font/woff2";
        if (ext.equals("woff")) return "font/woff";
        if (ext.equals("ttf")) return "font/ttf";
        if (ext.equals("otf")) return "font/otf";
        if (ext.equals("ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, in.available()));
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }

    /**
     * Back steps back inside the book first (the app's own «ارجع» control) and only leaves the
     * app when there is nowhere left to go.
     */
    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        if (web.canGoBack()) {
            web.goBack();
            return;
        }
        String js = "(function(){"
                + "var b=document.querySelectorAll('button');"
                + "for(var i=0;i<b.length;i++){"
                + "var t=(b[i].textContent||'').trim();"
                + "var r=b[i].getBoundingClientRect();"
                + "if(t.indexOf('" + BACK_LABEL + "')===0&&r.width>0&&r.height>0){b[i].click();return 'handled';}"
                + "}return 'exit';})()";
        web.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null || !value.contains("handled")) {
                    finish();
                }
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) {
            web.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
