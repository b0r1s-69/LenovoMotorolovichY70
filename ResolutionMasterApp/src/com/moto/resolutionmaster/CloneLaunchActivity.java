package com.moto.resolutionmaster;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.List;

/**
 * Lightweight invisible trampoline Activity started by pinned Home Screen shortcuts
 * for cloned apps (android.os.usertype.profile.CLONE).
 */
public class CloneLaunchActivity extends Activity {

    public static final String ACTION_LAUNCH_CLONE = "com.moto.resolutionmaster.LAUNCH_CLONE";
    public static final String EXTRA_PKG = "clone_pkg";
    public static final String EXTRA_USER_ID = "clone_user_id";
    public static final String EXTRA_LABEL = "clone_label";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        String pkg = intent != null ? intent.getStringExtra(EXTRA_PKG) : null;
        int uid = intent != null ? intent.getIntExtra(EXTRA_USER_ID, -1) : -1;

        if ((pkg == null || pkg.isEmpty() || uid <= 0) && intent != null && intent.getData() != null) {
            Uri data = intent.getData();
            List<String> segs = data.getPathSegments();
            if (segs != null && segs.size() >= 2) {
                try {
                    uid = Integer.parseInt(segs.get(0));
                    pkg = segs.get(1);
                } catch (Throwable ignored) {}
            }
        }

        if (pkg == null || pkg.trim().isEmpty() || uid <= 0) {
            Toast.makeText(this, "Некорректный ярлык клона", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        final String targetPkg = pkg.trim();
        final int targetUid = uid;

        new Thread(new Runnable() {
            @Override
            public void run() {
                // Wait briefly on cold process start for Shizuku binder to connect
                for (int i = 0; i < 15; i++) {
                    if (ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable()) {
                        break;
                    }
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }

                if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
                    showToastAndFinish("Для запуска клона включите Shizuku в LenovoMotorolovichY70");
                    return;
                }

                final AppCloneHelper.CloneResult res = AppCloneHelper.launchClone(
                    CloneLaunchActivity.this, targetPkg, targetUid);
                if (!res.success) {
                    showToastAndFinish(res.message);
                } else {
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            finish();
                        }
                    });
                }
            }
        }).start();
    }

    private void showToastAndFinish(final String msg) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }
}
