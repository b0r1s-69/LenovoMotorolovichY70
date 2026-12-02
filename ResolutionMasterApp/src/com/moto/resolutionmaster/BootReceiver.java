package com.moto.resolutionmaster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            try {
                if (NetworkSpeedHelper.isEnabled(context) && NetworkSpeedHelper.isAutoStartEnabled(context)) {
                    NetworkSpeedHelper.setEnabled(context, true);
                }
                if (AodTimeoutHelper.isEnabled(context)) {
                    AodTimeoutHelper.setEnabled(context, true);
                }
                if (TouchRateHelper.getDesiredMode(context) != TouchRateHelper.MODE_STOCK
                        && TouchRateHelper.isAutoReapplyEnabled(context)) {
                    final Context appCtx = context.getApplicationContext();
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (ShellHelper.isRootAvailable()) {
                                TouchRateHelper.reapplyIfNeeded(appCtx);
                                TouchRateService.start(appCtx);
                            }
                        }
                    }).start();
                }
                if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                        && ImsTunerHelper.isAutoBootEnabled(context)
                        && ImsTunerHelper.countEnabledSims(context) > 0) {
                    // Never block BroadcastReceiver (goAsync/am instrument can cause 10-60s ANR).
                    // Schedule deferred JobService; it waits safely for Shizuku/Root in background.
                    ImsBootJobService.schedule(context.getApplicationContext(), 5_000L);
                }
                SilentScheduleHelper.rescheduleAll(context.getApplicationContext());
            } catch (Throwable t) {
                Log.w(TAG, "Auto-start NetworkSpeed failed: " + t.getMessage());
            }
        } else if (Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            SilentScheduleHelper.rescheduleAll(context.getApplicationContext());
        }
    }
}
