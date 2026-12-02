package com.moto.resolutionmaster;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

/**
 * Deferred boot worker so IMS / CarrierConfig reapplies cleanly even when
 * Shizuku Wireless Debugging initializes 20-45 seconds after BOOT_COMPLETED.
 */
public class ImsBootJobService extends JobService {

    private static final String TAG = "ImsTuner";
    private static final int JOB_ID = 7104;

    public static void schedule(Context ctx, long minLatencyMs) {
        if (!ImsTunerHelper.isAutoBootEnabled(ctx) || ImsTunerHelper.countEnabledSims(ctx) == 0) {
            return;
        }
        try {
            JobScheduler js = ctx.getSystemService(JobScheduler.class);
            if (js == null) return;
            JobInfo info = new JobInfo.Builder(JOB_ID, new ComponentName(ctx, ImsBootJobService.class))
                    .setMinimumLatency(minLatencyMs)
                    .setOverrideDeadline(minLatencyMs + 45_000L)
                    .build();
            js.schedule(info);
            Log.i(TAG, "Scheduled ImsBootJobService in " + (minLatencyMs / 1000L) + "s");
        } catch (Throwable t) {
            Log.w(TAG, "Failed to schedule ImsBootJobService: " + t.getMessage());
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean applied = false;
                try {
                    for (int i = 0; i < 12; i++) {
                        if (ImsTunerHelper.hasPrivilege()) {
                            ImsTunerHelper.ActionResult res = ImsTunerHelper.reapplyOnBootSync(ImsBootJobService.this);
                            Log.i(TAG, "Boot reapply result ok=" + (res != null && res.ok)
                                    + " payload=" + (res != null ? res.payload : "null")
                                    + " err=" + (res != null ? res.error : "null"));
                            applied = (res != null && res.ok);
                            break;
                        }
                        try { Thread.sleep(5000L); } catch (InterruptedException ignored) { break; }
                    }
                    if (!applied) {
                        Log.w(TAG, "Boot reapply skipped: Shizuku/Root unavailable within wait window");
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Boot reapply job failed: " + t.getMessage());
                } finally {
                    jobFinished(params, false);
                }
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
