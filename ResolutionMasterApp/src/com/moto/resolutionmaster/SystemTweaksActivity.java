package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashSet;
import java.util.Set;

public class SystemTweaksActivity extends Activity {

    private boolean mUpdatingUI = false;

    private Button btnOpenStatusbar;
    private Button btnOpenPanelView;
    private Button btnOpenTuner;
    private Switch swClockSeconds;
    private Switch swHideNavbar;
    private TextView tvNavbarDesc;

    private TextView tvIconBlacklistSummary;
    private Switch swIconVpn;
    private Switch swIconAlarm;
    private Switch swIconBt;
    private Switch swIconNfc;
    private Button btnIconAllDialog;
    private Button btnIconResetAll;

    private TextView tvStatusStatusbar;
    private TextView tvStatusPanelView;
    private TextView tvStatusTuner;

    private Button btnOpenClonedApps;
    private Button btnOpenChargeBoost;
    private Button btnOpenDisplayRr;
    private Button btnOpenColorMode;
    private Button btnOpenVideoEnhance;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_system_tweaks);

        Button btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        btnOpenStatusbar = findViewById(R.id.btn_open_statusbar);
        btnOpenPanelView = findViewById(R.id.btn_open_panel_view);
        btnOpenTuner = findViewById(R.id.btn_open_tuner);
        swClockSeconds = findViewById(R.id.sw_clock_seconds);
        swHideNavbar = findViewById(R.id.sw_hide_navbar);
        tvNavbarDesc = findViewById(R.id.tv_navbar_desc);

        tvIconBlacklistSummary = findViewById(R.id.tv_icon_blacklist_summary);
        swIconVpn = findViewById(R.id.sw_icon_vpn);
        swIconAlarm = findViewById(R.id.sw_icon_alarm);
        swIconBt = findViewById(R.id.sw_icon_bt);
        swIconNfc = findViewById(R.id.sw_icon_nfc);
        btnIconAllDialog = findViewById(R.id.btn_icon_all_dialog);
        btnIconResetAll = findViewById(R.id.btn_icon_reset_all);

        tvStatusStatusbar = findViewById(R.id.tv_status_statusbar);
        tvStatusPanelView = findViewById(R.id.tv_status_panel_view);
        tvStatusTuner = findViewById(R.id.tv_status_tuner);

        btnOpenClonedApps = findViewById(R.id.btn_open_cloned_apps);
        btnOpenChargeBoost = findViewById(R.id.btn_open_charge_boost);
        btnOpenDisplayRr = findViewById(R.id.btn_open_display_rr);
        btnOpenColorMode = findViewById(R.id.btn_open_color_mode);
        btnOpenVideoEnhance = findViewById(R.id.btn_open_video_enhance);

        bindLaunch(btnOpenStatusbar, SystemTweaksHelper.COMP_STATUSBAR);
        bindLaunch(btnOpenPanelView, SystemTweaksHelper.COMP_PANEL_VIEW);
        bindLaunch(btnOpenTuner, SystemTweaksHelper.COMP_TUNER);

        if (btnOpenClonedApps != null) {
            btnOpenClonedApps.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(SystemTweaksActivity.this, AppCloneActivity.class));
                }
            });
        }
        bindLaunch(btnOpenChargeBoost, SystemTweaksHelper.COMP_CHARGE_BOOST);
        bindLaunch(btnOpenDisplayRr, SystemTweaksHelper.COMP_REFRESH_RATE);
        bindLaunch(btnOpenColorMode, SystemTweaksHelper.COMP_COLOR_MODE);
        bindLaunch(btnOpenVideoEnhance, SystemTweaksHelper.COMP_VIDEO_ENHANCE);

        bindIconSwitch(swIconVpn, "vpn", "🔑 Ключик VPN");
        bindIconSwitch(swIconAlarm, "alarm_clock", "⏰ Будильник");
        bindIconSwitch(swIconBt, "bluetooth", "🔵 Bluetooth");
        bindIconSwitch(swIconNfc, "nfc", "💳 NFC");

        if (btnIconAllDialog != null) {
            btnIconAllDialog.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showIconChecklistDialog();
                }
            });
        }

        if (btnIconResetAll != null) {
            btnIconResetAll.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            SystemTweaksHelper.setHiddenIcons(SystemTweaksActivity.this, new LinkedHashSet<String>());
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    refreshIconBlacklistUI();
                                    Toast.makeText(SystemTweaksActivity.this, "Все системные иконки возвращены ✓", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swClockSeconds != null) {
            swClockSeconds.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final boolean ok = SystemTweaksHelper.setClockSecondsEnabled(SystemTweaksActivity.this, isChecked);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    refreshStates();
                                    Toast.makeText(SystemTweaksActivity.this,
                                        ok ? (isChecked ? "⏱️ Секунды в часах включены ✓" : "⏱️ Секунды в часах отключены")
                                           : "Требуется Shizuku или WRITE_SECURE_SETTINGS",
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swHideNavbar != null) {
            swHideNavbar.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean target) {
                    if (mUpdatingUI) return;
                    swHideNavbar.setEnabled(false);
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            boolean hasShell = ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable();
                            if (!hasShell) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        swHideNavbar.setEnabled(true);
                                        refreshStates();
                                        Toast.makeText(SystemTweaksActivity.this,
                                            "Требуется Root (или Shizuku) для переключения панели навигации", Toast.LENGTH_LONG).show();
                                    }
                                });
                                return;
                            }
                            final SystemTweaksHelper.HideNavResult res = SystemTweaksHelper.setHideNavBar(SystemTweaksActivity.this, target);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    swHideNavbar.setEnabled(true);
                                    refreshStates();
                                    if (res.applied) {
                                        Toast.makeText(SystemTweaksActivity.this, res.message, Toast.LENGTH_SHORT).show();
                                    } else if (res.blockedByMotoPermission) {
                                        new AlertDialog.Builder(SystemTweaksActivity.this)
                                            .setTitle("Требуется Root (или меню Moto)")
                                            .setMessage("В прошивке Motorola RETEU ключ hide_gesture_pill защищён системной подписью (без Root SystemUI сразу возвращает оверлей hidegestural назад).\n\n" +
                                                "• Нажмите «Открыть навигацию Moto», чтобы переключить скрытие полосы штатно.\n" +
                                                "• Важно: если включена функция «Обвести и найти» (Circle to Search), Motorola блокирует переключатель скрытия полосы — отключите её там же в настройках жестов.")
                                            .setPositiveButton("Открыть навигацию Moto", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface dialog, int which) {
                                                    SystemTweaksHelper.openMotoNavModeSettings(SystemTweaksActivity.this);
                                                }
                                            })
                                            .setNegativeButton("Понятно", null)
                                            .show();
                                    } else {
                                        Toast.makeText(SystemTweaksActivity.this, res.message, Toast.LENGTH_LONG).show();
                                    }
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
        refreshStates();
    }

    private void bindLaunch(Button btn, final SystemTweaksHelper.TargetComponent target) {
        if (btn == null) return;
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final SystemTweaksHelper.LaunchResult res =
                            SystemTweaksHelper.enableAndLaunch(SystemTweaksActivity.this, target);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                refreshStates();
                                if (!res.launched) {
                                    Toast.makeText(SystemTweaksActivity.this, res.message, Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void updateCompLabel(TextView tv, SystemTweaksHelper.TargetComponent comp) {
        if (tv == null) return;
        if (!SystemTweaksHelper.isComponentInstalled(this, comp)) {
            tv.setText("Статус: Не найдено в прошивке");
            tv.setTextColor(0xFF6B7280);
            return;
        }
        boolean en = SystemTweaksHelper.isComponentEnabled(this, comp);
        if (en) {
            tv.setText("Статус: Доступно без Root ✓");
            tv.setTextColor(0xFF10B981);
        } else {
            tv.setText("Статус: Отключено в RETEU • 🔒 Для pm enable требуется Root");
            tv.setTextColor(0xFFF59E0B);
        }
    }

    private void refreshStates() {
        updateCompLabel(tvStatusStatusbar, SystemTweaksHelper.COMP_STATUSBAR);
        updateCompLabel(tvStatusPanelView, SystemTweaksHelper.COMP_PANEL_VIEW);
        updateCompLabel(tvStatusTuner, SystemTweaksHelper.COMP_TUNER);

        mUpdatingUI = true;
        try {
            if (swClockSeconds != null) {
                swClockSeconds.setChecked(SystemTweaksHelper.isClockSecondsEnabled(this));
            }
        } finally {
            mUpdatingUI = false;
        }

        refreshIconBlacklistUI();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean isRoot = ShellHelper.isRootAvailable();
                final boolean installed = SystemTweaksHelper.isHideNavBarOverlayInstalled(SystemTweaksActivity.this);
                final boolean enabled = installed && SystemTweaksHelper.isHideNavBarEnabled(SystemTweaksActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        mUpdatingUI = true;
                        try {
                            if (swHideNavbar != null) swHideNavbar.setChecked(enabled);
                        } finally {
                            mUpdatingUI = false;
                        }
                        if (tvNavbarDesc != null) {
                            if (enabled) {
                                tvNavbarDesc.setText("Полоса жестов скрыта ✓");
                                tvNavbarDesc.setTextColor(0xFF10B981);
                            } else if (isRoot) {
                                tvNavbarDesc.setText("Root активен • Переключите тумблер для скрытия");
                                tvNavbarDesc.setTextColor(0xFF06B6D4);
                            } else {
                                tvNavbarDesc.setText("🔒 Требуется Root (без Root открывает настройки навигации Moto)");
                                tvNavbarDesc.setTextColor(0xFFF59E0B);
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void bindIconSwitch(Switch sw, final String slot, final String title) {
        if (sw == null) return;
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, final boolean shouldHide) {
                if (mUpdatingUI) return;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Set<String> cur = SystemTweaksHelper.getHiddenIcons(SystemTweaksActivity.this);
                        if (shouldHide) cur.add(slot);
                        else cur.remove(slot);
                        SystemTweaksHelper.setHiddenIcons(SystemTweaksActivity.this, cur);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                refreshIconBlacklistUI();
                                Toast.makeText(SystemTweaksActivity.this,
                                    title + ": " + (shouldHide ? "Скрыта в статус-баре ✓" : "Показана"),
                                    Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void refreshIconBlacklistUI() {
        Set<String> hidden = SystemTweaksHelper.getHiddenIcons(this);
        mUpdatingUI = true;
        try {
            if (swIconVpn != null) swIconVpn.setChecked(hidden.contains("vpn"));
            if (swIconAlarm != null) swIconAlarm.setChecked(hidden.contains("alarm_clock"));
            if (swIconBt != null) swIconBt.setChecked(hidden.contains("bluetooth"));
            if (swIconNfc != null) swIconNfc.setChecked(hidden.contains("nfc"));
        } finally {
            mUpdatingUI = false;
        }
        if (tvIconBlacklistSummary != null) {
            if (hidden.isEmpty()) {
                tvIconBlacklistSummary.setText("Все системные иконки видны. Включите тумблер, чтобы скрыть без Root.");
            } else {
                tvIconBlacklistSummary.setText("Скрыто иконок (" + hidden.size() + "): " + android.text.TextUtils.join(", ", hidden));
            }
        }
    }

    private void showIconChecklistDialog() {
        final SystemTweaksHelper.StatusBarIconSlot[] slots = SystemTweaksHelper.ICON_SLOTS;
        final Set<String> current = SystemTweaksHelper.getHiddenIcons(this);
        final String[] names = new String[slots.length];
        final boolean[] checked = new boolean[slots.length];
        for (int i = 0; i < slots.length; i++) {
            names[i] = slots[i].label + "  [" + slots[i].slot + "]";
            checked[i] = current.contains(slots[i].slot);
        }

        new AlertDialog.Builder(this)
            .setTitle("Отметьте иконки, которые нужно СКРЫТЬ")
            .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                    checked[which] = isChecked;
                }
            })
            .setPositiveButton("Применить", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final Set<String> updated = new LinkedHashSet<>(current);
                    for (int i = 0; i < slots.length; i++) {
                        if (checked[i]) updated.add(slots[i].slot);
                        else updated.remove(slots[i].slot);
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            SystemTweaksHelper.setHiddenIcons(SystemTweaksActivity.this, updated);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    refreshIconBlacklistUI();
                                    Toast.makeText(SystemTweaksActivity.this, "Статус-бар обновлён ✓", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            })
            .setNegativeButton("Отмена", null)
            .show();
    }
}
