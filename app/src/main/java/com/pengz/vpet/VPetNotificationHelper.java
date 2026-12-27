package com.pengz.vpet;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import java.io.InputStream;

/**
 * Push Notification & Ongoing Background Status Helper for Galaxy Watch Ultra (Wear OS) & Galaxy S25 Ultra.
 * Dispatches high-priority vibrating alerts for Hunger (肚餓), Poop (大便), Strength 0, Bedtime Lights,
 * Sickness/Injury, Natural Evolution, Random Kaiju Encounters, and Dying Rescue.
 */
public class VPetNotificationHelper {

    public static final String CHANNEL_BG = "pengz_bg_service_v1";
    public static final String CHANNEL_ALERTS = "pengz_care_alerts_v1";

    public static final int NOTIF_ID_ONGOING   = 1001;
    public static final int NOTIF_ID_HUNGER    = 2001;
    public static final int NOTIF_ID_POOP      = 2002;
    public static final int NOTIF_ID_STRENGTH  = 2003;
    public static final int NOTIF_ID_SLEEP     = 2004;
    public static final int NOTIF_ID_SICK      = 2005;
    public static final int NOTIF_ID_EVOLVE    = 2006;
    public static final int NOTIF_ID_ENCOUNTER = 2007;
    public static final int NOTIF_ID_CRITICAL  = 2008;

    public static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel bgChan = new NotificationChannel(
            CHANNEL_BG,
            "背景育成狀態 (Background V-Pet)",
            NotificationManager.IMPORTANCE_LOW
        );
        bgChan.setDescription("超數碼暴龍機哥斯拉版 背景實時育成運作狀態");
        bgChan.setShowBadge(false);
        bgChan.enableVibration(false);
        bgChan.setSound(null, null);
        nm.createNotificationChannel(bgChan);

        NotificationChannel alertChan = new NotificationChannel(
            CHANNEL_ALERTS,
            "照顧呼喚通知 (肚餓／大便／進化／突襲)",
            NotificationManager.IMPORTANCE_HIGH
        );
        alertChan.setDescription("數碼獸肚餓、屙大便、體力耗盡、熄燈睡眠、生病、進化及野生怪獸突襲通知");
        alertChan.enableVibration(true);
        alertChan.setVibrationPattern(new long[]{0, 280, 140, 280});
        alertChan.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alertChan);
    }

    public static boolean canPostNotifications(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33) {
            return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static PendingIntent buildLaunchPendingIntent(Context ctx, int reqCode) {
        Intent launch = new Intent(ctx, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(ctx, reqCode, launch, flags);
    }

    public static Bitmap loadPixelLargeIcon(Context ctx, String assetPath) {
        InputStream is = null;
        try {
            is = ctx.getAssets().open(assetPath);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            Bitmap raw = BitmapFactory.decodeStream(is, null, opts);
            if (raw == null) return null;

            int outSize = 144;
            Bitmap out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint();
            p.setAntiAlias(false);
            p.setFilterBitmap(false);
            p.setDither(false);

            float scale = Math.min((outSize * 0.86f) / raw.getWidth(), (outSize * 0.86f) / raw.getHeight());
            int dw = Math.max(1, Math.round(raw.getWidth() * scale));
            int dh = Math.max(1, Math.round(raw.getHeight() * scale));
            int left = (outSize - dw) / 2;
            int top = (outSize - dh) / 2;
            c.drawBitmap(raw, new Rect(0, 0, raw.getWidth(), raw.getHeight()),
                new Rect(left, top, left + dw, top + dh), p);
            return out;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (is != null) {
                try { is.close(); } catch (Exception ignored) {}
            }
        }
    }

    private static String getMonsterAssetPath(VPetEngine.BgTickReport rep) {
        if (rep == null) return "monsters/godzilla_1954_0.png";
        if (rep.isDead) return "ui/pengzDeath.png";
        if (rep.isEgg) {
            return "Ghidorah".equalsIgnoreCase(rep.eggType)
                ? "eggs/digitama_ghidorah_0.png"
                : "eggs/digitama_godzilla_0.png";
        }
        if (rep.isColdMode) return "orig_ui/cold_fridge.png";
        return "monsters/" + rep.activeSlug + "_0.png";
    }

    public static Notification buildOngoingNotification(Context ctx, VPetEngine.BgTickReport rep) {
        ensureChannels(ctx);
        String title = (rep != null && rep.hasSave)
            ? ("超數碼暴龍:哥斯拉 • " + rep.activeNameZh)
            : "超數碼暴龍:哥斯拉 • 背景育成運作中";
        String body = (rep != null && rep.hasSave && !rep.statusSummary.isEmpty())
            ? rep.statusSummary
            : "實時同步數碼獸飢餓度、大便、睡眠及進化計時";

        Notification.Builder b = new Notification.Builder(ctx, CHANNEL_BG)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(buildLaunchPendingIntent(ctx, NOTIF_ID_ONGOING))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC);

        Bitmap large = loadPixelLargeIcon(ctx, getMonsterAssetPath(rep));
        if (large != null) {
            b.setLargeIcon(large);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    public static void dispatchReport(Context ctx, VPetEngine.BgTickReport rep) {
        if (rep == null || !rep.hasSave || !canPostNotifications(ctx)) return;
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        String name = rep.activeNameZh;
        String monSprite = getMonsterAssetPath(rep);

        if (rep.dyingAlert) {
            postCareAlert(ctx, nm, NOTIF_ID_CRITICAL,
                "🚨 瀕死警報！" + name + " 生命垂危！",
                "快啲打開手錶／電話連續搖擺救返佢！",
                monSprite);
        } else if (rep.deadAlert) {
            String msg = rep.leftTraitedEgg
                ? (name + " 已經離世，並留下了強化繼承數碼蛋！點擊重新孵化。")
                : (name + " 已經離世，點擊畫面重新選擇數碼蛋孵化。");
            postCareAlert(ctx, nm, NOTIF_ID_CRITICAL,
                "💀 " + name + " 離世通知",
                msg,
                "ui/pengzDeath.png");
        }

        if (rep.hatched) {
            postCareAlert(ctx, nm, NOTIF_ID_EVOLVE,
                "🥚 數碼蛋孵化啦！(" + name + ")",
                name + " 已經出世，正肚餓呼喚中，快啲餵肉同訓練！",
                monSprite);
        } else if (rep.evolvedAlert) {
            postCareAlert(ctx, nm, NOTIF_ID_EVOLVE,
                "✨ 進化完成！" + name,
                rep.prevMonsterNameZh + " 成功進化成 " + name + "！",
                monSprite);
        }

        if (rep.hungerAlert && !rep.hatched) {
            postCareAlert(ctx, nm, NOTIF_ID_HUNGER,
                "🍖 " + name + " 肚餓呼喚！",
                "飢餓度已經歸零，10分鐘內快啲餵 G細胞肉，否則會計失誤！",
                "orig_ui/food_meat.png");
        }

        if (rep.poopAlert) {
            String poopBody = (rep.poopCount >= 8)
                ? "大便已累積滿 8 篤並引發疾病！快啲沖廁所同醫治！"
                : (name + " 屙咗大便（現有 " + rep.poopCount + " 篤），快啲點擊馬桶/水波沖廁所！");
            postCareAlert(ctx, nm, NOTIF_ID_POOP,
                "💩 " + name + " 屙咗大便！",
                poopBody,
                "orig_ui/poop_0.png");
        }

        if (rep.strengthAlert && !rep.hatched) {
            postCareAlert(ctx, nm, NOTIF_ID_STRENGTH,
                "💪 " + name + " 體力耗盡呼喚！",
                "筋力值已經歸零，10分鐘內快啲餵蛋白質或進行搖擺訓練！",
                "orig_ui/food_protein.png");
        }

        if (rep.sleepLightsAlert) {
            postCareAlert(ctx, nm, NOTIF_ID_SLEEP,
                "💡 " + name + " 瞓著咗啦，記得熄燈！",
                "1小時內幫佢熄燈免計失誤，連續睡眠4小時更可全回復 DP！",
                "orig_ui/icon_5_on.png");
        }

        if (rep.sickOrInjuredAlert) {
            postCareAlert(ctx, nm, NOTIF_ID_SICK,
                "🩹 " + name + " 生病／受傷需要治療！",
                "快啲打開點擊膠布圖示幫佢醫治，拖太耐會有生命危險！",
                "orig_ui/sick_bubble.png");
        }

        if (rep.encounterAlert) {
            String oppSprite = "monsters/" + rep.encounterEnemySlug + "_0.png";
            postCareAlert(ctx, nm, NOTIF_ID_ENCOUNTER,
                "⚠️ 野生怪獸突襲！" + rep.encounterEnemyNameZh + " 出現！",
                "5分鐘內點擊通知即刻進入哥斯拉進行曲遭遇戰！",
                oppSprite);
        }
    }

    public static boolean shouldNotifyHere(Context ctx, int notifyTargetMode) {
        boolean isWatch = VPetEngine.isHardwareWatch(ctx);
        if (notifyTargetMode == 1) return isWatch;       // Watch Only
        if (notifyTargetMode == 2) return true;          // Both
        return !isWatch;                                 // 0 = Phone Only (default)
    }

    public static void postRemoteAlert(Context ctx, int notifId, String title, String body, String spriteAsset) {
        postRemoteAlert(ctx, notifId, title, body, spriteAsset, false);
    }

    public static void postRemoteAlert(Context ctx, int notifId, String title, String body, String spriteAsset, boolean fromMaster) {
        if (ctx == null || !canPostNotifications(ctx)) return;
        if (!fromMaster) {
            int mode = VPetEngine.getNotifyTargetMode(ctx);
            if (mode == 0) return; // Phone Only -> Watch stays quiet
        }
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        deliverNotification(ctx, nm, notifId, title, body, spriteAsset);
    }

    private static void postCareAlert(
        Context ctx,
        NotificationManager nm,
        int notifId,
        String title,
        String body,
        String largeSpriteAsset
    ) {
        int mode = VPetEngine.getNotifyTargetMode(ctx);
        if (shouldNotifyHere(ctx, mode)) {
            deliverNotification(ctx, nm, notifId, title, body, largeSpriteAsset);
        }
        // When running on Phone Master and user chose Watch Only (1) or Both (2), forward to Watch
        // over BOTH Bluetooth RFCOMM (no Wi-Fi needed) and Wi-Fi UDP broadcast fallback!
        if (!VPetEngine.isHardwareWatch(ctx) && (mode == 1 || mode == 2)) {
            BluetoothSyncManager.broadcastCareAlert(ctx, notifId, title, body, largeSpriteAsset);
            PetSyncManager.broadcastCareAlert(notifId, title, body, largeSpriteAsset);
        }
    }

    private static void deliverNotification(
        Context ctx,
        NotificationManager nm,
        int notifId,
        String title,
        String body,
        String largeSpriteAsset
    ) {
        Notification.Builder b = new Notification.Builder(ctx, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(buildLaunchPendingIntent(ctx, notifId))
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC);

        Bitmap large = loadPixelLargeIcon(ctx, largeSpriteAsset);
        if (large != null) {
            b.setLargeIcon(large);
        }
        nm.notify(notifId, b.build());
    }

    public static void clearCareAlerts(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(NOTIF_ID_HUNGER);
        nm.cancel(NOTIF_ID_POOP);
        nm.cancel(NOTIF_ID_STRENGTH);
        nm.cancel(NOTIF_ID_SLEEP);
        nm.cancel(NOTIF_ID_SICK);
        nm.cancel(NOTIF_ID_EVOLVE);
        nm.cancel(NOTIF_ID_ENCOUNTER);
        nm.cancel(NOTIF_ID_CRITICAL);
    }
}
