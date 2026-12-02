package com.moto.resolutionmaster;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

public class SystemTweaksHelper {

    private static final String TAG = "SystemTweaksHelper";

    public static final String OVERLAY_HIDE_GESTURAL = "com.android.internal.systemui.navbar.hidegestural";

    public static class TargetComponent {
        public final String id;
        public final String title;
        public final String pkg;
        public final String cls;
        public final boolean requiresEnable;

        public TargetComponent(String id, String title, String pkg, String cls, boolean requiresEnable) {
            this.id = id;
            this.title = title;
            this.pkg = pkg;
            this.cls = cls;
            this.requiresEnable = requiresEnable;
        }
    }

    public static final TargetComponent COMP_STATUSBAR = new TargetComponent(
        "statusbar",
        "Статус-бар и скорость сети",
        "com.android.systemui",
        "com.motorola.systemui.statusbar.settings.StatusbarSettingActivity",
        true
    );

    public static final TargetComponent COMP_PANEL_VIEW = new TargetComponent(
        "panel_view",
        "Стиль шторки (Control Center)",
        "com.android.systemui",
        "com.motorola.systemui.prc.settings.PanelViewSettingActivity",
        true
    );

    public static final TargetComponent COMP_TUNER = new TargetComponent(
        "tuner",
        "SystemUI Tuner",
        "com.android.systemui",
        "com.android.systemui.tuner.TunerActivity",
        true
    );

    public static final TargetComponent COMP_CLONED_APPS = new TargetComponent(
        "cloned_apps",
        "Клонирование приложений",
        "com.android.settings",
        "com.android.settings.Settings$ClonedAppsListActivity",
        false
    );

    public static final TargetComponent COMP_CHARGE_BOOST = new TargetComponent(
        "charge_boost",
        "Ускоренная зарядка (Charge Boost)",
        "com.motorola.coresettingsext",
        "com.motorola.coresettingsext.CoreSettingsExt$ChargeBoostActivity",
        true
    );

    public static final TargetComponent COMP_REFRESH_RATE = new TargetComponent(
        "display_rr",
        "Частота обновления Moto (Auto Lite)",
        "com.motorola.coresettingsext",
        "com.motorola.coresettingsext.CoreSettingsExt$DisplayRefreshRateActivity",
        true
    );

    public static final TargetComponent COMP_COLOR_MODE = new TargetComponent(
        "color_mode",
        "Расширенные цвета дисплея",
        "com.android.settings",
        "com.motorola.settings.MotoSettings$ColorModeSettingsActivity",
        false
    );

    public static final TargetComponent COMP_VIDEO_ENHANCE = new TargetComponent(
        "video_enhance",
        "Видеоулучшение (Video Enhancement)",
        "com.android.settings",
        "com.motorola.settings.MotoSettings$VideoEnhancementSettingsActivity",
        false
    );

    public static class LaunchResult {
        public final boolean launched;
        public final String message;

        public LaunchResult(boolean launched, String message) {
            this.launched = launched;
            this.message = message;
        }
    }

    public static boolean isComponentEnabled(Context context, TargetComponent target) {
        if (context == null || target == null) return false;
        try {
            PackageManager pm = context.getPackageManager();
            ComponentName cn = new ComponentName(target.pkg, target.cls);
            int state = pm.getComponentEnabledSetting(cn);
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return true;
            }
            if (state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED) {
                return false;
            }
            // DEFAULT state: resolve ActivityInfo manifest default
            return pm.getActivityInfo(cn, PackageManager.MATCH_DISABLED_COMPONENTS).enabled;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isComponentInstalled(Context context, TargetComponent target) {
        if (context == null || target == null) return false;
        try {
            ComponentName cn = new ComponentName(target.pkg, target.cls);
            context.getPackageManager().getActivityInfo(cn, PackageManager.MATCH_DISABLED_COMPONENTS);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static LaunchResult enableAndLaunch(Context context, TargetComponent target) {
        if (context == null || target == null) {
            return new LaunchResult(false, "Неверные параметры запуска");
        }
        if (!isComponentInstalled(context, target)) {
            return new LaunchResult(false, "Компонент отсутствует в вашей прошивке");
        }

        boolean currentlyEnabled = isComponentEnabled(context, target);
        boolean hasShell = ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable();

        if (!currentlyEnabled) {
            if (!ShellHelper.isRootAvailable()) {
                // Android 12-17 PackageManagerService forbids Shell (UID 2000) from changing
                // component enabled state inside other/system packages (SecurityException).
                return new LaunchResult(false, "Компонент отключён прошивкой RETEU. Android запрещает менять состояние подкомпонентов SystemUI без Root.");
            }
            String enableCmd = "pm enable --user 0 " + target.pkg + "/" + target.cls;
            ShellHelper.runCommand(context, enableCmd);
            if (!isComponentEnabled(context, target)) {
                return new LaunchResult(false, "Не удалось активировать компонент через pm enable");
            }
        }

        // Attempt 1: direct Intent launch (cleanest back-stack UX when permission=null)
        try {
            Intent intent = new Intent();
            intent.setClassName(target.pkg, target.cls);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return new LaunchResult(true, "Открыто");
        } catch (SecurityException se) {
            Log.w(TAG, "Direct launch denied by permission for " + target.cls + ", falling back to am start");
        } catch (Throwable t) {
            Log.w(TAG, "Direct launch failed for " + target.cls, t);
        }

        // Attempt 2: launch via Shell UID 2000 / Root (handles READ_SEARCH_INDEXABLES protected activities)
        if (hasShell) {
            String startCmd = "am start --user 0 -n " + target.pkg + "/" + target.cls;
            String out = ShellHelper.runCommandWithOutput(context, startCmd);
            if (out != null && !out.contains("Error:") && !out.contains("Exception")) {
                return new LaunchResult(true, "Открыто через Shizuku/Shell");
            }
            return new LaunchResult(false, "Ошибка запуска: " + (out != null ? out.trim() : "нет ответа"));
        }

        return new LaunchResult(false, "Требуется Shizuku/Root для запуска защищённого экрана");
    }

    public static class HideNavResult {
        public final boolean hidden;
        public final boolean applied;
        public final boolean blockedByMotoPermission;
        public final String message;

        public HideNavResult(boolean hidden, boolean applied, boolean blockedByMotoPermission, String message) {
            this.hidden = hidden;
            this.applied = applied;
            this.blockedByMotoPermission = blockedByMotoPermission;
            this.message = message;
        }
    }

    public static boolean isHideNavBarOverlayInstalled(Context context) {
        String out = ShellHelper.runCommandWithOutput(context, "cmd overlay list android");
        return out != null && out.contains(OVERLAY_HIDE_GESTURAL);
    }

    public static boolean isHideNavBarEnabled(Context context) {
        String pill = ShellHelper.runCommandWithOutput(context, "cmd motsettings get secure hide_gesture_pill");
        if (pill != null && "1".equals(pill.trim())) {
            return true;
        }
        String out = ShellHelper.runCommandWithOutput(context, "cmd overlay list android");
        if (out == null) return false;
        return out.contains("[x] " + OVERLAY_HIDE_GESTURAL) || out.contains("[X] " + OVERLAY_HIDE_GESTURAL);
    }

    public static HideNavResult setHideNavBar(Context context, boolean enable) {
        boolean isRoot = ShellHelper.isRootAvailable();
        String verb = enable ? "enable" : "disable";
        String val = enable ? "1" : "0";

        if (isRoot) {
            StringBuilder cmd = new StringBuilder();
            cmd.append("cmd motsettings put secure hide_gesture_pill ").append(val).append("; ");
            cmd.append("cmd overlay ").append(verb).append(" --user 0 ").append(OVERLAY_HIDE_GESTURAL);
            if (enable) {
                cmd.append("; cmd overlay set-priority --user 0 ").append(OVERLAY_HIDE_GESTURAL).append(" highest");
            }
            ShellHelper.runCommand(context, cmd.toString());
            try { Thread.sleep(250); } catch (InterruptedException ignored) {}
            boolean nowHidden = isHideNavBarEnabled(context);
            return new HideNavResult(nowHidden, nowHidden == enable, false,
                nowHidden == enable
                    ? (enable ? "Полоса жестов скрыта (hide_gesture_pill=1) ✓" : "Полоса жестов возвращена")
                    : "Не удалось переключить режим панели");
        }

        // Non-root (Shizuku UID 2000): try overlay + priority, then verify whether SystemUI
        // NavigationModeController reverted it because MotorolaSettings$Secure requires Root/signature.
        String cmd = "cmd overlay " + verb + " --user 0 " + OVERLAY_HIDE_GESTURAL
            + (enable ? ("; cmd overlay set-priority --user 0 " + OVERLAY_HIDE_GESTURAL + " highest") : "");
        ShellHelper.runCommand(context, cmd);
        try { Thread.sleep(350); } catch (InterruptedException ignored) {}
        boolean nowHidden = isHideNavBarEnabled(context);
        if (nowHidden == enable) {
            return new HideNavResult(nowHidden, true, false,
                enable ? "Полоса жестов скрыта ✓" : "Полоса жестов возвращена");
        }
        return new HideNavResult(nowHidden, false, true,
            "SystemUI откатил оверлей: без Root ключ Motorola hide_gesture_pill защищён системной подписью. Откройте настройки навигации Moto ниже.");
    }

    public static boolean setHideNavBarEnabled(Context context, boolean enable) {
        return setHideNavBar(context, enable).applied;
    }

    public static boolean openMotoNavModeSettings(Context context) {
        if (context == null) return false;
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName("com.android.settings", "com.android.settings.Settings$NavigationModeSettingsActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent("com.android.settings.NAVIGATION_MODE_SETTINGS");
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    // ==================== Direct SystemUI Secure Tweaks (No Root Required) ====================

    public static boolean isClockSecondsEnabled(Context context) {
        try {
            return android.provider.Settings.Secure.getInt(context.getContentResolver(), "clock_seconds", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean setClockSecondsEnabled(Context context, boolean enable) {
        int val = enable ? 1 : 0;
        if (ShellHelper.hasWriteSecureSettings(context)) {
            try {
                if (android.provider.Settings.Secure.putInt(context.getContentResolver(), "clock_seconds", val)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return ShellHelper.runCommand(context, "settings put secure clock_seconds " + val);
    }

    public static int getBatteryPercentMode(Context context) {
        try {
            return android.provider.Settings.Secure.getInt(context.getContentResolver(), "status_bar_show_battery_percent", 0);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static boolean setBatteryPercentMode(Context context, int mode) {
        if (ShellHelper.hasWriteSecureSettings(context)) {
            try {
                if (android.provider.Settings.Secure.putInt(context.getContentResolver(), "status_bar_show_battery_percent", mode)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return ShellHelper.runCommand(context, "settings put secure status_bar_show_battery_percent " + mode);
    }

    // ==================== Status Bar System Icons Blacklist (No Root) ====================

    public static final String SETTING_ICON_BLACKLIST = "icon_blacklist";

    public static class StatusBarIconSlot {
        public final String slot;
        public final String label;

        public StatusBarIconSlot(String slot, String label) {
            this.slot = slot;
            this.label = label;
        }
    }

    public static final StatusBarIconSlot[] ICON_SLOTS = new StatusBarIconSlot[] {
        new StatusBarIconSlot("vpn", "🔑 Значок VPN («ключик»)"),
        new StatusBarIconSlot("alarm_clock", "⏰ Будильник"),
        new StatusBarIconSlot("bluetooth", "🔵 Bluetooth"),
        new StatusBarIconSlot("headset", "🎧 Наушники / Гарнитура"),
        new StatusBarIconSlot("nfc", "💳 NFC"),
        new StatusBarIconSlot("volume", "🔕 Вибро / Без звука (volume)"),
        new StatusBarIconSlot("mute", "🔇 Без звука (mute)"),
        new StatusBarIconSlot("zen", "🌙 Не беспокоить (DND)"),
        new StatusBarIconSlot("rotate", "🔄 Замок автоповорота"),
        new StatusBarIconSlot("hotspot", "📡 Точка доступа"),
        new StatusBarIconSlot("location", "📍 Геолокация"),
        new StatusBarIconSlot("data_saver", "📶 Экономия трафика"),
        new StatusBarIconSlot("managed_profile", "💼 Рабочий профиль"),
        new StatusBarIconSlot("cast", "📺 Трансляция (Cast)"),
        new StatusBarIconSlot("wifi", "📶 Wi-Fi"),
        new StatusBarIconSlot("battery", "🔋 Батарея (скрывает вместе с %)"),
        new StatusBarIconSlot("airplane", "✈️ Режим полёта")
    };

    public static java.util.Set<String> getHiddenIcons(Context context) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        if (context == null) return set;
        String raw = null;
        try {
            raw = android.provider.Settings.Secure.getString(context.getContentResolver(), SETTING_ICON_BLACKLIST);
        } catch (Throwable ignored) {}
        if (raw == null && (ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable())) {
            raw = ShellHelper.runCommandWithOutput(context, "settings get secure " + SETTING_ICON_BLACKLIST);
            if (raw != null && "null".equalsIgnoreCase(raw.trim())) raw = "";
        }
        if (raw != null) {
            for (String part : raw.split(",")) {
                String t = part.trim();
                if (!t.isEmpty()) set.add(t);
            }
        }
        return set;
    }

    public static boolean isIconHidden(Context context, String slot) {
        return getHiddenIcons(context).contains(slot);
    }

    public static boolean setHiddenIcons(Context context, java.util.Set<String> slots) {
        if (context == null) return false;
        String joined = (slots == null || slots.isEmpty()) ? "" : android.text.TextUtils.join(",", slots);
        if (ShellHelper.hasWriteSecureSettings(context)) {
            try {
                if (android.provider.Settings.Secure.putString(context.getContentResolver(), SETTING_ICON_BLACKLIST, joined)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        if (joined.isEmpty()) {
            return ShellHelper.runCommand(context, "settings delete secure " + SETTING_ICON_BLACKLIST);
        }
        return ShellHelper.runCommand(context, "settings put secure " + SETTING_ICON_BLACKLIST + " \"" + joined + "\"");
    }

    public static boolean toggleIconHidden(Context context, String slot) {
        java.util.Set<String> current = getHiddenIcons(context);
        boolean willHide = !current.contains(slot);
        if (willHide) current.add(slot);
        else current.remove(slot);
        setHiddenIcons(context, current);
        return willHide;
    }
}
