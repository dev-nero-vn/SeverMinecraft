package com.tideus.vmbox;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.StatFs;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NodeServerService extends Service {
    public static final String TAG = "ZayvrixNode";
    public static final int PORT = 8765;
    private static final String PREFS = "zayvrix_node";
    private static final String CHANNEL = "zayvrix_node_server";
    private static final int NOTIFICATION_ID = 8765;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Integer> pairAttempts = new ConcurrentHashMap<>();
    private final ExecutorService clients = Executors.newFixedThreadPool(4);
    private volatile boolean running = false;
    private volatile ServerSocket serverSocket;
    private Thread acceptThread;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private String pairingPin = "";

    public static void start(Context context) {
        Intent intent = new Intent(context, NodeServerService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        acquireKeepAliveLocks();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        pairingPin = sixDigits();
        startForeground(NOTIFICATION_ID, buildNotification());
        getPreferences().edit()
                .putBoolean("server_running", true)
                .putString("pair_pin", pairingPin)
                .putString("lan_urls", join(getLanUrls()))
                .apply();
        Log.i(TAG, "Zayvrix Node starting on port " + PORT);
        Log.i(TAG, "PAIR PIN: " + pairingPin);
        for (String url : getLanUrls()) Log.i(TAG, "LAN URL: " + url);
        if (!running) startListener();
        return START_STICKY;
    }

    private SharedPreferences getPreferences() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, "Zayvrix Node Server", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Thông báo khi máy Vivo đang chạy máy chủ Zayvrix");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getActivity(this, 1, open, pendingFlags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        String firstUrl = getLanUrls().isEmpty() ? "Chờ kết nối mạng" : getLanUrls().get(0);
        return builder.setSmallIcon(R.drawable.ic_node_notification)
                .setContentTitle("Zayvrix Node đang chạy")
                .setContentText(firstUrl + " · PIN " + pairingPin)
                .setContentIntent(pending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void updateNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private void acquireKeepAliveLocks() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Zayvrix:NodeServer");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not acquire CPU wake lock", e);
        }
        try {
            WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wifi != null) {
                wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Zayvrix:NodeWifi");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not acquire Wi-Fi lock", e);
        }
    }

    private synchronized void startListener() {
        if (running) return;
        try {
            ServerSocket listener = new ServerSocket();
            listener.setReuseAddress(true);
            listener.bind(new InetSocketAddress(PORT));
            serverSocket = listener;
            running = true;
            getPreferences().edit().putBoolean("server_running", true).apply();
            acceptThread = new Thread(() -> {
                while (running) {
                    try {
                        Socket client = serverSocket.accept();
                        client.setSoTimeout(8000);
                        clients.execute(() -> handleClient(client));
                    } catch (IOException e) {
                        if (running) Log.w(TAG, "Accept failed", e);
                    }
                }
            }, "Zayvrix-HTTP");
            acceptThread.start();
            updateNotification();
            Log.i(TAG, "HTTP server ready at port " + PORT);
        } catch (IOException e) {
            running = false;
            getPreferences().edit().putBoolean("server_running", false).apply();
            Log.e(TAG, "Cannot bind port " + PORT, e);
        }
    }

    private void handleClient(Socket socket) {
        try (Socket client = socket;
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     client.getInputStream(), StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null || line.trim().isEmpty()) return;
            String[] request = line.split(" ");
            if (request.length < 2) {
                send(client, 400, "Bad Request", "text/plain; charset=utf-8");
                return;
            }
            String method = request[0].toUpperCase();
            URI uri = URI.create(request[1]);
            String path = uri.getPath() == null ? "/" : uri.getPath();
            Map<String, String> headers = new ConcurrentHashMap<>();
            int contentLength = 0;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String key = line.substring(0, colon).trim().toLowerCase();
                    String value = line.substring(colon + 1).trim();
                    headers.put(key, value);
                    if ("content-length".equals(key)) {
                        try { contentLength = Math.min(65536, Integer.parseInt(value)); }
                        catch (NumberFormatException ignored) { contentLength = 0; }
                    }
                }
            }
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < contentLength; i++) {
                int ch = reader.read();
                if (ch < 0) break;
                body.append((char) ch);
            }
            route(client, method, path, headers, body.toString());
        } catch (Exception e) {
            Log.w(TAG, "Client request failed", e);
        }
    }

    private void route(Socket client, String method, String path,
                       Map<String, String> headers, String body) throws Exception {
        if ("GET".equals(method) && "/".equals(path)) {
            send(client, 200, dashboardHtml(), "text/html; charset=utf-8");
            return;
        }
        if ("GET".equals(method) && "/api/v1/health".equals(path)) {
            JSONObject json = new JSONObject();
            json.put("status", running ? "ok" : "stopped");
            json.put("service", "Zayvrix Node");
            json.put("android", Build.VERSION.RELEASE);
            json.put("sdk", Build.VERSION.SDK_INT);
            json.put("port", PORT);
            json.put("addresses", new JSONArray(getLanUrls()));
            sendJson(client, 200, json);
            return;
        }
        if ("POST".equals(method) && "/api/v1/pair".equals(path)) {
            JSONObject request = new JSONObject(body);
            String pin = request.optString("pin", "");
            String peer = client.getInetAddress() == null ? "unknown" : client.getInetAddress().getHostAddress();
            int attempts = pairAttempts.getOrDefault(peer, 0);
            if (attempts >= 5) {
                sendError(client, 429, "Thử ghép nối quá nhiều lần. Khởi động lại Node để tạo mã mới.");
                return;
            }
            if (!constantTimeEquals(pin, pairingPin)) {
                pairAttempts.put(peer, attempts + 1);
                sendError(client, 401, "Mã ghép nối không đúng.");
                return;
            }
            pairAttempts.remove(peer);
            JSONObject response = new JSONObject();
            response.put("token", getOrCreateToken());
            sendJson(client, 200, response);
            Log.i(TAG, "A local client paired from " + peer);
            return;
        }
        if (!authorized(headers)) {
            sendError(client, 401, "Thiếu hoặc sai access token. Ghép nối bằng PIN trước.");
            return;
        }
        if ("GET".equals(method) && "/api/v1/status".equals(path)) {
            sendJson(client, 200, deviceStatus());
            return;
        }
        if ("GET".equals(method) && "/api/v1/metrics".equals(path)) {
            sendJson(client, 200, deviceMetrics());
            return;
        }
        if ("POST".equals(method) && "/api/v1/server/stop".equals(path)) {
            sendJson(client, 200, new JSONObject().put("status", "stopping"));
            new Thread(() -> {
                try { Thread.sleep(250); } catch (InterruptedException ignored) { }
                stopSelf();
            }, "Zayvrix-Stop").start();
            return;
        }
        sendError(client, 404, "Không tìm thấy API.");
    }

    private JSONObject deviceStatus() throws Exception {
        JSONObject json = new JSONObject();
        json.put("name", Build.MODEL);
        json.put("manufacturer", Build.MANUFACTURER);
        json.put("android", Build.VERSION.RELEASE);
        json.put("sdk", Build.VERSION.SDK_INT);
        json.put("abis", new JSONArray(Build.SUPPORTED_ABIS));
        json.put("kvm_available", new File("/dev/kvm").exists());
        json.put("server", running ? "running" : "stopped");
        json.put("port", PORT);
        json.put("addresses", new JSONArray(getLanUrls()));
        json.put("vm_runtime", "not_installed");
        json.put("note", "Thiết bị đang làm Node/API host; chưa có QEMU Android VM runtime.");
        return json;
    }

    private JSONObject deviceMetrics() throws Exception {
        JSONObject json = new JSONObject();
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mem);
            json.put("ram_total_mb", mem.totalMem / 1048576L);
            json.put("ram_available_mb", mem.availMem / 1048576L);
            json.put("ram_used_mb", Math.max(0, mem.totalMem - mem.availMem) / 1048576L);
        }
        StatFs storage = new StatFs(getFilesDir().getAbsolutePath());
        long blockSize = storage.getBlockSizeLong();
        json.put("storage_total_mb", storage.getBlockCountLong() * blockSize / 1048576L);
        json.put("storage_free_mb", storage.getAvailableBlocksLong() * blockSize / 1048576L);
        Intent battery = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            json.put("battery_percent", level >= 0 && scale > 0 ? (level * 100 / scale) : JSONObject.NULL);
            json.put("battery_temp_c", temp >= 0 ? temp / 10.0 : JSONObject.NULL);
            json.put("charging", battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    == BatteryManager.BATTERY_STATUS_CHARGING);
        }
        json.put("addresses", new JSONArray(getLanUrls()));
        json.put("uptime_seconds", android.os.SystemClock.elapsedRealtime() / 1000L);
        json.put("kvm_available", new File("/dev/kvm").exists());
        return json;
    }

    private boolean authorized(Map<String, String> headers) {
        String supplied = headers.get("authorization");
        if (supplied == null || !supplied.startsWith("Bearer ")) return false;
        return constantTimeEquals(supplied.substring(7).trim(), getOrCreateToken());
    }

    private String getOrCreateToken() {
        SharedPreferences prefs = getPreferences();
        String token = prefs.getString("api_token", "");
        if (token.length() >= 40) return token;
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        StringBuilder value = new StringBuilder();
        for (byte b : bytes) value.append(String.format("%02x", b));
        token = value.toString();
        prefs.edit().putString("api_token", token).apply();
        return token;
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) result |= a.charAt(i) ^ b.charAt(i);
        return result == 0;
    }

    private String sixDigits() {
        return String.format(java.util.Locale.US, "%06d", random.nextInt(1000000));
    }

    private void sendJson(Socket client, int code, JSONObject json) throws IOException {
        send(client, code, json.toString(), "application/json; charset=utf-8");
    }

    private void sendError(Socket client, int code, String message) throws Exception {
        sendJson(client, code, new JSONObject().put("error", message).put("detail", message));
    }

    private void send(Socket client, int code, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String reason = code == 200 ? "OK" : code == 400 ? "Bad Request"
                : code == 401 ? "Unauthorized" : code == 404 ? "Not Found"
                : code == 429 ? "Too Many Requests" : "Error";
        OutputStream out = client.getOutputStream();
        String header = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        out.write(bytes);
        out.flush();
    }

    private String dashboardHtml() {
        return "<!doctype html><html lang='vi'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<meta name='theme-color' content='#090714'><title>Zayvrix Node</title>"
                + "<style>body{margin:0;background:#090714;color:#f5efff;font:15px system-ui;padding:20px}"
                + ".card{max-width:560px;margin:20px auto;padding:20px;border:1px solid #493064;border-radius:18px;background:#1a1230}"
                + "input,button{font:inherit;padding:12px;border-radius:10px;border:1px solid #604481;background:#100d20;color:white;width:100%;box-sizing:border-box;margin:6px 0}"
                + "button{background:#9148eb;font-weight:bold}small{color:#b9a8d2}pre{white-space:pre-wrap;color:#c6e6ff}</style>"
                + "<div class='card'><h2>☁ Zayvrix Node</h2><p><small>Vivo Android Node · Local network</small></p>"
                + "<div id='login'><p>Nhập PIN ghép nối từ thông báo hoặc ADB logcat trên máy chủ.</p>"
                + "<input id='pin' inputmode='numeric' maxlength='6' placeholder='Mã PIN 6 số'><button onclick='pair()'>Ghép nối</button></div>"
                + "<div id='info' hidden><p id='state'>Đã kết nối</p><pre id='data'>Đang tải…</pre>"
                + "<button onclick='load()'>Làm mới thông số</button><button onclick='stopNode()'>Dừng Node Server</button></div></div>"
                + "<script>let token=localStorage.getItem('zayvrix_node_token')||'';"
                + "async function pair(){let r=await fetch('/api/v1/pair',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({pin:document.getElementById('pin').value})});let j=await r.json();if(!r.ok){alert(j.detail||'PIN sai');return}token=j.token;localStorage.setItem('zayvrix_node_token',token);load()}"
                + "async function load(){let r=await fetch('/api/v1/status',{headers:{Authorization:'Bearer '+token}});if(!r.ok){token='';localStorage.removeItem('zayvrix_node_token');document.getElementById('login').hidden=false;document.getElementById('info').hidden=true;return}"
                + "let d=await r.json();let m=await fetch('/api/v1/metrics',{headers:{Authorization:'Bearer '+token}}).then(x=>x.json());document.getElementById('login').hidden=true;document.getElementById('info').hidden=false;document.getElementById('state').textContent='● Node đang hoạt động · '+(d.addresses||[]).join(', ');document.getElementById('data').textContent=JSON.stringify({device:d,metrics:m},null,2)}"
                + "async function stopNode(){if(!confirm('Dừng Zayvrix Node?'))return;await fetch('/api/v1/server/stop',{method:'POST',headers:{Authorization:'Bearer '+token}});document.getElementById('state').textContent='Đã gửi lệnh dừng'}"
                + "if(token)load();</script></html>";
    }

    public static java.util.List<String> getLanUrls() {
        java.util.List<String> urls = new java.util.ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return urls;
            for (NetworkInterface network : Collections.list(interfaces)) {
                try {
                    if (!network.isUp() || network.isLoopback()) continue;
                    for (InetAddress address : Collections.list(network.getInetAddresses())) {
                        if (address instanceof Inet4Address && !address.isLoopbackAddress()
                                && (address.isSiteLocalAddress() || address.isLinkLocalAddress())) {
                            String url = "http://" + address.getHostAddress() + ":" + PORT;
                            if (!urls.contains(url)) urls.add(url);
                        }
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not enumerate network interfaces", e);
        }
        return urls;
    }

    private String join(java.util.List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append("\n");
            out.append(value);
        }
        return out.toString();
    }

    @Override
    public void onDestroy() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) { }
        clients.shutdownNow();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        getPreferences().edit().putBoolean("server_running", false).apply();
        Log.i(TAG, "Zayvrix Node stopped");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
