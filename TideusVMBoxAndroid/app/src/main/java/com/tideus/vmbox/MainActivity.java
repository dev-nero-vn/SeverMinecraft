package com.tideus.vmbox;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String PREFS = "zayvrix_cloud";
    private static final int PICK_CLOUD_FILE = 2401;
    private static final int BG = Color.rgb(8, 7, 20);
    private static final int PANEL = Color.rgb(24, 16, 43);
    private static final int PANEL2 = Color.rgb(18, 29, 48);
    private static final int PURPLE = Color.rgb(160, 91, 255);
    private static final int MUTED = Color.rgb(167, 153, 194);
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private String cloudUrl = "";
    private String accessToken = "";
    private LinearLayout root;
    private LinearLayout vmList;
    private TextView connectionText;
    private TextView summaryText;
    private Button connectButton;
    private volatile boolean loading = false;

    private interface IoTask {
        void run() throws Exception;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(Color.rgb(10, 10, 24));
        cloudUrl = getPreferences(MODE_PRIVATE).getString("cloud_url", "");
        accessToken = getPreferences(MODE_PRIVATE).getString("cloud_token", "");
        buildHome();
        if (cloudUrl.isEmpty() || accessToken.isEmpty()) {
            connectionText.setText("Cloud Host chưa kết nối");
            summaryText.setText("Bạn vẫn có thể mở giao diện và xem cấu hình. Kết nối Cloud sẽ tự xác thực khi máy chủ sẵn sàng.");
            showEmpty("Chưa có máy Android", "Cloud Linux/API chưa được triển khai. Chưa cần nhập HTTPS hoặc token để mở ứng dụng.");
        } else {
            refreshCloud();
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private void buildHome() {
        root = vertical();
        root.setBackgroundColor(BG);

        LinearLayout header = horizontal();
        header.setPadding(dp(17), dp(15), dp(14), dp(13));
        header.setBackgroundColor(Color.rgb(23, 12, 43));

        TextView logo = text("Z", 21, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(PURPLE, 0, 14));
        header.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout brand = vertical();
        brand.setPadding(dp(11), 0, 0, 0);
        brand.addView(text("Zayvrix", 18, Color.WHITE, true));
        brand.addView(text("CLOUD PHONE", 10, MUTED, true));
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));

        connectButton = makeButton("Cloud ⚙", false);
        connectButton.setOnClickListener(v -> showCloudSettings(false));
        header.addView(connectButton);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = vertical();
        body.setPadding(dp(16), dp(18), dp(16), dp(28));

        body.addView(text("ANDROID CLOUD", 11, Color.rgb(205, 150, 255), true));
        TextView title = text("Máy Android của bạn", 25, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(5);
        body.addView(title, titleLp);
        TextView desc = text("Tạo và quản lý Android ảo chạy độc lập trên Cloud. Điện thoại chỉ dùng để xem và điều khiển.", 13, MUTED, false);
        desc.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = dp(7);
        body.addView(desc, descLp);

        // Hardware virtualization belongs to the remote Cloud host, not the controller handset.
        LinearLayout virtualizationCard = vertical();
        virtualizationCard.setPadding(dp(13), dp(12), dp(13), dp(12));
        virtualizationCard.setBackground(shape(PANEL2, Color.rgb(74, 57, 111), 15));
        LinearLayout.LayoutParams virtualizationLp = new LinearLayout.LayoutParams(-1, -2);
        virtualizationLp.topMargin = dp(14);
        body.addView(virtualizationCard, virtualizationLp);

        TextView virtualizationChip = text("ẢO HÓA BẰNG PHẦN CỨNG", 10, Color.WHITE, true);
        virtualizationChip.setLetterSpacing(0.04f);
        virtualizationChip.setPadding(dp(10), dp(7), dp(10), dp(7));
        virtualizationChip.setBackground(shape(Color.rgb(85, 48, 132), Color.rgb(139, 91, 205), 20));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, -2);
        chipLp.bottomMargin = dp(8);
        virtualizationCard.addView(virtualizationChip, chipLp);

        TextView cloudVirtualizationTitle = text("Tính toán trên Cloud Host", 14, Color.WHITE, true);
        virtualizationCard.addView(cloudVirtualizationTitle);
        TextView cloudVirtualizationBody = text(
                "Theo thiết kế Zayvrix, Android Box chạy trên máy chủ Cloud Linux và dùng khả năng ảo hóa phần cứng của máy chủ (ví dụ KVM/QEMU). CPU/SoC của điện thoại chỉ phục vụ hiển thị luồng hình ảnh và gửi thao tác, không phải CPU chạy Android ảo.",
                11, MUTED, false);
        cloudVirtualizationBody.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams cloudBodyLp = new LinearLayout.LayoutParams(-1, -2);
        cloudBodyLp.topMargin = dp(5);
        virtualizationCard.addView(cloudVirtualizationBody, cloudBodyLp);

        TextView droidVmNote = text(
                "Khác với giải pháp ảo hóa chạy trực tiếp trên điện thoại như DroidVM, vốn yêu cầu root và thiết bị có phần cứng hỗ trợ KVM, Gunyah hoặc GenieZone (nhóm thiết bị được nêu chủ yếu là chip cao cấp). Những yêu cầu phần cứng/root đó thuộc về thiết bị chạy guest cục bộ, không áp dụng cho điện thoại chỉ dùng Zayvrix làm bộ điều khiển.",
                10, Color.rgb(186, 174, 207), false);
        droidVmNote.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams droidNoteLp = new LinearLayout.LayoutParams(-1, -2);
        droidNoteLp.topMargin = dp(8);
        virtualizationCard.addView(droidVmNote, droidNoteLp);

        LinearLayout statusCard = vertical();
        statusCard.setPadding(dp(14), dp(13), dp(14), dp(13));
        statusCard.setBackground(shape(PANEL2, Color.rgb(55, 47, 83), 16));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(18);
        body.addView(statusCard, statusLp);
        connectionText = text("Chưa kết nối Cloud", 14, Color.WHITE, true);
        statusCard.addView(connectionText);
        summaryText = text("Cấu hình Cloud API để tải danh sách máy của bạn.", 11, MUTED, false);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(-1, -2);
        sumLp.topMargin = dp(5);
        statusCard.addView(summaryText, sumLp);

        LinearLayout section = horizontal();
        LinearLayout.LayoutParams sectionLp = new LinearLayout.LayoutParams(-1, -2);
        sectionLp.topMargin = dp(24);
        body.addView(section, sectionLp);
        section.addView(text("Máy ảo của tôi", 17, Color.WHITE, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        Button create = makeButton("+ Tạo máy", true);
        create.setOnClickListener(v -> showCreateDialog());
        section.addView(create);

        Button cloudFiles = makeButton("Kho file Cloud", false);
        cloudFiles.setOnClickListener(v -> showStorageDialog());
        LinearLayout.LayoutParams filesButtonLp = new LinearLayout.LayoutParams(-1, dp(42));
        filesButtonLp.topMargin = dp(10);
        body.addView(cloudFiles, filesButtonLp);

        vmList = vertical();
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(-1, -2);
        listLp.topMargin = dp(13);
        body.addView(vmList, listLp);
        showEmpty("Chưa có máy ảo", "Kết nối Cloud để xem hoặc tạo máy Android.");
        TextView footer = text("Zayvrix chỉ là ứng dụng điều khiển. Máy ảo và dữ liệu được lưu trên hạ tầng Cloud, không chạy trên điện thoại.", 10, Color.rgb(127, 115, 153), false);
        footer.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(-1, -2);
        footLp.topMargin = dp(20);
        body.addView(footer, footLp);

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private Button makeButton(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(11), dp(2), dp(11), dp(2));
        b.setBackground(shape(primary ? PURPLE : Color.rgb(49, 31, 72),
                primary ? 0 : Color.rgb(88, 57, 126), 11));
        return b;
    }

    private EditText edit(String hint, boolean secret) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.rgb(126, 116, 146));
        e.setHint(hint);
        e.setPadding(dp(12), dp(9), dp(12), dp(9));
        e.setBackground(shape(Color.rgb(12, 12, 27), Color.rgb(67, 51, 91), 10));
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private void showCloudSettings(boolean first) {
        LinearLayout box = vertical();
        box.setPadding(dp(4), dp(7), dp(4), 0);
        EditText url = edit("https://cloud.example.com", false);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(cloudUrl);
        EditText token = edit("Cloud access token", true);
        token.setText(accessToken);
        box.addView(text("Địa chỉ Cloud API (HTTPS)", 11, MUTED, true));
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(-1, -2);
        uLp.topMargin = dp(6);
        box.addView(url, uLp);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(14);
        box.addView(text("Access token do Cloud cấp", 11, MUTED, true), labelLp);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, -2);
        tLp.topMargin = dp(6);
        box.addView(token, tLp);
        TextView note = text("Ứng dụng không tự tạo máy chủ Cloud. Cần địa chỉ API và token hợp lệ do hệ thống Cloud Zayvrix cấp. Không nhập mật khẩu tài khoản vào đây.", 10, MUTED, false);
        note.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(-1, -2);
        nLp.topMargin = dp(12);
        box.addView(note, nLp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Kết nối Zayvrix Cloud")
                .setView(box)
                .setNegativeButton(first ? "Đóng" : "Hủy", (d, w) -> {
                    if (first && (cloudUrl.isEmpty() || accessToken.isEmpty())) {
                        connectionText.setText("Chưa cấu hình Cloud");
                    }
                })
                .setPositiveButton("Lưu và kết nối", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String base = normalizeCloudUrl(url.getText().toString());
                String key = token.getText().toString().trim();
                if (key.length() < 16) throw new IllegalArgumentException("Access token chưa hợp lệ.");
                cloudUrl = base;
                accessToken = key;
                getPreferences(MODE_PRIVATE).edit()
                        .putString("cloud_url", cloudUrl)
                        .putString("cloud_token", accessToken).apply();
                dialog.dismiss();
                refreshCloud();
            } catch (Exception ex) {
                Toast.makeText(this, ex.getMessage(), Toast.LENGTH_LONG).show();
            }
        }));
        dialog.show();
    }

    private String normalizeCloudUrl(String input) {
        String value = input.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Nhập địa chỉ Cloud API.");
        if (!value.startsWith("https://")) throw new IllegalArgumentException("Cloud API phải dùng HTTPS bảo mật.");
        android.net.Uri uri = android.net.Uri.parse(value);
        if (uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Địa chỉ Cloud API không hợp lệ.");
        }
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    private JSONObject request(String method, String path, JSONObject body) throws Exception {
        if (cloudUrl.isEmpty() || accessToken.isEmpty()) throw new IllegalStateException("Chưa cấu hình Cloud API.");
        URL url = new URL(cloudUrl + path);
        if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IllegalStateException("Chỉ chấp nhận HTTPS.");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = conn.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder raw = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) raw.append(line);
            }
        }
        conn.disconnect();
        JSONObject json = raw.length() == 0 ? new JSONObject() : new JSONObject(raw.toString());
        if (status < 200 || status >= 300) {
            String error = json.optString("detail", json.optString("error", "Cloud API trả về HTTP " + status));
            throw new IllegalStateException(error);
        }
        return json;
    }

    private void onIo(IoTask task) {
        if (loading) return;
        loading = true;
        io.execute(() -> {
            try {
                task.run();
            } catch (Exception ex) {
                String message = ex.getMessage() == null ? "Không thể kết nối Cloud." : ex.getMessage();
                main.post(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
            } finally {
                loading = false;
            }
        });
    }

    private void refreshCloud() {
        if (cloudUrl.isEmpty() || accessToken.isEmpty()) {
            connectionText.setText("Chưa cấu hình Cloud");
            summaryText.setText("Mở Cloud ⚙ để nhập địa chỉ API và access token.");
            showEmpty("Cloud chưa kết nối", "Chưa có máy ảo nào được tải từ máy chủ.");
            return;
        }
        connectionText.setText("Đang kết nối Cloud…");
        summaryText.setText(cloudUrl);
        onIo(() -> {
            JSONObject health = request("GET", "/api/v1/health", null);
            JSONObject response = request("GET", "/api/v1/vms", null);
            JSONArray items = response.optJSONArray("vms");
            if (items == null) items = new JSONArray();
            JSONArray finalItems = items;
            main.post(() -> {
                connectionText.setText("Cloud trực tuyến");
                summaryText.setText(finalItems.length() + " máy ảo · " + health.optString("region", "Cloud"));
                renderVms(finalItems);
            });
        });
    }

    private void showEmpty(String title, String detail) {
        if (vmList == null) return;
        vmList.removeAllViews();
        LinearLayout card = vertical();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(18), dp(24), dp(18), dp(24));
        card.setBackground(shape(PANEL, Color.rgb(59, 43, 83), 15));
        card.addView(text("☁", 28, Color.rgb(191, 139, 255), true));
        TextView heading = text(title, 15, Color.WHITE, true);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(-1, -2);
        hLp.topMargin = dp(8);
        card.addView(heading, hLp);
        TextView desc = text(detail, 11, MUTED, false);
        desc.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(-1, -2);
        dLp.topMargin = dp(5);
        card.addView(desc, dLp);
        vmList.addView(card);
    }

    private void renderVms(JSONArray items) {
        vmList.removeAllViews();
        if (items.length() == 0) {
            showEmpty("Chưa có máy Android", "Nhấn “Tạo máy” để yêu cầu Cloud cấp một Android VM.");
            return;
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject vm = items.optJSONObject(i);
            if (vm != null) vmList.addView(vmCard(vm));
        }
    }

    private View vmCard(JSONObject vm) {
        String id = vm.optString("id");
        String name = vm.optString("name", "Android VM");
        String state = vm.optString("state", "unknown");
        LinearLayout card = vertical();
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(shape(PANEL, Color.rgb(57, 43, 83), 15));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.bottomMargin = dp(11);
        card.setLayoutParams(cardLp);

        LinearLayout row = horizontal();
        TextView title = text(name, 15, Color.WHITE, true);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView stateLabel = text(state.equals("running") ? "● ĐANG CHẠY" :
                state.equals("starting") ? "◌ ĐANG MỞ" : "○ ĐÃ TẮT", 10,
                state.equals("running") ? Color.rgb(90, 224, 169) : MUTED, true);
        row.addView(stateLabel);
        card.addView(row);

        int cpu = vm.optInt("cpu_cores", 0);
        int ram = vm.optInt("ram_mb", 0);
        int disk = vm.optInt("disk_gb", 0);
        TextView spec = text(cpu + " CPU  ·  " + (ram / 1024.0) + " GB RAM  ·  " + disk + " GB", 11, MUTED, false);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-1, -2);
        sLp.topMargin = dp(7);
        card.addView(spec, sLp);

        TextView diskLocation = text("☁ Ổ đĩa Android: tệp QCOW2 riêng trên Cloud · không lưu trong app",
                10, Color.rgb(190, 170, 220), false);
        LinearLayout.LayoutParams diskLocationLp = new LinearLayout.LayoutParams(-1, -2);
        diskLocationLp.topMargin = dp(5);
        card.addView(diskLocation, diskLocationLp);

        TextView net = text("PING —   ·   CPU —   ·   RAM —", 10, Color.rgb(191, 174, 220), false);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(-1, -2);
        nLp.topMargin = dp(9);
        card.addView(net, nLp);
        loadMetrics(id, net);

        LinearLayout actions = horizontal();
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(-1, -2);
        aLp.topMargin = dp(12);
        card.addView(actions, aLp);
        Button open = makeButton("Xem màn hình VM", true);
        open.setOnClickListener(v -> openConsole(id, name));
        actions.addView(open, new LinearLayout.LayoutParams(0, dp(44), 1));
        Space gap = new Space(this);
        actions.addView(gap, new LinearLayout.LayoutParams(dp(7), 1));
        Button toggle = makeButton(state.equals("running") ? "Tắt" : "Khởi động", false);
        toggle.setOnClickListener(v -> changeVmState(id, state.equals("running")));
        actions.addView(toggle, new LinearLayout.LayoutParams(0, dp(44), 1));
        Space gap2 = new Space(this);
        actions.addView(gap2, new LinearLayout.LayoutParams(dp(7), 1));
        Button delete = makeButton("Xóa", false);
        delete.setOnClickListener(v -> confirmDelete(id, name));
        actions.addView(delete, new LinearLayout.LayoutParams(0, dp(44), 1));
        return card;
    }

    private void loadMetrics(String id, TextView target) {
        io.execute(() -> {
            try {
                JSONObject m = request("GET", "/api/v1/vms/" + id + "/metrics", null);
                String value = "PING " + m.optString("ping_ms", "—") + " ms   ·   CPU " +
                        m.optString("cpu_percent", "—") + "%   ·   RAM " +
                        m.optString("ram_used_mb", "—") + " MB";
                main.post(() -> target.setText(value));
            } catch (Exception ignored) { }
        });
    }

    private void changeVmState(String id, boolean running) {
        onIo(() -> {
            request("POST", "/api/v1/vms/" + id + (running ? "/stop" : "/start"), new JSONObject());
            main.post(() -> {
                Toast.makeText(this, running ? "Đã gửi lệnh tắt máy" : "Đang yêu cầu khởi động máy", Toast.LENGTH_SHORT).show();
                refreshCloud();
            });
        });
    }

    private void confirmDelete(String id, String name) {
        new AlertDialog.Builder(this)
                .setTitle("Xóa " + name + "?")
                .setMessage("Xóa máy ảo và toàn bộ dữ liệu trên Cloud. Không thể hoàn tác.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa máy", (d, w) -> onIo(() -> {
                    request("DELETE", "/api/v1/vms/" + id, null);
                    main.post(this::refreshCloud);
                })).show();
    }

    private void openConsole(String id, String name) {
        onIo(() -> {
            JSONObject result = request("GET", "/api/v1/vms/" + id + "/console", null);
            String consoleUrl = result.optString("console_url", "");
            if (!consoleUrl.startsWith("https://")) throw new IllegalStateException("Cloud chưa trả về địa chỉ console HTTPS.");
            android.net.Uri u = android.net.Uri.parse(consoleUrl);
            android.net.Uri base = android.net.Uri.parse(cloudUrl);
            if (u.getHost() == null || !u.getHost().equalsIgnoreCase(base.getHost())) {
                throw new IllegalStateException("Console phải nằm trên cùng miền Cloud đã kết nối.");
            }
            main.post(() -> showConsole(consoleUrl, name));
        });
    }

    private void showConsole(String url, String name) {
        WebView viewer = new WebView(this);
        WebSettings settings = viewer.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        viewer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        viewer.setBackgroundColor(Color.BLACK);
        viewer.setWebChromeClient(new WebChromeClient());
        viewer.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                android.net.Uri uri = request.getUrl();
                android.net.Uri base = android.net.Uri.parse(cloudUrl);
                return !"https".equals(uri.getScheme()) || !base.getHost().equalsIgnoreCase(uri.getHost());
            }
        });
        LinearLayout wrap = vertical();
        wrap.setBackgroundColor(Color.BLACK);
        LinearLayout bar = horizontal();
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bar.setBackgroundColor(Color.rgb(22, 12, 39));
        LinearLayout consoleTitle = vertical();
        consoleTitle.addView(text(name, 14, Color.WHITE, true));
        TextView liveLabel = text("MÀN HÌNH TRỰC TIẾP · Cloud Console", 9, Color.rgb(172, 139, 219), true);
        LinearLayout.LayoutParams liveLabelLp = new LinearLayout.LayoutParams(-1, -2);
        liveLabelLp.topMargin = dp(3);
        consoleTitle.addView(liveLabel, liveLabelLp);
        bar.addView(consoleTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = makeButton("Đóng", false);
        bar.addView(close);
        wrap.addView(bar);
        wrap.addView(viewer, new LinearLayout.LayoutParams(-1, 0, 1));
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.setView(wrap);
        dialog.setOnDismissListener(d -> {
            viewer.stopLoading();
            viewer.destroy();
        });
        dialog.show();
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        viewer.loadUrl(url);
    }

    private void showCreateDialog() {
        if (cloudUrl.isEmpty() || accessToken.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Cloud Host chưa sẵn sàng")
                    .setMessage("Không cần nhập HTTPS/token để dùng giao diện. Tuy nhiên, tạo Android VM thật cần Cloud Linux Host, API bảo mật và hệ thống cấp phiên đăng nhập. Các dịch vụ đó chưa được triển khai nên hiện chưa thể khởi chạy máy thật.")
                    .setPositiveButton("Đã hiểu", null)
                    .setNeutralButton("Cấu hình nâng cao", (d, w) -> showCloudSettings(false))
                    .show();
            return;
        }
        LinearLayout box = vertical();
        box.setPadding(dp(5), dp(5), dp(5), 0);
        EditText name = edit("Zayvrix-Android-01", false);
        box.addView(text("Tên máy", 11, MUTED, true));
        box.addView(name);
        EditText cpu = edit("2", false);
        EditText ram = edit("4096", false);
        EditText disk = edit("32", false);
        cpu.setInputType(InputType.TYPE_CLASS_NUMBER);
        ram.setInputType(InputType.TYPE_CLASS_NUMBER);
        disk.setInputType(InputType.TYPE_CLASS_NUMBER);
        addField(box, "CPU cores", cpu);
        addField(box, "RAM (MB)", ram);
        addField(box, "Dung lượng ổ đĩa (GB)", disk);
        TextView note = text("CPU, RAM và ổ đĩa nằm trên Cloud. Mỗi máy dùng một tệp QCOW2 riêng; dung lượng Android ảo không chiếm bộ nhớ cài app.", 10, MUTED, false);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(8);
        box.addView(note, noteLp);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Tạo Android Cloud Phone")
                .setView(box)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Tạo máy", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String n = name.getText().toString().trim();
                int c = Integer.parseInt(cpu.getText().toString().trim());
                int r = Integer.parseInt(ram.getText().toString().trim());
                int g = Integer.parseInt(disk.getText().toString().trim());
                if (n.isEmpty() || c < 1 || c > 8 || r < 2048 || r > 16384 || g < 8 || g > 256) {
                    throw new IllegalArgumentException("Kiểm tra tên máy, CPU 1–8, RAM 2048–16384 MB và ổ đĩa 8–256 GB.");
                }
                JSONObject body = new JSONObject();
                body.put("name", n);
                body.put("cpu_cores", c);
                body.put("ram_mb", r);
                body.put("disk_gb", g);
                body.put("android_version", "Android-x86_64");
                body.put("disk_format", "qcow2");
                dialog.dismiss();
                onIo(() -> {
                    request("POST", "/api/v1/vms", body);
                    main.post(this::refreshCloud);
                });
            } catch (Exception ex) {
                Toast.makeText(this, ex.getMessage(), Toast.LENGTH_LONG).show();
            }
        }));
        dialog.show();
    }

    private String formatBytes(long bytes) {
        if (bytes < 0) return "Không rõ";
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024.0;
            unit++;
        }
        return String.format(java.util.Locale.US, "%.2f %s", value, units[unit]);
    }

    private final Runnable[] reloadHolder = new Runnable[1];

    private void showStorageDialog() {
        LinearLayout box = vertical();
        box.setPadding(dp(5), dp(5), dp(5), 0);

        TextView usage = text("Đang tải dung lượng Cloud…", 12, Color.WHITE, true);
        box.addView(usage);

        TextView explanation = text(
                "Ổ đĩa Android ảo được lưu riêng trên Cloud. Tệp tải lên được truyền theo luồng trực tiếp, không tạo bản sao đầy đủ trong bộ nhớ app.",
                10, MUTED, false);
        explanation.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams explanationLp = new LinearLayout.LayoutParams(-1, -2);
        explanationLp.topMargin = dp(7);
        box.addView(explanation, explanationLp);

        LinearLayout fileList = vertical();
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(-1, -2);
        listLp.topMargin = dp(12);
        box.addView(fileList, listLp);

        Button upload = makeButton("＋ Tải tệp lên Cloud", true);
        LinearLayout.LayoutParams uploadLp = new LinearLayout.LayoutParams(-1, dp(44));
        uploadLp.topMargin = dp(12);
        box.addView(upload, uploadLp);
        Button refresh = makeButton("Làm mới kho file", false);
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(-1, dp(42));
        refreshLp.topMargin = dp(7);
        box.addView(refresh, refreshLp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Kho lưu trữ Cloud")
                .setView(box)
                .setPositiveButton("Đóng", null)
                .create();

        Runnable reload = () -> {
            usage.setText("Đang tải dung lượng Cloud…");
            fileList.removeAllViews();
            onIo(() -> {
                JSONObject quota = request("GET", "/api/v1/storage/usage", null);
                JSONObject listing = request("GET", "/api/v1/storage/files", null);
                JSONArray files = listing.optJSONArray("files");
                if (files == null) files = new JSONArray();
                JSONArray finalFiles = files;
                long used = quota.optLong("used_bytes", -1);
                long total = quota.optLong("total_bytes", -1);
                long free = quota.optLong("available_bytes", -1);
                main.post(() -> {
                    String line = "Đã dùng: " + formatBytes(used) +
                            (total >= 0 ? " / " + formatBytes(total) : "") +
                            (free >= 0 ? "  ·  Còn: " + formatBytes(free) : "");
                    usage.setText(line);
                    fileList.removeAllViews();
                    if (finalFiles.length() == 0) {
                        TextView empty = text("Kho file đang trống.", 11, MUTED, false);
                        empty.setPadding(0, dp(8), 0, dp(8));
                        fileList.addView(empty);
                    } else {
                        for (int i = 0; i < finalFiles.length(); i++) {
                            JSONObject item = finalFiles.optJSONObject(i);
                            if (item != null) fileList.addView(cloudFileRow(item, reloadHolder[0]));
                        }
                    }
                });
            });
        };
        reloadHolder[0] = reload;
        upload.setOnClickListener(v -> pickCloudFile());
        refresh.setOnClickListener(v -> reload.run());
        dialog.show();
        reload.run();
    }

    private View cloudFileRow(JSONObject item, Runnable reload) {
        LinearLayout row = horizontal();
        row.setPadding(dp(9), dp(8), dp(7), dp(8));
        row.setBackground(shape(PANEL, Color.rgb(57, 43, 83), 10));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.bottomMargin = dp(7);
        row.setLayoutParams(rowLp);

        String id = item.optString("id", "");
        String name = item.optString("name", "Cloud file");
        long size = item.optLong("size_bytes", -1);
        LinearLayout info = vertical();
        info.addView(text(name, 11, Color.WHITE, true));
        TextView sizeText = text(formatBytes(size), 10, MUTED, false);
        LinearLayout.LayoutParams sizeLp = new LinearLayout.LayoutParams(-1, -2);
        sizeLp.topMargin = dp(3);
        info.addView(sizeText, sizeLp);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        Button remove = makeButton("Xóa", false);
        remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Xóa tệp trên Cloud?")
                .setMessage("Tệp “" + name + "” sẽ bị xóa khỏi kho lưu trữ Cloud.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (d, w) -> onIo(() -> {
                    request("DELETE", "/api/v1/storage/files/" + Uri.encode(id), null);
                    main.post(() -> {
                        Toast.makeText(this, "Đã xóa tệp Cloud", Toast.LENGTH_SHORT).show();
                        if (reload != null) reload.run();
                    });
                })).show());
        row.addView(remove);
        return row;
    }

    private void pickCloudFile() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, PICK_CLOUD_FILE);
        } catch (Exception ex) {
            Toast.makeText(this, "Không mở được trình chọn tệp.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_CLOUD_FILE || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri selected = data.getData();
        onIo(() -> {
            uploadCloudFile(selected);
            main.post(() -> Toast.makeText(this,
                    "Đã tải tệp lên Cloud. Nhấn “Làm mới kho file” để cập nhật danh sách.",
                    Toast.LENGTH_LONG).show());
        });
    }

    private void uploadCloudFile(Uri uri) throws Exception {
        String name = "upload.bin";
        long size = -1;
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex);
            }
        }

        String encodedName = URLEncoder.encode(name, "UTF-8");
        URL endpoint = new URL(cloudUrl + "/api/v1/storage/files?filename=" + encodedName);
        HttpURLConnection conn = (HttpURLConnection) endpoint.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(120000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Content-Type", "application/octet-stream");
        conn.setRequestProperty("X-File-Name", encodedName);
        if (size >= 0) conn.setFixedLengthStreamingMode(size);
        else conn.setChunkedStreamingMode(64 * 1024);

        try (InputStream input = getContentResolver().openInputStream(uri);
             OutputStream output = conn.getOutputStream()) {
            if (input == null) throw new IllegalStateException("Không đọc được tệp đã chọn.");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
        } catch (Exception ex) {
            conn.disconnect();
            throw ex;
        }

        int status = conn.getResponseCode();
        InputStream response = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder raw = new StringBuilder();
        if (response != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) raw.append(line);
            }
        }
        conn.disconnect();
        if (status < 200 || status >= 300) {
            JSONObject error = raw.length() == 0 ? new JSONObject() : new JSONObject(raw.toString());
            throw new IllegalStateException(error.optString("detail",
                    error.optString("error", "Tải tệp lên thất bại (HTTP " + status + ").")));
        }
    }

    private void addField(LinearLayout parent, String label, EditText input) {
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(12);
        parent.addView(text(label, 11, MUTED, true), labelLp);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, -2);
        inputLp.topMargin = dp(5);
        parent.addView(input, inputLp);
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
