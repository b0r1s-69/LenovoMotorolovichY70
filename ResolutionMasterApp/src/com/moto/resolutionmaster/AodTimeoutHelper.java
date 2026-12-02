package com.moto.resolutionmaster;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

public class AodTimeoutHelper {

    private static final String PREF_NAME = "aod_timeout_prefs";
    public static final String KEY_ENABLED = "key_aod_timeout_enabled";
    public static final String KEY_TIMEOUT_SEC = "key_aod_timeout_seconds";
    public static final String KEY_KEEP_CHARGING = "key_aod_keep_on_charging";

    public static final int DEFAULT_TIMEOUT_SEC = 15;

    public static final String SECURE_DOZE_ALWAYS_ON = "doze_always_on";
    public static final String SECURE_DOZE_ENABLED = "doze_enabled";
    public static final String SECURE_INACTIVITY_DETECTION = "doze_always_on_inactivity_detection";
    public static final String SECURE_AOD_WALLPAPER = "doze_always_on_wallpaper_enabled";
    public static final String SECURE_TAP_GESTURE = "doze_tap_gesture";
    public static final String SECURE_DOUBLE_TAP = "doze_pulse_on_double_tap";
    public static final String SECURE_PICK_UP = "doze_pulse_on_pick_up";

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply();

        Intent intent = new Intent(context, AodTimeoutService.class);
        if (enabled) {
            restoreAodOn(context);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent);
                } else {
                    context.startService(intent);
                }
            } catch (Throwable t) {
                try { context.startService(intent); } catch (Throwable ignored) {}
            }
        } else {
            try { context.stopService(intent); } catch (Throwable ignored) {}
        }
    }

    public static void setAodCompletelyDisabled(Context context) {
        setEnabled(context, false);
        setAodOff(context);
    }

    public static void enableAlwaysOnPermanent(Context context) {
        setEnabled(context, false);
        restoreAodOn(context);
    }

    public static boolean isSystemAodOn(Context context) {
        return getSecureBool(context, SECURE_DOZE_ALWAYS_ON, false);
    }

    public static int getTimeoutSeconds(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TIMEOUT_SEC, DEFAULT_TIMEOUT_SEC);
    }

    public static void setTimeoutSeconds(Context context, int sec) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_TIMEOUT_SEC, sec).apply();
    }

    public static boolean isKeepOnCharging(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_KEEP_CHARGING, true);
    }

    public static boolean isKeepOnWhileCharging(Context context) {
        return isKeepOnCharging(context);
    }

    public static void setKeepOnCharging(Context context, boolean keep) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_KEEP_CHARGING, keep).apply();
    }

    public static void setKeepOnWhileCharging(Context context, boolean keep) {
        setKeepOnCharging(context, keep);
    }

    public static void restoreAodOn(Context context) {
        putSecureBool(context, SECURE_DOZE_ALWAYS_ON, true);
    }

    public static void setDozeAlwaysOn(Context context, boolean on) {
        if (on) {
            restoreAodOn(context);
        } else {
            setAodOff(context);
        }
    }

    public static void setAodOff(Context context) {
        putSecureBool(context, SECURE_DOZE_ALWAYS_ON, false);
    }

    public static boolean getSecureBool(Context context, String key, boolean defVal) {
        if (context == null) return defVal;
        try {
            int val = Settings.Secure.getInt(context.getContentResolver(), key, -1);
            if (val != -1) return val == 1;
        } catch (Throwable ignored) {}
        return defVal;
    }

    public static boolean putSecureBool(Context context, String key, boolean val) {
        if (context == null) return false;
        int intVal = val ? 1 : 0;
        if (ShellHelper.hasWriteSecureSettings(context)) {
            try {
                if (Settings.Secure.putInt(context.getContentResolver(), key, intVal)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return ShellHelper.runCommand(context, "settings put secure " + key + " " + intVal);
    }

    public static boolean openMotoAmbientSettings(Context context) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.android.settings", "com.android.settings.display.AmbientDisplayAlwaysOnActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable ignored) {}
        try {
            Intent fallback = new Intent("android.settings.AMBIENT_DISPLAY_SETTINGS");
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(fallback);
            return true;
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean openMotoLockScreenPersonalize(Context context) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.motorola.personalize", "com.motorola.personalize.app.LockScreenSettingsActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable ignored) {}
        try {
            Intent fallback = new Intent("com.motorola.settings.display.SLEEP_DISPLAY");
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(fallback);
            return true;
        } catch (Throwable ignored) {}
        return false;
    }
}
