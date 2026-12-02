package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class PowerActivity extends Activity {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mPolling = false;
    private boolean mUpdatingUI = false;

    private Button btnBack;
    private TextView tvBatteryStatus;
    private TextView tvBatteryLiveMetrics;
    private TextView tvBatteryHealthDetail;
    private TextView tvBatteryCycleSummary;
    private TextView tvBatteryConsumers;
    private Button btnRefreshBatteryStats;
    private Switch swBypassCharging;
    private Switch swPowerSaver;
    private Button btnOpenBatteryCare;

    private final Runnable mLiveTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!mPolling || isFinishing() || isDestroyed()) return;
            updateLiveCard();
            mHandler.postDelayed(this, 2000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_power);

        btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        setupControls();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mPolling = true;
        updateLiveCard();
        mHandler.postDelayed(mLiveTickRunnable, 2000L);
        refreshAllAsync();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mPolling = false;
        mHandler.removeCallbacks(mLiveTickRunnable);
    }

    private void refreshAllAsync() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                PowerHelper.refreshLiveBypassStatus(PowerActivity.this);
                final PowerHelper.BatteryTelemetry telemetry = PowerHelper.collectDetailedTelemetry(PowerActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        updateLiveCard();
                        renderTelemetry(telemetry);
                    }
                });
            }
        }).start();
    }

    private void setupControls() {
        tvBatteryStatus = findViewById(R.id.tv_battery_status);
        tvBatteryLiveMetrics = findViewById(R.id.tv_battery_live_metrics);
        tvBatteryHealthDetail = findViewById(R.id.tv_battery_health_detail);
        tvBatteryCycleSummary = findViewById(R.id.tv_battery_cycle_summary);
        tvBatteryConsumers = findViewById(R.id.tv_battery_consumers);
        btnRefreshBatteryStats = findViewById(R.id.btn_refresh_battery_stats);
        swBypassCharging = findViewById(R.id.sw_bypass_charging);
        swPowerSaver = findViewById(R.id.sw_power_saver);
        btnOpenBatteryCare = findViewById(R.id.btn_open_battery_care);

        if (btnRefreshBatteryStats != null) {
            btnRefreshBatteryStats.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    btnRefreshBatteryStats.setEnabled(false);
                    btnRefreshBatteryStats.setText("⏳ ...");
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final PowerHelper.BatteryTelemetry telemetry = PowerHelper.collectDetailedTelemetry(PowerActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (isFinishing() || isDestroyed()) return;
                                    btnRefreshBatteryStats.setEnabled(true);
                                    btnRefreshBatteryStats.setText("🔄 Обновить");
                                    updateLiveCard();
                                    renderTelemetry(telemetry);
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swBypassCharging != null) {
            swBypassCharging.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean target) {
                    if (mUpdatingUI) return;
                    swBypassCharging.setEnabled(false);
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (target && !ShellHelper.isRootAvailable() && !ShellHelper.isShizukuPermissionGranted()) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (isFinishing() || isDestroyed()) return;
                                        swBypassCharging.setEnabled(true);
                                        updateLiveCard();
                                        Toast.makeText(PowerActivity.this, "Для сквозной зарядки (Bypass) требуется Root", Toast.LENGTH_SHORT).show();
                                    }
                                });
                                return;
                            }

                            final boolean ok = PowerHelper.setBypassCharging(PowerActivity.this, target);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (isFinishing() || isDestroyed()) return;
                                    swBypassCharging.setEnabled(true);
                                    updateLiveCard();
                                    if (target && ok) {
                                        new AlertDialog.Builder(PowerActivity.this)
                                            .setTitle("Сквозное питание активно! ⚡")
                                            .setMessage("Смартфон переведен на прямое питание от зарядного устройства.\n\n" +
                                                "• Аккумулятор не заряжается и не нагревается\n" +
                                                "• Энергия поступает напрямую в систему\n\n" +
                                                "Для возврата переведите тумблер обратно.")
                                            .setPositiveButton("Отлично", null)
                                            .show();
                                    } else if (target) {
                                        new AlertDialog.Builder(PowerActivity.this)
                                            .setTitle("Не удалось включить Bypass (нужен Root)")
                                            .setMessage("На этой прошивке аппаратное сквозное питание (moto_extend_service / direct_power_supply) защищено системной подписью и доступно только с Root.\n\n" +
                                                "• Если у вас KernelSU / KSU Next: менеджер KSU не запрашивает Root автоматически! Откройте KSU Next → Суперпользователь → найдите LenovoMotorolovichY70 и выдайте доступ вручную (и при необходимости снимите Unmount).\n" +
                                                "• Без Root: используйте штатный переключатель обхода зарядки в боковой панели Motorola Gametime.")
                                            .setPositiveButton("Понятно", null)
                                            .show();
                                    } else {
                                        Toast.makeText(PowerActivity.this, "Сквозное питание отключено. Стандартная зарядка возобновлена.", Toast.LENGTH_SHORT).show();
                                    }
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swPowerSaver != null) {
            swPowerSaver.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            boolean cur = PowerHelper.isPowerSaveMode(PowerActivity.this);
                            if (cur != isChecked) {
                                PowerHelper.togglePowerSaveMode(PowerActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateLiveCard();
                                    boolean now = PowerHelper.isPowerSaveMode(PowerActivity.this);
                                    Toast.makeText(PowerActivity.this, "Энергосбережение: " + (now ? "Включено 🔋" : "Выключено"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnOpenBatteryCare != null) {
            btnOpenBatteryCare.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    PowerHelper.launchBatteryCare(PowerActivity.this);
                }
            });
        }
    }

    private void updateLiveCard() {
        mUpdatingUI = true;
        try {
            PowerHelper.BatteryInfo info = PowerHelper.getBatteryInfo(this);
            if (tvBatteryStatus != null) {
                String text = String.format(Locale.US, "🔋 Батарея: %d%% • %.1f°C • %s", info.level, info.temperature, info.statusText);
                tvBatteryStatus.setText(text);
                if (info.isBypassActive) {
                    tvBatteryStatus.setTextColor(0xFF8B5CF6);
                } else if (info.isCharging) {
                    tvBatteryStatus.setTextColor(0xFF10B981);
                } else {
                    tvBatteryStatus.setTextColor(0xFFF3F4F6);
                }
            }

            if (tvBatteryLiveMetrics != null) {
                String dir = info.currentNowMa > 0 ? "⚡ Заряд" : (info.currentNowMa < 0 ? "📉 Разряд" : "• Покой");
                StringBuilder m = new StringBuilder();
                m.append(String.format(Locale.US, "%s: %d мА (средн. %d мА) • %.2f Вт",
                    dir, info.currentNowMa, info.currentAvgMa, info.powerWatts));
                if (info.voltageMv > 0) {
                    m.append(String.format(Locale.US, "\nНапряжение: %d мВ (%.2f В)", info.voltageMv, info.voltageMv / 1000.0f));
                }
                if (info.chargeCounterMah > 0) {
                    m.append(" • Остаток: ").append(info.chargeCounterMah).append(" мАч");
                }
                tvBatteryLiveMetrics.setText(m.toString());
            }

            if (swBypassCharging != null) swBypassCharging.setChecked(info.isBypassActive);
            if (swPowerSaver != null) swPowerSaver.setChecked(PowerHelper.isPowerSaveMode(this));
        } finally {
            mUpdatingUI = false;
        }
    }

    private void renderTelemetry(PowerHelper.BatteryTelemetry t) {
        PowerHelper.BatteryInfo info = PowerHelper.getBatteryInfo(this);

        if (tvBatteryHealthDetail != null) {
            StringBuilder h = new StringBuilder();
            h.append("• Состояние: ").append(info.healthText);
            if (!info.technology.isEmpty()) h.append(" (").append(info.technology).append(")");
            int soh = t.stateOfHealthPct;
            if (soh > 0) h.append("\n• Здоровье АКБ (SoH): ").append(soh).append("%");
            if (t.designCapacityMah > 0 || t.fullCapacityMah > 0) {
                h.append("\n• Ёмкость (факт / проект): ")
                 .append(t.fullCapacityMah > 0 ? t.fullCapacityMah + " мАч" : "—")
                 .append(" / ")
                 .append(t.designCapacityMah > 0 ? t.designCapacityMah + " мАч" : "—");
            }
            int cycles = t.cycleCount >= 0 ? t.cycleCount : info.cycleCount;
            if (cycles >= 0) h.append("\n• Циклов зарядки: ").append(cycles);
            if (t.chargeWattDesign > 0 || t.chargeWatt > 0) {
                h.append("\n• Мощность ЗУ (тек. / макс): ")
                 .append(t.chargeWatt).append(" Вт / ").append(t.chargeWattDesign).append(" Вт");
            }
            if (!t.shellDataAvailable) {
                h.append("\n• Подключите Shizuku или Root для полной статистики (SoH, циклы, SoT и топ приложений).");
            }
            tvBatteryHealthDetail.setText(h.toString());
        }

        if (tvBatteryCycleSummary != null) {
            if (!t.shellDataAvailable) {
                tvBatteryCycleSummary.setText("Требуется Shizuku или Root для чтения dumpsys batterystats.");
            } else {
                StringBuilder c = new StringBuilder();
                if (!t.timeOnBattery.isEmpty()) c.append("⏱️ От батареи: ").append(t.timeOnBattery).append("\n");
                if (!t.screenOnTime.isEmpty()) c.append("💡 Экран вкл (SoT): ").append(t.screenOnTime).append("\n");
                if (!t.screenOffTime.isEmpty()) c.append("🌙 Экран выкл: ").append(t.screenOffTime).append("\n");
                if (!t.timeRemaining.isEmpty()) c.append("⏳ Прогноз остатка: ").append(t.timeRemaining).append("\n");
                if (!t.totalDischargeMah.isEmpty()) c.append("📉 Разряд всего: ").append(t.totalDischargeMah).append("\n");
                if (!t.screenOnDischargeMah.isEmpty() || !t.screenOffDischargeMah.isEmpty()) {
                    c.append("   • Экран вкл: ").append(t.screenOnDischargeMah.isEmpty() ? "—" : t.screenOnDischargeMah)
                     .append(" | Фон/сон: ").append(t.screenOffDischargeMah.isEmpty() ? "—" : t.screenOffDischargeMah);
                }
                if (c.length() == 0) {
                    c.append("Статистика цикла пока не накоплена (телефон на зарядке или недавно снят с ЗУ).");
                }
                tvBatteryCycleSummary.setText(c.toString().trim());
            }
        }

        if (tvBatteryConsumers != null) {
            if (!t.shellDataAvailable) {
                tvBatteryConsumers.setText("Недоступно без Shizuku/Root.");
            } else {
                StringBuilder b = new StringBuilder();
                if (!t.componentBreakdown.isEmpty()) {
                    for (String line : t.componentBreakdown) {
                        b.append(line).append("\n");
                    }
                }
                if (!t.topApps.isEmpty()) {
                    if (b.length() > 0) b.append("\n📱 Топ приложений по расходу:\n");
                    int idx = 1;
                    for (PowerHelper.AppDrainItem item : t.topApps) {
                        b.append(String.format(Locale.US, "%d. %s — %.1f мАч", idx++, item.label, item.mah));
                        if (!item.details.isEmpty()) b.append(" [").append(item.details).append("]");
                        b.append("\n");
                    }
                }
                if (b.length() == 0) {
                    b.append("Нет активного расхода за текущий цикл.");
                }
                tvBatteryConsumers.setText(b.toString().trim());
            }
        }
    }
}
