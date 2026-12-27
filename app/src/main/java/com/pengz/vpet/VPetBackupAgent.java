package com.pengz.vpet;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.app.backup.BackupManager;
import android.app.backup.FullBackupDataOutput;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * User-controlled Android Cloud BackupAgent for 超數碼暴龍合集.
 * Respects the in-app "雲端備份：開 / 關" toggle so users can turn cloud backup ON
 * before switching phones, or keep it OFF for clean fresh reinstalls.
 */
public class VPetBackupAgent extends BackupAgent {

    public static final String KEY_CLOUD_BACKUP_ENABLED = "cloud_backup_enabled";
    public static final String KEY_PENDING_CLOUD_WIPE = "pending_cloud_wipe";
    private static final String BACKUP_KEY_SAVE = "pengz_save_json";

    public static boolean isCloudBackupEnabled(Context ctx) {
        if (ctx == null) return false;
        return ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CLOUD_BACKUP_ENABLED, false);
    }

    public static void setCloudBackupEnabled(Context ctx, boolean enabled) {
        if (ctx == null) return;
        SharedPreferences.Editor ed = ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CLOUD_BACKUP_ENABLED, enabled);
        if (enabled) {
            ed.putBoolean(KEY_PENDING_CLOUD_WIPE, false);
        }
        ed.apply();
        if (enabled) {
            try {
                new BackupManager(ctx).dataChanged();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Disables cloud backup and schedules deletion of the backed-up save entity
     * from Android Cloud Backup (Google Drive) on the next system backup pass.
     */
    public static void requestClearCloudBackup(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CLOUD_BACKUP_ENABLED, false)
            .putBoolean(KEY_PENDING_CLOUD_WIPE, true)
            .apply();
        try {
            new BackupManager(ctx).dataChanged();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackup(ParcelFileDescriptor oldState, BackupDataOutput data, ParcelFileDescriptor newState)
        throws IOException {
        SharedPreferences prefs = getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_PENDING_CLOUD_WIPE, false)) {
            // Writing entity size -1 instructs Android Backup Service to delete the cloud record.
            data.writeEntityHeader(BACKUP_KEY_SAVE, -1);
            prefs.edit().putBoolean(KEY_PENDING_CLOUD_WIPE, false).apply();
            return;
        }
        if (!isCloudBackupEnabled(this)) {
            return;
        }
        String saveJson = prefs.getString(VPetEngine.KEY_SAVE, null);
        if (saveJson == null || saveJson.isEmpty()) {
            return;
        }
        byte[] bytes = saveJson.getBytes(StandardCharsets.UTF_8);
        data.writeEntityHeader(BACKUP_KEY_SAVE, bytes.length);
        data.writeEntityData(bytes, bytes.length);
    }

    @Override
    public void onFullBackup(FullBackupDataOutput data) throws IOException {
        if (!isCloudBackupEnabled(this)) {
            return;
        }
        super.onFullBackup(data);
    }

    @Override
    public void onRestore(BackupDataInput data, int appVersionCode, ParcelFileDescriptor newState)
        throws IOException {
        while (data.readNextHeader()) {
            String key = data.getKey();
            int size = data.getDataSize();
            if (BACKUP_KEY_SAVE.equals(key) && size > 0) {
                byte[] buf = new byte[size];
                data.readEntityData(buf, 0, size);
                String json = new String(buf, StandardCharsets.UTF_8);
                getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(VPetEngine.KEY_SAVE, json)
                    .putBoolean(KEY_CLOUD_BACKUP_ENABLED, true)
                    .apply();
            } else {
                data.skipEntityData();
            }
        }
    }
}
