package com.pengz.vpet;

import android.Manifest;
import android.app.Activity;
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
import android.widget.PopupMenu;
import android.widget.TextView;

public class MainActivity extends Activity implements SensorEventListener, Choreographer.FrameCallback {

    private static final int REQ_POST_NOTIFICATIONS = 101;

    private VPetEngine engine;
    private PendulumShellView shellView;
    private TextView scaleDropdownBtn;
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
        shellView = new PendulumShellView(this, engine);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(shellView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        scaleDropdownBtn = buildScaleDropdownButton();
        FrameLayout.LayoutParams btnLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        int topMargin = dpToPx(14);
        btnLp.topMargin = topMargin;
        root.addView(scaleDropdownBtn, btnLp);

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

    private TextView buildScaleDropdownButton() {
        TextView btn = new TextView(this);
        btn.setTextColor(Color.argb(220, 235, 240, 245));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dpToPx(14), dpToPx(7), dpToPx(14), dpToPx(7));
        btn.setGravity(Gravity.CENTER);
        btn.setVisibility(View.GONE);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(200, 26, 28, 34));
        bg.setCornerRadius(dpToPx(18));
        bg.setStroke(dpToPx(1), Color.argb(110, 140, 155, 175));
        btn.setBackground(bg);

        btn.setOnClickListener(v -> showScaleDropdownMenu(v));
        return btn;
    }

    private void updateScaleDropdownUi() {
        if (scaleDropdownBtn == null || shellView == null || engine == null) return;
        boolean isWatch = shellView.isCurrentRoundWatch();
        if (isWatch) {
            scaleDropdownBtn.setVisibility(View.GONE);
            return;
        }
        scaleDropdownBtn.setVisibility(View.VISIBLE);
        int topInset = shellView.getSafeTopInset();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) scaleDropdownBtn.getLayoutParams();
        int desiredTop = topInset + dpToPx(12);
        if (lp != null && lp.topMargin != desiredTop) {
            lp.topMargin = desiredTop;
            scaleDropdownBtn.setLayoutParams(lp);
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
        engine.saveNow();
        VPetEngine.foregroundActive = false;
        VPetBackgroundService.startSafely(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        engine.prongLink.stopSession();
        engine.saveNow();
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
