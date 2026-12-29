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

/**
 * Displays the unified 96x96 Bandai hardware TFT framebuffer at a strictly locked 1:1 square
 * pixel ratio — circular edge-to-edge on Galaxy Watch Ultra (480x480 = exact 5x integer scale)
 * and full-width 1:1 square on Galaxy S25 Ultra (zero outer toy frame, zero bottom stats box,
 * zero mixels or background stretching).
 */
public class PendulumShellView extends View {

    private final VPetEngine engine;
    private final PendulumLcdRenderer lcdRenderer;

    private final Paint pixelPaint = new Paint();
    private final Paint dimPaint = new Paint();
    private final Path circleClipPath = new Path();

    private final Rect srcLcd = new Rect(0, 0, PendulumLcdRenderer.LCD_SIZE, PendulumLcdRenderer.LCD_SIZE);
    private final RectF dstLcd = new RectF();

    private boolean hardwareIsWatch = false;
    private boolean windowIsRound = false;
    private int safeTopInset = 0;
    private int safeBottomInset = 0;
    private boolean currentRoundWatch = false;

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

    public static final String[] SCALE_LABELS = new String[]{
        "Auto 整數倍 (推薦)",
        "Fit 拉滿寬度",
        "1× 原生 (96×96 px)",
        "2× (192×192 px)",
        "3× (288×288 px)",
        "4× (384×384 px)",
        "5× (480×480 px)",
        "6× (576×576 px)",
        "8× (768×768 px)",
        "10× (960×960 px)"
    };

    private static final int[] SCALE_MULTIPLIERS = new int[]{
        0, 0, 1, 2, 3, 4, 5, 6, 8, 10
    };

    public static float computePhoneSide(float maxSide, int scaleMode) {
        if (scaleMode == 1) {
            return maxSide;
        }
        if (scaleMode >= 2 && scaleMode < SCALE_MULTIPLIERS.length) {
            float target = PendulumLcdRenderer.LCD_SIZE * SCALE_MULTIPLIERS[scaleMode];
            return Math.min(maxSide, target);
        }
        // Default 0: largest integer multiple of 96px that fits (zero mixels)
        int maxIntMult = Math.max(1, (int) Math.floor(maxSide / PendulumLcdRenderer.LCD_SIZE));
        return Math.min(maxSide, maxIntMult * (float) PendulumLcdRenderer.LCD_SIZE);
    }

    public int getRenderedLcdSize() {
        return Math.round(dstLcd.width());
    }

    public int getSafeTopInset() {
        return safeTopInset;
    }

    public int getSafeBottomInset() {
        return safeBottomInset;
    }

    public boolean isCurrentRoundWatch() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return hardwareIsWatch || windowIsRound;
        return isCircularWatchScreen(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        currentRoundWatch = isCircularWatchScreen(w, h);
        canvas.save();

        if (currentRoundWatch) {
            float r = Math.min(w, h) / 2f;
            circleClipPath.reset();
            circleClipPath.addCircle(w / 2f, h / 2f, r, Path.Direction.CW);
            canvas.clipPath(circleClipPath);
        }

        canvas.drawColor(Color.BLACK);

        // Strictly lock 96x96 framebuffer to 1:1 square aspect ratio!
        if (currentRoundWatch) {
            float side = Math.min(w, h);
            dstLcd.set((w - side) / 2f, (h - side) / 2f, (w + side) / 2f, (h + side) / 2f);
        } else {
            float usableH = Math.max(1f, h - safeTopInset - safeBottomInset);
            float maxSide = Math.min((float) w, usableH);
            float side = computePhoneSide(maxSide, engine.state.displayScaleMode);
            float cx = w / 2f;
            float cy = safeTopInset + usableH * 0.50f;
            dstLcd.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);
        }

        Bitmap frame = lcdRenderer.renderFrame(engine, currentRoundWatch);
        canvas.drawBitmap(frame, srcLcd, dstLcd, pixelPaint);

        if (engine.state.brightnessStep < 5 && engine.mode != VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            int alpha = (5 - engine.state.brightnessStep) * 34;
            dimPaint.setColor(Color.argb(alpha, 0, 0, 0));
            canvas.drawRect(dstLcd, dimPaint);
        }

        canvas.restore();
    }

    private boolean isCountOrRescueTapMode() {
        return engine.mode == VPetEngine.ScreenMode.TRAIN_COUNT
            || engine.mode == VPetEngine.ScreenMode.BATTLE_COUNT
            || engine.state.active.dying;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        float density = Math.max(1f, getResources().getDisplayMetrics().density);
        float moveSlop = 16f * density;
        float swipeThreshold = 34f * density;

        if (action == MotionEvent.ACTION_DOWN) {
            if (isCountOrRescueTapMode()) {
                handler.removeCallbacks(longPressRunnable);
                movedTooFar = true;
                longPressTriggered = false;
                engine.registerTapShake();
                invalidate();
                return true;
            }
            downX = x;
            downY = y;
            movedTooFar = false;
            longPressTriggered = false;
            handler.postDelayed(longPressRunnable, 950L);
            return true;
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (isCountOrRescueTapMode()) {
                engine.registerTapShake();
                invalidate();
                return true;
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (isCountOrRescueTapMode()) {
                return true;
            }
            float dx = x - downX;
            float dy = y - downY;
            if (Math.hypot(dx, dy) > moveSlop) {
                movedTooFar = true;
                handler.removeCallbacks(longPressRunnable);
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP) {
            handler.removeCallbacks(longPressRunnable);
            if (isCountOrRescueTapMode() || longPressTriggered) {
                return true;
            }

            float dx = x - downX;
            float dy = y - downY;
            float dist = (float) Math.hypot(dx, dy);

            if (dist > swipeThreshold) {
                handleSwipe(dx, dy);
                invalidate();
                return true;
            }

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
                if (engine.mode == VPetEngine.ScreenMode.STATS_VIEW
                    || engine.mode == VPetEngine.ScreenMode.ALBUM_LIST
                    || engine.mode == VPetEngine.ScreenMode.QUEST_SELECT
                    || engine.mode == VPetEngine.ScreenMode.SIM_PARTNER_SELECT
                    || engine.mode == VPetEngine.ScreenMode.BACKUP_SELECT) {
                    engine.stepBackward();
                } else {
                    engine.pressC();
                }
            } else {
                engine.pressA();
            }
        } else {
            if (dy > 0) {
                engine.pressC();
            } else {
                engine.pressA();
            }
        }
    }

    private int hitTestFunctionIcon(float lx, float ly) {
        int[] xs = currentRoundWatch ? PendulumLcdRenderer.WATCH_ICON_X : PendulumLcdRenderer.RECT_ICON_X;
        int[] ys = currentRoundWatch ? PendulumLcdRenderer.WATCH_ICON_Y : PendulumLcdRenderer.RECT_ICON_Y;
        int bestIdx = -1;
        float bestDistSq = Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            float icx = xs[i] + 12f;
            float icy = ys[i] + 9f;
            // Generous 24x22 touch zone around each 24x18 icon (including slightly above top / below bottom edge on phone)
            if (Math.abs(lx - icx) <= 13f && Math.abs(ly - icy) <= 13f) {
                float d2 = (lx - icx) * (lx - icx) + (ly - icy) * (ly - icy);
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    bestIdx = i;
                }
            }
        }
        return bestIdx;
    }

    private void handleDirectTap(float x, float y) {
        if (engine.mode == VPetEngine.ScreenMode.POWER_OFF_SLEEP) {
            engine.pressB();
            return;
        }
        if (isCountOrRescueTapMode()) {
            engine.registerTapShake();
            return;
        }

        // Map screen tap (x, y) into unified 96x96 hardware framebuffer coordinates (lx, ly)
        float lx = ((x - dstLcd.left) / Math.max(1f, dstLcd.width())) * 96f;
        float ly = ((y - dstLcd.top) / Math.max(1f, dstLcd.height())) * 96f;

        // 1. Check direct tap on any of the 8 genuine 24x18 Function Icons
        if (engine.mode != VPetEngine.ScreenMode.BOOT_SPLASH && engine.mode != VPetEngine.ScreenMode.CLOCK_SET) {
            int hitIcon = hitTestFunctionIcon(lx, ly);
            if (hitIcon >= 0) {
                engine.tapIconDirectly(hitIcon);
                return;
            }
        }

        // Tapping outside the 96x96 square on tall phones cancels back to Idle if inside a submenu
        boolean outsideLcd = (lx < -4f || lx > 100f || ly < -4f || ly > 100f);
        if (outsideLcd) {
            if (engine.mode != VPetEngine.ScreenMode.IDLE) {
                engine.pressC();
            }
            return;
        }

        switch (engine.mode) {
            case IDLE:
                engine.pressB();
                break;

            case CLOCK_VIEW:
                if (lx >= 48f && ly >= 46f) {
                    engine.enterClockSetFromView();
                } else if (ly >= 46f && lx < 48f) {
                    engine.pressA();
                } else {
                    engine.pressC();
                }
                break;

            case CLOCK_SET:
                if (ly >= 46f && lx >= 48f) {
                    engine.pressC();
                } else if (ly >= 46f && lx < 48f) {
                    engine.state.clock24Hour = !engine.state.clock24Hour;
                    engine.sound.play("select");
                } else if (lx < 38f) {
                    engine.pressA();
                } else {
                    engine.pressB();
                }
                break;

            case MENU_LIST:
            case SETTINGS_MENU:
            case LOAD_RESET_MENU: {
                if ("SLEEP_ROOT".equals(engine.menuId)) {
                    if (engine.menuCursor < 2) {
                        engine.selectMenuRowDirectly(ly < 48f ? 0 : 1);
                    } else {
                        engine.selectMenuRowDirectly(ly < 48f ? 2 : 3);
                    }
                    break;
                }
                int total = engine.menuItems.length;
                int pageSize = (total <= 2) ? 2 : 3;
                int pageStart = (engine.menuCursor / pageSize) * pageSize;
                int clickedRow;
                if (pageSize == 2) {
                    clickedRow = (ly < 48f) ? 0 : 1;
                } else {
                    if (ly < 39f) clickedRow = 0;
                    else if (ly < 57f) clickedRow = 1;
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

            case RESET_CONFIRM:
                // Visual menu_ok_ng.png has OK (index 0) on top row and NG (index 1) on bottom row!
                engine.selectMenuRowDirectly(ly < 48f ? 0 : 1);
                break;

            case HEAL_SELECT:
                engine.selectMenuRowDirectly(ly < 48f ? 0 : 1);
                break;

            case STATS_VIEW:
                if (lx < 32f) {
                    engine.stepBackward();
                } else {
                    engine.pressA();
                }
                break;

            case ALBUM_LIST:
            case EGG_SELECT:
            case SIM_PARTNER_SELECT:
            case BACKUP_SELECT:
                if (lx >= 52f) {
                    engine.pressA();
                } else {
                    engine.pressB();
                }
                break;

            case ALBUM_CUTIN:
                engine.pressC();
                break;

            case QUEST_SELECT:
                if (lx >= 62f) {
                    engine.pressA();
                } else if (lx <= 24f) {
                    engine.stepBackward();
                } else {
                    engine.pressB();
                }
                break;

            case CODE_ENTRY:
                if (ly >= 53f) {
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
                engine.pressB();
                break;

            case DMC1_TRAIN_HIGHLOW:
                // Tap top half = A:HI (high attack), bottom half = B:LO (low attack)
                if (ly < 48f) {
                    engine.pressA();
                } else {
                    engine.pressB();
                }
                break;

            case DMH_TRAIN_STOPBAR:
            case DMC3_TRAIN_MASH:
            case DMC4_TRAIN_STOPNUM:
                // Tap anywhere on LCD acts as A/B press (stop bar / mash / stop 100)
                engine.pressB();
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
