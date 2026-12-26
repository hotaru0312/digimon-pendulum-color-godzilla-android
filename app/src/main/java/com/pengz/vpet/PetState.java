package com.pengz.vpet;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

public class PetState {

    public static class MonsterInstance {
        public boolean isEgg = true;
        public String eggType = "Godzilla"; // "Godzilla" or "Ghidorah"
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
            return callHungerActive || callStrengthActive || callSleepActive;
        }
    }

    public MonsterInstance active = new MonsterInstance();
    public MonsterInstance backup = null;

    public final Set<String> unlockedSlugs = new HashSet<>();
    public final Set<String> unlockedBackgroundIds = new HashSet<>();
    public boolean ghidorahEggUnlocked = false;
    public boolean omegaObtained = false;
    public int highestQuestCleared = 0; // 0..21 (Stage 1..20 = 1..20, Stage F = 21, Stage Omega = 22)
    public int connectionWinsTotal = 0;
    public int nonIliadConnectionBattles = 0;

    // Device settings
    public String selectedBackgroundId = "gcell_1";
    public int brightnessStep = 5;  // 1..5
    public int volumeLevel = SoundEngine.VOL_LOUD;
    public boolean clock24Hour = true;
    public long clockOffsetSeconds = 0; // difference from real local clock
    public boolean sideGodzillaShell = true; // true = Side Godzilla (Black), false = Side Digimon (White/Blue)
    public int timeMultiplier = 1; // 1 = 100% Authentic Real-Time, optional 60 / 360 in settings
    public int uiLayoutMode = 0;   // 0 = Auto (Watch on Watch Ultra, Handheld on S25 Ultra), 1 = Watch, 2 = Handheld
    public int displayScaleMode = 0; // Phone LCD scale: 0=AutoInt, 1=Fit, 2=1x(96), 3=2x, 4=3x, 5=4x, 6=5x, 7=6x, 8=8x, 9=10x
    public int notifyTargetMode = 0; // 0=Phone Only, 1=Watch Only, 2=Both
    public boolean showHelperHud = true;

    public long lastSavedEpochMs = System.currentTimeMillis();

    public PetState() {
        unlockedBackgroundIds.add("gcell_1");
    }

    public JSONObject toJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("active", active.toJson());
        if (backup != null) {
            root.put("backup", backup.toJson());
        }
        JSONArray uSlugs = new JSONArray();
        for (String s : unlockedSlugs) uSlugs.put(s);
        root.put("unlockedSlugs", uSlugs);

        JSONArray uBgs = new JSONArray();
        for (String b : unlockedBackgroundIds) uBgs.put(b);
        root.put("unlockedBackgroundIds", uBgs);

        root.put("ghidorahEggUnlocked", ghidorahEggUnlocked);
        root.put("omegaObtained", omegaObtained);
        root.put("highestQuestCleared", highestQuestCleared);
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
        st.backup = MonsterInstance.fromJson(root.optJSONObject("backup"));

        JSONArray uSlugs = root.optJSONArray("unlockedSlugs");
        if (uSlugs != null) {
            for (int i = 0; i < uSlugs.length(); i++) st.unlockedSlugs.add(uSlugs.optString(i));
        }
        JSONArray uBgs = root.optJSONArray("unlockedBackgroundIds");
        if (uBgs != null) {
            for (int i = 0; i < uBgs.length(); i++) st.unlockedBackgroundIds.add(uBgs.optString(i));
        }
        st.unlockedBackgroundIds.add("gcell_1");

        st.ghidorahEggUnlocked = root.optBoolean("ghidorahEggUnlocked", false);
        st.omegaObtained = root.optBoolean("omegaObtained", false);
        st.highestQuestCleared = root.optInt("highestQuestCleared", 0);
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
