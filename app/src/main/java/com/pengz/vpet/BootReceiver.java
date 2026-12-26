package com.pengz.vpet;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

/**
 * Restores background V-Pet simulation after Watch Ultra / S25 Ultra reboot or APK update,
 * and handles Doze-mode wakeup ticks via AlarmManager.setAndAllowWhileIdle so care calls
 * (肚餓 / 大便 / 熄燈 / 進化) fire reliably even during deep sleep.
 */
public class BootReceiver extends BroadcastReceiver {

    public static final String ACTION_ALARM_TICK = "com.pengz.vpet.ACTION_BG_ALARM_TICK";
    private static final int ALARM_REQ_CODE = 4201;
    private static final long WAKEUP_INTERVAL_MS = 3L * 60_000L; // 3-minute Doze safety net

    public static void scheduleNextWakeup(Context ctx) {
        if (ctx == null) return;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent i = new Intent(ctx, BootReceiver.class);
        i.setAction(ACTION_ALARM_TICK);
        PendingIntent pi = PendingIntent.getBroadcast(
            ctx,
            ALARM_REQ_CODE,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        long triggerAt = SystemClock.elapsedRealtime() + WAKEUP_INTERVAL_MS;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        SharedPreferences prefs = context.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(VPetEngine.KEY_SAVE, null);
        if (saved == null || saved.isEmpty()) return;

        String action = intent.getAction();
        if (ACTION_ALARM_TICK.equals(action)) {
            scheduleNextWakeup(context);
            if (!VPetEngine.foregroundActive && !VPetEngine.isFollowPhoneRole(context)) {
                VPetEngine engine = new VPetEngine(context, true);
                VPetEngine.BgTickReport rep = engine.tickBackgroundSimulation();
                if (rep != null && rep.hasSave) {
                    VPetNotificationHelper.dispatchReport(context, rep);
                }
            }
            return;
        }

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
            || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            VPetBackgroundService.startSafely(context);
        }
    }
}
