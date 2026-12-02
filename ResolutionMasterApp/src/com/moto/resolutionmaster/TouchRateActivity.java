package com.moto.resolutionmaster;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Locale;

public class TouchRateActivity extends Activity {

    private TextView tvRootBadge;
    private TextView tvTouchStatus;
    private TextView tvTouchDetails;
    private Button btnTouch300;
    private Button btnTouch360;
    private Button btnTouchStock;
    private Switch swAutoReapply;
    private boolean mUpdatingUI = false;

    private TextView tvLiveHz;
    private TextView tvLiveStats;
    private FrameLayout flTouchPadContainer;
    private Button btnGetevent;
    private Button btnDmesg;
    private TextView tvTouchLog;

    private TouchPadView touchPadView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_touch_rate);

        Button btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        tvRootBadge = findViewById(R.id.tv_touch_root_badge);
        tvTouchStatus = findViewById(R.id.tv_touch_status);
        tvTouchDetails = findViewById(R.id.tv_touch_details);
        btnTouch300 = findViewById(R.id.btn_touch_300);
        btnTouch360 = findViewById(R.id.btn_touch_360);
        btnTouchStock = findViewById(R.id.btn_touch_stock);
        swAutoReapply = findViewById(R.id.sw_touch_auto_reapply);

        tvLiveHz = findViewById(R.id.tv_touch_live_hz);
        tvLiveStats = findViewById(R.id.tv_touch_live_stats);
        flTouchPadContainer = findViewById(R.id.fl_touch_pad_container);
        btnGetevent = findViewById(R.id.btn_touch_getevent);
        btnDmesg = findViewById(R.id.btn_touch_dmesg);
        tvTouchLog = findViewById(R.id.tv_touch_log);

        if (flTouchPadContainer != null) {
            touchPadView = new TouchPadView(this);
            flTouchPadContainer.addView(touchPadView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }

        if (btnTouch300 != null) {
            btnTouch300.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyTouchMode(TouchRateHelper.MODE_HIGH_300);
                }
            });
        }

        if (btnTouch360 != null) {
            btnTouch360.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyTouchMode(TouchRateHelper.MODE_MAX_5);
                }
            });
        }

        if (btnTouchStock != null) {
            btnTouchStock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyTouchMode(TouchRateHelper.MODE_STOCK);
                }
            });
        }

        if (swAutoReapply != null) {
            swAutoReapply.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    TouchRateHelper.setAutoReapplyEnabled(TouchRateActivity.this, isChecked);
                    refreshStatus();
                }
            });
        }

        if (btnGetevent != null) {
            btnGetevent.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    btnGetevent.setEnabled(false);
                    if (tvTouchLog != null) {
                        tvTouchLog.setText("Идёт замер getevent (5 сек)... Быстро водите одним пальцем по экрану!");
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final String res = TouchRateHelper.measureGetevent5Sec(TouchRateActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    btnGetevent.setEnabled(true);
                                    if (tvTouchLog != null) tvTouchLog.setText(res);
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnDmesg != null) {
            btnDmesg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final String res = TouchRateHelper.readTouchDmesg(TouchRateActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (tvTouchLog != null) tvTouchLog.setText(res);
                                }
                            });
                        }
                    }).start();
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void applyTouchMode(final int mode) {
        setActionButtonsEnabled(false);
        if (tvTouchLog != null) {
            tvTouchLog.setText("Применение режима " + TouchRateHelper.getModeLabel(mode) + "...");
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final TouchRateHelper.ApplyResult res = TouchRateHelper.applyMode(TouchRateActivity.this, mode, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setActionButtonsEnabled(true);
                        if (tvTouchLog != null) tvTouchLog.setText(res.message);
                        Toast.makeText(TouchRateActivity.this, res.message, Toast.LENGTH_SHORT).show();
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void setActionButtonsEnabled(boolean enabled) {
        if (btnTouch300 != null) btnTouch300.setEnabled(enabled);
        if (btnTouch360 != null) btnTouch360.setEnabled(enabled);
        if (btnTouchStock != null) btnTouchStock.setEnabled(enabled);
    }

    private void refreshStatus() {
        final float displayHz = DisplayManagerHelper.getCurrentRefreshRate(this);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final TouchRateHelper.ProbeStatus st = TouchRateHelper.probe(TouchRateActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (tvRootBadge != null) {
                            if (st.hasRoot) {
                                tvRootBadge.setText("Root ✓");
                                tvRootBadge.setTextColor(0xFF10B981);
                            } else {
                                tvRootBadge.setText("🔒 Требуется Root");
                                tvRootBadge.setTextColor(0xFFF59E0B);
                            }
                        }

                        if (tvTouchStatus != null) {
                            if (!st.hasRoot) {
                                tvTouchStatus.setText("Нет Root-доступа (доступен только live-тестер ниже)");
                                tvTouchStatus.setTextColor(0xFFF59E0B);
                            } else if (!st.swipeNodeExists) {
                                tvTouchStatus.setText("Узел swipe_responsiveness не найден");
                                tvTouchStatus.setTextColor(0xFFEF4444);
                            } else {
                                tvTouchStatus.setText("swipe_responsiveness = " + st.swipeValue +
                                    (st.interpNodeExists ? (" • interpolation = " + st.interpValue) : ""));
                                tvTouchStatus.setTextColor(
                                    ("4".equals(st.swipeValue) || "5".equals(st.swipeValue)) ? 0xFF10B981 : 0xFF06B6D4);
                            }
                        }

                        if (tvTouchDetails != null) {
                            tvTouchDetails.setText(String.format(Locale.US,
                                "Экран: %.0f Гц • Профиль: %s • Radio: %s",
                                displayHz, TouchRateHelper.getModeLabel(st.desiredMode), st.radioProp));
                        }

                        mUpdatingUI = true;
                        try {
                            if (swAutoReapply != null) {
                                swAutoReapply.setChecked(st.autoReapply);
                            }
                        } finally {
                            mUpdatingUI = false;
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * Interactive touch canvas measuring hardware polling rate with unbuffered dispatch
     * (no Android VSync batching/resampling), nanosecond timestamps, and a sliding median window.
     */
    private class TouchPadView extends View {
        private static final int RING_CAP = 512;
        private static final long WINDOW_NS = 450_000_000L;      // 450 ms active sliding window
        private static final long UI_THROTTLE_NS = 100_000_000L; // update labels at most 10 times/sec
        private static final double MIN_VALID_DELTA_MS = 0.8;    // filter >1250 Hz duplicate jitter
        private static final double MAX_VALID_DELTA_MS = 60.0;   // >60 ms = finger pause/idle

        private final Paint paintLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        private final long[] winTsNs = new long[RING_CAP];
        private final double[] winDeltaMs = new double[RING_CAP];
        private final double[] sortScratch = new double[RING_CAP];
        private int winHead = 0;
        private int winCount = 0;

        private int activePointerId = -1;
        private int totalSamples = 0;
        private long lastSampleNs = 0L;
        private long lastUiUpdateNs = 0L;
        private double peakHz = 0.0;
        private double minDeltaMs = 999.0;

        private Method mGetEventTimeNano;
        private Method mGetHistTimeNano;
        private boolean nanoChecked = false;

        public TouchPadView(Context context) {
            super(context);
            paintLine.setColor(0xFF3D82F6);
            paintLine.setStyle(Paint.Style.STROKE);
            paintLine.setStrokeWidth(6f);
            paintLine.setStrokeCap(Paint.Cap.ROUND);
            paintLine.setStrokeJoin(Paint.Join.ROUND);

            paintText.setColor(0xFF6B7280);
            paintText.setTextSize(34f);
            paintText.setTextAlign(Paint.Align.CENTER);

            if (Build.VERSION.SDK_INT < 34) {
                DisplayManagerHelper.bypassHiddenApi(context);
            }
        }

        private void ensureNanoReflection() {
            if (nanoChecked || Build.VERSION.SDK_INT >= 34) return;
            nanoChecked = true;
            try {
                mGetEventTimeNano = MotionEvent.class.getMethod("getEventTimeNano");
                mGetHistTimeNano = MotionEvent.class.getMethod("getHistoricalEventTimeNano", int.class);
            } catch (Throwable ignored) {}
        }

        private long getEventNs(MotionEvent ev) {
            if (Build.VERSION.SDK_INT >= 34) {
                return ev.getEventTimeNanos();
            }
            ensureNanoReflection();
            if (mGetEventTimeNano != null) {
                try {
                    return ((Long) mGetEventTimeNano.invoke(ev)).longValue();
                } catch (Throwable ignored) {}
            }
            return ev.getEventTime() * 1_000_000L;
        }

        private long getHistoricalEventNs(MotionEvent ev, int pos) {
            if (Build.VERSION.SDK_INT >= 34) {
                return ev.getHistoricalEventTimeNanos(pos);
            }
            ensureNanoReflection();
            if (mGetHistTimeNano != null) {
                try {
                    return ((Long) mGetHistTimeNano.invoke(ev, pos)).longValue();
                } catch (Throwable ignored) {}
            }
            return ev.getHistoricalEventTime(pos) * 1_000_000L;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (path.isEmpty()) {
                canvas.drawText("Водите одним пальцем здесь", getWidth() / 2f, getHeight() / 2f + 12f, paintText);
            } else {
                canvas.drawPath(path, paintLine);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                // Disable Android VSync batching & Choreographer input resampling for raw hardware rate
                requestUnbufferedDispatch(ev);

                activePointerId = ev.getPointerId(0);
                path.reset();
                path.moveTo(ev.getX(0), ev.getY(0));
                winHead = 0;
                winCount = 0;
                totalSamples = 0;
                lastSampleNs = getEventNs(ev);
                lastUiUpdateNs = 0L;
                peakHz = 0.0;
                minDeltaMs = 999.0;
                if (tvLiveHz != null) tvLiveHz.setText("...");
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                int ptrIdx = ev.findPointerIndex(activePointerId);
                if (ptrIdx < 0) return true;

                int h = ev.getHistorySize();
                for (int i = 0; i < h; i++) {
                    float hx = ev.getHistoricalX(ptrIdx, i);
                    float hy = ev.getHistoricalY(ptrIdx, i);
                    path.lineTo(hx, hy);
                    recordSample(getHistoricalEventNs(ev, i));
                }
                path.lineTo(ev.getX(ptrIdx), ev.getY(ptrIdx));
                recordSample(getEventNs(ev));

                long nowNs = SystemClock.elapsedRealtimeNanos();
                if (nowNs - lastUiUpdateNs >= UI_THROTTLE_NS) {
                    lastUiUpdateNs = nowNs;
                    updateReadout(false);
                }
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_POINTER_UP) {
                int upIdx = ev.getActionIndex();
                if (ev.getPointerId(upIdx) == activePointerId) {
                    activePointerId = -1;
                    updateReadout(true);
                }
                return true;
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                activePointerId = -1;
                updateReadout(true);
                invalidate();
                return true;
            }
            return super.onTouchEvent(ev);
        }

        private void recordSample(long tsNs) {
            if (lastSampleNs <= 0L || tsNs <= lastSampleNs) {
                return;
            }
            double deltaMs = (tsNs - lastSampleNs) / 1_000_000.0;
            if (deltaMs < MIN_VALID_DELTA_MS) {
                // Keep previous real timestamp so duplicate/sub-ms jitter doesn't split a true interval
                return;
            }
            if (deltaMs > MAX_VALID_DELTA_MS) {
                // Finger paused / controller idled; reset active window instead of dragging Hz down
                winHead = 0;
                winCount = 0;
                lastSampleNs = tsNs;
                return;
            }

            if (deltaMs < minDeltaMs) {
                minDeltaMs = deltaMs;
            }
            lastSampleNs = tsNs;
            totalSamples++;

            // Append into circular buffer
            int insertPos = (winHead + winCount) % RING_CAP;
            if (winCount == RING_CAP) {
                winHead = (winHead + 1) % RING_CAP;
            } else {
                winCount++;
            }
            winTsNs[insertPos] = tsNs;
            winDeltaMs[insertPos] = deltaMs;

            // Trim samples older than WINDOW_NS
            long cutoff = tsNs - WINDOW_NS;
            while (winCount > 1 && winTsNs[winHead] < cutoff) {
                winHead = (winHead + 1) % RING_CAP;
                winCount--;
            }
        }

        private void updateReadout(boolean finalUpdate) {
            if (winCount < 6) {
                if (finalUpdate && totalSamples < 6 && tvLiveHz != null) {
                    tvLiveHz.setText("Мало данных");
                }
                return;
            }

            double sumMs = 0.0;
            for (int i = 0; i < winCount; i++) {
                double d = winDeltaMs[(winHead + i) % RING_CAP];
                sortScratch[i] = d;
                sumMs += d;
            }
            if (sumMs < 120.0 && !finalUpdate) {
                return;
            }

            Arrays.sort(sortScratch, 0, winCount);
            double medMs = (winCount % 2 == 1)
                ? sortScratch[winCount / 2]
                : (sortScratch[winCount / 2 - 1] + sortScratch[winCount / 2]) * 0.5;

            double medHz = medMs > 0.0 ? (1000.0 / medMs) : 0.0;
            double avgHz = sumMs > 0.0 ? (winCount * 1000.0) / sumMs : 0.0;

            if (winCount >= 18 && sumMs >= 180.0 && medHz > peakHz && medHz < 1200.0) {
                peakHz = medHz;
            }

            if (tvLiveHz != null) {
                tvLiveHz.setText(String.format(Locale.US, "%.0f Гц", medHz));
            }
            if (tvLiveStats != null) {
                tvLiveStats.setText(String.format(Locale.US,
                    "Средн: %.0f Гц • Пик: %.0f Гц • Шаг (мед/мин): %.2f / %.2f мс • %d семпл.",
                    avgHz, peakHz > 0.0 ? peakHz : medHz, medMs,
                    minDeltaMs < 900.0 ? minDeltaMs : 0.0, totalSamples));
            }
        }
    }
}
