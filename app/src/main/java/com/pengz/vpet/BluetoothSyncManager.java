package com.pengz.vpet;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

/**
 * Pure Classic Bluetooth RFCOMM sync manager for Galaxy Watch Ultra <-> Galaxy S25 Ultra.
 * Works directly over the paired Bluetooth link WITHOUT requiring Wi-Fi or Google Play Services.
 *
 * Protocol: single UTF-8 JSON line terminated by '\n' per connection.
 *   {"op":"PULL"} -> {"ok":true,"name":"...","summary":"...","savedMs":...,"save":"..."}
 *   {"op":"PUSH","name":"...","save":"..."} -> {"ok":true,"name":"..."}
 */
public class BluetoothSyncManager {

    public static final UUID SERVICE_UUID = UUID.fromString("e8a7f3c1-4b29-4f8d-9c12-772200aabb01");
    public static final UUID ALERT_UUID = UUID.fromString("e8a7f3c1-4b29-4f8d-9c12-772200aabb02");
    private static final String SERVICE_NAME = "VPetBtSync";
    private static final String ALERT_SERVICE_NAME = "VPetBtAlert";

    private static final Object GLOBAL_BT_LOCK = new Object();
    private static volatile BluetoothSyncManager activeServerInstance = null;

    private static final Object GLOBAL_ALERT_LOCK = new Object();
    private static volatile BluetoothSyncManager activeAlertServerInstance = null;

    private volatile boolean serverRunning = false;
    private BluetoothServerSocket serverSocket;
    private volatile boolean alertServerRunning = false;
    private BluetoothServerSocket alertServerSocket;
    private final String selfName = buildDeviceName();

    private static String buildDeviceName() {
        String model = Build.MODEL != null ? Build.MODEL.trim() : "Android";
        return model.isEmpty() ? "Android" : model;
    }

    public static boolean hasConnectPermission(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            return ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static boolean isBluetoothReady(Context ctx) {
        if (!hasConnectPermission(ctx)) return false;
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            return adapter != null && adapter.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String getStatusText(Context ctx) {
        if (!hasConnectPermission(ctx)) return "藍牙：未授與權限";
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null) return "藍牙：裝置不支援";
            if (!adapter.isEnabled()) return "藍牙：已關閉";
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            int count = bonded != null ? bonded.size() : 0;
            return "藍牙：已開啟（已配對 " + count + " 部）";
        } catch (Throwable ignored) {
            return "藍牙：不可用";
        }
    }

    public static void stopAnyGlobalServer() {
        synchronized (GLOBAL_BT_LOCK) {
            if (activeServerInstance != null) {
                activeServerInstance.stopServerInternal();
                activeServerInstance = null;
            }
        }
    }

    public void startServer(Context ctx, PetSyncManager.MasterStateProvider provider) {
        if (ctx == null || provider == null || !isBluetoothReady(ctx)) return;
        synchronized (GLOBAL_BT_LOCK) {
            if (activeServerInstance == this && serverRunning) {
                return;
            }
            if (activeServerInstance != null && activeServerInstance != this) {
                activeServerInstance.stopServerInternal();
                activeServerInstance = null;
            }
            activeServerInstance = this;
        }
        serverRunning = true;
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                if (!hasConnectPermission(appCtx)) return;
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) return;
                serverSocket = adapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID);
                while (serverRunning) {
                    BluetoothSocket client = null;
                    try {
                        client = serverSocket.accept();
                        if (!serverRunning) {
                            closeSocket(client);
                            break;
                        }
                        final BluetoothSocket accepted = client;
                        new Thread(() -> handleClient(accepted, provider), "VPetBtClient").start();
                    } catch (Exception e) {
                        closeSocket(client);
                        if (!serverRunning) break;
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                stopServerInternal();
            }
        }, "VPetBtServer").start();
    }

    public void stopServer() {
        synchronized (GLOBAL_BT_LOCK) {
            if (activeServerInstance == this) {
                activeServerInstance = null;
            }
        }
        stopServerInternal();
    }

    private void stopServerInternal() {
        serverRunning = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
                serverSocket = null;
            }
        } catch (Throwable ignored) {
        }
    }

    private void handleClient(BluetoothSocket sock, PetSyncManager.MasterStateProvider provider) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null || line.isEmpty()) return;
            JSONObject req = new JSONObject(line);
            String op = req.optString("op", "");
            JSONObject resp = new JSONObject();
            if ("PULL".equals(op)) {
                String saveJson = provider.getSaveJson();
                resp.put("ok", saveJson != null && !saveJson.isEmpty());
                resp.put("name", selfName);
                resp.put("summary", provider.getSummary());
                resp.put("savedMs", provider.getSavedMs());
                if (saveJson != null) resp.put("save", saveJson);
            } else if ("PUSH".equals(op)) {
                String peerName = req.optString("name", "Watch");
                String saveJson = req.optString("save", "");
                if (!saveJson.isEmpty()) {
                    provider.onPushReceived(peerName, saveJson);
                    resp.put("ok", true);
                    resp.put("name", selfName);
                } else {
                    resp.put("ok", false);
                }
            } else {
                resp.put("ok", false);
            }
            out.write(resp.toString());
            out.write('\n');
            out.flush();
            try {
                Thread.sleep(150);
            } catch (InterruptedException ignored) {
            }
        } catch (Throwable ignored) {
        } finally {
            closeSocket(sock);
        }
    }

    public void pullFromMaster(Context ctx, PetSyncManager.SyncCallback cb) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            if (!isBluetoothReady(appCtx)) {
                if (cb != null) cb.onError("藍牙未開啟或未授與權限");
                return;
            }
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded == null || bonded.isEmpty()) {
                    if (cb != null) cb.onError("搵唔到已配對嘅手機藍牙裝置");
                    return;
                }
                for (BluetoothDevice dev : bonded) {
                    BluetoothSocket sock = null;
                    try {
                        sock = dev.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID);
                        try {
                            adapter.cancelDiscovery();
                        } catch (Throwable ignored) {
                        }
                        sock.connect();
                        BufferedWriter out = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
                        BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                        JSONObject req = new JSONObject();
                        req.put("op", "PULL");
                        req.put("name", selfName);
                        out.write(req.toString());
                        out.write('\n');
                        out.flush();
                        String respLine = in.readLine();
                        if (respLine != null && !respLine.isEmpty()) {
                            JSONObject resp = new JSONObject(respLine);
                            if (resp.optBoolean("ok", false)) {
                                String saveJson = resp.optString("save", "");
                                if (!saveJson.isEmpty()) {
                                    String peerName = resp.optString("name", dev.getName() != null ? dev.getName() : "Phone");
                                    String summary = resp.optString("summary", "");
                                    long savedMs = resp.optLong("savedMs", System.currentTimeMillis());
                                    if (cb != null) cb.onSaveReceived(peerName + " (藍牙)", summary, saveJson, savedMs);
                                    return;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        closeSocket(sock);
                    }
                }
                if (cb != null) cb.onError("藍牙搵唔到開啟緊嘅手機主體 App");
            } catch (Throwable e) {
                if (cb != null) cb.onError("藍牙同步失敗：" + e.getMessage());
            }
        }, "VPetBtPull").start();
    }

    public void pushToMaster(Context ctx, String saveJson, PetSyncManager.SyncCallback cb) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            if (saveJson == null || saveJson.isEmpty()) {
                if (cb != null) cb.onError("無存檔可傳送");
                return;
            }
            if (!isBluetoothReady(appCtx)) {
                if (cb != null) cb.onError("藍牙未開啟或未授與權限");
                return;
            }
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded == null || bonded.isEmpty()) {
                    if (cb != null) cb.onError("搵唔到已配對嘅手機藍牙裝置");
                    return;
                }
                for (BluetoothDevice dev : bonded) {
                    BluetoothSocket sock = null;
                    try {
                        sock = dev.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID);
                        try {
                            adapter.cancelDiscovery();
                        } catch (Throwable ignored) {
                        }
                        sock.connect();
                        BufferedWriter out = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
                        BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                        JSONObject req = new JSONObject();
                        req.put("op", "PUSH");
                        req.put("name", selfName);
                        req.put("save", saveJson);
                        out.write(req.toString());
                        out.write('\n');
                        out.flush();
                        String respLine = in.readLine();
                        if (respLine != null && !respLine.isEmpty()) {
                            JSONObject resp = new JSONObject(respLine);
                            if (resp.optBoolean("ok", false)) {
                                String peerName = resp.optString("name", dev.getName() != null ? dev.getName() : "Phone");
                                if (cb != null) cb.onSentSuccess(peerName + " (藍牙)");
                                return;
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        closeSocket(sock);
                    }
                }
                if (cb != null) cb.onError("藍牙搵唔到開啟緊嘅手機主體 App");
            } catch (Throwable e) {
                if (cb != null) cb.onError("藍牙傳送失敗：" + e.getMessage());
            }
        }, "VPetBtPush").start();
    }

    public void startAlertServer(Context ctx) {
        if (ctx == null || !isBluetoothReady(ctx)) return;
        synchronized (GLOBAL_ALERT_LOCK) {
            if (activeAlertServerInstance == this && alertServerRunning) {
                return;
            }
            if (activeAlertServerInstance != null && activeAlertServerInstance != this) {
                activeAlertServerInstance.stopAlertServerInternal();
                activeAlertServerInstance = null;
            }
            activeAlertServerInstance = this;
        }
        alertServerRunning = true;
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                if (!hasConnectPermission(appCtx)) return;
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) return;
                alertServerSocket = adapter.listenUsingInsecureRfcommWithServiceRecord(ALERT_SERVICE_NAME, ALERT_UUID);
                while (alertServerRunning) {
                    BluetoothSocket client = null;
                    try {
                        client = alertServerSocket.accept();
                        if (!alertServerRunning) {
                            closeSocket(client);
                            break;
                        }
                        final BluetoothSocket accepted = client;
                        new Thread(() -> handleAlertClient(appCtx, accepted), "VPetBtAlertRx").start();
                    } catch (Exception e) {
                        closeSocket(client);
                        if (!alertServerRunning) break;
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                stopAlertServerInternal();
            }
        }, "VPetBtAlertServer").start();
    }

    public void stopAlertServer() {
        synchronized (GLOBAL_ALERT_LOCK) {
            if (activeAlertServerInstance == this) {
                activeAlertServerInstance = null;
            }
        }
        stopAlertServerInternal();
    }

    private void stopAlertServerInternal() {
        alertServerRunning = false;
        try {
            if (alertServerSocket != null) {
                alertServerSocket.close();
                alertServerSocket = null;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void handleAlertClient(Context ctx, BluetoothSocket sock) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null || line.isEmpty()) return;
            JSONObject rx = new JSONObject(line);
            if (!"ALERT".equals(rx.optString("op"))) return;
            int id = rx.optInt("id", VPetNotificationHelper.NOTIF_ID_HUNGER);
            String title = rx.optString("title", "數碼暴龍呼喚");
            String body = rx.optString("body", "");
            String sprite = rx.optString("sprite", "monsters/godzilla_1954_0.png");
            VPetNotificationHelper.postRemoteAlert(ctx, id, title, body, sprite, true);
        } catch (Throwable ignored) {
        } finally {
            closeSocket(sock);
        }
    }

    public static void broadcastCareAlert(final Context ctx, final int notifId, final String title, final String body, final String spriteAsset) {
        if (ctx == null || !isBluetoothReady(ctx)) return;
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                if (!hasConnectPermission(appCtx)) return;
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) return;
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded == null || bonded.isEmpty()) return;
                JSONObject o = new JSONObject();
                o.put("op", "ALERT");
                o.put("id", notifId);
                o.put("title", title);
                o.put("body", body);
                o.put("sprite", spriteAsset != null ? spriteAsset : "monsters/godzilla_1954_0.png");
                String payload = o.toString() + "\n";
                for (BluetoothDevice dev : bonded) {
                    BluetoothSocket sock = null;
                    try {
                        sock = dev.createInsecureRfcommSocketToServiceRecord(ALERT_UUID);
                        try {
                            adapter.cancelDiscovery();
                        } catch (Throwable ignored) {
                        }
                        sock.connect();
                        BufferedWriter out = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
                        out.write(payload);
                        out.flush();
                        try { Thread.sleep(100); } catch (InterruptedException ignored) {}
                    } catch (Throwable ignored) {
                    } finally {
                        closeSocket(sock);
                    }
                }
            } catch (Throwable ignored) {
            }
        }, "VPetBtAlertTx").start();
    }

    private static void closeSocket(BluetoothSocket sock) {
        if (sock == null) return;
        try {
            sock.close();
        } catch (Throwable ignored) {
        }
    }
}
