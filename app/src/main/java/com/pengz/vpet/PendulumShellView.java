package com.pengz.vpet;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.DisplayCutout;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import java.util.Calendar;

/**
 * Full-Bleed Edge-to-Edge Touch Screen View for BOTH:
 * 1) Samsung Galaxy Watch Ultra (480x480 Circular Display — full-bleed circular background + curved top/bottom arcs of 8 original Bandai icons)
 * 2) Samsung Galaxy S25 Ultra (Full-bleed full-screen pixel background + top/bottom floating 8 original Bandai icons, ZERO outer toy frame, ZERO bottom stats card)
 */
public class PendulumShellView extends View {

    private final VPetEngine engine;
    private final PendulumLcdRenderer lcdRenderer;

    private final Paint pixelPaint = new Paint();
    private final Paint dimPaint = new Paint();
    private final Path circleClipPath = new Path();

    private final Rect srcBg = new Rect();
    private final RectF dstBg = new RectF();
    private final Rect srcStage = new Rect(0, 0, PendulumLcdRenderer.LCD_SIZE, PendulumLcdRenderer.LCD_SIZE);
    private final RectF dstStage = new RectF();
    private final Rect srcIcon = new Rect();
    private final RectF dstIcon = new RectF();

    private boolean hardwareIsWatch = false;
    private boolean windowIsRound = false;
    private int safeTopInset = 0;
    private int safeBottomInset = 0;

    private final RectF[] iconHitRects = new RectF[8];

    // Touch gesture tracking (tap vs swipe vs long-press)
    private float downX = 0f;
    private float downY = 0f;
    private boolean movedTooFar = false;
    private boolean longPressTriggered = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!movedTooFar) {
                longPressTriggered = true;
                engine.longPressIdle();
                invalidate();
            }
        }
    };

    private float rotaryAccum = 0f;

    public PendulumShellView(Context context, VPetEngine engine) {
        super(context);
        this.engine = engine;
        this.lcdRenderer = new PendulumLcdRenderer();

        pixelPaint.setAntiAlias(false);
        pixelPaint.setFilterBitmap(false);
        pixelPaint.setDither(false);

        for (int i = 0; i < 8; i++) {
            iconHitRects[i] = new RectF();
        }

        int uiType = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK;
        hardwareIsWatch = (uiType == Configuration.UI_MODE_TYPE_WATCH)
            || context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WATCH);

        setFocusable(true);
        setFocusableInTouchMode(true);
        setKeepScreenOn(true);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (insets != null) {
            windowIsRound = insets.isRound();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    safeTopInset = cutout.getSafeInsetTop();
                    safeBottomInset = cutout.getSafeInsetBottom();
                }
            }
        }
        return super.onApplyWindowInsets(insets);
    }

    public boolean isCircularWatchScreen(int w, int h) {
        if (hardwareIsWatch || windowIsRound) return true;
        int minDim = Math.min(w, h);
        int maxDim = Math.max(w, h);
        return (minDim <= 560 && (maxDim / (float) Math.max(1, minDim)) < 1.15f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        boolean roundWatch = isCircularWatchScreen(w, h);
        canvas.save();

        if (roundWatch) {
            float r = Math.min(w, h) / 2f;
            circleClipPath.reset();
            circleClipPath.addCircle(w / 2f, h / 2f, r, Path.Direction.CW);
            canvas.clipPath(circleClipPath);
        }

        // 1. Full-Bleed Edge-to-Edge Official Bandai 96x96 Background Scene!
        if (engine.mode == VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            canvas.drawColor(Color.BLACK);
        } else {
            Calendar cal = engine.getDeviceClock();
            Bitmap bg = engine.sprites.getBackground(
                engine.getCurrentBackgroundDef(),
                cal.get(Calendar.HOUR_OF_DAY),
                engine.isActiveRedGCells()
            );
            if (bg != null) {
                drawCenterCropPixelBackground(canvas, bg, w, h);
            } else {
                canvas.drawColor(Color.rgb(24, 34, 48));
            }
        }

        // 2. Render 96x96 Transparent Gameplay & Original Bandai UI Stage in the Center
        Bitmap stageBmp = lcdRenderer.renderOverlay(engine);
        if (roundWatch) {
            // On 480x480 Round Watch Ultra: large 360x360 center stage (leaving clean radial arc for the 8 original icons)
            float side = Math.min(w, h) * 0.78f;
            dstStage.set((w - side) / 2f, (h - side) / 2f, (w + side) / 2f, (h + side) / 2f);
        } else {
            // On Galaxy S25 Ultra Full-Screen: huge square pixel stage spanning full screen width!
            float usableH = h - safeTopInset - safeBottomInset;
            float side = Math.min(w * 0.96f, usableH * 0.72f);
            float cx = w / 2f;
            float cy = safeTopInset + usableH * 0.50f;
            dstStage.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);
        }
        canvas.drawBitmap(stageBmp, srcStage, dstStage, pixelPaint);

        // 3. Draw All 8 Authentic Original Bandai Function Icons Directly Over the Background!
        if (engine.mode != VPetEngine.ScreenMode.POWER_OFF_SLEEP && engine.mode != VPetEngine.ScreenMode.BOOT_SPLASH) {
            if (roundWatch) {
                drawCircularWatchIcons(canvas, w, h);
            } else {
                drawFullScreenPhoneIcons(canvas, w, h);
            }
        }

        // 4. Brightness step dimming (1..5)
        if (engine.state.brightnessStep < 5 && engine.mode != VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            int alpha = (5 - engine.state.brightnessStep) * 34;
            dimPaint.setColor(Color.argb(alpha, 0, 0, 0));
            canvas.drawRect(0, 0, w, h, dimPaint);
        }

        canvas.restore();
    }

    private void drawCenterCropPixelBackground(Canvas canvas, Bitmap bg, int viewW, int viewH) {
        int bw = bg.getWidth();
        int bh = bg.getHeight();
        srcBg.set(0, 0, bw, bh);
        float scale = Math.max(viewW / (float) bw, viewH / (float) bh);
        float sw = bw * scale;
        float sh = bh * scale;
        // Anchor slightly toward bottom (0.62) so city ground/horizon aligns with monster feet
        float left = (viewW - sw) * 0.5f;
        float top = (viewH - sh) * 0.58f;
        dstBg.set(left, top, left + sw, top + sh);
        canvas.drawBitmap(bg, srcBg, dstBg, pixelPaint);
    }

    private void drawCircularWatchIcons(Canvas canvas, int w, int h) {
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f;
        float arcR = radius * 0.77f;
        float iconSz = radius * 0.21f;

        // Top 4 icons along upper circular arc (-129°, -103°, -77°, -51°)
        float[] topAnglesDeg = {-129f, -103f, -77f, -51f};
        // Bottom 4 icons along lower circular arc (+129°, +103°, +77°, +51°)
        float[] botAnglesDeg = {129f, 103f, 77f, 51f};

        for (int i = 0; i < 8; i++) {
            float deg = (i < 4) ? topAnglesDeg[i] : botAnglesDeg[i - 4];
            double rad = Math.toRadians(deg);
            float ix = cx + (float) (arcR * Math.cos(rad));
            float iy = cy + (float) (arcR * Math.sin(rad));
            drawSingleFunctionIcon(canvas, i, ix, iy, iconSz);
        }
    }

    private void drawFullScreenPhoneIcons(Canvas canvas, int w, int h) {
        int topPad = Math.max(safeTopInset + 18, (int) (h * 0.045f));
        int botPad = Math.max(safeBottomInset + 24, (int) (h * 0.050f));

        float cellW = w / 4f;
        float iconSz = Math.min(cellW * 0.54f, h * 0.075f);

        float topCy = topPad + iconSz * 0.55f;
        float botCy = h - botPad - iconSz * 0.55f;

        for (int i = 0; i < 8; i++) {
            int col = i % 4;
            float ix = col * cellW + cellW * 0.5f;
            float iy = (i < 4) ? topCy : botCy;
            drawSingleFunctionIcon(canvas, i, ix, iy, iconSz);
        }
    }

    private void drawSingleFunctionIcon(Canvas canvas, int idx, float cx, float cy, float size) {
        boolean lit;
        if (idx == 7) {
            boolean blink = ((int) (engine.animTimer * 4f)) % 2 == 0;
            lit = engine.state.active.isCallLightOn() && blink;
        } else {
            lit = (engine.selectedIcon == idx);
        }

        Bitmap bmp = engine.sprites.getFunctionIcon(idx, lit);
        if (bmp != null) {
            srcIcon.set(0, 0, bmp.getWidth(), bmp.getHeight());
            dstIcon.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            canvas.drawBitmap(bmp, srcIcon, dstIcon, pixelPaint);
        }
        // Generous touch hitbox around each icon
        float hitPad = size * 0.68f;
        iconHitRects[idx].set(cx - hitPad, cy - hitPad, cx + hitPad, cy + hitPad);
    }

    // --- Pure Full-Screen Direct Touch & Gesture Input ---

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            movedTooFar = false;
            longPressTriggered = false;
            handler.postDelayed(longPressRunnable, 950L);
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float dx = x - downX;
            float dy = y - downY;
            if (Math.hypot(dx, dy) > 36f) {
                movedTooFar = true;
                handler.removeCallbacks(longPressRunnable);
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP) {
            handler.removeCallbacks(longPressRunnable);
            if (longPressTriggered) {
                return true;
            }

            float dx = x - downX;
            float dy = y - downY;
            float dist = (float) Math.hypot(dx, dy);

            // Handle swipe gestures
            if (dist > 60f) {
                handleSwipe(dx, dy);
                invalidate();
                return true;
            }

            // Handle direct tap
            handleDirectTap(x, y);
            invalidate();
            return true;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            handler.removeCallbacks(longPressRunnable);
            return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleSwipe(float dx, float dy) {
        if (Math.abs(dx) > Math.abs(dy)) {
            if (dx > 0) {
                // Swipe Right: Back / Cancel (or previous page in paged views if horizontal)
                if (engine.mode == VPetEngine.ScreenMode.STATS_VIEW
                    || engine.mode == VPetEngine.ScreenMode.ALBUM_LIST
                    || engine.mode == VPetEngine.ScreenMode.QUEST_SELECT
                    || engine.mode == VPetEngine.ScreenMode.SIM_PARTNER_SELECT) {
                    engine.stepBackward();
                } else {
                    engine.pressC();
                }
            } else {
                // Swipe Left: Next page / cycle option
                engine.pressA();
            }
        } else {
            if (dy > 0) {
                // Swipe Down: Back / Close submenu to Idle
                engine.pressC();
            } else {
                // Swipe Up: Cycle / Next
                engine.pressA();
            }
        }
    }

    private void handleDirectTap(float x, float y) {
        if (engine.mode == VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            engine.pressB();
            return;
        }

        // During COUNT! or DYING rescue, ANY screen tap registers an immediate Pendulum shake!
        if (engine.mode == VPetEngine.ScreenMode.TRAIN_COUNT
            || engine.mode == VPetEngine.ScreenMode.BATTLE_COUNT
            || engine.state.active.dying) {
            engine.registerShake();
            return;
        }

        // 1. Check direct tap on any of the 8 Function Icons
        for (int i = 0; i < 8; i++) {
            if (iconHitRects[i].contains(x, y)) {
                engine.tapIconDirectly(i);
                return;
            }
        }

        // Map tap (x, y) into 96x96 virtual stage coordinates (lx, ly)
        float lx = ((x - dstStage.left) / Math.max(1f, dstStage.width())) * 96f;
        float ly = ((y - dstStage.top) / Math.max(1f, dstStage.height())) * 96f;

        // Tapping outside the active center band (16..80) while inside a menu cancels back to Idle!
        boolean outsideCenterBand = (ly < 14f || ly > 82f);

        switch (engine.mode) {
            case IDLE:
                engine.pressB(); // Tapping monster/scene shows Clock (or Egg Select if Dead Computer)
                break;

            case CLOCK_VIEW:
                if (outsideCenterBand) {
                    engine.pressC();
                } else if (lx >= 50f && ly >= 46f) {
                    // Tapped "SET" button on bottom-right!
                    engine.enterClockSetFromView();
                } else if (ly >= 46f && lx < 50f) {
                    // Tapped "AM/PM / 24H" on bottom-left -> toggle 12H/24H!
                    engine.pressA();
                } else {
                    engine.pressC();
                }
                break;

            case CLOCK_SET:
                if (ly >= 46f && lx >= 46f) {
                    // Tapped "SET" -> confirm clock!
                    engine.pressC();
                } else if (ly >= 46f && lx < 46f) {
                    engine.state.clock24Hour = !engine.state.clock24Hour;
                    engine.sound.play("select");
                } else if (lx < 42f) {
                    // Tapped Hours (HH)
                    engine.pressA();
                } else {
                    // Tapped Minutes (MM)
                    engine.pressB();
                }
                break;

            case MENU_LIST:
            case SETTINGS_MENU:
            case LOAD_RESET_MENU:
            case RESET_CONFIRM: {
                if (outsideCenterBand) {
                    engine.pressC();
                    return;
                }
                int total = engine.menuItems.length;
                int pageSize = (total <= 2) ? 2 : 3;
                int pageStart = (engine.menuCursor / pageSize) * pageSize;
                int clickedRow;
                if (pageSize == 2) {
                    clickedRow = (ly < 46f) ? 0 : 1;
                } else {
                    if (ly < 38f) clickedRow = 0;
                    else if (ly < 56f) clickedRow = 1;
                    else clickedRow = 2;
                }
                int targetIdx = pageStart + clickedRow;
                if (targetIdx < total) {
                    engine.selectMenuRowDirectly(targetIdx);
                } else if (total > pageSize) {
                    engine.pressA();
                }
                break;
            }

            case HEAL_SELECT:
                if (outsideCenterBand) {
                    engine.pressC();
                } else {
                    engine.selectMenuRowDirectly(ly < 46f ? 0 : 1);
                }
                break;

            case STATS_VIEW:
                if (outsideCenterBand) {
                    engine.pressC();
                } else if (lx < 32f) {
                    engine.stepBackward();
                } else {
                    engine.pressA();
                }
                break;

            case ALBUM_LIST:
            case EGG_SELECT:
            case SIM_PARTNER_SELECT:
                if (outsideCenterBand) {
                    engine.pressC();
                } else if (lx >= 56f) {
                    // Tapped '+' arrow / number on right -> cycle next!
                    engine.pressA();
                } else {
                    // Tapped monster / egg on left -> Confirm (Cut-In / Hatch / Fight)!
                    engine.pressB();
                }
                break;

            case ALBUM_CUTIN:
                engine.pressC();
                break;

            case QUEST_SELECT:
                if (outsideCenterBand) {
                    engine.pressC();
                } else if (lx >= 64f) {
                    // Tapped '+' right arrow -> Next Stage!
                    engine.pressA();
                } else if (lx <= 24f) {
                    // Tapped left edge -> Previous Stage!
                    engine.stepBackward();
                } else {
                    // Tapped center "STAGE X" -> Launch Stage!
                    engine.pressB();
                }
                break;

            case CODE_ENTRY:
                if (outsideCenterBand) {
                    engine.pressC();
                } else if (ly >= 53f) {
                    // Tapped "OK" button
                    engine.codeCursor = 3;
                    engine.pressB();
                } else {
                    int digitIdx = Math.max(0, Math.min(3, (int) ((lx - 8f) / 20f)));
                    engine.codeCursor = digitIdx;
                    engine.pressA();
                }
                break;

            case CONNECT_LINK_WAIT:
                engine.pressC();
                break;

            case ENCOUNTER_ALERT:
                if (outsideCenterBand) {
                    engine.pressC();
                } else {
                    engine.pressB(); // Tap monster/alert to fight!
                }
                break;

            default:
                break;
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL
            && event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            float delta = -event.getAxisValue(MotionEvent.AXIS_SCROLL);
            rotaryAccum += delta;
            if (Math.abs(rotaryAccum) >= 0.45f) {
                if (rotaryAccum > 0) engine.pressA();
                else engine.stepBackward();
                rotaryAccum = 0f;
                invalidate();
            }
            return true;
        }
        return super.onGenericMotionEvent(event);
    }
}
