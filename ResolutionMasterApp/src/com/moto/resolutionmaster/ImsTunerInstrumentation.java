package com.moto.resolutionmaster;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.os.Process;
import android.telephony.CarrierConfigManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Privileged telephony worker invoked via `am instrument -w --no-restart`.
 * Runs under app UID (bypassing shell restrictions) while adopting shell permissions
 * via UiAutomation to read/override CarrierConfig, ImsMmTelManager, ProvisioningManager,
 * and TelephonyProvider IMS APNs without requiring Root.
 */
public class ImsTunerInstrumentation extends Instrumentation {

    private static final String TAG = "ImsTuner";
    static final String CONFIG_VERSION_KEY = "moto_ims_tuner_version";
    static final int CONFIG_VERSION = 1;

    private static final Uri CARRIERS_URI = Uri.parse("content://telephony/carriers");
    private static final int IMS_LTE_WIFI_NETMASK = 659456;    // LTE | IWLAN | LTE_CA | NR
    private static final int IMS_LTE_WIFI_BEARERMASK = 663552;

    @Override
    public void onCreate(final Bundle args) {
        super.onCreate(args);
        final String action = arg(args, "action", "query");

        new Thread(new Runnable() {
            @Override
            public void run() {
                Bundle out = new Bundle();
                try {
                    DisplayManagerHelper.bypassHiddenApi(getContext());
                    if ("query".equals(action)) {
                        out.putString("result", "ok:" + runQuery());
                    } else if ("apply".equals(action)) {
                        out.putString("result", "ok:" + runApply(args));
                    } else if ("reset".equals(action)) {
                        out.putString("result", "ok:" + runReset(args));
                    } else if ("boot_all".equals(action)) {
                        out.putString("result", "ok:" + runBootAll());
                    } else {
                        out.putString("result", "err:Unknown action " + action);
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "ImsTunerInstrumentation failed", t);
                    String m = t.getMessage();
                    out.putString("result", "err:" + t.getClass().getSimpleName()
                            + (m != null && !m.isEmpty() ? (": " + m) : ""));
                }
                finish(Activity.RESULT_OK, out);
            }
        }).start();
    }

    private String runQuery() throws Exception {
        Context ctx = getContext();
        UiAutomation ua = adoptShellIdentity(
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS",
                Manifest.permission.MODIFY_PHONE_STATE,
                Manifest.permission.WRITE_APN_SETTINGS);
        try {
            grantPhonePermission(ctx);
            JSONObject root = new JSONObject();
            JSONArray simsArr = new JSONArray();

            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            List<SubscriptionInfo> list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (list != null) {
                for (SubscriptionInfo si : list) {
                    int subId = si.getSubscriptionId();
                    int slot = resolveSlot(ctx, subId, si.getSimSlotIndex());
                    String plmn = resolvePlmn(ctx, si, subId);
                    CharSequence disp = si.getDisplayName();
                    if (disp == null || disp.length() == 0) disp = si.getCarrierName();
                    String name = disp != null && disp.length() > 0 ? disp.toString() : ("SIM " + (slot + 1));

                    PersistableBundle eff = readEffectiveConfig(ctx, ccm, subId);
                    boolean volte = eff != null && eff.getBoolean("carrier_volte_available_bool", false);
                    boolean vowifi = eff != null && eff.getBoolean("carrier_wfc_ims_available_bool", false);
                    boolean wfcRoam = eff != null && eff.getBoolean("carrier_wfc_ims_roaming_available_bool", false);
                    boolean vonr = eff != null && eff.getBoolean("vonr_enabled_bool", false);
                    boolean sa = eff != null && hasNrSa(eff.getIntArray("carrier_nr_availabilities_int_array"));
                    boolean crossSim = eff != null && eff.getBoolean("carrier_cross_sim_ims_available_bool", false);
                    boolean vt = eff != null && eff.getBoolean("carrier_vt_available_bool", false);
                    boolean ut = eff != null && eff.getBoolean("carrier_supports_ss_over_ut_bool", false);
                    boolean ltePlus = eff != null && !eff.getBoolean("hide_lte_plus_data_icon_bool", true);
                    boolean overrideActive = eff != null && eff.getInt(CONFIG_VERSION_KEY, 0) >= CONFIG_VERSION;

                    boolean imsReg = isImsRegistered(subId);
                    boolean hasImsApn = hasImsApn(ctx.getContentResolver(), plmn);

                    JSONObject item = new JSONObject();
                    item.put("subId", subId);
                    item.put("slot", slot);
                    item.put("name", name);
                    item.put("plmn", plmn);
                    item.put("imsReg", imsReg);
                    item.put("overrideActive", overrideActive);
                    item.put("volte", volte);
                    item.put("vowifi", vowifi);
                    item.put("wfcRoam", wfcRoam);
                    item.put("vonr", vonr);
                    item.put("sa", sa);
                    item.put("crossSim", crossSim);
                    item.put("vt", vt);
                    item.put("ut", ut);
                    item.put("ltePlus", ltePlus);
                    item.put("hasImsApn", hasImsApn);
                    item.put("userAdvCalling", isAdvancedCallingEnabled(subId));
                    item.put("userWfc", isVoWiFiEnabled(subId));
                    simsArr.put(item);
                }
            }
            root.put("sims", simsArr);
            return root.toString();
        } finally {
            dropShellIdentity(ua);
        }
    }

    private String runApply(Bundle args) throws Exception {
        int subId = parseInt(arg(args, "sub", "-1"), -1);
        int slot = parseInt(arg(args, "slot", "-1"), -1);
        if (subId <= 0) {
            throw new IllegalArgumentException("Invalid subId=" + subId);
        }

        boolean volte = "true".equals(arg(args, "volte", "true"));
        boolean vowifi = "true".equals(arg(args, "vowifi", "true"));
        boolean wfcRoam = "true".equals(arg(args, "wfc_roam", "true"));
        boolean vonr = "true".equals(arg(args, "vonr", "false"));
        boolean sa = "true".equals(arg(args, "sa", "false"));
        boolean crossSim = "true".equals(arg(args, "cross_sim", "true"));
        boolean vt = "true".equals(arg(args, "vt", "false"));
        boolean ut = "true".equals(arg(args, "ut", "true"));
        boolean ltePlus = "true".equals(arg(args, "lte_plus", "true"));
        boolean createApn = "true".equals(arg(args, "ims_apn", "false"));
        boolean resetIms = "true".equals(arg(args, "reset_ims", "true"));

        Context ctx = getContext();
        UiAutomation ua = adoptShellIdentity(
                Manifest.permission.MODIFY_PHONE_STATE,
                Manifest.permission.WRITE_APN_SETTINGS,
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS");
        try {
            grantPhonePermission(ctx);
            int resolvedSlot = resolveSlot(ctx, subId, slot);
            String plmn = resolvePlmn(ctx, null, subId);

            boolean apnCreated = false;
            if (createApn && plmn.length() >= 5) {
                apnCreated = ensureImsApn(ctx.getContentResolver(), subId, plmn);
            }

            boolean wantIms = volte || vowifi || vonr;
            setPersistentVolte(subId, volte, wantIms);
            setPersistentVowifi(subId, vowifi, wfcRoam);

            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            PersistableBundle values = buildOverrideBundle(
                    volte, vowifi, wfcRoam, vonr, sa, crossSim, vt, ut, ltePlus);
            boolean persistent = applyCarrierConfig(ccm, subId, values);

            if (resetIms && resolvedSlot >= 0) {
                resetImsStack(ctx, subId, resolvedSlot);
            }

            boolean imsReg = awaitIms(subId, resetIms ? 6000L : 1000L);
            JSONObject res = new JSONObject();
            res.put("subId", subId);
            res.put("slot", resolvedSlot);
            res.put("persistent", persistent);
            res.put("apnCreated", apnCreated);
            res.put("imsReg", imsReg);
            return res.toString();
        } finally {
            dropShellIdentity(ua);
        }
    }

    private String runReset(Bundle args) throws Exception {
        int subId = parseInt(arg(args, "sub", "-1"), -1);
        int slot = parseInt(arg(args, "slot", "-1"), -1);
        if (subId <= 0) {
            throw new IllegalArgumentException("Invalid subId=" + subId);
        }

        Context ctx = getContext();
        UiAutomation ua = adoptShellIdentity(
                Manifest.permission.MODIFY_PHONE_STATE,
                "android.permission.READ_PRIVILEGED_PHONE_STATE");
        try {
            int resolvedSlot = resolveSlot(ctx, subId, slot);
            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            applyCarrierConfig(ccm, subId, null);
            if (resolvedSlot >= 0) {
                resetImsStack(ctx, subId, resolvedSlot);
            }
            JSONObject res = new JSONObject();
            res.put("subId", subId);
            res.put("reset", true);
            return res.toString();
        } finally {
            dropShellIdentity(ua);
        }
    }

    private String runBootAll() throws Exception {
        Context ctx = getContext();
        SharedPreferences p = ImsTunerHelper.prefs(ctx);
        if (!p.getBoolean(ImsTunerHelper.KEY_AUTO_BOOT, true)) {
            return "boot_skipped";
        }
        UiAutomation ua = adoptShellIdentity("android.permission.READ_PRIVILEGED_PHONE_STATE");
        List<SubscriptionInfo> list;
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
        } finally {
            dropShellIdentity(ua);
        }
        if (list == null || list.isEmpty()) {
            return "no_sims";
        }
        int applied = 0;
        for (SubscriptionInfo si : list) {
            int subId = si.getSubscriptionId();
            if (!p.getBoolean(ImsTunerHelper.keyEnabled(subId), false)) {
                continue;
            }
            Bundle simArgs = new Bundle();
            simArgs.putString("sub", String.valueOf(subId));
            simArgs.putString("slot", String.valueOf(si.getSimSlotIndex()));
            simArgs.putString("volte", String.valueOf(p.getBoolean(ImsTunerHelper.keyVolte(subId), true)));
            simArgs.putString("vowifi", String.valueOf(p.getBoolean(ImsTunerHelper.keyVowifi(subId), true)));
            simArgs.putString("wfc_roam", String.valueOf(p.getBoolean(ImsTunerHelper.keyWfcRoam(subId), true)));
            simArgs.putString("vonr", String.valueOf(p.getBoolean(ImsTunerHelper.keyVonr(subId), false)));
            simArgs.putString("sa", String.valueOf(p.getBoolean(ImsTunerHelper.keySa(subId), false)));
            simArgs.putString("cross_sim", String.valueOf(p.getBoolean(ImsTunerHelper.keyCrossSim(subId), true)));
            simArgs.putString("vt", String.valueOf(p.getBoolean(ImsTunerHelper.keyVt(subId), false)));
            simArgs.putString("ut", String.valueOf(p.getBoolean(ImsTunerHelper.keyUt(subId), true)));
            simArgs.putString("lte_plus", String.valueOf(p.getBoolean(ImsTunerHelper.keyLtePlus(subId), true)));
            simArgs.putString("ims_apn", String.valueOf(p.getBoolean(ImsTunerHelper.keyImsApn(subId), false)));
            simArgs.putString("reset_ims", "false");
            runApply(simArgs);
            applied++;
        }
        return "boot_applied=" + applied;
    }

    private static PersistableBundle buildOverrideBundle(
            boolean volte, boolean vowifi, boolean wfcRoam,
            boolean vonr, boolean sa, boolean crossSim,
            boolean vt, boolean ut, boolean ltePlus) {
        PersistableBundle b = new PersistableBundle();
        b.putInt(CONFIG_VERSION_KEY, CONFIG_VERSION);
        b.putBoolean("allow_adding_apns_bool", true);

        if (volte || vowifi || vonr) {
            b.putPersistableBundle("ims.mmtel_requires_provisioning_bundle", new PersistableBundle());
            b.putBoolean("imsserviceentitlement.ims_provisioning_bool", false);
            b.putBoolean("carrier_volte_provisioning_required_bool", false);
            b.putBoolean("carrier_supports_ims_sms_bool", true);
            b.putBoolean("show_ims_registration_status_bool", true);
            b.putBoolean("carrier_cross_sim_ims_available_bool", crossSim);
            b.putBoolean("enable_cross_sim_calling_on_opportunistic_data_bool", crossSim);
        }

        if (volte) {
            b.putBoolean("carrier_volte_available_bool", true);
            b.putBoolean("carrier_volte_roaming_available_bool", true);
            b.putBoolean("imsvoice.carrier_volte_roaming_available_bool", true);
            b.putBoolean("carrier_default_volte_roaming_enabled_bool", true);
            b.putBoolean("enhanced_4g_lte_on_by_default_bool", true);
            b.putBoolean("hide_enhanced_4g_lte_bool", false);
            b.putBoolean("editable_enhanced_4g_lte_bool", true);
            b.putBoolean("carrier_volte_provisioned_bool", true);
            b.putBoolean("carrier_supports_ss_over_ut_bool", ut);
        }

        if (vowifi) {
            b.putBoolean("carrier_wfc_ims_available_bool", true);
            b.putBoolean("carrier_wfc_ims_roaming_available_bool", wfcRoam);
            b.putBoolean("carrier_default_wfc_ims_enabled_bool", true);
            b.putBoolean("carrier_default_wfc_ims_roaming_enabled_bool", wfcRoam);
            b.putBoolean("carrier_wfc_ims_provisioned_bool", true);
            b.putBoolean("carrier_wfc_supports_wifi_only_bool", true);
            b.putBoolean("editable_wfc_mode_bool", true);
            b.putBoolean("editable_wfc_roaming_mode_bool", true);
            b.putBoolean("show_wifi_calling_icon_in_status_bar_bool", true);
        }

        if (vonr) {
            b.putBoolean("vonr_enabled_bool", true);
            b.putBoolean("vonr_setting_visibility_bool", true);
        }

        if (sa || vonr) {
            b.putInt("ims.sa_disable_policy_int", 0);
        }
        if (sa) {
            b.putIntArray("carrier_nr_availabilities_int_array", new int[]{1, 2});
        }

        b.putBoolean("carrier_vt_available_bool", vt);
        if (ltePlus) {
            b.putBoolean("hide_lte_plus_data_icon_bool", false);
            b.putInt("lte_plus_threshold_bandwidth_khz_int", 0);
        }
        return b;
    }

    private static boolean applyCarrierConfig(CarrierConfigManager ccm, int subId, PersistableBundle values) throws Exception {
        if (ccm == null) return false;
        if (values != null) {
            try {
                invokeOverrideConfig(ccm, subId, null);
            } catch (Throwable ignored) {}
        }
        return invokeOverrideConfig(ccm, subId, values);
    }

    private static boolean invokeOverrideConfig(CarrierConfigManager ccm, int subId, PersistableBundle values) throws Exception {
        try {
            Method m3 = CarrierConfigManager.class.getMethod(
                    "overrideConfig", int.class, PersistableBundle.class, boolean.class);
            try {
                m3.invoke(ccm, subId, values, true);
                return true;
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof SecurityException) {
                    m3.invoke(ccm, subId, values, false);
                    return false;
                }
                throw e;
            }
        } catch (NoSuchMethodException e) {
            Method m2 = CarrierConfigManager.class.getMethod(
                    "overrideConfig", int.class, PersistableBundle.class);
            m2.invoke(ccm, subId, values);
            return false;
        }
    }

    private static PersistableBundle readEffectiveConfig(Context ctx, CarrierConfigManager ccm, int subId) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "carrier_config");
            if (b != null) {
                Object loader = Class.forName("com.android.internal.telephony.ICarrierConfigLoader$Stub")
                        .getMethod("asInterface", IBinder.class).invoke(null, b);
                Class<?> cls = Class.forName("com.android.internal.telephony.ICarrierConfigLoader");
                try {
                    Method m = cls.getMethod("getConfigForSubIdWithFeature",
                            int.class, String.class, String.class);
                    Object res = m.invoke(loader, subId, ctx.getPackageName(), null);
                    if (res instanceof PersistableBundle) return (PersistableBundle) res;
                } catch (NoSuchMethodException ignored) {}
                try {
                    Method m = cls.getMethod("getConfigForSubId", int.class, String.class);
                    Object res = m.invoke(loader, subId, ctx.getPackageName());
                    if (res instanceof PersistableBundle) return (PersistableBundle) res;
                } catch (NoSuchMethodException ignored) {}
            }
        } catch (Throwable ignored) {}
        try {
            return ccm != null ? ccm.getConfigForSubId(subId) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setPersistentVolte(int subId, boolean optIn, boolean advCalling) {
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            int keyOptIn = pmClass.getField("KEY_VOIMS_OPT_IN_STATUS").getInt(null);
            pmClass.getMethod("setProvisioningIntValue", int.class, int.class)
                    .invoke(pm, keyOptIn, optIn ? 1 : 0);
        } catch (Throwable t) {
            Log.w(TAG, "ProvisioningManager optIn skipped: " + t.getMessage());
        }
        try {
            Class<?> mmClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mm = mmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmClass.getMethod("setAdvancedCallingSettingEnabled", boolean.class).invoke(mm, advCalling);
        } catch (Throwable t) {
            Log.w(TAG, "setAdvancedCallingSettingEnabled skipped: " + t.getMessage());
        }
    }

    private static void setPersistentVowifi(int subId, boolean enable, boolean roam) {
        boolean r = enable && roam;
        try {
            Class<?> mmClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mm = mmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmClass.getMethod("setVoWiFiSettingEnabled", boolean.class).invoke(mm, enable);
            mmClass.getMethod("setVoWiFiRoamingSettingEnabled", boolean.class).invoke(mm, r);
        } catch (Throwable t) {
            Log.w(TAG, "setVoWiFiSettingEnabled skipped: " + t.getMessage());
        }
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
            setVal.invoke(pm, 27, enable ? 1 : 0);
            setVal.invoke(pm, 26, r ? 1 : 0);
        } catch (Throwable t) {
            Log.w(TAG, "VoWiFi provisioning override skipped: " + t.getMessage());
        }
    }

    private static boolean isAdvancedCallingEnabled(int subId) {
        try {
            Class<?> mmClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mm = mmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            Object r = mmClass.getMethod("isAdvancedCallingSettingEnabled").invoke(mm);
            return Boolean.TRUE.equals(r);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isVoWiFiEnabled(int subId) {
        try {
            Class<?> mmClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mm = mmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            Object r = mmClass.getMethod("isVoWiFiSettingEnabled").invoke(mm);
            return Boolean.TRUE.equals(r);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasImsApn(ContentResolver cr, String plmn) {
        if (plmn == null || plmn.length() < 5) return false;
        try (Cursor c = cr.query(CARRIERS_URI, new String[]{"_id"},
                "numeric=? AND LOWER(type) LIKE '%ims%'", new String[]{plmn}, "_id ASC")) {
            return c != null && c.getCount() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean ensureImsApn(ContentResolver cr, int subId, String plmn) {
        if (hasImsApn(cr, plmn)) return false;
        String mcc = plmn.substring(0, 3);
        String mnc = plmn.substring(3);
        ContentValues cv = new ContentValues();
        cv.put("name", "IMS");
        cv.put("numeric", plmn);
        cv.put("mcc", mcc);
        cv.put("mnc", mnc);
        cv.put("apn", "ims");
        cv.put("type", "ims");
        cv.put("protocol", "IPV4V6");
        cv.put("roaming_protocol", "IPV4V6");
        cv.put("authtype", 0);
        cv.put("carrier_enabled", 1);
        cv.put("bearer", 0);
        cv.put("bearer_bitmask", IMS_LTE_WIFI_BEARERMASK);
        cv.put("network_type_bitmask", IMS_LTE_WIFI_NETMASK);
        cv.put("sub_id", subId);
        cv.put("edited", 1);
        cv.put("user_visible", 1);
        cv.put("user_editable", 1);
        try (Cursor probe = cr.query(CARRIERS_URI, null, "_id < 50", null, null)) {
            if (probe != null) {
                for (String col : probe.getColumnNames()) {
                    if ("lingering_network_type_bitmask".equals(col)) {
                        cv.put("lingering_network_type_bitmask", IMS_LTE_WIFI_NETMASK);
                    } else if ("infrastructure_bitmask".equals(col)) {
                        cv.put("infrastructure_bitmask", 3);
                    }
                }
            }
        } catch (Throwable ignored) {}
        Uri res = cr.insert(CARRIERS_URI, cv);
        return res != null;
    }

    private static void resetImsStack(Context ctx, int subId, int slot) {
        try {
            TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
            if (tm != null) {
                TelephonyManager subTm = subId > 0 ? tm.createForSubscriptionId(subId) : tm;
                if (subTm == null) subTm = tm;
                for (Method m : subTm.getClass().getDeclaredMethods()) {
                    if ("resetIms".equals(m.getName())) {
                        m.setAccessible(true);
                        if (m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == int.class) {
                            m.invoke(subTm, slot);
                            return;
                        } else if (m.getParameterTypes().length == 0) {
                            m.invoke(subTm);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b == null) return;
            Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> itel = Class.forName("com.android.internal.telephony.ITelephony");
            itel.getMethod("disableIms", int.class).invoke(phone, slot);
            itel.getMethod("enableIms", int.class).invoke(phone, slot);
        } catch (Throwable ignored) {}
    }

    private static boolean awaitIms(int subId, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        boolean reg = false;
        while (System.currentTimeMillis() < deadline) {
            reg = isImsRegistered(subId);
            if (reg && System.currentTimeMillis() + 2000L < deadline) {
                try { Thread.sleep(1000L); } catch (InterruptedException ignored) { break; }
                if (isImsRegistered(subId)) return true;
            }
            try { Thread.sleep(800L); } catch (InterruptedException ignored) { break; }
        }
        return isImsRegistered(subId);
    }

    private static boolean isImsRegistered(int subId) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b == null) return false;
            Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> itel = Class.forName("com.android.internal.telephony.ITelephony");
            for (String mName : new String[]{"isImsRegisteredForSubscriber", "isImsRegistered"}) {
                try {
                    Method m = itel.getDeclaredMethod(mName, int.class);
                    m.setAccessible(true);
                    Object r = m.invoke(phone, subId);
                    if (r instanceof Boolean) return (Boolean) r;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static String resolvePlmn(Context ctx, SubscriptionInfo si, int subId) {
        try {
            if (si == null) {
                SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
                if (sm != null) si = sm.getActiveSubscriptionInfo(subId);
            }
            if (si != null) {
                String mcc = si.getMccString();
                String mnc = si.getMncString();
                if (mcc != null && mnc != null && !mcc.isEmpty() && !mnc.isEmpty()) {
                    return mcc + mnc;
                }
            }
            TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
            if (tm != null) {
                TelephonyManager subTm = subId > 0 ? tm.createForSubscriptionId(subId) : tm;
                if (subTm != null) {
                    String op = subTm.getSimOperator();
                    if (op != null && op.length() >= 5) return op;
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static int resolveSlot(Context ctx, int subId, int rawSlot) {
        if (rawSlot >= 0) return rawSlot;
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            if (sm != null) {
                for (int s = 0; s <= 1; s++) {
                    SubscriptionInfo info = sm.getActiveSubscriptionInfoForSimSlotIndex(s);
                    if (info != null && info.getSubscriptionId() == subId) return s;
                }
            }
        } catch (Throwable ignored) {}
        return rawSlot;
    }

    private static void grantPhonePermission(Context ctx) {
        try {
            Object pm = ctx.getSystemService("permission");
            if (pm != null) {
                Method m = pm.getClass().getMethod("grantRuntimePermission",
                        String.class, String.class, android.os.UserHandle.class);
                m.invoke(pm, ctx.getPackageName(), Manifest.permission.READ_PHONE_STATE, Process.myUserHandle());
            }
        } catch (Throwable ignored) {}
    }

    private UiAutomation adoptShellIdentity(String... perms) {
        int flags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES;
        if (Build.VERSION.SDK_INT >= 33) {
            flags |= UiAutomation.FLAG_DONT_USE_ACCESSIBILITY;
        }
        for (int i = 0; i < 8; i++) {
            try {
                UiAutomation ua = getUiAutomation(flags);
                if (ua == null) {
                    ua = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
                }
                if (ua != null) {
                    ua.adoptShellPermissionIdentity(perms);
                    return ua;
                }
            } catch (Throwable ignored) {}
            try { Thread.sleep(400L); } catch (InterruptedException ignored) { break; }
        }
        throw new IllegalStateException("UiAutomation unavailable");
    }

    private static void dropShellIdentity(UiAutomation ua) {
        if (ua == null) return;
        try {
            ua.dropShellPermissionIdentity();
        } catch (Throwable ignored) {}
    }

    private static boolean hasNrSa(int[] arr) {
        if (arr == null) return false;
        for (int v : arr) {
            if (v == 2) return true;
        }
        return false;
    }

    private static String arg(Bundle b, String k, String def) {
        if (b == null) return def;
        String v = b.getString(k);
        return (v == null || v.isEmpty()) ? def : v;
    }

    @Override
    public void finish(int resultCode, Bundle results) {
        try {
            super.finish(resultCode, results);
        } catch (Throwable ignored) {}
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Throwable ignored) {
            return def;
        }
    }
}
