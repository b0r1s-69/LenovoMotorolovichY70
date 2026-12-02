package com.moto.resolutionmaster;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.provider.Settings;
import android.util.Log;

public class AudioHelper {

    private static final String TAG = "AudioHelper";
    public static final String SETTING_DISABLE_ABSOLUTE_VOLUME = "bluetooth_disable_absolute_volume";
    public static final String SETTING_SAFE_VOLUME_STATE = "audio_safe_volume_state";

    // From SoundDoseHelper.safeMediaVolumeStateToString():
    // 0 = NOT_CONFIGURED, 1 = SAFE_MEDIA_VOLUME_DISABLED, 2 = INACTIVE, 3 = SAFE_MEDIA_VOLUME_ACTIVE
    public static final int SAFE_VOLUME_DISABLED = 1;
    public static final int SAFE_VOLUME_ACTIVE = 3;

    public static final String KSU_MODULE_DIR = "/data/adb/modules/ksu_bt_audio";

    public static class AudioDiagnostics {
        public int absVolSetting = 0;       // 1 = disabled (separate BT scale)
        public int safeVolState = 0;        // 1 = DISABLED (bypassed), 3 = ACTIVE (enforced)
        public String propDisableAbsVol = "";
        public String propSafeBypass = "";
        public String propVolSteps = "";
        public int streamMaxSteps = 15;
        public boolean hasRoot = false;
        public boolean ksuModuleInstalled = false;
    }

    public static AudioDiagnostics getDiagnostics(Context context) {
        AudioDiagnostics d = new AudioDiagnostics();
        try {
            d.absVolSetting = Settings.Global.getInt(context.getContentResolver(), SETTING_DISABLE_ABSOLUTE_VOLUME, 0);
        } catch (Throwable ignored) {}
        try {
            d.safeVolState = Settings.Global.getInt(context.getContentResolver(), SETTING_SAFE_VOLUME_STATE, 0);
        } catch (Throwable ignored) {}

        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                d.streamMaxSteps = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            }
        } catch (Throwable ignored) {}

        d.hasRoot = ShellHelper.isRootAvailable();
        String propOut = ShellHelper.runCommandWithOutput(context,
            "echo ABS=$(getprop persist.bluetooth.disableabsvol 2>/dev/null); " +
            "echo SAFE=$(getprop audio.safemedia.bypass 2>/dev/null); " +
            "echo STEPS=$(getprop ro.config.media_vol_steps 2>/dev/null); " +
            "echo MOD=$([ -d " + KSU_MODULE_DIR + " ] && echo 1 || echo 0)");
        if (propOut != null) {
            for (String line : propOut.split("\n")) {
                line = line.trim();
                if (line.startsWith("ABS=")) d.propDisableAbsVol = line.substring(4).trim();
                else if (line.startsWith("SAFE=")) d.propSafeBypass = line.substring(5).trim();
                else if (line.startsWith("STEPS=")) d.propVolSteps = line.substring(6).trim();
                else if (line.startsWith("MOD=")) d.ksuModuleInstalled = "1".equals(line.substring(4).trim());
            }
        }
        return d;
    }

    public static boolean isBluetoothAbsoluteVolumeDisabled(Context context) {
        try {
            int val = Settings.Global.getInt(context.getContentResolver(), SETTING_DISABLE_ABSOLUTE_VOLUME, 0);
            return val == 1;
        } catch (Throwable t) {
            String out = ShellHelper.runCommandWithOutput(context, "settings get global " + SETTING_DISABLE_ABSOLUTE_VOLUME);
            return "1".equals(out != null ? out.trim() : "");
        }
    }

    public static boolean toggleBluetoothAbsoluteVolume(Context context) {
        boolean currentlyDisabled = isBluetoothAbsoluteVolumeDisabled(context);
        return setBluetoothAbsoluteVolumeDisabled(context, !currentlyDisabled);
    }

    public static boolean setBluetoothAbsoluteVolumeDisabled(Context context, boolean disableAbsVol) {
        int targetVal = disableAbsVol ? 1 : 0;
        String boolStr = disableAbsVol ? "true" : "false";

        StringBuilder cmd = new StringBuilder();
        cmd.append("settings put global ").append(SETTING_DISABLE_ABSOLUTE_VOLUME).append(" ").append(targetVal);
        if (ShellHelper.isRootAvailable()) {
            cmd.append("; if command -v resetprop >/dev/null 2>&1; then resetprop persist.bluetooth.disableabsvol ")
               .append(boolStr).append("; else setprop persist.bluetooth.disableabsvol ").append(boolStr).append("; fi");
        } else {
            cmd.append("; setprop persist.bluetooth.disableabsvol ").append(boolStr).append(" 2>/dev/null");
        }

        boolean ok = ShellHelper.runCommand(context, cmd.toString());
        if (!ok && ShellHelper.hasWriteSecureSettings(context)) {
            try {
                ok = Settings.Global.putInt(context.getContentResolver(), SETTING_DISABLE_ABSOLUTE_VOLUME, targetVal);
            } catch (Throwable ignored) {}
        }
        return isBluetoothAbsoluteVolumeDisabled(context) == disableAbsVol || ok;
    }

    public static boolean isSafeVolumeBypassed(Context context) {
        try {
            int val = Settings.Global.getInt(context.getContentResolver(), SETTING_SAFE_VOLUME_STATE, 0);
            return val == SAFE_VOLUME_DISABLED;
        } catch (Throwable t) {
            String out = ShellHelper.runCommandWithOutput(context, "settings get global " + SETTING_SAFE_VOLUME_STATE);
            return String.valueOf(SAFE_VOLUME_DISABLED).equals(out != null ? out.trim() : "");
        }
    }

    public static boolean toggleSafeVolumeBypass(Context context) {
        boolean currentlyBypassed = isSafeVolumeBypassed(context);
        return setSafeVolumeBypass(context, !currentlyBypassed);
    }

    public static boolean setSafeVolumeBypass(Context context, boolean bypass) {
        // SoundDoseHelper: 1 = SAFE_MEDIA_VOLUME_DISABLED, 3 = SAFE_MEDIA_VOLUME_ACTIVE
        int targetVal = bypass ? SAFE_VOLUME_DISABLED : SAFE_VOLUME_ACTIVE;
        String boolStr = bypass ? "true" : "false";

        StringBuilder cmd = new StringBuilder();
        cmd.append("settings put global ").append(SETTING_SAFE_VOLUME_STATE).append(" ").append(targetVal);
        if (ShellHelper.isRootAvailable()) {
            cmd.append("; if command -v resetprop >/dev/null 2>&1; then resetprop audio.safemedia.bypass ")
               .append(boolStr).append("; else setprop audio.safemedia.bypass ").append(boolStr).append("; fi");
        } else {
            cmd.append("; setprop audio.safemedia.bypass ").append(boolStr).append(" 2>/dev/null");
        }

        boolean ok = ShellHelper.runCommand(context, cmd.toString());
        if (!ok && ShellHelper.hasWriteSecureSettings(context)) {
            try {
                ok = Settings.Global.putInt(context.getContentResolver(), SETTING_SAFE_VOLUME_STATE, targetVal);
            } catch (Throwable ignored) {}
        }
        return isSafeVolumeBypassed(context) == bypass || ok;
    }

    public static boolean applyFullBtAudioFix(Context context) {
        boolean ok1 = setBluetoothAbsoluteVolumeDisabled(context, true);
        boolean ok2 = setSafeVolumeBypass(context, true);
        return ok1 || ok2;
    }

    public static boolean installKsuBtAudioModule(Context context) {
        if (!ShellHelper.isRootAvailable()) return false;
        String cmd =
            "mkdir -p " + KSU_MODULE_DIR + " && " +
            "printf 'id=ksu_bt_audio\\nname=KSU BT Audio Tuning\\nversion=1.0\\nversionCode=1\\nauthor=LenovoMotorolovichY70\\ndescription=Apply audio.safemedia.bypass, persist.bluetooth.disableabsvol and 20 media volume steps on boot\\n' > " + KSU_MODULE_DIR + "/module.prop && " +
            "printf '#!/system/bin/sh\\nresetprop audio.safemedia.bypass true\\nresetprop persist.bluetooth.disableabsvol true\\nresetprop ro.config.media_vol_steps 20\\n' > " + KSU_MODULE_DIR + "/post-fs-data.sh && " +
            "printf '#!/system/bin/sh\\nsettings put global audio_safe_volume_state 1\\nsettings put global bluetooth_disable_absolute_volume 1\\n' > " + KSU_MODULE_DIR + "/service.sh && " +
            "chmod 644 " + KSU_MODULE_DIR + "/module.prop && " +
            "chmod 755 " + KSU_MODULE_DIR + "/post-fs-data.sh " + KSU_MODULE_DIR + "/service.sh";
        boolean ok = ShellHelper.runCommand(context, cmd);
        applyFullBtAudioFix(context);
        return ok;
    }

    public static boolean removeKsuBtAudioModule(Context context) {
        if (!ShellHelper.isRootAvailable()) return false;
        return ShellHelper.runCommand(context, "rm -rf " + KSU_MODULE_DIR);
    }

    public static int getMediaVolumePercent(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (max > 0) {
                    return Math.round((cur * 100f) / max);
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "getMediaVolumePercent error", t);
        }
        return 50;
    }

    public static void setMediaVolumePercent(Context context, int percent) {
        int max = 15;
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int targetIndex = Math.round((percent * (float) max) / 100f);
                if (targetIndex < 0) targetIndex = 0;
                if (targetIndex > max) targetIndex = max;
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0);
                return;
            }
        } catch (Throwable ignored) {}
        int targetIndex = Math.round((percent * (float) max) / 100f);
        ShellHelper.runCommand(context, "media volume --stream 3 --set " + targetIndex);
    }

    public static boolean launchMultiVolume(Context context) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.motorola.dynamicvolume", "com.motorola.dynamicvolume.ui.SettingsRouterActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SOUND_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static boolean launchDolbyAtmos(Context context) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.motorola.dolby.dolbyui", "com.motorola.dolby.dolbyui.ui.LauncherActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent("android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL");
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }
}
