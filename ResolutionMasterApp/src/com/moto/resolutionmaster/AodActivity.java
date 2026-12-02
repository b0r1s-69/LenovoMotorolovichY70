package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class AodActivity extends Activity {

    private boolean mUpdatingUI = false;

    private Button btnBack;
    private TextView tvAodStateBadge;
    private TextView tvAodMasterSub;
    private Switch swAodMaster;
    private Switch swAodSmartFade;
    private LinearLayout layoutAodSettings;
    private TextView tvAodTimeoutVal;
    private Button btnAod5s;
    private Button btnAod10s;
    private Button btnAod15s;
    private Button btnAod30s;
    private Button btnAod60s;
    private Switch swAodKeepCharging;

    private Switch swAodInactivity;
    private Switch swAodWallpaper;
    private Switch swAodDozeNotif;
    private Switch swAodTap;
    private Switch swAodDoubleTap;
    private Switch swAodPickup;
    private Button btnOpenMotoAod;
    private Button btnOpenMotoLockscreen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_aod);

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
        updateUI();
    }

    private boolean hasSecureAccess() {
        return ShellHelper.hasWriteSecureSettings(this)
            || ShellHelper.isShizukuPermissionGranted()
            || ShellHelper.isRootAvailable();
    }

    private void setupControls() {
        tvAodStateBadge = findViewById(R.id.tv_aod_state_badge);
        tvAodMasterSub = findViewById(R.id.tv_aod_master_sub);
        swAodMaster = findViewById(R.id.sw_aod_master);
        swAodSmartFade = findViewById(R.id.sw_aod_smart_fade);
        layoutAodSettings = findViewById(R.id.layout_aod_settings);
        tvAodTimeoutVal = findViewById(R.id.tv_aod_timeout_val);
        btnAod5s = findViewById(R.id.btn_aod_5s);
        btnAod10s = findViewById(R.id.btn_aod_10s);
        btnAod15s = findViewById(R.id.btn_aod_15s);
        btnAod30s = findViewById(R.id.btn_aod_30s);
        btnAod60s = findViewById(R.id.btn_aod_60s);
        swAodKeepCharging = findViewById(R.id.sw_aod_keep_charging);

        swAodInactivity = findViewById(R.id.sw_aod_inactivity);
        swAodWallpaper = findViewById(R.id.sw_aod_wallpaper);
        swAodDozeNotif = findViewById(R.id.sw_aod_doze_notif);
        swAodTap = findViewById(R.id.sw_aod_tap);
        swAodDoubleTap = findViewById(R.id.sw_aod_double_tap);
        swAodPickup = findViewById(R.id.sw_aod_pickup);
        btnOpenMotoAod = findViewById(R.id.btn_open_moto_aod);
        btnOpenMotoLockscreen = findViewById(R.id.btn_open_moto_lockscreen);

        if (swAodMaster != null) {
            swAodMaster.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    if (!hasSecureAccess()) {
                        updateUI();
                        showSecureSettingsDialog();
                        return;
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (isChecked) {
                                AodTimeoutHelper.enableAlwaysOnPermanent(AodActivity.this);
                            } else {
                                AodTimeoutHelper.setAodCompletelyDisabled(AodActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    Toast.makeText(AodActivity.this,
                                        isChecked ? "♾️ Always On Display включён" : "⛔ Always On Display полностью отключён",
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swAodSmartFade != null) {
            swAodSmartFade.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    if (!hasSecureAccess()) {
                        updateUI();
                        showSecureSettingsDialog();
                        return;
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            AodTimeoutHelper.setEnabled(AodActivity.this, isChecked);
                            if (isChecked) {
                                AodTimeoutService.start(AodActivity.this);
                            } else {
                                AodTimeoutService.stop(AodActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    Toast.makeText(AodActivity.this,
                                        isChecked ? "🌙 Умное затухание AOD включено" : "Умное затухание AOD остановлено",
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        View.OnClickListener durationListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int secs = 15;
                int id = v.getId();
                if (id == R.id.btn_aod_5s) secs = 5;
                else if (id == R.id.btn_aod_10s) secs = 10;
                else if (id == R.id.btn_aod_15s) secs = 15;
                else if (id == R.id.btn_aod_30s) secs = 30;
                else if (id == R.id.btn_aod_60s) secs = 60;

                AodTimeoutHelper.setTimeoutSeconds(AodActivity.this, secs);
                updateUI();
                Toast.makeText(AodActivity.this, "AOD гаснет через " + secs + " сек", Toast.LENGTH_SHORT).show();
            }
        };

        if (btnAod5s != null) btnAod5s.setOnClickListener(durationListener);
        if (btnAod10s != null) btnAod10s.setOnClickListener(durationListener);
        if (btnAod15s != null) btnAod15s.setOnClickListener(durationListener);
        if (btnAod30s != null) btnAod30s.setOnClickListener(durationListener);
        if (btnAod60s != null) btnAod60s.setOnClickListener(durationListener);

        if (swAodKeepCharging != null) {
            swAodKeepCharging.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    AodTimeoutHelper.setKeepOnWhileCharging(AodActivity.this, isChecked);
                    updateUI();
                }
            });
        }

        bindSecureSwitch(swAodInactivity, AodTimeoutHelper.SECURE_INACTIVITY_DETECTION, "Авто-отключение AOD при неактивности");
        bindSecureSwitch(swAodWallpaper, AodTimeoutHelper.SECURE_AOD_WALLPAPER, "Обои на экране AOD");
        bindSecureSwitch(swAodDozeNotif, AodTimeoutHelper.SECURE_DOZE_ENABLED, "Пробуждение Doze при уведомлениях");
        bindSecureSwitch(swAodTap, AodTimeoutHelper.SECURE_TAP_GESTURE, "Показ AOD по одиночному тапу");
        bindSecureSwitch(swAodDoubleTap, AodTimeoutHelper.SECURE_DOUBLE_TAP, "Показ по двойному тапу");
        bindSecureSwitch(swAodPickup, AodTimeoutHelper.SECURE_PICK_UP, "Пробуждение при поднятии");

        if (btnOpenMotoAod != null) {
            btnOpenMotoAod.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!AodTimeoutHelper.openMotoAmbientSettings(AodActivity.this)) {
                        Toast.makeText(AodActivity.this, "Системный экран AOD не найден", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (btnOpenMotoLockscreen != null) {
            btnOpenMotoLockscreen.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!AodTimeoutHelper.openMotoLockScreenPersonalize(AodActivity.this)) {
                        Toast.makeText(AodActivity.this, "Настройки экрана блокировки не найдены", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        updateUI();
    }

    private void bindSecureSwitch(Switch sw, final String key, final String label) {
        if (sw == null) return;
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                if (mUpdatingUI) return;
                if (!hasSecureAccess()) {
                    updateUI();
                    showSecureSettingsDialog();
                    return;
                }
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean ok = AodTimeoutHelper.putSecureBool(AodActivity.this, key, isChecked);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateUI();
                                Toast.makeText(AodActivity.this,
                                    ok ? (label + ": " + (isChecked ? "Вкл ✓" : "Выкл"))
                                       : "Ошибка записи (проверьте Shizuku)",
                                    Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void updateUI() {
        mUpdatingUI = true;
        try {
            boolean smartEnabled = AodTimeoutHelper.isEnabled(this);
            boolean sysAodOn = AodTimeoutHelper.isSystemAodOn(this);

            if (tvAodStateBadge != null) {
                if (smartEnabled) {
                    tvAodStateBadge.setText("Умный: " + AodTimeoutHelper.getTimeoutSeconds(this) + "с ✓");
                    tvAodStateBadge.setTextColor(0xFFC084FC);
                } else if (sysAodOn) {
                    tvAodStateBadge.setText("Постоянный ВКЛ");
                    tvAodStateBadge.setTextColor(0xFF10B981);
                } else {
                    tvAodStateBadge.setText("Выключен");
                    tvAodStateBadge.setTextColor(0xFFEF4444);
                }
            }

            if (swAodMaster != null) swAodMaster.setChecked(sysAodOn || smartEnabled);
            if (tvAodMasterSub != null) {
                tvAodMasterSub.setText(sysAodOn || smartEnabled
                    ? "Активен • Переключите для полного отключения (0)"
                    : "Полностью отключён (doze_always_on = 0)");
            }
            if (swAodSmartFade != null) swAodSmartFade.setChecked(smartEnabled);

            if (layoutAodSettings != null) {
                layoutAodSettings.setVisibility(smartEnabled ? View.VISIBLE : View.GONE);
            }

            int currentSecs = AodTimeoutHelper.getTimeoutSeconds(this);
            if (tvAodTimeoutVal != null) {
                tvAodTimeoutVal.setText(currentSecs == 15
                    ? "Время до затухания: 15 сек (Рекомендуемое)"
                    : ("Время до затухания: " + currentSecs + " сек"));
            }
            updateDurationButton(btnAod5s, currentSecs == 5);
            updateDurationButton(btnAod10s, currentSecs == 10);
            updateDurationButton(btnAod15s, currentSecs == 15);
            updateDurationButton(btnAod30s, currentSecs == 30);
            updateDurationButton(btnAod60s, currentSecs == 60);

            if (swAodKeepCharging != null) {
                swAodKeepCharging.setChecked(AodTimeoutHelper.isKeepOnWhileCharging(this));
            }

            if (swAodInactivity != null) swAodInactivity.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_INACTIVITY_DETECTION, false));
            if (swAodWallpaper != null) swAodWallpaper.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_AOD_WALLPAPER, false));
            if (swAodDozeNotif != null) swAodDozeNotif.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_DOZE_ENABLED, false));
            if (swAodTap != null) swAodTap.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_TAP_GESTURE, false));
            if (swAodDoubleTap != null) swAodDoubleTap.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_DOUBLE_TAP, false));
            if (swAodPickup != null) swAodPickup.setChecked(AodTimeoutHelper.getSecureBool(this, AodTimeoutHelper.SECURE_PICK_UP, false));
        } finally {
            mUpdatingUI = false;
        }
    }

    private void updateDurationButton(Button btn, boolean isSelected) {
        if (btn == null) return;
        if (isSelected) {
            btn.setBackgroundResource(R.drawable.btn_purple);
            btn.setTextColor(0xFFFFFFFF);
        } else {
            btn.setBackgroundResource(R.drawable.btn_chip);
            btn.setTextColor(0xFFD1D5DB);
        }
    }

    private void showSecureSettingsDialog() {
        new AlertDialog.Builder(this)
            .setTitle("Требуются права доступа")
            .setMessage("Для управления Always On Display приложению требуется Shizuku, Root или разрешение WRITE_SECURE_SETTINGS.\n\nПодключите Shizuku на главном экране или предоставьте права через ADB.")
            .setPositiveButton("Понятно", null)
            .show();
    }
}
