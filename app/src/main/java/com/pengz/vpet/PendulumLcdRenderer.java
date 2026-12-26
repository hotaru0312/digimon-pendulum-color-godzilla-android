package com.pengz.vpet;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import java.util.Calendar;

/**
 * Renders the transparent 96x96 pixel gameplay & UI overlay layer of the
 * Digimon Pendulum COLOR Godzilla Edition using 100% extracted official Bandai manual & V-Pet sprites.
 * The full-bleed background and 8 floating original function icons are drawn edge-to-edge by PendulumShellView.
 */
public class PendulumLcdRenderer {

    public static final int LCD_SIZE = 96;

    private final Bitmap overlayBuffer;
    private final Canvas lcdCanvas;
    private final Paint bmpPaint;
    private final Paint pxPaint;
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    private static final int INK_BLACK = Color.rgb(12, 14, 18);
    private static final int INK_DIM   = Color.rgb(210, 218, 232);
    private static final int WASH_LIGHT = Color.argb(115, 225, 234, 245);

    public PendulumLcdRenderer() {
        overlayBuffer = Bitmap.createBitmap(LCD_SIZE, LCD_SIZE, Bitmap.Config.ARGB_8888);
        overlayBuffer.setDensity(Bitmap.DENSITY_NONE);
        lcdCanvas = new Canvas(overlayBuffer);
        bmpPaint = new Paint();
        bmpPaint.setAntiAlias(false);
        bmpPaint.setFilterBitmap(false);
        bmpPaint.setDither(false);

        pxPaint = new Paint();
        pxPaint.setAntiAlias(false);
        pxPaint.setStyle(Paint.Style.FILL);
    }

    public Bitmap renderOverlay(VPetEngine engine) {
        lcdCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        if (engine.mode == VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            lcdCanvas.drawColor(Color.rgb(6, 8, 10));
            PixelFont.drawCentered(lcdCanvas, "POWER OFF", 48, 42, Color.rgb(130, 140, 155), 1, pxPaint);
            PixelFont.drawCentered(lcdCanvas, "TAP TO WAKE", 48, 54, Color.rgb(90, 100, 115), 1, pxPaint);
            return overlayBuffer;
        }

        Calendar cal = engine.getDeviceClock();

        switch (engine.mode) {
            case BOOT_SPLASH:
                renderBootSplash(engine);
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
                drawFullBanner(engine.sprites.get("orig_ui/banner_warning.png"));
                break;
            case QUEST_ENEMY_APPEAR:
                renderQuestEnemyAppear(engine);
                break;
            case BATTLE_START_BANNER:
                drawFullBanner(engine.sprites.get("orig_ui/banner_battle.png"));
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
                drawFullBanner(engine.sprites.get("orig_ui/banner_clear.png"));
                break;
            case JOGRESS_BANNER:
                drawFullBanner(engine.sprites.get("orig_ui/banner_jogres.png"));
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
        }

        return overlayBuffer;
    }

    private void drawLightMenuWash() {
        // Subtle translucent daylight wash over center 96x60 band so original black Bandai text is legible even on dark night backgrounds
        pxPaint.setColor(WASH_LIGHT);
        lcdCanvas.drawRect(0, 18, 96, 78, pxPaint);
    }

    private void drawFullBanner(Bitmap banner) {
        if (banner == null) return;
        drawBitmapScaled(banner, 0, 24, 96, 48);
    }

    private void drawPlusArrowCursor(int x, int y) {
        // Exact Bandai '+' right-pointing fat arrow cursor from manual screenshots!
        pxPaint.setColor(INK_BLACK);
        lcdCanvas.drawRect(x + 2, y, x + 5, y + 9, pxPaint);
        lcdCanvas.drawRect(x, y + 3, x + 8, y + 6, pxPaint);
        lcdCanvas.drawRect(x + 5, y + 2, x + 7, y + 7, pxPaint);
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
        lcdCanvas.drawBitmap(b, centerX - w / 2f, bottomY - h, bmpPaint);
    }

    private void renderBootSplash(VPetEngine engine) {
        Bitmap logoBg = engine.sprites.get("bgs/bg_logo.png");
        if (logoBg != null) {
            drawBitmapExact(logoBg, 0, 0);
        }
    }

    private void renderIdle(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;

        // Dead -> Official Computer Screen (pengzDeath.png)
        if (m.dead) {
            drawLightMenuWash();
            Bitmap comp = engine.sprites.get("ui/pengzDeath.png");
            if (comp != null) {
                drawBitmapExact(comp, (96 - comp.getWidth()) / 2, 26);
            }
            if (m.leftTraitedEgg) {
                Bitmap egg = engine.sprites.getEgg(m.eggType);
                drawBitmapScaled(egg, 60, 30, 22, 22);
            }
            return;
        }

        // Egg wobbling before hatch (8s)
        if (m.isEgg) {
            Bitmap egg = engine.sprites.getEgg(m.eggType);
            int wobbleX = ((int) (engine.animTimer * 5f) % 2 == 0) ? -1 : 1;
            int bounceY = ((int) (engine.animTimer * 4f) % 2 == 0) ? 0 : -2;
            if (egg != null) {
                drawBitmapExact(egg, 30 + wobbleX, 42 + bounceY);
            }
            return;
        }

        // Cold Mode -> Official Bandai White 2-Door Refrigerator replaces monster on background!
        if (m.coldMode) {
            Bitmap fridge = engine.sprites.get("orig_ui/cold_fridge.png");
            if (fridge != null) {
                drawMonsterCenteredAt(fridge, 48, 76);
            }
            return;
        }

        // Lights OFF dark blanket (Bandai manual p.24: "電気を消してぐっすり")
        if (m.lightsOff) {
            pxPaint.setColor(Color.argb(215, 0, 0, 0));
            lcdCanvas.drawRect(0, 18, 96, 78, pxPaint);
            int tick = (int) (engine.animTimer * 2f);
            Bitmap zzz = engine.sprites.get((tick % 2 == 0) ? "fx/zzz_0.png" : "fx/zzz_1.png");
            if (zzz == null) zzz = engine.sprites.get("fx/zzz_0.png");
            drawBitmapScaled(zzz, 42, 40, 16, 16);
            return;
        }

        int tick = (int) (engine.animTimer * 2.5f);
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
        int drawCenterX = (m.asleep || m.dying) ? 46 : ((int) engine.petX + 18);
        drawMonsterCenteredAt(petBmp, drawCenterX, 76);

        // Sleep Zzz
        if (m.asleep) {
            Bitmap zzz = engine.sprites.get((tick % 2 == 0) ? "fx/zzz_0.png" : "fx/zzz_1.png");
            if (zzz == null) zzz = engine.sprites.get("fx/zzz_0.png");
            drawBitmapScaled(zzz, 62, 30, 14, 14);
        }

        // Official Bandai Sickness '...' Speech Bubble
        if (m.sick && !m.dying) {
            Bitmap sb = engine.sprites.get("orig_ui/sick_bubble.png");
            drawBitmapExact(sb, 66, 26);
        }

        // Official Bandai Injury Black Skull
        if (m.injured && !m.dying) {
            Bitmap sk = engine.sprites.get("orig_ui/injury_skull.png");
            drawBitmapExact(sk, 12, 26);
        }

        // Official Bandai Full-Color Brown Coiled Poop piles (1..8)
        if (m.poopCount > 0) {
            Bitmap poop = engine.sprites.get((tick % 2 == 0) ? "orig_ui/poop_0.png" : "orig_ui/poop_1.png");
            for (int i = 0; i < m.poopCount; i++) {
                int col = i / 4;
                int row = i % 4;
                int px = 76 - col * 16;
                int py = 60 - row * 12;
                drawBitmapExact(poop, px, py);
            }
        }

        // Dying 50-shake rescue prompt
        if (m.dying) {
            drawLightMenuWash();
            PixelFont.drawCentered(lcdCanvas, "SHAKE! " + m.dyingRescueShakes + "/50", 48, 22, Color.rgb(210, 20, 45), 1, pxPaint);
        }
    }

    // --- Original Bandai Clock View & Set (Bandai manual p.9) ---
    private void renderClockView(VPetEngine engine, Calendar cal) {
        drawLightMenuWash();
        int h24 = cal.get(Calendar.HOUR_OF_DAY);
        int min = cal.get(Calendar.MINUTE);
        int sec = cal.get(Calendar.SECOND);

        if (engine.state.clock24Hour) {
            String tStr = String.format("%2d:%02d", h24, min);
            PixelFont.draw(lcdCanvas, tStr, 8, 28, INK_BLACK, 2, pxPaint);
            PixelFont.draw(lcdCanvas, String.format("%02d", sec), 76, 34, INK_BLACK, 1, pxPaint);
            PixelFont.draw(lcdCanvas, "24H", 10, 52, INK_BLACK, 2, pxPaint);
        } else {
            String ampm = (h24 >= 12) ? "PM" : "AM";
            int h12 = h24 % 12;
            if (h12 == 0) h12 = 12;
            String tStr = String.format("%2d:%02d", h12, min);
            PixelFont.draw(lcdCanvas, tStr, 8, 28, INK_BLACK, 2, pxPaint);
            PixelFont.draw(lcdCanvas, String.format("%02d", sec), 76, 34, INK_BLACK, 1, pxPaint);
            PixelFont.draw(lcdCanvas, ampm, 10, 52, INK_BLACK, 2, pxPaint);
        }
        // Clock set touch button on bottom-right (matches "SET" on Bandai manual p.9!)
        PixelFont.draw(lcdCanvas, "SET", 54, 52, INK_BLACK, 2, pxPaint);
    }

    private void renderClockSet(VPetEngine engine) {
        drawLightMenuWash();
        int h24 = engine.editHour;
        String ampm = (h24 >= 12) ? "PM" : "AM";
        int hDisp = engine.state.clock24Hour ? h24 : ((h24 % 12 == 0) ? 12 : (h24 % 12));
        PixelFont.draw(lcdCanvas, String.format("%02d:%02d", hDisp, engine.editMinute), 8, 26, INK_BLACK, 2, pxPaint);
        PixelFont.draw(lcdCanvas, "00", 76, 32, INK_BLACK, 1, pxPaint);
        PixelFont.draw(lcdCanvas, engine.state.clock24Hour ? "24" : ampm, 10, 52, INK_BLACK, 2, pxPaint);
        // Blinking SET / OK button on bottom right
        boolean blink = ((int) (engine.animTimer * 3f)) % 2 == 0;
        if (blink) {
            pxPaint.setColor(INK_BLACK);
            lcdCanvas.drawRect(50, 50, 88, 66, pxPaint);
            PixelFont.draw(lcdCanvas, "SET", 55, 52, Color.WHITE, 2, pxPaint);
        } else {
            PixelFont.draw(lcdCanvas, "SET", 55, 52, INK_BLACK, 2, pxPaint);
        }
    }

    private void renderEggSelect(VPetEngine engine) {
        drawLightMenuWash();
        String eggType = (engine.eggCursor == 1 && engine.state.ghidorahEggUnlocked) ? "Ghidorah" : "Godzilla";
        Bitmap egg = engine.sprites.getEgg(eggType);
        if (egg != null) {
            drawBitmapExact(egg, 18, 28);
        }
        drawPlusArrowCursor(66, 34);
        PixelFont.draw(lcdCanvas, (engine.eggCursor == 1) ? "02" : "01", 66, 48, INK_BLACK, 2, pxPaint);
    }

    // --- Authentic Bandai Over-Background Menu Renderer (Manual p.11, 13, 15, 20, 23, 30, 33) ---
    private void renderAuthenticMenu(VPetEngine engine) {
        drawLightMenuWash();

        // Special Food Menu: + cursor on left, Official Dark-Green G-Cell Meat & Blue-White Protein Capsule!
        if ("FOOD_ROOT".equals(engine.menuId)) {
            drawPlusArrowCursor(18, engine.menuCursor == 0 ? 28 : 52);
            drawBitmapExact(engine.sprites.get("orig_ui/food_meat.png"), 38, 23);
            drawBitmapExact(engine.sprites.get("orig_ui/food_protein.png"), 38, 47);
            return;
        }

        // Special BATTLE/JOGRES & QUEST/CONNECT & PENDULUM/DIGIMON & BACK UP/CONNECT highlight-text style (Manual p.15, 18, 20)!
        if ("BATTLE_ROOT".equals(engine.menuId) || "BATTLE_SUB".equals(engine.menuId)
            || "CONNECT_SUB".equals(engine.menuId) || "JOGRESS_SUB".equals(engine.menuId)) {
            for (int i = 0; i < Math.min(2, engine.menuItems.length); i++) {
                boolean sel = (i == engine.menuCursor);
                int ry = 26 + i * 24;
                int scale = (engine.menuItems[i].length() <= 7) ? 2 : 1;
                PixelFont.drawCentered(lcdCanvas, engine.menuItems[i], 48, ry,
                    sel ? INK_BLACK : Color.rgb(235, 240, 248), scale, pxPaint);
            }
            return;
        }

        // Standard Bandai '+ITEM1 / ITEM2' 2-row or 3-row paged menu (STATUS/ALBUM, LIGHT/COLD/CHANGE, SETTINGS, LOAD/RESET)
        String[] items = engine.menuItems;
        if (items.length == 0) return;

        int pageSize = (items.length <= 2) ? 2 : 3;
        int pageStart = (engine.menuCursor / pageSize) * pageSize;
        int rowSpacing = (pageSize == 2) ? 24 : 18;
        int startY = (pageSize == 2) ? 26 : 22;

        for (int vi = 0; vi < pageSize && (pageStart + vi) < items.length; vi++) {
            int idx = pageStart + vi;
            int ry = startY + vi * rowSpacing;
            boolean sel = (idx == engine.menuCursor);
            if (sel) {
                drawPlusArrowCursor(6, ry + 1);
            }
            String label = items[idx];
            int scale = (label.length() <= 7 && pageSize == 2) ? 2 : 1;
            int textY = (scale == 2) ? ry : (ry + 2);
            PixelFont.draw(lcdCanvas, label, 18, textY, INK_BLACK, scale, pxPaint);
        }
    }

    // --- Official Bandai Heal Choice Screen (Manual p.27: '+' cursor + Sick Bubble / Injury Skull) ---
    private void renderHealSelect(VPetEngine engine) {
        drawLightMenuWash();
        drawPlusArrowCursor(20, engine.healCursor == 0 ? 28 : 52);
        drawBitmapExact(engine.sprites.get("orig_ui/sick_bubble.png"), 38, 24);
        drawBitmapExact(engine.sprites.get("orig_ui/injury_skull.png"), 38, 48);
    }

    // --- Official Bandai 7-Page Status Screens (Manual p.11-12 verbatim!) ---
    private void renderStatsView(VPetEngine engine) {
        drawLightMenuWash();
        PetState.MonsterInstance m = engine.state.active;
        GameDatabase.MonsterDef def = engine.getActiveDef();

        switch (engine.statsPage) {
            case 0: {
                // ❶ Age (Yr) & Weight (G)
                long days = m.ageSeconds / 86400L;
                PixelFont.draw(lcdCanvas, "AGE", 6, 26, INK_BLACK, 1, pxPaint);
                PixelFont.draw(lcdCanvas, days + "YR.", 36, 24, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, "WT", 6, 52, INK_BLACK, 1, pxPaint);
                PixelFont.draw(lcdCanvas, m.weight + "G", 36, 50, INK_BLACK, 2, pxPaint);
                break;
            }
            case 1: {
                // ❷ Hungry + 4 Red/Light-Blue Hearts
                PixelFont.draw(lcdCanvas, "HUNGRY", 8, 25, INK_BLACK, 2, pxPaint);
                drawBandaiHearts(8, 48, m.hunger);
                break;
            }
            case 2: {
                // ❸ Strength + 4 Red/Light-Blue Hearts
                PixelFont.draw(lcdCanvas, "STRENGTH", 8, 27, INK_BLACK, 1, pxPaint);
                drawBandaiHearts(8, 48, m.strength);
                break;
            }
            case 3: {
                // ❹ G-Cell + Black-Framed 14-Tick Blue/Red Meter!
                int visG = engine.getActiveVisibleGCells();
                boolean red = GameDatabase.isRedGCells(visG);
                PixelFont.draw(lcdCanvas, "G-CELL", 8, 25, INK_BLACK, 2, pxPaint);
                drawFramedTickMeter(6, 48, 84, 16, visG, 14,
                    red ? Color.rgb(235, 36, 48) : Color.rgb(36, 108, 245));
                break;
            }
            case 4: {
                // ❺ DP 50/50 + Black-Framed Stamina Gauge!
                PixelFont.draw(lcdCanvas, "DP", 6, 25, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, m.dp + "/" + def.dp, 34, 28, INK_BLACK, 1, pxPaint);
                int filledTicks = (def.dp > 0) ? Math.round((14f * m.dp) / def.dp) : 0;
                drawFramedTickMeter(6, 48, 84, 16, filledTicks, 14, Color.rgb(36, 108, 245));
                break;
            }
            case 5: {
                // ❻ info: B O  J X (Red O, Blue X)
                PixelFont.draw(lcdCanvas, "INFO", 8, 24, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, "B", 8, 48, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, def.canBattle ? "O" : "X", 22, 48,
                    def.canBattle ? Color.rgb(230, 35, 45) : Color.rgb(35, 95, 235), 2, pxPaint);
                PixelFont.draw(lcdCanvas, "J", 52, 48, INK_BLACK, 2, pxPaint);
                PixelFont.draw(lcdCanvas, def.canJogress ? "O" : "X", 66, 48,
                    def.canJogress ? Color.rgb(230, 35, 45) : Color.rgb(35, 95, 235), 2, pxPaint);
                break;
            }
            case 6: {
                // ❼ Battle Win Ratio: 999/999 & 100%
                PixelFont.drawCentered(lcdCanvas, m.lifetimeWins + "/" + m.lifetimeBattles, 48, 26, INK_BLACK, 1, pxPaint);
                PixelFont.drawCentered(lcdCanvas, m.getWinRatioPercent() + "%", 48, 46, INK_BLACK, 2, pxPaint);
                break;
            }
        }
    }

    private void drawBandaiHearts(int startX, int y, int filledCount) {
        int[] heartRows = {
            0b01100110,
            0b11111111,
            0b11111111,
            0b11111111,
            0b01111110,
            0b00111100,
            0b00011000
        };
        for (int h = 0; h < 4; h++) {
            int hx = startX + h * 21;
            boolean filled = (h < filledCount);
            // Exact Bandai manual p.11 colors: vivid red filled hearts, sky-blue empty hearts!
            int mainCol = filled ? Color.rgb(238, 42, 68) : Color.rgb(120, 185, 235);
            int shineCol = filled ? Color.rgb(255, 165, 185) : Color.rgb(185, 225, 250);
            for (int ry = 0; ry < heartRows.length; ry++) {
                int bits = heartRows[ry];
                for (int rx = 0; rx < 8; rx++) {
                    if (((bits >> (7 - rx)) & 1) != 0) {
                        pxPaint.setColor((ry == 1 && (rx == 1 || rx == 2)) ? shineCol : mainCol);
                        lcdCanvas.drawRect(hx + rx * 2, y + ry * 2, hx + rx * 2 + 2, y + ry * 2 + 2, pxPaint);
                    }
                }
            }
        }
    }

    private void drawFramedTickMeter(int x, int y, int w, int h, int filled, int total, int tickColor) {
        pxPaint.setColor(INK_BLACK);
        lcdCanvas.drawRect(x, y, x + w, y + h, pxPaint);
        pxPaint.setColor(Color.rgb(215, 225, 238));
        lcdCanvas.drawRect(x + 2, y + 2, x + w - 2, y + h - 2, pxPaint);

        int innerX = x + 4;
        int step = (w - 8) / total;
        for (int i = 0; i < total; i++) {
            pxPaint.setColor(i < filled ? tickColor : Color.rgb(175, 188, 205));
            lcdCanvas.drawRect(innerX + i * step, y + 4, innerX + i * step + Math.max(2, step - 1), y + h - 4, pxPaint);
        }
    }

    // --- Official Bandai Album Screen (Manual p.12: Monster on left, '+' & 2-digit number on right, blue '?' circle if locked) ---
    private void renderAlbumList(VPetEngine engine) {
        drawLightMenuWash();
        if (engine.albumSlots.isEmpty()) return;
        int libNum = engine.albumSlots.get(engine.albumIndex);
        GameDatabase.MonsterDef d = engine.db.byLibraryNumber.get(libNum);
        boolean unlocked = (d != null && engine.state.unlockedSlugs.contains(d.slug));

        if (unlocked && d != null) {
            int tick = (int) (engine.animTimer * 2.5f);
            Bitmap spr = engine.sprites.getMonsterPose(d.slug, (tick % 2 == 0) ? "idle_0" : "idle_1", false);
            drawMonsterCenteredAt(spr, 30, 74);
        } else {
            // Black circle with cyan '?' just like Bandai manual p.12!
            pxPaint.setColor(INK_BLACK);
            lcdCanvas.drawCircle(28f, 48f, 16f, pxPaint);
            PixelFont.drawCentered(lcdCanvas, "?", 28, 39, Color.rgb(45, 215, 255), 3, pxPaint);
        }
        drawPlusArrowCursor(68, 32);
        PixelFont.draw(lcdCanvas, String.format("%02d", libNum), 64, 48, INK_BLACK, 2, pxPaint);
    }

    private void renderAlbumCutin(VPetEngine engine) {
        int libNum = engine.albumSlots.get(engine.albumIndex);
        GameDatabase.MonsterDef d = engine.db.byLibraryNumber.get(libNum);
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

    // --- Official Bandai Eating Animation (Manual p.13: Official G-Cell Meat & Blue-White Protein Capsule!) ---
    private void renderFeedAnim(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        int phase = Math.min(3, (int) (engine.animTimer / 0.50f));
        String pose = (phase % 2 == 0) ? "eat_1" : "eat_2";
        Bitmap petBmp = engine.sprites.getMonsterPose(m.slug, pose, false);
        drawMonsterCenteredAt(petBmp, 60, 76);

        if (phase < 3) {
            String asset;
            if (engine.feedingMeat) {
                asset = (phase == 0) ? "orig_ui/food_meat.png" : "orig_ui/food_meat_half.png";
            } else {
                asset = (phase == 0) ? "orig_ui/food_protein.png" : "orig_ui/food_protein_half.png";
            }
            drawBitmapExact(engine.sprites.get(asset), 16, 48);
        }
    }

    private void renderRefuseAnim(VPetEngine engine) {
        int flip = ((int) (engine.animTimer * 7f)) % 2;
        Bitmap petBmp = engine.sprites.getMonsterPose(engine.state.active.slug, "refuse", flip == 1);
        drawMonsterCenteredAt(petBmp, 48, 76);
    }

    // --- Official Bandai Toilet Flush Wave (Manual p.23: Blue-White Zig-Zag Wave!) ---
    private void renderWashAnim(VPetEngine engine) {
        renderIdle(engine);
        float progress = Math.min(1f, engine.animTimer / 1.3f);
        int waveX = 96 - (int) (progress * 110f);
        Bitmap wave = engine.sprites.get("orig_ui/flush_wave.png");
        if (wave != null) {
            drawBitmapScaled(wave, waveX, 18, 14, 60);
        }
    }

    // --- Official Bandai Heal Cheer with Orange Sunburst (Manual p.27) ---
    private void renderHealAnim(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 4f);
        Bitmap petBmp = engine.sprites.getMonsterPose(engine.state.active.slug, (tick % 2 == 0) ? "happy" : "idle_1", false);
        drawMonsterCenteredAt(petBmp, 46, 76);
        Bitmap sun = engine.sprites.get("orig_ui/happy_sun.png");
        drawBitmapExact(sun, 70, 26);
    }

    // --- Official Bandai Training & Pendulum Shake Screens (Manual p.14) ---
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
    }

    private void drawVerticalBluePillar(int x, int hpSegments) {
        // Exact 3-segment vertical blue power/HP pillar from Bandai manual p.14 & p.16!
        for (int i = 0; i < 3; i++) {
            int segY = 58 - i * 14;
            pxPaint.setColor((i < hpSegments) ? Color.rgb(20, 65, 245) : Color.rgb(150, 165, 190));
            lcdCanvas.drawRect(x, segY, x + 5, segY + 11, pxPaint);
        }
    }

    private void renderTrainPlay(VPetEngine engine) {
        PetState.MonsterInstance m = engine.state.active;
        float t = engine.animTimer;
        int pFrame = ((int) (t * 8f)) % 2;
        Bitmap proj = engine.sprites.getProjectile(m.slug, pFrame, false);

        if (t < 1.15f) {
            // Phase 1: Monster on right with 3-segment blue vertical pillar firing species projectile(s)!
            drawVerticalBluePillar(86, 3);
            Bitmap petBmp = engine.sprites.getMonsterPose(m.slug, "atk", false);
            drawMonsterCenteredAt(petBmp, 60, 76);

            if (engine.anguirusAssist) {
                Bitmap ang = engine.sprites.get("monsters/anguirus_" + pFrame + ".png");
                drawMonsterCenteredAt(ang, 36, 78);
            }

            int ox = 42 - (int) ((t / 1.15f) * 34f);
            if (engine.computedSuperHits >= 3) {
                // Double-stacked Super Hit shots (verbatim Bandai manual p.14 "スーパーヒット!")
                drawBitmapExact(proj, ox, 30);
                drawBitmapExact(proj, ox, 50);
            } else {
                drawBitmapExact(proj, ox, 40);
            }
        } else {
            // Phase 2: Shots slam into Official Cyan-Window Skyscraper ("ビルを破壊!")!
            boolean broken = (t > 1.65f && engine.computedSuperHits > 0);
            Bitmap bldg = engine.sprites.get(broken ? "orig_ui/train_building_broken.png" : "orig_ui/train_building.png");
            drawBitmapScaled(bldg, 26, 28, 22, 46);

            if (!broken && engine.computedSuperHits > 0) {
                int ox = 74 - (int) (((t - 1.15f) / 0.50f) * 30f);
                drawBitmapExact(proj, ox, 32);
                if (engine.computedSuperHits >= 3) {
                    drawBitmapExact(proj, ox, 50);
                }
            } else if (broken && engine.computedSuperHits >= 4) {
                drawFullBanner(engine.sprites.get("orig_ui/banner_hit_skull.png"));
            }
        }
    }

    private void renderTrainResult(VPetEngine engine) {
        drawLightMenuWash();
        if (engine.computedSuperHits >= 5) {
            PixelFont.drawCentered(lcdCanvas, "MEGAHIT!", 48, 30, INK_BLACK, 2, pxPaint);
        } else {
            PixelFont.drawCentered(lcdCanvas, "SUPER HIT", 48, 25, INK_BLACK, 2, pxPaint);
        }
        Bitmap proj = engine.sprites.getProjectile(engine.state.active.slug, 0, false);
        drawBitmapExact(proj, 18, 48);
        PixelFont.draw(lcdCanvas, "X " + engine.computedSuperHits, 42, 50, INK_BLACK, 2, pxPaint);
    }

    // --- Official Bandai Quest Stage Select & Alternating Battle Camera (Manual p.15-16) ---
    private void renderQuestSelect(VPetEngine engine) {
        drawLightMenuWash();
        GameDatabase.QuestStage qs = engine.db.quests.get(engine.questIndex);
        // Extract short stage token ("Stage 1" -> "1", "Stage F" -> "F", "Stage Ω" -> "Ω")
        String tok = qs.stageLabel.replace("Stage", "").trim().toUpperCase();
        PixelFont.drawCentered(lcdCanvas, "STAGE", 48, 25, INK_BLACK, 2, pxPaint);
        PixelFont.drawCentered(lcdCanvas, tok, 44, 49, INK_BLACK, 2, pxPaint);
        drawPlusArrowCursor(74, 52);
    }

    private void renderQuestEnemyAppear(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 4f);
        Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, (tick % 2 == 0) ? "idle_0" : "idle_1", true);
        drawMonsterCenteredAt(eBmp, 30, 76);
    }

    private void renderConnectWait(VPetEngine engine) {
        drawLightMenuWash();
        PixelFont.drawCentered(lcdCanvas, "WAIT...", 48, 26, INK_BLACK, 2, pxPaint);
        PixelFont.drawCentered(lcdCanvas, "ID:" + engine.myOfflineCode, 48, 50, INK_BLACK, 2, pxPaint);
    }

    private void renderCodeEntry(VPetEngine engine) {
        drawLightMenuWash();
        PixelFont.drawCentered(lcdCanvas, "ID:" + engine.myOfflineCode, 48, 21, INK_BLACK, 1, pxPaint);
        for (int i = 0; i < 4; i++) {
            int dx = 12 + i * 19;
            boolean sel = (i == engine.codeCursor);
            if (sel) {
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
        drawLightMenuWash();
        String slug = engine.simPartnerSlugs.get(engine.simPartnerCursor);
        String dispSlug = "EXTERNAL_PENC".equals(slug) ? "agu" : slug;
        Bitmap spr = engine.sprites.getMonsterPose(dispSlug, "idle_0", false);
        drawMonsterCenteredAt(spr, 32, 72);
        drawPlusArrowCursor(68, 34);
        PixelFont.draw(lcdCanvas, String.format("%02d", engine.simPartnerCursor + 1), 64, 50, INK_BLACK, 2, pxPaint);
    }

    private void renderBattleCutin(VPetEngine engine) {
        drawCutinBanner(engine, engine.battleDisplayPlayerSlug, engine.animTimer);
    }

    private void renderModeChange(VPetEngine engine) {
        boolean flash = ((int) (engine.animTimer * 12f)) % 2 == 0;
        String showSlug = flash ? "supermechagodzilla" : "mechagodzilla";
        Bitmap spr = engine.sprites.getMonsterPose(showSlug, "idle_0", false);
        drawMonsterCenteredAt(spr, 48, 76);
    }

    private void renderBattlePlay(VPetEngine engine) {
        // Verbatim Bandai manual p.16 battle choreography!
        float localT = (engine.animTimer % 0.90f) / 0.90f;
        int pFrame = ((int) (engine.animTimer * 8f)) % 2;
        int ex = Math.min(4, engine.exchangeIndex);

        if (localT < 0.30f) {
            // 1) Player attacks right -> left with species projectile & right-side Blue HP pillar!
            drawVerticalBluePillar(86, engine.playerHp);
            Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "atk", false);
            drawMonsterCenteredAt(pBmp, 60, 76);

            Bitmap pProj = engine.sprites.getProjectile(engine.battleDisplayPlayerSlug, pFrame, false);
            int ox = 40 - (int) ((localT / 0.30f) * 32f);
            drawBitmapExact(pProj, ox, 36);
            if (engine.playerExchangeDmg[ex] >= 2) {
                drawBitmapExact(pProj, ox, 52);
            }
        } else if (localT < 0.50f) {
            // 2) Player hit impact (Official Hazard Skull Flash!) or Enemy upward dodge!
            if (engine.playerExchangeHit[ex]) {
                boolean blink = ((int) (engine.animTimer * 18f)) % 2 == 0;
                if (blink) {
                    drawFullBanner(engine.sprites.get("orig_ui/banner_hit_skull.png"));
                } else {
                    drawVerticalBluePillar(6, Math.max(0, engine.enemyHp - engine.playerExchangeDmg[ex]));
                    Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "lose", true);
                    drawMonsterCenteredAt(eBmp, 34, 76);
                }
            } else {
                drawVerticalBluePillar(6, engine.enemyHp);
                Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "idle_1", true);
                drawMonsterCenteredAt(eBmp, 34, 62); // Dodge jump!
                Bitmap pProj = engine.sprites.getProjectile(engine.battleDisplayPlayerSlug, pFrame, false);
                drawBitmapExact(pProj, 66, 46);
            }
        } else if (localT < 0.78f) {
            // 3) Enemy attacks left -> right with enemy's species projectile & left-side Blue HP pillar!
            float et = (localT - 0.50f) / 0.28f;
            drawVerticalBluePillar(6, engine.enemyHp);
            Bitmap eBmp = engine.sprites.getMonsterPose(engine.enemySlug, "atk", true);
            drawMonsterCenteredAt(eBmp, 34, 76);

            Bitmap eProj = engine.sprites.getProjectile(engine.enemySlug, pFrame, true);
            int ox = 44 + (int) (et * 34f);
            drawBitmapExact(eProj, ox, 36);
            if (engine.enemyExchangeDmg[ex] >= 2) {
                drawBitmapExact(eProj, ox, 52);
            }
        } else {
            // 4) Enemy hit impact (Official Hazard Skull Flash!) or Player upward dodge!
            if (engine.enemyExchangeHit[ex]) {
                boolean blink = ((int) (engine.animTimer * 18f)) % 2 == 0;
                if (blink) {
                    drawFullBanner(engine.sprites.get("orig_ui/banner_hit_skull.png"));
                } else {
                    drawVerticalBluePillar(86, Math.max(0, engine.playerHp - engine.enemyExchangeDmg[ex]));
                    Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "lose", false);
                    drawMonsterCenteredAt(pBmp, 60, 76);
                }
            } else {
                drawVerticalBluePillar(86, engine.playerHp);
                Bitmap pBmp = engine.sprites.getMonsterPose(engine.battleDisplayPlayerSlug, "idle_1", false);
                drawMonsterCenteredAt(pBmp, 60, 62); // Dodge jump!
                Bitmap eProj = engine.sprites.getProjectile(engine.enemySlug, pFrame, true);
                drawBitmapExact(eProj, 14, 46);
            }
        }
    }

    // --- Official Bandai Victory Sparkles & Defeat Skulls (Manual p.16-17) ---
    private void renderBattleResult(VPetEngine engine) {
        int tick = (int) (engine.animTimer * 4f);
        Bitmap pBmp = engine.sprites.getMonsterPose(
            engine.battleDisplayPlayerSlug,
            engine.battleWon ? ((tick % 2 == 0) ? "happy" : "idle_1") : "lose",
            false
        );
        drawMonsterCenteredAt(pBmp, 48, 76);

        Bitmap deco = engine.sprites.get(engine.battleWon ? "orig_ui/happy_sun.png" : "orig_ui/injury_skull.png");
        if (deco != null) {
            int dy = (tick % 2) * 3;
            drawBitmapExact(deco, 8, 26 + dy);
            drawBitmapExact(deco, 72, 26 + (3 - dy));
            drawBitmapExact(deco, 10, 54 - dy);
            drawBitmapExact(deco, 70, 54 - (3 - dy));
        }
    }

    private void renderJogressAnim(VPetEngine engine) {
        float t = engine.animTimer;
        if (t < 1.6f) {
            float conv = Math.min(1f, t / 1.4f);
            int lx = 18 + (int) (conv * 26f);
            int rx = 78 - (int) (conv * 26f);
            Bitmap leftM = engine.sprites.getMonsterPose(engine.jogressPartnerSlug, "idle_0", true);
            Bitmap rightM = engine.sprites.getMonsterPose(engine.evolveFromSlug, "idle_0", false);
            drawMonsterCenteredAt(leftM, lx, 76);
            drawMonsterCenteredAt(rightM, rx, 76);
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
            drawMonsterCenteredAt(spr, 48, 76);
            pxPaint.setColor(Color.WHITE);
            int scanY = 18 + (int) ((t * 90f) % 58f);
            lcdCanvas.drawRect(0, scanY, 96, scanY + 3, pxPaint);
        } else {
            Bitmap spr = engine.sprites.getMonsterPose(engine.evolveToSlug, "happy", false);
            drawMonsterCenteredAt(spr, 48, 76);
            Bitmap sun = engine.sprites.get("orig_ui/happy_sun.png");
            drawBitmapExact(sun, 70, 26);
        }
    }

    // --- Official Bandai Kaiju Random Encounter (Manual p.28: Cut-In -> Monster Appears!) ---
    private void renderEncounterAlert(VPetEngine engine) {
        if (engine.animTimer < 1.2f) {
            drawCutinBanner(engine, engine.pendingEncounterSlug, engine.animTimer);
        } else {
            int tick = (int) (engine.animTimer * 4f);
            Bitmap opp = engine.sprites.getMonsterPose(engine.pendingEncounterSlug, (tick % 2 == 0) ? "atk" : "idle_0", false);
            drawMonsterCenteredAt(opp, 48, 76);
            if (tick % 2 == 0) {
                drawFullBanner(engine.sprites.get("orig_ui/banner_warning.png"));
            }
        }
    }
}
