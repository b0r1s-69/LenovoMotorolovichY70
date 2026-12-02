package com.moto.resolutionmaster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Receives exact schedule alarms for {@link SilentScheduleHelper}.
 */
public class SilentScheduleReceiver extends BroadcastReceiver {

    public static final String ACTION_TRIGGER = "com.moto.resolutionmaster.ACTION_SILENT_SCHEDULE";
    public static final String EXTRA_PROFILE_ID = "profile_id";
    public static final String EXTRA_IS_START = "is_start";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (ACTION_TRIGGER.equals(action)) {
            int profileId = intent.getIntExtra(EXTRA_PROFILE_ID, -1);
            boolean isStart = intent.getBooleanExtra(EXTRA_IS_START, true);
            SilentScheduleHelper.onAlarmTriggered(context.getApplicationContext(), profileId, isStart);
        } else if ("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(action)) {
            SilentScheduleHelper.rescheduleAll(context.getApplicationContext());
        }
    }
}
