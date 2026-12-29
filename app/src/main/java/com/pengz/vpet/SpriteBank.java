package com.pengz.vpet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class SpriteBank {

    private final AssetManager assets;
    private final Map<String, Bitmap> cache = new HashMap<>();
    private final Map<String, Bitmap> flippedCache = new HashMap<>();
    private final Map<String, Boolean> missingCache = new HashMap<>();

    public SpriteBank(Context ctx) {
        this.assets = ctx.getAssets();
    }

    public Bitmap get(String relPath) {
        if (relPath == null || missingCache.containsKey(relPath)) return null;
        Bitmap cached = cache.get(relPath);
        if (cached != null) return cached;
        try {
            InputStream is = assets.open(relPath);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeStream(is, null, opts);
            is.close();
            if (bmp != null) {
                if ((relPath.startsWith("monsters/") || relPath.startsWith("eggs/"))
                    && bmp.getWidth() == 36 && bmp.getHeight() == 36) {
                    bmp = expand2xDotsTo3x(bmp);
                }
                bmp.setDensity(Bitmap.DENSITY_NONE);
                cache.put(relPath, bmp);
                return bmp;
            }
        } catch (Exception ignored) {
            missingCache.put(relPath, Boolean.TRUE);
        }
        return null;
    }

    /**
     * Converts a 36x36 (2px border + 32x32 = 16x16 dots @ 2x2 px) Humulos sprite into exact 48x48
     * (16x16 dots @ 3x3 px), matching Bandai Pendulum COLOR hardware ROM 48x48 character sprites.
     */
    private static Bitmap expand2xDotsTo3x(Bitmap src36) {
        int[] inPx = new int[36 * 36];
        src36.getPixels(inPx, 0, 36, 0, 0, 36, 36);
        int[] outPx = new int[48 * 48];
        for (int dy = 0; dy < 16; dy++) {
            int sy = 2 + dy * 2;
            for (int dx = 0; dx < 16; dx++) {
                int sx = 2 + dx * 2;
                int c = inPx[sy * 36 + sx];
                int ox = dx * 3;
                int oy = dy * 3;
                for (int py = 0; py < 3; py++) {
                    int rowBase = (oy + py) * 48 + ox;
                    outPx[rowBase] = c;
                    outPx[rowBase + 1] = c;
                    outPx[rowBase + 2] = c;
                }
            }
        }
        return Bitmap.createBitmap(outPx, 48, 48, Bitmap.Config.ARGB_8888);
    }

    public Bitmap getFlipped(String relPath) {
        if (relPath == null) return null;
        Bitmap cached = flippedCache.get(relPath);
        if (cached != null) return cached;
        Bitmap src = get(relPath);
        if (src == null) return null;
        Matrix m = new Matrix();
        m.preScale(-1f, 1f);
        Bitmap flipped = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, false);
        flipped.setDensity(Bitmap.DENSITY_NONE);
        flippedCache.put(relPath, flipped);
        return flipped;
    }

    public Bitmap getMonsterPose(String slug, String pose, boolean faceRight) {
        String path = null;
        if ("idle_0".equals(pose)) {
            path = "monsters/" + slug + "_0.png";
        } else if ("idle_1".equals(pose)) {
            path = "monsters/" + slug + "_1.png";
        } else if (pose != null) {
            String poseCandidate = "poses/" + slug + "_" + pose + ".png";
            if (get(poseCandidate) != null) {
                path = poseCandidate;
            } else {
                boolean useFrame2 = "eat_1".equals(pose) || "atk".equals(pose)
                    || "happy".equals(pose) || "angry".equals(pose) || "sleep_2".equals(pose);
                path = "monsters/" + slug + (useFrame2 ? "_1.png" : "_0.png");
            }
        }
        if (path == null) path = "monsters/" + slug + "_0.png";
        return faceRight ? getFlipped(path) : get(path);
    }

    public Bitmap getProjectile(String slug, int frameIdx, boolean flyRight) {
        int f = Math.abs(frameIdx) % 2;
        String path = "projectiles/" + slug + "_" + f + ".png";
        if (get(path) == null) {
            path = "orig_ui/shot_atomic.png";
        }
        // Ripped projectiles face LEFT by default (fired from right-side player toward left enemy);
        // flip horizontally when fired from left-side enemy toward right player!
        return flyRight ? getFlipped(path) : get(path);
    }

    public Bitmap getFunctionIcon(int index, boolean lit) {
        return get("orig_ui/icon_" + index + (lit ? "_on.png" : "_off.png"));
    }

    public Bitmap getCutin(String slug) {
        Bitmap b = get("cutins/" + slug + ".png");
        if (b == null && "supermechagodzilla".equals(slug)) {
            b = get("cutins/mechagodzilla.png");
        }
        return b;
    }

    public Bitmap getEgg(String eggType) {
        String fn;
        if ("Ghidorah".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_ghidorah_0.png";
        } else if ("VirusBusters".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_vbuc_0.png";
        } else if ("NatureSpirits".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_nspc_0.png";
        } else if ("DeepSavers".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dsac_0.png";
        } else if ("NightmareSoldiers".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_nsoc_0.png";
        } else if ("WindGuardians".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_wguc_0.png";
        } else if ("MetalEmpire".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_memc_0.png";
        } else if ("SaiyuWarriors".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_swac_0.png";
        } else if ("TohoBraves".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_tbrc_0.png";
        } else if ("CelestialWalker".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_cwac_0.png";
        } else if ("AstralSentinel".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_asec_0.png";
        } else if ("DMC1".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmc1_0.png";
        } else if ("DMC2".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmc2_0.png";
        } else if ("DMC3".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmc3_0.png";
        } else if ("DMC4".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmc4_0.png";
        } else if ("DMC5".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmc5_0.png";
        } else if ("BrickGodzilla".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmgz_0.png";
        } else if ("XrosWars".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmxw_0.png";
        } else if ("MonsterHunter".equalsIgnoreCase(eggType)) {
            fn = "eggs/digitama_dmh_0.png";
        } else {
            fn = "eggs/digitama_godzilla_0.png";
        }
        return get(fn);
    }

    public Bitmap getBackground(GameDatabase.BackgroundDef bg, int hourOfDay, boolean redGCells) {
        if (bg == null) return get("bgs/bg01_day.png");
        boolean dusk = (hourOfDay >= 16 && hourOfDay < 19);
        boolean night = (hourOfDay >= 19 || hourOfDay < 6);
        String fn;
        if (redGCells && bg.erodedDay != null) {
            if (night && bg.erodedNight != null) fn = bg.erodedNight;
            else if (dusk && bg.erodedDusk != null) fn = bg.erodedDusk;
            else fn = bg.erodedDay;
        } else {
            if (night && bg.night != null) fn = bg.night;
            else if (dusk && bg.dusk != null) fn = bg.dusk;
            else fn = bg.day;
        }
        Bitmap b = get("bgs/" + fn);
        return b != null ? b : get("bgs/bg01_day.png");
    }
}
