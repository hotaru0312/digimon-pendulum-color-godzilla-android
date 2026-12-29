package com.pengz.vpet;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

public class PetState {

    public static class MonsterInstance {
        public boolean isEgg = true;
        public String version = "gz"; // "gz" (Godzilla) or "vbuc" (Zero Virus Busters)
        public String eggType = "Godzilla"; // "Godzilla", "Ghidorah", or "VirusBusters"
        public String slug = "bota";
        public boolean traitedEgg = false;

        public long ageSeconds = 0;
        public long stageElapsedSeconds = 0;
        public boolean evoFailed = false;

        public int weight = 5;
        public int hunger = 0;    // 0..4
        public int strength = 0;  // 0..4
        public int gCellPoints = 0;
        public int dp = 0;

        public int careMistakes = 0;
        public int proteinFedCount = 0;     // resets/tracks every 4 proteins
        public int lossInjuryRate = 10;     // 10% .. 50%

        public int stageBattles = 0;
        public int lifetimeBattles = 0;
        public int lifetimeWins = 0;
        public int defeatedGMons = 0;       // for MetalGarurumon -> MetalGarurumon: G-Erosion Mode

        public int poopCount = 0;           // 0..8
        public boolean injured = false;
        public boolean sick = false;
        public int injuryCountThisStage = 0;
        public int sicknessCountThisStage = 0;
        public long afflictionElapsedSeconds = 0;
        public int starvationCount = 0;

        public boolean asleep = false;
        public boolean lightsOff = false;
        public boolean coldMode = false;
        public long continuousSleepSeconds = 0;
        public long disturbedAwakeSecondsLeft = 0;
        public boolean sleepCallDoneTonight = false;

        // Active call tracking
        public boolean callHungerActive = false;
        public long callHungerSecondsLeft = 0;
        public boolean callStrengthActive = false;
        public long callStrengthSecondsLeft = 0;
        public boolean callSleepActive = false;
        public long callSleepSecondsLeft = 0;

        // Cycle timers
        public long hungerPauseSecondsLeft = 0; // 60-min bonus pause when filled to 4 hearts
        public long hungerTimerSeconds = 0;
        public long strengthTimerSeconds = 0;
        public long poopTimerSeconds = 0;

        // Training & Encounter counters
        public int trainingCountTotal = 0;
        public int stageTrainings = 0; // 0..99, resets on evolution (PenC 8/9 FULL at 16, MH20/DMC need 24-32+)
        public int encounterPointer = 0;

        // Dying / dead state
        public boolean dying = false;
        public float dyingSecondsLeft = 0f;
        public int dyingRescueShakes = 0;
        public boolean dead = false;
        public boolean leftTraitedEgg = false;

        // Persisted Random Encounter state (for background notification wakeups)
        public String pendingEncounterSlug = "";
        public long pendingEncounterExpiryMs = 0L;
        public int lastEncounterDayMinute = -1;

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("isEgg", isEgg);
            o.put("version", version);
            o.put("eggType", eggType);
            o.put("slug", slug);
            o.put("traitedEgg", traitedEgg);
            o.put("ageSeconds", ageSeconds);
            o.put("stageElapsedSeconds", stageElapsedSeconds);
            o.put("evoFailed", evoFailed);
            o.put("weight", weight);
            o.put("hunger", hunger);
            o.put("strength", strength);
            o.put("gCellPoints", gCellPoints);
            o.put("dp", dp);
            o.put("careMistakes", careMistakes);
            o.put("proteinFedCount", proteinFedCount);
            o.put("lossInjuryRate", lossInjuryRate);
            o.put("stageBattles", stageBattles);
            o.put("lifetimeBattles", lifetimeBattles);
            o.put("lifetimeWins", lifetimeWins);
            o.put("defeatedGMons", defeatedGMons);
            o.put("poopCount", poopCount);
            o.put("injured", injured);
            o.put("sick", sick);
            o.put("injuryCountThisStage", injuryCountThisStage);
            o.put("sicknessCountThisStage", sicknessCountThisStage);
            o.put("afflictionElapsedSeconds", afflictionElapsedSeconds);
            o.put("starvationCount", starvationCount);
            o.put("asleep", asleep);
            o.put("lightsOff", lightsOff);
            o.put("coldMode", coldMode);
            o.put("continuousSleepSeconds", continuousSleepSeconds);
            o.put("disturbedAwakeSecondsLeft", disturbedAwakeSecondsLeft);
            o.put("sleepCallDoneTonight", sleepCallDoneTonight);
            o.put("callHungerActive", callHungerActive);
            o.put("callHungerSecondsLeft", callHungerSecondsLeft);
            o.put("callStrengthActive", callStrengthActive);
            o.put("callStrengthSecondsLeft", callStrengthSecondsLeft);
            o.put("callSleepActive", callSleepActive);
            o.put("callSleepSecondsLeft", callSleepSecondsLeft);
            o.put("hungerPauseSecondsLeft", hungerPauseSecondsLeft);
            o.put("hungerTimerSeconds", hungerTimerSeconds);
            o.put("strengthTimerSeconds", strengthTimerSeconds);
            o.put("poopTimerSeconds", poopTimerSeconds);
            o.put("trainingCountTotal", trainingCountTotal);
            o.put("stageTrainings", stageTrainings);
            o.put("encounterPointer", encounterPointer);
            o.put("dying", dying);
            o.put("dyingSecondsLeft", (double) dyingSecondsLeft);
            o.put("dyingRescueShakes", dyingRescueShakes);
            o.put("dead", dead);
            o.put("leftTraitedEgg", leftTraitedEgg);
            o.put("pendingEncounterSlug", pendingEncounterSlug);
            o.put("pendingEncounterExpiryMs", pendingEncounterExpiryMs);
            o.put("lastEncounterDayMinute", lastEncounterDayMinute);
            return o;
        }

        public static MonsterInstance fromJson(JSONObject o) {
            if (o == null) return null;
            MonsterInstance m = new MonsterInstance();
            m.isEgg = o.optBoolean("isEgg", false);
            m.eggType = o.optString("eggType", "Godzilla");
            m.slug = o.optString("slug", "bota");
            m.version = o.optString("version", ("VirusBusters".equalsIgnoreCase(m.eggType) || m.slug.startsWith("vb_")) ? "vbuc" : "gz");
            m.traitedEgg = o.optBoolean("traitedEgg", false);
            m.ageSeconds = o.optLong("ageSeconds", 0);
            m.stageElapsedSeconds = o.optLong("stageElapsedSeconds", 0);
            m.evoFailed = o.optBoolean("evoFailed", false);
            m.weight = o.optInt("weight", 5);
            m.hunger = o.optInt("hunger", 0);
            m.strength = o.optInt("strength", 0);
            m.gCellPoints = o.optInt("gCellPoints", 0);
            m.dp = o.optInt("dp", 0);
            m.careMistakes = o.optInt("careMistakes", 0);
            m.proteinFedCount = o.optInt("proteinFedCount", 0);
            m.lossInjuryRate = o.optInt("lossInjuryRate", 10);
            m.stageBattles = o.optInt("stageBattles", 0);
            m.lifetimeBattles = o.optInt("lifetimeBattles", 0);
            m.lifetimeWins = o.optInt("lifetimeWins", 0);
            m.defeatedGMons = o.optInt("defeatedGMons", 0);
            m.poopCount = o.optInt("poopCount", 0);
            m.injured = o.optBoolean("injured", false);
            m.sick = o.optBoolean("sick", false);
            m.injuryCountThisStage = o.optInt("injuryCountThisStage", 0);
            m.sicknessCountThisStage = o.optInt("sicknessCountThisStage", 0);
            m.afflictionElapsedSeconds = o.optLong("afflictionElapsedSeconds", 0);
            m.starvationCount = o.optInt("starvationCount", 0);
            m.asleep = o.optBoolean("asleep", false);
            m.lightsOff = o.optBoolean("lightsOff", false);
            m.coldMode = o.optBoolean("coldMode", false);
            m.continuousSleepSeconds = o.optLong("continuousSleepSeconds", 0);
            m.disturbedAwakeSecondsLeft = o.optLong("disturbedAwakeSecondsLeft", 0);
            m.sleepCallDoneTonight = o.optBoolean("sleepCallDoneTonight", false);
            m.callHungerActive = o.optBoolean("callHungerActive", false);
            m.callHungerSecondsLeft = o.optLong("callHungerSecondsLeft", 0);
            m.callStrengthActive = o.optBoolean("callStrengthActive", false);
            m.callStrengthSecondsLeft = o.optLong("callStrengthSecondsLeft", 0);
            m.callSleepActive = o.optBoolean("callSleepActive", false);
            m.callSleepSecondsLeft = o.optLong("callSleepSecondsLeft", 0);
            m.hungerPauseSecondsLeft = o.optLong("hungerPauseSecondsLeft", 0);
            m.hungerTimerSeconds = o.optLong("hungerTimerSeconds", 0);
            m.strengthTimerSeconds = o.optLong("strengthTimerSeconds", 0);
            m.poopTimerSeconds = o.optLong("poopTimerSeconds", 0);
            m.trainingCountTotal = o.optInt("trainingCountTotal", 0);
            m.stageTrainings = o.optInt("stageTrainings", 0);
            m.encounterPointer = o.optInt("encounterPointer", 0);
            m.dying = o.optBoolean("dying", false);
            m.dyingSecondsLeft = (float) o.optDouble("dyingSecondsLeft", 0);
            m.dyingRescueShakes = o.optInt("dyingRescueShakes", 0);
            m.dead = o.optBoolean("dead", false);
            m.leftTraitedEgg = o.optBoolean("leftTraitedEgg", false);
            m.pendingEncounterSlug = o.optString("pendingEncounterSlug", "");
            m.pendingEncounterExpiryMs = o.optLong("pendingEncounterExpiryMs", 0L);
            m.lastEncounterDayMinute = o.optInt("lastEncounterDayMinute", -1);
            return m;
        }

        public int getWinRatioPercent() {
            if (lifetimeBattles <= 0) return 0;
            return (lifetimeWins * 100) / lifetimeBattles;
        }

        public boolean isCallLightOn() {
            if (isEgg || dead || coldMode) return false;
            boolean h = callHungerActive && hunger == 0;
            boolean s = callStrengthActive && strength == 0;
            boolean sl = callSleepActive && asleep && !lightsOff;
            return h || s || sl;
        }

        public String getActiveCallReasons() {
            if (isEgg || dead || coldMode) return "";
            StringBuilder sb = new StringBuilder();
            if (callHungerActive && hunger == 0) sb.append("肚餓");
            if (callStrengthActive && strength == 0) {
                if (sb.length() > 0) sb.append("、");
                sb.append("體力/力量=0(訓練或食蛋白)");
            }
            if (callSleepActive && asleep && !lightsOff) {
                if (sb.length() > 0) sb.append("、");
                sb.append("睡覺未熄燈");
            }
            return sb.toString();
        }
    }

    public static final int MAX_BACKUP_SLOTS = 10;

    public MonsterInstance active = new MonsterInstance();
    public MonsterInstance backup = null; // mirrors backupSlots.get(0) for backward compatibility
    public final java.util.List<MonsterInstance> backupSlots = new java.util.ArrayList<>();

    public void syncPrimaryBackup() {
        backup = backupSlots.isEmpty() ? null : backupSlots.get(0);
    }

    public final Set<String> unlockedSlugs = new HashSet<>();
    public final Set<String> unlockedBackgroundIds = new HashSet<>();
    public boolean ghidorahEggUnlocked = false;
    public boolean omegaObtained = false;
    public int highestQuestCleared = 0; // 0..21 (Stage 1..20 = 1..20, Stage F = 21, Stage Omega = 22)
    public int highestVbucQuestCleared = 0; // 0..10 (Stage 1..9 = 1..9, Stage F = 10)
    public int highestNspcQuestCleared = 0; // 0..10
    public int highestDsacQuestCleared = 0; // 0..10
    public int highestNsocQuestCleared = 0; // 0..10
    public int highestWgucQuestCleared = 0; // 0..10
    public int highestMemcQuestCleared = 0; // 0..10
    public int highestSwacQuestCleared = 0; // 0..10
    public int highestTbrcQuestCleared = 0; // 0..10
    public int highestCwacQuestCleared = 0; // 0..10
    public int highestAsecQuestCleared = 0; // 0..10
    public int highestDmc1QuestCleared = 0; // 0..8
    public int highestDmc2QuestCleared = 0; // 0..8
    public int highestDmc3QuestCleared = 0; // 0..8
    public int highestDmc4QuestCleared = 0; // 0..8
    public int highestDmc5QuestCleared = 0; // 0..8
    public int highestDmgzQuestCleared = 0; // 0..8
    public int highestDmxwQuestCleared = 0; // 0..8
    public int highestDmhQuestCleared = 0; // 0..8
    public boolean vbucSlot6Unlocked = false;
    public boolean nspSlot6Unlocked = false;
    public boolean dsaSlot6Unlocked = false;
    public boolean nsoSlot6Unlocked = false;
    public boolean wguSlot6Unlocked = false;
    public boolean memSlot6Unlocked = false;
    public boolean swaSlot6Unlocked = false;
    public boolean tbrSlot6Unlocked = false;
    public boolean cwaSlot6Unlocked = false;
    public boolean aseSlot6Unlocked = false;
    public int connectionWinsTotal = 0;
    public int nonIliadConnectionBattles = 0;

    // Device settings
    public String selectedBackgroundId = "gcell_1";
    public int brightnessStep = 5;  // 1..5
    public int volumeLevel = SoundEngine.VOL_LOUD;
    public boolean clock24Hour = true;
    public long clockOffsetSeconds = 0; // difference from real local clock
    public boolean sideGodzillaShell = true; // true = Side Godzilla (Black), false = Side Digimon (White/Blue)
    public int timeMultiplier = 1; // 1 = Authentic Real-Time, optional 10 / 60 / 360
    public int uiLayoutMode = 0;   // 0 = Auto (Watch on Watch Ultra, Handheld on S25 Ultra), 1 = Watch, 2 = Handheld
    public int displayScaleMode = 0; // Phone LCD scale: 0=AutoInt, 1=Fit, 2=1x(96), 3=2x, 4=3x, 5=4x, 6=5x, 7=6x, 8=8x, 9=10x
    public int notifyTargetMode = 0; // 0=Phone Only, 1=Watch Only, 2=Both
    public boolean showHelperHud = true;

    public long lastSavedEpochMs = System.currentTimeMillis();

    public PetState() {
        unlockedBackgroundIds.add("gcell_1");
        unlockedBackgroundIds.add("vbu_field");
        unlockedBackgroundIds.add("nsp_field");
        unlockedBackgroundIds.add("dsa_field");
        unlockedBackgroundIds.add("nso_field");
        unlockedBackgroundIds.add("wgu_field");
        unlockedBackgroundIds.add("mem_field");
        unlockedBackgroundIds.add("swa_field");
        unlockedBackgroundIds.add("tbr_field");
        unlockedBackgroundIds.add("cwa_field");
        unlockedBackgroundIds.add("ase_field");
        unlockedBackgroundIds.add("dmc1_field");
        unlockedBackgroundIds.add("dmc1_grid");
        unlockedBackgroundIds.add("dmc2_field");
        unlockedBackgroundIds.add("dmc3_field");
        unlockedBackgroundIds.add("dmc4_field");
        unlockedBackgroundIds.add("dmc5_field");
        unlockedBackgroundIds.add("dmgz_field");
        unlockedBackgroundIds.add("dmxw_field");
        unlockedBackgroundIds.add("dmh_field");
    }

    public JSONObject toJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("active", active.toJson());
        syncPrimaryBackup();
        if (backup != null) {
            root.put("backup", backup.toJson());
        }
        JSONArray bArr = new JSONArray();
        for (MonsterInstance bi : backupSlots) {
            if (bi != null) bArr.put(bi.toJson());
        }
        root.put("backupSlots", bArr);
        JSONArray uSlugs = new JSONArray();
        for (String s : unlockedSlugs) uSlugs.put(s);
        root.put("unlockedSlugs", uSlugs);

        JSONArray uBgs = new JSONArray();
        for (String b : unlockedBackgroundIds) uBgs.put(b);
        root.put("unlockedBackgroundIds", uBgs);

        root.put("ghidorahEggUnlocked", ghidorahEggUnlocked);
        root.put("omegaObtained", omegaObtained);
        root.put("highestQuestCleared", highestQuestCleared);
        root.put("highestVbucQuestCleared", highestVbucQuestCleared);
        root.put("highestNspcQuestCleared", highestNspcQuestCleared);
        root.put("highestDsacQuestCleared", highestDsacQuestCleared);
        root.put("highestNsocQuestCleared", highestNsocQuestCleared);
        root.put("highestWgucQuestCleared", highestWgucQuestCleared);
        root.put("highestMemcQuestCleared", highestMemcQuestCleared);
        root.put("highestSwacQuestCleared", highestSwacQuestCleared);
        root.put("highestTbrcQuestCleared", highestTbrcQuestCleared);
        root.put("highestCwacQuestCleared", highestCwacQuestCleared);
        root.put("highestAsecQuestCleared", highestAsecQuestCleared);
        root.put("highestDmc1QuestCleared", highestDmc1QuestCleared);
        root.put("highestDmc2QuestCleared", highestDmc2QuestCleared);
        root.put("highestDmc3QuestCleared", highestDmc3QuestCleared);
        root.put("highestDmc4QuestCleared", highestDmc4QuestCleared);
        root.put("highestDmc5QuestCleared", highestDmc5QuestCleared);
        root.put("highestDmgzQuestCleared", highestDmgzQuestCleared);
        root.put("highestDmxwQuestCleared", highestDmxwQuestCleared);
        root.put("highestDmhQuestCleared", highestDmhQuestCleared);
        root.put("vbucSlot6Unlocked", vbucSlot6Unlocked);
        root.put("nspSlot6Unlocked", nspSlot6Unlocked);
        root.put("dsaSlot6Unlocked", dsaSlot6Unlocked);
        root.put("nsoSlot6Unlocked", nsoSlot6Unlocked);
        root.put("wguSlot6Unlocked", wguSlot6Unlocked);
        root.put("memSlot6Unlocked", memSlot6Unlocked);
        root.put("swaSlot6Unlocked", swaSlot6Unlocked);
        root.put("tbrSlot6Unlocked", tbrSlot6Unlocked);
        root.put("cwaSlot6Unlocked", cwaSlot6Unlocked);
        root.put("aseSlot6Unlocked", aseSlot6Unlocked);
        root.put("connectionWinsTotal", connectionWinsTotal);
        root.put("nonIliadConnectionBattles", nonIliadConnectionBattles);
        root.put("selectedBackgroundId", selectedBackgroundId);
        root.put("brightnessStep", brightnessStep);
        root.put("volumeLevel", volumeLevel);
        root.put("clock24Hour", clock24Hour);
        root.put("clockOffsetSeconds", clockOffsetSeconds);
        root.put("sideGodzillaShell", sideGodzillaShell);
        root.put("timeMultiplier", timeMultiplier);
        root.put("uiLayoutMode", uiLayoutMode);
        root.put("displayScaleMode", displayScaleMode);
        root.put("notifyTargetMode", notifyTargetMode);
        root.put("showHelperHud", showHelperHud);
        root.put("lastSavedEpochMs", System.currentTimeMillis());
        return root;
    }

    public static PetState fromJson(JSONObject root) {
        PetState st = new PetState();
        st.active = MonsterInstance.fromJson(root.optJSONObject("active"));
        if (st.active == null) st.active = new MonsterInstance();
        JSONArray bArr = root.optJSONArray("backupSlots");
        if (bArr != null) {
            for (int i = 0; i < bArr.length() && st.backupSlots.size() < MAX_BACKUP_SLOTS; i++) {
                MonsterInstance bi = MonsterInstance.fromJson(bArr.optJSONObject(i));
                if (bi != null) st.backupSlots.add(bi);
            }
        }
        if (st.backupSlots.isEmpty()) {
            MonsterInstance legacy = MonsterInstance.fromJson(root.optJSONObject("backup"));
            if (legacy != null) st.backupSlots.add(legacy);
        }
        st.syncPrimaryBackup();

        JSONArray uSlugs = root.optJSONArray("unlockedSlugs");
        if (uSlugs != null) {
            for (int i = 0; i < uSlugs.length(); i++) st.unlockedSlugs.add(uSlugs.optString(i));
        }
        JSONArray uBgs = root.optJSONArray("unlockedBackgroundIds");
        if (uBgs != null) {
            for (int i = 0; i < uBgs.length(); i++) st.unlockedBackgroundIds.add(uBgs.optString(i));
        }
        st.unlockedBackgroundIds.add("gcell_1");
        st.unlockedBackgroundIds.add("vbu_field");
        st.unlockedBackgroundIds.add("nsp_field");
        st.unlockedBackgroundIds.add("dsa_field");
        st.unlockedBackgroundIds.add("nso_field");
        st.unlockedBackgroundIds.add("wgu_field");
        st.unlockedBackgroundIds.add("mem_field");
        st.unlockedBackgroundIds.add("swa_field");
        st.unlockedBackgroundIds.add("tbr_field");
        st.unlockedBackgroundIds.add("cwa_field");
        st.unlockedBackgroundIds.add("ase_field");

        st.ghidorahEggUnlocked = root.optBoolean("ghidorahEggUnlocked", false);
        st.omegaObtained = root.optBoolean("omegaObtained", false);
        st.highestQuestCleared = root.optInt("highestQuestCleared", 0);
        st.highestVbucQuestCleared = root.optInt("highestVbucQuestCleared", 0);
        st.highestNspcQuestCleared = root.optInt("highestNspcQuestCleared", 0);
        st.highestDsacQuestCleared = root.optInt("highestDsacQuestCleared", 0);
        st.highestNsocQuestCleared = root.optInt("highestNsocQuestCleared", 0);
        st.highestWgucQuestCleared = root.optInt("highestWgucQuestCleared", 0);
        st.highestMemcQuestCleared = root.optInt("highestMemcQuestCleared", 0);
        st.highestSwacQuestCleared = root.optInt("highestSwacQuestCleared", 0);
        st.highestTbrcQuestCleared = root.optInt("highestTbrcQuestCleared", 0);
        st.highestCwacQuestCleared = root.optInt("highestCwacQuestCleared", 0);
        st.highestAsecQuestCleared = root.optInt("highestAsecQuestCleared", 0);
        st.highestDmc1QuestCleared = root.optInt("highestDmc1QuestCleared", 0);
        st.highestDmc2QuestCleared = root.optInt("highestDmc2QuestCleared", 0);
        st.highestDmc3QuestCleared = root.optInt("highestDmc3QuestCleared", 0);
        st.highestDmc4QuestCleared = root.optInt("highestDmc4QuestCleared", 0);
        st.highestDmc5QuestCleared = root.optInt("highestDmc5QuestCleared", 0);
        st.highestDmgzQuestCleared = root.optInt("highestDmgzQuestCleared", 0);
        st.highestDmxwQuestCleared = root.optInt("highestDmxwQuestCleared", 0);
        st.highestDmhQuestCleared = root.optInt("highestDmhQuestCleared", 0);
        st.vbucSlot6Unlocked = root.optBoolean("vbucSlot6Unlocked", false);
        st.nspSlot6Unlocked = root.optBoolean("nspSlot6Unlocked", false);
        st.dsaSlot6Unlocked = root.optBoolean("dsaSlot6Unlocked", false);
        st.nsoSlot6Unlocked = root.optBoolean("nsoSlot6Unlocked", false);
        st.wguSlot6Unlocked = root.optBoolean("wguSlot6Unlocked", false);
        st.memSlot6Unlocked = root.optBoolean("memSlot6Unlocked", false);
        st.swaSlot6Unlocked = root.optBoolean("swaSlot6Unlocked", false);
        st.tbrSlot6Unlocked = root.optBoolean("tbrSlot6Unlocked", false);
        st.cwaSlot6Unlocked = root.optBoolean("cwaSlot6Unlocked", false);
        st.aseSlot6Unlocked = root.optBoolean("aseSlot6Unlocked", false);
        st.connectionWinsTotal = root.optInt("connectionWinsTotal", 0);
        st.nonIliadConnectionBattles = root.optInt("nonIliadConnectionBattles", 0);
        st.selectedBackgroundId = root.optString("selectedBackgroundId", "gcell_1");
        st.brightnessStep = root.optInt("brightnessStep", 5);
        st.volumeLevel = root.optInt("volumeLevel", SoundEngine.VOL_LOUD);
        st.clock24Hour = root.optBoolean("clock24Hour", true);
        st.clockOffsetSeconds = root.optLong("clockOffsetSeconds", 0);
        st.sideGodzillaShell = root.optBoolean("sideGodzillaShell", true);
        st.timeMultiplier = root.optInt("timeMultiplier", 1);
        st.uiLayoutMode = root.optInt("uiLayoutMode", 0);
        st.displayScaleMode = root.optInt("displayScaleMode", 0);
        st.notifyTargetMode = root.optInt("notifyTargetMode", 0);
        st.showHelperHud = root.optBoolean("showHelperHud", true);
        st.lastSavedEpochMs = root.optLong("lastSavedEpochMs", System.currentTimeMillis());
        return st;
    }
}
