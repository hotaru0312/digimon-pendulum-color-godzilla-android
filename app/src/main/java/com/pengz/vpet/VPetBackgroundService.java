package com.pengz.vpet;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Foreground & Background Simulation Service keeping the Digimon Pendulum COLOR Godzilla Edition
 * alive in real time when the screen is off or minimized on Galaxy Watch Ultra & Galaxy S25 Ultra.
 */
public class VPetBackgroundService extends Service {

    private static final long TICK_INTERVAL_MS = 30_000L;

    private VPetEngine headlessEngine;
    private Handler handler;
    private boolean loopScheduled = false;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            runTickAndUpdateNotifications();
            if (handler != null) {
                handler.postDelayed(this, TICK_INTERVAL_MS);
            }
        }
    };

    public static void startSafely(Context ctx) {
        if (ctx == null) return;
        BootReceiver.scheduleNextWakeup(ctx);
        try {
            Intent svc = new Intent(ctx, VPetBackgroundService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(svc);
            } else {
                ctx.startService(svc);
            }
        } catch (Throwable ignored) {
            // If OEM battery policy temporarily defers FGS start in background,
            // BootReceiver's AlarmManager wakeup continues ticking simulation & notifications.
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        VPetNotificationHelper.ensureChannels(this);
        headlessEngine = new VPetEngine(this, true);
        handler = new Handler(Looper.getMainLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        VPetEngine.BgTickReport rep = null;
        if (!VPetEngine.foregroundActive && headlessEngine != null) {
            rep = headlessEngine.tickBackgroundSimulation();
        }
        Notification ongoing = VPetNotificationHelper.buildOngoingNotification(this, rep);
        startForegroundCompat(ongoing);

        if (rep != null) {
            VPetNotificationHelper.dispatchReport(this, rep);
        }

        if (!loopScheduled && handler != null) {
            loopScheduled = true;
            handler.postDelayed(tickRunnable, TICK_INTERVAL_MS);
        }
        BootReceiver.scheduleNextWakeup(this);
        return START_STICKY;
    }

    private void startForegroundCompat(Notification ongoing) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    VPetNotificationHelper.NOTIF_ID_ONGOING,
                    ongoing,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                );
            } else {
                startForeground(VPetNotificationHelper.NOTIF_ID_ONGOING, ongoing);
            }
        } catch (Throwable ignored) {
        }
    }

    private void runTickAndUpdateNotifications() {
        BootReceiver.scheduleNextWakeup(this);
        if (VPetEngine.foregroundActive || headlessEngine == null) {
            return;
        }
        VPetEngine.BgTickReport rep = headlessEngine.tickBackgroundSimulation();
        if (rep == null) return;

        VPetNotificationHelper.dispatchReport(this, rep);

        if (VPetNotificationHelper.canPostNotifications(this)) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(
                    VPetNotificationHelper.NOTIF_ID_ONGOING,
                    VPetNotificationHelper.buildOngoingNotification(this, rep)
                );
            }
        }
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(tickRunnable);
        }
        loopScheduled = false;
        BootReceiver.scheduleNextWakeup(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
