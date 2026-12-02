package com.moto.resolutionmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper for launching privileged IMS / CarrierConfig / APN operations via
 * {@link ImsTunerInstrumentation} over Shizuku or Root.
 */
public final class ImsTunerHelper {

    private static final String TAG = "ImsTunerHelper";
    private static final String PREFS_NAME = "ims_tuner";

    public static final String KEY_AUTO_BOOT = "ims_auto_boot";

    public static String keyEnabled(int subId)  { return "ims_on_" + subId; }
    public static String keyVolte(int subId)    { return "ims_volte_" + subId; }
    public static String keyVowifi(int subId)   { return "ims_vowifi_" + subId; }
    public static String keyWfcRoam(int subId)  { return "ims_wfc_roam_" + subId; }
    public static String keyVonr(int subId)     { return "ims_vonr_" + subId; }
    public static String keySa(int subId)       { return "ims_sa_" + subId; }
    public static String keyCrossSim(int subId) { return "ims_cross_sim_" + subId; }
    public static String keyVt(int subId)       { return "ims_vt_" + subId; }
    public static String keyUt(int subId)       { return "ims_ut_" + subId; }
    public static String keyLtePlus(int subId)  { return "ims_lte_plus_" + subId; }
    public static String keyImsApn(int subId)   { return "ims_apn_" + subId; }

    public static final class SimStatus {
        public int subId;
        public int slot;
        public String name;
        public String plmn;
        public boolean imsReg;
        public boolean overrideActive;
        public boolean volte;
        public boolean vowifi;
        public boolean wfcRoam;
        public boolean vonr;
        public boolean sa;
        public boolean crossSim;
        public boolean vt;
        public boolean ut;
        public boolean ltePlus;
        public boolean hasImsApn;
        public boolean userAdvCalling;
        public boolean userWfc;

        public String getActiveSummary() {
            List<String> tags = new ArrayList<>();
            if (volte) tags.add("VoLTE");
            if (vowifi) tags.add("VoWiFi");
            if (wfcRoam) tags.add("WFC Роуминг");
            if (vonr) tags.add("VoNR");
            if (sa) tags.add("5G SA");
            if (crossSim) tags.add("Cross-SIM");
            if (vt) tags.add("ViLTE");
            if (ut) tags.add("UT");
            if (ltePlus) tags.add("LTE+");
            if (tags.isEmpty()) return "Нет активных IMS-флагов";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < tags.size(); i++) {
                if (i > 0) sb.append(" • ");
                sb.append(tags.get(i));
            }
            return sb.toString();
        }
    }

    public static final class ApplyOptions {
        public boolean volte = true;
        public boolean vowifi = true;
        public boolean wfcRoam = true;
        public boolean vonr = false;
        public boolean sa = false;
        public boolean crossSim = true;
        public boolean vt = false;
        public boolean ut = true;
        public boolean ltePlus = true;
        public boolean createImsApn = false;
    }

    public static final class ActionResult {
        public final boolean ok;
        public final String payload;
        public final String error;

        ActionResult(boolean ok, String payload, String error) {
            this.ok = ok;
            this.payload = payload;
            this.error = error;
        }
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean hasPrivilege() {
        return ShellHelper.isRootAvailable() || ShellHelper.isShizukuPermissionGranted();
    }

    public static List<SimStatus> querySims(Context ctx) {
        List<SimStatus> outList = new ArrayList<>();
        ActionResult res = runInstrumentation(ctx, "-e action query");
        if (!res.ok || res.payload == null) {
            return outList;
        }
        try {
            JSONObject root = new JSONObject(res.payload);
            JSONArray arr = root.optJSONArray("sims");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    SimStatus s = new SimStatus();
                    s.subId = o.optInt("subId", -1);
                    s.slot = o.optInt("slot", 0);
                    s.name = o.optString("name", "SIM");
                    s.plmn = o.optString("plmn", "");
                    s.imsReg = o.optBoolean("imsReg", false);
                    s.overrideActive = o.optBoolean("overrideActive", false);
                    s.volte = o.optBoolean("volte", false);
                    s.vowifi = o.optBoolean("vowifi", false);
                    s.wfcRoam = o.optBoolean("wfcRoam", false);
                    s.vonr = o.optBoolean("vonr", false);
                    s.sa = o.optBoolean("sa", false);
                    s.crossSim = o.optBoolean("crossSim", false);
                    s.vt = o.optBoolean("vt", false);
                    s.ut = o.optBoolean("ut", false);
                    s.ltePlus = o.optBoolean("ltePlus", false);
                    s.hasImsApn = o.optBoolean("hasImsApn", false);
                    s.userAdvCalling = o.optBoolean("userAdvCalling", false);
                    s.userWfc = o.optBoolean("userWfc", false);
                    outList.add(s);
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to parse SIM query JSON", t);
        }
        return outList;
    }

    public static ActionResult applyForSim(Context ctx, int subId, int slot, ApplyOptions opt) {
        saveOptions(ctx, subId, true, opt);
        String args = "-e action apply"
                + " -e sub " + subId
                + " -e slot " + slot
                + " -e volte " + opt.volte
                + " -e vowifi " + opt.vowifi
                + " -e wfc_roam " + opt.wfcRoam
                + " -e vonr " + opt.vonr
                + " -e sa " + opt.sa
                + " -e cross_sim " + opt.crossSim
                + " -e vt " + opt.vt
                + " -e ut " + opt.ut
                + " -e lte_plus " + opt.ltePlus
                + " -e ims_apn " + opt.createImsApn
                + " -e reset_ims true";
        return runInstrumentation(ctx, args);
    }

    public static ActionResult resetSim(Context ctx, int subId, int slot) {
        prefs(ctx).edit().putBoolean(keyEnabled(subId), false).apply();
        String args = "-e action reset -e sub " + subId + " -e slot " + slot;
        return runInstrumentation(ctx, args);
    }

    public static void saveOptions(Context ctx, int subId, boolean enabled, ApplyOptions opt) {
        prefs(ctx).edit()
                .putBoolean(keyEnabled(subId), enabled)
                .putBoolean(keyVolte(subId), opt.volte)
                .putBoolean(keyVowifi(subId), opt.vowifi)
                .putBoolean(keyWfcRoam(subId), opt.wfcRoam)
                .putBoolean(keyVonr(subId), opt.vonr)
                .putBoolean(keySa(subId), opt.sa)
                .putBoolean(keyCrossSim(subId), opt.crossSim)
                .putBoolean(keyVt(subId), opt.vt)
                .putBoolean(keyUt(subId), opt.ut)
                .putBoolean(keyLtePlus(subId), opt.ltePlus)
                .putBoolean(keyImsApn(subId), opt.createImsApn)
                .apply();
    }

    public static ApplyOptions loadSavedOptionsOrFromStatus(Context ctx, SimStatus sim) {
        SharedPreferences p = prefs(ctx);
        ApplyOptions o = new ApplyOptions();
        if (p.contains(keyVolte(sim.subId))) {
            o.volte = p.getBoolean(keyVolte(sim.subId), sim.volte);
            o.vowifi = p.getBoolean(keyVowifi(sim.subId), true);
            o.wfcRoam = p.getBoolean(keyWfcRoam(sim.subId), true);
            o.vonr = p.getBoolean(keyVonr(sim.subId), sim.vonr);
            o.sa = p.getBoolean(keySa(sim.subId), sim.sa);
            o.crossSim = p.getBoolean(keyCrossSim(sim.subId), true);
            o.vt = p.getBoolean(keyVt(sim.subId), sim.vt);
            o.ut = p.getBoolean(keyUt(sim.subId), sim.ut);
            o.ltePlus = p.getBoolean(keyLtePlus(sim.subId), sim.ltePlus);
            o.createImsApn = p.getBoolean(keyImsApn(sim.subId), !sim.hasImsApn);
        } else {
            o.volte = true;
            o.vowifi = true;
            o.wfcRoam = true;
            o.vonr = sim.vonr;
            o.sa = sim.sa;
            o.crossSim = true;
            o.vt = sim.vt;
            o.ut = true;
            o.ltePlus = true;
            o.createImsApn = !sim.hasImsApn;
        }
        return o;
    }

    public static boolean isAutoBootEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_BOOT, true);
    }

    public static void setAutoBootEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_BOOT, enabled).apply();
    }

    public static int countEnabledSims(Context ctx) {
        int count = 0;
        try {
            for (java.util.Map.Entry<String, ?> e : prefs(ctx).getAll().entrySet()) {
                if (e.getKey() != null && e.getKey().startsWith("ims_on_") && Boolean.TRUE.equals(e.getValue())) {
                    count++;
                }
            }
        } catch (Throwable ignored) {}
        return count;
    }

    public static ActionResult reapplyOnBootSync(Context ctx) {
        if (!isAutoBootEnabled(ctx) || countEnabledSims(ctx) == 0) {
            return new ActionResult(false, null, "auto_boot_disabled");
        }
        if (!hasPrivilege()) {
            return new ActionResult(false, null, "no_privilege");
        }
        return runInstrumentation(ctx, "-e action boot_all");
    }

    public static void reapplyOnBoot(Context ctx) {
        reapplyOnBootSync(ctx);
    }

    private static ActionResult runInstrumentation(Context ctx, String extraArgs) {
        if (!hasPrivilege()) {
            return new ActionResult(false, null, "Требуется Shizuku или Root");
        }
        String target = ctx.getPackageName() + "/.ImsTunerInstrumentation";
        String noRestartFlag = Build.VERSION.SDK_INT >= 34 ? " --no-restart" : "";
        String cmd = "am instrument -w --no-hidden-api-checks" + noRestartFlag + " " + extraArgs + " " + target;
        String out = ShellHelper.runCommandWithOutput(ctx, cmd);
        if (Build.VERSION.SDK_INT >= 34 && out != null && out.contains("setActiveInstrumentation")) {
            cmd = "am instrument -w --no-hidden-api-checks " + extraArgs + " " + target;
            out = ShellHelper.runCommandWithOutput(ctx, cmd);
        }
        if (out == null) out = "";
        String resLine = extractLineValue(out, "INSTRUMENTATION_RESULT: result=");
        if (resLine != null) {
            if (resLine.startsWith("ok:")) {
                return new ActionResult(true, resLine.substring(3), null);
            }
            if (resLine.startsWith("err:")) {
                return new ActionResult(false, null, resLine.substring(4));
            }
            return new ActionResult(true, resLine, null);
        }
        Log.w(TAG, "Unexpected am instrument output: " + out);
        return new ActionResult(false, null, out.trim().isEmpty() ? "Нет ответа от Instrumentation" : out.trim());
    }

    private static String extractLineValue(String text, String prefix) {
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(prefix)) {
                return trimmed.substring(prefix.length());
            }
        }
        return null;
    }

    private ImsTunerHelper() {}
}
