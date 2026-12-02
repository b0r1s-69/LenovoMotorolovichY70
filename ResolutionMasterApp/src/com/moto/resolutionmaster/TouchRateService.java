package com.moto.resolutionmaster;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

public class TouchRateService extends Service {

    private static final String TAG = "TouchRateService";
    private static final String CHANNEL_ID = "touch_rate_channel";
    private static final int NOTIF_ID = 2004;

    private static boolean sRunning = false;

    private Handler mHandler;
    private boolean mIsReceiverRegistered = false;

    public static boolean isRunning() {
        return sRunning;
    }

    public static void start(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, TouchRateService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable t) {
            try { context.startService(intent); } catch (Throwable ignored) {}
        }
    }

    public static void stop(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, TouchRateService.class);
        try { context.stopService(intent); } catch (Throwable ignored) {}
    }

    private final Runnable mReapplyRunnable = new Runnable() {
        @Override
        public void run() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    TouchRateHelper.reapplyIfNeeded(TouchRateService.this);
                }
            }).start();
        }
    };

    private final BroadcastReceiver mScreenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
                if (TouchRateHelper.getDesiredMode(context) != TouchRateHelper.MODE_STOCK
                        && TouchRateHelper.isAutoReapplyEnabled(context)) {
                    mHandler.removeCallbacks(mReapplyRunnable);
                    // Wait 350ms so the touch IC finishes waking up before sending 3 -> target
                    mHandler.postDelayed(mReapplyRunnable, 350L);
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        sRunning = true;
        mHandler = new Handler(Looper.getMainLooper());
        createNotificationChannel();
        startForegroundNotification();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(mScreenReceiver, filter);
        mIsReceiverRegistered = true;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Отклик сенсора 300+ Гц",
                NotificationManager.IMPORTANCE_MIN
            );
            channel.setDescription("Автовосстановление частоты опроса тача после пробуждения экрана");
            channel.enableVibration(false);
            channel.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private void startForegroundNotification() {
        try {
            Intent appIntent = new Intent(this, TouchRateActivity.class);
            PendingIntent pi = PendingIntent.getActivity(
                this, 0, appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
            );
            Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

            int desired = TouchRateHelper.getDesiredMode(this);
            builder.setSmallIcon(R.drawable.ic_cat_touch)
                   .setContentTitle("Отклик сенсора (Root)")
                   .setContentText("Автовосстановление: " + TouchRateHelper.getModeLabel(desired))
                   .setContentIntent(pi)
                   .setOngoing(true);

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, builder.build());
            }
        } catch (Throwable t) {
            Log.e(TAG, "startForeground error", t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundNotification();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        sRunning = false;
        if (mHandler != null) mHandler.removeCallbacks(mReapplyRunnable);
        if (mIsReceiverRegistered) {
            try { unregisterReceiver(mScreenReceiver); } catch (Throwable ignored) {}
            mIsReceiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
