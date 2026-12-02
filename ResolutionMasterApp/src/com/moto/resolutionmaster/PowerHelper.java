package com.moto.resolutionmaster;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PowerHelper {

    private static final String TAG = "PowerHelper";
    private static final String PREF_NAME = "power_helper_prefs";
    private static final String KEY_BYPASS_ACTIVE = "key_bypass_charging_active";

    public static class BatteryInfo {
        public int level = 0;
        public float temperature = 0f;
        public int voltageMv = 0;
        public int currentNowMa = 0;
        public int currentAvgMa = 0;
        public int chargeCounterMah = -1;
        public int cycleCount = -1;
        public float powerWatts = 0f;
        public String healthText = "Норма";
        public String technology = "";
        public boolean isCharging = false;
        public boolean isPlugged = false;
        public boolean isBypassActive = false;
        public String statusText = "";
    }

    public static class AppDrainItem {
        public final String label;
        public final String packageName;
        public final float mah;
        public final String details;

        public AppDrainItem(String label, String packageName, float mah, String details) {
            this.label = label;
            this.packageName = packageName;
            this.mah = mah;
            this.details = details;
        }
    }

    public static class BatteryTelemetry {
        public boolean shellDataAvailable = false;
        public int fullCapacityMah = -1;
        public int designCapacityMah = -1;
        public int stateOfHealthPct = -1;
        public int cycleCount = -1;
        public int chargeWatt = 0;
        public int chargeWattDesign = 0;

        public String timeOnBattery = "";
        public String screenOnTime = "";
        public String screenOffTime = "";
        public String timeRemaining = "";

        public String totalDischargeMah = "";
        public String screenOnDischargeMah = "";
        public String screenOffDischargeMah = "";
        public String deepDozeDischargeMah = "";

        public final List<String> componentBreakdown = new ArrayList<>();
        public final List<AppDrainItem> topApps = new ArrayList<>();
    }

    public static boolean isBypassChargingActive(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_BYPASS_ACTIVE, false);
    }

    private static final android.os.IBinder sDpsToken = new android.os.Binder();

    public static boolean setDirectPowerSupply(Context context, boolean enable) {
        DisplayManagerHelper.bypassHiddenApi(context);
        try {
            Class<?> smClass = Class.forName("android.os.ServiceManager");
            java.lang.reflect.Method getService = smClass.getMethod("getService", String.class);
            android.os.IBinder baseBinder = (android.os.IBinder) getService.invoke(null, "moto_extend_service");
            if (baseBinder != null) {
                android.os.Parcel data = android.os.Parcel.obtain();
                android.os.Parcel reply = android.os.Parcel.obtain();
                try {
                    data.writeInterfaceToken("com.motorola.misc.IMotoExtendService");
                    data.writeInt(enable ? 1 : 0);
                    data.writeStrongBinder(sDpsToken);
                    // TRANSACTION_setDirectPowerSupplyStatus = 24
                    boolean ok = baseBinder.transact(24, data, reply, 0);
                    reply.readException();
                    Log.i(TAG, "IMotoExtendService.setDirectPowerSupplyStatus(" + enable + ")=" + ok);
                    return ok;
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to call setDirectPowerSupplyStatus via Binder", t);
        }
        return false;
    }

    public static boolean setBypassCharging(Context context, boolean enable) {
        boolean hwOk = setDirectPowerSupply(context, enable);
        boolean sysfsOk = false;
        if (!hwOk && ShellHelper.isRootAvailable()) {
            String target = enable ? "1" : "0";
            String invTarget = enable ? "0" : "1";
            if (enable) {
                sysfsOk = ShellHelper.runCommand(context,
                    "for p in " +
                    "/sys/class/power_supply/battery/device/direct_power_supply " +
                    "/sys/devices/platform/soc/soc:pmic-glink/soc:pmic-glink:battery-charger/direct_power_supply " +
                    "/sys/class/power_supply/battery/device/force_charging_disable " +
                    "/sys/class/power_supply/battery/device/force_charger_suspend " +
                    "/sys/class/power_supply/battery/input_suspend; do " +
                    "if [ -e \"$p\" ]; then echo 1 > \"$p\" 2>/dev/null && exit 0; fi; done; " +
                    "for p in /sys/class/power_supply/battery/charging_enabled /sys/class/qcom-battery/charging_enabled; do " +
                    "if [ -e \"$p\" ]; then echo 0 > \"$p\" 2>/dev/null && exit 0; fi; done; " +
                    "exit 1");
            } else {
                sysfsOk = ShellHelper.runCommand(context,
                    "dumpsys battery reset 2>/dev/null; " +
                    "for p in " +
                    "/sys/class/power_supply/battery/device/direct_power_supply " +
                    "/sys/devices/platform/soc/soc:pmic-glink/soc:pmic-glink:battery-charger/direct_power_supply " +
                    "/sys/class/power_supply/battery/device/force_charging_disable " +
                    "/sys/class/power_supply/battery/device/force_charger_suspend " +
                    "/sys/class/power_supply/battery/input_suspend; do " +
                    "if [ -e \"$p\" ]; then echo " + target + " > \"$p\" 2>/dev/null; fi; done; " +
                    "for p in /sys/class/power_supply/battery/charging_enabled /sys/class/qcom-battery/charging_enabled; do " +
                    "if [ -e \"$p\" ]; then echo " + invTarget + " > \"$p\" 2>/dev/null; fi; done");
            }
        } else if (!enable) {
            ShellHelper.runCommand(context, "dumpsys battery reset 2>/dev/null");
        }

        boolean applied = hwOk || sysfsOk;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (!enable || applied) {
            sp.edit().putBoolean(KEY_BYPASS_ACTIVE, enable && applied).apply();
        }
        return applied;
    }

    public static boolean refreshLiveBypassStatus(Context context) {
        try {
            String dpsVal = ShellHelper.runCommandWithOutput(context,
                "cat /sys/class/power_supply/battery/device/direct_power_supply 2>/dev/null || " +
                "cat /sys/devices/platform/soc/soc:pmic-glink/soc:pmic-glink:battery-charger/direct_power_supply 2>/dev/null");
            if (dpsVal != null && ("1".equals(dpsVal.trim()) || "0".equals(dpsVal.trim()))) {
                boolean active = "1".equals(dpsVal.trim());
                context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_BYPASS_ACTIVE, active).apply();
                return active;
            }
            String out = ShellHelper.runCommandWithOutput(context, "dumpsys moto_extend_service");
            if (out != null && out.contains("mCurrentHardwareDpsStatus=")) {
                boolean active = out.contains("mCurrentHardwareDpsStatus=1");
                context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_BYPASS_ACTIVE, active).apply();
                return active;
            }
        } catch (Throwable t) {
            Log.w(TAG, "refreshLiveBypassStatus failed", t);
        }
        return isBypassChargingActive(context);
    }

    private static int normalizeMicroToMilli(long raw) {
        if (raw == Long.MIN_VALUE || raw == Integer.MIN_VALUE) return 0;
        if (Math.abs(raw) > 15000L) {
            return (int) Math.round(raw / 1000.0);
        }
        return (int) raw;
    }

    public static BatteryInfo getBatteryInfo(Context context) {
        BatteryInfo info = new BatteryInfo();
        info.isBypassActive = isBypassChargingActive(context);

        try {
            IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = context.registerReceiver(null, ifilter);

            if (batteryStatus != null) {
                int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) {
                    info.level = Math.round((level / (float) scale) * 100);
                }

                int temp = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                info.temperature = temp / 10.0f;

                info.voltageMv = batteryStatus.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
                info.technology = batteryStatus.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
                if (info.technology == null) info.technology = "";

                int cyc = batteryStatus.getIntExtra("android.os.extra.CYCLE_COUNT", -1);
                if (cyc >= 0) info.cycleCount = cyc;

                int health = batteryStatus.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD);
                info.healthText = mapHealth(health);

                int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                info.isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                  status == BatteryManager.BATTERY_STATUS_FULL;

                int plugged = batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
                info.isPlugged = plugged == BatteryManager.BATTERY_PLUGGED_AC ||
                                 plugged == BatteryManager.BATTERY_PLUGGED_USB ||
                                 plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS;
            }

            BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                int curNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                int curAvg = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
                int chgCtr = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);

                info.currentNowMa = normalizeMicroToMilli(curNow);
                info.currentAvgMa = normalizeMicroToMilli(curAvg);
                if (chgCtr > 0 && chgCtr != Integer.MIN_VALUE) {
                    info.chargeCounterMah = chgCtr > 50000 ? Math.round(chgCtr / 1000f) : chgCtr;
                }
                if (info.voltageMv > 0) {
                    info.powerWatts = (float) ((info.voltageMv / 1000.0) * (Math.abs(info.currentNowMa) / 1000.0));
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "getBatteryInfo error", t);
        }

        if (info.isBypassActive) {
            info.statusText = "Сквозное питание (Bypass) • Сеть ⚡";
        } else if (info.isCharging) {
            info.statusText = "Зарядка от сети ⚡";
        } else if (info.isPlugged) {
            info.statusText = "Подключено • Батарея полная ✓";
        } else {
            info.statusText = "Питание от аккумулятора";
        }

        return info;
    }

    private static String mapHealth(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Отличное";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Перегрев";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Изношена";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Перенапряжение";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Холодная";
            default: return "Норма";
        }
    }

    /**
     * Collects detailed cycle, SoH, screen-on discharge, subsystem drain and top apps
     * via Shizuku or Root without requiring Kernel root access.
     */
    public static BatteryTelemetry collectDetailedTelemetry(Context context) {
        BatteryTelemetry t = new BatteryTelemetry();
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            return t;
        }

        String batDump = ShellHelper.runCommandWithOutput(context, "dumpsys battery");
        if (batDump != null && !batDump.trim().isEmpty()) {
            t.shellDataAvailable = true;
            for (String line : batDump.split("\n")) {
                String tr = line.trim();
                if (tr.startsWith("Full capacity:")) {
                    t.fullCapacityMah = parseMicroOrMilliInt(tr.substring("Full capacity:".length()));
                } else if (tr.startsWith("Full design capacity:")) {
                    t.designCapacityMah = parseMicroOrMilliInt(tr.substring("Full design capacity:".length()));
                } else if (tr.startsWith("state of health property:")) {
                    t.stateOfHealthPct = parseIntSafe(tr.substring("state of health property:".length()), -1);
                } else if (tr.startsWith("cycle count:")) {
                    t.cycleCount = parseIntSafe(tr.substring("cycle count:".length()), -1);
                } else if (tr.startsWith("charge watt:")) {
                    t.chargeWatt = parseIntSafe(tr.substring("charge watt:".length()), 0);
                } else if (tr.startsWith("charge watt design:")) {
                    t.chargeWattDesign = parseIntSafe(tr.substring("charge watt design:".length()), 0);
                }
            }
        }

        String stats = ShellHelper.runCommandWithOutput(context, "dumpsys batterystats --charged");
        if (stats != null && !stats.trim().isEmpty()) {
            t.shellDataAvailable = true;
            parseBatterystats(context, stats, t);
        }

        return t;
    }

    private static void parseBatterystats(Context context, String dump, BatteryTelemetry t) {
        String[] lines = dump.split("\n");
        boolean inEstimatedPowerUse = false;
        boolean inGlobalSection = false;
        boolean skipSubSection = false;

        Pattern uidPat = Pattern.compile("^UID\\s+([^:]+):\\s+([0-9.,]+)(.*)$");

        for (String raw : lines) {
            String tr = raw.trim();

            if (tr.startsWith("Time on battery:") && t.timeOnBattery.isEmpty()) {
                t.timeOnBattery = stripAfterParen(tr.substring("Time on battery:".length()).trim());
            } else if (tr.startsWith("Time on battery screen off:") && t.screenOffTime.isEmpty()) {
                t.screenOffTime = stripAfterParen(tr.substring("Time on battery screen off:".length()).trim());
            } else if (tr.startsWith("Battery time remaining:") && t.timeRemaining.isEmpty()) {
                t.timeRemaining = tr.substring("Battery time remaining:".length()).trim();
            } else if (tr.startsWith("Screen on:") && t.screenOnTime.isEmpty()) {
                int idx = tr.indexOf(", Interactive:");
                String part = idx > 0 ? tr.substring("Screen on:".length(), idx) : tr.substring("Screen on:".length());
                t.screenOnTime = part.trim();
            } else if (tr.startsWith("Discharge:") && t.totalDischargeMah.isEmpty()) {
                t.totalDischargeMah = tr.substring("Discharge:".length()).trim();
            } else if (tr.startsWith("Screen on discharge:") && t.screenOnDischargeMah.isEmpty()) {
                t.screenOnDischargeMah = tr.substring("Screen on discharge:".length()).trim();
            } else if (tr.startsWith("Screen off discharge:") && t.screenOffDischargeMah.isEmpty()) {
                t.screenOffDischargeMah = tr.substring("Screen off discharge:".length()).trim();
            } else if (tr.startsWith("Device deep doze discharge:") && t.deepDozeDischargeMah.isEmpty()) {
                t.deepDozeDischargeMah = tr.substring("Device deep doze discharge:".length()).trim();
            }

            if (tr.startsWith("Estimated power use (mAh):")) {
                inEstimatedPowerUse = true;
                continue;
            }
            if (!inEstimatedPowerUse) continue;

            if (tr.isEmpty() || tr.startsWith("Per-PID") || tr.startsWith("All kernel") || tr.startsWith("All partial")) {
                break;
            }

            if ("Global".equals(tr)) {
                inGlobalSection = true;
                skipSubSection = false;
                continue;
            }

            if (tr.startsWith("UID ")) {
                inGlobalSection = false;
                Matcher m = uidPat.matcher(tr);
                if (m.matches()) {
                    String uidStr = m.group(1).trim();
                    float mah = parseFloatCommaDot(m.group(2));
                    String rest = m.group(3) != null ? m.group(3).trim() : "";
                    if (mah >= 0.5f) {
                        String[] resolved = resolveUidName(context, uidStr);
                        t.topApps.add(new AppDrainItem(resolved[0], resolved[1], mah, compactTimes(rest)));
                    }
                }
                continue;
            }

            if (inGlobalSection) {
                if (tr.startsWith("(on battery,")) {
                    skipSubSection = true;
                    continue;
                }
                if (!skipSubSection && t.componentBreakdown.size() < 8) {
                    String formatted = formatSubsystemLine(tr);
                    if (formatted != null) {
                        t.componentBreakdown.add(formatted);
                    }
                }
            }
        }

        Collections.sort(t.topApps, new Comparator<AppDrainItem>() {
            @Override
            public int compare(AppDrainItem a, AppDrainItem b) {
                return Float.compare(b.mah, a.mah);
            }
        });
        if (t.topApps.size() > 8) {
            List<AppDrainItem> sub = new ArrayList<>(t.topApps.subList(0, 8));
            t.topApps.clear();
            t.topApps.addAll(sub);
        }
    }

    private static String formatSubsystemLine(String tr) {
        if (tr.startsWith("Capacity:")) return null;
        int colon = tr.indexOf(':');
        if (colon <= 0) return null;
        String key = tr.substring(0, colon).trim();
        String val = tr.substring(colon + 1).trim();
        String label;
        if ("screen".equals(key)) label = "📱 Экран";
        else if ("cpu".equals(key)) label = "⚙️ Процессор (CPU)";
        else if ("gnss".equals(key)) label = "🛰️ GPS / GNSS";
        else if ("wifi".equals(key)) label = "📶 Wi-Fi";
        else if ("wakelock".equals(key)) label = "⏱️ Wakelocks";
        else if ("mobile_radio".equals(key)) label = "📡 Мобильная сеть";
        else if ("sensors".equals(key)) label = "🧭 Сенсоры";
        else if ("bluetooth".equals(key)) label = "🔵 Bluetooth";
        else if ("phone".equals(key)) label = "📞 Звонки / модем";
        else return null;

        String mahPart = val;
        int sp = val.indexOf("apps:");
        if (sp > 0) mahPart = val.substring(0, sp).trim();
        String dur = "";
        int dp = val.indexOf("duration:");
        if (dp > 0) dur = " (" + shortenDuration(val.substring(dp + 9).trim()) + ")";
        return label + ": " + mahPart + " мАч" + dur;
    }

    private static String compactTimes(String rest) {
        if (rest == null || rest.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        Matcher fg = Pattern.compile("fg:\\s*([0-9.,]+)\\s*\\(([^)]+)\\)").matcher(rest);
        if (fg.find()) {
            sb.append("акт ").append(fg.group(1)).append("мАч (").append(shortenDuration(fg.group(2))).append(")");
        }
        Matcher fgs = Pattern.compile("fgs:\\s*([0-9.,]+)\\s*\\(([^)]+)\\)").matcher(rest);
        if (fgs.find()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append("службы ").append(fgs.group(1)).append("мАч");
        }
        Matcher bg = Pattern.compile("bg:\\s*([0-9.,]+)").matcher(rest);
        if (bg.find() && sb.length() == 0) {
            sb.append("фон ").append(bg.group(1)).append(" мАч");
        }
        return sb.toString();
    }

    private static String shortenDuration(String d) {
        if (d == null) return "";
        return d.replaceAll("\\s*\\d+ms", "").trim();
    }

    private static String stripAfterParen(String s) {
        int r = s.indexOf("realtime");
        String part = r > 0 ? s.substring(0, r).trim() : s;
        return shortenDuration(part);
    }

    private static String[] resolveUidName(Context context, String uidStr) {
        int uid = parseUidString(uidStr);
        if (uid == 0) return new String[] { "Система / Ядро (UID 0)", "root" };
        if (uid == 1000) return new String[] { "Android System (UID 1000)", "android.uid.system" };
        if (uid == 1001) return new String[] { "Радиомодуль / Телефония", "com.android.phone" };
        if (uid == 1002) return new String[] { "Bluetooth стек", "com.android.bluetooth" };

        if (uid > 0 && context != null) {
            try {
                PackageManager pm = context.getPackageManager();
                int baseUid = uid % 100000;
                int userId = uid / 100000;
                String[] pkgs = pm.getPackagesForUid(uid);
                if ((pkgs == null || pkgs.length == 0) && userId > 0) {
                    pkgs = pm.getPackagesForUid(baseUid);
                }
                if (pkgs != null && pkgs.length > 0) {
                    String pkg = pkgs[0];
                    String label = pkg;
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                        CharSequence cs = pm.getApplicationLabel(ai);
                        if (cs != null && cs.length() > 0) label = cs.toString();
                    } catch (Throwable ignored) {}
                    if (userId > 0) label += " [Профиль " + userId + "]";
                    return new String[] { label, pkg };
                }
            } catch (Throwable ignored) {}
        }
        return new String[] { "UID " + uidStr, uidStr };
    }

    private static int parseUidString(String s) {
        try {
            if (s.matches("\\d+")) return Integer.parseInt(s);
            Matcher m = Pattern.compile("u(\\d+)([ais])(\\d+)").matcher(s);
            if (m.matches()) {
                int user = Integer.parseInt(m.group(1));
                String kind = m.group(2);
                int num = Integer.parseInt(m.group(3));
                int base = "a".equals(kind) ? (10000 + num) : ("i".equals(kind) ? (99000 + num) : (10000 + num));
                return user * 100000 + base;
            }
        } catch (Throwable ignored) {}
        return -1;
    }

    private static int parseMicroOrMilliInt(String s) {
        int val = parseIntSafe(s, -1);
        if (val > 50000) return Math.round(val / 1000f);
        return val;
    }

    private static int parseIntSafe(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static float parseFloatCommaDot(String s) {
        try {
            return Float.parseFloat(s.trim().replace(',', '.'));
        } catch (Throwable ignored) {
            return 0f;
        }
    }

    public static boolean isPowerSaveMode(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                return pm.isPowerSaveMode();
            }
        } catch (Throwable ignored) {}
        try {
            return Settings.Global.getInt(context.getContentResolver(), "low_power", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean togglePowerSaveMode(Context context) {
        boolean cur = isPowerSaveMode(context);
        int target = cur ? 0 : 1;
        boolean ok = ShellHelper.runCommand(context, "settings put global low_power " + target);
        if (!ok) {
            try {
                ok = Settings.Global.putInt(context.getContentResolver(), "low_power", target);
            } catch (Throwable ignored) {}
        }
        return ok;
    }

    public static boolean launchBatteryCare(Context context) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.motorola.batterycare", "com.motorola.batterycare.smartbackground.activity.BackgroundSettingActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }
}
