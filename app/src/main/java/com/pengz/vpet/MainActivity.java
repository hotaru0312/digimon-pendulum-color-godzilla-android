package com.pengz.vpet;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity implements SensorEventListener, Choreographer.FrameCallback {

    private static final int REQ_POST_NOTIFICATIONS = 101;

    private VPetEngine engine;
    private PendulumShellView shellView;
    private LinearLayout phoneTopBar;
    private TextView scaleDropdownBtn;
    private TextView syncBtn;
    private final PetSyncManager syncManager = new PetSyncManager();
    private AlertDialog activeSyncDialog;
    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile String pendingPushJson = null;
    private final Runnable debouncedPushRunnable = () -> {
        final String json = pendingPushJson;
        if (json == null || !VPetEngine.isFollowPhoneRole(MainActivity.this)) return;
        syncManager.pushToMasterOnce(json, 3500L, new PetSyncManager.SyncCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onAlreadyUpToDate(String peerName) {}
            @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
            @Override
            public void onSentSuccess(String peerName) {
                VPetEngine.setWatchDirty(MainActivity.this, false);
            }
            @Override public void onError(String message) {}
        });
    };
    private SensorManager sensorManager;
    private Sensor accelerometer;

    private boolean running = false;
    private long lastFrameNanos = 0L;

    // Pendulum Accelerometer Shake Detector (peak-valley hysteresis: 1 physical swing = 1 exact count!)
    private boolean shakeArmed = true;
    private long lastShakeMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersiveFullscreen();

        VPetNotificationHelper.ensureChannels(this);
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
            }
        }

        VPetEngine.foregroundActive = true;
        engine = new VPetEngine(this);
        engine.localSaveListener = (saveJson, savedMs) -> {
            if (!VPetEngine.isFollowPhoneRole(MainActivity.this)) return;
            VPetEngine.setWatchDirty(MainActivity.this, true);
            pendingPushJson = saveJson;
            uiHandler.removeCallbacks(debouncedPushRunnable);
            uiHandler.postDelayed(debouncedPushRunnable, 250L);
        };
        shellView = new PendulumShellView(this, engine);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(shellView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        phoneTopBar = new LinearLayout(this);
        phoneTopBar.setOrientation(LinearLayout.HORIZONTAL);
        phoneTopBar.setGravity(Gravity.CENTER);
        phoneTopBar.setVisibility(View.GONE);

        scaleDropdownBtn = buildTopPillButton();
        scaleDropdownBtn.setOnClickListener(v -> showScaleDropdownMenu(v));
        phoneTopBar.addView(scaleDropdownBtn);

        syncBtn = buildTopPillButton();
        syncBtn.setText("⇄ 同步");
        syncBtn.setOnClickListener(v -> showSyncDialog());
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        syncLp.leftMargin = dpToPx(8);
        phoneTopBar.addView(syncBtn, syncLp);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        barLp.topMargin = dpToPx(14);
        root.addView(phoneTopBar, barLp);

        shellView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            updateScaleDropdownUi();
        });

        setContentView(root);
        updateScaleDropdownUi();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()
        ));
    }

    private TextView buildTopPillButton() {
        TextView btn = new TextView(this);
        btn.setTextColor(Color.argb(225, 235, 240, 245));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dpToPx(13), dpToPx(7), dpToPx(13), dpToPx(7));
        btn.setGravity(Gravity.CENTER);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(200, 26, 28, 34));
        bg.setCornerRadius(dpToPx(18));
        bg.setStroke(dpToPx(1), Color.argb(110, 140, 155, 175));
        btn.setBackground(bg);
        return btn;
    }

    private void updateScaleDropdownUi() {
        if (phoneTopBar == null || scaleDropdownBtn == null || shellView == null || engine == null) return;
        boolean isWatch = shellView.isCurrentRoundWatch();
        if (isWatch) {
            phoneTopBar.setVisibility(View.GONE);
            return;
        }
        phoneTopBar.setVisibility(View.VISIBLE);
        int topInset = shellView.getSafeTopInset();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) phoneTopBar.getLayoutParams();
        int desiredTop = topInset + dpToPx(12);
        if (lp != null && lp.topMargin != desiredTop) {
            lp.topMargin = desiredTop;
            phoneTopBar.setLayoutParams(lp);
        }
        int mode = engine.state.displayScaleMode;
        if (mode < 0 || mode >= PendulumShellView.SCALE_LABELS.length) mode = 0;
        int vw = shellView.getWidth();
        int vh = shellView.getHeight();
        int side = shellView.getRenderedLcdSize();
        if (vw > 0 && vh > 0) {
            float usableH = Math.max(1f, vh - topInset);
            float maxSide = Math.min((float) vw, usableH);
            side = Math.round(PendulumShellView.computePhoneSide(maxSide, mode));
        }
        String label = PendulumShellView.SCALE_LABELS[mode];
        if (side > 0 && (mode == 0 || mode == 1)) {
            scaleDropdownBtn.setText(label + " [" + side + "×" + side + "] ▾");
        } else {
            scaleDropdownBtn.setText(label + " ▾");
        }
    }

    private void showScaleDropdownMenu(View anchor) {
        Context wrapper = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog);
        PopupMenu popup = new PopupMenu(wrapper, anchor);
        Menu menu = popup.getMenu();
        int current = engine.state.displayScaleMode;
        for (int i = 0; i < PendulumShellView.SCALE_LABELS.length; i++) {
            menu.add(1, i, i, PendulumShellView.SCALE_LABELS[i]);
        }
        menu.setGroupCheckable(1, true, true);
        if (current >= 0 && current < menu.size()) {
            menu.getItem(current).setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            int chosen = item.getItemId();
            engine.state.displayScaleMode = chosen;
            engine.saveNow();
            shellView.invalidate();
            shellView.post(this::updateScaleDropdownUi);
            return true;
        });
        popup.show();
    }

    private void dismissActiveSyncDialog() {
        if (activeSyncDialog != null) {
            try {
                if (activeSyncDialog.isShowing()) activeSyncDialog.dismiss();
            } catch (Exception ignored) {
            }
            activeSyncDialog = null;
        }
    }

    private static final String[] NOTIFY_MODE_LABELS = new String[]{
        "只用電話通知",
        "只用手錶通知",
        "手錶 + 電話都通知"
    };

    private void showNotifyTargetDialog() {
        if (engine == null) return;
        dismissActiveSyncDialog();
        int current = engine.state.notifyTargetMode;
        if (current < 0 || current >= NOTIFY_MODE_LABELS.length) current = 0;
        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        activeSyncDialog = new AlertDialog.Builder(ctx)
            .setTitle("選擇邊度彈出通知")
            .setSingleChoiceItems(NOTIFY_MODE_LABELS, current, (d, which) -> {
                engine.state.notifyTargetMode = which;
                engine.saveNow();
                d.dismiss();
                Toast.makeText(
                    MainActivity.this,
                    "已設定為：" + NOTIFY_MODE_LABELS[which],
                    Toast.LENGTH_SHORT
                ).show();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showSyncDialog() {
        if (engine == null) return;
        dismissActiveSyncDialog();
        engine.saveNow();
        boolean followPhone = VPetEngine.isFollowPhoneRole(this);
        int notifyMode = engine.state.notifyTargetMode;
        if (notifyMode < 0 || notifyMode >= NOTIFY_MODE_LABELS.length) notifyMode = 0;
        String roleText = followPhone
            ? "跟從手機主體 (雙向同步)"
            : "主體 Master (負責模擬計時)";
        String ip = PetSyncManager.getLocalIpv4();
        String summary = engine.buildSyncSummary();
        String toggleText = followPhone
            ? "切換角色為「主體模式」"
            : "切換角色為「跟從手機主體」";
        String[] options = new String[]{
            "通知裝置：" + NOTIFY_MODE_LABELS[notifyMode],
            "立即傳送手錶進度 → 手機主體",
            "立即由手機主體同步",
            "自動同步最新 (Auto Latest)",
            "傳送呢部存檔 → 另一部",
            "接收另一部存檔 ← 覆蓋呢部",
            toggleText
        };

        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        activeSyncDialog = new AlertDialog.Builder(ctx)
            .setTitle("手錶 ↔ 手機 同步\n角色：" + roleText + "\n" + summary + " (" + ip + ")")
            .setItems(options, (d, which) -> {
                if (which == 0) {
                    showNotifyTargetDialog();
                } else if (which == 1) {
                    pushWatchProgressNow();
                } else if (which == 2) {
                    autoPullFromPhoneMaster(true);
                } else if (which == 6) {
                    boolean nextFollow = !followPhone;
                    VPetEngine.setFollowPhoneRole(MainActivity.this, nextFollow);
                    if (nextFollow) {
                        syncManager.stopMasterResponder();
                        autoPullFromPhoneMaster(true);
                    } else {
                        startPhoneMasterResponder();
                    }
                    Toast.makeText(
                        MainActivity.this,
                        nextFollow ? "已切換為：跟從手機主體" : "已切換為：主體模式",
                        Toast.LENGTH_LONG
                    ).show();
                } else {
                    startSyncFlow(which - 3);
                }
            })
            .setNegativeButton("取消", (d, w) -> {
                syncManager.cancel();
                if (!VPetEngine.isFollowPhoneRole(MainActivity.this)) {
                    startPhoneMasterResponder();
                }
            })
            .show();
    }

    private void pushWatchProgressNow() {
        if (engine == null) return;
        String json;
        try {
            engine.saveNowInternal(false);
            json = engine.state.toJson().toString();
        } catch (Exception e) {
            Toast.makeText(this, "讀取存檔失敗：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "正在傳送最新進度返手機主體...", Toast.LENGTH_SHORT).show();
        syncManager.pushToMasterOnce(json, 6000L, new PetSyncManager.SyncCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onAlreadyUpToDate(String peerName) {}
            @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
            @Override
            public void onSentSuccess(String peerName) {
                VPetEngine.setWatchDirty(MainActivity.this, false);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "已成功傳送返 " + peerName + "！", Toast.LENGTH_LONG).show());
            }
            @Override
            public void onError(String message) {
                VPetEngine.setWatchDirty(MainActivity.this, true);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void restartMasterIfNeeded() {
        if (running && engine != null && !VPetEngine.isFollowPhoneRole(this)) {
            startPhoneMasterResponder();
        }
    }

    private void startPhoneMasterResponder() {
        if (engine == null || VPetEngine.isFollowPhoneRole(this)) return;
        syncManager.startMasterResponder(new PetSyncManager.MasterStateProvider() {
            @Override
            public String getSaveJson() {
                try {
                    return engine.state.toJson().toString();
                } catch (Exception e) {
                    return null;
                }
            }

            @Override
            public String getSummary() {
                return engine.buildSyncSummary();
            }

            @Override
            public long getSavedMs() {
                return engine.state != null ? engine.state.lastSavedEpochMs : System.currentTimeMillis();
            }

            @Override
            public void onPushReceived(String peerName, String saveJson) {
                runOnUiThread(() -> {
                    if (engine != null && engine.applySyncedSave(saveJson)) {
                        if (shellView != null) shellView.invalidate();
                    }
                });
            }
        });
    }

    private void autoPullFromPhoneMaster(boolean showFeedback) {
        if (engine == null) return;
        // If Watch has unsynced local feeding/training edits from when it was offline,
        // PUSH them to Phone Master first so progress is never overwritten!
        if (VPetEngine.isWatchDirty(this)) {
            String json = getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(VPetEngine.KEY_SAVE, null);
            if (json != null && !json.isEmpty()) {
                if (showFeedback) {
                    Toast.makeText(this, "正在將手錶進度同步返手機主體...", Toast.LENGTH_SHORT).show();
                }
                syncManager.pushToMasterOnce(json, showFeedback ? 6000L : 3500L, new PetSyncManager.SyncCallback() {
                    @Override public void onStatus(String message) {}
                    @Override public void onAlreadyUpToDate(String peerName) {}
                    @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
                    @Override
                    public void onSentSuccess(String peerName) {
                        VPetEngine.setWatchDirty(MainActivity.this, false);
                        if (showFeedback) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this, "已將手錶最新進度同步返 " + peerName + "！", Toast.LENGTH_SHORT).show());
                        }
                    }
                    @Override
                    public void onError(String message) {
                        if (showFeedback) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
                        }
                    }
                });
                return;
            }
        }
        if (showFeedback) {
            Toast.makeText(this, "正在由手機主體同步...", Toast.LENGTH_SHORT).show();
        }
        syncManager.pullFromMasterOnce(showFeedback ? 6000L : 3500L, new PetSyncManager.SyncCallback() {
            @Override
            public void onStatus(String message) {}

            @Override
            public void onSentSuccess(String peerName) {}

            @Override
            public void onAlreadyUpToDate(String peerName) {}

            @Override
            public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {
                runOnUiThread(() -> {
                    boolean ok = engine.applySyncedSave(saveJson);
                    if (shellView != null) shellView.invalidate();
                    if (ok && showFeedback) {
                        Toast.makeText(MainActivity.this, "已同步手機主體：" + summary, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (showFeedback) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    private void startSyncFlow(int choice) {
        if (engine == null) return;
        String myJson;
        long mySavedMs;
        String mySummary;
        try {
            engine.saveNow();
            myJson = engine.state.toJson().toString();
            mySavedMs = engine.state.lastSavedEpochMs;
            mySummary = engine.buildSyncSummary();
        } catch (Exception e) {
            Toast.makeText(this, "讀取存檔失敗：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }

        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        AlertDialog progress = new AlertDialog.Builder(ctx)
            .setTitle("手錶 ↔ 手機 同步中")
            .setMessage("準備連線...")
            .setCancelable(true)
            .setNegativeButton("取消", (d, w) -> {
                syncManager.cancel();
                restartMasterIfNeeded();
            })
            .setOnCancelListener(d -> {
                syncManager.cancel();
                restartMasterIfNeeded();
            })
            .show();
        activeSyncDialog = progress;

        PetSyncManager.SyncCallback cb = new PetSyncManager.SyncCallback() {
            @Override
            public void onStatus(String message) {
                runOnUiThread(() -> {
                    if (progress.isShowing()) progress.setMessage(message);
                });
            }

            @Override
            public void onSentSuccess(String peerName) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, "已成功傳送存檔到 " + peerName + "！", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onAlreadyUpToDate(String peerName) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, "同 " + peerName + " 已經係最新存檔！", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Context dlgCtx = new ContextThemeWrapper(MainActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
                    activeSyncDialog = new AlertDialog.Builder(dlgCtx)
                        .setTitle("收到同步存檔")
                        .setMessage("來自：" + peerName + "\n數碼暴龍：" + summary + "\n\n確定要用呢個存檔覆蓋而家呢部裝置嗎？\n(解像度 / 音量 / 亮度設定會保留)")
                        .setPositiveButton("覆蓋同步", (d, w) -> {
                            boolean ok = engine.applySyncedSave(saveJson);
                            shellView.invalidate();
                            Toast.makeText(
                                MainActivity.this,
                                ok ? "同步完成！Widget 亦已更新。" : "存檔格式錯誤，同步失敗。",
                                Toast.LENGTH_LONG
                            ).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        };

        if (choice == 0) {
            syncManager.startAutoLatest(myJson, mySummary, mySavedMs, cb);
        } else if (choice == 1) {
            syncManager.startSend(myJson, mySummary, mySavedMs, cb);
        } else {
            syncManager.startReceive(cb);
        }
    }

    private void applyImmersiveFullscreen() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VPetEngine.foregroundActive = true;
        applyImmersiveFullscreen();
        engine.reloadFromDisk();
        shellView.post(this::updateScaleDropdownUi);
        VPetNotificationHelper.clearCareAlerts(this);
        if (VPetEngine.isFollowPhoneRole(this)) {
            syncManager.stopMasterResponder();
            autoPullFromPhoneMaster(false);
        } else {
            startPhoneMasterResponder();
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
        running = true;
        lastFrameNanos = System.nanoTime();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onPause() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        engine.prongLink.stopSession();
        syncManager.cancel();
        syncManager.stopMasterResponder();
        dismissActiveSyncDialog();
        engine.saveNowInternal(false);
        VPetEngine.foregroundActive = false;
        VPetBackgroundService.startSafely(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(debouncedPushRunnable);
        engine.prongLink.stopSession();
        syncManager.cancel();
        syncManager.stopMasterResponder();
        dismissActiveSyncDialog();
        engine.saveNowInternal(false);
        VPetEngine.foregroundActive = false;
        VPetBackgroundService.startSafely(this);
        engine.sound.release();
        super.onDestroy();
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        float dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = frameTimeNanos;
        if (dt < 0f || dt > 0.25f) dt = 0.016f;

        engine.update(dt);
        if (engine.syncDialogRequested) {
            engine.syncDialogRequested = false;
            showSyncDialog();
        }
        shellView.invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        long now = System.currentTimeMillis();
        // Suppress accelerometer jiggle while user is actively tapping the touchscreen during COUNT!
        if (engine != null && (now - engine.lastTapShakeMs) < 450L) {
            return;
        }
        float ax = event.values[0];
        float ay = event.values[1];
        float az = event.values[2];
        float mag = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        float signedDelta = mag - SensorManager.GRAVITY_EARTH;

        if (!shakeArmed) {
            // Re-arm only after swing decelerates / reverses below +1.1 m/s^2
            if (signedDelta < 1.1f) {
                shakeArmed = true;
            }
        } else if (signedDelta > 4.2f && (now - lastShakeMs) >= 180L) {
            shakeArmed = false;
            lastShakeMs = now;
            if (engine != null) {
                engine.registerShake();
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Support Galaxy Watch Ultra Action/Back buttons & S25 Ultra Volume buttons as physical A / B / C!
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_STEM_1) {
            engine.pressA();
            shellView.invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_STEM_2 || keyCode == KeyEvent.KEYCODE_STEM_PRIMARY) {
            engine.pressB();
            shellView.invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (engine.mode != VPetEngine.ScreenMode.IDLE || engine.selectedIcon != -1) {
                engine.pressC();
                shellView.invalidate();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }
}
