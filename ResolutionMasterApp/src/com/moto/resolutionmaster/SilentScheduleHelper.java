package com.moto.resolutionmaster;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Manages user-configurable silent/vibrate/DND schedule profiles using AlarmManager,
 * AudioManager, and NotificationManager. Works without Root; when Shizuku or Root is
 * available, notification policy and exact alarm permissions can be granted in 1 click.
 */
public final class SilentScheduleHelper {

    private static final String TAG = "SilentSchedule";
    private static final String PREFS_NAME = "silent_schedules";

    private static final String KEY_PROFILES_JSON = "profiles_json";
    private static final String KEY_INITIALIZED = "initialized";
    private static final String KEY_NEXT_ID = "next_id";
    private static final String KEY_IN_SESSION = "in_silent_session";
    private static final String KEY_SAVED_RINGER = "saved_ringer_mode";
    private static final String KEY_SAVED_FILTER = "saved_interruption_filter";
    private static final String KEY_SAVED_MEDIA_VOL = "saved_media_vol";
    private static final String KEY_MEDIA_MUTED = "media_muted_by_schedule";

    public static final int MODE_SILENT = 0;
    public static final int MODE_VIBRATE = 1;
    public static final int MODE_DND = 2;

    public static final int ALL_DAYS_MASK = 0x7F;
    public static final int WEEKDAYS_MASK = 0x1F;

    private static final String[] DAY_NAMES = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};

    public static final class ScheduleProfile {
        public int id;
        public String name;
        public boolean enabled;
        public int mode;
        public int startHour;
        public int startMinute;
        public int endHour;
        public int endMinute;
        public int daysMask;
        public boolean muteMedia;

        public String getTimeRangeLabel() {
            return String.format(Locale.US, "%02d:%02d – %02d:%02d",
                    startHour, startMinute, endHour, endMinute);
        }

        public String getModeLabel() {
            switch (mode) {
                case MODE_VIBRATE: return "📳 Вибрация";
                case MODE_DND:     return "🌙 Не беспокоить (DND)";
                default:           return "🔇 Без звука";
            }
        }

        public String getDaysLabel() {
            int m = daysMask & ALL_DAYS_MASK;
            if (m == ALL_DAYS_MASK) return "Ежедневно";
            if (m == WEEKDAYS_MASK) return "Пн–Пт";
            if (m == 0x60) return "Сб–Вс";
            if (m == 0) return "Дни не выбраны";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 7; i++) {
                if ((m & (1 << i)) != 0) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(DAY_NAMES[i]);
                }
            }
            return sb.toString();
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean hasPolicyAccess(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.isNotificationPolicyAccessGranted();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean hasExactAlarmAccess(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            return am == null || am.canScheduleExactAlarms();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * Grants DND policy and exact alarm permission silently when Shizuku or Root is available.
     */
    public static boolean tryGrantPermissionsViaShell(Context ctx) {
        if (!ShellHelper.isRootAvailable() && !ShellHelper.isShizukuPermissionGranted()) {
            return hasPolicyAccess(ctx) && hasExactAlarmAccess(ctx);
        }
        String pkg = ctx.getPackageName();
        ShellHelper.runCommand(ctx,
                "cmd notification allow_dnd " + pkg + "; "
                        + "appops set " + pkg + " SCHEDULE_EXACT_ALARM allow");
        return hasPolicyAccess(ctx) && hasExactAlarmAccess(ctx);
    }

    public static void openNotificationPolicySettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {}
    }

    public static void openExactAlarmSettings(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {}
    }

    public static synchronized List<ScheduleProfile> loadProfiles(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean(KEY_INITIALIZED, false)) {
            List<ScheduleProfile> defaults = new ArrayList<>();

            ScheduleProfile night = new ScheduleProfile();
            night.id = 1;
            night.name = "Ночь";
            night.enabled = false;
            night.mode = MODE_SILENT;
            night.startHour = 23;
            night.startMinute = 0;
            night.endHour = 7;
            night.endMinute = 0;
            night.daysMask = ALL_DAYS_MASK;
            night.muteMedia = false;
            defaults.add(night);

            ScheduleProfile work = new ScheduleProfile();
            work.id = 2;
            work.name = "Работа / Учёба";
            work.enabled = false;
            work.mode = MODE_VIBRATE;
            work.startHour = 9;
            work.startMinute = 0;
            work.endHour = 18;
            work.endMinute = 0;
            work.daysMask = WEEKDAYS_MASK;
            work.muteMedia = false;
            defaults.add(work);

            p.edit()
                    .putBoolean(KEY_INITIALIZED, true)
                    .putInt(KEY_NEXT_ID, 3)
                    .apply();
            saveProfiles(ctx, defaults);
            return defaults;
        }

        List<ScheduleProfile> list = new ArrayList<>();
        String json = p.getString(KEY_PROFILES_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                ScheduleProfile sp = new ScheduleProfile();
                sp.id = o.optInt("id", i + 1);
                sp.name = o.optString("name", "Профиль " + sp.id);
                sp.enabled = o.optBoolean("enabled", false);
                sp.mode = o.optInt("mode", MODE_SILENT);
                sp.startHour = o.optInt("sh", 23);
                sp.startMinute = o.optInt("sm", 0);
                sp.endHour = o.optInt("eh", 7);
                sp.endMinute = o.optInt("em", 0);
                sp.daysMask = o.optInt("days", ALL_DAYS_MASK);
                sp.muteMedia = o.optBoolean("muteMedia", false);
                list.add(sp);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to parse profiles JSON", t);
        }
        return list;
    }

    public static synchronized void saveProfiles(Context ctx, List<ScheduleProfile> profiles) {
        JSONArray arr = new JSONArray();
        try {
            for (ScheduleProfile sp : profiles) {
                JSONObject o = new JSONObject();
                o.put("id", sp.id);
                o.put("name", sp.name != null ? sp.name : "");
                o.put("enabled", sp.enabled);
                o.put("mode", sp.mode);
                o.put("sh", sp.startHour);
                o.put("sm", sp.startMinute);
                o.put("eh", sp.endHour);
                o.put("em", sp.endMinute);
                o.put("days", sp.daysMask);
                o.put("muteMedia", sp.muteMedia);
                arr.put(o);
            }
        } catch (Throwable ignored) {}
        prefs(ctx).edit().putString(KEY_PROFILES_JSON, arr.toString()).apply();
    }

    public static synchronized int allocateProfileId(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int id = p.getInt(KEY_NEXT_ID, 10);
        p.edit().putInt(KEY_NEXT_ID, id + 1).apply();
        return id;
    }

    public static synchronized void upsertProfile(Context ctx, ScheduleProfile profile) {
        List<ScheduleProfile> list = loadProfiles(ctx);
        if (profile.id <= 0) {
            profile.id = allocateProfileId(ctx);
        }
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == profile.id) {
                list.set(i, profile);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(profile);
        }
        saveProfiles(ctx, list);
        syncScheduleAndState(ctx, false);
    }

    public static synchronized void deleteProfile(Context ctx, int profileId) {
        cancelProfileAlarms(ctx, profileId);
        List<ScheduleProfile> list = loadProfiles(ctx);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == profileId) {
                list.remove(i);
            }
        }
        saveProfiles(ctx, list);
        syncScheduleAndState(ctx, false);
    }

    public static synchronized void setProfileEnabled(Context ctx, int profileId, boolean enabled) {
        List<ScheduleProfile> list = loadProfiles(ctx);
        for (ScheduleProfile sp : list) {
            if (sp.id == profileId) {
                sp.enabled = enabled;
                break;
            }
        }
        saveProfiles(ctx, list);
        syncScheduleAndState(ctx, false);
    }

    public static boolean isProfileActiveAt(ScheduleProfile p, Calendar nowCal) {
        if (!p.enabled || (p.daysMask & ALL_DAYS_MASK) == 0) return false;
        int startMin = p.startHour * 60 + p.startMinute;
        int endMin = p.endHour * 60 + p.endMinute;
        if (startMin == endMin) return false;

        int nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE);
        int todayBit = dayBitFromCalendar(nowCal.get(Calendar.DAY_OF_WEEK));
        int yesterdayBit = (todayBit + 6) % 7;

        if (startMin < endMin) {
            return isDayEnabled(p, todayBit) && nowMin >= startMin && nowMin < endMin;
        }
        // Overnight window: [start..24:00) on start day OR [00:00..end) on next day
        return (isDayEnabled(p, todayBit) && nowMin >= startMin)
                || (isDayEnabled(p, yesterdayBit) && nowMin < endMin);
    }

    public static ScheduleProfile findActiveProfile(Context ctx) {
        Calendar now = Calendar.getInstance();
        for (ScheduleProfile p : loadProfiles(ctx)) {
            if (isProfileActiveAt(p, now)) {
                return p;
            }
        }
        return null;
    }

    public static NextTrigger findNextTrigger(Context ctx) {
        long nowMs = System.currentTimeMillis();
        NextTrigger best = null;
        for (ScheduleProfile p : loadProfiles(ctx)) {
            if (!p.enabled || (p.daysMask & ALL_DAYS_MASK) == 0) continue;
            long[] se = computeNextStartAndEnd(p, nowMs);
            if (se[0] > 0 && (best == null || se[0] < best.timeMs)) {
                best = new NextTrigger(p, true, se[0]);
            }
            if (se[1] > 0 && (best == null || se[1] < best.timeMs)) {
                best = new NextTrigger(p, false, se[1]);
            }
        }
        return best;
    }

    public static final class NextTrigger {
        public final ScheduleProfile profile;
        public final boolean isStart;
        public final long timeMs;

        NextTrigger(ScheduleProfile profile, boolean isStart, long timeMs) {
            this.profile = profile;
            this.isStart = isStart;
            this.timeMs = timeMs;
        }
    }

    /**
     * Re-schedules all enabled profile alarms and applies active/restore state if needed.
     * When applyImmediateIfActive is true (e.g. triggered from an alarm or boot), active
     * intervals apply right away and inactive sessions restore cleanly.
     */
    public static void syncScheduleAndState(Context ctx, boolean applyRestoreState) {
        rescheduleAll(ctx);
        ScheduleProfile active = findActiveProfile(ctx);
        if (active != null) {
            applyScheduledProfile(ctx, active);
        } else if (applyRestoreState && prefs(ctx).getBoolean(KEY_IN_SESSION, false)) {
            restorePreScheduleState(ctx);
        }
    }

    public static void rescheduleAll(Context ctx) {
        List<ScheduleProfile> profiles = loadProfiles(ctx);
        long nowMs = System.currentTimeMillis();
        for (ScheduleProfile p : profiles) {
            cancelProfileAlarms(ctx, p.id);
            if (!p.enabled || (p.daysMask & ALL_DAYS_MASK) == 0) continue;
            int startMin = p.startHour * 60 + p.startMinute;
            int endMin = p.endHour * 60 + p.endMinute;
            if (startMin == endMin) continue;

            long[] se = computeNextStartAndEnd(p, nowMs);
            if (se[0] > 0) scheduleExact(ctx, p.id, true, se[0]);
            if (se[1] > 0) scheduleExact(ctx, p.id, false, se[1]);
        }
    }

    public static void onAlarmTriggered(Context ctx, int profileId, boolean isStart) {
        Log.i(TAG, "Alarm triggered profileId=" + profileId + " isStart=" + isStart);
        syncScheduleAndState(ctx, true);
    }

    public static boolean toggleManualSilentNow(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return false;
        int cur = am.getRingerMode();
        if (cur == AudioManager.RINGER_MODE_NORMAL) {
            return setRingerModeSafe(ctx, am, AudioManager.RINGER_MODE_SILENT);
        } else {
            return setRingerModeSafe(ctx, am, AudioManager.RINGER_MODE_NORMAL);
        }
    }

    public static String getCurrentRingerLabel(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int r = am.getRingerMode();
                if (r == AudioManager.RINGER_MODE_SILENT) return "🔇 Без звука";
                if (r == AudioManager.RINGER_MODE_VIBRATE) return "📳 Вибрация";
            }
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) {
                return "🌙 Не беспокоить (DND)";
            }
        } catch (Throwable ignored) {}
        return "🔊 Обычный (со звуком)";
    }

    public static String formatTriggerTime(long timeMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        int bit = dayBitFromCalendar(c.get(Calendar.DAY_OF_WEEK));
        return String.format(Locale.US, "%s %02d:%02d",
                DAY_NAMES[bit], c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static void applyScheduledProfile(Context ctx, ScheduleProfile p) {
        SharedPreferences pr = prefs(ctx);
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);

        if (!pr.getBoolean(KEY_IN_SESSION, false)) {
            int curRinger = am != null ? am.getRingerMode() : AudioManager.RINGER_MODE_NORMAL;
            int curFilter = nm != null ? nm.getCurrentInterruptionFilter() : NotificationManager.INTERRUPTION_FILTER_ALL;
            int curMedia = am != null ? am.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
            pr.edit()
                    .putBoolean(KEY_IN_SESSION, true)
                    .putInt(KEY_SAVED_RINGER, curRinger)
                    .putInt(KEY_SAVED_FILTER, curFilter)
                    .putInt(KEY_SAVED_MEDIA_VOL, curMedia)
                    .putBoolean(KEY_MEDIA_MUTED, false)
                    .apply();
        }

        if (p.mode == MODE_DND) {
            if (nm != null && hasPolicyAccess(ctx)) {
                try {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                } catch (Throwable t) {
                    Log.w(TAG, "setInterruptionFilter failed: " + t.getMessage());
                }
            }
        } else if (p.mode == MODE_VIBRATE) {
            if (am != null) {
                setRingerModeSafe(ctx, am, AudioManager.RINGER_MODE_VIBRATE);
            }
        } else {
            if (am != null) {
                setRingerModeSafe(ctx, am, AudioManager.RINGER_MODE_SILENT);
            }
        }

        if (p.muteMedia && am != null) {
            try {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
                pr.edit().putBoolean(KEY_MEDIA_MUTED, true).apply();
            } catch (Throwable t) {
                Log.w(TAG, "Mute media failed: " + t.getMessage());
            }
        }
    }

    private static void restorePreScheduleState(Context ctx) {
        SharedPreferences pr = prefs(ctx);
        int savedRinger = pr.getInt(KEY_SAVED_RINGER, AudioManager.RINGER_MODE_NORMAL);
        int savedFilter = pr.getInt(KEY_SAVED_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL);
        boolean mediaMuted = pr.getBoolean(KEY_MEDIA_MUTED, false);
        int savedMedia = pr.getInt(KEY_SAVED_MEDIA_VOL, -1);

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);

        if (nm != null && hasPolicyAccess(ctx)) {
            try {
                if (nm.getCurrentInterruptionFilter() != savedFilter) {
                    nm.setInterruptionFilter(savedFilter);
                }
            } catch (Throwable ignored) {}
        }
        if (am != null) {
            setRingerModeSafe(ctx, am, savedRinger);
            if (mediaMuted && savedMedia >= 0) {
                try {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, savedMedia, 0);
                } catch (Throwable ignored) {}
            }
        }

        pr.edit()
                .putBoolean(KEY_IN_SESSION, false)
                .putBoolean(KEY_MEDIA_MUTED, false)
                .apply();
    }

    private static boolean setRingerModeSafe(Context ctx, AudioManager am, int targetMode) {
        try {
            if (targetMode == AudioManager.RINGER_MODE_SILENT && !hasPolicyAccess(ctx)) {
                tryGrantPermissionsViaShell(ctx);
            }
            am.setRingerMode(targetMode);
            // When returning to NORMAL, ensure DND wasn't left active on Android 14+
            if (targetMode == AudioManager.RINGER_MODE_NORMAL && hasPolicyAccess(ctx)) {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
                }
            }
            return am.getRingerMode() == targetMode;
        } catch (Throwable t) {
            Log.w(TAG, "setRingerModeSafe(" + targetMode + ") failed: " + t.getMessage());
            return false;
        }
    }

    private static long[] computeNextStartAndEnd(ScheduleProfile p, long nowMs) {
        int startMin = p.startHour * 60 + p.startMinute;
        int endMin = p.endHour * 60 + p.endMinute;
        boolean overnight = endMin <= startMin;

        long nextStart = -1L;
        long nextEnd = -1L;

        Calendar base = Calendar.getInstance();
        base.setTimeInMillis(nowMs);
        base.set(Calendar.SECOND, 0);
        base.set(Calendar.MILLISECOND, 0);

        for (int offset = -1; offset <= 7; offset++) {
            Calendar startCal = (Calendar) base.clone();
            startCal.add(Calendar.DAY_OF_YEAR, offset);
            int bit = dayBitFromCalendar(startCal.get(Calendar.DAY_OF_WEEK));
            if (!isDayEnabled(p, bit)) continue;

            startCal.set(Calendar.HOUR_OF_DAY, p.startHour);
            startCal.set(Calendar.MINUTE, p.startMinute);
            long sMs = startCal.getTimeInMillis();
            if (sMs > nowMs && (nextStart < 0 || sMs < nextStart)) {
                nextStart = sMs;
            }

            Calendar endCal = (Calendar) base.clone();
            endCal.add(Calendar.DAY_OF_YEAR, overnight ? offset + 1 : offset);
            endCal.set(Calendar.HOUR_OF_DAY, p.endHour);
            endCal.set(Calendar.MINUTE, p.endMinute);
            long eMs = endCal.getTimeInMillis();
            if (eMs > nowMs && (nextEnd < 0 || eMs < nextEnd)) {
                nextEnd = eMs;
            }
        }
        return new long[]{nextStart, nextEnd};
    }

    private static void scheduleExact(Context ctx, int profileId, boolean isStart, long triggerAtMs) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = buildAlarmIntent(ctx, profileId, isStart);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            }
        } catch (SecurityException se) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } catch (Throwable ignored) {}
        }
    }

    private static void cancelProfileAlarms(Context ctx, int profileId) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        try {
            am.cancel(buildAlarmIntent(ctx, profileId, true));
            am.cancel(buildAlarmIntent(ctx, profileId, false));
        } catch (Throwable ignored) {}
    }

    private static PendingIntent buildAlarmIntent(Context ctx, int profileId, boolean isStart) {
        Intent i = new Intent(ctx, SilentScheduleReceiver.class);
        i.setAction(SilentScheduleReceiver.ACTION_TRIGGER);
        i.putExtra(SilentScheduleReceiver.EXTRA_PROFILE_ID, profileId);
        i.putExtra(SilentScheduleReceiver.EXTRA_IS_START, isStart);
        int reqCode = profileId * 2 + (isStart ? 0 : 1) + 50000;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(ctx, reqCode, i, flags);
    }

    private static boolean isDayEnabled(ScheduleProfile p, int dayBit) {
        return (p.daysMask & (1 << dayBit)) != 0;
    }

    private static int dayBitFromCalendar(int calDayOfWeek) {
        switch (calDayOfWeek) {
            case Calendar.MONDAY:    return 0;
            case Calendar.TUESDAY:   return 1;
            case Calendar.WEDNESDAY: return 2;
            case Calendar.THURSDAY:  return 3;
            case Calendar.FRIDAY:    return 4;
            case Calendar.SATURDAY:  return 5;
            case Calendar.SUNDAY:    return 6;
            default:                 return 0;
        }
    }

    private SilentScheduleHelper() {}
}
