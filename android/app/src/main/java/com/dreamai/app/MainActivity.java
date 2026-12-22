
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
import java.util.Locale;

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

                if (!"https".equals(origin.getScheme())
                        || !"dream-ai-1-r9is.onrender.com".equals(origin.getHost())) {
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

        webView.loadUrl("https://dream-ai-1-r9is.onrender.com");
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
