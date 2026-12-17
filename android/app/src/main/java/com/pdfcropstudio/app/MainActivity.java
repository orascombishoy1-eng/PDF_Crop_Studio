package com.pdfcropstudio.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import com.getcapacitor.BridgeActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (this.bridge != null && this.bridge.getWebView() != null) {
            WebView webView = this.bridge.getWebView();
            webView.addJavascriptInterface(new AndroidNativeBridge(), "AndroidNativeBridge");
        }
    }

    private class AndroidNativeBridge {

        @JavascriptInterface
        public boolean saveBase64File(String base64Data, String fileName, String mimeType) {
            if (base64Data == null || base64Data.isEmpty()) {
                return false;
            }
            String safeName = sanitizeFileName(fileName);
            String resolvedMime = (mimeType == null || mimeType.isEmpty())
                ? "application/octet-stream"
                : mimeType;

            try {
                byte[] bytes = Base64.decode(base64Data, Base64.DEFAULT);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentResolver resolver = getContentResolver();
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime);
                    values.put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/PDF Crop Studio"
                    );
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);

                    Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) {
                        return false;
                    }

                    try (OutputStream out = resolver.openOutputStream(uri)) {
                        if (out == null) {
                            return false;
                        }
                        out.write(bytes);
                        out.flush();
                    }

                    ContentValues doneValues = new ContentValues();
                    doneValues.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    resolver.update(uri, doneValues, null, null);

                    showToast("Saved to Downloads/PDF Crop Studio/" + safeName);
                    return true;
                } else {
                    File exportDir = new File(getCacheDir(), "exports");
                    if (!exportDir.exists() && !exportDir.mkdirs()) {
                        return false;
                    }
                    File outFile = new File(exportDir, safeName);
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(bytes);
                        fos.flush();
                    }

                    Uri shareUri = FileProvider.getUriForFile(
                        MainActivity.this,
                        getPackageName() + ".fileprovider",
                        outFile
                    );

                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType(resolvedMime);
                    shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                    runOnUiThread(() -> {
                        Intent chooser = Intent.createChooser(shareIntent, safeName);
                        startActivity(chooser);
                    });
                    return true;
                }
            } catch (Exception e) {
                return false;
            }
        }

        private String sanitizeFileName(String rawName) {
            String fallback = "export_" + System.currentTimeMillis();
            if (rawName == null || rawName.trim().isEmpty()) {
                return fallback;
            }
            String clean = rawName.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
            return clean.isEmpty() ? fallback : clean;
        }

        private void showToast(String message) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
        }
    }
}
