package com.moto.resolutionmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TouchRateHelper {

    private static final String TAG = "TouchRateHelper";
    private static final String PREF_NAME = "touch_rate_prefs";
    private static final String KEY_DESIRED_MODE = "key_desired_swipe_mode";
    private static final String KEY_AUTO_REAPPLY = "key_auto_reapply_screen_on";

    public static final String NODE_SWIPE_RESPONSIVENESS = "/sys/class/touchscreen/primary/swipe_responsiveness";
    public static final String NODE_INTERPOLATION = "/sys/class/touchscreen/primary/interpolation";

    public static final int MODE_STOCK = 0;      // ~130 Hz
    public static final int MODE_HIGH_300 = 4;   // 3 -> 4 (~300-315 Hz)
    public static final int MODE_MAX_5 = 5;      // 3 -> 5 (0e 9d 02, ~300-315 Hz)

    private static final Pattern TS_PATTERN = Pattern.compile("\\[\\s*(\\d+)\\.(\\d+)\\]");
    private static final Pattern FINGER_X_PATTERN = Pattern.compile("ABS_MT_POSITION_X|\\b0003\\s+0035\\b");

    public static class ProbeStatus {
        public boolean hasRoot = false;
        public boolean swipeNodeExists = false;
        public boolean interpNodeExists = false;
        public String swipeValue = "?";
        public String interpValue = "?";
        public String radioProp = "?";
        public int desiredMode = MODE_STOCK;
        public boolean autoReapply = true;
    }

    public static class ApplyResult {
        public final boolean success;
        public final String readbackValue;
        public final String message;

        public ApplyResult(boolean success, String readbackValue, String message) {
            this.success = success;
            this.readbackValue = readbackValue;
            this.message = message;
        }
    }

    public static int getDesiredMode(Context context) {
        if (context == null) return MODE_STOCK;
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_DESIRED_MODE, MODE_STOCK);
    }

    public static void setDesiredMode(Context context, int mode) {
        if (context == null) return;
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putInt(KEY_DESIRED_MODE, mode).apply();
    }

    public static boolean isAutoReapplyEnabled(Context context) {
        if (context == null) return true;
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_REAPPLY, true);
    }

    public static void setAutoReapplyEnabled(Context context, boolean enable) {
        if (context == null) return;
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_AUTO_REAPPLY, enable).apply();
        if (!enable) {
            TouchRateService.stop(context);
        } else if (getDesiredMode(context) != MODE_STOCK && ShellHelper.isRootAvailable()) {
            TouchRateService.start(context);
        }
    }

    public static String getModeLabel(int mode) {
        if (mode == MODE_HIGH_300) return "300+ Гц (3 → 4)";
        if (mode == MODE_MAX_5) return "Макс. (3 → 5)";
        return "Сток ~130 Гц (0)";
    }

    public static ProbeStatus probe(Context context) {
        ProbeStatus st = new ProbeStatus();
        st.desiredMode = getDesiredMode(context);
        st.autoReapply = isAutoReapplyEnabled(context);
        st.hasRoot = ShellHelper.isRootAvailable();

        if (!st.hasRoot) {
            return st;
        }

        String cmd = "echo SW_EX=$([ -e " + NODE_SWIPE_RESPONSIVENESS + " ] && echo 1 || echo 0); " +
                     "echo IN_EX=$([ -e " + NODE_INTERPOLATION + " ] && echo 1 || echo 0); " +
                     "echo SW_VAL=$(cat " + NODE_SWIPE_RESPONSIVENESS + " 2>/dev/null); " +
                     "echo IN_VAL=$(cat " + NODE_INTERPOLATION + " 2>/dev/null); " +
                     "echo RADIO=$(getprop ro.boot.radio 2>/dev/null)";
        String out = ShellHelper.runCommandWithOutput(context, cmd);
        if (out != null) {
            for (String line : out.split("\n")) {
                line = line.trim();
                if (line.startsWith("SW_EX=")) st.swipeNodeExists = "1".equals(line.substring(6).trim());
                else if (line.startsWith("IN_EX=")) st.interpNodeExists = "1".equals(line.substring(6).trim());
                else if (line.startsWith("SW_VAL=")) {
                    String v = line.substring(7).trim();
                    if (!v.isEmpty()) st.swipeValue = v;
                } else if (line.startsWith("IN_VAL=")) {
                    String v = line.substring(7).trim();
                    if (!v.isEmpty()) st.interpValue = v;
                } else if (line.startsWith("RADIO=")) {
                    String v = line.substring(6).trim();
                    if (!v.isEmpty()) st.radioProp = v;
                }
            }
        }
        return st;
    }

    public static synchronized ApplyResult applyMode(Context context, int mode, boolean savePreference) {
        if (context == null) {
            return new ApplyResult(false, "?", "Нет контекста");
        }
        if (!ShellHelper.isRootAvailable()) {
            return new ApplyResult(false, "?",
                "Требуется Root (узел 0660 system:system закрыт для Shizuku UID 2000)");
        }

        String existsOut = ShellHelper.runCommandWithOutput(context,
            "[ -e " + NODE_SWIPE_RESPONSIVENESS + " ] && echo OK");
        if (existsOut == null || !existsOut.contains("OK")) {
            return new ApplyResult(false, "нет узла",
                "Узел " + NODE_SWIPE_RESPONSIVENESS + " не найден на данном ядре");
        }

        if (mode == MODE_STOCK) {
            String out = ShellHelper.runCommandWithOutput(context,
                "echo 0 > " + NODE_SWIPE_RESPONSIVENESS + "; cat " + NODE_SWIPE_RESPONSIVENESS);
            String val = out != null ? out.trim() : "?";
            boolean ok = "0".equals(val);
            if (savePreference) {
                setDesiredMode(context, MODE_STOCK);
                TouchRateService.stop(context);
            }
            return new ApplyResult(ok, val, ok
                ? "Сброшено в сток ~130 Гц (swipe_responsiveness = 0)"
                : ("Ответ узла: " + val));
        }

        // Driver guards against duplicate writes ("value = 4 is same") and resets on screen off
        // while keeping the cached value 4 in RAM. Writing 3 -> target forces a hardware reload.
        String cmd = "echo 3 > " + NODE_SWIPE_RESPONSIVENESS + "; sleep 0.3; " +
                     "echo " + mode + " > " + NODE_SWIPE_RESPONSIVENESS + "; cat " + NODE_SWIPE_RESPONSIVENESS;
        String out = ShellHelper.runCommandWithOutput(context, cmd);
        String val = out != null ? out.trim() : "?";
        if (!String.valueOf(mode).equals(val)) {
            cmd = "echo 3 > " + NODE_SWIPE_RESPONSIVENESS + "; sleep 1; " +
                  "echo " + mode + " > " + NODE_SWIPE_RESPONSIVENESS + "; cat " + NODE_SWIPE_RESPONSIVENESS;
            out = ShellHelper.runCommandWithOutput(context, cmd);
            val = out != null ? out.trim() : "?";
        }

        boolean ok = String.valueOf(mode).equals(val);
        if (savePreference && ok) {
            setDesiredMode(context, mode);
            if (isAutoReapplyEnabled(context)) {
                TouchRateService.start(context);
            }
        }
        Log.i(TAG, "applyMode(" + mode + ") -> readback=" + val);
        return new ApplyResult(ok, val, ok
            ? ("Активирован режим " + getModeLabel(mode) + " (swipe_responsiveness = " + val + ")")
            : ("Не удалось подтвердить режим, ответ: " + val));
    }

    public static void reapplyIfNeeded(Context context) {
        if (context == null) return;
        int desired = getDesiredMode(context);
        if (desired == MODE_STOCK) return;
        if (!ShellHelper.isRootAvailable()) return;
        applyMode(context, desired, false);
    }

    public static String readTouchDmesg(Context context) {
        if (!ShellHelper.isRootAvailable()) {
            return "Для чтения dmesg требуется Root.";
        }
        String out = ShellHelper.runCommandWithOutput(context,
            "dmesg | grep -iE 'goodix|swipe|REPORT_RATE|touchscreen' | tail -n 30");
        if (out == null || out.trim().isEmpty()) {
            return "Записей драйвера тачскрина в dmesg не найдено.";
        }
        return out.trim();
    }

    public static String measureGetevent5Sec(Context context) {
        if (!ShellHelper.isRootAvailable() && !ShellHelper.isShizukuPermissionGranted()) {
            return "Для чтения /dev/input/event* через getevent требуется Shizuku или Root.";
        }

        String lpOut = ShellHelper.runCommandWithOutput(context, "getevent -lp 2>&1");
        String bestDev = findGoodixInputDevice(lpOut);
        if (bestDev == null) {
            return "Goodix touchscreen input-устройство не найдено в getevent -lp.";
        }

        String cmd = "if command -v timeout >/dev/null 2>&1; then timeout 5 getevent -tl " + bestDev + " 2>&1; " +
                     "else getevent -tl -c 1000 " + bestDev + " 2>&1; fi";
        String raw = ShellHelper.runCommandWithOutput(context, cmd);
        if (raw == null || raw.trim().isEmpty()) {
            return "Устройство: " + bestDev + "\nНет событий за 5 сек (водите пальцем по экрану во время замера).";
        }
        if (raw.contains("Permission denied") || raw.contains("could not open")) {
            return "Нет доступа к " + bestDev + " (на этой прошивке для getevent нужен Root):\n" + raw.trim();
        }

        List<Double> timestamps = new ArrayList<>();
        for (String line : raw.split("\n")) {
            if (!FINGER_X_PATTERN.matcher(line).find()) continue;
            Matcher m = TS_PATTERN.matcher(line);
            if (!m.find()) continue;
            try {
                double ts = Double.parseDouble(m.group(1)) + Double.parseDouble("0." + m.group(2));
                timestamps.add(ts);
            } catch (Throwable ignored) {}
        }

        if (timestamps.size() < 5) {
            return String.format(Locale.US,
                "Устройство: %s\nНедостаточно событий касания (%d). Ведите одним пальцем без отрыва 5 сек.",
                bestDev, timestamps.size());
        }

        double span = timestamps.get(timestamps.size() - 1) - timestamps.get(0);
        double hz = span > 0 ? (timestamps.size() - 1) / span : 0;
        double[] deltasMs = new double[timestamps.size() - 1];
        for (int i = 0; i < deltasMs.length; i++) {
            deltasMs[i] = (timestamps.get(i + 1) - timestamps.get(i)) * 1000.0;
        }
        Arrays.sort(deltasMs);
        double medMs = deltasMs[deltasMs.length / 2];
        double minMs = deltasMs[0];
        double maxMs = deltasMs[deltasMs.length - 1];

        return String.format(Locale.US,
            "Устройство: %s\nСобытий X: %d за %.2f с\nСредний отклик: %.1f Гц\nИнтервал (мин / медиана / макс): %.2f / %.2f / %.2f мс",
            bestDev, timestamps.size(), span, hz, minMs, medMs, maxMs);
    }

    private static String findGoodixInputDevice(String lpOut) {
        if (lpOut == null) return null;
        String cur = null;
        String dev = null;
        String best = null;
        String firstMt = null;
        for (String line : lpOut.split("\n")) {
            int idx = line.indexOf("/dev/input/event");
            if (idx >= 0) {
                cur = line.substring(idx).replace(":", "").trim();
            }
            if (line.contains("name:")) {
                int q1 = line.indexOf('"');
                int q2 = line.lastIndexOf('"');
                String n = (q1 >= 0 && q2 > q1) ? line.substring(q1 + 1, q2).toLowerCase(Locale.US) : "";
                dev = (n.contains("gdix") || n.contains("goodix") || n.contains("touch")) ? cur : null;
            }
            if (line.contains("ABS_MT_POSITION_X")) {
                if (firstMt == null && cur != null) firstMt = cur;
                if (dev != null) best = dev;
            }
        }
        return best != null ? best : firstMt;
    }
}
