
package com.dreamai.app;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebResourceRequest;
import android.webkit.PermissionRequest;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient.FileChooserParams;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;
import java.io.File;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

public class MainActivity extends Activity {

    private WebView webView;
    private PermissionRequest pendingRequest;
    private TextToSpeech textToSpeech;
    private ValueCallback<Uri[]> filePathCallback;

    private boolean ttsReady = false;
    private String pendingText = "";
    private String pendingLanguage = "hi-IN";

    private static final int MIC_REQUEST = 101;
    private static final int FILE_CHOOSER_REQUEST = 102;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                textToSpeech.setSpeechRate(0.95f);
                textToSpeech.setPitch(1.05f);

                textToSpeech.setOnUtteranceProgressListener(
                    new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            if ("DREAM_REPLY".equals(utteranceId)) {
                                notifyAvatar("startDreamTalking");
                            }
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            if ("DREAM_REPLY".equals(utteranceId)) {
                                notifyAvatar("finishDreamTalking");
                            }
                        }

                        @Override
                        public void onError(String utteranceId) {
                            if ("DREAM_REPLY".equals(utteranceId)) {
                                notifyAvatar("finishDreamTalking");
                            }
                        }

                        @Override
                        public void onStop(String utteranceId, boolean interrupted) {
                            if ("DREAM_REPLY".equals(utteranceId)) {
                                notifyAvatar("finishDreamTalking");
                            }
                        }
                    }
                );

                if (!pendingText.isEmpty()) {
                    speakNow(pendingText, pendingLanguage);
                    pendingText = "";
                }
            }
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.addJavascriptInterface(
            new DreamNativeTTS(), "DREAMNativeTTS"
        );

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                return false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {

                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }

                filePathCallback = callback;

                try {
                    Intent intent = params.createIntent();
                    startActivityForResult(
                        intent, FILE_CHOOSER_REQUEST
                    );
                    return true;

                } catch (Exception e) {
                    filePathCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {

                Uri origin = request.getOrigin();

                if (!"http".equals(origin.getScheme())
                        || !"127.0.0.1".equals(origin.getHost())) {
                    request.deny();
                    return;
                }

                boolean audioRequested = false;

                for (String resource : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                        audioRequested = true;
                    } else {
                        request.deny();
                        return;
                    }
                }

                if (!audioRequested) {
                    request.deny();
                    return;
                }

                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {

                    request.grant(new String[]{
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    });

                } else {
                    pendingRequest = request;
                    requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO},
                        MIC_REQUEST
                    );
                }
            }
        });

        startLocalServerAndLoad();
    }


    private void copyAssetFolder(String assetPath, File destination)
            throws Exception {
        String[] items = getAssets().list(assetPath);
        if (items != null && items.length > 0) {
            if (!destination.exists()) destination.mkdirs();
            for (String item : items) {
                if (item.endsWith(".bak")) continue;
                copyAssetFolder(
                    assetPath + "/" + item,
                    new File(destination, item)
                );
            }
        } else {
            if (assetPath.endsWith(".bak")) return;
            File parent = destination.getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream in = getAssets().open(assetPath);
                 FileOutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }
            }
        }
    }

    private void startLocalServerAndLoad() {
        new Thread(() -> {
            try {
                copyAssetFolder(
                    "templates", new File(getFilesDir(), "templates")
                );
                copyAssetFolder(
                    "static", new File(getFilesDir(), "static")
                );

                if (!Python.isStarted()) {
                    Python.start(new AndroidPlatform(this));
                }

                Python.getInstance()
                    .getModule("dream_server")
                    .callAttr("start", getFilesDir().getAbsolutePath());

                boolean ready = false;
                for (int i = 0; i < 60; i++) {
                    HttpURLConnection connection = null;
                    try {
                        connection = (HttpURLConnection)
                            new URL("http://127.0.0.1:5000/health")
                                .openConnection();
                        connection.setConnectTimeout(1500);
                        connection.setReadTimeout(1500);
                        connection.setRequestMethod("GET");
                        ready = connection.getResponseCode() == 200;
                    } catch (Exception ignored) {
                        ready = false;
                    } finally {
                        if (connection != null) connection.disconnect();
                    }
                    if (ready) break;
                    Thread.sleep(500);
                }

                final boolean serverReady = ready;
                runOnUiThread(() -> {
                    if (serverReady) {
                        webView.loadUrl("http://127.0.0.1:5000/");
                    } else {
                        webView.loadData(
                            "<h3>DREAM AI server did not start.</h3>"
                            + "<p>Please check the app logs.</p>",
                            "text/html", "UTF-8"
                        );
                    }
                });
            } catch (Exception e) {
                final String message = e.toString();
                runOnUiThread(() -> webView.loadData(
                    "<h3>DREAM AI startup error</h3><p>"
                    + message.replace("&", "&amp;")
                             .replace("<", "&lt;")
                             .replace(">", "&gt;")
                    + "</p>",
                    "text/html", "UTF-8"
                ));
            }
        }, "DREAM-Local-Server").start();
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER_REQUEST) {

            if (filePathCallback != null) {
                Uri[] results = null;

                if (resultCode == RESULT_OK) {
                    results = FileChooserParams.parseResult(
                        resultCode, data
                    );
                }

                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
        }
    }

    private class DreamNativeTTS {

        @JavascriptInterface
        public void speak(String text, String language) {
            runOnUiThread(() -> {
                if (text == null || text.trim().isEmpty()) return;

                if (!ttsReady) {
                    pendingText = text;
                    pendingLanguage = language;
                    return;
                }

                speakNow(text, language);
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> {
                pendingText = "";
                if (textToSpeech != null) {
                    textToSpeech.stop();
                }
            });
        }
    }

    private void notifyAvatar(String functionName) {
        if (webView == null) return;

        webView.post(() -> {
            webView.evaluateJavascript(
                "if (typeof " + functionName + " === 'function') " +
                functionName + "();",
                null
            );
        });
    }

    private void speakNow(String text, String language) {
        if (textToSpeech == null || !ttsReady) return;

        Locale locale = Locale.forLanguageTag(
            language == null ? "hi-IN" : language
        );

        int result = textToSpeech.setLanguage(locale);

        if (result == TextToSpeech.LANG_MISSING_DATA
                || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            textToSpeech.setLanguage(Locale.US);
        }

        textToSpeech.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "DREAM_REPLY"
        );
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {

        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        );

        if (requestCode == MIC_REQUEST && pendingRequest != null) {

            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                pendingRequest.grant(new String[]{
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE
                });

            } else {
                pendingRequest.deny();
            }

            pendingRequest = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {

        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }

        if (pendingRequest != null) {
            pendingRequest.deny();
            pendingRequest = null;
        }

        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }

        if (webView != null) {
            webView.removeJavascriptInterface("DREAMNativeTTS");
            webView.destroy();
        }

        super.onDestroy();
    }
}
