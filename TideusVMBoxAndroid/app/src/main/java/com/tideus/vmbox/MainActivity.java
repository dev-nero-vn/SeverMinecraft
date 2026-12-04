package com.tideus.vmbox;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.DownloadListener;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 4201;
    private SharedPreferences prefs;
    private WebView web;
    private TextView status;
    private TextView hostLabel;
    private Button connectButton;
    private String hostUrl = "";
    private String pairingPin = "";
    private ValueCallback<Uri[]> uploadCallback;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8, 7, 20));
        getWindow().setNavigationBarColor(Color.rgb(8, 13, 24));
        prefs = getSharedPreferences("zayvrix_vm_box", MODE_PRIVATE);
        hostUrl = prefs.getString("host_url", "");
        applyConnectIntent(getIntent());
        buildLayout();
        configureWebView();
        updateHostLabels();
        if (!statusMessage.isEmpty()) status.setText(statusMessage);
        if (hostUrl.isEmpty()) {
            askForHost();
        } else {
            loadHost();
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 13, 24));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(10), dp(12), dp(10));
        bar.setBackgroundColor(Color.rgb(23, 12, 43));

        TextView mark = new TextView(this);
        mark.setText("Z");
        mark.setTextColor(Color.WHITE);
        mark.setTextSize(17);
        mark.setGravity(Gravity.CENTER);
        mark.setTypeface(null, 1);
        mark.setBackgroundColor(Color.rgb(139, 66, 245));
        bar.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(10), 0, dp(8), 0);
        TextView name = new TextView(this);
        name.setText("Zayvrix");
        name.setTextColor(Color.WHITE);
        name.setTextSize(14);
        name.setTypeface(null, 1);
        TextView subtitle = new TextView(this);
        subtitle.setText("CLOUD ANDROID MANAGER");
        subtitle.setTextColor(Color.rgb(143, 162, 189));
        subtitle.setTextSize(9);
        titles.addView(name);
        titles.addView(subtitle);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        connectButton = new Button(this);
        connectButton.setText("Host ⚙");
        connectButton.setTextSize(11);
        connectButton.setOnClickListener(v -> askForHost());
        bar.addView(connectButton);
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = new TextView(this);
        status.setText("Đang kết nối Host…");
        status.setTextColor(Color.rgb(161, 184, 215));
        status.setTextSize(11);
        status.setPadding(dp(14), dp(7), dp(14), dp(7));
        status.setBackgroundColor(Color.rgb(30, 14, 56));
        root.addView(status);

        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        web.setBackgroundColor(Color.rgb(8, 13, 24));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                Uri base = Uri.parse(hostUrl);
                if (uri.getHost() != null && uri.getHost().equalsIgnoreCase(base.getHost())
                        && uri.getPort() == base.getPort()) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                status.setText("Đang mở Zayvrix Host…");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                status.setText("Host: " + hostUrl);
            }

            @Override
            public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                                        android.webkit.WebResourceError error) {
                if (request.isForMainFrame()) {
                    status.setText("Không kết nối được Host · Kiểm tra IP và Wi-Fi");
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (uploadCallback != null) uploadCallback.onReceiveValue(null);
                uploadCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/vnd.android.package-archive"});
                try {
                    startActivityForResult(intent, PICK_FILE);
                } catch (Exception e) {
                    uploadCallback = null;
                    return false;
                }
                return true;
            }
        });
    }

    private String normalizeHost(String input) {
        String value = input.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Nhập địa chỉ Host.");
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            value = "http://" + value;
        }
        Uri uri = Uri.parse(value);
        if (uri.getHost() == null) throw new IllegalArgumentException("Địa chỉ Host không hợp lệ.");
        if (uri.getPort() == -1) {
            value = new Uri.Builder().scheme(uri.getScheme())
                    .encodedAuthority(uri.getHost() + ":8765").path("/").build().toString();
        }
        if (!value.endsWith("/")) value += "/";
        return value;
    }

    private void askForHost() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(hostUrl.isEmpty() ? "" : hostUrl);
        input.setHint("192.168.1.7:8765");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setSelectAllOnFocus(true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(18), dp(4), dp(18), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Kết nối Zayvrix Host")
                .setMessage("Nhập IP máy tính đang chạy AndroidBox và Zayvrix Host. Ví dụ: 192.168.1.7:8765")
                .setView(box)
                .setNegativeButton("Hủy", (dialog, which) -> {
                    if (hostUrl.isEmpty()) status.setText("Chưa kết nối Host.");
                })
                .setPositiveButton("Kết nối", (dialog, which) -> {
                    try {
                        hostUrl = normalizeHost(input.getText().toString());
                        prefs.edit().putString("host_url", hostUrl).apply();
                        updateHostLabels();
                        loadHost();
                    } catch (IllegalArgumentException e) {
                        status.setText(e.getMessage());
                        askForHost();
                    }
                }).show();
    }

    private void updateHostLabels() {
        if (connectButton != null) connectButton.setText(hostUrl.isEmpty() ? "Host ⚙" : "Đổi Host");
    }

    private void loadHost() {
        if (hostUrl.isEmpty()) return;
        status.setText("Đang kết nối " + hostUrl);
        Uri.Builder target = Uri.parse(hostUrl).buildUpon();
        if (!pairingPin.isEmpty()) {
            target.appendQueryParameter("pair_pin", pairingPin);
            pairingPin = "";
        }
        web.loadUrl(target.build().toString());
    }

    private void applyConnectIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        Uri link = intent.getData();
        if (!"zayvrix".equalsIgnoreCase(link.getScheme())
                || !"connect".equalsIgnoreCase(link.getHost())) return;
        String host = link.getQueryParameter("host");
        String pin = link.getQueryParameter("pin");
        if (host == null || pin == null || !pin.matches("\\d{6}")) {
            statusMessage = "Liên kết ghép nối Zayvrix không hợp lệ.";
            return;
        }
        try {
            hostUrl = normalizeHost(host);
            pairingPin = pin;
            prefs.edit().putString("host_url", hostUrl).apply();
        } catch (IllegalArgumentException e) {
            statusMessage = e.getMessage();
        }
    }

    private String statusMessage = "";

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String oldHost = hostUrl;
        applyConnectIntent(intent);
        if (!hostUrl.isEmpty() && (!hostUrl.equals(oldHost) || !pairingPin.isEmpty())) {
            updateHostLabels();
            loadHost();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE && uploadCallback != null) {
            Uri[] result = (resultCode == RESULT_OK && data != null && data.getData() != null)
                    ? new Uri[]{data.getData()} : null;
            uploadCallback.onReceiveValue(result);
            uploadCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (uploadCallback != null) uploadCallback.onReceiveValue(null);
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
