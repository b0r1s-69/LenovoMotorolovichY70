package com.moto.resolutionmaster;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GameDownscaleHelper {

    private static final String TAG = "GameDownscaleHelper";
    private static final String SERVICE_MOTO_PERF = "moto_perf";
    private static final String DESCRIPTOR_MOTO_PERF = "com.motorola.perf.IMotoPerfManagerService";
    private static final String ABILITY_GAME_DOWNSCALE = "game_downscale";
    private static final String KEY_DOWNSCALE = "downscale";

    private static final int TX_GET_APP_OPT_STATE = 5;
    private static final int TX_SET_APP_OPT_STATE = 17;

    private static final long CHANGE_DOWNSCALED = 168419799L; // 0x0a09e1d7

    // Exact supported ratios and AOSP/Moto CompatChangeIds from GameDownscale.java
    public static final float[] SUPPORTED_RATIOS = new float[] {
        1.0f, 0.9f, 0.85f, 0.8f, 0.75f, 0.7f, 0.65f, 0.6f, 0.55f, 0.5f, 0.45f, 0.4f, 0.35f, 0.3f
    };

    private static final long[] RATIO_CHANGE_IDS = new long[] {
        0L,
        182811243L, // 0.90
        189969734L, // 0.85
        176926753L, // 0.80
        189969779L, // 0.75
        176926829L, // 0.70
        189969744L, // 0.65
        176926771L, // 0.60
        189970036L, // 0.55
        176926741L, // 0.50
        189969782L, // 0.45
        189970038L, // 0.40
        189969749L, // 0.35
        189970040L  // 0.30
    };

    public static class GameAppItem {
        public final String packageName;
        public final String label;
        public final Drawable icon;
        public final boolean isGame;
        public float currentRatio;

        public GameAppItem(String packageName, String label, Drawable icon, boolean isGame, float currentRatio) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
            this.isGame = isGame;
            this.currentRatio = currentRatio;
        }
    }

    public static class ApplyResult {
        public final boolean success;
        public final float actualRatio;
        public final String backend;
        public final String message;

        public ApplyResult(boolean success, float actualRatio, String backend, String message) {
            this.success = success;
            this.actualRatio = actualRatio;
            this.backend = backend;
            this.message = message;
        }
    }

    private static IBinder getMotoPerfBinder(Context context) {
        DisplayManagerHelper.bypassHiddenApi(context);
        try {
            Class<?> smClass = Class.forName("android.os.ServiceManager");
            Method getService = smClass.getMethod("getService", String.class);
            return (IBinder) getService.invoke(null, SERVICE_MOTO_PERF);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean isDirectBinderAvailable(Context context) {
        return getMotoPerfBinder(context) != null;
    }

    public static boolean isShellDownscaleAvailable() {
        return ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable();
    }

    public static int getRatioIndex(float ratio) {
        int bestIdx = 0;
        float minDiff = Float.MAX_VALUE;
        for (int i = 0; i < SUPPORTED_RATIOS.length; i++) {
            float d = Math.abs(SUPPORTED_RATIOS[i] - ratio);
            if (d < minDiff) {
                minDiff = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public static float normalizeRatio(float ratio) {
        return SUPPORTED_RATIOS[getRatioIndex(ratio)];
    }

    /**
     * Reads all current DOWNSCALE overrides in one shell call (Shizuku/Root).
     */
    public static Map<String, Float> queryAllOverrides(Context context) {
        Map<String, Float> map = new HashMap<>();
        if (!isShellDownscaleAvailable()) return map;
        try {
            String out = ShellHelper.runCommandWithOutput(context,
                "dumpsys platform_compat | grep -E 'DOWNSCALE|168419799'");
            if (out == null || out.isEmpty()) return map;

            Map<String, Boolean> enabledMaster = new HashMap<>();
            Map<String, Float> ratioMap = new HashMap<>();

            Pattern linePat = Pattern.compile("ChangeId\\((\\d+);[^\\n]*?packageOverrides=\\{([^}]*)\\}");
            Matcher m = linePat.matcher(out);
            while (m.find()) {
                long changeId = Long.parseLong(m.group(1));
                String overrides = m.group(2);
                String[] entries = overrides.split(",");
                for (String entry : entries) {
                    String[] kv = entry.trim().split("=");
                    if (kv.length != 2) continue;
                    String pkg = kv[0].trim();
                    boolean val = "true".equalsIgnoreCase(kv[1].trim());
                    if (changeId == CHANGE_DOWNSCALED) {
                        enabledMaster.put(pkg, val);
                    } else if (val) {
                        for (int i = 1; i < RATIO_CHANGE_IDS.length; i++) {
                            if (RATIO_CHANGE_IDS[i] == changeId) {
                                ratioMap.put(pkg, SUPPORTED_RATIOS[i]);
                                break;
                            }
                        }
                    }
                }
            }
            for (Map.Entry<String, Boolean> e : enabledMaster.entrySet()) {
                if (Boolean.TRUE.equals(e.getValue())) {
                    Float r = ratioMap.get(e.getKey());
                    if (r != null) map.put(e.getKey(), r);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "queryAllOverrides failed", t);
        }
        return map;
    }

    public static float getAppDownscale(Context context, String packageName) {
        if (context == null || packageName == null) return 1.0f;

        // 1. Direct Binder if SELinux allows
        IBinder binder = getMotoPerfBinder(context);
        if (binder != null) {
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(DESCRIPTOR_MOTO_PERF);
                data.writeString(ABILITY_GAME_DOWNSCALE);
                data.writeString(packageName);
                data.writeInt(0);
                boolean ok = binder.transact(TX_GET_APP_OPT_STATE, data, reply, 0);
                reply.readException();
                if (ok && reply.readInt() != 0) {
                    Bundle res = Bundle.CREATOR.createFromParcel(reply);
                    if (res != null && res.containsKey(KEY_DOWNSCALE)) {
                        return normalizeRatio(res.getFloat(KEY_DOWNSCALE, 1.0f));
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                data.recycle();
                reply.recycle();
            }
        }

        // 2. Shell service call moto_perf 5 via Shizuku/Root
        if (isShellDownscaleAvailable()) {
            String out = ShellHelper.runCommandWithOutput(context,
                "service call moto_perf 5 s16 game_downscale s16 " + packageName + " i32 0");
            Float parsed = parseServiceCallDownscaleFloat(out);
            if (parsed != null) return normalizeRatio(parsed);
        }

        return 1.0f;
    }

    private static Float parseServiceCallDownscaleFloat(String out) {
        if (out == null || !out.contains("Result: Parcel")) return null;
        // Downscale float value sits at parcel offset 0x00000030 right after UTF-16 "downscale"
        Pattern p = Pattern.compile("0x00000030:\\s+([0-9a-fA-F]{8})");
        Matcher m = p.matcher(out);
        if (m.find()) {
            try {
                int bits = (int) Long.parseLong(m.group(1), 16);
                float val = Float.intBitsToFloat(bits);
                if (val >= 0.25f && val <= 1.05f) return val;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public static ApplyResult setAppDownscale(Context context, String packageName, float rawRatio, boolean forceStopAfter) {
        if (context == null || packageName == null) {
            return new ApplyResult(false, 1.0f, "none", "Некорректный пакет");
        }
        int targetIdx = getRatioIndex(rawRatio);
        float target = SUPPORTED_RATIOS[targetIdx];

        // 1. Direct Binder path if accessible
        IBinder binder = getMotoPerfBinder(context);
        if (binder != null) {
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                Bundle bundle = new Bundle();
                bundle.putFloat(KEY_DOWNSCALE, target);
                data.writeInterfaceToken(DESCRIPTOR_MOTO_PERF);
                data.writeString(ABILITY_GAME_DOWNSCALE);
                data.writeString(packageName);
                data.writeInt(1);
                bundle.writeToParcel(data, 0);
                data.writeInt(0);
                binder.transact(TX_SET_APP_OPT_STATE, data, reply, 0);
                reply.readException();
                reply.readInt();
            } catch (Throwable ignored) {
            } finally {
                data.recycle();
                reply.recycle();
            }
            float actual = getAppDownscale(context, packageName);
            if (Math.abs(actual - target) < 0.02f) {
                if (forceStopAfter) forceStopIfPermitted(context, packageName);
                return new ApplyResult(true, actual, "moto_perf Binder",
                    String.format(Locale.US, "Применено: %.0f%% (moto_perf Binder)", actual * 100f));
            }
        }

        // 2. Shizuku/Root shell via am compat (works for ALL apps & games, same PlatformCompat IDs as moto_perf)
        if (!isShellDownscaleAvailable()) {
            return new ApplyResult(false, getAppDownscale(context, packageName), "none",
                "Требуется Shizuku или Root для am compat / moto_perf");
        }

        StringBuilder sb = new StringBuilder();
        if (targetIdx == 0) {
            sb.append("am compat reset ").append(CHANGE_DOWNSCALED).append(" ").append(packageName);
            for (int i = 1; i < RATIO_CHANGE_IDS.length; i++) {
                sb.append("; am compat reset ").append(RATIO_CHANGE_IDS[i]).append(" ").append(packageName);
            }
        } else {
            long targetChangeId = RATIO_CHANGE_IDS[targetIdx];
            for (int i = 1; i < RATIO_CHANGE_IDS.length; i++) {
                if (i != targetIdx) {
                    sb.append("am compat disable ").append(RATIO_CHANGE_IDS[i]).append(" ").append(packageName).append("; ");
                }
            }
            sb.append("am compat enable ").append(CHANGE_DOWNSCALED).append(" ").append(packageName).append("; ");
            sb.append("am compat enable ").append(targetChangeId).append(" ").append(packageName);
        }

        ShellHelper.runCommand(context, sb.toString());
        float actual = getAppDownscale(context, packageName);
        if (Math.abs(actual - target) < 0.02f) {
            if (forceStopAfter) forceStopIfPermitted(context, packageName);
            return new ApplyResult(true, actual, "am compat (Shizuku)",
                String.format(Locale.US, "Применено: %.0f%% (am compat)", actual * 100f));
        }

        return new ApplyResult(false, actual, "am compat (Shizuku)",
            "Не удалось применить масштаб");
    }

    private static void forceStopIfPermitted(Context context, String packageName) {
        if (isShellDownscaleAvailable()) {
            ShellHelper.runCommand(context, "am force-stop " + packageName);
        } else {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) am.killBackgroundProcesses(packageName);
            } catch (Throwable ignored) {}
        }
    }

    public static List<GameAppItem> loadApps(Context context) {
        List<GameAppItem> list = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        String selfPkg = context.getPackageName();
        Map<String, Float> activeOverrides = queryAllOverrides(context);

        try {
            List<PackageInfo> packages = pm.getInstalledPackages(0);
            for (PackageInfo pi : packages) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) continue;
                String pkg = pi.packageName;
                if (selfPkg.equals(pkg) || "moe.shizuku.privileged.api".equals(pkg)) continue;

                boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean isUpdatedSystem = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (isSystem && !isUpdatedSystem) continue;
                if (pm.getLaunchIntentForPackage(pkg) == null) continue;

                boolean isGame = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    isGame = (ai.category == ApplicationInfo.CATEGORY_GAME);
                }
                if (!isGame) {
                    isGame = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
                }

                String label;
                try {
                    CharSequence cs = ai.loadLabel(pm);
                    label = cs != null ? cs.toString() : pkg;
                } catch (Throwable t) {
                    label = pkg;
                }

                Drawable icon;
                try {
                    icon = ai.loadIcon(pm);
                } catch (Throwable t) {
                    icon = pm.getDefaultActivityIcon();
                }

                Float ov = activeOverrides.get(pkg);
                float ratio = ov != null ? ov : 1.0f;
                list.add(new GameAppItem(pkg, label, icon, isGame, ratio));
            }
        } catch (Throwable t) {
            Log.e(TAG, "loadApps failed", t);
        }

        Collections.sort(list, new Comparator<GameAppItem>() {
            @Override
            public int compare(GameAppItem a, GameAppItem b) {
                boolean aMod = a.currentRatio < 0.99f;
                boolean bMod = b.currentRatio < 0.99f;
                if (aMod != bMod) return aMod ? -1 : 1;
                if (a.isGame != b.isGame) return a.isGame ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return list;
    }

    public static int countDownscaledApps(Context context) {
        return queryAllOverrides(context).size();
    }

    public static String formatEffectiveRes(Context context, float ratio) {
        Point cur = DisplayManagerHelper.getCurrentResolution(context);
        int baseW = cur.x > 0 ? cur.x : DisplayManagerHelper.NATIVE_WIDTH;
        int baseH = cur.y > 0 ? cur.y : DisplayManagerHelper.NATIVE_HEIGHT;
        int w = Math.round(baseW * ratio);
        int h = Math.round(baseH * ratio);
        return w + " × " + h;
    }
}
