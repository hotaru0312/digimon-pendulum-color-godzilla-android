package com.pengz.vpet;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

public class MainActivity extends Activity implements SensorEventListener, Choreographer.FrameCallback {

    private static final int REQ_POST_NOTIFICATIONS = 101;

    private VPetEngine engine;
    private PendulumShellView shellView;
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
        setContentView(shellView);

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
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
