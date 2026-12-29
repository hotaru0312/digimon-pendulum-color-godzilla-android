package com.pengz.vpet;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GameDatabase {

    public static final int COLOR_BLUE = 0;
    public static final int COLOR_YELLOW = 1;
    public static final int COLOR_RED = 2;

    public static class EvoRule {
        public String type; // "auto", "timer", "death_30", "defeat_10_gmons", "mode_change"
        public int minCM = 0;
        public int maxCM = 999;
        public String gCells = null; // "RED" or "BLUE" or null
        public boolean poops8 = false;
        public int minStageBattles = 0;
        public int minLifetimeBattles = 0;
        public boolean needsWinRatio = false;
        public int minCond = -1;
        public int maxCond = -1;
        public int minEffort = -1;
        public int maxEffort = -1;
        public int minTraining = -1;
        public int maxTraining = -1;
        public Boolean slot6 = null;
    }

    public static class GenericJogressRule {
        public String targetSlug;
        public String stage;
        public List<String> attrs = new ArrayList<>();
    }

    public static class NaturalEvoGroup {
        public String targetSlug;
        public List<EvoRule> rules = new ArrayList<>();
    }

    public static class MonsterDef {
        public String id;
        public String slug;
        public String name;
        public String nameZh;
        public String version = "gz"; // "gz" (Godzilla) or "vbuc" (Zero Virus Busters)
        public String egg; // "Godzilla", "Ghidorah", or "VirusBusters"
        public String stage; // "I", "II", "III", "IV", "V", "VI", "VI+", "M"
        public String attribute; // "Free", "Vaccine", "Data", "Virus"
        public int power;
        public int minWeight;
        public String sleepTime; // "HH:MM"
        public int sleepHour;
        public int sleepMinute;
        public int dp;
        public int heartLossMinutes;
        public int conditionHearts;
        public boolean canBattle;
        public boolean canJogress;
        public int libraryNumber;
        public int timeGroup;
        public int opponentGroup;
        public boolean isGMon;
        public List<NaturalEvoGroup> naturalEvos = new ArrayList<>();
    }

    public static class QuestRound {
        public String slug;
        public String name;
        public String attribute;
        public int power;
        public String pattern;
        public int handicap;
    }

    public static class QuestStage {
        public String stageLabel;
        public List<QuestRound> rounds = new ArrayList<>();
        public String unlock;
    }

    public static class BackgroundDef {
        public String id;
        public String name;
        public String nameZh;
        public String day;
        public String dusk;
        public String night;
        public String erodedDay;
        public String erodedDusk;
        public String erodedNight;
        public boolean defaultUnlocked;
    }

    public final List<String> order = new ArrayList<>();
    public final List<String> vbucOrder = new ArrayList<>();
    public final List<String> nspcOrder = new ArrayList<>();
    public final List<String> dsacOrder = new ArrayList<>();
    public final List<String> nsocOrder = new ArrayList<>();
    public final List<String> wgucOrder = new ArrayList<>();
    public final List<String> memcOrder = new ArrayList<>();
    public final List<String> swacOrder = new ArrayList<>();
    public final List<String> tbrcOrder = new ArrayList<>();
    public final List<String> cwacOrder = new ArrayList<>();
    public final List<String> asecOrder = new ArrayList<>();
    public final List<String> dmc1Order = new ArrayList<>();
    public final List<String> dmc2Order = new ArrayList<>();
    public final List<String> dmc3Order = new ArrayList<>();
    public final List<String> dmc4Order = new ArrayList<>();
    public final List<String> dmc5Order = new ArrayList<>();
    public final List<String> dmgzOrder = new ArrayList<>();
    public final List<String> dmxwOrder = new ArrayList<>();
    public final List<String> dmhOrder = new ArrayList<>();
    public final Map<String, MonsterDef> monsters = new LinkedHashMap<>();
    public final Map<Integer, MonsterDef> byLibraryNumber = new HashMap<>();
    public final Map<String, Map<String, String>> jogressMatrix = new HashMap<>();
    public final Map<String, List<GenericJogressRule>> genericJogress = new HashMap<>();
    public final List<QuestStage> quests = new ArrayList<>();
    public final List<QuestStage> vbucQuests = new ArrayList<>();
    public final List<QuestStage> nspcQuests = new ArrayList<>();
    public final List<QuestStage> dsacQuests = new ArrayList<>();
    public final List<QuestStage> nsocQuests = new ArrayList<>();
    public final List<QuestStage> wgucQuests = new ArrayList<>();
    public final List<QuestStage> memcQuests = new ArrayList<>();
    public final List<QuestStage> swacQuests = new ArrayList<>();
    public final List<QuestStage> tbrcQuests = new ArrayList<>();
    public final List<QuestStage> cwacQuests = new ArrayList<>();
    public final List<QuestStage> asecQuests = new ArrayList<>();
    public final List<QuestStage> dmc1Quests = new ArrayList<>();
    public final List<QuestStage> dmc2Quests = new ArrayList<>();
    public final List<QuestStage> dmc3Quests = new ArrayList<>();
    public final List<QuestStage> dmc4Quests = new ArrayList<>();
    public final List<QuestStage> dmc5Quests = new ArrayList<>();
    public final List<QuestStage> dmgzQuests = new ArrayList<>();
    public final List<QuestStage> dmxwQuests = new ArrayList<>();
    public final List<QuestStage> dmhQuests = new ArrayList<>();
    public final List<List<String>> encounterTimes = new ArrayList<>();
    public final List<List<String>> encounterOpponents = new ArrayList<>();
    public final List<BackgroundDef> backgrounds = new ArrayList<>();

    public void load(Context ctx) {
        try {
            InputStream is = ctx.getAssets().open("pengz_db.json");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            is.close();
            JSONObject root = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));

            JSONArray ordArr = root.getJSONArray("order");
            for (int i = 0; i < ordArr.length(); i++) {
                order.add(ordArr.getString(i));
            }

            JSONObject monObj = root.getJSONObject("monsters");
            for (String slug : order) {
                JSONObject m = monObj.getJSONObject(slug);
                MonsterDef def = new MonsterDef();
                def.id = m.getString("id");
                def.slug = slug;
                def.name = m.getString("name");
                def.nameZh = m.optString("nameZh", def.name);
                def.egg = m.optString("egg", "Godzilla");
                def.version = m.optString("version", slug.startsWith("vb_") ? "vbuc" : "gz");
                def.stage = m.getString("stage");
                def.attribute = m.getString("attribute");
                def.power = m.getInt("power");
                def.minWeight = m.getInt("minWeight");
                def.sleepTime = m.optString("sleepTime", "21:00");
                String[] sp = def.sleepTime.split(":");
                def.sleepHour = sp.length > 0 ? Integer.parseInt(sp[0]) : 21;
                def.sleepMinute = sp.length > 1 ? Integer.parseInt(sp[1]) : 0;
                def.dp = m.getInt("dp");
                def.heartLossMinutes = Math.max(1, m.getInt("heartLossMinutes"));
                def.conditionHearts = m.optInt("conditionHearts", 0);
                def.canBattle = m.getBoolean("canBattle");
                def.canJogress = m.getBoolean("canJogress");
                def.libraryNumber = m.getInt("libraryNumber");
                def.timeGroup = m.getInt("timeGroup");
                def.opponentGroup = m.getInt("opponentGroup");
                def.isGMon = m.getBoolean("isGMon");

                JSONArray neArr = m.optJSONArray("naturalEvos");
                if (neArr != null) {
                    for (int i = 0; i < neArr.length(); i++) {
                        JSONObject gObj = neArr.getJSONObject(i);
                        NaturalEvoGroup grp = new NaturalEvoGroup();
                        grp.targetSlug = gObj.getString("target");
                        JSONArray rArr = gObj.getJSONArray("rules");
                        for (int j = 0; j < rArr.length(); j++) {
                            JSONObject rObj = rArr.getJSONObject(j);
                            EvoRule r = new EvoRule();
                            r.type = rObj.getString("type");
                            r.minCM = rObj.optInt("minCM", 0);
                            r.maxCM = rObj.optInt("maxCM", 999);
                            if (rObj.has("gCells")) r.gCells = rObj.getString("gCells");
                            r.poops8 = rObj.optBoolean("poops8", false);
                            r.minStageBattles = rObj.optInt("minStageBattles", 0);
                            r.minLifetimeBattles = rObj.optInt("minLifetimeBattles", 0);
                            r.needsWinRatio = rObj.optBoolean("needsWinRatio", false);
                            r.minCond = rObj.optInt("minCond", -1);
                            r.maxCond = rObj.optInt("maxCond", -1);
                            r.minEffort = rObj.optInt("minEffort", -1);
                            r.maxEffort = rObj.optInt("maxEffort", -1);
                            r.minTraining = rObj.optInt("minTraining", -1);
                            r.maxTraining = rObj.optInt("maxTraining", -1);
                            if (rObj.has("slot6")) r.slot6 = rObj.getBoolean("slot6");
                            grp.rules.add(r);
                        }
                        def.naturalEvos.add(grp);
                    }
                }
                monsters.put(slug, def);
                if (def.libraryNumber > 0 && "gz".equals(def.version)) {
                    byLibraryNumber.put(def.libraryNumber, def);
                }
            }

            JSONArray vbOrdArr = root.optJSONArray("vbucOrder");
            if (vbOrdArr != null) {
                for (int i = 0; i < vbOrdArr.length(); i++) {
                    vbucOrder.add(vbOrdArr.getString(i));
                }
            }
            JSONArray nspOrdArr = root.optJSONArray("nspcOrder");
            if (nspOrdArr != null) {
                for (int i = 0; i < nspOrdArr.length(); i++) {
                    nspcOrder.add(nspOrdArr.getString(i));
                }
            }
            JSONArray dsaOrdArr = root.optJSONArray("dsacOrder");
            if (dsaOrdArr != null) {
                for (int i = 0; i < dsaOrdArr.length(); i++) dsacOrder.add(dsaOrdArr.getString(i));
            }
            JSONArray nsoOrdArr = root.optJSONArray("nsocOrder");
            if (nsoOrdArr != null) {
                for (int i = 0; i < nsoOrdArr.length(); i++) nsocOrder.add(nsoOrdArr.getString(i));
            }
            JSONArray wguOrdArr = root.optJSONArray("wgucOrder");
            if (wguOrdArr != null) {
                for (int i = 0; i < wguOrdArr.length(); i++) wgucOrder.add(wguOrdArr.getString(i));
            }
            JSONArray memOrdArr = root.optJSONArray("memcOrder");
            if (memOrdArr != null) {
                for (int i = 0; i < memOrdArr.length(); i++) memcOrder.add(memOrdArr.getString(i));
            }
            JSONArray swaOrdArr = root.optJSONArray("swacOrder");
            if (swaOrdArr != null) {
                for (int i = 0; i < swaOrdArr.length(); i++) swacOrder.add(swaOrdArr.getString(i));
            }
            JSONArray tbrOrdArr = root.optJSONArray("tbrcOrder");
            if (tbrOrdArr != null) {
                for (int i = 0; i < tbrOrdArr.length(); i++) tbrcOrder.add(tbrOrdArr.getString(i));
            }
            JSONArray cwaOrdArr = root.optJSONArray("cwacOrder");
            if (cwaOrdArr != null) {
                for (int i = 0; i < cwaOrdArr.length(); i++) cwacOrder.add(cwaOrdArr.getString(i));
            }
            JSONArray aseOrdArr = root.optJSONArray("asecOrder");
            if (aseOrdArr != null) {
                for (int i = 0; i < aseOrdArr.length(); i++) asecOrder.add(aseOrdArr.getString(i));
            }
            JSONArray dmc1OrdArr = root.optJSONArray("dmc1Order");
            if (dmc1OrdArr != null) {
                for (int i = 0; i < dmc1OrdArr.length(); i++) dmc1Order.add(dmc1OrdArr.getString(i));
            }
            for (String[] pair : new String[][]{
                {"dmc2Order", "2"}, {"dmc3Order", "3"}, {"dmc4Order", "4"},
                {"dmc5Order", "5"}, {"dmgzOrder", "g"}, {"dmxwOrder", "x"}
            }) {
                JSONArray arr = root.optJSONArray(pair[0]);
                if (arr != null) {
                    List<String> target = "2".equals(pair[1]) ? dmc2Order
                        : "3".equals(pair[1]) ? dmc3Order
                        : "4".equals(pair[1]) ? dmc4Order
                        : "5".equals(pair[1]) ? dmc5Order
                        : "g".equals(pair[1]) ? dmgzOrder : dmxwOrder;
                    for (int i = 0; i < arr.length(); i++) target.add(arr.getString(i));
                }
            }
            JSONArray dmhOrdArr = root.optJSONArray("dmhOrder");
            if (dmhOrdArr != null) {
                for (int i = 0; i < dmhOrdArr.length(); i++) dmhOrder.add(dmhOrdArr.getString(i));
            }

            JSONObject jmObj = root.getJSONObject("jogressMatrix");
            JSONArray jmKeys = jmObj.names();
            if (jmKeys != null) {
                for (int i = 0; i < jmKeys.length(); i++) {
                    String src = jmKeys.getString(i);
                    JSONObject pObj = jmObj.getJSONObject(src);
                    Map<String, String> pMap = new HashMap<>();
                    JSONArray pKeys = pObj.names();
                    if (pKeys != null) {
                        for (int j = 0; j < pKeys.length(); j++) {
                            String pk = pKeys.getString(j);
                            pMap.put(pk, pObj.getString(pk));
                        }
                    }
                    jogressMatrix.put(src, pMap);
                }
            }

            JSONObject gjObj = root.optJSONObject("genericJogress");
            if (gjObj != null) {
                JSONArray gjKeys = gjObj.names();
                if (gjKeys != null) {
                    for (int i = 0; i < gjKeys.length(); i++) {
                        String src = gjKeys.getString(i);
                        JSONArray rulesArr = gjObj.getJSONArray(src);
                        List<GenericJogressRule> list = new ArrayList<>();
                        for (int j = 0; j < rulesArr.length(); j++) {
                            JSONObject ro = rulesArr.getJSONObject(j);
                            GenericJogressRule gr = new GenericJogressRule();
                            gr.targetSlug = ro.getString("target");
                            gr.stage = ro.getString("stage");
                            JSONArray aArr = ro.optJSONArray("attrs");
                            if (aArr != null) {
                                for (int k = 0; k < aArr.length(); k++) gr.attrs.add(aArr.getString(k));
                            }
                            list.add(gr);
                        }
                        genericJogress.put(src, list);
                    }
                }
            }

            parseQuestArray(root.getJSONArray("quests"), quests);
            JSONArray vqArr = root.optJSONArray("vbucQuests");
            if (vqArr != null) parseQuestArray(vqArr, vbucQuests);
            JSONArray nqArr = root.optJSONArray("nspcQuests");
            if (nqArr != null) parseQuestArray(nqArr, nspcQuests);
            JSONArray dqArr = root.optJSONArray("dsacQuests");
            if (dqArr != null) parseQuestArray(dqArr, dsacQuests);
            JSONArray nsoqArr = root.optJSONArray("nsocQuests");
            if (nsoqArr != null) parseQuestArray(nsoqArr, nsocQuests);
            JSONArray wguqArr = root.optJSONArray("wgucQuests");
            if (wguqArr != null) parseQuestArray(wguqArr, wgucQuests);
            JSONArray memqArr = root.optJSONArray("memcQuests");
            if (memqArr != null) parseQuestArray(memqArr, memcQuests);
            JSONArray swaqArr = root.optJSONArray("swacQuests");
            if (swaqArr != null) parseQuestArray(swaqArr, swacQuests);
            JSONArray tbrqArr = root.optJSONArray("tbrcQuests");
            if (tbrqArr != null) parseQuestArray(tbrqArr, tbrcQuests);
            JSONArray cwaqArr = root.optJSONArray("cwacQuests");
            if (cwaqArr != null) parseQuestArray(cwaqArr, cwacQuests);
            JSONArray aseqArr = root.optJSONArray("asecQuests");
            if (aseqArr != null) parseQuestArray(aseqArr, asecQuests);
            JSONArray dmc1qArr = root.optJSONArray("dmc1Quests");
            if (dmc1qArr != null) parseQuestArray(dmc1qArr, dmc1Quests);
            JSONArray dmc2qArr = root.optJSONArray("dmc2Quests");
            if (dmc2qArr != null) parseQuestArray(dmc2qArr, dmc2Quests);
            JSONArray dmc3qArr = root.optJSONArray("dmc3Quests");
            if (dmc3qArr != null) parseQuestArray(dmc3qArr, dmc3Quests);
            JSONArray dmc4qArr = root.optJSONArray("dmc4Quests");
            if (dmc4qArr != null) parseQuestArray(dmc4qArr, dmc4Quests);
            JSONArray dmc5qArr = root.optJSONArray("dmc5Quests");
            if (dmc5qArr != null) parseQuestArray(dmc5qArr, dmc5Quests);
            JSONArray dmgzqArr = root.optJSONArray("dmgzQuests");
            if (dmgzqArr != null) parseQuestArray(dmgzqArr, dmgzQuests);
            JSONArray dmxwqArr = root.optJSONArray("dmxwQuests");
            if (dmxwqArr != null) parseQuestArray(dmxwqArr, dmxwQuests);
            JSONArray dmhqArr = root.optJSONArray("dmhQuests");
            if (dmhqArr != null) parseQuestArray(dmhqArr, dmhQuests);

            JSONArray etArr = root.getJSONArray("encounterTimes");
            for (int i = 0; i < etArr.length(); i++) {
                JSONArray row = etArr.getJSONArray(i);
                List<String> list = new ArrayList<>();
                for (int j = 0; j < row.length(); j++) list.add(row.getString(j));
                encounterTimes.add(list);
            }

            JSONArray eoArr = root.getJSONArray("encounterOpponents");
            for (int i = 0; i < eoArr.length(); i++) {
                JSONArray row = eoArr.getJSONArray(i);
                List<String> list = new ArrayList<>();
                for (int j = 0; j < row.length(); j++) list.add(row.getString(j));
                encounterOpponents.add(list);
            }

            JSONArray bgArr = root.getJSONArray("backgrounds");
            for (int i = 0; i < bgArr.length(); i++) {
                JSONObject bo = bgArr.getJSONObject(i);
                BackgroundDef b = new BackgroundDef();
                b.id = bo.getString("id");
                b.name = bo.getString("name");
                b.nameZh = bo.optString("nameZh", b.name);
                b.day = bo.getString("day");
                b.dusk = bo.optString("dusk", b.day);
                b.night = bo.optString("night", b.day);
                b.erodedDay = bo.optString("erodedDay", null);
                b.erodedDusk = bo.optString("erodedDusk", null);
                b.erodedNight = bo.optString("erodedNight", null);
                b.defaultUnlocked = bo.optBoolean("defaultUnlocked", false);
                backgrounds.add(b);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed loading pengz_db.json", e);
        }
    }

    private void parseQuestArray(JSONArray qArr, List<QuestStage> target) throws Exception {
        for (int i = 0; i < qArr.length(); i++) {
            JSONObject qo = qArr.getJSONObject(i);
            QuestStage qs = new QuestStage();
            qs.stageLabel = qo.getString("stage");
            qs.unlock = qo.optString("unlock", "");
            JSONArray rArr = qo.getJSONArray("rounds");
            for (int j = 0; j < rArr.length(); j++) {
                JSONObject ro = rArr.getJSONObject(j);
                QuestRound qr = new QuestRound();
                qr.slug = ro.getString("slug");
                qr.name = ro.getString("name");
                qr.attribute = ro.getString("attribute");
                qr.power = ro.getInt("power");
                qr.pattern = ro.optString("pattern", "11111");
                qr.handicap = ro.optInt("handicap", 0);
                qs.rounds.add(qr);
            }
            target.add(qs);
        }
    }

    public boolean isZeroVbSlug(String slug) {
        if (slug == null) return false;
        MonsterDef d = monsters.get(slug);
        if (d != null) return !"gz".equals(d.version);
        return slug.startsWith("vb_") || slug.startsWith("nsp_") || slug.startsWith("dsa_")
            || slug.startsWith("nso_") || slug.startsWith("wgu_") || slug.startsWith("mem_")
            || slug.startsWith("swa_") || slug.startsWith("tbr_")
            || slug.startsWith("cwa_") || slug.startsWith("ase_");
    }

    public List<QuestStage> getQuestsForVersion(String version) {
        if ("vbuc".equals(version) && !vbucQuests.isEmpty()) return vbucQuests;
        if ("nspc".equals(version) && !nspcQuests.isEmpty()) return nspcQuests;
        if ("dsac".equals(version) && !dsacQuests.isEmpty()) return dsacQuests;
        if ("nsoc".equals(version) && !nsocQuests.isEmpty()) return nsocQuests;
        if ("wguc".equals(version) && !wgucQuests.isEmpty()) return wgucQuests;
        if ("memc".equals(version) && !memcQuests.isEmpty()) return memcQuests;
        if ("swac".equals(version) && !swacQuests.isEmpty()) return swacQuests;
        if ("tbrc".equals(version) && !tbrcQuests.isEmpty()) return tbrcQuests;
        if ("cwac".equals(version) && !cwacQuests.isEmpty()) return cwacQuests;
        if ("asec".equals(version) && !asecQuests.isEmpty()) return asecQuests;
        if ("dmc1".equals(version) && !dmc1Quests.isEmpty()) return dmc1Quests;
        if ("dmc2".equals(version) && !dmc2Quests.isEmpty()) return dmc2Quests;
        if ("dmc3".equals(version) && !dmc3Quests.isEmpty()) return dmc3Quests;
        if ("dmc4".equals(version) && !dmc4Quests.isEmpty()) return dmc4Quests;
        if ("dmc5".equals(version) && !dmc5Quests.isEmpty()) return dmc5Quests;
        if ("dmgz".equals(version) && !dmgzQuests.isEmpty()) return dmgzQuests;
        if ("dmxw".equals(version) && !dmxwQuests.isEmpty()) return dmxwQuests;
        if ("dmh".equals(version) && !dmhQuests.isEmpty()) return dmhQuests;
        return quests;
    }

    public List<String> getOrderForVersion(String version) {
        if ("vbuc".equals(version) && !vbucOrder.isEmpty()) return vbucOrder;
        if ("nspc".equals(version) && !nspcOrder.isEmpty()) return nspcOrder;
        if ("dsac".equals(version) && !dsacOrder.isEmpty()) return dsacOrder;
        if ("nsoc".equals(version) && !nsocOrder.isEmpty()) return nsocOrder;
        if ("wguc".equals(version) && !wgucOrder.isEmpty()) return wgucOrder;
        if ("memc".equals(version) && !memcOrder.isEmpty()) return memcOrder;
        if ("swac".equals(version) && !swacOrder.isEmpty()) return swacOrder;
        if ("tbrc".equals(version) && !tbrcOrder.isEmpty()) return tbrcOrder;
        if ("cwac".equals(version) && !cwacOrder.isEmpty()) return cwacOrder;
        if ("asec".equals(version) && !asecOrder.isEmpty()) return asecOrder;
        if ("dmc1".equals(version) && !dmc1Order.isEmpty()) return dmc1Order;
        if ("dmc2".equals(version) && !dmc2Order.isEmpty()) return dmc2Order;
        if ("dmc3".equals(version) && !dmc3Order.isEmpty()) return dmc3Order;
        if ("dmc4".equals(version) && !dmc4Order.isEmpty()) return dmc4Order;
        if ("dmc5".equals(version) && !dmc5Order.isEmpty()) return dmc5Order;
        if ("dmgz".equals(version) && !dmgzOrder.isEmpty()) return dmgzOrder;
        if ("dmxw".equals(version) && !dmxwOrder.isEmpty()) return dmxwOrder;
        if ("dmh".equals(version) && !dmhOrder.isEmpty()) return dmhOrder;
        List<String> gzList = new ArrayList<>();
        for (int num = 1; num <= 57; num++) {
            MonsterDef d = byLibraryNumber.get(num);
            if (d != null) gzList.add(d.slug);
        }
        return gzList;
    }

    public String getJogressResult(String activeSlug, String partnerSlug) {
        Map<String, String> map = jogressMatrix.get(activeSlug);
        if (map != null) {
            String direct = map.get(partnerSlug);
            if (direct != null) return direct;
        }
        // Generic Stage + Attribute Jogress (supports cross-version Godzilla <-> Zero VB via shared Cold/Backup slot!)
        List<GenericJogressRule> gRules = genericJogress.get(activeSlug);
        MonsterDef partner = monsters.get(partnerSlug);
        if (gRules != null && partner != null) {
            for (GenericJogressRule gr : gRules) {
                if (gr.stage.equals(partner.stage) && gr.attrs.contains(partner.attribute)) {
                    return gr.targetSlug;
                }
            }
        }
        return null;
    }

    // --- Official Bandai Digimon Pendulum COLOR Godzilla Edition Formulas ---

    public static int getPointsPerGCell(String stage) {
        if ("I".equals(stage) || "II".equals(stage)) return 2;
        if ("III".equals(stage)) return 4;
        if ("IV".equals(stage)) return 8;
        return 16; // V, VI, VI+
    }

    public static int getMaxGCellPoints(String stage) {
        return getPointsPerGCell(stage) * 14;
    }

    public static int getVisibleGCells(String stage, int gCellPoints) {
        if (gCellPoints <= 0) return 0;
        int per = getPointsPerGCell(stage);
        return Math.min(14, (gCellPoints + per - 1) / per);
    }

    public static boolean isRedGCells(int visibleGCells) {
        return visibleGCells >= 8;
    }

    public static int getEvolutionTimerSeconds(String stage) {
        if ("EGG".equals(stage)) return 8;
        if ("I".equals(stage)) return 10 * 60;          // 10 mins
        if ("II".equals(stage)) return 12 * 3600;       // 12 hours
        if ("III".equals(stage)) return 24 * 3600;      // 24 hours
        if ("IV".equals(stage)) return 32 * 3600;       // 32 hours
        if ("V".equals(stage)) return 40 * 3600;        // 40 hours
        if ("VI".equals(stage)) return 48 * 3600;       // 48 hours
        return -1;                                      // VI+
    }

    public static int getPoopIntervalSeconds(String stage, boolean fastElder) {
        int base;
        if ("I".equals(stage)) base = 3 * 60;           // 3 mins
        else if ("II".equals(stage)) base = 60 * 60;    // 60 mins
        else if ("III".equals(stage) || "IV".equals(stage) || "V".equals(stage)) base = 90 * 60; // 90 mins
        else base = 120 * 60;                           // 120 mins (VI, VI+)
        return fastElder ? Math.max(60, base / 2) : base;
    }

    public static int getPowerBonus(String stage, boolean fullStrength, boolean traitedEgg, boolean redGCells) {
        int sBonus = 0, tBonus = 0, gBonus = 0;
        if ("III".equals(stage)) {
            sBonus = 5; tBonus = 5; gBonus = 5;
        } else if ("IV".equals(stage)) {
            sBonus = 8; tBonus = 8; gBonus = 8;
        } else if ("V".equals(stage)) {
            sBonus = 15; tBonus = 15; gBonus = 15;
        } else if ("VI".equals(stage) || "VI+".equals(stage) || "M".equals(stage)) {
            sBonus = 20; tBonus = 15; gBonus = 20;
        }
        int total = 0;
        if (fullStrength) total += sBonus;
        if (traitedEgg) total += tBonus;
        if (redGCells) total += gBonus;
        return total;
    }

    private static int attrRow(String attribute) {
        if ("Data".equals(attribute)) return 1;
        if ("Virus".equals(attribute)) return 2;
        return 0; // Free or Vaccine
    }

    private static int gCellBracket(int visibleGCells) {
        if (visibleGCells <= 3) return 0;
        if (visibleGCells <= 7) return 1;
        if (visibleGCells <= 10) return 2;
        return 3; // 11-14
    }

    // Target color shown on READY! screen:
    // Attribute | 0-3     | 4-7      | 8-10     | 11-14
    // Fr/Va     | Blue    | Yellow   | Blue     | Red
    // Da        | Blue    | Red      | Yellow   | Blue
    // Vi        | Yellow  | Blue     | Red      | Yellow
    private static final int[][] TARGET_COLORS = {
        {COLOR_BLUE, COLOR_YELLOW, COLOR_BLUE, COLOR_RED},
        {COLOR_BLUE, COLOR_RED, COLOR_YELLOW, COLOR_BLUE},
        {COLOR_YELLOW, COLOR_BLUE, COLOR_RED, COLOR_YELLOW}
    };

    public static int getTargetShakeColor(String attribute, int visibleGCells) {
        return TARGET_COLORS[attrRow(attribute)][gCellBracket(visibleGCells)];
    }

    public static int getShakeCurrentColor(int shakes) {
        if (shakes <= 2) return -1; // Dark/Neutral
        if (shakes <= 6) return COLOR_BLUE;
        if (shakes <= 10) return COLOR_YELLOW;
        return COLOR_RED;
    }

    // Verbatim 12x6 Super Hit matrix from Humulos PenGZ Manual:
    // Columns: [3-4, 5-6, 7-8, 9-10, 11-12, 13+]
    private static final int[][][] SUPER_HIT_TABLE = {
        // gCellBracket 0 (0-3)
        {
            {4, 5, 2, 3, 1, 0}, // Fr/Va
            {4, 5, 2, 3, 1, 0}, // Da
            {2, 3, 4, 5, 1, 0}  // Vi
        },
        // gCellBracket 1 (4-7)
        {
            {0, 1, 5, 4, 2, 3}, // Fr/Va
            {3, 2, 0, 1, 5, 4}, // Da
            {4, 5, 0, 1, 3, 2}  // Vi
        },
        // gCellBracket 2 (8-10)
        {
            {4, 5, 1, 0, 3, 2}, // Fr/Va
            {0, 1, 4, 5, 3, 2}, // Da
            {1, 0, 2, 3, 5, 4}  // Vi
        },
        // gCellBracket 3 (11-14)
        {
            {2, 3, 0, 1, 5, 4}, // Fr/Va
            {4, 5, 2, 0, 2, 3}, // Da
            {0, 1, 5, 4, 3, 2}  // Vi
        }
    };

    public static int getSuperHits(String attribute, int visibleGCells, int shakes) {
        if (shakes < 3) return 0;
        int col;
        if (shakes <= 4) col = 0;
        else if (shakes <= 6) col = 1;
        else if (shakes <= 8) col = 2;
        else if (shakes <= 10) col = 3;
        else if (shakes <= 12) col = 4;
        else col = 5;
        return SUPER_HIT_TABLE[gCellBracket(visibleGCells)][attrRow(attribute)][col];
    }

    public static int getMegahitIdealShakes(String attribute, int visibleGCells) {
        int[] row = SUPER_HIT_TABLE[gCellBracket(visibleGCells)][attrRow(attribute)];
        for (int c = 0; c < row.length; c++) {
            if (row[c] == 5) {
                return 3 + c * 2; // e.g. col 1 -> 5 shakes
            }
        }
        return 5;
    }

    public static int getAttributeAdvantage(String myAttr, String oppAttr, boolean dmcMode) {
        int bonus = dmcMode ? 5 : 10;
        if ("Vaccine".equals(myAttr)) {
            if ("Virus".equals(oppAttr)) return bonus;
            if ("Data".equals(oppAttr)) return -bonus;
        } else if ("Virus".equals(myAttr)) {
            if ("Data".equals(oppAttr)) return bonus;
            if ("Vaccine".equals(oppAttr)) return -bonus;
        } else if ("Data".equals(myAttr)) {
            if ("Vaccine".equals(oppAttr)) return bonus;
            if ("Virus".equals(oppAttr)) return -bonus;
        }
        return 0;
    }

    public static int calculateHitrate(int playerPower, int opponentPower, int handicap, int attrAdvantage) {
        int sum = playerPower + opponentPower;
        int base = (sum > 0) ? (playerPower * 100) / sum : 50;
        int afterHandicap = base - handicap;
        if (afterHandicap <= 0) {
            if (attrAdvantage > 0) {
                return handicap > 0 ? 5 : attrAdvantage;
            }
            return 0;
        }
        int total = afterHandicap + attrAdvantage;
        if (total < 0) return 0;
        return Math.min(99, total);
    }

    public static int getPenGzBattleWinGCellDelta(String stage) {
        if ("III".equals(stage)) return 4;
        if ("IV".equals(stage)) return 6;
        if ("V".equals(stage)) return 8;
        if ("VI".equals(stage)) return 10;
        return 0;
    }

    public static int getPenGzBattleLoseGCellDelta(String stage) {
        if ("III".equals(stage)) return -3;
        if ("IV".equals(stage)) return -4;
        if ("V".equals(stage)) return -6;
        if ("VI".equals(stage)) return -8;
        return 0;
    }

    public static int getEncounterWinGCellDelta(String stage) {
        if ("III".equals(stage)) return 6;
        if ("IV".equals(stage)) return 12;
        if ("V".equals(stage)) return 24;
        if ("VI".equals(stage)) return 32;
        return 12;
    }

    public static int getEncounterLoseGCellDelta(String stage) {
        if ("III".equals(stage)) return -4;
        if ("IV".equals(stage)) return -8;
        if ("V".equals(stage)) return -16;
        if ("VI".equals(stage)) return -24;
        return -6;
    }

    public static int getCareMistakeGCellDelta(String stage) {
        if ("I".equals(stage) || "II".equals(stage) || "III".equals(stage)) return -1;
        if ("IV".equals(stage)) return -2;
        return -4;
    }
}
