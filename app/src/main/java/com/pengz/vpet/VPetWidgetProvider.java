package com.pengz.vpet;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.Calendar;

/**
 * 2x2 Android home screen widget that renders the user's current Digimon walking left/right
 * on its genuine 96x96 Bandai ROM background (upscaled cleanly 4x to 384x384 nearest-neighbor),
 * including real ROM poop piles, sleep Zzz, injury skull, sick bubble, and poop status label.
 */
public class VPetWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_WIDGET_STEP = "com.pengz.vpet.ACTION_WIDGET_STEP";
    private static final String KEY_WALK_STEP = "widget_walk_step";

    private static final int LCD_SIZE = 96;
    private static final int OUT_SCALE = 4; // 96 * 4 = 384x384 crisp integer scale
    private static final int OUT_SIZE = LCD_SIZE * OUT_SCALE;

    // 16-step roaming patrol path (center X inside 96x96 LCD, 28..64 -> stays clear of right-side poop)
    private static final int[] WALK_X_NORMAL = new int[]{
        48, 42, 36, 30, 26, 30, 36, 42, 48, 54, 60, 64, 60, 54, 48, 44
    };
    private static final boolean[] WALK_RIGHT_NORMAL = new boolean[]{
        false, false, false, false, false, true, true, true, true, true, true, true, false, false, false, false
    };

    private static GameDatabase cachedDb;
    private static SpriteBank cachedSprites;

    private static synchronized void ensureAssets(Context ctx) {
        if (cachedDb == null) {
            cachedDb = new GameDatabase();
            cachedDb.load(ctx.getApplicationContext());
        }
        if (cachedSprites == null) {
            cachedSprites = new SpriteBank(ctx.getApplicationContext());
        }
    }

    public static boolean hasWidgets(Context ctx) {
        if (ctx == null) return false;
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(ctx);
            int[] ids = awm.getAppWidgetIds(new ComponentName(ctx, VPetWidgetProvider.class));
            return ids != null && ids.length > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int nextWalkStep(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE);
        int step = (prefs.getInt(KEY_WALK_STEP, 0) + 1) % WALK_X_NORMAL.length;
        prefs.edit().putInt(KEY_WALK_STEP, step).apply();
        return step;
    }

    public static void updateAllWidgets(Context ctx) {
        if (ctx == null || !hasWidgets(ctx)) return;
        SharedPreferences prefs = ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE);
        int step = prefs.getInt(KEY_WALK_STEP, 0);
        updateAllWidgets(ctx, step);
    }

    public static void updateAllWidgets(Context ctx, int step) {
        if (ctx == null) return;
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(ctx);
            int[] ids = awm.getAppWidgetIds(new ComponentName(ctx, VPetWidgetProvider.class));
            if (ids == null || ids.length == 0) return;

            PetState state = loadState(ctx);
            ensureAssets(ctx);

            int safeStep = Math.abs(step) % WALK_X_NORMAL.length;
            Bitmap rendered = renderWidgetBitmap(state, safeStep);
            String title = buildDisplayName(state);
            int poopCount = state.active.poopCount;

            for (int id : ids) {
                RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_vpet_2x2);
                rv.setImageViewBitmap(R.id.widget_lcd_image, rendered);
                rv.setTextViewText(R.id.widget_name, title);

                if (poopCount > 0) {
                    rv.setTextViewText(R.id.widget_poop, "💩×" + poopCount);
                    rv.setTextColor(R.id.widget_poop, Color.rgb(255, 130, 100));
                } else if (state.active.dead) {
                    rv.setTextViewText(R.id.widget_poop, "DEAD");
                    rv.setTextColor(R.id.widget_poop, Color.rgb(255, 100, 100));
                } else if (state.active.asleep) {
                    rv.setTextViewText(R.id.widget_poop, "ZZZ");
                    rv.setTextColor(R.id.widget_poop, Color.rgb(150, 200, 255));
                } else if (state.active.coldMode) {
                    rv.setTextViewText(R.id.widget_poop, "COLD");
                    rv.setTextColor(R.id.widget_poop, Color.rgb(140, 220, 255));
                } else {
                    rv.setTextViewText(R.id.widget_poop, "乾淨");
                    rv.setTextColor(R.id.widget_poop, Color.rgb(123, 224, 160));
                }

                Intent launch = new Intent(ctx, MainActivity.class);
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(
                    ctx,
                    id,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                rv.setOnClickPendingIntent(R.id.widget_root, pi);

                awm.updateAppWidget(id, rv);
            }
        } catch (Throwable ignored) {
        }
    }

    private static PetState loadState(Context ctx) {
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE);
            String saved = prefs.getString(VPetEngine.KEY_SAVE, null);
            if (saved != null && !saved.isEmpty()) {
                return PetState.fromJson(new JSONObject(saved));
            }
        } catch (Exception ignored) {
        }
        return new PetState();
    }

    private static String buildDisplayName(PetState state) {
        PetState.MonsterInstance m = state.active;
        if (m.isEgg) {
            return "EGG (" + m.eggType + ")";
        }
        GameDatabase.MonsterDef def = cachedDb.monsters.get(m.slug);
        if (def != null && def.name != null && !def.name.isEmpty()) {
            return def.name;
        }
        return m.slug.toUpperCase();
    }

    private static Bitmap renderWidgetBitmap(PetState state, int step) {
        Bitmap lcd = Bitmap.createBitmap(LCD_SIZE, LCD_SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(lcd);
        Paint pxPaint = new Paint();
        pxPaint.setAntiAlias(false);
        pxPaint.setFilterBitmap(false);
        pxPaint.setDither(false);

        PetState.MonsterInstance m = state.active;

        // 1. Background
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.SECOND, (int) state.clockOffsetSeconds);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        GameDatabase.BackgroundDef bgDef = findBg(state.selectedBackgroundId);
        Bitmap bg = cachedSprites.getBackground(bgDef, hour, m.gCellPoints >= 4);
        if (bg != null) {
            c.drawBitmap(bg, new Rect(0, 0, bg.getWidth(), bg.getHeight()), new Rect(0, 0, LCD_SIZE, LCD_SIZE), pxPaint);
        } else {
            c.drawColor(Color.BLACK);
        }

        // 2. Lights off dim overlay
        if (m.lightsOff && !m.coldMode) {
            Paint dim = new Paint();
            dim.setColor(Color.argb(120, 0, 10, 28));
            c.drawRect(0, 0, LCD_SIZE, LCD_SIZE, dim);
        }

        // 3. Monster / Egg / Dead / Cold Mode
        if (m.dead) {
            Bitmap dead = cachedSprites.get((step % 2 == 0) ? "rom_ui/dead_comp_0.png" : "rom_ui/dead_comp_1.png");
            drawExact(c, dead, 24, 24, pxPaint);
        } else if (m.coldMode) {
            Bitmap pet = m.isEgg ? cachedSprites.getEgg(m.eggType) : cachedSprites.getMonsterPose(m.slug, "idle_0", false);
            drawCenteredMonster(c, pet, 48, 70, pxPaint);
            Bitmap ice = cachedSprites.get("orig_ui/cold_fridge_ice.png");
            drawExact(c, ice, 24, 24, pxPaint);
        } else if (m.isEgg) {
            Bitmap egg = cachedSprites.getEgg(m.eggType);
            int bobY = (step % 2 == 0) ? 72 : 70;
            drawCenteredMonster(c, egg, 48, bobY, pxPaint);
        } else {
            boolean asleep = m.asleep;
            int drawCenterX = asleep ? 44 : WALK_X_NORMAL[step];
            boolean faceRight = !asleep && WALK_RIGHT_NORMAL[step];
            if (!asleep && m.poopCount > 0 && drawCenterX > 52) {
                drawCenterX = 52;
            }
            String pose = asleep ? ((step % 2 == 0) ? "sleep_1" : "sleep_2")
                : ((step % 2 == 0) ? "idle_0" : "idle_1");
            Bitmap pet = cachedSprites.getMonsterPose(m.slug, pose, faceRight);
            int bounceY = (!asleep && step % 2 == 1) ? 70 : 72;
            drawCenteredMonster(c, pet, drawCenterX, bounceY, pxPaint);

            if (asleep) {
                Bitmap zzz = cachedSprites.get((step % 2 == 0) ? "fx/zzz_0.png" : "fx/zzz_1.png");
                drawExact(c, zzz, 64, 18, pxPaint);
            }
            if (m.sick && !m.dying) {
                drawExact(c, cachedSprites.get("orig_ui/sick_bubble.png"), 66, 18, pxPaint);
            }
            if (m.injured && !m.dying) {
                drawExact(c, cachedSprites.get("orig_ui/injury_skull.png"), 4, 18, pxPaint);
            }
        }

        // 4. Real ROM Poop piles (1..8)
        if (m.poopCount > 0) {
            Bitmap poop = cachedSprites.get((step % 2 == 0) ? "orig_ui/poop_0.png" : "orig_ui/poop_1.png");
            int count = Math.min(8, m.poopCount);
            for (int i = 0; i < count; i++) {
                int col = i / 4;
                int row = i % 4;
                int px = 72 - col * 20;
                int py = 54 - row * 12;
                drawExact(c, poop, px, py, pxPaint);
            }
        }

        // 5. Crisp 4x nearest-neighbor upscale (96 -> 384)
        Bitmap out = Bitmap.createBitmap(OUT_SIZE, OUT_SIZE, Bitmap.Config.ARGB_8888);
        Canvas outCanvas = new Canvas(out);
        outCanvas.drawBitmap(lcd, new Rect(0, 0, LCD_SIZE, LCD_SIZE), new Rect(0, 0, OUT_SIZE, OUT_SIZE), pxPaint);
        lcd.recycle();
        return out;
    }

    private static GameDatabase.BackgroundDef findBg(String id) {
        if (cachedDb == null || cachedDb.backgrounds.isEmpty()) return null;
        for (GameDatabase.BackgroundDef b : cachedDb.backgrounds) {
            if (b.id.equals(id)) return b;
        }
        return cachedDb.backgrounds.get(0);
    }

    private static void drawExact(Canvas c, Bitmap b, int x, int y, Paint p) {
        if (b == null) return;
        c.drawBitmap(b, x, y, p);
    }

    private static void drawCenteredMonster(Canvas c, Bitmap b, int cx, int bottomY, Paint p) {
        if (b == null) return;
        int x = cx - b.getWidth() / 2;
        int y = bottomY - b.getHeight();
        c.drawBitmap(b, x, y, p);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        int step = nextWalkStep(context);
        updateAllWidgets(context, step);
        VPetBackgroundService.startSafely(context);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        VPetBackgroundService.startSafely(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_WIDGET_STEP.equals(intent.getAction())) {
            int step = nextWalkStep(context);
            updateAllWidgets(context, step);
        }
    }
}
