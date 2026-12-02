package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class EyeCareActivity extends Activity {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mUpdatingUI = false;

    private Button btnBack;
    private Switch swDcDimming;
    private Switch swNightLight;
    private Switch swExtraDim;

    // Anti-Black Smearing Submenu Controls
    private Button btnToggleSmearingMenu;
    private LinearLayout layoutSmearingSubmenu;
    private TextView tvBlackFloorVal;
    private TextView tvBlackFloorSwitchLabel;
    private SeekBar sbBlackFloorLevel;
    private Button btnBfLow;
    private Button btnBfMed;
    private Button btnBfHigh;
    private Switch swBlackFloor;
    private Switch swSmearingCombo;
    private TextView tvExtraDimLevelVal;
    private SeekBar sbExtraDimLevel;
    private Button btnBright25;
    private Button btnBright30;
    private Button btnBright35;
    private Button btnSmearing120Hz;
    private Button btnSmearing144Hz;
    private Button btnSmearingDc;

    // Hardware OLED RGB Calibration Controls
    private TextView tvRgbSummary;
    private TextView tvRgbRVal;
    private TextView tvRgbGVal;
    private TextView tvRgbBVal;
    private SeekBar sbRgbR;
    private SeekBar sbRgbG;
    private SeekBar sbRgbB;
    private Button btnRgbWarm;
    private Button btnRgbCool;
    private Button btnRgbNight;
    private Button btnRgbReset;

    private boolean isSmearingMenuExpanded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_eye_care);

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

    private void setupControls() {
        swDcDimming = findViewById(R.id.sw_dc_dimming);
        swNightLight = findViewById(R.id.sw_night_light);
        swExtraDim = findViewById(R.id.sw_extra_dim);

        if (swDcDimming != null) {
            swDcDimming.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (EyeCareHelper.isDcDimmingActive(EyeCareActivity.this) != isChecked) {
                                EyeCareHelper.toggleDcDimming(EyeCareActivity.this);
                            }
                            final boolean hasRoot = ShellHelper.isRootAvailable();
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    boolean active = EyeCareHelper.isDcDimmingActive(EyeCareActivity.this);
                                    Toast.makeText(EyeCareActivity.this,
                                        hasRoot ? ("DC Dimming: " + (active ? "Вкл ✓" : "Выкл"))
                                                : "Системный ключ dc_dimming обновлён (sysfs panelDC требует Root)",
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swNightLight != null) {
            swNightLight.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (EyeCareHelper.isNightLightActive(EyeCareActivity.this) != isChecked) {
                                EyeCareHelper.toggleNightLight(EyeCareActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    boolean active = EyeCareHelper.isNightLightActive(EyeCareActivity.this);
                                    Toast.makeText(EyeCareActivity.this, "Ночной режим: " + (active ? "Вкл 🌙" : "Выкл"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swExtraDim != null) {
            swExtraDim.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            EyeCareHelper.setExtraDimActive(EyeCareActivity.this, isChecked);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    boolean active = EyeCareHelper.isExtraDimActive(EyeCareActivity.this);
                                    Toast.makeText(EyeCareActivity.this, "Экстра-затемнение: " + (active ? "Вкл 🌑" : "Выкл"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        // Anti-Black Smearing Submenu Init
        btnToggleSmearingMenu = findViewById(R.id.btn_toggle_smearing_menu);
        layoutSmearingSubmenu = findViewById(R.id.layout_smearing_submenu);
        tvBlackFloorVal = findViewById(R.id.tv_black_floor_val);
        tvBlackFloorSwitchLabel = findViewById(R.id.tv_black_floor_switch_label);
        sbBlackFloorLevel = findViewById(R.id.sb_black_floor_level);
        btnBfLow = findViewById(R.id.btn_bf_low);
        btnBfMed = findViewById(R.id.btn_bf_med);
        btnBfHigh = findViewById(R.id.btn_bf_high);
        swBlackFloor = findViewById(R.id.sw_black_floor);
        swSmearingCombo = findViewById(R.id.sw_smearing_combo);
        tvExtraDimLevelVal = findViewById(R.id.tv_extra_dim_level_val);
        sbExtraDimLevel = findViewById(R.id.sb_extra_dim_level);
        btnBright25 = findViewById(R.id.btn_bright_25);
        btnBright30 = findViewById(R.id.btn_bright_30);
        btnBright35 = findViewById(R.id.btn_bright_35);
        btnSmearing120Hz = findViewById(R.id.btn_smearing_120hz);
        btnSmearing144Hz = findViewById(R.id.btn_smearing_144hz);
        btnSmearingDc = findViewById(R.id.btn_smearing_dc);

        if (btnToggleSmearingMenu != null && layoutSmearingSubmenu != null) {
            btnToggleSmearingMenu.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isSmearingMenuExpanded = !isSmearingMenuExpanded;
                    layoutSmearingSubmenu.setVisibility(isSmearingMenuExpanded ? View.VISIBLE : View.GONE);
                    updateUI();
                }
            });
        }

        if (sbBlackFloorLevel != null) {
            sbBlackFloorLevel.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && tvBlackFloorVal != null) {
                        tvBlackFloorVal.setText(EyeCareHelper.formatBlackFloorLabel(progress > 0, progress));
                    }
                }

                @Override public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    int lvl = seekBar.getProgress();
                    if (lvl <= 0) {
                        applyBlackFloorAction(false, 0);
                    } else {
                        applyBlackFloorAction(true, lvl);
                    }
                }
            });
        }

        if (btnBfLow != null) {
            btnBfLow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyBlackFloorAction(true, 3); }
            });
        }
        if (btnBfMed != null) {
            btnBfMed.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyBlackFloorAction(true, 4); }
            });
        }
        if (btnBfHigh != null) {
            btnBfHigh.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyBlackFloorAction(true, 6); }
            });
        }

        if (swBlackFloor != null) {
            swBlackFloor.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    int lvl = EyeCareHelper.getBlackFloorLevel(EyeCareActivity.this);
                    if (sbBlackFloorLevel != null && sbBlackFloorLevel.getProgress() > 0) {
                        lvl = sbBlackFloorLevel.getProgress();
                    }
                    if (lvl <= 0) lvl = 4;
                    applyBlackFloorAction(isChecked, lvl);
                }
            });
        }

        if (swSmearingCombo != null) {
            swSmearingCombo.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            boolean cur = EyeCareHelper.isBrightExtraDimComboActive(EyeCareActivity.this);
                            boolean enabled = cur;
                            if (cur != isChecked) {
                                enabled = EyeCareHelper.toggleBrightExtraDimCombo(EyeCareActivity.this);
                            }
                            final boolean resState = enabled;
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    Toast.makeText(EyeCareActivity.this,
                                        resState ? "💡 Связка активна: яркость 30% + Extra Dim" : "🔄 Связка отключена",
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (sbExtraDimLevel != null) {
            sbExtraDimLevel.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && tvExtraDimLevelVal != null) {
                        tvExtraDimLevelVal.setText(progress + "%");
                    }
                }

                @Override public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    final int level = seekBar.getProgress();
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            EyeCareHelper.setExtraDimLevel(EyeCareActivity.this, level);
                            if (!EyeCareHelper.isExtraDimActive(EyeCareActivity.this)) {
                                EyeCareHelper.setExtraDimActive(EyeCareActivity.this, true);
                            }
                            runOnUiThread(new Runnable() {
                                @Override public void run() { updateUI(); }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnBright25 != null) btnBright25.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyHardwareBrightness(25); } });
        if (btnBright30 != null) btnBright30.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyHardwareBrightness(30); } });
        if (btnBright35 != null) btnBright35.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyHardwareBrightness(35); } });

        if (btnSmearing120Hz != null) {
            btnSmearing120Hz.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            DisplayManagerHelper.setRefreshRate(EyeCareActivity.this, 120.0f);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    updateUI();
                                    Toast.makeText(EyeCareActivity.this, "Частота зафиксирована: 120 Гц", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnSmearing144Hz != null) {
            btnSmearing144Hz.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            DisplayManagerHelper.setRefreshRate(EyeCareActivity.this, 144.0f);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    updateUI();
                                    Toast.makeText(EyeCareActivity.this, "Частота зафиксирована: 144 Гц", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnSmearingDc != null) {
            btnSmearingDc.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            EyeCareHelper.toggleDcDimming(EyeCareActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    updateUI();
                                    boolean active = EyeCareHelper.isDcDimmingActive(EyeCareActivity.this);
                                    Toast.makeText(EyeCareActivity.this, "DC Dimming: " + (active ? "Вкл 👁️" : "Выкл"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        // Hardware OLED RGB Calibration
        tvRgbSummary = findViewById(R.id.tv_rgb_summary);
        tvRgbRVal = findViewById(R.id.tv_rgb_r_val);
        tvRgbGVal = findViewById(R.id.tv_rgb_g_val);
        tvRgbBVal = findViewById(R.id.tv_rgb_b_val);
        sbRgbR = findViewById(R.id.sb_rgb_r);
        sbRgbG = findViewById(R.id.sb_rgb_g);
        sbRgbB = findViewById(R.id.sb_rgb_b);
        btnRgbWarm = findViewById(R.id.btn_rgb_warm);
        btnRgbCool = findViewById(R.id.btn_rgb_cool);
        btnRgbNight = findViewById(R.id.btn_rgb_night);
        btnRgbReset = findViewById(R.id.btn_rgb_reset);

        SeekBar.OnSeekBarChangeListener rgbSeekListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int r = (sbRgbR != null ? sbRgbR.getProgress() : 50) + 50;
                int g = (sbRgbG != null ? sbRgbG.getProgress() : 50) + 50;
                int b = (sbRgbB != null ? sbRgbB.getProgress() : 50) + 50;
                if (tvRgbRVal != null) tvRgbRVal.setText(r + "%");
                if (tvRgbGVal != null) tvRgbGVal.setText(g + "%");
                if (tvRgbBVal != null) tvRgbBVal.setText(b + "%");
                if (tvRgbSummary != null) tvRgbSummary.setText(EyeCareHelper.formatOledRgbLabel(new int[]{r, g, b}));
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int r = (sbRgbR != null ? sbRgbR.getProgress() : 50) + 50;
                int g = (sbRgbG != null ? sbRgbG.getProgress() : 50) + 50;
                int b = (sbRgbB != null ? sbRgbB.getProgress() : 50) + 50;
                applyOledRgbPreset(r, g, b);
            }
        };
        if (sbRgbR != null) sbRgbR.setOnSeekBarChangeListener(rgbSeekListener);
        if (sbRgbG != null) sbRgbG.setOnSeekBarChangeListener(rgbSeekListener);
        if (sbRgbB != null) sbRgbB.setOnSeekBarChangeListener(rgbSeekListener);

        if (btnRgbWarm != null) btnRgbWarm.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyOledRgbPreset(100, 95, 88); } });
        if (btnRgbCool != null) btnRgbCool.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyOledRgbPreset(92, 96, 100); } });
        if (btnRgbNight != null) btnRgbNight.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyOledRgbPreset(100, 90, 76); } });
        if (btnRgbReset != null) btnRgbReset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyOledRgbPreset(100, 100, 100); } });
    }

    private void applyOledRgbPreset(final int rPct, final int gPct, final int bPct) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final EyeCareHelper.RgbApplyResult res = EyeCareHelper.setOledRgbPercentDetailed(EyeCareActivity.this, rPct, gPct, bPct);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateUI();
                        String msg;
                        if (!res.success) {
                            msg = "Требуется Shizuku или Root для cmd motsettings";
                        } else if (res.nightLightTurnedOff) {
                            msg = "🎨 " + EyeCareHelper.formatOledRgbLabel(new int[]{rPct, gPct, bPct}) + " (Ночной режим откл., чтобы матрица сработала)";
                        } else {
                            msg = "🎨 Матрица OLED: " + EyeCareHelper.formatOledRgbLabel(new int[]{rPct, gPct, bPct});
                        }
                        Toast.makeText(EyeCareActivity.this, msg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void applyHardwareBrightness(final int percent) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                EyeCareHelper.setHardwareBrightnessPercent(EyeCareActivity.this, percent);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(EyeCareActivity.this, "Аппаратная яркость матрицы: " + percent + "%", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void applyBlackFloorAction(final boolean enable, final int level) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (enable) {
                    NetworkSpeedHelper.tryGrantNotificationPermission(EyeCareActivity.this);
                }
                final int result = EyeCareHelper.applyBlackFloor(EyeCareActivity.this, enable, level);
                final boolean needNotifPerm = (result == EyeCareHelper.RESULT_OK_OVERLAY
                        && !NetworkSpeedHelper.hasNotificationPermission(EyeCareActivity.this));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (result == EyeCareHelper.RESULT_NEED_OVERLAY_PERM) {
                            new AlertDialog.Builder(EyeCareActivity.this)
                                .setTitle("Разрешение «Поверх других окон»")
                                .setMessage("Без Root-доступа подъём уровня чёрного OLED (#040404) работает через аппаратный слой SurfaceFlinger (HWC).\n\nРазрешите отображение поверх других окон (или подключите Shizuku).")
                                .setPositiveButton("Открыть настройки", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        try {
                                            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:" + getPackageName()));
                                            startActivity(intent);
                                        } catch (Throwable ignored) {}
                                    }
                                })
                                .setNegativeButton("Отмена", null)
                                .show();
                        } else if (result == EyeCareHelper.RESULT_OK_ROOT) {
                            Toast.makeText(EyeCareActivity.this, "✨ Подъём чёрного активен (SurfaceFlinger Root): " + EyeCareHelper.formatBlackFloorLabel(true, level), Toast.LENGTH_SHORT).show();
                        } else if (result == EyeCareHelper.RESULT_OK_OVERLAY) {
                            if (needNotifPerm && Build.VERSION.SDK_INT >= 33) {
                                try {
                                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1003);
                                } catch (Throwable ignored) {}
                            }
                            Toast.makeText(EyeCareActivity.this, "✨ Подъём чёрного активен (HWC Layer без Root): " + EyeCareHelper.formatBlackFloorLabel(true, level), Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(EyeCareActivity.this, "Подъём уровня чёрного отключён (#000000)", Toast.LENGTH_SHORT).show();
                        }
                        mHandler.postDelayed(new Runnable() {
                            @Override public void run() { updateUI(); }
                        }, 150);
                    }
                });
            }
        }).start();
    }

    private void updateUI() {
        mUpdatingUI = true;
        try {
            boolean dcActive = EyeCareHelper.isDcDimmingActive(this);
            if (swDcDimming != null) swDcDimming.setChecked(dcActive);

            boolean nightActive = EyeCareHelper.isNightLightActive(this);
            if (swNightLight != null) swNightLight.setChecked(nightActive);

            boolean extraDimActive = EyeCareHelper.isExtraDimActive(this);
            if (swExtraDim != null) swExtraDim.setChecked(extraDimActive);

            boolean bfActive = EyeCareHelper.isBlackFloorActive(this);
            int bfLevel = EyeCareHelper.getBlackFloorLevel(this);
            boolean comboActive = EyeCareHelper.isBrightExtraDimComboActive(this);

            if (btnToggleSmearingMenu != null) {
                String arrow = isSmearingMenuExpanded ? "▲" : "▼";
                String badge = (bfActive || comboActive) ? " • Активен ✓ " : "  ";
                btnToggleSmearingMenu.setText("🌑 Анти-шлейф чёрного (Anti-Black Smearing)" + badge + arrow);
                btnToggleSmearingMenu.setTextColor((bfActive || comboActive) ? 0xFF10B981 : 0xFF8B5CF6);
            }

            if (tvBlackFloorVal != null) {
                tvBlackFloorVal.setText(EyeCareHelper.formatBlackFloorLabel(bfActive, bfLevel));
                tvBlackFloorVal.setTextColor(bfActive ? 0xFF10B981 : 0xFF8B5CF6);
            }
            if (tvBlackFloorSwitchLabel != null) {
                String hex = String.format("#%02X%02X%02X", bfLevel, bfLevel, bfLevel);
                tvBlackFloorSwitchLabel.setText("✨ Подъём чёрного (" + hex + ") • HWC / Root");
            }
            if (sbBlackFloorLevel != null) sbBlackFloorLevel.setProgress(bfActive ? bfLevel : 0);
            if (swBlackFloor != null) swBlackFloor.setChecked(bfActive);
            if (swSmearingCombo != null) swSmearingCombo.setChecked(comboActive);

            int extraDimLevel = EyeCareHelper.getExtraDimLevel(this);
            if (tvExtraDimLevelVal != null) tvExtraDimLevelVal.setText(extraDimLevel + "%");
            if (sbExtraDimLevel != null) sbExtraDimLevel.setProgress(extraDimLevel);

            float cfgHz = DisplayManagerHelper.getConfiguredRefreshRate(this);
            if (btnSmearing120Hz != null) {
                boolean is120 = Math.round(cfgHz) == 120;
                btnSmearing120Hz.setText(is120 ? "120 Гц ✓" : "120 Гц");
                btnSmearing120Hz.setTextColor(is120 ? 0xFF10B981 : 0xFFF3F4F6);
            }
            if (btnSmearing144Hz != null) {
                boolean is144 = Math.round(cfgHz) == 144;
                btnSmearing144Hz.setText(is144 ? "144 Гц ✓" : "144 Гц");
                btnSmearing144Hz.setTextColor(is144 ? 0xFF10B981 : 0xFFF3F4F6);
            }
            if (btnSmearingDc != null) {
                btnSmearingDc.setText(dcActive ? "DC (Root): Вкл ✓" : "DC (Root): Выкл");
                btnSmearingDc.setTextColor(dcActive ? 0xFF10B981 : 0xFFF59E0B);
            }

            int[] rgb = EyeCareHelper.getOledRgb(this);
            if (tvRgbSummary != null) {
                if (nightActive && EyeCareHelper.isCustomOledRgbActive(this)) {
                    tvRgbSummary.setText("Ночной режим перекрывает RGB");
                    tvRgbSummary.setTextColor(0xFFF59E0B);
                } else {
                    tvRgbSummary.setText(EyeCareHelper.formatOledRgbLabel(rgb));
                    tvRgbSummary.setTextColor(EyeCareHelper.isCustomOledRgbActive(this) ? 0xFF10B981 : 0xFF06B6D4);
                }
            }
            if (tvRgbRVal != null) tvRgbRVal.setText(rgb[0] + "%");
            if (tvRgbGVal != null) tvRgbGVal.setText(rgb[1] + "%");
            if (tvRgbBVal != null) tvRgbBVal.setText(rgb[2] + "%");
            if (sbRgbR != null) sbRgbR.setProgress(Math.max(0, Math.min(50, rgb[0] - 50)));
            if (sbRgbG != null) sbRgbG.setProgress(Math.max(0, Math.min(50, rgb[1] - 50)));
            if (sbRgbB != null) sbRgbB.setProgress(Math.max(0, Math.min(50, rgb[2] - 50)));
        } finally {
            mUpdatingUI = false;
        }
    }
}
