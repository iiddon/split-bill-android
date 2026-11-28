package io.github.iiddon.splitbill;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.view.View;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(SplitBillPlugin.class);
        super.onCreate(savedInstanceState);

        final WebView wv = getBridge().getWebView();

        // Ukuran huruf: ikuti ukuran font HP, sedikit lebih besar dari bawaan WebView
        float scale = getResources().getConfiguration().fontScale;
        wv.getSettings().setTextZoom(Math.round(Math.max(1f, scale) * 105));

        // Selalu ambil tampilan terbaru dari GitHub Pages; pakai salinan lama hanya kalau sedang offline
        wv.getSettings().setCacheMode(isOnline() ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_CACHE_ELSE_NETWORK);

        // Jangan tertutup status bar / tombol navigasi / keyboard (Android 15 edge-to-edge)
        final View root = (View) wv.getParent();
        root.setBackgroundColor(0xFFF3F4F1);
        WindowInsetsControllerCompat ctl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        ctl.setAppearanceLightStatusBars(true);
        ctl.setAppearanceLightNavigationBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(root);

        // Tombol back: mundur di dalam aplikasi; di Beranda tanya dulu sebelum keluar
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                wv.evaluateJavascript("(window.splitbillBack&&window.splitbillBack())?'1':'0'", value -> {
                    if (value != null && value.contains("1")) return;
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Keluar dari Split Bill?")
                        .setMessage("Tagihan kamu tetap tersimpan di HP ini.")
                        .setNegativeButton("Batal", null)
                        .setPositiveButton("Keluar", (d, w) -> finish())
                        .show();
                });
            }
        });
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }
}
