package com.pengz.vpet;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements SensorEventListener, Choreographer.FrameCallback {

    private static final int REQ_POST_NOTIFICATIONS = 101;

    private VPetEngine engine;
    private PendulumShellView shellView;
    private LinearLayout phoneTopBar;
    private TextView scaleDropdownBtn;
    private TextView speedBtn;
    private TextView syncBtn;
    private LinearLayout evoPanel;
    private TextView evoHeaderTv;
    private TextView evoStatsTv;
    private ScrollView evoScroll;
    private TextView evoRoutesTv;
    private boolean evoPanelCollapsed = false;
    private String lastEvoSig = "";
    private final PetSyncManager syncManager = new PetSyncManager();
    private final BluetoothSyncManager btSyncManager = new BluetoothSyncManager();
    private AlertDialog activeSyncDialog;
    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile String pendingPushJson = null;
    private final Runnable debouncedPushRunnable = () -> {
        final String json = pendingPushJson;
        if (json == null || !VPetEngine.isFollowPhoneRole(MainActivity.this)) return;
        PetSyncManager.SyncCallback doneCb = new PetSyncManager.SyncCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onAlreadyUpToDate(String peerName) {}
            @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
            @Override
            public void onSentSuccess(String peerName) {
                VPetEngine.setWatchDirty(MainActivity.this, false);
            }
            @Override public void onError(String message) {}
        };
        if (BluetoothSyncManager.isBluetoothReady(MainActivity.this)) {
            btSyncManager.pushToMaster(MainActivity.this, json, new PetSyncManager.SyncCallback() {
                @Override public void onStatus(String message) {}
                @Override public void onAlreadyUpToDate(String peerName) {}
                @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
                @Override
                public void onSentSuccess(String peerName) {
                    VPetEngine.setWatchDirty(MainActivity.this, false);
                }
                @Override
                public void onError(String message) {
                    syncManager.pushToMasterOnce(json, 3500L, doneCb);
                }
            });
        } else {
            syncManager.pushToMasterOnce(json, 3500L, doneCb);
        }
    };
    private SensorManager sensorManager;
    private Sensor accelerometer;

    private boolean running = false;
    private long lastFrameNanos = 0L;

    // Pendulum Accelerometer Shake Detector (peak-valley hysteresis: 1 physical swing = 1 exact count!)
    private boolean shakeArmed = true;
    private long lastShakeMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersiveFullscreen();

        VPetNotificationHelper.ensureChannels(this);
        java.util.List<String> perms = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= 31
            && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (!perms.isEmpty()) {
            requestPermissions(perms.toArray(new String[0]), REQ_POST_NOTIFICATIONS);
        }

        VPetEngine.foregroundActive = true;
        engine = new VPetEngine(this);
        engine.localSaveListener = (saveJson, savedMs) -> {
            if (!VPetEngine.isFollowPhoneRole(MainActivity.this)) return;
            VPetEngine.setWatchDirty(MainActivity.this, true);
            pendingPushJson = saveJson;
            uiHandler.removeCallbacks(debouncedPushRunnable);
            uiHandler.postDelayed(debouncedPushRunnable, 250L);
        };
        shellView = new PendulumShellView(this, engine);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(shellView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        phoneTopBar = new LinearLayout(this);
        phoneTopBar.setOrientation(LinearLayout.HORIZONTAL);
        phoneTopBar.setGravity(Gravity.CENTER);
        phoneTopBar.setVisibility(View.GONE);

        scaleDropdownBtn = buildTopPillButton();
        scaleDropdownBtn.setOnClickListener(v -> showScaleDropdownMenu(v));
        phoneTopBar.addView(scaleDropdownBtn);

        speedBtn = buildTopPillButton();
        speedBtn.setText("1× ▾");
        speedBtn.setOnClickListener(v -> showSpeedDropdownMenu(v));
        LinearLayout.LayoutParams speedLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        speedLp.leftMargin = dpToPx(8);
        phoneTopBar.addView(speedBtn, speedLp);

        syncBtn = buildTopPillButton();
        syncBtn.setText("⇄ 同步");
        syncBtn.setOnClickListener(v -> showSyncDialog());
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        syncLp.leftMargin = dpToPx(8);
        phoneTopBar.addView(syncBtn, syncLp);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        barLp.topMargin = dpToPx(14);
        root.addView(phoneTopBar, barLp);

        evoPanel = buildEvoPanel();
        evoPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams evoLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        evoLp.leftMargin = dpToPx(12);
        evoLp.rightMargin = dpToPx(12);
        evoLp.bottomMargin = dpToPx(12);
        root.addView(evoPanel, evoLp);

        shellView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            updateScaleDropdownUi();
        });

        setContentView(root);
        updateScaleDropdownUi();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()
        ));
    }

    private TextView buildTopPillButton() {
        TextView btn = new TextView(this);
        btn.setTextColor(Color.argb(225, 235, 240, 245));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dpToPx(13), dpToPx(7), dpToPx(13), dpToPx(7));
        btn.setGravity(Gravity.CENTER);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(200, 26, 28, 34));
        bg.setCornerRadius(dpToPx(18));
        bg.setStroke(dpToPx(1), Color.argb(110, 140, 155, 175));
        btn.setBackground(bg);
        return btn;
    }

    private void updateScaleDropdownUi() {
        if (phoneTopBar == null || scaleDropdownBtn == null || shellView == null || engine == null) return;
        boolean isWatch = shellView.isCurrentRoundWatch();
        if (isWatch) {
            phoneTopBar.setVisibility(View.GONE);
            if (evoPanel != null) evoPanel.setVisibility(View.GONE);
            return;
        }
        phoneTopBar.setVisibility(View.VISIBLE);
        int topInset = shellView.getSafeTopInset();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) phoneTopBar.getLayoutParams();
        int desiredTop = topInset + dpToPx(12);
        if (lp != null && lp.topMargin != desiredTop) {
            lp.topMargin = desiredTop;
            phoneTopBar.setLayoutParams(lp);
        }
        if (evoPanel != null) {
            evoPanel.setVisibility(View.VISIBLE);
            int botInset = shellView.getSafeBottomInset();
            FrameLayout.LayoutParams evoLp = (FrameLayout.LayoutParams) evoPanel.getLayoutParams();
            int desiredBot = botInset + dpToPx(10);
            if (evoLp != null && evoLp.bottomMargin != desiredBot) {
                evoLp.bottomMargin = desiredBot;
                evoPanel.setLayoutParams(evoLp);
            }
            updateEvoPanel(false);
        }
        int mode = engine.state.displayScaleMode;
        if (mode < 0 || mode >= PendulumShellView.SCALE_LABELS.length) mode = 0;
        int vw = shellView.getWidth();
        int vh = shellView.getHeight();
        int side = shellView.getRenderedLcdSize();
        if (vw > 0 && vh > 0) {
            float usableH = Math.max(1f, vh - topInset);
            float maxSide = Math.min((float) vw, usableH);
            side = Math.round(PendulumShellView.computePhoneSide(maxSide, mode));
        }
        String label = PendulumShellView.SCALE_LABELS[mode];
        if (side > 0 && (mode == 0 || mode == 1)) {
            scaleDropdownBtn.setText(label + " [" + side + "×" + side + "] ▾");
        } else {
            scaleDropdownBtn.setText(label + " ▾");
        }
        if (speedBtn != null) {
            speedBtn.setText(engine.state.timeMultiplier + "× ▾");
        }
    }

    private LinearLayout buildEvoPanel() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(210, 18, 21, 28));
        bg.setCornerRadius(dpToPx(14));
        bg.setStroke(dpToPx(1), Color.argb(95, 130, 148, 170));
        card.setBackground(bg);

        evoHeaderTv = new TextView(this);
        evoHeaderTv.setTextColor(Color.rgb(240, 244, 250));
        evoHeaderTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        evoHeaderTv.setSingleLine(true);
        evoHeaderTv.setOnClickListener(v -> {
            evoPanelCollapsed = !evoPanelCollapsed;
            updateEvoPanel(true);
        });
        card.addView(evoHeaderTv);

        evoStatsTv = new TextView(this);
        evoStatsTv.setTextColor(Color.rgb(156, 204, 255));
        evoStatsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        statsLp.topMargin = dpToPx(3);
        card.addView(evoStatsTv, statsLp);

        evoScroll = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = dpToPx(150);
                int newHSpec = View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, newHSpec);
            }
        };
        evoScroll.setVerticalScrollBarEnabled(true);
        evoRoutesTv = new TextView(this);
        evoRoutesTv.setTextColor(Color.rgb(218, 226, 236));
        evoRoutesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        evoRoutesTv.setLineSpacing(dpToPx(2), 1.08f);
        evoScroll.addView(evoRoutesTv);

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        scrollLp.topMargin = dpToPx(4);
        card.addView(evoScroll, scrollLp);
        return card;
    }

    private String displayMonName(String slug) {
        if (slug == null || engine == null || engine.db == null) return String.valueOf(slug);
        GameDatabase.MonsterDef d = engine.db.monsters.get(slug);
        if (d == null) return slug;
        if (d.nameZh != null && !d.nameZh.isEmpty() && !d.nameZh.equals(d.name)) {
            return d.nameZh + " (" + d.name + ")";
        }
        return d.name;
    }

    private String formatEvoRule(GameDatabase.EvoRule r) {
        if (r == null) return "";
        if ("auto".equals(r.type)) return "自動進化";
        if ("clear_quest".equals(r.type)) return "通關最終Quest關卡(立即進化)";
        if ("bedhead".equals(r.type)) {
            if (r.minTraining >= 0 || r.maxTraining >= 0) {
                return "連瞓4小時 · 訓練 " + Math.max(0, r.minTraining) + "-" + (r.maxTraining >= 0 ? r.maxTraining : 16);
            }
            return "連瞓4小時切換型態";
        }
        if ("death_30".equals(r.type)) return "死亡時30%觸發";
        if ("defeat_10_gmons".equals(r.type)) return "擊敗10隻G怪";
        if ("mode_change".equals(r.type)) return "模式切換";

        StringBuilder sb = new StringBuilder();
        if (r.slot6 != null) {
            sb.append(r.slot6 ? "Slot6已開" : "Slot6未開");
        }
        if (r.minCond >= 0 || r.maxCond >= 0) {
            if (sb.length() > 0) sb.append(" · ");
            if (r.minCond >= 0 && r.maxCond >= 0) {
                sb.append(r.minCond == r.maxCond ? ("COND=" + r.minCond) : ("COND " + r.minCond + "-" + r.maxCond));
            } else if (r.minCond >= 0) {
                sb.append("COND≥").append(r.minCond);
            } else {
                sb.append("COND≤").append(r.maxCond);
            }
        }
        if (r.minEffort >= 0 || r.maxEffort >= 0) {
            if (sb.length() > 0) sb.append(" · ");
            if (r.minEffort >= 0 && r.maxEffort >= 0) {
                sb.append(r.minEffort == r.maxEffort ? ("Effort=" + r.minEffort) : ("Effort " + r.minEffort + "-" + r.maxEffort));
            } else if (r.minEffort >= 0) {
                sb.append("Effort≥").append(r.minEffort);
            } else {
                sb.append("Effort≤").append(r.maxEffort);
            }
        }
        if (r.minTraining >= 0 || r.maxTraining >= 0) {
            if (sb.length() > 0) sb.append(" · ");
            if (r.minTraining >= 0 && r.maxTraining >= 0) {
                sb.append(r.minTraining == r.maxTraining ? ("訓練=" + r.minTraining) : ("訓練 " + r.minTraining + "-" + r.maxTraining));
            } else if (r.minTraining >= 0) {
                sb.append("訓練≥").append(r.minTraining);
            } else {
                sb.append("訓練≤").append(r.maxTraining);
            }
        }
        if (r.minCM > 0 || r.maxCM < 900) {
            if (sb.length() > 0) sb.append(" · ");
            if (r.minCM > 0 && r.maxCM < 900) {
                sb.append(r.minCM == r.maxCM ? ("失誤=" + r.minCM) : ("失誤 " + r.minCM + "-" + r.maxCM));
            } else if (r.minCM > 0) {
                sb.append("失誤≥").append(r.minCM);
            } else {
                sb.append("失誤≤").append(r.maxCM);
            }
        }
        if (r.gCells != null && !r.gCells.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("RED".equalsIgnoreCase(r.gCells) ? "紅G細胞" : "藍G細胞");
        }
        if (r.poops8) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("大便滿8");
        }
        if (r.minStageBattles > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("本階戰≥").append(r.minStageBattles);
        }
        if (r.minLifetimeBattles > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("總戰≥").append(r.minLifetimeBattles);
        }
        if (r.needsWinRatio) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("高勝率");
        }
        return sb.length() > 0 ? sb.toString() : "時間到進化";
    }

    private void updateEvoPanel(boolean force) {
        if (evoPanel == null || evoPanel.getVisibility() != View.VISIBLE || engine == null || engine.state == null) return;
        PetState.MonsterInstance m = engine.state.active;
        GameDatabase.MonsterDef def = engine.getActiveDef();
        boolean isGz = "gz".equals(engine.getActiveVersion());
        boolean slot6 = engine.isSlot6UnlockedForActive();
        int gVis = engine.getActiveVisibleGCells();
        boolean redG = engine.isActiveRedGCells();
        int winPct = m.lifetimeBattles > 0 ? Math.round((m.lifetimeWins * 100f) / m.lifetimeBattles) : 0;

        String ver = engine.getActiveVersion();
        boolean isCwaAse = "cwac".equals(ver) || "asec".equals(ver);
        String callReasons = m.getActiveCallReasons();
        String sig = m.slug + "|" + m.isEgg + "|" + m.eggType + "|" + m.careMistakes + "|"
            + m.hunger + "|" + m.strength + "|" + m.stageTrainings + "|" + m.gCellPoints + "|" + gVis + "|" + redG + "|" + m.stageBattles + "|"
            + m.lifetimeBattles + "|" + winPct + "|" + m.poopCount + "|" + slot6 + "|"
            + m.defeatedGMons + "|" + m.coldMode + "|" + callReasons + "|" + evoPanelCollapsed;
        if (!force && sig.equals(lastEvoSig)) return;
        lastEvoSig = sig;

        String arrow = evoPanelCollapsed ? " ▴" : " ▾";
        if (m.isEgg) {
            evoHeaderTv.setText("數碼蛋：" + m.eggType + "（等待孵化）" + arrow);
        } else if (def != null) {
            evoHeaderTv.setText(displayMonName(m.slug) + " · Stage " + def.stage + " · " + def.attribute
                + (m.coldMode ? " [COLD]" : "") + arrow);
        } else {
            evoHeaderTv.setText(m.slug + arrow);
        }

        if (evoPanelCollapsed) {
            evoStatsTv.setVisibility(View.GONE);
            evoScroll.setVisibility(View.GONE);
            return;
        }
        evoStatsTv.setVisibility(View.VISIBLE);
        evoScroll.setVisibility(View.VISIBLE);

        if (m.isEgg) {
            evoStatsTv.setText("狀態：孵化倒數中");
            String babySlug = "bota";
            if ("Ghidorah".equalsIgnoreCase(m.eggType)) babySlug = "puni";
            else if ("VirusBusters".equalsIgnoreCase(m.eggType)) babySlug = "vb_yukimibota";
            else if ("NatureSpirits".equalsIgnoreCase(m.eggType)) babySlug = "nsp_bubb";
            else if ("DeepSavers".equalsIgnoreCase(m.eggType)) babySlug = "dsa_pitch";
            else if ("NightmareSoldiers".equalsIgnoreCase(m.eggType)) babySlug = "nso_moku";
            else if ("WindGuardians".equalsIgnoreCase(m.eggType)) babySlug = "wgu_nyoki";
            else if ("MetalEmpire".equalsIgnoreCase(m.eggType)) babySlug = "mem_choro";
            else if ("SaiyuWarriors".equalsIgnoreCase(m.eggType)) babySlug = "swa_fuka";
            else if ("TohoBraves".equalsIgnoreCase(m.eggType)) babySlug = "tbr_tomori";
            else if ("CelestialWalker".equalsIgnoreCase(m.eggType)) babySlug = "cwa_moku";
            else if ("AstralSentinel".equalsIgnoreCase(m.eggType)) babySlug = "ase_rele";
            else if ("DMC1".equalsIgnoreCase(m.eggType)) babySlug = "dmc1_bota";
            else if ("DMC2".equalsIgnoreCase(m.eggType)) babySlug = "dmc2_puni";
            else if ("DMC3".equalsIgnoreCase(m.eggType)) babySlug = "dmc3_poyo";
            else if ("DMC4".equalsIgnoreCase(m.eggType)) babySlug = "dmc4_yura";
            else if ("DMC5".equalsIgnoreCase(m.eggType)) babySlug = "dmc5_zuru";
            else if ("BrickGodzilla".equalsIgnoreCase(m.eggType)) babySlug = "dmgz_bota";
            else if ("XrosWars".equalsIgnoreCase(m.eggType)) babySlug = "dmxw_chibick";
            else if ("MonsterHunter".equalsIgnoreCase(m.eggType)) babySlug = "dmh_egg_i";
            evoRoutesTv.setText("孵化路線 → " + displayMonName(babySlug));
            return;
        }

        String callSuffix = callReasons.isEmpty() ? "" : ("\n⚠ 呼叫中：" + callReasons);
        if (isGz) {
            int maxG = def != null ? GameDatabase.getMaxGCellPoints(def.stage) : 28;
            evoStatsTv.setText("力量:" + m.strength + "/4  失誤:" + m.careMistakes
                + "  G細胞:" + gVis + "/14" + (redG ? "(紅)" : "(藍)") + "[" + m.gCellPoints + "/" + maxG + "pt]"
                + "  本階戰:" + m.stageBattles + "  勝率:" + winPct + "%  屎:" + m.poopCount + "/8" + callSuffix);
        } else if (isCwaAse) {
            int maxMood = def != null ? def.conditionHearts : 5;
            int remMood = Math.max(0, maxMood - m.careMistakes);
            String trStr = m.stageTrainings >= 16 ? ("FULL(" + m.stageTrainings + ")") : (m.stageTrainings + "/16");
            evoStatsTv.setText("Mood:" + remMood + "/" + maxMood + "  飽肚:" + m.hunger + "/4"
                + "  訓練:" + trStr
                + "  本階戰:" + m.stageBattles + "  勝率:" + winPct + "%" + callSuffix);
        } else {
            int maxCond = def != null ? def.conditionHearts : 4;
            int remCond = Math.max(0, maxCond - m.careMistakes);
            int effortHearts = Math.min(4, m.stageTrainings / 4);
            evoStatsTv.setText("COND:" + remCond + "/" + maxCond + "  飽肚:" + m.hunger + "/4"
                + "  力量:" + m.strength + "/4  Effort:" + effortHearts + "/4  訓練:" + m.stageTrainings + "次"
                + "  本階戰:" + m.stageBattles + "  勝率:" + winPct + "%"
                + "  Slot6:" + (slot6 ? "已開" : "未開") + callSuffix);
        }

        StringBuilder out = new StringBuilder();
        if (def != null && def.naturalEvos != null && !def.naturalEvos.isEmpty()) {
            for (GameDatabase.NaturalEvoGroup grp : def.naturalEvos) {
                GameDatabase.MonsterDef tDef = engine.db.monsters.get(grp.targetSlug);
                String tStage = (tDef != null) ? (" [" + tDef.stage + "]") : "";
                out.append("→ ").append(displayMonName(grp.targetSlug)).append(tStage).append("：");
                if (grp.rules == null || grp.rules.isEmpty()) {
                    out.append("時間到進化");
                } else {
                    for (int i = 0; i < grp.rules.size(); i++) {
                        if (i > 0) out.append(" 或 ");
                        out.append(formatEvoRule(grp.rules.get(i)));
                    }
                }
                out.append("\n");
            }
        }

        // Jogress routes (deduped by target slug)
        Map<String, Set<String>> jogTargets = new LinkedHashMap<>();
        Map<String, String> direct = engine.db.jogressMatrix.get(m.slug);
        if (direct != null) {
            for (Map.Entry<String, String> e : direct.entrySet()) {
                String partner = "EXTERNAL_PENC".equals(e.getKey()) ? "他代PenC" : displayMonName(e.getKey());
                jogTargets.computeIfAbsent(e.getValue(), k -> new LinkedHashSet<>()).add(partner);
            }
        }
        List<GameDatabase.GenericJogressRule> gens = engine.db.genericJogress.get(m.slug);
        if (gens != null) {
            for (GameDatabase.GenericJogressRule gr : gens) {
                String attrs = (gr.attrs != null && !gr.attrs.isEmpty()) ? String.join("/", gr.attrs) : "任意";
                jogTargets.computeIfAbsent(gr.targetSlug, k -> new LinkedHashSet<>())
                    .add("Stage " + gr.stage + " " + attrs);
            }
        }
        int shownJog = 0;
        for (Map.Entry<String, Set<String>> e : jogTargets.entrySet()) {
            if (shownJog >= 6) {
                out.append("合體 → 仲有 ").append(jogTargets.size() - shownJog).append(" 條跨代／特殊合體路線…\n");
                break;
            }
            GameDatabase.MonsterDef tDef = engine.db.monsters.get(e.getKey());
            String tStage = (tDef != null) ? (" [" + tDef.stage + "]") : "";
            String partnerDesc = String.join(", ", e.getValue());
            if (partnerDesc.length() > 36) partnerDesc = partnerDesc.substring(0, 35) + "…";
            out.append("合體 → ").append(displayMonName(e.getKey())).append(tStage)
               .append("（配 ").append(partnerDesc).append("）\n");
            shownJog++;
        }

        if (out.length() == 0) {
            out.append("已達最終階段（可留意跨代對戰或冷卻備份合體）");
        } else {
            out.setLength(out.length() - 1);
        }
        evoRoutesTv.setText(out.toString());
    }

    private void showSpeedDropdownMenu(View anchor) {
        final int[] vals = new int[]{1, 10, 60, 360};
        final String[] labels = new String[]{
            "1× 正常時間",
            "10× 倍速",
            "60× 倍速 (1秒=1分鐘)",
            "360× 倍速 (1秒=6分鐘)"
        };
        Context wrapper = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog);
        PopupMenu popup = new PopupMenu(wrapper, anchor);
        Menu menu = popup.getMenu();
        int cur = engine.state.timeMultiplier;
        int checkedIdx = 0;
        for (int i = 0; i < vals.length; i++) {
            menu.add(1, i, i, labels[i]);
            if (vals[i] == cur) checkedIdx = i;
        }
        menu.setGroupCheckable(1, true, true);
        menu.getItem(checkedIdx).setChecked(true);
        popup.setOnMenuItemClickListener(item -> {
            int chosen = vals[item.getItemId()];
            engine.state.timeMultiplier = chosen;
            engine.saveNow();
            updateScaleDropdownUi();
            Toast.makeText(MainActivity.this, "時間速度已設為 " + chosen + "×", Toast.LENGTH_SHORT).show();
            return true;
        });
        popup.show();
    }

    private void showScaleDropdownMenu(View anchor) {
        Context wrapper = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog);
        PopupMenu popup = new PopupMenu(wrapper, anchor);
        Menu menu = popup.getMenu();
        int current = engine.state.displayScaleMode;
        for (int i = 0; i < PendulumShellView.SCALE_LABELS.length; i++) {
            menu.add(1, i, i, PendulumShellView.SCALE_LABELS[i]);
        }
        menu.setGroupCheckable(1, true, true);
        if (current >= 0 && current < menu.size()) {
            menu.getItem(current).setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            int chosen = item.getItemId();
            engine.state.displayScaleMode = chosen;
            engine.saveNow();
            shellView.invalidate();
            shellView.post(this::updateScaleDropdownUi);
            return true;
        });
        popup.show();
    }

    private void dismissActiveSyncDialog() {
        if (activeSyncDialog != null) {
            try {
                if (activeSyncDialog.isShowing()) activeSyncDialog.dismiss();
            } catch (Exception ignored) {
            }
            activeSyncDialog = null;
        }
    }

    private static final String[] NOTIFY_MODE_LABELS = new String[]{
        "只用電話通知",
        "只用手錶通知",
        "手錶 + 電話都通知"
    };

    private void showNotifyTargetDialog() {
        if (engine == null) return;
        dismissActiveSyncDialog();
        int current = engine.state.notifyTargetMode;
        if (current < 0 || current >= NOTIFY_MODE_LABELS.length) current = 0;
        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        activeSyncDialog = new AlertDialog.Builder(ctx)
            .setTitle("選擇邊度彈出通知")
            .setSingleChoiceItems(NOTIFY_MODE_LABELS, current, (d, which) -> {
                engine.state.notifyTargetMode = which;
                engine.saveNow();
                d.dismiss();
                Toast.makeText(
                    MainActivity.this,
                    "已設定為：" + NOTIFY_MODE_LABELS[which],
                    Toast.LENGTH_SHORT
                ).show();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showSyncDialog() {
        if (engine == null) return;
        dismissActiveSyncDialog();
        engine.saveNow();
        boolean followPhone = VPetEngine.isFollowPhoneRole(this);
        int notifyMode = engine.state.notifyTargetMode;
        if (notifyMode < 0 || notifyMode >= NOTIFY_MODE_LABELS.length) notifyMode = 0;
        String roleText = followPhone
            ? "跟從手機主體 (雙向同步)"
            : "主體 Master (負責模擬計時)";
        String ip = PetSyncManager.getLocalIpv4();
        String summary = engine.buildSyncSummary();
        String toggleText = followPhone
            ? "切換角色為「主體模式」"
            : "切換角色為「跟從手機主體」";
        boolean backupOn = VPetBackupAgent.isCloudBackupEnabled(this);
        String backupLabel = backupOn ? "雲端備份：開（轉機可還原）" : "雲端備份：關（重裝全新開始）";
        String[] options = new String[]{
            "通知裝置：" + NOTIFY_MODE_LABELS[notifyMode],
            backupLabel,
            "立即傳送手錶進度 → 手機主體",
            "立即由手機主體同步",
            "自動同步最新 (Auto Latest)",
            "傳送呢部存檔 → 另一部",
            "接收另一部存檔 ← 覆蓋呢部",
            toggleText,
            "重設存檔 (Reset 並重新揀蛋)"
        };

        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        activeSyncDialog = new AlertDialog.Builder(ctx)
            .setTitle("超數碼暴龍合集 • 同步與備份\n角色：" + roleText + "\n" + summary + "\n" + BluetoothSyncManager.getStatusText(this) + " | Wi-Fi: " + ip)
            .setItems(options, (d, which) -> {
                if (which == 0) {
                    showNotifyTargetDialog();
                } else if (which == 1) {
                    boolean nextBackup = !backupOn;
                    VPetBackupAgent.setCloudBackupEnabled(MainActivity.this, nextBackup);
                    Toast.makeText(
                        MainActivity.this,
                        nextBackup
                            ? "已開啟雲端備份（系統會喺 Wi-Fi＋充電時自動上傳）"
                            : "已關閉雲端備份（重裝唔會還原舊存檔）",
                        Toast.LENGTH_LONG
                    ).show();
                } else if (which == 2) {
                    pushWatchProgressNow();
                } else if (which == 3) {
                    autoPullFromPhoneMaster(true);
                } else if (which == 7) {
                    boolean nextFollow = !followPhone;
                    VPetEngine.setFollowPhoneRole(MainActivity.this, nextFollow);
                    if (nextFollow) {
                        syncManager.stopMasterResponder();
                        autoPullFromPhoneMaster(true);
                    } else {
                        startPhoneMasterResponder();
                    }
                    Toast.makeText(
                        MainActivity.this,
                        nextFollow ? "已切換為：跟從手機主體" : "已切換為：主體模式",
                        Toast.LENGTH_LONG
                    ).show();
                } else if (which == 8) {
                    confirmFullReset();
                } else {
                    startSyncFlow(which - 4);
                }
            })
            .setNegativeButton("取消", (d, w) -> {
                syncManager.cancel();
                if (!VPetEngine.isFollowPhoneRole(MainActivity.this)) {
                    startPhoneMasterResponder();
                }
            })
            .show();
    }

    private void confirmFullReset() {
        dismissActiveSyncDialog();
        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        activeSyncDialog = new AlertDialog.Builder(ctx)
            .setTitle("確定重設存檔？")
            .setMessage("會清除目前數碼暴龍、冷凍備份槽、關卡同圖鑑進度，同時關閉並排程清除雲端備份紀錄，重新進入揀蛋畫面（GZ / 0–9 代）。\n(解像度 / 音量 / 亮度設定會保留)")
            .setPositiveButton("確定重設", (d, w) -> {
                engine.fullResetToEggSelect();
                if (shellView != null) shellView.invalidate();
                Toast.makeText(MainActivity.this, "已重設並排程清除雲端備份！請揀選數碼蛋。", Toast.LENGTH_LONG).show();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void pushWatchProgressNow() {
        if (engine == null) return;
        String json;
        try {
            engine.saveNowInternal(false);
            json = engine.state.toJson().toString();
        } catch (Exception e) {
            Toast.makeText(this, "讀取存檔失敗：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "正在傳送最新進度返手機主體（藍牙／Wi-Fi）...", Toast.LENGTH_SHORT).show();
        PetSyncManager.SyncCallback wifiCb = new PetSyncManager.SyncCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onAlreadyUpToDate(String peerName) {}
            @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
            @Override
            public void onSentSuccess(String peerName) {
                VPetEngine.setWatchDirty(MainActivity.this, false);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "已成功傳送返 " + peerName + "！", Toast.LENGTH_LONG).show());
            }
            @Override
            public void onError(String message) {
                VPetEngine.setWatchDirty(MainActivity.this, true);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
            }
        };
        if (BluetoothSyncManager.isBluetoothReady(this)) {
            btSyncManager.pushToMaster(this, json, new PetSyncManager.SyncCallback() {
                @Override public void onStatus(String message) {}
                @Override public void onAlreadyUpToDate(String peerName) {}
                @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
                @Override
                public void onSentSuccess(String peerName) {
                    VPetEngine.setWatchDirty(MainActivity.this, false);
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "已成功透過藍牙傳送返 " + peerName + "！", Toast.LENGTH_LONG).show());
                }
                @Override
                public void onError(String message) {
                    syncManager.pushToMasterOnce(json, 6000L, wifiCb);
                }
            });
        } else {
            syncManager.pushToMasterOnce(json, 6000L, wifiCb);
        }
    }

    private void restartMasterIfNeeded() {
        if (running && engine != null && !VPetEngine.isFollowPhoneRole(this)) {
            startPhoneMasterResponder();
        }
    }

    private void startPhoneMasterResponder() {
        if (engine == null || VPetEngine.isFollowPhoneRole(this)) return;
        PetSyncManager.MasterStateProvider provider = new PetSyncManager.MasterStateProvider() {
            @Override
            public String getSaveJson() {
                try {
                    return engine.state.toJson().toString();
                } catch (Exception e) {
                    return null;
                }
            }

            @Override
            public String getSummary() {
                return engine.buildSyncSummary();
            }

            @Override
            public long getSavedMs() {
                return engine.state != null ? engine.state.lastSavedEpochMs : System.currentTimeMillis();
            }

            @Override
            public void onPushReceived(String peerName, String saveJson) {
                runOnUiThread(() -> {
                    if (engine != null && engine.applySyncedSave(saveJson)) {
                        if (shellView != null) shellView.invalidate();
                    }
                });
            }
        };
        syncManager.startMasterResponder(provider);
        btSyncManager.startServer(this, provider);
    }

    private void autoPullFromPhoneMaster(boolean showFeedback) {
        if (engine == null) return;
        // If Watch has unsynced local feeding/training edits from when it was offline,
        // PUSH them to Phone Master first so progress is never overwritten!
        if (VPetEngine.isWatchDirty(this)) {
            String json = getSharedPreferences(VPetEngine.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(VPetEngine.KEY_SAVE, null);
            if (json != null && !json.isEmpty()) {
                if (showFeedback) {
                    Toast.makeText(this, "正在將手錶進度同步返手機主體（藍牙／Wi-Fi）...", Toast.LENGTH_SHORT).show();
                }
                PetSyncManager.SyncCallback wifiPushCb = new PetSyncManager.SyncCallback() {
                    @Override public void onStatus(String message) {}
                    @Override public void onAlreadyUpToDate(String peerName) {}
                    @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
                    @Override
                    public void onSentSuccess(String peerName) {
                        VPetEngine.setWatchDirty(MainActivity.this, false);
                        if (showFeedback) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this, "已將手錶最新進度同步返 " + peerName + "！", Toast.LENGTH_SHORT).show());
                        }
                    }
                    @Override
                    public void onError(String message) {
                        if (showFeedback) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
                        }
                    }
                };
                if (BluetoothSyncManager.isBluetoothReady(this)) {
                    btSyncManager.pushToMaster(this, json, new PetSyncManager.SyncCallback() {
                        @Override public void onStatus(String message) {}
                        @Override public void onAlreadyUpToDate(String peerName) {}
                        @Override public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {}
                        @Override
                        public void onSentSuccess(String peerName) {
                            VPetEngine.setWatchDirty(MainActivity.this, false);
                            if (showFeedback) {
                                runOnUiThread(() -> Toast.makeText(MainActivity.this, "已將手錶最新進度同步返 " + peerName + "！", Toast.LENGTH_SHORT).show());
                            }
                        }
                        @Override
                        public void onError(String message) {
                            syncManager.pushToMasterOnce(json, showFeedback ? 6000L : 3500L, wifiPushCb);
                        }
                    });
                } else {
                    syncManager.pushToMasterOnce(json, showFeedback ? 6000L : 3500L, wifiPushCb);
                }
                return;
            }
        }
        if (showFeedback) {
            Toast.makeText(this, "正在由手機主體同步（藍牙／Wi-Fi）...", Toast.LENGTH_SHORT).show();
        }
        PetSyncManager.SyncCallback wifiPullCb = new PetSyncManager.SyncCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onSentSuccess(String peerName) {}
            @Override public void onAlreadyUpToDate(String peerName) {}
            @Override
            public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {
                runOnUiThread(() -> {
                    boolean ok = engine.applySyncedSave(saveJson);
                    if (shellView != null) shellView.invalidate();
                    if (ok && showFeedback) {
                        Toast.makeText(MainActivity.this, "已同步手機主體：" + summary, Toast.LENGTH_SHORT).show();
                    }
                });
            }
            @Override
            public void onError(String message) {
                if (showFeedback) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
                }
            }
        };
        if (BluetoothSyncManager.isBluetoothReady(this)) {
            btSyncManager.pullFromMaster(this, new PetSyncManager.SyncCallback() {
                @Override public void onStatus(String message) {}
                @Override public void onSentSuccess(String peerName) {}
                @Override public void onAlreadyUpToDate(String peerName) {}
                @Override
                public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {
                    runOnUiThread(() -> {
                        boolean ok = engine.applySyncedSave(saveJson);
                        if (shellView != null) shellView.invalidate();
                        if (ok && showFeedback) {
                            Toast.makeText(MainActivity.this, "已透過藍牙同步：" + summary, Toast.LENGTH_SHORT).show();
                        }
                    });
                }
                @Override
                public void onError(String message) {
                    syncManager.pullFromMasterOnce(showFeedback ? 6000L : 3500L, wifiPullCb);
                }
            });
        } else {
            syncManager.pullFromMasterOnce(showFeedback ? 6000L : 3500L, wifiPullCb);
        }
    }

    private void startSyncFlow(int choice) {
        if (engine == null) return;
        String myJson;
        long mySavedMs;
        String mySummary;
        try {
            engine.saveNow();
            myJson = engine.state.toJson().toString();
            mySavedMs = engine.state.lastSavedEpochMs;
            mySummary = engine.buildSyncSummary();
        } catch (Exception e) {
            Toast.makeText(this, "讀取存檔失敗：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }

        Context ctx = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        AlertDialog progress = new AlertDialog.Builder(ctx)
            .setTitle("手錶 ↔ 手機 同步中")
            .setMessage("準備連線...")
            .setCancelable(true)
            .setNegativeButton("取消", (d, w) -> {
                syncManager.cancel();
                restartMasterIfNeeded();
            })
            .setOnCancelListener(d -> {
                syncManager.cancel();
                restartMasterIfNeeded();
            })
            .show();
        activeSyncDialog = progress;

        PetSyncManager.SyncCallback cb = new PetSyncManager.SyncCallback() {
            @Override
            public void onStatus(String message) {
                runOnUiThread(() -> {
                    if (progress.isShowing()) progress.setMessage(message);
                });
            }

            @Override
            public void onSentSuccess(String peerName) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, "已成功傳送存檔到 " + peerName + "！", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onAlreadyUpToDate(String peerName) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, "同 " + peerName + " 已經係最新存檔！", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onSaveReceived(String peerName, String summary, String saveJson, long peerSavedMs) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Context dlgCtx = new ContextThemeWrapper(MainActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
                    activeSyncDialog = new AlertDialog.Builder(dlgCtx)
                        .setTitle("收到同步存檔")
                        .setMessage("來自：" + peerName + "\n數碼暴龍：" + summary + "\n\n確定要用呢個存檔覆蓋而家呢部裝置嗎？\n(解像度 / 音量 / 亮度設定會保留)")
                        .setPositiveButton("覆蓋同步", (d, w) -> {
                            boolean ok = engine.applySyncedSave(saveJson);
                            shellView.invalidate();
                            Toast.makeText(
                                MainActivity.this,
                                ok ? "同步完成！Widget 亦已更新。" : "存檔格式錯誤，同步失敗。",
                                Toast.LENGTH_LONG
                            ).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    dismissActiveSyncDialog();
                    restartMasterIfNeeded();
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        };

        if (choice == 0) {
            syncManager.startAutoLatest(myJson, mySummary, mySavedMs, cb);
        } else if (choice == 1) {
            syncManager.startSend(myJson, mySummary, mySavedMs, cb);
        } else {
            syncManager.startReceive(cb);
        }
    }

    private void applyImmersiveFullscreen() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VPetEngine.foregroundActive = true;
        applyImmersiveFullscreen();
        engine.reloadFromDisk();
        shellView.post(this::updateScaleDropdownUi);
        VPetNotificationHelper.clearCareAlerts(this);
        if (VPetEngine.isFollowPhoneRole(this)) {
            syncManager.stopMasterResponder();
            btSyncManager.stopServer();
            autoPullFromPhoneMaster(false);
        } else {
            startPhoneMasterResponder();
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
        running = true;
        lastFrameNanos = System.nanoTime();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onPause() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        engine.prongLink.stopSession();
        syncManager.cancel();
        syncManager.stopMasterResponder();
        btSyncManager.stopServer();
        dismissActiveSyncDialog();
        engine.saveNowInternal(false);
        VPetEngine.foregroundActive = false;
        VPetBackgroundService.startSafely(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(debouncedPushRunnable);
        engine.prongLink.stopSession();
        syncManager.cancel();
        syncManager.stopMasterResponder();
        btSyncManager.stopServer();
        dismissActiveSyncDialog();
        engine.saveNowInternal(false);
        VPetEngine.foregroundActive = false;
        VPetBackgroundService.startSafely(this);
        engine.sound.release();
        super.onDestroy();
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        float dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = frameTimeNanos;
        if (dt < 0f || dt > 0.25f) dt = 0.016f;

        engine.update(dt);
        if (engine.syncDialogRequested) {
            engine.syncDialogRequested = false;
            showSyncDialog();
        }
        if (evoPanel != null && evoPanel.getVisibility() == View.VISIBLE) {
            if ((frameTimeNanos % 1_000_000_000L) < 35_000_000L || lastEvoSig.isEmpty()) {
                updateEvoPanel(false);
            }
        }
        shellView.invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        long now = System.currentTimeMillis();
        // Suppress accelerometer jiggle while user is actively tapping the touchscreen during COUNT!
        if (engine != null && (now - engine.lastTapShakeMs) < 450L) {
            return;
        }
        float ax = event.values[0];
        float ay = event.values[1];
        float az = event.values[2];
        float mag = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        float signedDelta = mag - SensorManager.GRAVITY_EARTH;

        if (!shakeArmed) {
            // Re-arm only after swing decelerates / reverses below +1.1 m/s^2
            if (signedDelta < 1.1f) {
                shakeArmed = true;
            }
        } else if (signedDelta > 4.2f && (now - lastShakeMs) >= 180L) {
            shakeArmed = false;
            lastShakeMs = now;
            if (engine != null) {
                engine.registerShake();
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Support Galaxy Watch Ultra Action/Back buttons & S25 Ultra Volume buttons as physical A / B / C!
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_STEM_1) {
            engine.pressA();
            shellView.invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_STEM_2 || keyCode == KeyEvent.KEYCODE_STEM_PRIMARY) {
            engine.pressB();
            shellView.invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (engine.mode != VPetEngine.ScreenMode.IDLE || engine.selectedIcon != -1) {
                engine.pressC();
                shellView.invalidate();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }
}
