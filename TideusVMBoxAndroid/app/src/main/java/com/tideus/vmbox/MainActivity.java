package com.tideus.vmbox;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String PREFS = "zayvrix_node";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView state;
    private TextView address;
    private TextView pin;
    private TextView note;
    private Runnable refresher;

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

    private TextView makeText(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.rgb(8, 7, 20));
        getWindow().setNavigationBarColor(Color.rgb(8, 7, 20));
        build();
        NodeServerService.start(this);
        refresher = new Runnable() {
            @Override public void run() {
                updateStatus();
                handler.postDelayed(this, 1500);
            }
        };
        handler.post(refresher);
    }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 7, 20));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(15), dp(16), dp(15));
        header.setBackgroundColor(Color.rgb(24, 13, 43));
        TextView logo = makeText("Z", 22, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(Color.rgb(145, 71, 240), 0, 13));
        header.addView(logo, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.VERTICAL);
        title.setPadding(dp(10), 0, 0, 0);
        title.addView(makeText("Zayvrix Node", 18, Color.WHITE, true));
        title.addView(makeText("ANDROID SERVER", 10, Color.rgb(185, 161, 215), true));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(18), dp(16), dp(24));

        body.addView(makeText("VIVO 1718 · ANDROID 8.1", 11, Color.rgb(202, 148, 255), true));
        TextView headline = makeText("Máy chủ Zayvrix", 25, Color.WHITE, true);
        LinearLayout.LayoutParams h = new LinearLayout.LayoutParams(-1, -2);
        h.topMargin = dp(5);
        body.addView(headline, h);

        state = makeText("Đang khởi động…", 15, Color.WHITE, true);
        address = makeText("Đang dò địa chỉ mạng…", 13, Color.rgb(204, 228, 255), false);
        pin = makeText("PIN: ------", 15, Color.rgb(216, 185, 255), true);
        note = makeText("", 11, Color.rgb(171, 158, 194), false);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(14));
        panel.setBackground(shape(Color.rgb(20, 30, 49), Color.rgb(61, 47, 86), 16));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(17);
        body.addView(panel, p);
        panel.addView(state);
        addGap(panel, 8);
        panel.addView(address);
        addGap(panel, 10);
        panel.addView(pin);

        Button copy = button("Sao chép địa chỉ", true);
        copy.setOnClickListener(v -> copy(address.getText().toString()));
        LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(-1, dp(46));
        c.topMargin = dp(12);
        panel.addView(copy, c);

        Button stop = button("Dừng máy chủ", false);
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, NodeServerService.class));
            Toast.makeText(this, "Đã gửi lệnh dừng", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams s = new LinearLayout.LayoutParams(-1, dp(46));
        s.topMargin = dp(8);
        panel.addView(stop, s);

        LinearLayout notePanel = new LinearLayout(this);
        notePanel.setOrientation(LinearLayout.VERTICAL);
        notePanel.setPadding(dp(14), dp(14), dp(14), dp(14));
        notePanel.setBackground(shape(Color.rgb(25, 16, 39), Color.rgb(66, 43, 91), 15));
        LinearLayout.LayoutParams n = new LinearLayout.LayoutParams(-1, -2);
        n.topMargin = dp(16);
        body.addView(notePanel, n);
        notePanel.addView(makeText("Thông tin quan trọng", 14, Color.WHITE, true));
        addGap(notePanel, 6);
        notePanel.addView(makeText("Vivo đang chạy dịch vụ API nhẹ và dashboard trong mạng nội bộ. Bản này CHƯA chạy Android VM/QEMU và chưa thay thế Cloud Phone.", 11, Color.rgb(187, 174, 207), false));
        addGap(notePanel, 9);
        notePanel.addView(makeText("Giữ máy cắm nguồn ở nơi thoáng. Quạt giúp tản nhiệt nhưng không tăng RAM/CPU hay bật được KVM.", 11, Color.rgb(187, 174, 207), false));

        body.addView(note);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void addGap(LinearLayout parent, int dpValue) {
        android.view.View gap = new android.view.View(this);
        parent.addView(gap, new LinearLayout.LayoutParams(1, dp(dpValue)));
    }

    private Button button(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(Color.WHITE);
        b.setBackground(shape(primary ? Color.rgb(145, 71, 240) : Color.rgb(52, 34, 71),
                primary ? 0 : Color.rgb(89, 59, 117), 11));
        return b;
    }

    private void updateStatus() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean running = p.getBoolean("server_running", false);
        String urls = p.getString("lan_urls", "");
        java.util.List<String> currentUrls = NodeServerService.getLanUrls();
        if (!currentUrls.isEmpty()) {
            StringBuilder latest = new StringBuilder();
            for (String url : currentUrls) {
                if (latest.length() > 0) latest.append("\\n");
                latest.append(url);
            }
            urls = latest.toString();
            p.edit().putString("lan_urls", urls).apply();
        } else {
            urls = "";
        }
        String code = p.getString("pair_pin", "------");
        state.setText(running ? "● ZAYVRIX NODE ĐANG CHẠY" : "○ Máy chủ đã dừng");
        state.setTextColor(running ? Color.rgb(93, 224, 169) : Color.rgb(239, 153, 163));
        address.setText(urls.isEmpty() ? "Chưa tìm thấy Wi-Fi/LAN. Kết nối mạng rồi thử lại." : urls);
        pin.setText("PIN ghép nối: " + code);
        boolean kvm = new java.io.File("/dev/kvm").canRead();
        note.setText("Cổng 8765 · Android " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT
                + " · KVM: " + (kvm ? "có thể truy cập" : "không khả dụng"));
    }

    private void copy(String value) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("Zayvrix Node", value));
            Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (refresher != null) handler.removeCallbacks(refresher);
        super.onDestroy();
    }
}
