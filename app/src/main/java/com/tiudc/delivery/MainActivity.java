package com.tiudc.delivery;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (filePathCallback == null) return;
                Uri[] results = null;
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri dataUri = result.getData().getData();
                    if (dataUri != null) {
                        results = new Uri[]{dataUri};
                    }
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            });

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectAndroidPolyfills(view);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = params.createIntent();
                try {
                    fileChooserLauncher.launch(intent);
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "Cannot open file picker", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (url != null && url.startsWith("data:")) {
                handleDataUrlDownload(url, mimetype);
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });

        webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html");
    }

    private void injectAndroidPolyfills(WebView view) {
        String js = "(function(){" +
                "if(window.__tiuAndroidPatched) return;" +
                "window.__tiuAndroidPatched = true;" +
                "navigator.canShare = function(data){ return !!(data && data.files && data.files.length); };" +
                "navigator.share = function(data){" +
                "  return new Promise(function(resolve, reject){" +
                "    try {" +
                "      if(data && data.files && data.files.length){" +
                "        var f = data.files[0];" +
                "        var r = new FileReader();" +
                "        r.onload = function(){" +
                "          AndroidBridge.shareBase64File(r.result, f.name || 'TIU-DC-EOD.png', f.type || 'image/png', data.title || 'TIU DC EOD Report');" +
                "          resolve();" +
                "        };" +
                "        r.onerror = reject;" +
                "        r.readAsDataURL(f);" +
                "      } else { resolve(); }" +
                "    } catch(err){ reject(err); }" +
                "  });" +
                "};" +
                "window.download = function(name, content, type){" +
                "  AndroidBridge.saveTextFile(name, content, type || 'text/plain');" +
                "};" +
                "})();";
        view.evaluateJavascript(js, null);
    }

    private void handleDataUrlDownload(String dataUrl, String mimeType) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) return;
            String base64Part = dataUrl.substring(comma + 1);
            byte[] bytes = Base64.decode(base64Part, Base64.DEFAULT);
            File cacheDir = new File(getCacheDir(), "shared_reports");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            File out = new File(cacheDir, "TIU-DC-Export-" + System.currentTimeMillis() + ".bin");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(bytes);
            }
            shareFile(out, mimeType != null ? mimeType : "*/*", "Export File");
        } catch (Exception e) {
            Toast.makeText(this, "Download error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareFile(File file, String mimeType, String title) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType(mimeType);
        sendIntent.putExtra(Intent.EXTRA_STREAM, uri);
        sendIntent.putExtra(Intent.EXTRA_TEXT, title);
        sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(sendIntent, title));
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void shareBase64File(String dataUrl, String fileName, String mimeType, String title) {
            runOnUiThread(() -> {
                try {
                    int comma = dataUrl.indexOf(',');
                    String base64 = comma >= 0 ? dataUrl.substring(comma + 1) : dataUrl;
                    byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                    File cacheDir = new File(getCacheDir(), "shared_reports");
                    if (!cacheDir.exists()) cacheDir.mkdirs();
                    File outFile = new File(cacheDir, fileName.replaceAll("[^a-zA-Z0-9._-]", "_"));
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(bytes);
                    }
                    shareFile(outFile, mimeType, title);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Share failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void saveTextFile(String fileName, String content, String mimeType) {
            runOnUiThread(() -> {
                try {
                    File cacheDir = new File(getCacheDir(), "shared_reports");
                    if (!cacheDir.exists()) cacheDir.mkdirs();
                    File outFile = new File(cacheDir, fileName.replaceAll("[^a-zA-Z0-9._-]", "_"));
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(content.getBytes(StandardCharsets.UTF_8));
                    }
                    shareFile(outFile, mimeType, "Save / Share " + fileName);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
