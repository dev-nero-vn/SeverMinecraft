package vn.tideus.linux;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URI;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final String PREFS = "tideus-linux";
    private static final String KEY_HOST = "host";
    private static final String KEY_TOKEN = "token";

    private static final int BG = Color.rgb(8, 13, 23);
    private static final int PANEL = Color.rgb(16, 26, 42);
    private static final int PANEL_2 = Color.rgb(22, 36, 56);
    private static final int TEXT = Color.rgb(239, 246, 255);
    private static final int MUTED = Color.rgb(141, 162, 187);
    private static final int BLUE = Color.rgb(40, 142, 234);
    private static final int CYAN = Color.rgb(82, 216, 244);
    private static final int GREEN = Color.rgb(70, 212, 154);

    private SharedPreferences preferences;
    private EditText hostField;
    private EditText tokenField;
    private FrameLayout root;
    private WebView webView;
    private String currentHost = "";
    private String currentToken = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        showConnectScreen();
    }

    private void showConnectScreen() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(22), dp(22), dp(30));
        scroll.addView(page);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = new TextView(this);
        logo.setText("T");
        logo.setTextSize(24);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setTextColor(Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(BLUE, 15, BLUE));
        brandRow.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout brandNames = new LinearLayout(this);
        brandNames.setOrientation(LinearLayout.VERTICAL);
        brandNames.setPadding(dp(12), 0, 0, 0);
        brandNames.addView(text("TIDEUS LINUX", 17, TEXT, true));
        brandNames.addView(text("ANDROID INSTANCE MANAGER", 9, MUTED, true));
        brandRow.addView(brandNames, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(brandRow);

        TextView chip = text("LOCAL HOST  ·  SECURE PAIRING", 9, CYAN, true);
        chip.setPadding(dp(11), dp(9), dp(11), dp(9));
        chip.setBackground(round(PANEL_2, 20, Color.rgb(43, 75, 105)));
        LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, -2);
        chipParams.topMargin = dp(34);
        page.addView(chip, chipParams);

        TextView title = text("Quản lý mọi máy\nAndroid tại một nơi.", 31, TEXT, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(15);
        page.addView(title, titleParams);

        TextView subtitle = text(
                "Kết nối tới Linux host đang chạy Redroid. Tạo máy, xem trạng thái và quản lý từng máy Android độc lập.",
                13, MUTED, false);
        subtitle.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.topMargin = dp(13);
        page.addView(subtitle, subtitleParams);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(17), dp(18), dp(17), dp(18));
        form.setBackground(round(PANEL, 18, Color.rgb(42, 59, 82)));
        LinearLayout.LayoutParams formParams = new LinearLayout.LayoutParams(-1, -2);
        formParams.topMargin = dp(27);
        page.addView(form, formParams);

        form.addView(text("ĐỊA CHỈ LINUX HOST", 10, CYAN, true));
        hostField = field("Ví dụ: http://192.168.1.7:8787");
        hostField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        hostField.setText(preferences.getString(KEY_HOST, ""));
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, dp(50));
        fieldParams.topMargin = dp(9);
        form.addView(hostField, fieldParams);

        TextView tokenLabel = text("MÃ GHÉP ĐÔI", 10, CYAN, true);
        LinearLayout.LayoutParams tokenLabelParams = new LinearLayout.LayoutParams(-1, -2);
        tokenLabelParams.topMargin = dp(20);
        form.addView(tokenLabel, tokenLabelParams);

        tokenField = field("Dán mã lấy từ lệnh setup-host.sh");
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tokenField.setText(preferences.getString(KEY_TOKEN, ""));
        LinearLayout.LayoutParams tokenParams = new LinearLayout.LayoutParams(-1, dp(50));
        tokenParams.topMargin = dp(9);
        form.addView(tokenField, tokenParams);

        Button connect = button("Kết nối Linux host  →", true);
        LinearLayout.LayoutParams connectParams = new LinearLayout.LayoutParams(-1, dp(52));
        connectParams.topMargin = dp(22);
        form.addView(connect, connectParams);
        connect.setOnClickListener(v -> connectToHost());

        LinearLayout how = new LinearLayout(this);
        how.setOrientation(LinearLayout.VERTICAL);
        how.setPadding(dp(16), dp(15), dp(16), dp(15));
        how.setBackground(round(Color.rgb(12, 24, 39), 15, Color.rgb(37, 58, 81)));
        LinearLayout.LayoutParams howParams = new LinearLayout.LayoutParams(-1, -2);
        howParams.topMargin = dp(15);
        page.addView(how, howParams);
        how.addView(text("KẾT NỐI NHANH", 9, CYAN, true));
        TextView instructions = text(
                "1. Trên Linux: chạy TIDEUS LINUX bằng TIDEUS_BIND=0.0.0.0 bash run.sh\n" +
                "2. Dùng IP LAN của Linux và cổng 8787.\n" +
                "3. Dán mã ghép đôi được tạo trong bước thiết lập host.",
                11, MUTED, false);
        instructions.setLineSpacing(dp(5), 1.0f);
        LinearLayout.LayoutParams instructionsParams = new LinearLayout.LayoutParams(-1, -2);
        instructionsParams.topMargin = dp(10);
        how.addView(instructions, instructionsParams);

        TextView disclaimer = text(
                "APK này là bộ điều khiển. Các Android instance thực sự chạy trên Linux host; điện thoại và host phải kết nối được với nhau qua mạng.",
                10, MUTED, false);
        disclaimer.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams disclaimerParams = new LinearLayout.LayoutParams(-1, -2);
        disclaimerParams.topMargin = dp(20);
        page.addView(disclaimer, disclaimerParams);

        setContentView(root);
    }

    private void connectToHost() {
        String host = hostField.getText().toString().trim();
        String token = tokenField.getText().toString().trim();

        if (host.isEmpty()) {
            hostField.setError("Nhập địa chỉ Linux host.");
            return;
        }
        if (token.length() < 20) {
            tokenField.setError("Mã ghép đôi không hợp lệ.");
            return;
        }

        if (!host.startsWith("http://") && !host.startsWith("https://")) {
            host = "http://" + host;
        }
        while (host.endsWith("/")) host = host.substring(0, host.length() - 1);

        try {
            URI uri = URI.create(host);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                throw new IllegalArgumentException("Chỉ hỗ trợ địa chỉ HTTP hoặc HTTPS.");
            }
            if (uri.getHost() == null || uri.getHost().equals("localhost") ||
                    uri.getHost().equals("127.0.0.1")) {
                throw new IllegalArgumentException("Hãy nhập IP hoặc tên máy Linux host, không nhập localhost của điện thoại.");
            }
            if (uri.getPort() == -1) host += ":8787";
        } catch (Exception e) {
            hostField.setError(e.getMessage() == null ? "Địa chỉ host không hợp lệ." : e.getMessage());
            return;
        }

        currentHost = host;
        currentToken = token;
        preferences.edit().putString(KEY_HOST, host).putString(KEY_TOKEN, token).apply();
        showDashboard();
    }

    private void showDashboard() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(7), dp(10), dp(7));
        bar.setBackgroundColor(Color.rgb(13, 22, 37));

        TextView brand = text("T  TIDEUS LINUX", 14, TEXT, true);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));

        Button change = button("Đổi host", false);
        LinearLayout.LayoutParams changeParams = new LinearLayout.LayoutParams(-2, dp(38));
        bar.addView(change, changeParams);
        change.setOnClickListener(v -> showConnectScreen());

        shell.addView(bar, new LinearLayout.LayoutParams(-1, dp(52)));
        webView = new WebView(this);
        webView.setBackgroundColor(BG);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setLoadsImagesAutomatically(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String target = request.getUrl().toString();
                return !target.startsWith(currentHost);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    Toast.makeText(MainActivity.this,
                            "Không kết nối được Linux host. Kiểm tra Wi-Fi, IP và mã ghép đôi.",
                            Toast.LENGTH_LONG).show();
                }
            }
        });

        shell.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        String url = currentHost + "/#pair=" + android.net.Uri.encode(currentToken);
        webView.loadUrl(url);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else if (webView != null) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Ngắt kết nối?")
                    .setMessage("Bạn có thể kết nối lại với Linux host bất cứ lúc nào.")
                    .setNegativeButton("Ở lại", null)
                    .setPositiveButton("Đổi host", (d, w) -> showConnectScreen())
                    .show();
        } else {
            super.onBackPressed();
        }
    }

    private EditText field(String hint) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setTextSize(13);
        edit.setTextColor(TEXT);
        edit.setHintTextColor(Color.rgb(103, 123, 148));
        edit.setHint(hint);
        edit.setPadding(dp(13), 0, dp(13), 0);
        edit.setBackground(round(Color.rgb(8, 18, 31), 11, Color.rgb(48, 69, 96)));
        return edit;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.WHITE : Color.rgb(194, 215, 236));
        button.setPadding(dp(13), 0, dp(13), 0);
        button.setBackground(round(primary ? BLUE : PANEL_2, 12,
                primary ? Color.rgb(83, 176, 255) : Color.rgb(48, 69, 96)));
        return button;
    }

    private GradientDrawable round(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
