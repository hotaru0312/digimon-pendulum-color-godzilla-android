package com.pengz.vpet;

import android.os.Build;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;

/**
 * Optional Watch Ultra <-> S25 Ultra LAN Save Sync Manager.
 * Uses UDP broadcast discovery (port 42771) + direct TCP JSON transfer (port 42772)
 * so full PetState saves (unlocks, G-Cells, monster stats, poop, evolution) transfer intact.
 */
public class PetSyncManager {

    public static final int DISCOVERY_PORT = 42771;
    public static final int TRANSFER_PORT = 42772;
    public static final int ALERT_PORT = 42773;
    private static final long TIMEOUT_MS = 30_000L;

    public interface SyncCallback {
        void onStatus(String message);
        void onSentSuccess(String peerName);
        void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs);
        void onAlreadyUpToDate(String peerName);
        void onError(String message);
    }

    public interface MasterStateProvider {
        String getSaveJson();
        String getSummary();
        long getSavedMs();
        void onPushReceived(String peerName, String saveJson);
    }

    private final String selfId = UUID.randomUUID().toString().substring(0, 8);
    private final String selfName = buildDeviceName();
    private volatile boolean active = false;
    private DatagramSocket udpSocket;
    private ServerSocket tcpServer;

    private volatile boolean responderRunning = false;
    private DatagramSocket responderUdp;
    private ServerSocket responderTcp;
    private volatile InetAddress lastMasterAddr = null;
    private volatile int lastMasterPort = TRANSFER_PORT;

    private static final Object GLOBAL_PORT_LOCK = new Object();
    private static volatile PetSyncManager activeResponderInstance = null;

    public static void stopAnyGlobalResponder() {
        synchronized (GLOBAL_PORT_LOCK) {
            if (activeResponderInstance != null) {
                activeResponderInstance.stopMasterResponderInternal();
                activeResponderInstance = null;
            }
        }
    }

    private static DatagramSocket openReusableUdp(int port) throws Exception {
        DatagramSocket s = new DatagramSocket(null);
        s.setReuseAddress(true);
        s.setBroadcast(true);
        s.bind(new java.net.InetSocketAddress(port));
        return s;
    }

    private static ServerSocket openReusableTcp(int port) throws Exception {
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new java.net.InetSocketAddress(port));
        return s;
    }

    private static String buildDeviceName() {
        String model = Build.MODEL != null ? Build.MODEL.trim() : "Android";
        return model.isEmpty() ? "Android" : model;
    }

    public static String getLocalIpv4() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress addr = ia.getAddress();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "未連接 Wi-Fi";
    }

    public void cancel() {
        active = false;
        closeQuietly();
    }

    private void closeQuietly() {
        try {
            if (udpSocket != null && !udpSocket.isClosed()) udpSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (tcpServer != null && !tcpServer.isClosed()) tcpServer.close();
        } catch (Exception ignored) {
        }
    }

    public void startSend(final String saveJson, final String summary, final long savedMs, final SyncCallback cb) {
        cancel();
        active = true;
        new Thread(() -> {
            try {
                stopAnyGlobalResponder();
                try { Thread.sleep(60L); } catch (InterruptedException ignored) {}
                tcpServer = openReusableTcp(TRANSFER_PORT);
                tcpServer.setSoTimeout(450);

                udpSocket = new DatagramSocket();
                udpSocket.setBroadcast(true);

                JSONObject beacon = new JSONObject();
                beacon.put("type", "PENGZ_SYNC_OFFER");
                beacon.put("id", selfId);
                beacon.put("name", selfName);
                beacon.put("summary", summary);
                beacon.put("savedMs", savedMs);
                beacon.put("port", TRANSFER_PORT);
                byte[] payload = beacon.toString().getBytes(StandardCharsets.UTF_8);

                if (cb != null) cb.onStatus("等待另一部裝置接收...\n(請喺另一部撳「接收」或「自動同步」)");

                long startMs = System.currentTimeMillis();
                long lastBcast = 0L;
                while (active && (System.currentTimeMillis() - startMs) < TIMEOUT_MS) {
                    long now = System.currentTimeMillis();
                    if (now - lastBcast >= 700L) {
                        broadcastBytes(udpSocket, payload);
                        lastBcast = now;
                    }
                    try {
                        Socket client = tcpServer.accept();
                        try {
                            client.setSoTimeout(5000);
                            BufferedReader in = new BufferedReader(
                                new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                            String req = in.readLine();
                            String peerName = "另一部裝置";
                            if (req != null && req.startsWith("PULL:")) {
                                peerName = req.substring(5).trim();
                            }
                            BufferedWriter out = new BufferedWriter(
                                new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                            out.write(saveJson);
                            out.write("\n");
                            out.flush();
                            active = false;
                            if (cb != null) cb.onSentSuccess(peerName);
                            return;
                        } finally {
                            try { client.close(); } catch (Exception ignored) {}
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
                if (active && cb != null) {
                    cb.onError("搵唔到接收裝置（超時 30 秒）。\n請確認手錶同手機連住同一個 Wi-Fi / 熱點。");
                }
            } catch (Exception e) {
                if (active && cb != null) {
                    cb.onError("傳送失敗：" + e.getMessage());
                }
            } finally {
                active = false;
                closeQuietly();
            }
        }).start();
    }

    public void startReceive(final SyncCallback cb) {
        cancel();
        active = true;
        new Thread(() -> {
            try {
                stopAnyGlobalResponder();
                try { Thread.sleep(60L); } catch (InterruptedException ignored) {}
                udpSocket = openReusableUdp(DISCOVERY_PORT);
                udpSocket.setSoTimeout(500);

                if (cb != null) cb.onStatus("搜尋傳送緊存檔嘅裝置...\n(請喺另一部撳「傳送」)");

                long startMs = System.currentTimeMillis();
                byte[] buf = new byte[2048];
                while (active && (System.currentTimeMillis() - startMs) < TIMEOUT_MS) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        udpSocket.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        if (!"PENGZ_SYNC_OFFER".equals(rx.optString("type"))) continue;
                        String peerId = rx.optString("id", "");
                        if (peerId.isEmpty() || selfId.equals(peerId)) continue;

                        String peerName = rx.optString("name", "另一部裝置");
                        String summary = rx.optString("summary", "");
                        long peerSavedMs = rx.optLong("savedMs", 0L);
                        int port = rx.optInt("port", TRANSFER_PORT);

                        if (cb != null) cb.onStatus("已搵到 " + peerName + "，下載存檔中...");

                        String json = pullSaveTcp(pkt.getAddress(), port);
                        if (json != null && !json.isEmpty()) {
                            active = false;
                            if (cb != null) cb.onSaveReceived(peerName, summary, json, peerSavedMs);
                            return;
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
                if (active && cb != null) {
                    cb.onError("搵唔到傳送裝置（超時 30 秒）。\n請確認手錶同手機連住同一個 Wi-Fi / 熱點。");
                }
            } catch (Exception e) {
                if (active && cb != null) {
                    cb.onError("接收失敗：" + e.getMessage());
                }
            } finally {
                active = false;
                closeQuietly();
            }
        }).start();
    }

    public void startAutoLatest(final String mySaveJson, final String mySummary, final long mySavedMs, final SyncCallback cb) {
        cancel();
        active = true;
        new Thread(() -> {
            try {
                stopAnyGlobalResponder();
                try { Thread.sleep(60L); } catch (InterruptedException ignored) {}
                tcpServer = openReusableTcp(TRANSFER_PORT);
                tcpServer.setSoTimeout(300);

                udpSocket = openReusableUdp(DISCOVERY_PORT);
                udpSocket.setSoTimeout(300);

                JSONObject beacon = new JSONObject();
                beacon.put("type", "PENGZ_SYNC_AUTO");
                beacon.put("id", selfId);
                beacon.put("name", selfName);
                beacon.put("summary", mySummary);
                beacon.put("savedMs", mySavedMs);
                beacon.put("port", TRANSFER_PORT);
                byte[] payload = beacon.toString().getBytes(StandardCharsets.UTF_8);

                if (cb != null) cb.onStatus("搜尋另一部裝置並比較最新存檔...\n(請喺另一部同樣撳「自動同步最新」)");

                long startMs = System.currentTimeMillis();
                long lastBcast = 0L;
                byte[] buf = new byte[2048];
                while (active && (System.currentTimeMillis() - startMs) < TIMEOUT_MS) {
                    long now = System.currentTimeMillis();
                    if (now - lastBcast >= 700L) {
                        broadcastBytes(udpSocket, payload);
                        lastBcast = now;
                    }

                    // 1) Serve TCP if peer decided ours is newer
                    try {
                        Socket client = tcpServer.accept();
                        try {
                            client.setSoTimeout(5000);
                            BufferedReader in = new BufferedReader(
                                new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                            String req = in.readLine();
                            String peerName = (req != null && req.startsWith("PULL:")) ? req.substring(5).trim() : "另一部裝置";
                            BufferedWriter out = new BufferedWriter(
                                new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                            out.write(mySaveJson);
                            out.write("\n");
                            out.flush();
                            active = false;
                            if (cb != null) cb.onSentSuccess(peerName);
                            return;
                        } finally {
                            try { client.close(); } catch (Exception ignored) {}
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }

                    // 2) Listen for peer beacon
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        udpSocket.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        String type = rx.optString("type");
                        if (!"PENGZ_SYNC_AUTO".equals(type) && !"PENGZ_SYNC_OFFER".equals(type)) continue;
                        String peerId = rx.optString("id", "");
                        if (peerId.isEmpty() || selfId.equals(peerId)) continue;

                        String peerName = rx.optString("name", "另一部裝置");
                        String summary = rx.optString("summary", "");
                        long peerSavedMs = rx.optLong("savedMs", 0L);
                        int port = rx.optInt("port", TRANSFER_PORT);

                        if ("PENGZ_SYNC_OFFER".equals(type) || peerSavedMs > mySavedMs + 1000L) {
                            if (cb != null) cb.onStatus("對方存檔較新，下載中...");
                            String json = pullSaveTcp(pkt.getAddress(), port);
                            if (json != null && !json.isEmpty()) {
                                active = false;
                                if (cb != null) cb.onSaveReceived(peerName, summary, json, peerSavedMs);
                                return;
                            }
                        } else if (Math.abs(peerSavedMs - mySavedMs) <= 1000L) {
                            active = false;
                            if (cb != null) cb.onAlreadyUpToDate(peerName);
                            return;
                        }
                        // If ours is newer, keep looping briefly so peer can PULL from our tcpServer
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
                if (active && cb != null) {
                    cb.onError("搵唔到另一部裝置（超時 30 秒）。\n請確認手錶同手機連住同一個 Wi-Fi / 熱點。");
                }
            } catch (Exception e) {
                if (active && cb != null) {
                    cb.onError("同步失敗：" + e.getMessage());
                }
            } finally {
                active = false;
                closeQuietly();
            }
        }).start();
    }

    private String pullSaveTcp(InetAddress addr, int port) {
        try (Socket sock = new Socket(addr, port)) {
            sock.setSoTimeout(5000);
            BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
            out.write("PULL:" + selfName + "\n");
            out.flush();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            return line;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void broadcastBytes(DatagramSocket sock, byte[] data) {
        try {
            sock.send(new DatagramPacket(data, data.length, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT));
        } catch (Exception ignored) {
        }
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress bcast = ia.getBroadcast();
                    if (bcast != null) {
                        try {
                            sock.send(new DatagramPacket(data, data.length, bcast, DISCOVERY_PORT));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Runs on Phone Master: answers watch "PENGZ_MASTER_PING" discovery beacons
     * and serves the latest live PetState JSON over TCP without manual user clicks.
     */
    public void startMasterResponder(final MasterStateProvider provider) {
        if (provider == null) return;
        synchronized (GLOBAL_PORT_LOCK) {
            if (activeResponderInstance == this && responderRunning) return;
            stopAnyGlobalResponder();
            activeResponderInstance = this;
            responderRunning = true;
        }

        new Thread(() -> {
            try {
                try { Thread.sleep(60L); } catch (InterruptedException ignored) {}
                if (!responderRunning) return;
                responderUdp = openReusableUdp(DISCOVERY_PORT);
                responderUdp.setSoTimeout(600);
                byte[] buf = new byte[1024];
                while (responderRunning) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        responderUdp.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        if (!"PENGZ_MASTER_PING".equals(rx.optString("type"))) continue;
                        if (selfId.equals(rx.optString("id"))) continue;

                        JSONObject reply = new JSONObject();
                        reply.put("type", "PENGZ_MASTER_HERE");
                        reply.put("id", selfId);
                        reply.put("name", selfName);
                        reply.put("summary", provider.getSummary());
                        reply.put("savedMs", provider.getSavedMs());
                        reply.put("port", TRANSFER_PORT);
                        byte[] data = reply.toString().getBytes(StandardCharsets.UTF_8);
                        responderUdp.send(new DatagramPacket(data, data.length, pkt.getAddress(), pkt.getPort()));
                    } catch (java.net.SocketTimeoutException ignored) {
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { if (responderUdp != null && !responderUdp.isClosed()) responderUdp.close(); } catch (Exception ignored) {}
            }
        }).start();

        new Thread(() -> {
            try {
                try { Thread.sleep(60L); } catch (InterruptedException ignored) {}
                if (!responderRunning) return;
                responderTcp = openReusableTcp(TRANSFER_PORT);
                responderTcp.setSoTimeout(600);
                while (responderRunning) {
                    try {
                        Socket client = responderTcp.accept();
                        try {
                            client.setSoTimeout(5000);
                            BufferedReader in = new BufferedReader(
                                new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                            String req = in.readLine();
                            if (req != null && req.startsWith("PULL:")) {
                                String json = provider.getSaveJson();
                                if (json != null && !json.isEmpty()) {
                                    BufferedWriter out = new BufferedWriter(
                                        new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                                    out.write(json);
                                    out.write("\n");
                                    out.flush();
                                }
                            } else if (req != null && req.startsWith("PUSH:")) {
                                String peerName = req.substring(5).trim();
                                if (peerName.isEmpty()) peerName = "Watch";
                                String json = in.readLine();
                                if (json != null && !json.isEmpty()) {
                                    provider.onPushReceived(peerName, json);
                                    BufferedWriter out = new BufferedWriter(
                                        new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                                    out.write("OK\n");
                                    out.flush();
                                }
                            }
                        } finally {
                            try { client.close(); } catch (Exception ignored) {}
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { if (responderTcp != null && !responderTcp.isClosed()) responderTcp.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private void stopMasterResponderInternal() {
        responderRunning = false;
        try { if (responderUdp != null && !responderUdp.isClosed()) responderUdp.close(); } catch (Exception ignored) {}
        try { if (responderTcp != null && !responderTcp.isClosed()) responderTcp.close(); } catch (Exception ignored) {}
    }

    public void stopMasterResponder() {
        synchronized (GLOBAL_PORT_LOCK) {
            stopMasterResponderInternal();
            if (activeResponderInstance == this) {
                activeResponderInstance = null;
            }
        }
    }

    /**
     * Runs on Watch-Follow devices: pings the LAN for the Phone Master and silently pulls its latest save.
     */
    public void pullFromMasterOnce(final long timeoutMs, final SyncCallback cb) {
        new Thread(() -> {
            DatagramSocket sock = null;
            try {
                sock = new DatagramSocket();
                sock.setBroadcast(true);
                sock.setSoTimeout(400);

                JSONObject ping = new JSONObject();
                ping.put("type", "PENGZ_MASTER_PING");
                ping.put("id", selfId);
                ping.put("name", selfName);
                byte[] payload = ping.toString().getBytes(StandardCharsets.UTF_8);

                long start = System.currentTimeMillis();
                long lastSend = 0L;
                byte[] buf = new byte[2048];
                while ((System.currentTimeMillis() - start) < timeoutMs) {
                    long now = System.currentTimeMillis();
                    if (now - lastSend >= 800L) {
                        broadcastBytes(sock, payload);
                        lastSend = now;
                    }
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        sock.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        if (!"PENGZ_MASTER_HERE".equals(rx.optString("type"))) continue;
                        if (selfId.equals(rx.optString("id"))) continue;

                        String peerName = rx.optString("name", "Phone Master");
                        String summary = rx.optString("summary", "");
                        long peerSavedMs = rx.optLong("savedMs", 0L);
                        int port = rx.optInt("port", TRANSFER_PORT);

                        lastMasterAddr = pkt.getAddress();
                        lastMasterPort = port;

                        String json = pullSaveTcp(pkt.getAddress(), port);
                        if (json != null && !json.isEmpty()) {
                            if (cb != null) cb.onSaveReceived(peerName, summary, json, peerSavedMs);
                            return;
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
                if (cb != null) cb.onError("暫時搵唔到手機主體");
            } catch (Exception e) {
                if (cb != null) cb.onError("同步失敗：" + e.getMessage());
            } finally {
                try { if (sock != null && !sock.isClosed()) sock.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    /**
     * Runs on Watch-Follow devices after feeding, training, cleaning poop, etc.:
     * pushes the updated PetState JSON straight back to the Phone Master so both raise the same pet!
     */
    public void pushToMasterOnce(final String saveJson, final long timeoutMs, final SyncCallback cb) {
        if (saveJson == null || saveJson.isEmpty()) return;
        new Thread(() -> {
            // Fast path: try cached master IP first for near-instant (<50ms) sync!
            InetAddress cached = lastMasterAddr;
            if (cached != null && sendPushTcp(cached, lastMasterPort, saveJson)) {
                if (cb != null) cb.onSentSuccess("手機主體");
                return;
            }
            // Discovery fallback: locate Phone Master via UDP broadcast
            DatagramSocket sock = null;
            try {
                sock = new DatagramSocket();
                sock.setBroadcast(true);
                sock.setSoTimeout(400);

                JSONObject ping = new JSONObject();
                ping.put("type", "PENGZ_MASTER_PING");
                ping.put("id", selfId);
                ping.put("name", selfName);
                byte[] payload = ping.toString().getBytes(StandardCharsets.UTF_8);

                long start = System.currentTimeMillis();
                long lastSend = 0L;
                byte[] buf = new byte[2048];
                while ((System.currentTimeMillis() - start) < timeoutMs) {
                    long now = System.currentTimeMillis();
                    if (now - lastSend >= 800L) {
                        broadcastBytes(sock, payload);
                        lastSend = now;
                    }
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        sock.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        if (!"PENGZ_MASTER_HERE".equals(rx.optString("type"))) continue;
                        if (selfId.equals(rx.optString("id"))) continue;

                        String peerName = rx.optString("name", "手機主體");
                        int port = rx.optInt("port", TRANSFER_PORT);
                        lastMasterAddr = pkt.getAddress();
                        lastMasterPort = port;

                        if (sendPushTcp(pkt.getAddress(), port, saveJson)) {
                            if (cb != null) cb.onSentSuccess(peerName);
                            return;
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
                if (cb != null) cb.onError("暫時搵唔到手機主體，已先儲存喺手錶，下次連線自動補傳");
            } catch (Exception e) {
                if (cb != null) cb.onError("推送失敗：" + e.getMessage());
            } finally {
                try { if (sock != null && !sock.isClosed()) sock.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private boolean sendPushTcp(InetAddress addr, int port, String saveJson) {
        try (Socket sock = new Socket()) {
            sock.connect(new java.net.InetSocketAddress(addr, port), 1500);
            sock.setSoTimeout(4000);
            BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
            out.write("PUSH:" + selfName + "\n");
            out.write(saveJson);
            out.write("\n");
            out.flush();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String ack = in.readLine();
            return ack != null && ack.startsWith("OK");
        } catch (Exception ignored) {
            return false;
        }
    }

    private volatile boolean alertListenerRunning = false;
    private DatagramSocket alertListenerSocket;

    public static void broadcastCareAlert(final int notifId, final String title, final String body, final String spriteAsset) {
        new Thread(() -> {
            DatagramSocket sock = null;
            try {
                sock = new DatagramSocket();
                sock.setBroadcast(true);
                JSONObject o = new JSONObject();
                o.put("type", "PENGZ_CARE_ALERT");
                o.put("id", notifId);
                o.put("title", title);
                o.put("body", body);
                o.put("sprite", spriteAsset != null ? spriteAsset : "monsters/godzilla_1954_0.png");
                byte[] data = o.toString().getBytes(StandardCharsets.UTF_8);

                try {
                    sock.send(new DatagramPacket(data, data.length, InetAddress.getByName("255.255.255.255"), ALERT_PORT));
                } catch (Exception ignored) {}
                for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!nif.isUp() || nif.isLoopback()) continue;
                    for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                        InetAddress bcast = ia.getBroadcast();
                        if (bcast != null) {
                            try {
                                sock.send(new DatagramPacket(data, data.length, bcast, ALERT_PORT));
                            } catch (Exception ignored) {}
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { if (sock != null && !sock.isClosed()) sock.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    public synchronized void startWatchAlertListener(final android.content.Context ctx) {
        if (alertListenerRunning || ctx == null) return;
        alertListenerRunning = true;
        new Thread(() -> {
            try {
                alertListenerSocket = openReusableUdp(ALERT_PORT);
                alertListenerSocket.setSoTimeout(800);
                byte[] buf = new byte[2048];
                while (alertListenerRunning) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        alertListenerSocket.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        if (!"PENGZ_CARE_ALERT".equals(rx.optString("type"))) continue;
                        int id = rx.optInt("id", VPetNotificationHelper.NOTIF_ID_HUNGER);
                        String title = rx.optString("title", "數碼暴龍呼喚");
                        String body = rx.optString("body", "");
                        String sprite = rx.optString("sprite", "monsters/godzilla_1954_0.png");
                        VPetNotificationHelper.postRemoteAlert(ctx, id, title, body, sprite, true);
                    } catch (java.net.SocketTimeoutException ignored) {
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {
            } finally {
                try { if (alertListenerSocket != null && !alertListenerSocket.isClosed()) alertListenerSocket.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    public synchronized void stopWatchAlertListener() {
        alertListenerRunning = false;
        try { if (alertListenerSocket != null && !alertListenerSocket.isClosed()) alertListenerSocket.close(); } catch (Exception ignored) {}
    }
}
