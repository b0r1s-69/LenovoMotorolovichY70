package com.moto.resolutionmaster;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AppCloneHelper {

    private static final String TAG = "AppCloneHelper";
    private static final String USER_TYPE_CLONE = "android.os.usertype.profile.CLONE";

    public static class CloneAppItem {
        public final String packageName;
        public final String label;
        public final Drawable icon;
        public final boolean isSystemApp;
        public int cloneUserId; // -1 if not cloned

        public CloneAppItem(String packageName, String label, Drawable icon, boolean isSystemApp, int cloneUserId) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
            this.isSystemApp = isSystemApp;
            this.cloneUserId = cloneUserId;
        }
    }

    public static class CloneResult {
        public final boolean success;
        public final int cloneUserId;
        public final String message;

        public CloneResult(boolean success, int cloneUserId, String message) {
            this.success = success;
            this.cloneUserId = cloneUserId;
            this.message = message;
        }
    }

    /**
     * Returns all user IDs whose user type is android.os.usertype.profile.CLONE.
     */
    public static List<Integer> getCloneUserIds(Context context) {
        List<Integer> ids = new ArrayList<>();
        String out = ShellHelper.runCommandWithOutput(context, "dumpsys user");
        if (out == null || out.isEmpty()) return ids;

        int currentUserId = -1;
        Pattern userPat = Pattern.compile("UserInfo\\{(\\d+):[^}]+\\}");
        for (String raw : out.split("\n")) {
            String tr = raw.trim();
            if (tr.startsWith("UserInfo{")) {
                currentUserId = -1;
                Matcher m = userPat.matcher(tr);
                if (m.find()) {
                    try {
                        currentUserId = Integer.parseInt(m.group(1));
                    } catch (Throwable ignored) {}
                }
            } else if (tr.startsWith("Type:")) {
                if (currentUserId > 0 && ("Type: " + USER_TYPE_CLONE).equals(tr)) {
                    if (!ids.contains(currentUserId)) {
                        ids.add(currentUserId);
                    }
                }
                currentUserId = -1;
            }
        }
        return ids;
    }

    /**
     * Maps packageName -> cloneUserId for packages currently installed in any CLONE profile.
     */
    public static Map<String, Integer> getClonedPackagesMap(Context context) {
        Map<String, Integer> map = new HashMap<>();
        List<Integer> cloneIds = getCloneUserIds(context);
        if (cloneIds.isEmpty()) return map;

        Set<Integer> cloneSet = new HashSet<>(cloneIds);
        String out = ShellHelper.runCommandWithOutput(context,
            "dumpsys package | grep -E 'Package \\[|User [0-9]+:'");
        if (out == null || out.isEmpty()) return map;

        String curPkg = null;
        Pattern pkgPat = Pattern.compile("Package \\[([^\\]]+)\\]");
        Pattern usrPat = Pattern.compile("User (\\d+):.*installed=true");
        for (String line : out.split("\n")) {
            Matcher mp = pkgPat.matcher(line);
            if (mp.find()) {
                curPkg = mp.group(1);
                continue;
            }
            if (curPkg != null) {
                Matcher mu = usrPat.matcher(line);
                if (mu.find()) {
                    try {
                        int uid = Integer.parseInt(mu.group(1));
                        if (cloneSet.contains(uid)) {
                            map.put(curPkg, uid);
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        return map;
    }

    public static List<CloneAppItem> loadApps(Context context, boolean includeSystem) {
        List<CloneAppItem> items = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        Map<String, Integer> clonedMap = getClonedPackagesMap(context);

        List<PackageInfo> pkgs = pm.getInstalledPackages(0);
        String selfPkg = context.getPackageName();
        for (PackageInfo pi : pkgs) {
            if (pi == null || pi.applicationInfo == null) continue;
            String pkg = pi.packageName;
            if (selfPkg.equals(pkg)) continue;

            boolean isSys = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (isSys && !includeSystem) continue;

            if (pm.getLaunchIntentForPackage(pkg) == null) continue;

            String label = pkg;
            try {
                CharSequence cs = pm.getApplicationLabel(pi.applicationInfo);
                if (cs != null && cs.length() > 0) label = cs.toString();
            } catch (Throwable ignored) {}

            Drawable icon = null;
            try {
                icon = pm.getApplicationIcon(pi.applicationInfo);
            } catch (Throwable ignored) {}

            Integer cid = clonedMap.get(pkg);
            items.add(new CloneAppItem(pkg, label, icon, isSys, cid != null ? cid : -1));
        }

        Collections.sort(items, new Comparator<CloneAppItem>() {
            @Override
            public int compare(CloneAppItem a, CloneAppItem b) {
                boolean ac = a.cloneUserId > 0;
                boolean bc = b.cloneUserId > 0;
                if (ac != bc) return ac ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return items;
    }

    private static int getOrCreateCloneUserId(Context context) {
        List<Integer> existing = getCloneUserIds(context);
        if (!existing.isEmpty()) {
            int uid = existing.get(0);
            ShellHelper.runCommand(context, "am start-user -w " + uid);
            return uid;
        }
        String createOut = ShellHelper.runCommandWithOutput(context,
            "pm create-user --profileOf 0 --user-type " + USER_TYPE_CLONE + " CloneApps");
        if (createOut != null) {
            Matcher m = Pattern.compile("created user id (\\d+)").matcher(createOut);
            if (m.find()) {
                int uid = Integer.parseInt(m.group(1));
                ShellHelper.runCommand(context,
                    "am start-user -w " + uid + "; settings put secure --user " + uid + " user_setup_complete 1");
                return uid;
            }
        }
        Log.w(TAG, "Failed to create CLONE user: " + createOut);
        return -1;
    }

    public static CloneResult addClone(Context context, String packageName, String label) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return new CloneResult(false, -1, "Не указан пакет");
        }
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            return new CloneResult(false, -1, "Требуется Shizuku или Root");
        }

        int cloneUid = getOrCreateCloneUserId(context);
        if (cloneUid <= 0) {
            return new CloneResult(false, -1, "Не удалось создать профиль Clone (проверьте права Shizuku)");
        }

        String safePkg = packageName.replaceAll("[^a-zA-Z0-9._-]", "");
        String instOut = ShellHelper.runCommandWithOutput(context,
            "pm install-existing --user " + cloneUid + " " + safePkg);
        if (instOut != null && (instOut.contains("installed for user") || instOut.contains("Success"))) {
            return new CloneResult(true, cloneUid, "Клон создан (Профиль #" + cloneUid + ") ✓");
        }
        return new CloneResult(false, -1,
            "Ошибка установки клона: " + (instOut != null ? instOut.trim() : "нет ответа"));
    }

    public static CloneResult removeClone(Context context, String packageName, int cloneUserId) {
        if (packageName == null || cloneUserId <= 0) {
            return new CloneResult(false, -1, "Неверные параметры");
        }
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            return new CloneResult(false, -1, "Требуется Shizuku или Root");
        }

        String safePkg = packageName.replaceAll("[^a-zA-Z0-9._-]", "");
        String out = ShellHelper.runCommandWithOutput(context,
            "pm uninstall --user " + cloneUserId + " " + safePkg);
        if (out != null && out.contains("Success")) {
            // If no user-cloned apps remain in this CLONE profile, remove the empty profile too
            // so cloned system packages (Play Store, Gboard, Moto Actions) don't stay in RAM.
            String rem = ShellHelper.runCommandWithOutput(context,
                "pm list packages --user " + cloneUserId + " -3");
            boolean empty = rem == null || !rem.contains("package:");
            if (empty) {
                CloneResult profRes = removeCloneProfile(context, cloneUserId);
                if (profRes.success) {
                    return new CloneResult(true, -1,
                        "Клон удалён ✓ Профиль #" + cloneUserId + " (и системные копии) удалён");
                }
            }
            return new CloneResult(true, -1, "Клон удалён ✓");
        }
        return new CloneResult(false, -1,
            "Не удалось удалить клон: " + (out != null ? out.trim() : "нет ответа"));
    }

    public static CloneResult removeCloneProfile(Context context, int cloneUserId) {
        if (context == null || cloneUserId <= 0) {
            return new CloneResult(false, -1, "Неверный профиль");
        }
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            return new CloneResult(false, -1, "Требуется Shizuku или Root");
        }
        ShellHelper.runCommandWithOutput(context,
            "am stop-user -f " + cloneUserId + "; pm remove-user " + cloneUserId);
        List<Integer> remaining = getCloneUserIds(context);
        if (!remaining.contains(cloneUserId)) {
            return new CloneResult(true, -1,
                "Профиль клона #" + cloneUserId + " и все его системные копии удалены ✓");
        }
        return new CloneResult(false, cloneUserId,
            "Не удалось полностью удалить профиль #" + cloneUserId);
    }

    public static CloneResult removeAllCloneProfiles(Context context) {
        List<Integer> ids = getCloneUserIds(context);
        if (ids.isEmpty()) {
            return new CloneResult(true, -1, "Активных профилей клона нет");
        }
        int removed = 0;
        for (int uid : ids) {
            if (removeCloneProfile(context, uid).success) {
                removed++;
            }
        }
        List<Integer> left = getCloneUserIds(context);
        if (left.isEmpty()) {
            return new CloneResult(true, -1,
                "Удалено профилей: " + removed + " ✓ Системные копии очищены");
        }
        return new CloneResult(false, left.get(0),
            "Удалено " + removed + ", остались профили: " + left);
    }

    public static CloneResult launchClone(Context context, String packageName, int cloneUserId) {
        if (context == null || packageName == null || packageName.trim().isEmpty() || cloneUserId <= 0) {
            return new CloneResult(false, cloneUserId, "Неверные параметры запуска");
        }
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            return new CloneResult(false, cloneUserId, "Требуется Shizuku или Root");
        }

        String safePkg = packageName.replaceAll("[^a-zA-Z0-9._-]", "");
        String compStr = null;
        try {
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(safePkg);
            if (launch != null && launch.getComponent() != null) {
                ComponentName cn = launch.getComponent();
                compStr = cn.flattenToShortString();
            }
        } catch (Throwable ignored) {}

        if (compStr == null || compStr.isEmpty()) {
            String resolved = ShellHelper.runCommandWithOutput(context,
                "cmd package resolve-activity --brief --user " + cloneUserId
                    + " -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + safePkg);
            if (resolved != null) {
                for (String line : resolved.split("\n")) {
                    String tr = line.trim();
                    if (tr.contains("/") && !tr.startsWith("priority=")) {
                        compStr = tr;
                    }
                }
            }
        }

        String startCmd = "am start-user -w " + cloneUserId + "; ";
        if (compStr != null && !compStr.isEmpty()) {
            startCmd += "am start --user " + cloneUserId
                + " -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n " + compStr;
        } else {
            startCmd += "am start --user " + cloneUserId
                + " -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p " + safePkg;
        }

        String out = ShellHelper.runCommandWithOutput(context, startCmd);
        if (out != null && out.contains("Error:")) {
            return new CloneResult(false, cloneUserId, "Ошибка запуска клона: " + out.trim());
        }
        return new CloneResult(true, cloneUserId, "Клон запущен (Профиль #" + cloneUserId + ") ✓");
    }

    public static CloneResult pinCloneShortcut(Context context, String packageName, String label, int cloneUserId) {
        if (context == null || packageName == null || cloneUserId <= 0) {
            return new CloneResult(false, cloneUserId, "Неверные параметры ярлыка");
        }
        try {
            ShortcutManager sm = context.getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                return new CloneResult(false, cloneUserId,
                    "Текущий лаунчер не поддерживает автоматическое закрепление ярлыков — запускайте клон из этого списка");
            }

            String safePkg = packageName.replaceAll("[^a-zA-Z0-9._-]", "");
            String appLabel = (label != null && !label.trim().isEmpty()) ? label.trim() : safePkg;

            Drawable appIcon = null;
            try {
                appIcon = context.getPackageManager().getApplicationIcon(safePkg);
            } catch (Throwable ignored) {}
            Bitmap bmp = createBadgedCloneBitmap(appIcon);

            Intent launchIntent = new Intent(context, CloneLaunchActivity.class);
            launchIntent.setAction(CloneLaunchActivity.ACTION_LAUNCH_CLONE);
            launchIntent.setData(Uri.parse("clone://launch/" + cloneUserId + "/" + safePkg));
            launchIntent.putExtra(CloneLaunchActivity.EXTRA_PKG, safePkg);
            launchIntent.putExtra(CloneLaunchActivity.EXTRA_USER_ID, cloneUserId);
            launchIntent.putExtra(CloneLaunchActivity.EXTRA_LABEL, appLabel);

            String shortcutId = "clone_" + cloneUserId + "_" + safePkg;
            ShortcutInfo info = new ShortcutInfo.Builder(context, shortcutId)
                .setShortLabel(appLabel + " (Клон)")
                .setLongLabel(appLabel + " • Клон #" + cloneUserId)
                .setIcon(Icon.createWithBitmap(bmp))
                .setIntent(launchIntent)
                .build();

            boolean requested = sm.requestPinShortcut(info, null);
            if (requested) {
                return new CloneResult(true, cloneUserId,
                    "Подтвердите «Добавить» — ярлык «" + appLabel + " (Клон)» появится на рабочем столе");
            }
            return new CloneResult(false, cloneUserId, "Лаунчер отклонил запрос создания ярлыка");
        } catch (Throwable t) {
            Log.e(TAG, "pinCloneShortcut failed", t);
            return new CloneResult(false, cloneUserId, "Ошибка создания ярлыка: " + t.getMessage());
        }
    }

    private static Bitmap createBadgedCloneBitmap(Drawable appIcon) {
        int size = 192;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        if (appIcon != null) {
            appIcon.setBounds(8, 8, size - 8, size - 8);
            appIcon.draw(canvas);
        } else {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(0xFF1F2937);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 8, bg);
        }

        // Draw crisp emerald Clone badge ("x2") at bottom-right corner
        float cx = size * 0.78f;
        float cy = size * 0.78f;
        float r = size * 0.20f;

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, r + 4f, borderPaint);

        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgePaint.setColor(0xFF10B981);
        canvas.drawCircle(cx, cy, r, badgePaint);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(r * 1.05f);
        textPaint.setFakeBoldText(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText("×2", cx, textY, textPaint);

        return bmp;
    }
}
