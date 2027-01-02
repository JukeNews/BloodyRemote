package com.pcremote.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PcApi {
    public static final String PREFS = "pc_remote_prefs";
    public static final String KEY_HOST_IP = "host_ip";
    public static final String KEY_PORT = "host_port";
    public static final String KEY_NAME = "host_name";
    public static final String KEY_TOKEN = "auth_token";
    public static final String KEY_MAC = "wol_mac";
    public static final String KEY_VOL_HW = "hw_volume_keys";
    public static final String DEFAULT_IP = "";
    public static final int DEFAULT_PORT = 9520;
    public static final int DISCOVERY_PORT = 9521;
    public static final int UDP_INPUT_PORT = 9522;

    private static final ExecutorService UDP_EXEC = Executors.newSingleThreadExecutor();
    private static final ExecutorService HTTP_EXEC = Executors.newCachedThreadPool();
    private static DatagramSocket sharedUdpSocket;

    public static final class DiscoveredPc {
        public final String name;
        public final String ip;
        public final int port;
        public DiscoveredPc(String name, String ip, int port) {
            this.name = name; this.ip = ip; this.port = port;
        }
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getIp(Context ctx) { return prefs(ctx).getString(KEY_HOST_IP, DEFAULT_IP); }
    public static int getPort(Context ctx) { return prefs(ctx).getInt(KEY_PORT, DEFAULT_PORT); }
    public static String getPcName(Context ctx) { return prefs(ctx).getString(KEY_NAME, "Bloody Remote"); }
    private static final String CERT = "tls_pin";
    private static String binding(String ip, int port, String pin) {
        return ip + ":" + port + "/" + pin;
    }

    public static synchronized String getToken(Context ctx) {
        String data = prefs(ctx).getString(KEY_TOKEN, "");
        if (data.isEmpty()) return "";
        String pin = prefs(ctx).getString(CERT, "");
        String host = binding(getIp(ctx), getPort(ctx), pin);
        try {
            if (data.startsWith("v1.")) return PairingStore.read(data, host);
            // Only legacy pairings had unencrypted token storage.
            if (pin.isEmpty() && data.matches("[a-f0-9]{64}")) {
                prefs(ctx).edit().putString(KEY_TOKEN, PairingStore.seal(data, host)).apply();
                return data;
            }
        } catch (Exception unavailable) { /* Re-pair if the keystore was reset. */ }
        return "";
    }
    public static String getMac(Context ctx) { return prefs(ctx).getString(KEY_MAC, ""); }
    public static boolean isHwVolumeEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_VOL_HW, true); }

    // Snapshot the destination and token together, before queuing network I/O.
    static final class Host {
        final String ip, token, pin;
        final int port;

        private Host(Context ctx) {
            ip = getIp(ctx);
            port = getPort(ctx);
            token = getToken(ctx);
            pin = prefs(ctx).getString(CERT, "");
        }

        Host(Host base, String fingerprint) {
            ip = base.ip;
            port = base.port;
            token = "";
            pin = fingerprint;
        }

        boolean isCurrent(Context ctx) {
            synchronized (PcApi.class) {
                return ip.equals(getIp(ctx)) && port == getPort(ctx);
            }
        }

        HttpURLConnection open(String path) throws Exception {
            if (ip.isEmpty()) throw new java.io.IOException("Select a PC first");
            URL url = pin.isEmpty() ? new URL("http", ip, port, path)
                : new URL("https", ip, SecureLink.PORT, path);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
            if (!pin.isEmpty()) SecureLink.configure((javax.net.ssl.HttpsURLConnection) conn, ip, pin);
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(4000);
            if (!token.isEmpty() && !path.equals("/api/health") && !path.equals("/api/pair")) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            return conn;
        }
    }

    static synchronized Host currentHost(Context ctx) { return new Host(ctx); }

    public static synchronized void saveHost(Context ctx, String ip, int port, String name) {
        SharedPreferences.Editor editor = prefs(ctx).edit();
        if (!ip.equals(getIp(ctx)) || port != getPort(ctx)) editor.remove(KEY_TOKEN).remove(CERT);
        editor
            .putString(KEY_HOST_IP, ip)
            .putInt(KEY_PORT, port)
            .putString(KEY_NAME, name != null && !name.isEmpty() ? name : ip)
            .apply();
    }

    static synchronized boolean setToken(Context ctx, Host host, String tok) {
        if (!host.isCurrent(ctx)) return false;
        SharedPreferences.Editor edit = prefs(ctx).edit();
        if (tok.isEmpty()) edit.remove(KEY_TOKEN).apply();
        else try {
            String sealed = PairingStore.seal(tok, binding(host.ip, host.port, host.pin));
            edit.putString(KEY_TOKEN, sealed).putString(CERT, host.pin).apply();
        } catch (Exception unavailable) { return false; }
        return true;
    }

    public static void setMac(Context ctx, String mac) {
        prefs(ctx).edit().putString(KEY_MAC, mac != null ? mac.trim() : "").apply();
    }

    public static void setHwVolumeEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_VOL_HW, enabled).apply();
    }

    // Sub-millisecond authenticated UDP input fast-path (port 9522)
    public static void sendUdpInput(Context ctx, char kind, int a, int b) {
        Host host = currentHost(ctx);
        final String ip = host.ip;
        final String tok = host.token;
        if (ip.isEmpty() || tok.isEmpty()) return;
        if (tok.length() != 64) {
            if (kind == 'M') postAsync(ctx, "/api/input/mouse/move", "{\"dx\":" + a + ",\"dy\":" + b + "}");
            else if (kind == 'S') postAsync(ctx, "/api/input/mouse/scroll", "{\"dx\":" + a + ",\"dy\":" + b + "}");
            return;
        }

        UDP_EXEC.execute(() -> {
            try {
                if (sharedUdpSocket == null || sharedUdpSocket.isClosed()) {
                    sharedUdpSocket = new DatagramSocket();
                }
                byte[] data = host.pin.isEmpty()
                    ? (kind + ":" + tok + ":" + a + ":" + b).getBytes(StandardCharsets.UTF_8)
                    : SecureLink.packet(tok, kind, a, b, System.currentTimeMillis() * 1000000L);
                DatagramPacket pkt = new DatagramPacket(data, data.length, InetAddress.getByName(ip), UDP_INPUT_PORT);
                sharedUdpSocket.send(pkt);
            } catch (Exception ignored) {}
        });
    }

    // UDP Broadcast LAN Discovery (port 9521)
    public static List<DiscoveredPc> discoverLan(int timeoutMs) {
        List<DiscoveredPc> found = new ArrayList<>();
        try (DatagramSocket sock = new DatagramSocket()) {
            sock.setBroadcast(true);
            sock.setSoTimeout(timeoutMs);
            byte[] req = "PCREMOTE_DISCOVER".getBytes(StandardCharsets.UTF_8);
            sock.send(new DatagramPacket(req, req.length, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT));
            long deadline = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < deadline) {
                DatagramPacket resp = new DatagramPacket(buf, buf.length);
                try {
                    sock.receive(resp);
                    String txt = new String(resp.getData(), 0, resp.getLength(), StandardCharsets.UTF_8);
                    JSONObject j = new JSONObject(txt);
                    if ("pc-remote".equals(j.optString("service"))) {
                        String ip = resp.getAddress().getHostAddress();
                        String name = j.optString("name", ip);
                        int port = j.optInt("port", DEFAULT_PORT);
                        if (port < 1 || port > 65535) continue;
                        boolean exists = false;
                        for (DiscoveredPc p : found) {
                            if (p.ip.equals(ip) && p.port == port) { exists = true; break; }
                        }
                        if (!exists) found.add(new DiscoveredPc(name, ip, port));
                    }
                } catch (org.json.JSONException invalidPacket) {
                    continue;
                } catch (Exception timeout) {
                    break;
                }
            }
        } catch (Exception ignored) {}
        return found;
    }

    // Wake-on-LAN UDP magic packet (port 9)
    public static boolean sendWakeOnLan(String macStr) {
        try {
            String clean = macStr.replace(":", "").replace("-", "").trim();
            if (clean.length() != 12) return false;
            byte[] mac = new byte[6];
            for (int i = 0; i < 6; i++) {
                mac[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
            }
            byte[] magic = new byte[102];
            for (int i = 0; i < 6; i++) magic[i] = (byte) 0xFF;
            for (int i = 6; i < 102; i += 6) System.arraycopy(mac, 0, magic, i, 6);
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setBroadcast(true);
                sock.send(new DatagramPacket(magic, magic.length, InetAddress.getByName("255.255.255.255"), 9));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void postAsync(Context ctx, String path, String jsonBody) {
        Host host = currentHost(ctx);
        if (host.token.isEmpty()) return;
        HTTP_EXEC.execute(() -> {
            try { requestJson(host, "POST", path, jsonBody); } catch (Exception ignored) {}
        });
    }

    public static void runActionAsync(Context ctx, String action) {
        try {
            JSONObject j = new JSONObject();
            j.put("remote_id", "android");
            j.put("action", action);
            postAsync(ctx, "/api/remotes/run", j.toString());
        } catch (Exception ignored) {}
    }

    public static void sendTextAsync(Context ctx, String text) {
        try {
            JSONObject j = new JSONObject();
            j.put("text", text);
            postAsync(ctx, "/api/input/text", j.toString());
        } catch (Exception ignored) {}
    }

    public static JSONObject requestJson(Context ctx, String method, String path, String body) throws Exception {
        return requestJson(currentHost(ctx), method, path, body);
    }

    static JSONObject requestJson(Host host, String method, String path, String body) throws Exception {
        HttpURLConnection conn = host.open(path);
        try {
            conn.setRequestMethod(method);
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                byte[] out = body.getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) { os.write(out); }
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String resp;
            try (InputStream stream = is) { resp = readAll(stream); }
            JSONObject obj = resp.isEmpty() ? new JSONObject() : new JSONObject(resp);
            obj.put("_http_status", code);
            return obj;
        } catch (Exception failure) {
            conn.disconnect();
            throw failure;
        }
    }

    public static Bitmap fetchScreenFrame(Context ctx) throws Exception {
        return fetchScreenFrame(ctx, 960, 65);
    }

    public static Bitmap fetchScreenFrame(Context ctx, int maxW, int quality) throws Exception {
        Host host = currentHost(ctx);
        if (host.token.isEmpty()) return null;
        HttpURLConnection conn = host.open("/api/screen/frame?w=" + maxW + "&q=" + quality);
        conn.setReadTimeout(4500);
        try {
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            try (InputStream stream = conn.getInputStream()) {
                return BitmapFactory.decodeStream(stream);
            }
        } catch (Exception failure) {
            conn.disconnect();
            throw failure;
        }
    }

    public static JSONObject fetchScreenMeta(Context ctx) throws Exception {
        return requestJson(ctx, "GET", "/api/screen/meta", null);
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }
}
