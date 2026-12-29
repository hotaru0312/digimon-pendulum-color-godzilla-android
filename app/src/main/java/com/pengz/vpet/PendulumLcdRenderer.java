package com.pengz.vpet;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import java.util.Calendar;

/**
 * Renders the complete unified 96x96 Bandai GPCE4064B hardware TFT framebuffer of
 * Digimon Pendulum COLOR: Godzilla Edition at 1:1 native pixel resolution using
 * 100% ROM-dumped Bandai Pendulum COLOR & Godzilla Edition UI, icons (24x18), food (24x24),
 * menus (72x48 / 96x48), status meters, digits (12x24), buildings (48x48), and projectiles (24x24).
 */
public class PendulumLcdRenderer {

    public static final int LCD_SIZE = 96;

    // Circular Watch Ultra (480x480 -> 96x96 @ 5x) curved icon positions inside r=48 circle
    public static final int[] WATCH_ICON_X = {13, 27, 45, 59, 13, 27, 45, 59};
    public static final int[] WATCH_ICON_Y = {11,  2,  2, 11, 67, 76, 76, 67};

    // Standard Bandai 96x96 LCD icon positions (4 x 24x18 across top y=0 & bottom y=78)
    public static final int[] RECT_ICON_X  = { 0, 24, 48, 72,  0, 24, 48, 72};
    public static final int[] RECT_ICON_Y  = { 0,  0,  0,  0, 78, 78, 78, 78};

    private final Bitmap frameBuffer;
    private final Canvas lcdCanvas;
    private final Paint bmpPaint;
    private final Paint pxPaint;
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    private static final int INK_BLACK = Color.rgb(10, 12, 16);

    public PendulumLcdRenderer() {
        frameBuffer = Bitmap.createBitmap(LCD_SIZE, LCD_SIZE, Bitmap.Config.ARGB_8888);
        frameBuffer.setDensity(Bitmap.DENSITY_NONE);
        lcdCanvas = new Canvas(frameBuffer);

        bmpPaint = new Paint();
        bmpPaint.setAntiAlias(false);
        bmpPaint.setFilterBitmap(false);
        bmpPaint.setDither(false);

        pxPaint = new Paint();
        pxPaint.setAntiAlias(false);
        pxPaint.setStyle(Paint.Style.FILL);
    }

    public Bitmap renderFrame(VPetEngine engine, boolean roundWatch) {
        if (engine.mode == VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            lcdCanvas.drawColor(Color.BLACK);
            return frameBuffer;
        }

        Calendar cal = engine.getDeviceClock();

        // 1. Draw 96x96 Official Bandai Background 1:1 (ZERO stretching or resampling!)
        if (engine.mode == VPetEngine.ScreenMode.BOOT_SPLASH) {
            Bitmap logoBg = engine.sprites.get("bgs/bg_logo.png");
            if (logoBg != null) {
                drawBitmapExact(logoBg, 0, 0);
            } else {
                lcdCanvas.drawColor(Color.WHITE);
            }
            return frameBuffer;
        }

        Bitmap bg = engine.sprites.getBackground(
            engine.getCurrentBackgroundDef(),
            cal.get(Calendar.HOUR_OF_DAY),
            engine.isActiveRedGCells()
        );
        if (bg != null) {
            drawBitmapExact(bg, 0, 0);
        } else {
            lcdCanvas.drawColor(Color.rgb(190, 205, 220));
        }

        // 2. Render Active Screen Layer at 1:1 Native Bandai ROM Coordinates (y=18..78)
        switch (engine.mode) {
            case BOOT_SPLASH:
                break;
            case CLOCK_SET:
                renderClockSet(engine);
                break;
            case CLOCK_VIEW:
                renderClockView(engine, cal);
                break;
            case EGG_SELECT:
                renderEggSelect(engine);
                break;
            case IDLE:
                renderIdle(engine);
                break;
            case LOAD_RESET_MENU:
            case RESET_CONFIRM:
            case MENU_LIST:
            case SETTINGS_MENU:
                renderAuthenticMenu(engine);
                break;
            case HEAL_SELECT:
                renderHealSelect(engine);
                break;
            case STATS_VIEW:
                renderStatsView(engine);
                break;
            case ALBUM_LIST:
                renderAlbumList(engine);
                break;
            case ALBUM_CUTIN:
                renderAlbumCutin(engine);
                break;
            case FEED_ANIM:
                renderFeedAnim(engine);
                break;
            case REFUSE_ANIM:
                renderRefuseAnim(engine);
                break;
            case WASH_ANIM:
                renderWashAnim(engine);
                break;
            case HEAL_ANIM:
                renderHealAnim(engine);
                break;
            case TRAIN_READY:
            case BATTLE_READY:
                renderOfficialReadyBanner(engine);
                break;
            case TRAIN_COUNT:
            case BATTLE_COUNT:
                renderOfficialCountBanner(engine);
                break;
            case DMC1_TRAIN_HIGHLOW:
                renderDmc1HighLow(engine);
                break;
            case DMH_TRAIN_STOPBAR:
                renderDmhStopBar(engine);
                break;
            case DMC3_TRAIN_MASH:
                renderDmc3Mash(engine);
                break;
            case DMC4_TRAIN_STOPNUM:
                renderDmc4StopNum(engine);
                break;
            case TRAIN_PLAY:
                renderTrainPlay(engine);
                break;
            case TRAIN_RESULT:
                renderTrainResult(engine);
                break;
            case QUEST_SELECT:
                renderQuestSelect(engine);
                break;
            case QUEST_WARNING:
                drawFlashingBanner(engine, "orig_ui/banner_warning.png", "orig_ui/banner_warning_1.png");
                break;
            case QUEST_ENEMY_APPEAR:
                renderQuestEnemyAppear(engine);
                break;
            case BATTLE_START_BANNER:
                drawFlashingBanner(engine, "orig_ui/banner_battle.png", "orig_ui/banner_battle_1.png");
                break;
            case CONNECT_LINK_WAIT:
                renderConnectWait(engine);
                break;
            case CODE_ENTRY:
                renderCodeEntry(engine);
                break;
            case SIM_PARTNER_SELECT:
                renderSimPartnerSelect(engine);
                break;
            case BACKUP_SELECT:
                renderBackupSelect(engine);
                break;
            case BATTLE_CUTIN:
                renderBattleCutin(engine);
                break;
            case BATTLE_MODE_CHANGE:
                renderModeChange(engine);
                break;
            case BATTLE_PLAY:
                renderBattlePlay(engine);
                break;
            case BATTLE_RESULT:
                renderBattleResult(engine);
                break;
            case QUEST_CLEAR:
                drawFlashingBanner(engine, "orig_ui/banner_clear.png", "orig_ui/banner_clear_1.png");
                break;
            case JOGRESS_BANNER:
                drawFlashingBanner(engine, "orig_ui/banner_jogres.png", "orig_ui/banner_jogres_1.png");
                break;
            case JOGRESS_ANIM:
                renderJogressAnim(engine);
                break;
            case EVOLVE_ANIM:
                renderEvolveAnim(engine);
                break;
            case ENCOUNTER_ALERT:
                renderEncounterAlert(engine);
                break;
            case POWER_OFF_SLEEP:
                break;
        }

        // 3. Draw All 8 Genuine 24x18 Bandai ROM Function Icons Directly onto the 96x96 Framebuffer!
        drawHardwareFunctionIcons(engine, roundWatch);

        return frameBuffer;
    }

    private void drawHardwareFunctionIcons(VPetEngine engine, boolean roundWatch) {
        int[] xs = roundWatch ? WATCH_ICON_X : RECT_ICON_X;
        int[] ys = roundWatch ? WATCH_ICON_Y : RECT_ICON_Y;
        for (int i = 0; i < 8; i++) {
            boolean lit;
            if (i == 7) {
                boolean blink = ((int) (engine.animTimer * 4f)) % 2 == 0;
                lit = engine.state.active.isCallLightOn() && blink;
            } else {
                lit = (engine.selectedIcon == i);
            }
            Bitmap ic = engine.sprites.getFunctionIcon(i, lit);
            drawBitmapExact(ic, xs[i], ys[i]);
        }
    }

    private void drawFullBanner(Bitmap banner) {
        if (banner == null) return;
        if (banner.getWidth() == 96 && banner.getHeight() == 48) {
            drawBitmapExact(banner, 0, 24);
        } else {
            drawBitmapScaled(banner, 0, 24, 96, 48);
        }
    }

    private void drawFlashingBanner(VPetEngine engine, String frame0, String frame1) {
        boolean alt = ((int) (engine.animTimer * 4.5f)) % 2 == 1;
        Bitmap b = engine.sprites.get(alt ? frame1 : frame0);
        if (b == null) b = engine.sprites.get(frame0);
        drawFullBanner(b);
    }

    private void drawRomCursor(VPetEngine engine, int x, int y) {
        Bitmap cur = engine.sprites.get("orig_ui/cursor_arrow.png");
        if (cur != null) {
            drawBitmapExact(cur, x, y);
        }
    }

    private void drawRomNumber(VPetEngine engine, int value, int digits, int x, int y, boolean big, boolean padZero) {
        int v = Math.max(0, value);
        String fmt = padZero ? ("%0" + digits + "d") : ("%" + digits + "d");
        String s = String.format(fmt, v);
        if (s.length() > digits) {
            s = s.substring(s.length() - digits);
        }
        String prefix = big ? "rom_ui/dig_big_" : "rom_ui/dig_sm_";
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') {
                Bitmap d = engine.sprites.get(prefix + ch + ".png");
                drawBitmapExact(d, x + i * 12, y);
            }
        }
    }

    private void drawBitmapExact(Bitmap b, int x, int y) {
        if (b == null) return;
        lcdCanvas.drawBitmap(b, x, y, bmpPaint);
    }

    private void drawBitmapScaled(Bitmap b, int x, int y, int w, int h) {
        if (b == null) return;
        srcRect.set(0, 0, b.getWidth(), b.getHeight());
        dstRect.set(x, y, x + w, y + h);
        lcdCanvas.drawBitmap(b, srcRect, dstRect, bmpPaint);
    }

    private void drawMonsterCenteredAt(Bitmap b, int centerX, int bottomY) {
        if (b == null) return;
        int w = b.getWidth();
        int h = b.getHeight();
        lcdCanvas.drawBitmap(b, centerX - w / 2, bottomY - h, bmpPaint);
    }

    private void renderIdle(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        int tick = (int) (engine.animTimer * 2.5f);

        // Dead -> Genuine ROM Computer Screen (48x48)
        if (m.dead) {
            Bitmap comp = engine.sprites.get((tick % 2 == 0) ? "rom_ui/dead_comp_0.png" : "rom_ui/dead_comp_1.png");
            drawMonsterCenteredAt(comp, m.leftTraitedEgg ? 34 : 48, 72);
            if (m.leftTraitedEgg) {
                Bitmap egg = engine.sprites.getEgg(m.eggType);
                drawBitmapScaled(egg, 58, 36, 32, 32);
            }
            return;
        }

        // Egg wobbling before hatch
        // Cold Mode -> Genuine ROM 48x48 Refrigerator! (works for ALL stages including Eggs)
        if (m.coldMode) {
            Bitmap fridge = engine.sprites.get("orig_ui/cold_fridge.png");
            drawMonsterCenteredAt(fridge, 48, 73);
            return;
        }

        if (m.isEgg) {
            Bitmap egg = engine.sprites.getEgg(m.eggType);
            int wobbleX = ((int) (engine.animTimer * 5f) % 2 == 0) ? -2 : 2;
            drawMonsterCenteredAt(egg, 48 + wobbleX, 73);
            return;
        }

        // Lights OFF dark blanket (Bandai ROM SLEEP screen: black center band + Zzz)
        if (m.lightsOff) {
            pxPaint.setColor(Color.BLACK);
            lcdCanvas.drawRect(0, 18, 96, 78, pxPaint);
            Bitmap zzz = engine.sprites.get((tick % 2 == 0) ? "fx/zzz_0.png" : "fx/zzz_1.png");
            drawBitmapExact(zzz, 60, 24);
            Bitmap slp = engine.sprites.get("rom_ui/sleep_label.png");
            drawBitmapExact(slp, 16, 52);
            return;
        }

        String pose;
        boolean faceRight = (engine.petDir > 0);

        if (m.dying) {
            pose = (tick % 2 == 0) ? "lose" : "sick";
            faceRight = false;
        } else if (m.asleep) {
            pose = (tick % 2 == 0) ? "sleep_1" : "sleep_2";
            faceRight = false;
        } else if (m.sick || m.injured) {
            pose = (tick % 2 == 0) ? "sick" : "idle_0";
        } else {
            pose = (engine.animStep == 0) ? "idle_0" : "idle_1";
        }

        Bitmap petBmp = engine.sprites.getMonsterPose(m.slug, pose, faceRight);
        int drawCenterX = (m.asleep || m.dying) ? 46 : Math.max(24, Math.min(72, (int) engine.petX + 18));
        drawMonsterCenteredAt(petBmp, drawCenterX, 73);

        // Sleep Zzz (24x24 ROM sprite)
        if (m.asleep) {
            Bitmap zzz = engine.sprites.get((tick % 2 == 0) ? "fx/zzz_0.png" : "fx/zzz_1.png");
            drawBitmapExact(zzz, 66, 22);
        }

        // Official ROM Sickness Speech Bubble (24x24)
        if (m.sick && !m.dying) {
            drawBitmapExact(engine.sprites.get("orig_ui/sick_bubble.png"), 68, 22);
        }

        // Official ROM Injury Skull (24x24)
        if (m.injured && !m.dying) {
            drawBitmapExact(engine.sprites.get("orig_ui/injury_skull.png"), 4, 22);
        }

        // Official ROM Full-Color Coiled Poop piles (24x24, 1..8)
        if (m.poopCount > 0) {
            Bitmap poop = engine.sprites.get((tick % 2 == 0) ? "orig_ui/poop_0.png" : "orig_ui/poop_1.png");
            for (int i = 0; i < m.poopCount; i++) {
                int col = i / 4;
                int row = i % 4;
                int px = 72 - col * 20;
                int py = 54 - row * 11;
                drawBitmapExact(poop, px, py);
            }
        }

        if (m.dying) {
            PixelFont.drawCentered(lcdCanvas, "SHAKE! " + m.dyingRescueShakes + "/50", 48, 20, Color.rgb(220, 20, 45), 1, pxPaint);
        }
    }

    // --- Genuine Bandai ROM Clock View & Set ---
    private void renderClockView(VPetEngine engine, Calendar cal) {
        int h24 = cal.get(Calendar.HOUR_OF_DAY);
        int min = cal.get(Calendar.MINUTE);
        int sec = cal.get(Calendar.SECOND);

        int hDisp = h24;
        if (!engine.state.clock24Hour) {
            hDisp = h24 % 12;
            if (hDisp == 0) hDisp = 12;
        }
        drawRomNumber(engine, hDisp, 2, 6, 24, true, !engine.state.clock24Hour ? false : true);
        drawBitmapExact(engine.sprites.get("rom_ui/clock_colon.png"), 31, 24);
        drawRomNumber(engine, min, 2, 41, 24, true, true);
        drawRomNumber(engine, sec, 2, 69, 24, false, true);

        if (engine.state.clock24Hour) {
            PixelFont.draw(lcdCanvas, "24H", 10, 53, INK_BLACK, 2, pxPaint);
        } else {
            Bitmap ampm = engine.sprites.get((h24 >= 12) ? "rom_ui/clock_pm.png" : "rom_ui/clock_am.png");
            drawBitmapExact(ampm, 0, 48);
        }
        drawBitmapExact(engine.sprites.get("rom_ui/clock_set.png"), 48, 48);
    }

    private void renderClockSet(VPetEngine engine) {
        int h24 = engine.editHour;
        int hDisp = engine.state.clock24Hour ? h24 : ((h24 % 12 == 0) ? 12 : (h24 % 12));
        drawRomNumber(engine, hDisp, 2, 6, 24, true, true);
        drawBitmapExact(engine.sprites.get("rom_ui/clock_colon.png"), 31, 24);
        drawRomNumber(engine, engine.editMinute, 2, 41, 24, true, true);
        drawRomNumber(engine, 0, 2, 69, 24, false, true);

        if (engine.state.clock24Hour) {
            PixelFont.draw(lcdCanvas, "24H", 10, 53, INK_BLACK, 2, pxPaint);
        } else {
            Bitmap ampm = engine.sprites.get((h24 >= 12) ? "rom_ui/clock_pm.png" : "rom_ui/clock_am.png");
            drawBitmapExact(ampm, 0, 48);
        }
        boolean blink = ((int) (engine.animTimer * 3f)) % 2 == 0;
        if (blink) {
            drawBitmapExact(engine.sprites.get("rom_ui/clock_set.png"), 48, 48);
        }
    }

    private void renderEggSelect(VPetEngine engine) {
        String eggType;
        String label;
        if (engine.eggCursor == 1) {
            eggType = "VirusBusters";
            label = "ZERO";
        } else if (engine.eggCursor == 2) {
            eggType = "NatureSpirits";
            label = "NSP";
        } else if (engine.eggCursor == 3) {
            eggType = "DeepSavers";
            label = "DSA";
        } else if (engine.eggCursor == 4) {
            eggType = "NightmareSoldiers";
            label = "NSO";
        } else if (engine.eggCursor == 5) {
            eggType = "WindGuardians";
            label = "WGU";
        } else if (engine.eggCursor == 6) {
            eggType = "MetalEmpire";
            label = "MEM";
        } else if (engine.eggCursor == 7) {
            eggType = "SaiyuWarriors";
            label = "SWA";
        } else if (engine.eggCursor == 8) {
            eggType = "TohoBraves";
            label = "TBR";
        } else if (engine.eggCursor == 9) {
            eggType = "CelestialWalker";
            label = "CWA";
        } else if (engine.eggCursor == 10) {
            eggType = "AstralSentinel";
            label = "ASE";
        } else if (engine.eggCursor == 11) {
            eggType = "DMC1";
            label = "DMC1";
        } else if (engine.eggCursor == 12) {
            eggType = "DMC2";
            label = "DMC2";
        } else if (engine.eggCursor == 13) {
            eggType = "DMC3";
            label = "DMC3";
        } else if (engine.eggCursor == 14) {
            eggType = "DMC4";
            label = "DMC4";
        } else if (engine.eggCursor == 15) {
            eggType = "DMC5";
            label = "DMC5";
        } else if (engine.eggCursor == 16) {
            eggType = "BrickGodzilla";
            label = "DMGZ";
        } else if (engine.eggCursor == 17) {
            eggType = "XrosWars";
            label = "XROS";
        } else if (engine.eggCursor == 18) {
            eggType = "MonsterHunter";
            label = "MH20";
        } else if (engine.eggCursor == 19 && engine.state.ghidorahEggUnlocked) {
            eggType = "Ghidorah";
            label = "GHID";
        } else {
            eggType = "Godzilla";
            label = "GZ";
        }
        Bitmap egg = engine.sprites.getEgg(eggType);
        drawMonsterCenteredAt(egg, 28, 72);
        PixelFont.drawCentered(lcdCanvas, label, 68, 28, INK_BLACK, 1, pxPaint);
        drawRomCursor(engine, 44, 46);
        drawRomNumber(engine, engine.eggCursor + 1, 2, 64, 48, true, false);
    }

    private void renderDmc3Mash(VPetEngine engine) {
        Bitmap spr = engine.sprites.getMonsterPose(engine.state.active.slug, "idle_0", false);
        drawMonsterCenteredAt(spr, 28, 73);
        PixelFont.drawCentered(lcdCanvas, "MASH!", 68, 22, INK_BLACK, 1, pxPaint);
        int bx = 62, by = 32, bw = 12, bh = 38;
        pxPaint.setColor(INK_BLACK);
        lcdCanvas.drawRect(bx - 1, by - 1, bx + bw + 1, by + bh + 1, pxPaint);
        pxPaint.setColor(Color.rgb(225, 230, 215));
        lcdCanvas.drawRect(bx, by, bx + bw, by + bh, pxPaint);
        int fillH = Math.max(0, Math.min(bh, (int) ((engine.dmc3MashPower / 100f) * bh)));
        pxPaint.setColor(engine.dmc3MashPower >= 80 ? Color.rgb(220, 40, 20) : INK_BLACK);
        lcdCanvas.drawRect(bx, by + bh - fillH, bx + bw, by + bh, pxPaint);
    }

    private void renderDmc4StopNum(VPetEngine engine) {
        Bitmap spr = engine.sprites.getMonsterPose(engine.state.active.slug, "idle_0", false);
        drawMonsterCenteredAt(spr, 26, 73);
        PixelFont.drawCentered(lcdCanvas, "STOP!", 68, 24, INK_BLACK, 1, pxPaint);
        PixelFont.drawCentered(lcdCanvas, "100", 68, 36, Color.rgb(220, 40, 20), 1, pxPaint);
        int val = Math.min(100, Math.max(0, Math.round(engine.dmc4Counter)));
        drawRomNumber(engine, val, 3, 52, 50, true, true);
    }

    private void renderDmc1HighLow(VPetEngine engine) {
        // Top row: 5 round progress pips using official ROM O / X badges
        Bitmap hitO = engine.sprites.get("rom_ui/hit_o.png");
        Bitmap hitX = engine.sprites.get("rom_ui/hit_x.png");
        for (int i = 0; i < 5; i++) {
            int px = 12 + i * 15;
            int res = engine.dmc1Results[i];
            if (res == 1 && hitO != null) {
                drawBitmapScaled(hitO, px, 20, 12, 12);
            } else if (res == 0 && hitX != null) {
                drawBitmapScaled(hitX, px, 20, 12, 12);
            } else {
                pxPaint.setColor(i == engine.dmc1Round ? Color.rgb(250, 200, 30) : Color.rgb(160, 170, 180));
                lcdCanvas.drawRect(px + 2, 22, px + 10, 30, pxPaint);
            }
        }
        // Left: compact sparring partner (never overlaps center buttons!)
        String oppSlug = "dmgz".equals(engine.getActiveVersion()) ? "dmgz_agu" : "dmc1_agu";
        Bitmap opp = engine.sprites.getMonsterPose(oppSlug, "idle_0", true);
        if (opp != null) {
            int os = Math.min(26, Math.max(opp.getWidth(), opp.getHeight()));
            drawBitmapScaled(opp, 3, 68 - os, os, os);
        }
        // Right: player Digimon (compact if huge)
        Bitmap spr = engine.sprites.getMonsterPose(engine.state.active.slug, "idle_0", false);
        if (spr != null) {
            int ps = Math.min(26, Math.max(spr.getWidth(), spr.getHeight()));
            drawBitmapScaled(spr, 93 - ps, 68 - ps, ps, ps);
        }
        // Center: crisp tappable A:HI (top) and B:LO (bottom) pill buttons
        pxPaint.setColor(engine.dmc1LastChoice == 0 ? Color.rgb(220, 45, 35) : Color.argb(215, 25, 30, 40));
        lcdCanvas.drawRect(32, 34, 64, 46, pxPaint);
        PixelFont.drawCentered(lcdCanvas, "A:HI", 48, 36, Color.WHITE, 1, pxPaint);

        pxPaint.setColor(engine.dmc1LastChoice == 1 ? Color.rgb(220, 45, 35) : Color.argb(215, 25, 30, 40));
        lcdCanvas.drawRect(32, 49, 64, 61, pxPaint);
        PixelFont.drawCentered(lcdCanvas, "B:LO", 48, 51, Color.WHITE, 1, pxPaint);

        if (engine.dmc1LastHit == 1) {
            PixelFont.drawCentered(lcdCanvas, "HIT!", 48, 65, Color.rgb(220, 40, 20), 1, pxPaint);
        } else if (engine.dmc1LastHit == 0) {
            PixelFont.drawCentered(lcdCanvas, "MISS", 48, 65, INK_BLACK, 1, pxPaint);
        } else {
            PixelFont.drawCentered(lcdCanvas, "3/5 WIN", 48, 65, INK_BLACK, 1, pxPaint);
        }
    }

    private void renderDmhStopBar(VPetEngine engine) {
        Bitmap spr = engine.sprites.getMonsterPose(engine.state.active.slug, "idle_0", false);
        drawMonsterCenteredAt(spr, 28, 73);
        PixelFont.drawCentered(lcdCanvas, "STOP!", 68, 22, INK_BLACK, 1, pxPaint);
        // Vertical 0..100 oscillating power bar on right side
        int bx = 62, by = 32, bw = 12, bh = 38;
        pxPaint.setColor(INK_BLACK);
        lcdCanvas.drawRect(bx - 1, by - 1, bx + bw + 1, by + bh + 1, pxPaint);
        pxPaint.setColor(Color.rgb(225, 230, 215));
        lcdCanvas.drawRect(bx, by, bx + bw, by + bh, pxPaint);
        // Sweet spot (>=82%) at top in red/gold
        int sweetH = (int) (bh * 0.18f);
        pxPaint.setColor(Color.rgb(255, 190, 40));
        lcdCanvas.drawRect(bx, by, bx + bw, by + sweetH, pxPaint);
        // Current fill
        int fillH = Math.max(0, Math.min(bh, (int) ((engine.dmhBarValue / 100f) * bh)));
        pxPaint.setColor(engine.dmhBarValue >= 82f ? Color.rgb(220, 40, 20) : INK_BLACK);
        lcdCanvas.drawRect(bx, by + bh - fillH, bx + bw, by + bh, pxPaint);
    }

    // --- Genuine Bandai ROM Over-Background Submenus ---
    private void renderAuthenticMenu(VPetEngine engine) {
        String id = engine.menuId;
        int cur = engine.menuCursor;

        if ("STATUS_ROOT".equals(id)) {
            drawRomCursor(engine, 0, cur == 0 ? 24 : 48);
            drawBitmapExact(engine.sprites.get("rom_ui/menu_status_album.png"), 24, 24);
            return;
        }
        if ("FOOD_ROOT".equals(id)) {
            boolean gzFood = useGodzillaFood(engine);
            drawRomCursor(engine, 12, cur == 0 ? 24 : 48);
            drawBitmapExact(engine.sprites.get(gzFood ? "orig_ui/food_meat.png" : "orig_ui/food_digimon_meat.png"), 42, 24);
            drawBitmapExact(engine.sprites.get(gzFood ? "orig_ui/food_protein.png" : "orig_ui/food_digimon_protein.png"), 42, 48);
            return;
        }
        if ("BATTLE_ROOT".equals(id)) {
            drawBitmapExact(engine.sprites.get(cur == 0 ? "rom_ui/menu_battle_0.png" : "rom_ui/menu_battle_1.png"), 0, 24);
            return;
        }
        if ("BATTLE_SUB".equals(id)) {
            drawBitmapExact(engine.sprites.get(cur == 0 ? "rom_ui/menu_quest_0.png" : "rom_ui/menu_quest_1.png"), 0, 24);
            return;
        }
        if ("CONNECT_SUB".equals(id)) {
            drawBitmapExact(engine.sprites.get(cur == 0 ? "rom_ui/menu_connect_0.png" : "rom_ui/menu_connect_1.png"), 0, 24);
            return;
        }
        if ("JOGRESS_SUB".equals(id)) {
            drawBitmapExact(engine.sprites.get(cur == 0 ? "rom_ui/menu_jogres_0.png" : "rom_ui/menu_jogres_1.png"), 0, 24);
            return;
        }
        if ("SLEEP_ROOT".equals(id)) {
            if (cur < 2) {
                drawRomCursor(engine, 0, cur == 0 ? 24 : 48);
                drawBitmapExact(engine.sprites.get("rom_ui/menu_light_cold.png"), 24, 24);
            } else {
                drawRomCursor(engine, 0, cur == 2 ? 24 : 48);
                PixelFont.draw(lcdCanvas, "CHANGE", 24, 28, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, "DEL", 24, 52, INK_BLACK, 2, pxPaint);
            }
            return;
        }
        if ("LOAD_RESET".equals(id)) {
            drawRomCursor(engine, 0, cur == 0 ? 24 : 48);
            drawBitmapExact(engine.sprites.get("rom_ui/menu_load_reset.png"), 24, 24);
            return;
        }
        if (engine.mode == VPetEngine.ScreenMode.RESET_CONFIRM) {
            // menuItems is {"OK", "NG"}; rom_ui/menu_ok_ng.png has OK on top (y=24), NG on bottom (y=48)
            drawRomCursor(engine, 0, cur == 0 ? 24 : 48);
            drawBitmapExact(engine.sprites.get("rom_ui/menu_ok_ng.png"), 24, 24);
            return;
        }

        // Generic fallback for extended settings / wifi / offline code submenus
        String[] items = engine.menuItems;
        if (items.length == 0) return;
        int pageSize = (items.length <= 2) ? 2 : 3;
        int pageStart = (cur / pageSize) * pageSize;
        int rowSpacing = (pageSize == 2) ? 24 : 18;
        int startY = (pageSize == 2) ? 24 : 21;

        for (int vi = 0; vi < pageSize && (pageStart + vi) < items.length; vi++) {
            int idx = pageStart + vi;
            int ry = startY + vi * rowSpacing;
            if (idx == cur) {
                drawBitmapScaled(engine.sprites.get("orig_ui/cursor_arrow.png"), 0, ry, 16, 16);
            }
            String label = items[idx];
            int scale = (label.length() <= 7 && pageSize == 2) ? 2 : 1;
            PixelFont.draw(lcdCanvas, label, 18, (scale == 2) ? (ry + 4) : (ry + 5), INK_BLACK, scale, pxPaint);
        }
    }

    private void renderHealSelect(VPetEngine engine) {
        drawRomCursor(engine, 0, engine.healCursor == 0 ? 24 : 48);
        drawBitmapExact(engine.sprites.get("rom_ui/menu_heal.png"), 24, 24);
    }

    // --- Genuine Bandai ROM 7-Page Status Screens ---
    private void renderStatsView(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        GameDatabase.MonsterDef def = engine.getActiveDef();

        String av = engine.getActiveVersion();
        int page = engine.statsPage % engine.getStatsPageCount();
        if (!"gz".equals(av)) {
            if (page == 4) {
                // Non-GZ Effort hearts + raw training count (00..99) right after COND/MOOD
                drawBitmapExact(engine.sprites.get("rom_ui/stat_effort.png"), 0, 24);
                drawRomNumber(engine, Math.min(99, m.stageTrainings), 2, 72, 24, false, true);
                drawRomHearts(engine, Math.min(4, m.stageTrainings / 4));
                return;
            }
            if (page > 4) {
                page -= 1; // 5->4(DP), 6->5(B/J), 7->6(Win%)
            }
        }

        switch (page) {
            case 0: {
                int days = (int) Math.min(99L, m.ageSeconds / 86400L);
                drawBitmapExact(engine.sprites.get("rom_ui/stat_scale.png"), 0, 24);
                drawRomNumber(engine, days, 2, 42, 24, true, false);
                drawRomNumber(engine, m.weight, 2, 42, 48, true, false);
                drawBitmapExact(engine.sprites.get("rom_ui/stat_yr_g.png"), 72, 24);
                break;
            }
            case 1: {
                drawBitmapExact(engine.sprites.get("rom_ui/stat_hungry.png"), 0, 24);
                drawRomHearts(engine, m.hunger);
                break;
            }
            case 2: {
                drawBitmapExact(engine.sprites.get("rom_ui/stat_strength.png"), 0, 24);
                drawRomHearts(engine, m.strength);
                break;
            }
            case 3: {
                if ("cwac".equals(av) || "asec".equals(av)) {
                    int maxMood = Math.max(5, def.conditionHearts);
                    int remMood = Math.max(0, maxMood - m.careMistakes);
                    PixelFont.draw(lcdCanvas, "MOOD", 6, 28, INK_BLACK, 2, pxPaint);
                    Bitmap full = engine.sprites.get("rom_ui/heart_full.png");
                    Bitmap empty = engine.sprites.get("rom_ui/heart_empty.png");
                    for (int i = 0; i < 5; i++) {
                        drawBitmapScaled((i < remMood) ? full : empty, 3 + i * 18, 50, 18, 18);
                    }
                } else if (engine.isActiveZeroVb()) {
                    int remCond = Math.max(0, def.conditionHearts - m.careMistakes);
                    PixelFont.draw(lcdCanvas, "COND", 6, 28, INK_BLACK, 2, pxPaint);
                    drawRomHearts(engine, Math.min(4, remCond));
                } else {
                    int visG = engine.getActiveVisibleGCells();
                    boolean red = GameDatabase.isRedGCells(visG);
                    drawBitmapExact(engine.sprites.get("rom_ui/stat_gcells.png"), 0, 24);
                    drawRomMeter(engine, visG, red);
                }
                break;
            }
            case 4: {
                drawBitmapExact(engine.sprites.get("rom_ui/stat_dp.png"), 1, 24);
                drawRomNumber(engine, m.dp, 2, 30, 24, false, true);
                drawBitmapExact(engine.sprites.get("rom_ui/stat_slash.png"), 55, 24);
                drawRomNumber(engine, def.dp, 2, 71, 24, false, true);
                int filledTicks = (def.dp > 0) ? Math.round((14f * m.dp) / def.dp) : 0;
                drawRomMeter(engine, filledTicks, false);
                break;
            }
            case 5: {
                drawBitmapExact(engine.sprites.get("rom_ui/char_b.png"), 0, 36);
                drawBitmapExact(engine.sprites.get(def.canBattle ? "rom_ui/char_o.png" : "rom_ui/char_x.png"), 24, 36);
                drawBitmapExact(engine.sprites.get("rom_ui/char_j.png"), 48, 36);
                drawBitmapExact(engine.sprites.get(def.canJogress ? "rom_ui/char_o.png" : "rom_ui/char_x.png"), 72, 36);
                break;
            }
            case 6: {
                drawRomNumber(engine, m.lifetimeWins, 3, 8, 24, false, false);
                drawBitmapExact(engine.sprites.get("rom_ui/stat_slash.png"), 44, 24);
                drawRomNumber(engine, m.lifetimeBattles, 3, 58, 24, false, false);
                drawRomNumber(engine, m.getWinRatioPercent(), 3, 24, 48, true, false);
                drawBitmapExact(engine.sprites.get("rom_ui/char_pct.png"), 64, 48);
                break;
            }
        }
    }

    private void drawRomHearts(VPetEngine engine, int filledCount) {
        Bitmap full = engine.sprites.get("rom_ui/heart_full.png");
        Bitmap empty = engine.sprites.get("rom_ui/heart_empty.png");
        for (int i = 0; i < 4; i++) {
            drawBitmapExact((i < filledCount) ? full : empty, i * 24, 48);
        }
    }

    private void drawRomMeter(VPetEngine engine, int filledTicks, boolean red) {
        drawBitmapExact(engine.sprites.get("rom_ui/meter_top.png"), 0, 48);
        Bitmap tick = engine.sprites.get(red ? "rom_ui/tick_red.png" : "rom_ui/tick_blue.png");
        for (int i = 0; i < Math.min(14, filledTicks); i++) {
            drawBitmapExact(tick, 6 + i * 6, 54);
        }
        drawBitmapExact(engine.sprites.get("rom_ui/meter_bot.png"), 0, 66);
    }

    // --- Genuine Bandai ROM Album Screen ---
    private void renderAlbumList(VPetEngine engine) {
        if (engine.albumSlugs.isEmpty()) return;
        int idx = Math.min(engine.albumIndex, engine.albumSlugs.size() - 1);
        String slug = engine.albumSlugs.get(idx);
        GameDatabase.MonsterDef d = engine.db.monsters.get(slug);
        int dispNum = (idx < engine.albumSlots.size()) ? engine.albumSlots.get(idx) : (idx + 1);
        boolean unlocked = (d != null && engine.state.unlockedSlugs.contains(d.slug));

        if (unlocked && d != null) {
            int tick = (int) (engine.animTimer * 2.5f);
            Bitmap spr = engine.sprites.getMonsterPose(d.slug, (tick % 2 == 0) ? "idle_0" : "idle_1", false);
            drawMonsterCenteredAt(spr, 26, 73);
        } else {
            drawMonsterCenteredAt(engine.sprites.get("rom_ui/album_locked.png"), 26, 73);
        }
        drawRomCursor(engine, 52, 24);
        drawRomNumber(engine, dispNum, 2, 68, 48, true, true);
    }

    private void renderAlbumCutin(VPetEngine engine) {
        if (engine.albumSlugs.isEmpty()) return;
        int idx = Math.min(engine.albumIndex, engine.albumSlugs.size() - 1);
        GameDatabase.MonsterDef d = engine.db.monsters.get(engine.albumSlugs.get(idx));
        if (d == null) return;
        drawCutinBanner(engine, d.slug, engine.animTimer);
    }

    private void drawCutinBanner(VPetEngine engine, String slug, float t) {
        Bitmap cut = engine.sprites.getCutin(slug);
        if (cut != null) {
            int slideX = (t < 0.22f) ? (int) ((1f - t / 0.22f) * 48f) : 0;
            drawBitmapScaled(cut, slideX, 24, 96, 48);
        }
    }

    private boolean useGodzillaFood(VPetEngine engine) {
        String v = engine.getActiveVersion();
        return "gz".equals(v) || "dmgz".equals(v);
    }

    // --- Genuine 4-Frame ROM Eating Animation ---
    private void renderFeedAnim(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        int phase = Math.min(3, (int) (engine.animTimer / 0.50f));
        String pose = (phase % 2 == 0) ? "eat_1" : "eat_2";
        Bitmap petBmp = engine.sprites.getMonsterPose(m.slug, pose, false);
        drawMonsterCenteredAt(petBmp, 62, 73);

        boolean gzFood = useGodzillaFood(engine);
        String asset = null;
        if (engine.feedingMeat) {
            if (gzFood) {
                if (phase == 0) asset = "orig_ui/food_meat.png";
                else if (phase == 1) asset = "orig_ui/food_meat_half.png";
                else if (phase == 2) asset = "orig_ui/food_meat_bite2.png";
                else asset = "orig_ui/food_meat_bone.png";
            } else {
                if (phase == 0) asset = "orig_ui/food_digimon_meat.png";
                else if (phase == 1) asset = "orig_ui/food_digimon_meat_half.png";
                else if (phase == 2) asset = "orig_ui/food_digimon_meat_bite2.png";
                else asset = "orig_ui/food_digimon_meat_bone.png";
            }
        } else {
            if (gzFood) {
                if (phase == 0) asset = "orig_ui/food_protein.png";
                else if (phase == 1) asset = "orig_ui/food_protein_half.png";
                else if (phase == 2) asset = "orig_ui/food_protein_bite2.png";
            } else {
                if (phase == 0) asset = "orig_ui/food_digimon_protein.png";
                else if (phase == 1) asset = "orig_ui/food_digimon_protein_half.png";
                else if (phase == 2) asset = "orig_ui/food_digimon_protein_bite2.png";
            }
        }
        if (asset != null) {
            drawBitmapExact(engine.sprites.get(asset), 10, 46);
        }
    }

    private void renderRefuseAnim(VPetEngine engine) {
        int flip = ((int) (engine.animTimer * 7f)) % 2;
        Bitmap petBmp = engine.sprites.getMonsterPose(engine.state.active.slug, "refuse", flip == 1);
        drawMonsterCenteredAt(petBmp, 48, 73);
    }

    private void renderWashAnim(VPetEngine engine) {
        renderIdle(engine);
        float progress = Math.min(1f, engine.animTimer / 1.3f);
        int waveX = 96 - (int) (progress * 116f);
        Bitmap wave = engine.sprites.get("orig_ui/flush_wave.png");
        drawBitmapExact(wave, waveX, 24);
    }

    private void renderHealAnim(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 4f);
        Bitmap petBmp = engine.sprites.getMonsterPose(engine.state.active.slug, (tick % 2 == 0) ? "happy" : "idle_1", false);
        drawMonsterCenteredAt(petBmp, 46, 73);
        drawBitmapExact(engine.sprites.get("orig_ui/happy_sun.png"), 68, 22);
    }

    // --- Genuine Bandai ROM Training & Pendulum Shake Screens ---
    private void renderOfficialReadyBanner(VPetEngine engine) {
        String fn = "orig_ui/banner_ready_yellow.png";
        if (engine.targetShakeColor == GameDatabase.COLOR_BLUE) fn = "orig_ui/banner_ready_blue.png";
        else if (engine.targetShakeColor == GameDatabase.COLOR_RED) fn = "orig_ui/banner_ready_red.png";
        drawFullBanner(engine.sprites.get(fn));
    }

    private void renderOfficialCountBanner(VPetEngine engine) {
        int curCol = GameDatabase.getShakeCurrentColor(engine.shakeCount);
        String fn = "orig_ui/banner_count_neutral.png";
        if (curCol == GameDatabase.COLOR_BLUE) fn = "orig_ui/banner_count_blue.png";
        else if (curCol == GameDatabase.COLOR_YELLOW) fn = "orig_ui/banner_count_yellow.png";
        else if (curCol == GameDatabase.COLOR_RED) fn = "orig_ui/banner_count_red.png";
        drawFullBanner(engine.sprites.get(fn));

        // Crisp 2-digit live count pill at bottom of COUNT! banner so player sees exact shake/tap count
        int tgtRgb = (engine.targetShakeColor == GameDatabase.COLOR_BLUE) ? Color.rgb(45, 130, 255)
            : (engine.targetShakeColor == GameDatabase.COLOR_RED ? Color.rgb(240, 55, 68) : Color.rgb(250, 220, 25));
        pxPaint.setColor(Color.argb(215, 10, 14, 20));
        lcdCanvas.drawRect(30, 64, 66, 75, pxPaint);
        pxPaint.setColor(tgtRgb);
        lcdCanvas.drawRect(33, 67, 38, 72, pxPaint);
        PixelFont.draw(lcdCanvas, String.format("%02d", engine.shakeCount), 43, 66,
            (curCol == engine.targetShakeColor) ? tgtRgb : Color.WHITE, 1, pxPaint);
    }

    private void drawRomHpPillar(VPetEngine engine, int x, int hpSegments) {
        Bitmap blueSeg = engine.sprites.get("rom_ui/hp_blue.png");
        for (int i = 0; i < 3; i++) {
            int segY = 56 - i * 16;
            if (i < hpSegments && blueSeg != null) {
                drawBitmapExact(blueSeg, x, segY);
            } else {
                pxPaint.setColor(Color.rgb(150, 165, 190));
                lcdCanvas.drawRect(x + 3, segY + 1, x + 9, segY + 14, pxPaint);
            }
        }
    }

    private void renderTrainPlay(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        float t = engine.animTimer;
        int pFrame = ((int) (t * 8f)) % 2;
        Bitmap proj = engine.sprites.getProjectile(m.slug, pFrame, false);

        if (t < 1.15f) {
            drawRomHpPillar(engine, 84, 3);
            Bitmap petBmp = engine.sprites.getMonsterPose(m.slug, "atk", false);
            drawMonsterCenteredAt(petBmp, 60, 73);

            if (engine.anguirusAssist && "gz".equals(engine.getActiveVersion())) {
                Bitmap ang = engine.sprites.get("monsters/anguirus_" + pFrame + ".png");
                drawMonsterCenteredAt(ang, 32, 74);
            }

            int ox = 38 - (int) ((t / 1.15f) * 34f);
            lcdCanvas.save();
            lcdCanvas.clipRect(0, 18, 96, 78);
            if (engine.computedSuperHits >= 1) {
                drawBitmapExact(proj, ox, 25);
                drawBitmapExact(proj, ox, 47);
            } else {
                drawBitmapExact(proj, ox, 36);
            }
            lcdCanvas.restore();
        } else {
            if (useGodzillaFood(engine)) {
                String bldgAsset = "orig_ui/train_building.png";
                if (t > 1.75f && engine.computedSuperHits >= 3) {
                    bldgAsset = "orig_ui/train_building_broken.png";
                } else if (t > 1.55f && engine.computedSuperHits >= 1) {
                    bldgAsset = "orig_ui/train_building_mid.png";
                }
                drawMonsterCenteredAt(engine.sprites.get(bldgAsset), 38, 73);
            } else {
                String v = engine.getActiveVersion();
                String dummySlug = "dmc1_agu";
                if ("dmc2".equals(v)) dummySlug = "dmc2_gabu";
                else if ("dmc3".equals(v)) dummySlug = "dmc3_pata";
                else if ("dmc4".equals(v)) dummySlug = "dmc4_piyo";
                else if ("dmc5".equals(v)) dummySlug = "dmc5_gazi";
                else if ("dmxw".equals(v)) dummySlug = "dmxw_shout";
                else if ("dmh".equals(v)) dummySlug = "dmh_rathalos";
                else if ("vbuc".equals(v)) dummySlug = "vb_agu";
                else if ("nspc".equals(v)) dummySlug = "nsp_tento";
                else if ("dsac".equals(v)) dummySlug = "dsa_goma";
                else if ("nsoc".equals(v)) dummySlug = "nso_baku";
                else if ("wguc".equals(v)) dummySlug = "wgu_piyo";
                else if ("memc".equals(v)) dummySlug = "mem_toyagu";
                else if ("swac".equals(v)) dummySlug = "swa_kaka";
                else if ("tbrc".equals(v)) dummySlug = "tbr_wanko";
                else if ("cwac".equals(v)) dummySlug = "cwa_corona";
                else if ("asec".equals(v)) dummySlug = "ase_luna";
                boolean knocked = (t > 1.55f && engine.computedSuperHits >= 1);
                Bitmap dummy = engine.sprites.getMonsterPose(dummySlug, knocked ? "lose" : "idle_0", true);
                drawMonsterCenteredAt(dummy, 38, 73);
            }

            if (t <= 1.65f) {
                int ox = 72 - (int) (((t - 1.15f) / 0.50f) * 32f);
                lcdCanvas.save();
                lcdCanvas.clipRect(0, 18, 96, 78);
                drawBitmapExact(proj, ox, 26);
                if (engine.computedSuperHits >= 1) {
                    drawBitmapExact(proj, ox, 48);
                }
                lcdCanvas.restore();
            } else if (t < 1.95f && engine.computedSuperHits >= 1) {
                drawFlashingBanner(engine, "orig_ui/banner_hit_skull.png", "orig_ui/banner_hit_skull_1.png");
            }
        }
    }

    private void renderTrainResult(VPetEngine engine) {
        if (engine.isActiveBrickColor()) {
            boolean win = engine.computedSuperHits >= 3;
            Bitmap spr = engine.sprites.getMonsterPose(engine.state.active.slug, win ? "happy" : "lose", false);
            drawMonsterCenteredAt(spr, 32, 72);
            if (win) {
                Bitmap ok = engine.sprites.get("rom_ui/icon_ok_badge.png");
                if (ok != null) drawBitmapScaled(ok, 56, 26, 26, 26);
                PixelFont.drawCentered(lcdCanvas, "WIN!", 69, 56, Color.rgb(220, 40, 20), 1, pxPaint);
            } else {
                Bitmap x = engine.sprites.get("rom_ui/hit_x.png");
                if (x != null) drawBitmapScaled(x, 58, 28, 22, 22);
                PixelFont.drawCentered(lcdCanvas, "MISS", 69, 56, INK_BLACK, 1, pxPaint);
            }
            return;
        }
        if (engine.computedSuperHits >= 5) {
            drawFullBanner(engine.sprites.get("orig_ui/banner_megahit.png"));
        } else {
            drawBitmapExact(engine.sprites.get("rom_ui/lbl_super_hit.png"), 0, 24);
            Bitmap proj = engine.sprites.getProjectile(engine.state.active.slug, 0, false);
            drawBitmapExact(proj, 10, 48);
            drawBitmapExact(engine.sprites.get("rom_ui/lbl_mul_x.png"), 40, 48);
            drawRomNumber(engine, engine.computedSuperHits, 1, 68, 48, true, false);
        }
    }

    private void renderQuestSelect(VPetEngine engine) {
        java.util.List<GameDatabase.QuestStage> qList = engine.getActiveQuestList();
        GameDatabase.QuestStage qs = qList.get(Math.min(engine.questIndex, qList.size() - 1));
        drawBitmapExact(engine.sprites.get("rom_ui/lbl_stage.png"), 0, 24);
        String tok = qs.stageLabel.replace("Stage", "").trim().toUpperCase();
        if ("F".equals(tok)) {
            drawBitmapExact(engine.sprites.get("rom_ui/dig_f.png"), 38, 48);
        } else if (tok.matches("\\d+")) {
            drawRomNumber(engine, Integer.parseInt(tok), 2, 32, 48, true, false);
        } else {
            PixelFont.drawCentered(lcdCanvas, "OM", 44, 53, INK_BLACK, 2, pxPaint);
        }
        drawRomCursor(engine, 68, 48);
    }

    private void renderQuestEnemyAppear(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 2.5f);
        Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, (tick % 2 == 0) ? "idle_0" : "idle_1", true);
        drawMonsterCenteredAt(eBmp, 32, 73);
    }

    private void renderConnectWait(VPetEngine engine) {
        drawFlashingBanner(engine, "orig_ui/banner_battle.png", "orig_ui/banner_battle_1.png");
    }

    private void renderCodeEntry(VPetEngine engine) {
        PixelFont.drawCentered(lcdCanvas, "ID:" + engine.myOfflineCode, 48, 21, INK_BLACK, 1, pxPaint);
        for (int i = 0; i < 4; i++) {
            int dx = 12 + i * 19;
            if (i == engine.codeCursor) {
                pxPaint.setColor(Color.rgb(255, 205, 45));
                lcdCanvas.drawRect(dx - 2, 33, dx + 12, 51, pxPaint);
            }
            PixelFont.draw(lcdCanvas, String.format("%X", engine.codeDigits[i]), dx, 36, INK_BLACK, 2, pxPaint);
        }
        pxPaint.setColor(INK_BLACK);
        lcdCanvas.drawRect(30, 56, 66, 70, pxPaint);
        PixelFont.drawCentered(lcdCanvas, "OK", 48, 58, Color.WHITE, 2, pxPaint);
    }

    private void renderSimPartnerSelect(VPetEngine engine) {
        String slug = engine.simPartnerSlugs.get(engine.simPartnerCursor);
        String dispSlug = "EXTERNAL_PENC".equals(slug) ? "agu" : slug;
        Bitmap spr = engine.sprites.getMonsterPose(dispSlug, "idle_0", false);
        drawMonsterCenteredAt(spr, 26, 73);
        drawRomCursor(engine, 52, 24);
        drawRomNumber(engine, engine.simPartnerCursor + 1, 2, 68, 48, true, true);
    }

    private void renderBackupSelect(VPetEngine engine) {
        String title = (engine.backupPickerPurpose == 1) ? "VS"
            : (engine.backupPickerPurpose == 2 ? "JOG"
            : (engine.backupPickerPurpose == 3 ? "DEL" : "SWAP"));
        int count = engine.state.backupSlots.size();
        int cur = engine.backupPickerCursor;
        PixelFont.drawCentered(lcdCanvas, title, 68, 22, INK_BLACK, 1, pxPaint);
        drawRomCursor(engine, 46, 36);
        if (cur >= 0 && cur < count) {
            PetState.MonsterInstance bi = engine.state.backupSlots.get(cur);
            Bitmap spr = bi.isEgg
                ? engine.sprites.getEgg(bi.eggType)
                : engine.sprites.getMonsterPose(bi.slug, "idle_0", false);
            drawMonsterCenteredAt(spr, 26, 70);
            drawRomNumber(engine, cur + 1, 2, 64, 48, true, true);
        } else {
            Bitmap egg = engine.sprites.getEgg("Godzilla");
            drawMonsterCenteredAt(egg, 26, 70);
            PixelFont.drawCentered(lcdCanvas, "+NEW", 70, 50, INK_BLACK, 1, pxPaint);
        }
    }

    private void renderBattleCutin(VPetEngine engine) {
        drawCutinBanner(engine, engine.battleDisplayPlayerSlug, engine.animTimer);
    }

    private void renderModeChange(VPetEngine engine) {
        boolean flash = ((int) (engine.animTimer * 12f)) % 2 == 0;
        String showSlug = flash ? "supermechagodzilla" : "mechagodzilla";
        Bitmap spr = engine.sprites.getMonsterPose(showSlug, "idle_0", false);
        drawMonsterCenteredAt(spr, 48, 73);
    }

    private void renderBattlePlay(VPetEngine engine) {
        float dur = VPetEngine.BATTLE_EXCHANGE_SEC;
        float localT = (engine.animTimer % dur) / dur;
        int pFrame = ((int) (engine.animTimer * 3.5f)) % 2;
        int ex = Math.min(4, engine.exchangeIndex);

        if (localT < 0.30f) {
            drawRomHpPillar(engine, 84, engine.playerHp);
            Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "atk", false);
            drawMonsterCenteredAt(pBmp, 58, 73);

            Bitmap pProj = engine.sprites.getProjectile(engine.battleDisplayPlayerSlug, pFrame, false);
            int ox = 36 - (int) ((localT / 0.30f) * 32f);
            lcdCanvas.save();
            lcdCanvas.clipRect(0, 18, 96, 78);
            if (engine.playerExchangeSuper[ex]) {
                drawBitmapExact(pProj, ox, 25);
                drawBitmapExact(pProj, ox, 47);
            } else {
                drawBitmapExact(pProj, ox, 36);
            }
            lcdCanvas.restore();
        } else if (localT < 0.50f) {
            if (engine.playerExchangeHit[ex]) {
                boolean blink = ((int) (engine.animTimer * 6f)) % 2 == 0;
                if (blink) {
                    drawFlashingBanner(engine, "orig_ui/banner_hit_skull.png", "orig_ui/banner_hit_skull_1.png");
                } else {
                    drawRomHpPillar(engine, 0, Math.max(0, engine.enemyHp - engine.playerExchangeDmg[ex]));
                    Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "lose", true);
                    drawMonsterCenteredAt(eBmp, 38, 73);
                }
            } else {
                drawRomHpPillar(engine, 0, engine.enemyHp);
                Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "idle_1", true);
                drawMonsterCenteredAt(eBmp, 38, 60);
                Bitmap pProj = engine.sprites.getProjectile(engine.battleDisplayPlayerSlug, pFrame, false);
                lcdCanvas.save();
                lcdCanvas.clipRect(0, 18, 96, 78);
                drawBitmapExact(pProj, 66, 44);
                lcdCanvas.restore();
            }
        } else if (localT < 0.78f) {
            float et = (localT - 0.50f) / 0.28f;
            drawRomHpPillar(engine, 0, engine.enemyHp);
            Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "atk", true);
            drawMonsterCenteredAt(eBmp, 38, 73);

            Bitmap eProj = engine.sprites.getProjectile(engine.enemySlug, pFrame, true);
            int ox = 40 + (int) (et * 34f);
            lcdCanvas.save();
            lcdCanvas.clipRect(0, 18, 96, 78);
            if (engine.enemyExchangeSuper[ex]) {
                drawBitmapExact(eProj, ox, 25);
                drawBitmapExact(eProj, ox, 47);
            } else {
                drawBitmapExact(eProj, ox, 36);
            }
            lcdCanvas.restore();
        } else {
            if (engine.enemyExchangeHit[ex]) {
                boolean blink = ((int) (engine.animTimer * 6f)) % 2 == 0;
                if (blink) {
                    drawFlashingBanner(engine, "orig_ui/banner_hit_skull.png", "orig_ui/banner_hit_skull_1.png");
                } else {
                    drawRomHpPillar(engine, 84, Math.max(0, engine.playerHp - engine.enemyExchangeDmg[ex]));
                    Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "lose", false);
                    drawMonsterCenteredAt(pBmp, 58, 73);
                }
            } else {
                drawRomHpPillar(engine, 84, engine.playerHp);
                Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "idle_1", false);
                drawMonsterCenteredAt(pBmp, 58, 60);
                Bitmap eProj = engine.sprites.getProjectile(engine.enemySlug, pFrame, true);
                lcdCanvas.save();
                lcdCanvas.clipRect(0, 18, 96, 78);
                drawBitmapExact(eProj, 6, 44);
                lcdCanvas.restore();
            }
        }
    }

    private void renderBattleResult(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 2.5f);
        Bitmap pBmp = engine.sprites.getMonsterPose(
            engine.battleDisplayPlayerSlug,
            engine.battleWon ? ((tick % 2 == 0) ? "happy" : "idle_1") : "lose",
            false
        );
        drawMonsterCenteredAt(pBmp, 48, 73);

        Bitmap deco = engine.sprites.get(engine.battleWon ? "orig_ui/happy_sun.png" : "orig_ui/injury_skull.png");
        if (deco != null) {
            int dy = (tick % 2) * 3;
            drawBitmapExact(deco, 4, 22 + dy);
            drawBitmapExact(deco, 68, 22 + (3 - dy));
            drawBitmapExact(deco, 6, 50 - dy);
            drawBitmapExact(deco, 66, 50 - (3 - dy));
        }
    }

    private void renderJogressAnim(VPetEngine engine) {
        float t = engine.animTimer;
        if (t < 1.6f) {
            float conv = Math.min(1f, t / 1.4f);
            int lx = 20 + (int) (conv * 24f);
            int rx = 76 - (int) (conv * 24f);
            Bitmap leftM = engine.sprites.getMonsterPose(engine.jogressPartnerSlug, "idle_0", true);
            Bitmap rightM = engine.sprites.getMonsterPose(engine.evolveFromSlug, "idle_0", false);
            drawMonsterCenteredAt(leftM, lx, 73);
            drawMonsterCenteredAt(rightM, rx, 73);
        } else if (t < 2.1f) {
            boolean white = ((int) (t * 16f)) % 2 == 0;
            lcdCanvas.drawColor(white ? Color.WHITE : Color.argb(180, 255, 65, 150));
        } else {
            drawCutinBanner(engine, engine.evolveToSlug, t - 2.1f);
        }
    }

    private void renderEvolveAnim(VPetEngine engine) {
        float t = engine.animTimer;
        if (t < 1.9f) {
            boolean swap = ((int) (t * (4f + t * 5f))) % 2 == 1;
            String showSlug = swap ? engine.evolveToSlug : engine.evolveFromSlug;
            Bitmap spr = engine.sprites.getMonsterPose(showSlug, "idle_0", false);
            drawMonsterCenteredAt(spr, 48, 73);
            pxPaint.setColor(Color.WHITE);
            int scanY = 18 + (int) ((t * 90f) % 58f);
            lcdCanvas.drawRect(0, scanY, 96, scanY + 3, pxPaint);
        } else {
            Bitmap spr = engine.sprites.getMonsterPose(engine.evolveToSlug, "happy", false);
            drawMonsterCenteredAt(spr, 48, 73);
            drawBitmapExact(engine.sprites.get("orig_ui/happy_sun.png"), 68, 22);
        }
    }

    private void renderEncounterAlert(VPetEngine engine) {
        if (engine.animTimer < 1.2f) {
            drawCutinBanner(engine, engine.pendingEncounterSlug, engine.animTimer);
        } else {
            int tick = (int) (engine.animTimer * 4f);
            Bitmap opp = engine.sprites.getMonsterPose(engine.pendingEncounterSlug, (tick % 2 == 0) ? "atk" : "idle_0", false);
            drawMonsterCenteredAt(opp, 48, 73);
            if (tick % 2 == 0) {
                drawFlashingBanner(engine, "orig_ui/banner_warning.png", "orig_ui/banner_warning_1.png");
            }
        }
    }
}
