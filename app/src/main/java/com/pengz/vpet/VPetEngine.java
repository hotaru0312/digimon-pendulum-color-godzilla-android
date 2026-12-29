package com.pengz.vpet;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

public class VPetEngine {

    public static final String PREFS_NAME = "pengz_vpet_prefs";
    public static final String KEY_SAVE = "save_json_v1";
    public static final String KEY_FOLLOW_PHONE_ROLE = "device_follow_phone_master";
    public static final String KEY_WATCH_DIRTY_PUSH = "watch_dirty_pending_push";

    public static volatile boolean foregroundActive = false;

    public interface LocalSaveListener {
        void onLocalUserSave(String saveJson, long savedMs);
    }

    public LocalSaveListener localSaveListener = null;

    public static int getNotifyTargetMode(Context ctx) {
        if (ctx == null) return 0;
        try {
            String saved = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SAVE, null);
            if (saved != null && !saved.isEmpty()) {
                return new JSONObject(saved).optInt("notifyTargetMode", 0);
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    public static boolean isWatchDirty(Context ctx) {
        if (ctx == null) return false;
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WATCH_DIRTY_PUSH, false);
    }

    public static void setWatchDirty(Context ctx, boolean dirty) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WATCH_DIRTY_PUSH, dirty)
            .apply();
    }

    /**
     * Applies an incoming synced save directly to SharedPreferences while preserving this
     * device's local display/volume/brightness settings, and immediately refreshes 2x2 widgets.
     */
    public static boolean applySyncedSaveToPrefs(Context ctx, String saveJson) {
        if (ctx == null || saveJson == null || saveJson.isEmpty()) return false;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String existingStr = prefs.getString(KEY_SAVE, null);
            int keepScale = 0;
            int keepLayout = 0;
            int keepBright = 5;
            int keepVol = SoundEngine.VOL_LOUD;
            if (existingStr != null && !existingStr.isEmpty()) {
                PetState existing = PetState.fromJson(new JSONObject(existingStr));
                keepScale = existing.displayScaleMode;
                keepLayout = existing.uiLayoutMode;
                keepBright = existing.brightnessStep;
                keepVol = existing.volumeLevel;
            }
            PetState incoming = PetState.fromJson(new JSONObject(saveJson));
            incoming.displayScaleMode = keepScale;
            incoming.uiLayoutMode = keepLayout;
            incoming.brightnessStep = keepBright;
            incoming.volumeLevel = keepVol;

            prefs.edit().putString(KEY_SAVE, incoming.toJson().toString()).apply();
            VPetWidgetProvider.updateAllWidgets(ctx);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isHardwareWatch(Context ctx) {
        if (ctx == null) return false;
        int uiType = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK;
        return (uiType == Configuration.UI_MODE_TYPE_WATCH)
            || ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WATCH);
    }

    /**
     * When true, this device (default: Galaxy Watch Ultra) strictly mirrors the Phone Master:
     * it does NOT simulate independent hunger/poop aging and does NOT emit duplicate care notifications.
     */
    public static boolean isFollowPhoneRole(Context ctx) {
        if (ctx == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_FOLLOW_PHONE_ROLE)) {
            return isHardwareWatch(ctx);
        }
        return prefs.getBoolean(KEY_FOLLOW_PHONE_ROLE, false);
    }

    public static void setFollowPhoneRole(Context ctx, boolean follow) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FOLLOW_PHONE_ROLE, follow)
            .apply();
    }

    public enum ScreenMode {
        BOOT_SPLASH,
        LOAD_RESET_MENU,
        RESET_CONFIRM,
        CLOCK_SET,
        EGG_SELECT,
        IDLE,
        CLOCK_VIEW,
        MENU_LIST,
        HEAL_SELECT,
        STATS_VIEW,
        ALBUM_LIST,
        ALBUM_CUTIN,
        FEED_ANIM,
        REFUSE_ANIM,
        TRAIN_READY,
        TRAIN_COUNT,
        DMC1_TRAIN_HIGHLOW,
        DMH_TRAIN_STOPBAR,
        DMC3_TRAIN_MASH,
        DMC4_TRAIN_STOPNUM,
        TRAIN_PLAY,
        TRAIN_RESULT,
        QUEST_SELECT,
        QUEST_WARNING,
        QUEST_ENEMY_APPEAR,
        BATTLE_START_BANNER,
        CONNECT_LINK_WAIT,
        CODE_ENTRY,
        SIM_PARTNER_SELECT,
        BACKUP_SELECT,
        BATTLE_CUTIN,
        BATTLE_READY,
        BATTLE_COUNT,
        BATTLE_MODE_CHANGE,
        BATTLE_PLAY,
        BATTLE_RESULT,
        QUEST_CLEAR,
        JOGRESS_BANNER,
        JOGRESS_ANIM,
        EVOLVE_ANIM,
        WASH_ANIM,
        HEAL_ANIM,
        ENCOUNTER_ALERT,
        SETTINGS_MENU,
        POWER_OFF_SLEEP
    }

    private final Context context;
    private final boolean headless;
    public final GameDatabase db;
    public final SpriteBank sprites;
    public final SoundEngine sound;
    public final ProngLinkManager prongLink;
    private final Random rng = new Random();

    public PetState state = new PetState();
    public ScreenMode mode = ScreenMode.BOOT_SPLASH;

    // Top 4 (0..3) + Bottom 3 (4..6) selectable icons; icon 7 is Call Sign
    public int selectedIcon = -1;

    // Generic list menu state
    public String menuId = "";
    public String menuTitle = "";
    public String[] menuItems = new String[0];
    public int menuCursor = 0;

    // Heal submenu cursor: 0 = Sickness (... bubble), 1 = Injury (skull)
    public int healCursor = 0;

    // Clock set state
    public int editHour = 12;
    public int editMinute = 0;
    public boolean clockSetFromBoot = false;

    // Egg select state
    public int eggCursor = 0; // 0 = Godzilla, 1 = Ghidorah
    public int backupPickerPurpose = 0; // 0 = CHANGE/SWAP, 1 = BATTLE, 2 = JOGRESS, 3 = DELETE
    public int backupPickerCursor = 0;
    public int backupDeleteSlotIndex = -1;

    // Stats (7 authentic Bandai pages!) & Album state
    public int statsPage = 0; // 0..6
    public List<Integer> albumSlots = new ArrayList<>();
    public List<String> albumSlugs = new ArrayList<>();
    public int albumIndex = 0;

    // Idle roaming animation state
    public float petX = 30f;
    public int petDir = -1;
    public float animTimer = 0f;
    public int animStep = 0;
    private float roamMoveAccum = 0f;
    private float simSecondAccum = 0f;
    private int lastCheckedClockMinute = -1;

    // Feed / Wash / Heal / Refuse / Evolution transient state
    public boolean feedingMeat = true;
    public String evolveFromSlug = "";
    public String evolveToSlug = "";
    public String jogressPartnerSlug = "";

    // Training state
    public int targetShakeColor = GameDatabase.COLOR_BLUE;
    public int shakeCount = 0;
    public int computedSuperHits = 0;
    public boolean anguirusAssist = false;
    public volatile long lastTapShakeMs = 0L;

    // Battle / Quest state
    public enum BattleKind { QUEST, CONNECT_PENC_GZ, CONNECT_PENC_EXT, CONNECT_DMC, RANDOM_ENCOUNTER }
    public BattleKind battleKind = BattleKind.QUEST;
    public int questIndex = 0;
    public int questRoundIndex = 0;
    public boolean questGMonTriggerPending = false;
    public String questUnlockBanner = "";

    public String enemySlug = "agu";
    public String enemyAttr = "Vaccine";
    public int enemyPower = 20;
    public String enemyPattern = "11111";
    public int enemyHandicap = 0;

    public String battleDisplayPlayerSlug = "agu";
    public boolean modeChangedThisBattle = false;
    public int playerHp = 3;
    public int enemyHp = 3;
    public int exchangeIndex = 0;
    public boolean[] playerExchangeHit = new boolean[5];
    public boolean[] enemyExchangeHit = new boolean[5];
    public int[] playerExchangeDmg = new int[5];
    public int[] enemyExchangeDmg = new int[5];
    public boolean[] playerExchangeSuper = new boolean[5];
    public boolean[] enemyExchangeSuper = new boolean[5];
    public boolean battleWon = false;

    // Watch <-> Phone Link & Code Entry state
    public String pendingLinkMode = "BATTLE_PENC";
    public String myOfflineCode = "0000";
    public int[] codeDigits = {0, 0, 0, 0};
    public int codeCursor = 0;
    public List<String> simPartnerSlugs = new ArrayList<>();
    public int simPartnerCursor = 0;

    // Authentic DMC Ver.1 (5-round High/Low) & MH 20th (Stop-Bar meter) training state
    public int dmc1Round = 0;
    public int dmc1Hits = 0;
    public int dmc1LastHit = -1; // -1 none, 0 miss, 1 hit
    public int dmc1LastChoice = -1; // -1 none, 0 HI(A), 1 LO(B)
    public int[] dmc1Results = new int[]{-1, -1, -1, -1, -1};
    public int[] dmc1Pattern = new int[]{0, 1, 0, 1, 1}; // 0=high(A), 1=low(B) opponent dodge
    public float dmhBarValue = 0f; // 0..100
    public float dmhBarDir = 1f;
    public boolean dmhBarStopped = false;
    public float dmhBarSpeed = 115f;
    public int dmc3MashPower = 0; // 0..100
    public float dmc4Counter = 0f; // 0..100
    public boolean dmc4Stopped = false;
    public boolean simForJogress = false;

    // Random Encounter state
    public String pendingEncounterSlug = "";

    public static class BgTickReport {
        public boolean hasSave = false;
        public boolean hatched = false;
        public boolean hungerAlert = false;
        public boolean poopAlert = false;
        public int poopCount = 0;
        public boolean strengthAlert = false;
        public boolean sleepLightsAlert = false;
        public boolean sickOrInjuredAlert = false;
        public boolean evolvedAlert = false;
        public String prevMonsterNameZh = "";
        public boolean dyingAlert = false;
        public boolean deadAlert = false;
        public boolean leftTraitedEgg = false;
        public boolean encounterAlert = false;
        public String encounterEnemySlug = "";
        public String encounterEnemyNameZh = "";

        public String activeSlug = "bota";
        public String activeNameZh = "黑球獸";
        public boolean isEgg = false;
        public String eggType = "Godzilla";
        public boolean isDead = false;
        public boolean isColdMode = false;
        public String statusSummary = "";
    }

    public VPetEngine(Context ctx) {
        this(ctx, false);
    }

    public VPetEngine(Context ctx, boolean headless) {
        this.context = ctx.getApplicationContext();
        this.headless = headless;
        this.db = new GameDatabase();
        this.db.load(this.context);
        this.sprites = headless ? null : new SpriteBank(this.context);
        this.sound = new SoundEngine(this.context, headless);
        this.prongLink = headless ? null : new ProngLinkManager();
        if (!headless) {
            loadOrInit();
        }
    }

    public synchronized void reloadFromDisk() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_SAVE, null);
        if (saved != null && !saved.isEmpty()) {
            try {
                state = PetState.fromJson(new JSONObject(saved));
                sound.setVolumeLevel(state.volumeLevel);
                catchUpOfflineTime();
                PetState.MonsterInstance m = state.active;
                if (m.pendingEncounterSlug != null && !m.pendingEncounterSlug.isEmpty()) {
                    long now = System.currentTimeMillis();
                    if (now <= m.pendingEncounterExpiryMs && !m.dead && !m.dying && !m.asleep && !m.coldMode) {
                        this.pendingEncounterSlug = m.pendingEncounterSlug;
                        m.pendingEncounterSlug = "";
                        m.pendingEncounterExpiryMs = 0L;
                        this.mode = ScreenMode.ENCOUNTER_ALERT;
                        this.animTimer = 0f;
                        sound.playGodzillaEncounterTheme();
                        saveNow();
                        return;
                    } else {
                        m.pendingEncounterSlug = "";
                        m.pendingEncounterExpiryMs = 0L;
                        saveNow();
                    }
                }
                if (mode == ScreenMode.BOOT_SPLASH) {
                    mode = ScreenMode.IDLE;
                }
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized void loadOrInit() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_SAVE, null);
        if (saved != null && !saved.isEmpty()) {
            try {
                state = PetState.fromJson(new JSONObject(saved));
                sound.setVolumeLevel(state.volumeLevel);
                catchUpOfflineTime();
                mode = ScreenMode.IDLE;
                return;
            } catch (Exception ignored) {
            }
        }
        state = new PetState();
        sound.setVolumeLevel(state.volumeLevel);
        mode = ScreenMode.BOOT_SPLASH;
        animTimer = 0f;
        sound.play("boot");
    }

    public synchronized void saveNow() {
        saveNowInternal(true);
    }

    public synchronized void saveNowInternal(boolean notifyWatchPush) {
        try {
            if (!headless) {
                state.volumeLevel = sound.getVolumeLevel();
            }
            long nowMs = System.currentTimeMillis();
            state.lastSavedEpochMs = nowMs;
            String json = state.toJson().toString();
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SAVE, json)
                .apply();
            if (!headless) {
                VPetWidgetProvider.updateAllWidgets(context);
                if (notifyWatchPush && localSaveListener != null) {
                    localSaveListener.onLocalUserSave(json, nowMs);
                }
                if (VPetBackupAgent.isCloudBackupEnabled(context)) {
                    try {
                        new android.app.backup.BackupManager(context).dataChanged();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Advances V-Pet lifecycle simulation in the background (when MainActivity is paused/closed)
     * and returns any care transitions so VPetNotificationHelper can push Watch Ultra / S25 Ultra alerts.
     */
    public synchronized BgTickReport tickBackgroundSimulation() {
        BgTickReport rep = new BgTickReport();
        if (foregroundActive) {
            return null;
        }
        // Watch-Follow mode: NEVER emit duplicate care notifications or simulate independently!
        if (isFollowPhoneRole(context)) {
            return rep;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_SAVE, null);
        if (saved == null || saved.isEmpty()) {
            return rep;
        }
        try {
            state = PetState.fromJson(new JSONObject(saved));
        } catch (Exception e) {
            return rep;
        }
        rep.hasSave = true;

        long now = System.currentTimeMillis();
        long elapsedRealSec = Math.max(0L, (now - state.lastSavedEpochMs) / 1000L);
        state.lastSavedEpochMs = now;

        PetState.MonsterInstance m = state.active;
        boolean wasEgg = m.isEgg;
        String prevSlug = m.slug;
        GameDatabase.MonsterDef prevDef = db.monsters.get(prevSlug);
        String prevNameZh = (prevDef != null && prevDef.nameZh != null && !prevDef.nameZh.isEmpty())
            ? prevDef.nameZh : prevSlug;

        boolean wasCallHunger = m.callHungerActive;
        int prevStarvation = m.starvationCount;
        boolean wasCallStrength = m.callStrengthActive;
        int prevPoop = m.poopCount;
        boolean wasCallSleep = m.callSleepActive;
        boolean wasSick = m.sick;
        boolean wasInjured = m.injured;
        boolean wasDying = m.dying;
        boolean wasDead = m.dead;

        if (elapsedRealSec >= 1 && !m.dead && !m.coldMode) {
            long mult = Math.max(1, state.timeMultiplier);
            long simTotal = Math.min(elapsedRealSec * mult, 72L * 3600L);
            long step = 30L;
            while (simTotal > 0 && !m.dead) {
                long dt = Math.min(step, simTotal);
                if (m.dying) {
                    m.dyingSecondsLeft -= dt;
                    if (m.dyingSecondsLeft <= 0f) {
                        finalizeDeath();
                    }
                } else {
                    advanceSimulationSeconds(dt, false);
                }
                simTotal -= dt;
            }

            // Check predetermined Random Encounter schedule in background
            if (!m.isEgg && !m.dead && !m.dying && !m.asleep && !m.coldMode) {
                GameDatabase.MonsterDef curDef = getActiveDef();
                Calendar cal = getDeviceClock();
                int curH = cal.get(Calendar.HOUR_OF_DAY);
                int curM = cal.get(Calendar.MINUTE);
                int dayStamp = cal.get(Calendar.DAY_OF_YEAR) * 1440 + (curH * 60 + curM);
                if (curDef.canBattle && m.dp > 0 && m.hunger > 0 && m.lastEncounterDayMinute != dayStamp) {
                    if (curDef.timeGroup >= 0 && curDef.timeGroup < db.encounterTimes.size()
                        && curDef.opponentGroup >= 0 && curDef.opponentGroup < db.encounterOpponents.size()) {
                        String hhmm = String.format("%02d:%02d", curH, curM);
                        List<String> times = db.encounterTimes.get(curDef.timeGroup);
                        if (times.contains(hhmm)) {
                            m.lastEncounterDayMinute = dayStamp;
                            List<String> opps = db.encounterOpponents.get(curDef.opponentGroup);
                            if (!opps.isEmpty()) {
                                int ptr = m.encounterPointer % opps.size();
                                String oppSlug = opps.get(ptr);
                                m.encounterPointer = (ptr + 1) % opps.size();
                                if (oppSlug != null && !oppSlug.isEmpty()) {
                                    m.pendingEncounterSlug = oppSlug;
                                    m.pendingEncounterExpiryMs = now + 5L * 60_000L;
                                    rep.encounterAlert = true;
                                    rep.encounterEnemySlug = oppSlug;
                                    GameDatabase.MonsterDef oppDef = db.monsters.get(oppSlug);
                                    rep.encounterEnemyNameZh = (oppDef != null && oppDef.nameZh != null)
                                        ? oppDef.nameZh : oppSlug;
                                }
                            }
                        }
                    }
                }
            }
            saveNow();
        }

        GameDatabase.MonsterDef curDef = getActiveDef();
        rep.isEgg = m.isEgg;
        rep.eggType = m.eggType;
        rep.isDead = m.dead;
        rep.isColdMode = m.coldMode;
        rep.activeSlug = m.slug;
        rep.activeNameZh = m.isEgg ? ("哥斯拉數碼蛋".equals(m.eggType) || "Godzilla".equalsIgnoreCase(m.eggType) ? "哥斯拉數碼蛋" : "基多拉數碼蛋")
            : ((curDef != null && curDef.nameZh != null && !curDef.nameZh.isEmpty()) ? curDef.nameZh : m.slug);

        rep.hatched = wasEgg && !m.isEgg;
        rep.evolvedAlert = !wasEgg && !m.isEgg && !prevSlug.equals(m.slug) && !m.dead;
        rep.prevMonsterNameZh = prevNameZh;
        rep.dyingAlert = !wasDying && m.dying;
        rep.deadAlert = !wasDead && m.dead;
        rep.leftTraitedEgg = m.leftTraitedEgg;
        rep.sickOrInjuredAlert = ((!wasSick && m.sick) || (!wasInjured && m.injured)) && !m.dying && !m.dead;
        rep.poopCount = m.poopCount;
        rep.poopAlert = (m.poopCount > prevPoop) && !m.dying && !m.dead;
        rep.hungerAlert = (((!wasCallHunger && m.callHungerActive) || (m.starvationCount > prevStarvation))
            && !m.isEgg && !m.dying && !m.dead);
        rep.strengthAlert = (!wasCallStrength && m.callStrengthActive) && !m.isEgg && !m.dying && !m.dead;
        rep.sleepLightsAlert = (!wasCallSleep && m.callSleepActive) && !m.isEgg && !m.dying && !m.dead;

        if (m.dead) {
            rep.statusSummary = "已離世 • 點擊重新孵化數碼蛋";
        } else if (m.isEgg) {
            rep.statusSummary = "數碼蛋孵化中...";
        } else if (m.coldMode) {
            rep.statusSummary = "冷凍睡眠中 (Cold Mode)";
        } else if (m.dying) {
            rep.statusSummary = "⚠️ 瀕死危險！快打開搖擺救命！";
        } else if (m.asleep) {
            rep.statusSummary = m.lightsOff ? "睡眠中 (已熄燈)" : "⚠️ 瞓著咗未熄燈！";
        } else {
            int visG = getActiveVisibleGCells();
            rep.statusSummary = "飽肚 " + m.hunger + "/4 • 體力 " + m.strength + "/4 • 大便 " + m.poopCount + " • G細胞 " + visG;
        }
        return rep;
    }

    public synchronized void catchUpOfflineTime() {
        if (isFollowPhoneRole(context)) {
            return;
        }
        long now = System.currentTimeMillis();
        long elapsedRealSec = Math.max(0L, (now - state.lastSavedEpochMs) / 1000L);
        state.lastSavedEpochMs = now;
        if (elapsedRealSec <= 1 || state.active.dead || state.active.coldMode || state.active.isEgg) {
            return;
        }
        long simTotal = Math.min(elapsedRealSec, 72L * 3600L);
        long step = 30L;
        while (simTotal > 0 && !state.active.dead && !state.active.dying) {
            long dt = Math.min(step, simTotal);
            advanceSimulationSeconds(dt, true);
            simTotal -= dt;
        }
    }

    public Calendar getDeviceClock() {
        long virtualMs = System.currentTimeMillis() + (state.clockOffsetSeconds * 1000L);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(virtualMs);
        return cal;
    }

    public GameDatabase.MonsterDef getActiveDef() {
        GameDatabase.MonsterDef d = db.monsters.get(state.active.slug);
        return d != null ? d : db.monsters.get("bota");
    }

    public String getActiveVersion() {
        String egg = state.active.eggType;
        if ("VirusBusters".equalsIgnoreCase(egg) || "vbuc".equals(state.active.version)) return "vbuc";
        if ("NatureSpirits".equalsIgnoreCase(egg) || "nspc".equals(state.active.version)) return "nspc";
        if ("DeepSavers".equalsIgnoreCase(egg) || "dsac".equals(state.active.version)) return "dsac";
        if ("NightmareSoldiers".equalsIgnoreCase(egg) || "nsoc".equals(state.active.version)) return "nsoc";
        if ("WindGuardians".equalsIgnoreCase(egg) || "wguc".equals(state.active.version)) return "wguc";
        if ("MetalEmpire".equalsIgnoreCase(egg) || "memc".equals(state.active.version)) return "memc";
        if ("SaiyuWarriors".equalsIgnoreCase(egg) || "swac".equals(state.active.version)) return "swac";
        if ("TohoBraves".equalsIgnoreCase(egg) || "tbrc".equals(state.active.version)) return "tbrc";
        if ("CelestialWalker".equalsIgnoreCase(egg) || "cwac".equals(state.active.version)) return "cwac";
        if ("AstralSentinel".equalsIgnoreCase(egg) || "asec".equals(state.active.version)) return "asec";
        if ("DMC1".equalsIgnoreCase(egg) || "dmc1".equals(state.active.version)) return "dmc1";
        if ("DMC2".equalsIgnoreCase(egg) || "dmc2".equals(state.active.version)) return "dmc2";
        if ("DMC3".equalsIgnoreCase(egg) || "dmc3".equals(state.active.version)) return "dmc3";
        if ("DMC4".equalsIgnoreCase(egg) || "dmc4".equals(state.active.version)) return "dmc4";
        if ("DMC5".equalsIgnoreCase(egg) || "dmc5".equals(state.active.version)) return "dmc5";
        if ("BrickGodzilla".equalsIgnoreCase(egg) || "dmgz".equals(state.active.version)) return "dmgz";
        if ("XrosWars".equalsIgnoreCase(egg) || "dmxw".equals(state.active.version)) return "dmxw";
        if ("MonsterHunter".equalsIgnoreCase(egg) || "dmh".equals(state.active.version)) return "dmh";
        if (state.active.slug != null) {
            if (state.active.slug.startsWith("vb_")) return "vbuc";
            if (state.active.slug.startsWith("nsp_")) return "nspc";
            if (state.active.slug.startsWith("dsa_")) return "dsac";
            if (state.active.slug.startsWith("nso_")) return "nsoc";
            if (state.active.slug.startsWith("wgu_")) return "wguc";
            if (state.active.slug.startsWith("mem_")) return "memc";
            if (state.active.slug.startsWith("swa_")) return "swac";
            if (state.active.slug.startsWith("tbr_")) return "tbrc";
            if (state.active.slug.startsWith("cwa_")) return "cwac";
            if (state.active.slug.startsWith("ase_")) return "asec";
            if (state.active.slug.startsWith("dmc1_")) return "dmc1";
            if (state.active.slug.startsWith("dmc2_")) return "dmc2";
            if (state.active.slug.startsWith("dmc3_")) return "dmc3";
            if (state.active.slug.startsWith("dmc4_")) return "dmc4";
            if (state.active.slug.startsWith("dmc5_")) return "dmc5";
            if (state.active.slug.startsWith("dmgz_")) return "dmgz";
            if (state.active.slug.startsWith("dmxw_")) return "dmxw";
            if (state.active.slug.startsWith("dmh_")) return "dmh";
        }
        return "gz";
    }

    public boolean isActiveDmc1() {
        return "dmc1".equals(getActiveVersion());
    }

    public boolean isActiveDmh() {
        return "dmh".equals(getActiveVersion());
    }

    public boolean isActiveBrickColor() {
        String v = getActiveVersion();
        return "dmc1".equals(v) || "dmc2".equals(v) || "dmc3".equals(v)
            || "dmc4".equals(v) || "dmc5".equals(v) || "dmgz".equals(v)
            || "dmxw".equals(v) || "dmh".equals(v);
    }

    public boolean isActiveZeroVb() {
        // Returns true for ANY non-Godzilla PenC/DMC/DMH version: no G-Cells!
        return !"gz".equals(getActiveVersion());
    }

    public boolean isSlot6UnlockedForActive() {
        String ver = getActiveVersion();
        if ("vbuc".equals(ver)) return state.vbucSlot6Unlocked;
        if ("nspc".equals(ver)) return state.nspSlot6Unlocked;
        if ("dsac".equals(ver)) return state.dsaSlot6Unlocked;
        if ("nsoc".equals(ver)) return state.nsoSlot6Unlocked;
        if ("wguc".equals(ver)) return state.wguSlot6Unlocked;
        if ("memc".equals(ver)) return state.memSlot6Unlocked;
        if ("swac".equals(ver)) return state.swaSlot6Unlocked;
        if ("tbrc".equals(ver)) return state.tbrSlot6Unlocked;
        if ("cwac".equals(ver)) return state.cwaSlot6Unlocked;
        if ("asec".equals(ver)) return state.aseSlot6Unlocked;
        return false;
    }

    public void unlockCrossVersionBattle(String enemyVersion) {
        String myVer = getActiveVersion();
        if (enemyVersion == null || enemyVersion.isEmpty() || enemyVersion.equals(myVer)) return;
        if ("vbuc".equals(myVer)) state.vbucSlot6Unlocked = true;
        else if ("nspc".equals(myVer)) state.nspSlot6Unlocked = true;
        else if ("dsac".equals(myVer)) state.dsaSlot6Unlocked = true;
        else if ("nsoc".equals(myVer)) state.nsoSlot6Unlocked = true;
        else if ("wguc".equals(myVer)) state.wguSlot6Unlocked = true;
        else if ("memc".equals(myVer)) state.memSlot6Unlocked = true;
        else if ("swac".equals(myVer)) state.swaSlot6Unlocked = true;
        else if ("tbrc".equals(myVer)) state.tbrSlot6Unlocked = true;
        else if ("cwac".equals(myVer)) state.cwaSlot6Unlocked = true;
        else if ("asec".equals(myVer)) state.aseSlot6Unlocked = true;

        if ("vbuc".equals(enemyVersion)) state.unlockedBackgroundIds.add("vbu_field");
        else if ("nspc".equals(enemyVersion)) state.unlockedBackgroundIds.add("nsp_field");
        else if ("dsac".equals(enemyVersion)) state.unlockedBackgroundIds.add("dsa_field");
        else if ("nsoc".equals(enemyVersion)) state.unlockedBackgroundIds.add("nso_field");
        else if ("wguc".equals(enemyVersion)) state.unlockedBackgroundIds.add("wgu_field");
        else if ("memc".equals(enemyVersion)) state.unlockedBackgroundIds.add("mem_field");
        else if ("swac".equals(enemyVersion)) state.unlockedBackgroundIds.add("swa_field");
        else if ("tbrc".equals(enemyVersion)) state.unlockedBackgroundIds.add("tbr_field");
        else if ("cwac".equals(enemyVersion)) state.unlockedBackgroundIds.add("cwa_field");
        else if ("asec".equals(enemyVersion)) state.unlockedBackgroundIds.add("ase_field");
        else if ("gz".equals(enemyVersion)) state.unlockedBackgroundIds.add("gcell_1");

        if (!"gz".equals(myVer) && !"gz".equals(enemyVersion)) {
            state.unlockedBackgroundIds.add("vbu_net");
        }
        saveNow();
    }

    public int getActiveVisibleGCells() {
        if (state.active.isEgg || isActiveZeroVb()) return 0;
        return GameDatabase.getVisibleGCells(getActiveDef().stage, state.active.gCellPoints);
    }

    public boolean isActiveRedGCells() {
        if (isActiveZeroVb()) return false;
        return GameDatabase.isRedGCells(getActiveVisibleGCells());
    }

    public int getActiveEffectivePower() {
        if (state.active.isEgg) return 0;
        GameDatabase.MonsterDef def = getActiveDef();
        int visG = getActiveVisibleGCells();
        int bonus = GameDatabase.getPowerBonus(
            def.stage,
            state.active.strength >= 4,
            state.active.traitedEgg,
            !isActiveZeroVb() && GameDatabase.isRedGCells(visG)
        );
        return def.power + bonus;
    }

    public GameDatabase.BackgroundDef getCurrentBackgroundDef() {
        for (GameDatabase.BackgroundDef b : db.backgrounds) {
            if (b.id.equals(state.selectedBackgroundId)) return b;
        }
        return db.backgrounds.get(0);
    }

    private void adjustGCellPoints(int delta) {
        if (state.active.isEgg || isActiveZeroVb()) return;
        int maxPts = GameDatabase.getMaxGCellPoints(getActiveDef().stage);
        state.active.gCellPoints = Math.max(0, Math.min(maxPts, state.active.gCellPoints + delta));
    }

    private void unlockSpecies(String slug) {
        if (slug == null || "supermechagodzilla".equals(slug)) return;
        state.unlockedSlugs.add(slug);
        if (db.isZeroVbSlug(slug)) return;
        int count = state.unlockedSlugs.size();
        if (count >= 5) state.unlockedBackgroundIds.add("wilderness");
        if (count >= 10) state.unlockedBackgroundIds.add("ocean");
        if (count >= 20) state.unlockedBackgroundIds.add("city_seaside");
        if (count >= 30) state.unlockedBackgroundIds.add("inside_city");
        if (count >= 57) state.unlockedBackgroundIds.add("bridge");
        if ("burninggodzilla_2025".equals(slug)) {
            state.unlockedBackgroundIds.add("shinjuku");
        }
        if ("omega_g".equals(slug)) {
            state.omegaObtained = true;
        }
    }

    public void startFreshEgg(String eggType, boolean traited) {
        PetState.MonsterInstance m = new PetState.MonsterInstance();
        m.isEgg = true;
        m.eggType = eggType;
        if ("VirusBusters".equalsIgnoreCase(eggType)) {
            m.version = "vbuc";
            m.slug = "vb_yukimibota";
            state.selectedBackgroundId = "vbu_field";
        } else if ("NatureSpirits".equalsIgnoreCase(eggType)) {
            m.version = "nspc";
            m.slug = "nsp_bubb";
            state.selectedBackgroundId = "nsp_field";
        } else if ("DeepSavers".equalsIgnoreCase(eggType)) {
            m.version = "dsac";
            m.slug = "dsa_pitch";
            state.selectedBackgroundId = "dsa_field";
        } else if ("NightmareSoldiers".equalsIgnoreCase(eggType)) {
            m.version = "nsoc";
            m.slug = "nso_moku";
            state.selectedBackgroundId = "nso_field";
        } else if ("WindGuardians".equalsIgnoreCase(eggType)) {
            m.version = "wguc";
            m.slug = "wgu_nyoki";
            state.selectedBackgroundId = "wgu_field";
        } else if ("MetalEmpire".equalsIgnoreCase(eggType)) {
            m.version = "memc";
            m.slug = "mem_choro";
            state.selectedBackgroundId = "mem_field";
        } else if ("SaiyuWarriors".equalsIgnoreCase(eggType)) {
            m.version = "swac";
            m.slug = "swa_fuka";
            state.selectedBackgroundId = "swa_field";
        } else if ("TohoBraves".equalsIgnoreCase(eggType)) {
            m.version = "tbrc";
            m.slug = "tbr_tomori";
            state.selectedBackgroundId = "tbr_field";
        } else if ("CelestialWalker".equalsIgnoreCase(eggType)) {
            m.version = "cwac";
            m.slug = "cwa_moku";
            state.selectedBackgroundId = "cwa_field";
        } else if ("AstralSentinel".equalsIgnoreCase(eggType)) {
            m.version = "asec";
            m.slug = "ase_rele";
            state.selectedBackgroundId = "ase_field";
        } else if ("DMC1".equalsIgnoreCase(eggType)) {
            m.version = "dmc1";
            m.slug = "dmc1_bota";
            state.selectedBackgroundId = "dmc1_field";
        } else if ("DMC2".equalsIgnoreCase(eggType)) {
            m.version = "dmc2";
            m.slug = "dmc2_puni";
            state.selectedBackgroundId = "dmc2_field";
        } else if ("DMC3".equalsIgnoreCase(eggType)) {
            m.version = "dmc3";
            m.slug = "dmc3_poyo";
            state.selectedBackgroundId = "dmc3_field";
        } else if ("DMC4".equalsIgnoreCase(eggType)) {
            m.version = "dmc4";
            m.slug = "dmc4_yura";
            state.selectedBackgroundId = "dmc4_field";
        } else if ("DMC5".equalsIgnoreCase(eggType)) {
            m.version = "dmc5";
            m.slug = "dmc5_zuru";
            state.selectedBackgroundId = "dmc5_field";
        } else if ("BrickGodzilla".equalsIgnoreCase(eggType)) {
            m.version = "dmgz";
            m.slug = "dmgz_bota";
            state.selectedBackgroundId = "dmgz_field";
        } else if ("XrosWars".equalsIgnoreCase(eggType)) {
            m.version = "dmxw";
            m.slug = "dmxw_chibick";
            state.selectedBackgroundId = "dmxw_field";
        } else if ("MonsterHunter".equalsIgnoreCase(eggType)) {
            m.version = "dmh";
            m.slug = "dmh_egg_i";
            state.selectedBackgroundId = "dmh_field";
        } else if ("Ghidorah".equalsIgnoreCase(eggType)) {
            m.version = "gz";
            m.slug = "puni";
            state.selectedBackgroundId = "gcell_1";
        } else {
            m.version = "gz";
            m.slug = "bota";
            state.selectedBackgroundId = "gcell_1";
        }
        m.traitedEgg = traited;
        m.stageElapsedSeconds = 0;
        m.ageSeconds = 0;
        state.active = m;
        selectedIcon = -1;
        mode = ScreenMode.IDLE;
        saveNow();
    }

    public synchronized void fullResetToEggSelect() {
        int keepScale = state.displayScaleMode;
        int keepLayout = state.uiLayoutMode;
        int keepBright = state.brightnessStep;
        int keepVol = state.volumeLevel;
        int keepNotify = state.notifyTargetMode;

        state = new PetState();
        state.displayScaleMode = keepScale;
        state.uiLayoutMode = keepLayout;
        state.brightnessStep = keepBright;
        state.volumeLevel = keepVol;
        state.notifyTargetMode = keepNotify;
        sound.setVolumeLevel(state.volumeLevel);

        VPetBackupAgent.requestClearCloudBackup(context);
        setWatchDirty(context, false);
        selectedIcon = -1;
        eggCursor = 0;
        mode = ScreenMode.EGG_SELECT;
        saveNow();
        sound.play("boot");
    }

    // --- Main Frame Update (60 FPS) ---

    public synchronized void update(float dt) {
        animTimer += dt;

        if (mode == ScreenMode.POWER_OFF_SLEEP) {
            return;
        }

        if (mode == ScreenMode.BOOT_SPLASH) {
            if (animTimer >= 1.6f) {
                Calendar c = getDeviceClock();
                editHour = c.get(Calendar.HOUR_OF_DAY);
                editMinute = c.get(Calendar.MINUTE);
                clockSetFromBoot = true;
                mode = ScreenMode.CLOCK_SET;
                animTimer = 0f;
            }
            return;
        }

        if (mode == ScreenMode.IDLE || mode == ScreenMode.CLOCK_VIEW || mode == ScreenMode.MENU_LIST
            || mode == ScreenMode.HEAL_SELECT || mode == ScreenMode.STATS_VIEW || mode == ScreenMode.ALBUM_LIST
            || mode == ScreenMode.ALBUM_CUTIN || mode == ScreenMode.SETTINGS_MENU) {
            simSecondAccum += dt * state.timeMultiplier;
            if (simSecondAccum >= 1f) {
                long wholeSecs = (long) simSecondAccum;
                simSecondAccum -= wholeSecs;
                advanceSimulationSeconds(wholeSecs, false);
            }
        }

        switch (mode) {
            case IDLE:
                updateIdleRoaming(dt);
                break;
            case FEED_ANIM:
                if (animTimer >= 2.0f) {
                    finishFeeding();
                }
                break;
            case REFUSE_ANIM:
                if (animTimer >= 1.3f) {
                    mode = ScreenMode.IDLE;
                    animTimer = 0f;
                }
                break;
            case WASH_ANIM:
                if (animTimer >= 1.4f) {
                    state.active.poopCount = 0;
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                    animTimer = 0f;
                    saveNow();
                }
                break;
            case HEAL_ANIM:
                if (animTimer >= 1.5f) {
                    sound.play("happy");
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                    animTimer = 0f;
                    saveNow();
                }
                break;
            case TRAIN_READY:
                if (animTimer >= 1.4f) {
                    String tv = getActiveVersion();
                    if ("dmc1".equals(tv) || "dmgz".equals(tv)) {
                        startDmc1HighLowTraining();
                    } else if ("dmc2".equals(tv)) {
                        startDmhStopBarTraining(155f); // fast punching bag
                    } else if ("dmc5".equals(tv)) {
                        startDmhStopBarTraining(82f);  // slower Ver.2 meter
                    } else if ("dmxw".equals(tv)) {
                        startDmhStopBarTraining(125f); // stop on Red
                    } else if ("dmh".equals(tv)) {
                        startDmhStopBarTraining(115f); // rock meter
                    } else if ("dmc3".equals(tv)) {
                        startDmc3MashTraining();
                    } else if ("dmc4".equals(tv)) {
                        startDmc4StopNumTraining();
                    } else {
                        mode = ScreenMode.TRAIN_COUNT;
                    }
                    shakeCount = 0;
                    animTimer = 0f;
                    sound.play("select");
                }
                break;
            case DMH_TRAIN_STOPBAR:
                if (!dmhBarStopped) {
                    dmhBarValue += dmhBarDir * dt * dmhBarSpeed;
                    if (dmhBarValue >= 100f) {
                        dmhBarValue = 100f;
                        dmhBarDir = -1f;
                    } else if (dmhBarValue <= 0f) {
                        dmhBarValue = 0f;
                        dmhBarDir = 1f;
                    }
                }
                break;
            case DMC3_TRAIN_MASH:
                if (animTimer >= 3.5f) {
                    finishDmc3MashTraining();
                }
                break;
            case DMC4_TRAIN_STOPNUM:
                if (!dmc4Stopped) {
                    dmc4Counter += dt * 130f;
                    if (dmc4Counter > 100f) dmc4Counter = 0f;
                }
                break;
            case TRAIN_COUNT:
                if (animTimer >= 3.0f) {
                    startTrainingVolley();
                }
                break;
            case TRAIN_PLAY:
                if (animTimer >= 2.3f) {
                    applyTrainingOutcome();
                    mode = ScreenMode.TRAIN_RESULT;
                    animTimer = 0f;
                }
                break;
            case TRAIN_RESULT:
                if (animTimer >= 1.8f) {
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                    animTimer = 0f;
                    saveNow();
                }
                break;
            case QUEST_WARNING:
                if (animTimer >= 2.2f) {
                    mode = ScreenMode.QUEST_ENEMY_APPEAR;
                    animTimer = 0f;
                }
                break;
            case QUEST_ENEMY_APPEAR:
                if (animTimer >= 2.0f) {
                    mode = ScreenMode.BATTLE_START_BANNER;
                    animTimer = 0f;
                    sound.play("startBattle");
                }
                break;
            case BATTLE_START_BANNER:
                if (animTimer >= 1.8f) {
                    mode = ScreenMode.BATTLE_CUTIN;
                    animTimer = 0f;
                }
                break;
            case BATTLE_CUTIN:
                if (animTimer >= 2.0f) {
                    if (battleKind == BattleKind.CONNECT_DMC || isActiveBrickColor()) {
                        computedSuperHits = 0;
                        prepareBattleSimulation();
                        mode = ScreenMode.BATTLE_PLAY;
                        sound.play("battle");
                    } else {
                        targetShakeColor = GameDatabase.getTargetShakeColor(getActiveDef().attribute, getActiveVisibleGCells());
                        mode = ScreenMode.BATTLE_READY;
                    }
                    animTimer = 0f;
                }
                break;
            case BATTLE_READY:
                if (animTimer >= 2.0f) {
                    mode = ScreenMode.BATTLE_COUNT;
                    shakeCount = 0;
                    animTimer = 0f;
                    sound.play("select");
                }
                break;
            case BATTLE_COUNT:
                if (animTimer >= 3.0f) {
                    finishBattleShakePhase();
                }
                break;
            case BATTLE_MODE_CHANGE:
                if (animTimer >= 2.2f) {
                    battleDisplayPlayerSlug = "supermechagodzilla";
                    prepareBattleSimulation();
                    mode = ScreenMode.BATTLE_PLAY;
                    animTimer = 0f;
                    sound.play("battle");
                }
                break;
            case BATTLE_PLAY:
                updateBattleAnimation();
                break;
            case BATTLE_RESULT:
                if (animTimer >= 3.0f) {
                    onBattleResultFinished();
                }
                break;
            case QUEST_CLEAR:
                if (animTimer >= 3.2f) {
                    if (questGMonTriggerPending && "metalgaruru".equals(state.active.slug)) {
                        questGMonTriggerPending = false;
                        triggerEvolution("metalgaruru_g");
                    } else {
                        mode = ScreenMode.IDLE;
                        selectedIcon = -1;
                        animTimer = 0f;
                        saveNow();
                    }
                }
                break;
            case JOGRESS_BANNER:
                if (animTimer >= 1.1f) {
                    mode = ScreenMode.JOGRESS_ANIM;
                    animTimer = 0f;
                    sound.play("jogress");
                }
                break;
            case JOGRESS_ANIM:
                if (animTimer >= 3.2f) {
                    completeEvolution(evolveToSlug);
                }
                break;
            case EVOLVE_ANIM:
                if (animTimer >= 2.8f) {
                    completeEvolution(evolveToSlug);
                }
                break;
            case ENCOUNTER_ALERT:
                if (animTimer >= 15.0f) {
                    mode = ScreenMode.IDLE;
                    animTimer = 0f;
                }
                break;
            default:
                break;
        }
    }

    private void updateIdleRoaming(float dt) {
        PetState.MonsterInstance m = state.active;
        if (m.dying) {
            m.dyingSecondsLeft -= dt;
            if (m.dyingSecondsLeft <= 0f) {
                finalizeDeath();
            }
            return;
        }
        if (m.dead || m.isEgg || m.asleep || m.coldMode) {
            return;
        }
        roamMoveAccum += dt;
        if (roamMoveAccum >= 0.45f) {
            roamMoveAccum = 0f;
            animStep = (animStep + 1) % 2;
            petX += petDir * 3.0f;
            float maxRight = (m.poopCount > 0) ? 34f : 50f;
            if (petX <= 8f) {
                petX = 8f;
                petDir = 1;
            } else if (petX >= maxRight) {
                petX = maxRight;
                petDir = -1;
            } else if (rng.nextInt(10) == 0) {
                petDir = -petDir;
            }
        }
    }

    public void advanceSimulationSeconds(long secs, boolean silentCatchup) {
        PetState.MonsterInstance m = state.active;
        if (m.dead || m.dying) return;

        if (m.coldMode) {
            return;
        }

        if (m.isEgg) {
            m.stageElapsedSeconds += secs;
            if (m.stageElapsedSeconds >= 8) {
                m.isEgg = false;
                if ("VirusBusters".equalsIgnoreCase(m.eggType)) {
                    m.version = "vbuc";
                    m.slug = "vb_yukimibota";
                } else if ("NatureSpirits".equalsIgnoreCase(m.eggType)) {
                    m.version = "nspc";
                    m.slug = "nsp_bubb";
                } else if ("DeepSavers".equalsIgnoreCase(m.eggType)) {
                    m.version = "dsac";
                    m.slug = "dsa_pitch";
                } else if ("NightmareSoldiers".equalsIgnoreCase(m.eggType)) {
                    m.version = "nsoc";
                    m.slug = "nso_moku";
                } else if ("WindGuardians".equalsIgnoreCase(m.eggType)) {
                    m.version = "wguc";
                    m.slug = "wgu_nyoki";
                } else if ("MetalEmpire".equalsIgnoreCase(m.eggType)) {
                    m.version = "memc";
                    m.slug = "mem_choro";
                } else if ("SaiyuWarriors".equalsIgnoreCase(m.eggType)) {
                    m.version = "swac";
                    m.slug = "swa_fuka";
                } else if ("TohoBraves".equalsIgnoreCase(m.eggType)) {
                    m.version = "tbrc";
                    m.slug = "tbr_tomori";
                } else if ("CelestialWalker".equalsIgnoreCase(m.eggType)) {
                    m.version = "cwac";
                    m.slug = "cwa_moku";
                } else if ("AstralSentinel".equalsIgnoreCase(m.eggType)) {
                    m.version = "asec";
                    m.slug = "ase_rele";
                } else if ("DMC1".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmc1";
                    m.slug = "dmc1_bota";
                } else if ("DMC2".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmc2";
                    m.slug = "dmc2_puni";
                } else if ("DMC3".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmc3";
                    m.slug = "dmc3_poyo";
                } else if ("DMC4".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmc4";
                    m.slug = "dmc4_yura";
                } else if ("DMC5".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmc5";
                    m.slug = "dmc5_zuru";
                } else if ("BrickGodzilla".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmgz";
                    m.slug = "dmgz_bota";
                } else if ("XrosWars".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmxw";
                    m.slug = "dmxw_chibick";
                } else if ("MonsterHunter".equalsIgnoreCase(m.eggType)) {
                    m.version = "dmh";
                    m.slug = "dmh_egg_i";
                } else if ("Ghidorah".equalsIgnoreCase(m.eggType)) {
                    m.version = "gz";
                    m.slug = "puni";
                } else {
                    m.version = "gz";
                    m.slug = "bota";
                }
                GameDatabase.MonsterDef def = getActiveDef();
                m.weight = def.minWeight;
                m.dp = def.dp;
                m.hunger = 0;
                m.strength = 0;
                m.stageElapsedSeconds = 0;
                m.callHungerActive = true;
                m.callHungerSecondsLeft = 600;
                m.callStrengthActive = true;
                m.callStrengthSecondsLeft = 600;
                unlockSpecies(m.slug);
                if (!silentCatchup) {
                    sound.play("hatch");
                }
                saveNow();
            }
            return;
        }

        GameDatabase.MonsterDef def = getActiveDef();
        m.ageSeconds += secs;
        m.stageElapsedSeconds += secs;

        Calendar cal = getDeviceClock();
        int curH = cal.get(Calendar.HOUR_OF_DAY);
        int curM = cal.get(Calendar.MINUTE);
        int curMinOfDay = curH * 60 + curM;

        if (!"I".equals(def.stage)) {
            int sleepMinOfDay = def.sleepHour * 60 + def.sleepMinute;
            int wakeMinOfDay = 7 * 60;
            boolean inSleepWindow;
            if (sleepMinOfDay > wakeMinOfDay) {
                inSleepWindow = (curMinOfDay >= sleepMinOfDay || curMinOfDay < wakeMinOfDay);
            } else {
                inSleepWindow = (curMinOfDay >= sleepMinOfDay && curMinOfDay < wakeMinOfDay);
            }

            if (!inSleepWindow) {
                if (m.asleep) {
                    m.asleep = false;
                    m.lightsOff = false;
                    m.callSleepActive = false;
                }
                m.sleepCallDoneTonight = false;
                m.continuousSleepSeconds = 0;
                m.disturbedAwakeSecondsLeft = 0;
            } else {
                if (m.disturbedAwakeSecondsLeft > 0) {
                    m.disturbedAwakeSecondsLeft = Math.max(0, m.disturbedAwakeSecondsLeft - secs);
                }
                if (m.disturbedAwakeSecondsLeft == 0 && !m.asleep) {
                    m.asleep = true;
                    if (!m.lightsOff && !m.sleepCallDoneTonight) {
                        m.callSleepActive = true;
                        m.callSleepSecondsLeft = 3600;
                        m.sleepCallDoneTonight = true;
                        if (!silentCatchup) sound.play("alarm");
                    }
                }
                if (m.asleep && m.lightsOff) {
                    m.continuousSleepSeconds += secs;
                    if (m.continuousSleepSeconds >= 4L * 3600L) {
                        // Bandai PenGZ manual p.24: "デジモンは連続4時間寝ることでDPを全回復することができます"
                        m.dp = def.dp;
                    }
                }
            }
        }

        boolean fastElder = m.evoFailed
            || (("VI".equals(def.stage) || "VI+".equals(def.stage)) && m.stageElapsedSeconds >= 48L * 3600L);

        if (m.callHungerActive) {
            m.callHungerSecondsLeft -= secs;
            if (m.callHungerSecondsLeft <= 0) {
                m.callHungerActive = false;
                m.careMistakes++;
                adjustGCellPoints(GameDatabase.getCareMistakeGCellDelta(def.stage));
            }
        }
        if (m.callStrengthActive) {
            m.callStrengthSecondsLeft -= secs;
            if (m.callStrengthSecondsLeft <= 0) {
                m.callStrengthActive = false;
                m.careMistakes++;
                adjustGCellPoints(GameDatabase.getCareMistakeGCellDelta(def.stage));
            }
        }
        if (m.callSleepActive) {
            if (m.lightsOff) {
                m.callSleepActive = false;
            } else {
                m.callSleepSecondsLeft -= secs;
                if (m.callSleepSecondsLeft <= 0) {
                    m.callSleepActive = false;
                    m.careMistakes++;
                    adjustGCellPoints(GameDatabase.getCareMistakeGCellDelta(def.stage));
                }
            }
        }

        if (!m.asleep) {
            long heartInterval = def.heartLossMinutes * 60L;
            if (fastElder) heartInterval = Math.max(60L, heartInterval / 2L);

            if (m.hungerPauseSecondsLeft > 0) {
                m.hungerPauseSecondsLeft = Math.max(0, m.hungerPauseSecondsLeft - secs);
            } else {
                m.hungerTimerSeconds += secs;
                while (m.hungerTimerSeconds >= heartInterval) {
                    m.hungerTimerSeconds -= heartInterval;
                    if (m.hunger > 0) m.hunger--;
                    if (m.hunger == 0) {
                        m.starvationCount++;
                        if (m.starvationCount >= 20) {
                            enterDying(silentCatchup);
                            return;
                        }
                        if (!m.callHungerActive) {
                            m.callHungerActive = true;
                            m.callHungerSecondsLeft = 600;
                            if (!silentCatchup) sound.play("alarm");
                        }
                    }
                }
            }

            m.strengthTimerSeconds += secs;
            while (m.strengthTimerSeconds >= heartInterval) {
                m.strengthTimerSeconds -= heartInterval;
                if (m.strength > 0) m.strength--;
                if (m.strength == 0 && !m.callStrengthActive) {
                    m.callStrengthActive = true;
                    m.callStrengthSecondsLeft = 600;
                    adjustGCellPoints(GameDatabase.getCareMistakeGCellDelta(def.stage));
                    if (!silentCatchup) sound.play("alarm");
                }
            }

            long poopInterval = GameDatabase.getPoopIntervalSeconds(def.stage, fastElder);
            m.poopTimerSeconds += secs;
            while (m.poopTimerSeconds >= poopInterval) {
                m.poopTimerSeconds -= poopInterval;
                if (m.poopCount < 8) {
                    m.poopCount++;
                    if (!silentCatchup) sound.play("poop");
                    if (m.poopCount == 8) {
                        inflictSickness(silentCatchup);
                        if (m.dying || m.dead) return;
                    }
                }
            }
        }

        if (m.sick || m.injured) {
            m.afflictionElapsedSeconds += secs;
            if (m.afflictionElapsedSeconds >= 6L * 3600L) {
                enterDying(silentCatchup);
                return;
            }
        }

        if (("IV".equals(def.stage) || "V".equals(def.stage)) && m.evoFailed && m.careMistakes >= 5) {
            enterDying(silentCatchup);
            return;
        }
        if (("VI".equals(def.stage) || "VI+".equals(def.stage)) && m.stageElapsedSeconds >= 48L * 3600L && m.careMistakes >= 5) {
            enterDying(silentCatchup);
            return;
        }

        int evoNeeded = GameDatabase.getEvolutionTimerSeconds(def.stage);
        if (evoNeeded > 0 && !m.evoFailed && m.stageElapsedSeconds >= evoNeeded) {
            evaluateNaturalEvolution(def, silentCatchup);
            if (m.dying || m.dead) return;
        }

        if (!silentCatchup && mode == ScreenMode.IDLE && !m.asleep && def.canBattle && m.dp > 0 && m.hunger > 0) {
            if (curMinOfDay != lastCheckedClockMinute) {
                lastCheckedClockMinute = curMinOfDay;
                checkRandomEncounter(def, curH, curM);
            }
        }
    }

    private void checkRandomEncounter(GameDatabase.MonsterDef def, int hour, int minute) {
        if (def.timeGroup < 0 || def.timeGroup >= db.encounterTimes.size()) return;
        if (def.opponentGroup < 0 || def.opponentGroup >= db.encounterOpponents.size()) return;
        String hhmm = String.format("%02d:%02d", hour, minute);
        List<String> times = db.encounterTimes.get(def.timeGroup);
        if (!times.contains(hhmm)) return;

        List<String> opps = db.encounterOpponents.get(def.opponentGroup);
        if (opps.isEmpty()) return;
        int ptr = state.active.encounterPointer % opps.size();
        String oppSlug = opps.get(ptr);
        state.active.encounterPointer = (ptr + 1) % opps.size();
        if (oppSlug == null || oppSlug.isEmpty()) return;

        pendingEncounterSlug = oppSlug;
        mode = ScreenMode.ENCOUNTER_ALERT;
        animTimer = 0f;
        sound.playGodzillaEncounterTheme();
    }

    private void inflictSickness(boolean silent) {
        state.active.sick = true;
        state.active.sicknessCountThisStage++;
        if (!silent) sound.play("angry");
        if (state.active.sicknessCountThisStage >= 12) {
            enterDying(silent);
        }
    }

    private void inflictInjury(boolean silent) {
        state.active.injured = true;
        state.active.injuryCountThisStage++;
        if (!silent) sound.play("angry");
        if (state.active.injuryCountThisStage >= 12) {
            enterDying(silent);
        }
    }

    private void enterDying(boolean silent) {
        if (silent) {
            finalizeDeath();
            return;
        }
        state.active.dying = true;
        state.active.dyingSecondsLeft = headless ? 180f : 30f;
        state.active.dyingRescueShakes = 0;
        mode = ScreenMode.IDLE;
        selectedIcon = -1;
        sound.play("alarm");
    }

    private void finalizeDeath() {
        PetState.MonsterInstance m = state.active;
        m.dying = false;
        GameDatabase.MonsterDef def = getActiveDef();

        for (GameDatabase.NaturalEvoGroup grp : def.naturalEvos) {
            for (GameDatabase.EvoRule r : grp.rules) {
                if ("death_30".equals(r.type) && rng.nextInt(100) < 30) {
                    if (headless) completeEvolution(grp.targetSlug);
                    else triggerEvolution(grp.targetSlug);
                    return;
                }
            }
        }

        boolean stageOk = "V".equals(def.stage) || "VI".equals(def.stage) || "VI+".equals(def.stage);
        boolean lifeOk = ("V".equals(def.stage) && m.evoFailed)
            || (("VI".equals(def.stage) || "VI+".equals(def.stage)) && m.stageElapsedSeconds >= 48L * 3600L);
        m.leftTraitedEgg = stageOk && lifeOk && (m.getWinRatioPercent() >= 60);
        m.dead = true;
        selectedIcon = -1;
        mode = ScreenMode.IDLE;
        sound.play("death");
        saveNow();
    }

    private void evaluateNaturalEvolution(GameDatabase.MonsterDef def, boolean silent) {
        PetState.MonsterInstance m = state.active;
        if (("IV".equals(def.stage) || "V".equals(def.stage) || "VI".equals(def.stage)) && m.careMistakes >= 5) {
            m.evoFailed = true;
            enterDying(silent);
            return;
        }

        int visG = getActiveVisibleGCells();
        boolean isRed = GameDatabase.isRedGCells(visG);
        int winRatio = m.getWinRatioPercent();
        int remainingCond = Math.max(0, def.conditionHearts - m.careMistakes);
        int effortHearts = Math.max(0, Math.min(4, m.strength));
        boolean isVb = isActiveZeroVb();

        for (GameDatabase.NaturalEvoGroup grp : def.naturalEvos) {
            for (GameDatabase.EvoRule r : grp.rules) {
                if (!"auto".equals(r.type) && !"timer".equals(r.type)) continue;
                if ("auto".equals(r.type)) {
                    if (silent || headless) completeEvolution(grp.targetSlug);
                    else triggerEvolution(grp.targetSlug);
                    return;
                }
                if (isVb) {
                    if (r.minCond >= 0 && remainingCond < r.minCond) continue;
                    if (r.maxCond >= 0 && remainingCond > r.maxCond) continue;
                    if (r.minEffort >= 0 && effortHearts < r.minEffort) continue;
                    if (r.maxEffort >= 0 && effortHearts > r.maxEffort) continue;
                    if (r.minTraining >= 0 && m.stageTrainings < r.minTraining) continue;
                    if (r.maxTraining >= 0 && m.stageTrainings > r.maxTraining) continue;
                    if (r.slot6 != null && isSlot6UnlockedForActive() != r.slot6) continue;
                } else {
                    if (!r.poops8) {
                        if (m.careMistakes < r.minCM || m.careMistakes > r.maxCM) continue;
                    } else {
                        if (m.poopCount < 8) continue;
                    }
                    if ("RED".equals(r.gCells) && !isRed) continue;
                    if ("BLUE".equals(r.gCells) && isRed) continue;
                }
                if (m.stageBattles < r.minStageBattles) continue;
                if (m.lifetimeBattles < r.minLifetimeBattles) continue;

                if (r.needsWinRatio) {
                    int chance = 0;
                    if (winRatio >= 80) chance = 100;
                    else if (winRatio >= 70) chance = 70;
                    else if (winRatio >= 40) chance = 40;
                    if (chance == 0 || rng.nextInt(100) >= chance) continue;
                }
                if (silent || headless) completeEvolution(grp.targetSlug);
                else triggerEvolution(grp.targetSlug);
                return;
            }
        }
        m.evoFailed = true;
        saveNow();
    }

    private void tryTriggerClearQuestEvo() {
        GameDatabase.MonsterDef def = getActiveDef();
        if (def == null || def.naturalEvos == null) return;
        for (GameDatabase.NaturalEvoGroup grp : def.naturalEvos) {
            if (grp.rules == null) continue;
            for (GameDatabase.EvoRule r : grp.rules) {
                if ("clear_quest".equals(r.type)) {
                    triggerEvolution(grp.targetSlug);
                    return;
                }
            }
        }
    }

    public void triggerEvolution(String targetSlug) {
        this.evolveFromSlug = state.active.slug;
        this.evolveToSlug = targetSlug;
        this.mode = ScreenMode.EVOLVE_ANIM;
        this.animTimer = 0f;
        sound.play("evolve");
        sound.hapticClick(120);
    }

    private void completeEvolution(String targetSlug) {
        GameDatabase.MonsterDef nextDef = db.monsters.get(targetSlug);
        if (nextDef == null) {
            mode = ScreenMode.IDLE;
            return;
        }
        PetState.MonsterInstance m = state.active;
        m.slug = targetSlug;
        m.stageElapsedSeconds = 0;
        m.evoFailed = false;
        m.careMistakes = 0;
        m.gCellPoints = 0;
        m.injuryCountThisStage = 0;
        m.sicknessCountThisStage = 0;
        m.injured = false;
        m.sick = false;
        m.afflictionElapsedSeconds = 0;
        m.weight = nextDef.minWeight;
        m.starvationCount = 0;
        m.stageBattles = 0;
        m.stageTrainings = 0;
        m.dp = nextDef.dp;
        m.dying = false;
        m.dead = false;
        m.encounterPointer = 0;
        unlockSpecies(targetSlug);
        selectedIcon = -1;
        mode = ScreenMode.IDLE;
        animTimer = 0f;
        sound.play("champion");
        saveNow();
    }

    // --- Full-Touch & Button Actions ---

    public synchronized void selectMenuRowDirectly(int rowIndex) {
        if (mode == ScreenMode.MENU_LIST || mode == ScreenMode.SETTINGS_MENU
            || mode == ScreenMode.LOAD_RESET_MENU || mode == ScreenMode.RESET_CONFIRM) {
            if (rowIndex >= 0 && rowIndex < menuItems.length) {
                menuCursor = rowIndex;
                pressB();
            }
        } else if (mode == ScreenMode.HEAL_SELECT) {
            if (rowIndex == 0 || rowIndex == 1) {
                healCursor = rowIndex;
                confirmHealChoice();
            }
        }
    }

    public synchronized void pressA() {
        sound.hapticClick(18);
        if (mode == ScreenMode.POWER_OFF_SLEEP) {
            mode = ScreenMode.IDLE;
            sound.play("boot");
            return;
        }
        if (state.active.dying) {
            registerShake();
            return;
        }
        switch (mode) {
            case IDLE:
                if (state.active.dead) return;
                selectedIcon = (selectedIcon + 1);
                if (selectedIcon > 6) selectedIcon = -1;
                sound.play("select");
                break;
            case CLOCK_VIEW:
                state.clock24Hour = !state.clock24Hour;
                sound.play("select");
                saveNow();
                break;
            case CLOCK_SET:
                editHour = (editHour + 1) % 24;
                sound.play("select");
                break;
            case EGG_SELECT: {
                int eggCount = state.ghidorahEggUnlocked ? 20 : 19;
                eggCursor = (eggCursor + 1) % eggCount;
                sound.play("select");
                break;
            }
            case DMC1_TRAIN_HIGHLOW:
                submitDmc1HighLowChoice(0); // A = HIGH attack (authentic DMC Ver.1 / DMGZ)
                break;
            case DMH_TRAIN_STOPBAR:
                stopDmhBar();
                break;
            case DMC3_TRAIN_MASH:
                mashDmc3();
                break;
            case DMC4_TRAIN_STOPNUM:
                stopDmc4Counter();
                break;
            case HEAL_SELECT:
                healCursor = (healCursor + 1) % 2;
                sound.play("select");
                break;
            case LOAD_RESET_MENU:
            case RESET_CONFIRM:
            case MENU_LIST:
            case SETTINGS_MENU:
                if (menuItems.length > 0) {
                    menuCursor = (menuCursor + 1) % menuItems.length;
                    sound.play("select");
                }
                break;
            case STATS_VIEW: {
                int cnt = getStatsPageCount();
                statsPage = (statsPage + 1) % cnt;
                sound.play("select");
                break;
            }
            case ALBUM_LIST:
                if (!albumSlots.isEmpty()) {
                    albumIndex = (albumIndex + 1) % albumSlots.size();
                    sound.play("select");
                }
                break;
            case QUEST_SELECT: {
                int maxIdx = getMaxSelectableQuestIndex();
                questIndex = (questIndex + 1) % (maxIdx + 1);
                sound.play("select");
                break;
            }
            case SIM_PARTNER_SELECT:
                if (!simPartnerSlugs.isEmpty()) {
                    simPartnerCursor = (simPartnerCursor + 1) % simPartnerSlugs.size();
                    sound.play("select");
                }
                break;
            case BACKUP_SELECT: {
                int optCount = getBackupPickerOptionCount();
                if (optCount > 0) {
                    backupPickerCursor = (backupPickerCursor + 1) % optCount;
                    sound.play("select");
                }
                break;
            }
            case CODE_ENTRY:
                codeDigits[codeCursor] = (codeDigits[codeCursor] + 1) & 0x0F;
                sound.play("select");
                break;
            case TRAIN_COUNT:
            case BATTLE_COUNT:
                registerShake();
                break;
            case ENCOUNTER_ALERT:
                acceptRandomEncounter();
                break;
            default:
                break;
        }
    }

    public int getStatsPageCount() {
        return "gz".equals(getActiveVersion()) ? 7 : 8;
    }

    public synchronized void stepBackward() {
        sound.hapticClick(18);
        if (mode == ScreenMode.STATS_VIEW) {
            int cnt = getStatsPageCount();
            statsPage = (statsPage + cnt - 1) % cnt;
            sound.play("select");
        } else if (mode == ScreenMode.ALBUM_LIST && !albumSlots.isEmpty()) {
            albumIndex = (albumIndex + albumSlots.size() - 1) % albumSlots.size();
            sound.play("select");
        } else if (mode == ScreenMode.QUEST_SELECT) {
            int maxIdx = getMaxSelectableQuestIndex();
            questIndex = (questIndex + maxIdx) % (maxIdx + 1);
            sound.play("select");
        } else if (mode == ScreenMode.SIM_PARTNER_SELECT && !simPartnerSlugs.isEmpty()) {
            simPartnerCursor = (simPartnerCursor + simPartnerSlugs.size() - 1) % simPartnerSlugs.size();
            sound.play("select");
        } else if (mode == ScreenMode.BACKUP_SELECT) {
            int optCount = getBackupPickerOptionCount();
            if (optCount > 0) {
                backupPickerCursor = (backupPickerCursor + optCount - 1) % optCount;
                sound.play("select");
            }
        } else {
            pressA();
        }
    }

    public synchronized void pressB() {
        sound.hapticClick(22);
        if (mode == ScreenMode.POWER_OFF_SLEEP) {
            mode = ScreenMode.IDLE;
            sound.play("boot");
            return;
        }
        if (state.active.dying) {
            registerShake();
            return;
        }
        switch (mode) {
            case IDLE:
                if (state.active.dead) {
                    eggCursor = 0;
                    mode = ScreenMode.EGG_SELECT;
                    sound.play("confirm");
                    return;
                }
                if (selectedIcon == -1) {
                    mode = ScreenMode.CLOCK_VIEW;
                    sound.play("confirm");
                } else {
                    activateSelectedIcon(selectedIcon);
                }
                break;
            case CLOCK_VIEW:
                mode = ScreenMode.IDLE;
                sound.play("cancel");
                break;
            case CLOCK_SET:
                editMinute = (editMinute + 1) % 60;
                sound.play("select");
                break;
            case EGG_SELECT: {
                String chosen;
                if (eggCursor == 1) chosen = "VirusBusters";
                else if (eggCursor == 2) chosen = "NatureSpirits";
                else if (eggCursor == 3) chosen = "DeepSavers";
                else if (eggCursor == 4) chosen = "NightmareSoldiers";
                else if (eggCursor == 5) chosen = "WindGuardians";
                else if (eggCursor == 6) chosen = "MetalEmpire";
                else if (eggCursor == 7) chosen = "SaiyuWarriors";
                else if (eggCursor == 8) chosen = "TohoBraves";
                else if (eggCursor == 9) chosen = "CelestialWalker";
                else if (eggCursor == 10) chosen = "AstralSentinel";
                else if (eggCursor == 11) chosen = "DMC1";
                else if (eggCursor == 12) chosen = "DMC2";
                else if (eggCursor == 13) chosen = "DMC3";
                else if (eggCursor == 14) chosen = "DMC4";
                else if (eggCursor == 15) chosen = "DMC5";
                else if (eggCursor == 16) chosen = "BrickGodzilla";
                else if (eggCursor == 17) chosen = "XrosWars";
                else if (eggCursor == 18) chosen = "MonsterHunter";
                else if (eggCursor == 19 && state.ghidorahEggUnlocked) chosen = "Ghidorah";
                else chosen = "Godzilla";
                boolean traited = state.active.leftTraitedEgg;
                sound.play("confirm");
                startFreshEgg(chosen, traited);
                break;
            }
            case DMC1_TRAIN_HIGHLOW:
                submitDmc1HighLowChoice(1); // B = LOW attack (authentic DMC Ver.1 / DMGZ)
                break;
            case DMH_TRAIN_STOPBAR:
                stopDmhBar();
                break;
            case DMC3_TRAIN_MASH:
                mashDmc3();
                break;
            case DMC4_TRAIN_STOPNUM:
                stopDmc4Counter();
                break;
            case HEAL_SELECT:
                confirmHealChoice();
                break;
            case LOAD_RESET_MENU:
                sound.play("confirm");
                if (menuCursor == 0) {
                    Calendar c = getDeviceClock();
                    editHour = c.get(Calendar.HOUR_OF_DAY);
                    editMinute = c.get(Calendar.MINUTE);
                    clockSetFromBoot = false;
                    mode = ScreenMode.CLOCK_SET;
                } else {
                    openMenu(ScreenMode.RESET_CONFIRM, "RESET_CONFIRM", "", new String[]{"OK", "NG"});
                    menuCursor = 1; // Default cursor on NG like Bandai manual p.33!
                }
                break;
            case RESET_CONFIRM:
                if (menuCursor == 0) {
                    sound.play("confirm");
                    state = new PetState();
                    saveNow();
                    Calendar c = getDeviceClock();
                    editHour = c.get(Calendar.HOUR_OF_DAY);
                    editMinute = c.get(Calendar.MINUTE);
                    clockSetFromBoot = true;
                    mode = ScreenMode.CLOCK_SET;
                } else {
                    sound.play("cancel");
                    mode = ScreenMode.IDLE;
                }
                break;
            case MENU_LIST:
                handleMenuConfirm();
                break;
            case STATS_VIEW: {
                int cnt = getStatsPageCount();
                statsPage = (statsPage + 1) % cnt;
                sound.play("select");
                break;
            }
            case ALBUM_LIST:
                if (!albumSlugs.isEmpty()) {
                    int idx = Math.min(albumIndex, albumSlugs.size() - 1);
                    GameDatabase.MonsterDef d = db.monsters.get(albumSlugs.get(idx));
                    if (d != null && state.unlockedSlugs.contains(d.slug)) {
                        mode = ScreenMode.ALBUM_CUTIN;
                        animTimer = 0f;
                        sound.play("confirm");
                    } else {
                        sound.play("error");
                    }
                }
                break;
            case ALBUM_CUTIN:
                mode = ScreenMode.ALBUM_LIST;
                sound.play("cancel");
                break;
            case QUEST_SELECT:
                startQuestArea(questIndex);
                break;
            case SIM_PARTNER_SELECT:
                confirmSimPartner();
                break;
            case BACKUP_SELECT:
                confirmBackupSelection();
                break;
            case CODE_ENTRY:
                if (codeCursor < 3) {
                    codeCursor++;
                    sound.play("confirm");
                } else {
                    submitEnteredCode();
                }
                break;
            case TRAIN_COUNT:
            case BATTLE_COUNT:
                registerShake();
                break;
            case ENCOUNTER_ALERT:
                acceptRandomEncounter();
                break;
            case SETTINGS_MENU:
                handleSettingsConfirm();
                break;
            default:
                break;
        }
    }

    public synchronized void pressC() {
        sound.hapticClick(18);
        if (mode == ScreenMode.POWER_OFF_SLEEP) {
            mode = ScreenMode.IDLE;
            sound.play("boot");
            return;
        }
        switch (mode) {
            case IDLE:
                if (selectedIcon != -1) {
                    selectedIcon = -1;
                    sound.play("cancel");
                }
                break;
            case CLOCK_SET:
                applyEditedClock();
                sound.play("confirm");
                if (clockSetFromBoot && state.active.ageSeconds == 0 && state.active.isEgg && state.unlockedSlugs.isEmpty()) {
                    eggCursor = 0;
                    mode = ScreenMode.EGG_SELECT;
                } else {
                    mode = ScreenMode.IDLE;
                    saveNow();
                }
                break;
            case CLOCK_VIEW:
            case STATS_VIEW:
            case ALBUM_LIST:
            case QUEST_SELECT:
            case HEAL_SELECT:
            case SETTINGS_MENU:
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                sound.play("cancel");
                saveNow();
                break;
            case ALBUM_CUTIN:
                mode = ScreenMode.ALBUM_LIST;
                sound.play("cancel");
                break;
            case CONNECT_LINK_WAIT:
                prongLink.stopSession();
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                sound.play("cancel");
                break;
            case CODE_ENTRY:
                if (codeCursor > 0) {
                    codeCursor--;
                    sound.play("cancel");
                } else {
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                    sound.play("cancel");
                }
                break;
            case BACKUP_SELECT:
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                sound.play("cancel");
                break;
            case SIM_PARTNER_SELECT:
            case MENU_LIST:
                navigateMenuBack();
                break;
            case ENCOUNTER_ALERT:
                mode = ScreenMode.IDLE;
                sound.play("cancel");
                break;
            default:
                break;
        }
    }

    public synchronized void enterClockSetFromView() {
        Calendar c = getDeviceClock();
        editHour = c.get(Calendar.HOUR_OF_DAY);
        editMinute = c.get(Calendar.MINUTE);
        clockSetFromBoot = false;
        mode = ScreenMode.CLOCK_SET;
        sound.play("confirm");
    }

    public synchronized void longPressIdle() {
        if (mode == ScreenMode.IDLE && !state.active.dying) {
            if (state.active.dead) {
                eggCursor = 0;
                mode = ScreenMode.EGG_SELECT;
                sound.play("confirm");
                return;
            }
            selectedIcon = -1;
            sound.hapticClick(45);
            sound.play("menu");
            openSettingsMenu();
        } else if (mode == ScreenMode.CLOCK_VIEW) {
            sound.hapticClick(35);
            enterClockSetFromView();
        }
    }

    public synchronized void tapIconDirectly(int iconIdx) {
        if (iconIdx < 0 || iconIdx > 7) return;
        if (state.active.dying) {
            registerShake();
            return;
        }
        if (iconIdx == 7) {
            // Tapping Call sign icon opens Settings / Mute quick access if idle
            if (mode == ScreenMode.IDLE && !state.active.dead) {
                sound.hapticClick(20);
                openSettingsMenu();
            }
            return;
        }
        // In Cold Mode, Bandai manual p.25: only Status (0) and Lights (5) icons can be selected!
        if (state.active.coldMode && iconIdx != 0 && iconIdx != 5) {
            sound.play("error");
            return;
        }
        // On Death screen, Bandai manual p.29: only Status (0) can be opened, or tapping computer hatches new egg
        if (state.active.dead && iconIdx != 0) {
            eggCursor = 0;
            mode = ScreenMode.EGG_SELECT;
            sound.play("confirm");
            return;
        }

        // If already inside a submenu and user taps the same highlighted icon -> close menu (Cancel / C)!
        if (mode != ScreenMode.IDLE && selectedIcon == iconIdx) {
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
            sound.hapticClick(18);
            sound.play("cancel");
            return;
        }

        sound.hapticClick(20);
        selectedIcon = iconIdx;
        activateSelectedIcon(iconIdx);
    }

    public synchronized void registerTapShake() {
        lastTapShakeMs = System.currentTimeMillis();
        registerShake();
    }

    public synchronized void registerShake() {
        if (mode == ScreenMode.TRAIN_COUNT || mode == ScreenMode.BATTLE_COUNT) {
            shakeCount++;
            sound.hapticClick(14);
            sound.play("click");
        } else if (state.active.dying) {
            state.active.dyingRescueShakes++;
            sound.hapticClick(16);
            sound.play("click");
            if (state.active.dyingRescueShakes >= 50) {
                state.active.dying = false;
                state.active.injured = false;
                state.active.sick = false;
                state.active.afflictionElapsedSeconds = 0;
                state.active.starvationCount = 0;
                state.active.careMistakes = Math.min(state.active.careMistakes, 3);
                state.active.hunger = Math.max(1, state.active.hunger);
                sound.play("happy");
                saveNow();
            }
        }
    }

    private void applyEditedClock() {
        Calendar now = Calendar.getInstance();
        Calendar target = (Calendar) now.clone();
        target.set(Calendar.HOUR_OF_DAY, editHour);
        target.set(Calendar.MINUTE, editMinute);
        target.set(Calendar.SECOND, 0);
        state.clockOffsetSeconds = (target.getTimeInMillis() - now.getTimeInMillis()) / 1000L;
        lastCheckedClockMinute = -1;
    }

    private void openMenu(ScreenMode targetMode, String id, String title, String[] items) {
        this.mode = targetMode;
        this.menuId = id;
        this.menuTitle = title;
        this.menuItems = items;
        this.menuCursor = 0;
    }

    public volatile boolean syncDialogRequested = false;

    public synchronized String buildSyncSummary() {
        PetState.MonsterInstance m = state.active;
        String name;
        if (m.isEgg) {
            name = "EGG (" + m.eggType + ")";
        } else {
            GameDatabase.MonsterDef def = getActiveDef();
            name = (def != null && def.name != null) ? def.name : m.slug;
        }
        if (m.poopCount > 0) {
            return name + " (💩×" + m.poopCount + ")";
        }
        return name;
    }

    public synchronized boolean applySyncedSave(String saveJson) {
        if (saveJson == null || saveJson.isEmpty()) return false;
        try {
            int keepScale = state.displayScaleMode;
            int keepLayout = state.uiLayoutMode;
            int keepBright = state.brightnessStep;
            int keepVol = state.volumeLevel;

            PetState incoming = PetState.fromJson(new JSONObject(saveJson));
            incoming.displayScaleMode = keepScale;
            incoming.uiLayoutMode = keepLayout;
            incoming.brightnessStep = keepBright;
            incoming.volumeLevel = keepVol;

            state = incoming;
            sound.setVolumeLevel(state.volumeLevel);
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
            setWatchDirty(context, false);
            saveNowInternal(false);
            sound.play("confirm");
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public void openSettingsMenu() {
        // Matches Bandai manual p.30-33 (+BG, BRIGHT, SOUND, POWER, RESET, plus SPEED & SYNC)
        String volStr = state.volumeLevel == SoundEngine.VOL_LOUD ? "SOUND:3"
            : (state.volumeLevel == SoundEngine.VOL_LOW ? "SOUND:1" : "SOUND:0");
        openMenu(ScreenMode.SETTINGS_MENU, "SETTINGS", "", new String[]{
            "BG",
            "BRIGHT:" + state.brightnessStep,
            volStr,
            "CLOCK",
            "SPEED:" + state.timeMultiplier + "X",
            "SYNC",
            "RESET",
            "POWER"
        });
    }

    private void handleSettingsConfirm() {
        sound.play("confirm");
        int cur = menuCursor;
        if (cur == 0) {
            List<String> unlocked = new ArrayList<>();
            for (GameDatabase.BackgroundDef b : db.backgrounds) {
                if (b.defaultUnlocked || state.unlockedBackgroundIds.contains(b.id)) {
                    unlocked.add(b.id);
                }
            }
            int idx = unlocked.indexOf(state.selectedBackgroundId);
            state.selectedBackgroundId = unlocked.get((idx + 1) % unlocked.size());
            saveNow();
            mode = ScreenMode.IDLE;
            return;
        } else if (cur == 1) {
            state.brightnessStep = (state.brightnessStep % 5) + 1;
        } else if (cur == 2) {
            int nextVol = (sound.getVolumeLevel() == SoundEngine.VOL_LOUD) ? SoundEngine.VOL_LOW
                : (sound.getVolumeLevel() == SoundEngine.VOL_LOW ? SoundEngine.VOL_MUTE : SoundEngine.VOL_LOUD);
            sound.setVolumeLevel(nextVol);
            state.volumeLevel = nextVol;
        } else if (cur == 3) {
            enterClockSetFromView();
            return;
        } else if (cur == 4) {
            if (state.timeMultiplier == 1) state.timeMultiplier = 10;
            else if (state.timeMultiplier == 10) state.timeMultiplier = 60;
            else if (state.timeMultiplier == 60) state.timeMultiplier = 360;
            else state.timeMultiplier = 1;
        } else if (cur == 5) {
            syncDialogRequested = true;
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
            return;
        } else if (cur == 6) {
            openMenu(ScreenMode.LOAD_RESET_MENU, "LOAD_RESET", "", new String[]{"LOAD", "RESET"});
            return;
        } else if (cur == 7) {
            saveNow();
            mode = ScreenMode.POWER_OFF_SLEEP;
            return;
        }
        saveNow();
        openSettingsMenu();
        menuCursor = cur;
    }

    private void disturbSleepIfNeeded() {
        if (state.active.asleep) {
            state.active.asleep = false;
            state.active.lightsOff = false;
            state.active.continuousSleepSeconds = 0;
            state.active.disturbedAwakeSecondsLeft = 15 * 60;
            state.active.lossInjuryRate = Math.min(50, state.active.lossInjuryRate + 2);
        }
    }

    private void activateSelectedIcon(int icon) {
        PetState.MonsterInstance m = state.active;
        if (m.isEgg && icon != 0 && icon != 5) {
            sound.play("error");
            return;
        }
        switch (icon) {
            case 0: // A. Status
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "STATUS_ROOT", "", new String[]{"STATUS", "ALBUM"});
                break;
            case 1: // B. Food (Visual Meat & Protein picker)
                if (m.coldMode) { triggerRefuse(); return; }
                disturbSleepIfNeeded();
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "FOOD_ROOT", "", new String[]{"MEAT", "PROTEIN"});
                break;
            case 2: // C. Training
                if (m.coldMode) { triggerRefuse(); return; }
                disturbSleepIfNeeded();
                startTrainingSession();
                break;
            case 3: // D. Battle (Original Bandai 2-row BATTLE / JOGRES picker!)
                if (m.coldMode) { triggerRefuse(); return; }
                disturbSleepIfNeeded();
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "BATTLE_ROOT", "", new String[]{"BATTLE", "JOGRES"});
                break;
            case 4: // E. Toilet
                if (m.coldMode) { triggerRefuse(); return; }
                sound.play("wash");
                mode = ScreenMode.WASH_ANIM;
                animTimer = 0f;
                break;
            case 5: // F. Lights (LIGHT / COLD / CHANGE / DEL)
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "SLEEP_ROOT", "", new String[]{"LIGHT", "COLD", "CHANGE", "DEL"});
                if (m.coldMode) {
                    menuCursor = 1;
                }
                break;
            case 6: // G. Heal (Original Bandai 2-icon Sickness Bubble / Injury Skull picker!)
                if (m.coldMode) { triggerRefuse(); return; }
                if (!m.injured && !m.sick) {
                    triggerRefuse();
                } else {
                    healCursor = m.sick ? 0 : 1;
                    mode = ScreenMode.HEAL_SELECT;
                    sound.play("confirm");
                }
                break;
        }
    }

    private void confirmHealChoice() {
        PetState.MonsterInstance m = state.active;
        if (healCursor == 0) {
            // Sickness bubble selected
            if (!m.sick) { triggerRefuse(); return; }
            m.sick = false;
        } else {
            // Injury skull selected
            if (!m.injured) { triggerRefuse(); return; }
            m.injured = false;
        }
        if (!m.sick && !m.injured) {
            m.afflictionElapsedSeconds = 0;
        }
        sound.play("confirm");
        mode = ScreenMode.HEAL_ANIM;
        animTimer = 0f;
    }

    private void triggerRefuse() {
        sound.play("refuse");
        mode = ScreenMode.REFUSE_ANIM;
        animTimer = 0f;
    }

    private void navigateMenuBack() {
        sound.play("cancel");
        if ("BATTLE_SUB".equals(menuId) || "JOGRESS_SUB".equals(menuId)) {
            openMenu(ScreenMode.MENU_LIST, "BATTLE_ROOT", "", new String[]{"BATTLE", "JOGRES"});
        } else if ("CONNECT_SUB".equals(menuId)) {
            openMenu(ScreenMode.MENU_LIST, "BATTLE_SUB", "", new String[]{"QUEST", "CONNECT"});
        } else if ("CONNECT_PENC_HOW".equals(menuId) || "CONNECT_DMC_HOW".equals(menuId)) {
            openMenu(ScreenMode.MENU_LIST, "CONNECT_SUB", "", new String[]{"PENDULUM", "DIGIMON"});
        } else if ("JOGRESS_CONN_HOW".equals(menuId)) {
            openMenu(ScreenMode.MENU_LIST, "JOGRESS_SUB", "", new String[]{"BACK UP", "CONNECT"});
        } else {
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
        }
    }

    private void handleMenuConfirm() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();

        if ("STATUS_ROOT".equals(menuId)) {
            sound.play("confirm");
            if (menuCursor == 0) {
                statsPage = 0;
                mode = ScreenMode.STATS_VIEW;
            } else {
                buildAlbumSlots();
                albumIndex = 0;
                mode = ScreenMode.ALBUM_LIST;
            }
        } else if ("FOOD_ROOT".equals(menuId)) {
            if (menuCursor == 0) {
                if (m.hunger >= 4) {
                    triggerRefuse();
                } else {
                    feedingMeat = true;
                    mode = ScreenMode.FEED_ANIM;
                    animTimer = 0f;
                    sound.play("eat");
                }
            } else {
                feedingMeat = false;
                mode = ScreenMode.FEED_ANIM;
                animTimer = 0f;
                sound.play("eat");
            }
        } else if ("BATTLE_ROOT".equals(menuId)) {
            if (menuCursor == 0) {
                // BATTLE -> QUEST / CONNECT (verbatim Bandai manual p.15!)
                if (!def.canBattle || m.dp <= 0 || m.hunger <= 0) {
                    triggerRefuse();
                    return;
                }
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "BATTLE_SUB", "", new String[]{"QUEST", "CONNECT"});
            } else {
                // JOGRES -> BACK UP / CONNECT (verbatim Bandai manual p.20!)
                if (!def.canJogress) {
                    triggerRefuse();
                    return;
                }
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "JOGRESS_SUB", "", new String[]{"BACK UP", "CONNECT"});
            }
        } else if ("BATTLE_SUB".equals(menuId)) {
            if (menuCursor == 0) {
                questIndex = getMaxSelectableQuestIndex();
                mode = ScreenMode.QUEST_SELECT;
                sound.play("confirm");
            } else {
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "CONNECT_SUB", "", new String[]{"PENDULUM", "DIGIMON"});
            }
        } else if ("CONNECT_SUB".equals(menuId)) {
            sound.play("confirm");
            if (menuCursor == 0) {
                openMenu(ScreenMode.MENU_LIST, "CONNECT_PENC_HOW", "", new String[]{
                    "WIFI", "CODE", "COLD", "PENGZ", "PENC0-7"
                });
            } else {
                openMenu(ScreenMode.MENU_LIST, "CONNECT_DMC_HOW", "", new String[]{
                    "WIFI", "DMC70"
                });
            }
        } else if ("CONNECT_PENC_HOW".equals(menuId)) {
            if (menuCursor == 0) startWifiLinkSession("BATTLE_PENC");
            else if (menuCursor == 1) startOfflineCodeMenu("BATTLE_PENC");
            else if (menuCursor == 2) startColdBackupBattle();
            else if (menuCursor == 3) openSimPartnerPicker(false, false);
            else openSimPartnerPicker(false, true);
        } else if ("CONNECT_DMC_HOW".equals(menuId)) {
            if (menuCursor == 0) startWifiLinkSession("BATTLE_DMC");
            else startSimulatedDmcBattle();
        } else if ("JOGRESS_SUB".equals(menuId)) {
            if (menuCursor == 0) {
                executeBackupJogress();
            } else {
                sound.play("confirm");
                openMenu(ScreenMode.MENU_LIST, "JOGRESS_CONN_HOW", "", new String[]{
                    "WIFI", "CODE"
                });
            }
        } else if ("JOGRESS_CONN_HOW".equals(menuId)) {
            if (menuCursor == 0) startWifiLinkSession("JOGRESS");
            else startOfflineCodeMenu("JOGRESS");
        } else if ("CODE_HOW".equals(menuId)) {
            if (menuCursor == 0) {
                codeDigits = new int[]{0, 0, 0, 0};
                codeCursor = 0;
                mode = ScreenMode.CODE_ENTRY;
                sound.play("confirm");
            } else {
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                sound.play("cancel");
            }
        } else if ("SLEEP_ROOT".equals(menuId)) {
            if (menuCursor == 0) {
                if (m.coldMode) { triggerRefuse(); return; }
                m.lightsOff = !m.lightsOff;
                if (m.lightsOff && m.callSleepActive) {
                    m.callSleepActive = false;
                } else if (!m.lightsOff && m.asleep) {
                    disturbSleepIfNeeded();
                }
                sound.play("confirm");
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                saveNow();
            } else if (menuCursor == 1) {
                m.coldMode = !m.coldMode;
                m.encounterPointer = 0;
                if (!m.coldMode) {
                    m.hungerTimerSeconds = 0;
                    m.strengthTimerSeconds = 0;
                    m.poopTimerSeconds = 0;
                }
                sound.play("confirm");
                mode = ScreenMode.IDLE;
                selectedIcon = -1;
                saveNow();
            } else if (menuCursor == 2) {
                if (m.isEgg || "I".equals(def.stage)) {
                    triggerRefuse();
                    return;
                }
                performBackupSwap();
            } else {
                if (state.backupSlots.isEmpty()) {
                    triggerRefuse();
                    return;
                }
                openBackupPicker(3);
            }
        } else if ("BACKUP_DEL_CONFIRM".equals(menuId)) {
            if (menuCursor == 1 && backupDeleteSlotIndex >= 0 && backupDeleteSlotIndex < state.backupSlots.size()) {
                state.backupSlots.remove(backupDeleteSlotIndex);
                state.syncPrimaryBackup();
                backupDeleteSlotIndex = -1;
                sound.play("confirm");
                saveNow();
                if (state.backupSlots.isEmpty()) {
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                } else {
                    openBackupPicker(3);
                }
            } else {
                backupDeleteSlotIndex = -1;
                sound.play("cancel");
                if (state.backupSlots.isEmpty()) {
                    mode = ScreenMode.IDLE;
                    selectedIcon = -1;
                } else {
                    openBackupPicker(3);
                }
            }
        }
    }

    private void buildAlbumSlots() {
        albumSlots.clear();
        albumSlugs.clear();
        String ver = getActiveVersion();
        List<String> verOrder = db.getOrderForVersion(ver);
        for (int i = 0; i < verOrder.size(); i++) {
            String slug = verOrder.get(i);
            GameDatabase.MonsterDef d = db.monsters.get(slug);
            if (d == null) continue;
            if ("gz".equals(ver)) {
                if ("Ghidorah".equals(d.egg) && !state.ghidorahEggUnlocked && !state.unlockedSlugs.contains(d.slug)) {
                    continue;
                }
                if ("VI+".equals(d.stage) && !state.unlockedSlugs.contains(d.slug)) {
                    continue;
                }
            }
            albumSlugs.add(slug);
            albumSlots.add((d.libraryNumber > 0) ? d.libraryNumber : (i + 1));
        }
    }

    private int getBackupPickerOptionCount() {
        int n = state.backupSlots.size();
        if (backupPickerPurpose == 0 && n < PetState.MAX_BACKUP_SLOTS) {
            return n + 1; // extra "+NEW" egg option when below 10 slots
        }
        return n;
    }

    private void openBackupPicker(int purpose) {
        backupPickerPurpose = purpose;
        backupPickerCursor = 0;
        mode = ScreenMode.BACKUP_SELECT;
        sound.play("confirm");
    }

    private void performBackupSwap() {
        PetState.MonsterInstance current = state.active;
        current.encounterPointer = 0;
        if (state.backupSlots.isEmpty()) {
            current.coldMode = true;
            state.backupSlots.add(current);
            state.syncPrimaryBackup();
            sound.play("confirm");
            eggCursor = 0;
            state.active = new PetState.MonsterInstance();
            state.active.leftTraitedEgg = false;
            mode = ScreenMode.EGG_SELECT;
            saveNow();
        } else {
            openBackupPicker(0);
        }
    }

    private void confirmBackupSelection() {
        int count = state.backupSlots.size();
        if (backupPickerPurpose == 0) {
            // SWAP / CHANGE
            PetState.MonsterInstance current = state.active;
            current.encounterPointer = 0;
            if (backupPickerCursor >= count && count < PetState.MAX_BACKUP_SLOTS) {
                current.coldMode = true;
                state.backupSlots.add(current);
                state.syncPrimaryBackup();
                sound.play("confirm");
                eggCursor = 0;
                state.active = new PetState.MonsterInstance();
                state.active.leftTraitedEgg = false;
                mode = ScreenMode.EGG_SELECT;
                saveNow();
                return;
            }
            if (backupPickerCursor < 0 || backupPickerCursor >= count) {
                mode = ScreenMode.IDLE;
                return;
            }
            PetState.MonsterInstance restored = state.backupSlots.get(backupPickerCursor);
            restored.hunger = 0;
            restored.strength = 0;
            restored.coldMode = false;
            restored.encounterPointer = 0;
            restored.hungerTimerSeconds = 0;
            restored.strengthTimerSeconds = 0;
            restored.poopTimerSeconds = 0;
            current.coldMode = true;
            state.backupSlots.set(backupPickerCursor, current);
            state.syncPrimaryBackup();
            state.active = restored;
            sound.play("confirm");
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
            saveNow();
        } else if (backupPickerPurpose == 1) {
            if (backupPickerCursor >= 0 && backupPickerCursor < count) {
                startColdBackupBattleAt(backupPickerCursor);
            } else {
                triggerRefuse();
            }
        } else if (backupPickerPurpose == 2) {
            if (backupPickerCursor >= 0 && backupPickerCursor < count) {
                executeBackupJogressAt(backupPickerCursor);
            } else {
                triggerRefuse();
            }
        } else if (backupPickerPurpose == 3) {
            if (backupPickerCursor >= 0 && backupPickerCursor < count) {
                backupDeleteSlotIndex = backupPickerCursor;
                sound.play("select");
                openMenu(ScreenMode.MENU_LIST, "BACKUP_DEL_CONFIRM", "DEL?", new String[]{"NO", "YES"});
            } else {
                triggerRefuse();
            }
        }
    }

    private void finishFeeding() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        boolean already99 = (m.weight >= 99);
        if (feedingMeat) {
            m.hunger = Math.min(4, m.hunger + 1);
            m.hungerTimerSeconds = 0;
            m.starvationCount = 0;
            m.callHungerActive = false;
            if (!"I".equals(def.stage)) m.weight = Math.min(99, m.weight + 1);
            if (m.hunger == 4) m.hungerPauseSecondsLeft = 3600;
        } else {
            if (!m.sick) {
                m.strength = Math.min(4, m.strength + 1);
                m.strengthTimerSeconds = 0;
                m.callStrengthActive = false;
            }
            if (!"I".equals(def.stage)) m.weight = Math.min(99, m.weight + 2);
            adjustGCellPoints(-2);
            m.proteinFedCount++;
            if (m.proteinFedCount % 4 == 0) {
                m.lossInjuryRate = Math.min(50, m.lossInjuryRate + 2);
                if (!m.sick && !"I".equals(def.stage)) {
                    m.dp = Math.min(def.dp, m.dp + 1);
                }
            }
        }
        sound.play("lastBite");
        if (!"I".equals(def.stage) && (m.weight >= 99 || already99)) {
            inflictSickness(false);
        }
        openMenu(ScreenMode.MENU_LIST, "FOOD_ROOT", "", new String[]{"MEAT", "PROTEIN"});
        menuCursor = feedingMeat ? 0 : 1;
        saveNow();
    }

    private void startTrainingSession() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        if (def.opponentGroup >= 0 && def.opponentGroup < db.encounterOpponents.size()) {
            int sz = db.encounterOpponents.get(def.opponentGroup).size();
            if (sz > 0) m.encounterPointer = (m.encounterPointer + 1) % sz;
        }
        targetShakeColor = GameDatabase.getTargetShakeColor(def.attribute, getActiveVisibleGCells());
        shakeCount = 0;
        mode = ScreenMode.TRAIN_READY;
        animTimer = 0f;
        sound.play("confirm");
    }

    private void startTrainingVolley() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        m.trainingCountTotal++;
        m.stageTrainings = Math.min(99, m.stageTrainings + 1);
        anguirusAssist = "gz".equals(getActiveVersion()) && (m.trainingCountTotal % 5 == 0);
        computedSuperHits = GameDatabase.getSuperHits(def.attribute, getActiveVisibleGCells(), shakeCount);
        mode = ScreenMode.TRAIN_PLAY;
        animTimer = 0f;
        sound.play(computedSuperHits >= 5 ? "strongAttack" : (computedSuperHits > 0 ? "trainhit" : "lose"));
    }

    private void applyTrainingOutcome() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        int wtDrop;
        int strGain;
        int gDelta;
        if (computedSuperHits >= 5) {
            strGain = 2; wtDrop = 10; gDelta = anguirusAssist ? 8 : 2;
            m.lossInjuryRate = Math.max(10, m.lossInjuryRate - 2);
            sound.play("win");
        } else if (computedSuperHits >= 3) {
            strGain = 1; wtDrop = 5; gDelta = anguirusAssist ? 4 : 1;
            m.lossInjuryRate = Math.max(10, m.lossInjuryRate - 2);
            sound.play("happy");
        } else if (computedSuperHits >= 1) {
            strGain = 0; wtDrop = 2; gDelta = 0;
            m.lossInjuryRate = Math.max(10, m.lossInjuryRate - 2);
            sound.play("confirm");
        } else {
            strGain = 0; wtDrop = 2; gDelta = anguirusAssist ? -2 : -1;
            sound.play("angry");
        }
        if (strGain > 0) {
            m.strength = Math.min(4, m.strength + strGain);
            m.strengthTimerSeconds = 0;
            m.callStrengthActive = false;
        }
        if (!"I".equals(def.stage)) {
            m.weight = Math.max(def.minWeight, m.weight - wtDrop);
        }
        adjustGCellPoints(gDelta);
        saveNow();
    }

    private void startDmc1HighLowTraining() {
        anguirusAssist = false;
        dmc1Round = 0;
        dmc1Hits = 0;
        dmc1LastHit = -1;
        dmc1LastChoice = -1;
        for (int i = 0; i < 5; i++) {
            dmc1Results[i] = -1;
            dmc1Pattern[i] = rng.nextInt(2); // 0=HIGH(A), 1=LOW(B)
        }
        mode = ScreenMode.DMC1_TRAIN_HIGHLOW;
    }

    public void submitDmc1HighLowChoice(int choice) {
        if (mode != ScreenMode.DMC1_TRAIN_HIGHLOW) return;
        boolean hit = (choice != dmc1Pattern[dmc1Round]); // land attack when opponent guards opposite
        dmc1LastChoice = choice;
        dmc1LastHit = hit ? 1 : 0;
        dmc1Results[dmc1Round] = hit ? 1 : 0;
        if (hit) {
            dmc1Hits++;
            sound.play("attackHit");
        } else {
            sound.play("lose");
        }
        dmc1Round++;
        if (dmc1Round >= 5) {
            PetState.MonsterInstance m = state.active;
            m.trainingCountTotal++;
            m.stageTrainings = Math.min(99, m.stageTrainings + 1);
            computedSuperHits = (dmc1Hits >= 3) ? 4 : 0; // >=3/5 hits = official DMC Ver.1 success!
            mode = ScreenMode.TRAIN_PLAY;
            animTimer = 0f;
            sound.play(dmc1Hits >= 3 ? "win" : "lose");
        }
    }

    private void startDmhStopBarTraining(float speed) {
        anguirusAssist = false;
        dmhBarValue = 0f;
        dmhBarDir = 1f;
        dmhBarStopped = false;
        dmhBarSpeed = speed;
        mode = ScreenMode.DMH_TRAIN_STOPBAR;
    }

    public void stopDmhBar() {
        if (mode != ScreenMode.DMH_TRAIN_STOPBAR || dmhBarStopped) return;
        dmhBarStopped = true;
        PetState.MonsterInstance m = state.active;
        m.trainingCountTotal++;
        m.stageTrainings = Math.min(99, m.stageTrainings + 1);
        // Official Stop-Bar (DMC2/5, DMXW, MH20): stop near full (>=82%) to succeed!
        boolean success = (dmhBarValue >= 82f);
        computedSuperHits = success ? 4 : 0;
        mode = ScreenMode.TRAIN_PLAY;
        animTimer = 0f;
        sound.play(success ? "win" : "lose");
    }

    private void startDmc3MashTraining() {
        anguirusAssist = false;
        dmc3MashPower = 0;
        animTimer = 0f;
        mode = ScreenMode.DMC3_TRAIN_MASH;
    }

    public void mashDmc3() {
        if (mode != ScreenMode.DMC3_TRAIN_MASH) return;
        dmc3MashPower = Math.min(100, dmc3MashPower + 12);
        sound.play("select");
        if (dmc3MashPower >= 100) {
            finishDmc3MashTraining();
        }
    }

    private void finishDmc3MashTraining() {
        PetState.MonsterInstance m = state.active;
        m.trainingCountTotal++;
        m.stageTrainings = Math.min(99, m.stageTrainings + 1);
        boolean success = (dmc3MashPower >= 100);
        computedSuperHits = success ? 4 : 0;
        mode = ScreenMode.TRAIN_PLAY;
        animTimer = 0f;
        sound.play(success ? "win" : "lose");
    }

    private void startDmc4StopNumTraining() {
        anguirusAssist = false;
        dmc4Counter = 0f;
        dmc4Stopped = false;
        mode = ScreenMode.DMC4_TRAIN_STOPNUM;
    }

    public void stopDmc4Counter() {
        if (mode != ScreenMode.DMC4_TRAIN_STOPNUM || dmc4Stopped) return;
        dmc4Stopped = true;
        PetState.MonsterInstance m = state.active;
        m.trainingCountTotal++;
        m.stageTrainings = Math.min(99, m.stageTrainings + 1);
        int val = Math.round(dmc4Counter);
        boolean success = (val >= 90); // near 100 smashes the rock (authentic DMC4)
        computedSuperHits = success ? 4 : 0;
        mode = ScreenMode.TRAIN_PLAY;
        animTimer = 0f;
        sound.play(success ? "win" : "lose");
    }

    public List<GameDatabase.QuestStage> getActiveQuestList() {
        return db.getQuestsForVersion(getActiveVersion());
    }

    public int getMaxSelectableQuestIndex() {
        String ver = getActiveVersion();
        if ("vbuc".equals(ver)) {
            return Math.max(0, Math.min(db.vbucQuests.size() - 1, state.highestVbucQuestCleared));
        }
        if ("nspc".equals(ver)) {
            return Math.max(0, Math.min(db.nspcQuests.size() - 1, state.highestNspcQuestCleared));
        }
        if ("dsac".equals(ver)) {
            return Math.max(0, Math.min(db.dsacQuests.size() - 1, state.highestDsacQuestCleared));
        }
        if ("nsoc".equals(ver)) {
            return Math.max(0, Math.min(db.nsocQuests.size() - 1, state.highestNsocQuestCleared));
        }
        if ("wguc".equals(ver)) {
            return Math.max(0, Math.min(db.wgucQuests.size() - 1, state.highestWgucQuestCleared));
        }
        if ("memc".equals(ver)) {
            return Math.max(0, Math.min(db.memcQuests.size() - 1, state.highestMemcQuestCleared));
        }
        if ("swac".equals(ver)) {
            return Math.max(0, Math.min(db.swacQuests.size() - 1, state.highestSwacQuestCleared));
        }
        if ("tbrc".equals(ver)) {
            return Math.max(0, Math.min(db.tbrcQuests.size() - 1, state.highestTbrcQuestCleared));
        }
        if ("cwac".equals(ver)) {
            return Math.max(0, Math.min(db.cwacQuests.size() - 1, state.highestCwacQuestCleared));
        }
        if ("asec".equals(ver)) {
            return Math.max(0, Math.min(db.asecQuests.size() - 1, state.highestAsecQuestCleared));
        }
        if ("dmc1".equals(ver)) {
            return Math.max(0, Math.min(db.dmc1Quests.size() - 1, state.highestDmc1QuestCleared));
        }
        if ("dmc2".equals(ver)) {
            return Math.max(0, Math.min(db.dmc2Quests.size() - 1, state.highestDmc2QuestCleared));
        }
        if ("dmc3".equals(ver)) {
            return Math.max(0, Math.min(db.dmc3Quests.size() - 1, state.highestDmc3QuestCleared));
        }
        if ("dmc4".equals(ver)) {
            return Math.max(0, Math.min(db.dmc4Quests.size() - 1, state.highestDmc4QuestCleared));
        }
        if ("dmc5".equals(ver)) {
            return Math.max(0, Math.min(db.dmc5Quests.size() - 1, state.highestDmc5QuestCleared));
        }
        if ("dmgz".equals(ver)) {
            return Math.max(0, Math.min(db.dmgzQuests.size() - 1, state.highestDmgzQuestCleared));
        }
        if ("dmxw".equals(ver)) {
            return Math.max(0, Math.min(db.dmxwQuests.size() - 1, state.highestDmxwQuestCleared));
        }
        if ("dmh".equals(ver)) {
            return Math.max(0, Math.min(db.dmhQuests.size() - 1, state.highestDmhQuestCleared));
        }
        int maxAllowed = Math.min(20, state.highestQuestCleared);
        if (state.omegaObtained && state.highestQuestCleared >= 20) {
            return Math.min(db.quests.size() - 1, 21);
        }
        return Math.min(20, maxAllowed);
    }

    private void startColdBackupBattle() {
        if (state.backupSlots.isEmpty() || state.active.dp <= 0) {
            triggerRefuse();
            return;
        }
        if (state.backupSlots.size() == 1) {
            startColdBackupBattleAt(0);
        } else {
            openBackupPicker(1);
        }
    }

    private void startColdBackupBattleAt(int slotIdx) {
        if (slotIdx < 0 || slotIdx >= state.backupSlots.size() || state.active.dp <= 0) {
            triggerRefuse();
            return;
        }
        PetState.MonsterInstance target = state.backupSlots.get(slotIdx);
        if (target == null || target.isEgg || target.dead) {
            triggerRefuse();
            return;
        }
        GameDatabase.MonsterDef bDef = db.monsters.get(target.slug);
        if (bDef == null) {
            triggerRefuse();
            return;
        }
        this.battleKind = BattleKind.CONNECT_PENC_EXT;
        this.enemySlug = bDef.slug;
        this.enemyAttr = bDef.attribute;
        this.enemyPower = bDef.power;
        this.enemyPattern = "12111";
        this.enemyHandicap = 0;
        // Cross-version battle unlocks Slot 6 & opponent background!
        unlockCrossVersionBattle(bDef.version);
        consumeBattleEntryCost();
        battleDisplayPlayerSlug = state.active.slug;
        modeChangedThisBattle = false;
        animTimer = 0f;
        mode = ScreenMode.BATTLE_START_BANNER;
        sound.play("startBattle");
    }

    private void startQuestArea(int qIdx) {
        List<GameDatabase.QuestStage> qList = getActiveQuestList();
        if (qIdx < 0 || qIdx >= qList.size()) return;
        if (!isActiveZeroVb() && qIdx == 21 && !state.omegaObtained) {
            sound.play("error");
            return;
        }
        this.battleKind = BattleKind.QUEST;
        this.questIndex = qIdx;
        this.questRoundIndex = 0;
        this.questGMonTriggerPending = false;
        beginQuestRound();
    }

    private void beginQuestRound() {
        if (state.active.dp <= 0) {
            mode = ScreenMode.IDLE;
            selectedIcon = -1;
            sound.play("error");
            return;
        }
        List<GameDatabase.QuestStage> qList = getActiveQuestList();
        GameDatabase.QuestStage qs = qList.get(Math.min(questIndex, qList.size() - 1));
        GameDatabase.QuestRound qr = qs.rounds.get(questRoundIndex);
        this.enemySlug = qr.slug;
        this.enemyAttr = qr.attribute;
        this.enemyPower = qr.power;
        this.enemyPattern = qr.pattern;
        this.enemyHandicap = qr.handicap;
        consumeBattleEntryCost();
        battleDisplayPlayerSlug = state.active.slug;
        modeChangedThisBattle = false;
        animTimer = 0f;

        // Bandai manual p.15-16 sequence: Final Boss round shows WARNING -> Boss Appear -> BATTLE!
        boolean isBossRound = (questRoundIndex == qs.rounds.size() - 1);
        if (isBossRound) {
            mode = ScreenMode.QUEST_WARNING;
            sound.play("alarm");
        } else {
            mode = ScreenMode.QUEST_ENEMY_APPEAR;
            sound.play("confirm");
        }
    }

    private void acceptRandomEncounter() {
        GameDatabase.MonsterDef opp = db.monsters.get(pendingEncounterSlug);
        if (opp == null) {
            mode = ScreenMode.IDLE;
            return;
        }
        this.battleKind = BattleKind.RANDOM_ENCOUNTER;
        this.enemySlug = opp.slug;
        this.enemyAttr = opp.attribute;
        this.enemyPower = opp.power;
        this.enemyPattern = "12121";
        this.enemyHandicap = 0;
        consumeBattleEntryCost();
        enterPreBattleSequence();
    }

    private void consumeBattleEntryCost() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        m.dp = Math.max(0, m.dp - 1);
        if (!"I".equals(def.stage)) {
            m.weight = Math.max(def.minWeight, m.weight - 4);
        }
    }

    private void enterPreBattleSequence() {
        battleDisplayPlayerSlug = state.active.slug;
        modeChangedThisBattle = false;
        mode = ScreenMode.BATTLE_START_BANNER;
        animTimer = 0f;
        sound.play("startBattle");
    }

    private void finishBattleShakePhase() {
        GameDatabase.MonsterDef def = getActiveDef();
        computedSuperHits = GameDatabase.getSuperHits(def.attribute, getActiveVisibleGCells(), shakeCount);
        if ("mechagodzilla".equals(state.active.slug) && state.active.strength >= 4 && computedSuperHits == 5) {
            modeChangedThisBattle = true;
            mode = ScreenMode.BATTLE_MODE_CHANGE;
            animTimer = 0f;
            sound.play("evolve");
            return;
        }
        prepareBattleSimulation();
        mode = ScreenMode.BATTLE_PLAY;
        animTimer = 0f;
        sound.play("battle");
    }

    private void prepareBattleSimulation() {
        playerHp = 3;
        enemyHp = 3;
        exchangeIndex = 0;

        GameDatabase.MonsterDef def = getActiveDef();
        boolean isDmc = (battleKind == BattleKind.CONNECT_DMC);
        int myPwr = getActiveEffectivePower();
        int adv = GameDatabase.getAttributeAdvantage(def.attribute, enemyAttr, isDmc);
        int myHitrate = GameDatabase.calculateHitrate(myPwr, enemyPower, enemyHandicap, adv);
        int oppHitrate = Math.max(1, 100 - myHitrate);

        if (isDmc) {
            for (int i = 0; i < 3; i++) {
                playerExchangeHit[i] = true;
                enemyExchangeHit[i] = true;
                playerExchangeDmg[i] = 1;
                enemyExchangeDmg[i] = 1;
                playerExchangeSuper[i] = false;
                enemyExchangeSuper[i] = false;
            }
            boolean playerWins = rng.nextInt(100) < myHitrate;
            playerExchangeHit[3] = playerWins;
            enemyExchangeHit[3] = !playerWins;
            playerExchangeDmg[3] = playerWins ? 2 : 0;
            enemyExchangeDmg[3] = playerWins ? 0 : 2;
            playerExchangeSuper[3] = playerWins;
            enemyExchangeSuper[3] = !playerWins;
            battleWon = playerWins;
            return;
        }

        int simPHp = 3;
        int simEHp = 3;
        for (int i = 0; i < 5; i++) {
            int pDmgType = (i < computedSuperHits) ? 2 : 1;
            char patCh = (enemyPattern != null && i < enemyPattern.length()) ? enemyPattern.charAt(i) : '1';
            int eDmgType = (patCh == '2') ? 2 : 1;

            playerExchangeSuper[i] = (pDmgType >= 2);
            enemyExchangeSuper[i] = (eDmgType >= 2);

            boolean pLand = rng.nextInt(100) < myHitrate;
            boolean eLand = rng.nextInt(100) < oppHitrate;
            if (pLand && eLand && (simEHp - pDmgType <= 0) && (simPHp - eDmgType <= 0)) {
                if (rng.nextInt(100) < myHitrate) eLand = false;
                else pLand = false;
            }
            playerExchangeHit[i] = pLand;
            enemyExchangeHit[i] = eLand;
            playerExchangeDmg[i] = pLand ? pDmgType : 0;
            enemyExchangeDmg[i] = eLand ? eDmgType : 0;

            if (pLand) simEHp -= pDmgType;
            if (simEHp <= 0) break;
            if (eLand) simPHp -= eDmgType;
            if (simPHp <= 0) break;
        }
        if (simEHp > 0 && simPHp > 0) {
            boolean pWin = (simEHp < simPHp) || (simEHp == simPHp && rng.nextInt(100) < myHitrate);
            if (pWin) {
                playerExchangeHit[4] = true;
                playerExchangeDmg[4] = simEHp;
                simEHp = 0;
            } else {
                enemyExchangeHit[4] = true;
                enemyExchangeDmg[4] = simPHp;
                simPHp = 0;
            }
        }
        battleWon = (simEHp <= 0);
    }

    public static final float BATTLE_EXCHANGE_SEC = 2.15f;

    private void updateBattleAnimation() {
        int maxExchanges = (battleKind == BattleKind.CONNECT_DMC) ? 4 : 5;
        int stepIdx = (int) (animTimer / BATTLE_EXCHANGE_SEC);
        if (stepIdx > exchangeIndex && exchangeIndex < maxExchanges) {
            if (playerExchangeHit[exchangeIndex]) {
                enemyHp = Math.max(0, enemyHp - playerExchangeDmg[exchangeIndex]);
                sound.play(playerExchangeDmg[exchangeIndex] >= 2 ? "strongHit" : "attackHit");
            } else {
                sound.play("attack");
            }
            if (enemyHp > 0 && enemyExchangeHit[exchangeIndex]) {
                playerHp = Math.max(0, playerHp - enemyExchangeDmg[exchangeIndex]);
                sound.play(enemyExchangeDmg[exchangeIndex] >= 2 ? "strongHit" : "attackHit");
            }
            exchangeIndex++;
            if (enemyHp <= 0 || playerHp <= 0 || exchangeIndex >= maxExchanges) {
                recordBattleOutcome();
                mode = ScreenMode.BATTLE_RESULT;
                animTimer = 0f;
            }
        }
    }

    private void recordBattleOutcome() {
        PetState.MonsterInstance m = state.active;
        GameDatabase.MonsterDef def = getActiveDef();
        m.stageBattles++;
        m.lifetimeBattles++;
        if (battleWon) {
            m.lifetimeWins++;
            m.lossInjuryRate = Math.max(10, m.lossInjuryRate - 2);
            sound.play("win");
        } else {
            sound.play("lose");
            if (rng.nextInt(100) < m.lossInjuryRate) {
                inflictInjury(false);
            }
        }

        if (battleKind == BattleKind.QUEST || battleKind == BattleKind.CONNECT_PENC_GZ) {
            adjustGCellPoints(battleWon
                ? GameDatabase.getPenGzBattleWinGCellDelta(def.stage)
                : GameDatabase.getPenGzBattleLoseGCellDelta(def.stage));
        } else if (battleKind == BattleKind.RANDOM_ENCOUNTER) {
            adjustGCellPoints(battleWon
                ? GameDatabase.getEncounterWinGCellDelta(def.stage)
                : GameDatabase.getEncounterLoseGCellDelta(def.stage));
        } else {
            adjustGCellPoints(battleWon ? 6 : -4);
        }

        if (battleKind == BattleKind.CONNECT_PENC_GZ || battleKind == BattleKind.CONNECT_PENC_EXT || battleKind == BattleKind.CONNECT_DMC) {
            if (battleWon) {
                state.connectionWinsTotal++;
                if (state.connectionWinsTotal >= 50) state.unlockedBackgroundIds.add("shobijin");
            }
            if (battleKind == BattleKind.CONNECT_PENC_EXT) {
                state.nonIliadConnectionBattles++;
                checkConnectionBackgroundUnlocks();
            }
        }

        if (battleWon && "metalgaruru".equals(m.slug)
            && (battleKind == BattleKind.QUEST || battleKind == BattleKind.CONNECT_PENC_GZ)) {
            GameDatabase.MonsterDef eDef = db.monsters.get(enemySlug);
            if (eDef != null && eDef.isGMon) {
                m.defeatedGMons++;
                if (m.defeatedGMons >= 10) questGMonTriggerPending = true;
            }
        }
    }

    private void checkConnectionBackgroundUnlocks() {
        int c = state.nonIliadConnectionBattles;
        if (c >= 3) state.unlockedBackgroundIds.add("lakeside");
        if (c >= 5) state.unlockedBackgroundIds.add("underwater");
        if (c >= 8) state.unlockedBackgroundIds.add("castle");
        if (c >= 10) state.unlockedBackgroundIds.add("flower_field");
        if (c >= 12) state.unlockedBackgroundIds.add("factories");
        if (c >= 15) state.unlockedBackgroundIds.add("sky");
        if (c >= 18) state.unlockedBackgroundIds.add("genshi");
        if (c >= 20) state.unlockedBackgroundIds.add("ashino");
    }

    private void onBattleResultFinished() {
        if (state.active.dying || state.active.dead) {
            mode = ScreenMode.IDLE;
            return;
        }
        if (battleKind == BattleKind.QUEST) {
            List<GameDatabase.QuestStage> qList = getActiveQuestList();
            GameDatabase.QuestStage qs = qList.get(Math.min(questIndex, qList.size() - 1));
            if (battleWon) {
                if (questRoundIndex + 1 < qs.rounds.size()) {
                    questRoundIndex++;
                    beginQuestRound();
                    return;
                } else {
                    handleQuestAreaCleared(questIndex);
                    mode = ScreenMode.QUEST_CLEAR;
                    animTimer = 0f;
                    sound.play("reward");
                    return;
                }
            }
        } else if (battleKind == BattleKind.CONNECT_PENC_GZ && battleWon && questGMonTriggerPending && "metalgaruru".equals(state.active.slug)) {
            questGMonTriggerPending = false;
            triggerEvolution("metalgaruru_g");
            return;
        }
        mode = ScreenMode.IDLE;
        selectedIcon = -1;
        animTimer = 0f;
        saveNow();
    }

    private void handleQuestAreaCleared(int qIdx) {
        questUnlockBanner = "";
        String ver = getActiveVersion();
        if ("vbuc".equals(ver)) {
            if (qIdx + 1 > state.highestVbucQuestCleared) state.highestVbucQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("vbu_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("vbu_neo");
            saveNow();
            return;
        }
        if ("nspc".equals(ver)) {
            if (qIdx + 1 > state.highestNspcQuestCleared) state.highestNspcQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("nsp_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("nsp_neo");
            saveNow();
            return;
        }
        if ("dsac".equals(ver)) {
            if (qIdx + 1 > state.highestDsacQuestCleared) state.highestDsacQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("dsa_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("dsa_neo");
            saveNow();
            return;
        }
        if ("nsoc".equals(ver)) {
            if (qIdx + 1 > state.highestNsocQuestCleared) state.highestNsocQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("nso_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("nso_neo");
            saveNow();
            return;
        }
        if ("wguc".equals(ver)) {
            if (qIdx + 1 > state.highestWgucQuestCleared) state.highestWgucQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("wgu_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("wgu_neo");
            saveNow();
            return;
        }
        if ("memc".equals(ver)) {
            if (qIdx + 1 > state.highestMemcQuestCleared) state.highestMemcQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("mem_box");
            else if (qIdx == 9) state.unlockedBackgroundIds.add("mem_neo");
            saveNow();
            return;
        }
        if ("swac".equals(ver)) {
            if (qIdx + 1 > state.highestSwacQuestCleared) state.highestSwacQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("swa_box");
            else if (qIdx == 9) {
                state.unlockedBackgroundIds.add("swa_neo");
                tryTriggerClearQuestEvo();
            }
            saveNow();
            return;
        }
        if ("tbrc".equals(ver)) {
            if (qIdx + 1 > state.highestTbrcQuestCleared) state.highestTbrcQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("tbr_box");
            else if (qIdx == 9) {
                state.unlockedBackgroundIds.add("tbr_neo");
                tryTriggerClearQuestEvo();
            }
            saveNow();
            return;
        }
        if ("cwac".equals(ver)) {
            if (qIdx + 1 > state.highestCwacQuestCleared) state.highestCwacQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("cwa_box");
            else if (qIdx == 7 || qIdx == 11) {
                state.unlockedBackgroundIds.add("cwa_neo");
                tryTriggerClearQuestEvo();
            }
            saveNow();
            return;
        }
        if ("asec".equals(ver)) {
            if (qIdx + 1 > state.highestAsecQuestCleared) state.highestAsecQuestCleared = qIdx + 1;
            if (qIdx == 0) state.unlockedBackgroundIds.add("vbu_net");
            else if (qIdx == 4) state.unlockedBackgroundIds.add("ase_box");
            else if (qIdx == 7 || qIdx == 11) {
                state.unlockedBackgroundIds.add("ase_neo");
                tryTriggerClearQuestEvo();
            }
            saveNow();
            return;
        }
        if ("dmc1".equals(ver)) {
            if (qIdx + 1 > state.highestDmc1QuestCleared) state.highestDmc1QuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmc2".equals(ver)) {
            if (qIdx + 1 > state.highestDmc2QuestCleared) state.highestDmc2QuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmc3".equals(ver)) {
            if (qIdx + 1 > state.highestDmc3QuestCleared) state.highestDmc3QuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmc4".equals(ver)) {
            if (qIdx + 1 > state.highestDmc4QuestCleared) state.highestDmc4QuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmc5".equals(ver)) {
            if (qIdx + 1 > state.highestDmc5QuestCleared) state.highestDmc5QuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmgz".equals(ver)) {
            if (qIdx + 1 > state.highestDmgzQuestCleared) state.highestDmgzQuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmxw".equals(ver)) {
            if (qIdx + 1 > state.highestDmxwQuestCleared) state.highestDmxwQuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if ("dmh".equals(ver)) {
            if (qIdx + 1 > state.highestDmhQuestCleared) state.highestDmhQuestCleared = qIdx + 1;
            saveNow();
            return;
        }
        if (qIdx + 1 > state.highestQuestCleared) {
            state.highestQuestCleared = qIdx + 1;
        }
        if (qIdx == 0) state.unlockedBackgroundIds.add("grid");
        else if (qIdx == 4) state.unlockedBackgroundIds.add("godzilla_logo");
        else if (qIdx == 9) {
            state.ghidorahEggUnlocked = true;
            state.unlockedBackgroundIds.add("gcell_2");
        } else if (qIdx == 14) state.unlockedBackgroundIds.add("title_screen");
        else if (qIdx == 20) state.unlockedBackgroundIds.add("godzilla_skin");
        else if (qIdx == 21) state.unlockedBackgroundIds.add("omega_g_bg");
        saveNow();
    }

    private void startWifiLinkSession(String linkMode) {
        this.pendingLinkMode = linkMode;
        GameDatabase.MonsterDef def = getActiveDef();
        int idealShakes = GameDatabase.getMegahitIdealShakes(def.attribute, getActiveVisibleGCells());
        int sh = GameDatabase.getSuperHits(def.attribute, getActiveVisibleGCells(), idealShakes);

        ProngLinkManager.PeerPacket offer = new ProngLinkManager.PeerPacket();
        offer.mode = linkMode;
        offer.slug = state.active.slug;
        offer.attribute = def.attribute;
        offer.power = getActiveEffectivePower();
        offer.superHits = sh;
        offer.seed = System.currentTimeMillis();

        int ordIdx = Math.max(0, db.order.indexOf(state.active.slug));
        int bonus = Math.max(0, offer.power - def.power);
        this.myOfflineCode = ProngLinkManager.encodeOfflineCode(ordIdx, bonus, 4);

        mode = ScreenMode.CONNECT_LINK_WAIT;
        animTimer = 0f;
        sound.play("confirm");

        prongLink.startSession(offer, peer -> {
            synchronized (VPetEngine.this) {
                if (mode != ScreenMode.CONNECT_LINK_WAIT) return;
                applyConnectedPeer(peer);
            }
        });
    }

    private void startOfflineCodeMenu(String linkMode) {
        this.pendingLinkMode = linkMode;
        GameDatabase.MonsterDef def = getActiveDef();
        int ordIdx = Math.max(0, db.order.indexOf(state.active.slug));
        int bonus = Math.max(0, getActiveEffectivePower() - def.power);
        this.myOfflineCode = ProngLinkManager.encodeOfflineCode(ordIdx, bonus, 4);
        sound.play("confirm");
        openMenu(ScreenMode.MENU_LIST, "CODE_HOW", "ID:" + myOfflineCode, new String[]{"INPUT", "BACK"});
    }

    private void submitEnteredCode() {
        String hex = String.format("%X%X%X%X", codeDigits[0], codeDigits[1], codeDigits[2], codeDigits[3]);
        ProngLinkManager.PeerPacket peer = ProngLinkManager.decodeOfflineCode(db, hex, pendingLinkMode);
        if (peer == null) {
            sound.play("error");
            return;
        }
        applyConnectedPeer(peer);
    }

    private void applyConnectedPeer(ProngLinkManager.PeerPacket peer) {
        if ("JOGRESS".equals(peer.mode)) {
            String res = db.getJogressResult(state.active.slug, peer.slug);
            if (res == null) res = db.getJogressResult(state.active.slug, "EXTERNAL_PENC");
            if (res == null) {
                triggerRefuse();
                return;
            }
            startJogressSequence(peer.slug, res);
        } else if ("BATTLE_DMC".equals(peer.mode)) {
            this.battleKind = BattleKind.CONNECT_DMC;
            this.enemySlug = peer.slug;
            this.enemyAttr = peer.attribute;
            this.enemyPower = peer.power;
            this.enemyHandicap = 0;
            consumeBattleEntryCost();
            enterPreBattleSequence();
        } else {
            this.battleKind = BattleKind.CONNECT_PENC_GZ;
            this.enemySlug = peer.slug;
            this.enemyAttr = peer.attribute;
            this.enemyPower = peer.power;
            this.enemyPattern = peer.superHits >= 4 ? "22211" : "21211";
            this.enemyHandicap = 0;
            GameDatabase.MonsterDef eDef = db.monsters.get(peer.slug);
            if (eDef != null) {
                unlockCrossVersionBattle(eDef.version);
            }
            consumeBattleEntryCost();
            enterPreBattleSequence();
        }
    }

    private void openSimPartnerPicker(boolean forJogress, boolean externalPenC) {
        this.simForJogress = forJogress;
        simPartnerSlugs.clear();
        GameDatabase.MonsterDef myDef = getActiveDef();

        if (forJogress) {
            java.util.Map<String, String> map = db.jogressMatrix.get(state.active.slug);
            if (map != null) {
                for (String slug : db.order) {
                    if (map.containsKey(slug)) simPartnerSlugs.add(slug);
                }
                if (map.containsKey("EXTERNAL_PENC")) simPartnerSlugs.add("EXTERNAL_PENC");
            }
        } else if (externalPenC) {
            String[] classicReps = {"agu", "gabu", "tyrano", "garuru", "fly", "weregaruru", "atlurkabuteri", "metalgaruru"};
            for (String s : classicReps) {
                if (db.monsters.containsKey(s)) simPartnerSlugs.add(s);
            }
            this.battleKind = BattleKind.CONNECT_PENC_EXT;
        } else {
            for (String slug : db.order) {
                GameDatabase.MonsterDef d = db.monsters.get(slug);
                if (d != null && d.canBattle) simPartnerSlugs.add(slug);
            }
            this.battleKind = BattleKind.CONNECT_PENC_GZ;
        }

        if (simPartnerSlugs.isEmpty()) {
            triggerRefuse();
            return;
        }
        simPartnerCursor = 0;
        for (int i = 0; i < simPartnerSlugs.size(); i++) {
            GameDatabase.MonsterDef d = db.monsters.get(simPartnerSlugs.get(i));
            if (d != null && d.stage.equals(myDef.stage)) {
                simPartnerCursor = i;
                break;
            }
        }
        mode = ScreenMode.SIM_PARTNER_SELECT;
        sound.play("confirm");
    }

    private void confirmSimPartner() {
        String picked = simPartnerSlugs.get(simPartnerCursor);
        if (simForJogress) {
            String res = db.getJogressResult(state.active.slug, picked);
            if (res == null) { triggerRefuse(); return; }
            String displayPartner = "EXTERNAL_PENC".equals(picked) ? "agu" : picked;
            startJogressSequence(displayPartner, res);
        } else {
            GameDatabase.MonsterDef opp = db.monsters.get(picked);
            if (opp == null) return;
            this.enemySlug = opp.slug;
            this.enemyAttr = opp.attribute;
            this.enemyPower = opp.power;
            this.enemyPattern = "21211";
            this.enemyHandicap = 0;
            consumeBattleEntryCost();
            enterPreBattleSequence();
        }
    }

    private void startSimulatedDmcBattle() {
        String myStage = getActiveDef().stage;
        List<GameDatabase.MonsterDef> pool = new ArrayList<>();
        for (String slug : db.order) {
            GameDatabase.MonsterDef d = db.monsters.get(slug);
            if (d != null && d.stage.equals(myStage) && d.canBattle) pool.add(d);
        }
        if (pool.isEmpty()) pool.add(db.monsters.get("godzilla_1954"));
        GameDatabase.MonsterDef opp = pool.get(rng.nextInt(pool.size()));
        this.battleKind = BattleKind.CONNECT_DMC;
        this.enemySlug = opp.slug;
        this.enemyAttr = opp.attribute;
        this.enemyPower = opp.power;
        this.enemyHandicap = 0;
        consumeBattleEntryCost();
        enterPreBattleSequence();
    }

    private void executeBackupJogress() {
        if (state.backupSlots.isEmpty()) {
            triggerRefuse();
            return;
        }
        if (state.backupSlots.size() == 1) {
            executeBackupJogressAt(0);
        } else {
            openBackupPicker(2);
        }
    }

    private void executeBackupJogressAt(int slotIdx) {
        if (slotIdx < 0 || slotIdx >= state.backupSlots.size()) {
            triggerRefuse();
            return;
        }
        PetState.MonsterInstance partner = state.backupSlots.get(slotIdx);
        if (partner == null || partner.isEgg) {
            triggerRefuse();
            return;
        }
        String partnerSlug = partner.slug;
        String resultSlug = db.getJogressResult(state.active.slug, partnerSlug);
        if (resultSlug == null) {
            triggerRefuse();
            return;
        }
        state.backupSlots.remove(slotIdx);
        state.syncPrimaryBackup();
        startJogressSequence(partnerSlug, resultSlug);
    }

    private void startJogressSequence(String partnerSlug, String resultSlug) {
        this.evolveFromSlug = state.active.slug;
        this.jogressPartnerSlug = partnerSlug;
        this.evolveToSlug = resultSlug;
        this.mode = ScreenMode.JOGRESS_BANNER;
        this.animTimer = 0f;
        sound.play("compatible");
        sound.hapticClick(130);
    }
}
