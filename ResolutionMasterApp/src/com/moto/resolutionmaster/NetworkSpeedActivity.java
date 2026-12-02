package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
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

public class NetworkSpeedActivity extends Activity {

    private static final int REQ_POST_NOTIFICATIONS = 1002;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mUpdatingUI = false;

    private Button btnBack;
    private TextView tvNetSpeedSub;
    private Switch swNetSpeed;
    private Switch swNetSpeedHideIdle;
    private Switch swNetSpeedAutostart;
    private Switch swNetSpeedBits;
    private Button btnNetSpeedIconMode;
    private LinearLayout layoutNetSpeedOffset;
    private TextView tvNetSpeedOffsetVal;
    private SeekBar sbNetSpeedOffset;
    private TextView tvNetSpeedOffsetYVal;
    private SeekBar sbNetSpeedOffsetY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_network_speed);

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
        tvNetSpeedSub = findViewById(R.id.tv_net_speed_sub);
        swNetSpeed = findViewById(R.id.sw_net_speed);
        swNetSpeedHideIdle = findViewById(R.id.sw_net_speed_hide_idle);
        swNetSpeedAutostart = findViewById(R.id.sw_net_speed_autostart);
        swNetSpeedBits = findViewById(R.id.sw_net_speed_bits);
        btnNetSpeedIconMode = findViewById(R.id.btn_net_speed_icon_mode);
        layoutNetSpeedOffset = findViewById(R.id.layout_net_speed_offset);
        tvNetSpeedOffsetVal = findViewById(R.id.tv_net_speed_offset_val);
        sbNetSpeedOffset = findViewById(R.id.sb_net_speed_offset);
        tvNetSpeedOffsetYVal = findViewById(R.id.tv_net_speed_offset_y_val);
        sbNetSpeedOffsetY = findViewById(R.id.sb_net_speed_offset_y);

        if (swNetSpeed != null) {
            swNetSpeed.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    applyNetSpeedToggle(isChecked);
                }
            });
        }

        if (swNetSpeedHideIdle != null) {
            swNetSpeedHideIdle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    NetworkSpeedHelper.setHideOnIdleEnabled(NetworkSpeedActivity.this, isChecked);
                    updateUI();
                    Toast.makeText(NetworkSpeedActivity.this,
                        isChecked ? "💤 Индикатор будет скрываться при 0 КБ/с" : "📶 Индикатор виден всегда",
                        Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (swNetSpeedAutostart != null) {
            swNetSpeedAutostart.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    NetworkSpeedHelper.setAutoStartEnabled(NetworkSpeedActivity.this, isChecked);
                    updateUI();
                    Toast.makeText(NetworkSpeedActivity.this,
                        isChecked ? "🔄 Автозапуск после перезагрузки: Вкл" : "🔄 Автозапуск: Выкл",
                        Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (swNetSpeedBits != null) {
            swNetSpeedBits.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    NetworkSpeedHelper.setBitsMode(NetworkSpeedActivity.this, isChecked);
                    updateUI();
                    Toast.makeText(NetworkSpeedActivity.this,
                        isChecked ? "📊 Единицы: Кбит/с • Мбит/с" : "📊 Единицы: КБ/с • МБ/с",
                        Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (btnNetSpeedIconMode != null) {
            btnNetSpeedIconMode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final int mode = NetworkSpeedHelper.cycleIconMode(NetworkSpeedActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    Toast.makeText(NetworkSpeedActivity.this,
                                        "👁️ Вид индикатора: " + NetworkSpeedHelper.getIconModeLabel(mode),
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (sbNetSpeedOffset != null) {
            sbNetSpeedOffset.setMax(205);
            sbNetSpeedOffset.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int dp = 15 + progress;
                    if (tvNetSpeedOffsetVal != null) {
                        tvNetSpeedOffsetVal.setText(dp + " dp");
                    }
                    if (fromUser) {
                        NetworkSpeedHelper.setOverlayOffsetDp(NetworkSpeedActivity.this, dp);
                    }
                }

                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
        }

        if (sbNetSpeedOffsetY != null) {
            sbNetSpeedOffsetY.setMax(20);
            sbNetSpeedOffsetY.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int dp = progress - 10;
                    if (tvNetSpeedOffsetYVal != null) {
                        if (dp == 0) tvNetSpeedOffsetYVal.setText("0 dp (Авто)");
                        else if (dp > 0) tvNetSpeedOffsetYVal.setText("+" + dp + " dp (Ниже)");
                        else tvNetSpeedOffsetYVal.setText(dp + " dp (Выше)");
                    }
                    if (fromUser) {
                        NetworkSpeedHelper.setOverlayOffsetYDp(NetworkSpeedActivity.this, dp);
                    }
                }

                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
        }
    }

    private void applyNetSpeedToggle(final boolean enable) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int result = NetworkSpeedHelper.setEnabled(NetworkSpeedActivity.this, enable);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (result == NetworkSpeedHelper.RESULT_NEED_NOTIF_PERM) {
                            if (android.os.Build.VERSION.SDK_INT >= 33) {
                                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIFICATIONS);
                            } else {
                                Toast.makeText(NetworkSpeedActivity.this, "Разрешите уведомления для отображения скорости", Toast.LENGTH_LONG).show();
                            }
                        } else if (result == NetworkSpeedHelper.RESULT_NEED_OVERLAY_PERM) {
                            new AlertDialog.Builder(NetworkSpeedActivity.this)
                                .setTitle("Разрешение «Поверх других окон»")
                                .setMessage("Чтобы закрепить скорость интернета справа у батареи, разрешите отображение поверх других окон (или подключите Shizuku).")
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
                        } else if (result == NetworkSpeedHelper.RESULT_OK_NATIVE_ROOT) {
                            Toast.makeText(NetworkSpeedActivity.this, "📶 Нативный индикатор скорости Motorola активирован (Root)!", Toast.LENGTH_SHORT).show();
                        } else if (result == NetworkSpeedHelper.RESULT_OK_SERVICE) {
                            Toast.makeText(NetworkSpeedActivity.this, "📶 Скорость интернета в статус-баре включена!", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(NetworkSpeedActivity.this, "Индикатор скорости отключён", Toast.LENGTH_SHORT).show();
                        }
                        mHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                updateUI();
                            }
                        }, 150);
                    }
                });
            }
        }).start();
    }

    private void updateUI() {
        mUpdatingUI = true;
        try {
            boolean active = NetworkSpeedHelper.isActiveNow(this);
            boolean nativeRoot = NetworkSpeedHelper.isNativeRootActive(this);

            if (swNetSpeed != null) swNetSpeed.setChecked(active);
            if (tvNetSpeedSub != null) {
                if (active) {
                    tvNetSpeedSub.setText(nativeRoot ? "Активен (Native Root) ✓" : "Активен (Без Root) ✓");
                    tvNetSpeedSub.setTextColor(0xFF10B981);
                } else {
                    tvNetSpeedSub.setText("Без Root (оверлей) / Нативный слот с Root");
                    tvNetSpeedSub.setTextColor(0xFF9CA3AF);
                }
            }

            if (swNetSpeedHideIdle != null) swNetSpeedHideIdle.setChecked(NetworkSpeedHelper.isHideOnIdleEnabled(this));
            if (swNetSpeedAutostart != null) swNetSpeedAutostart.setChecked(NetworkSpeedHelper.isAutoStartEnabled(this));
            if (swNetSpeedBits != null) swNetSpeedBits.setChecked(NetworkSpeedHelper.isBitsMode(this));

            int iconMode = NetworkSpeedHelper.getIconMode(this);
            if (btnNetSpeedIconMode != null) {
                btnNetSpeedIconMode.setText("👁️ Вид: " + NetworkSpeedHelper.getIconModeLabel(iconMode));
            }
            if (layoutNetSpeedOffset != null) {
                layoutNetSpeedOffset.setVisibility(iconMode == NetworkSpeedHelper.ICON_MODE_RIGHT_OVERLAY ? View.VISIBLE : View.GONE);
            }

            int offsetDp = NetworkSpeedHelper.getOverlayOffsetDp(this);
            if (tvNetSpeedOffsetVal != null) tvNetSpeedOffsetVal.setText(offsetDp + " dp");
            if (sbNetSpeedOffset != null) sbNetSpeedOffset.setProgress(Math.max(0, offsetDp - 15));

            int offsetYDp = NetworkSpeedHelper.getOverlayOffsetYDp(this);
            if (tvNetSpeedOffsetYVal != null) {
                if (offsetYDp == 0) tvNetSpeedOffsetYVal.setText("0 dp (Авто)");
                else if (offsetYDp > 0) tvNetSpeedOffsetYVal.setText("+" + offsetYDp + " dp (Ниже)");
                else tvNetSpeedOffsetYVal.setText(offsetYDp + " dp (Выше)");
            }
            if (sbNetSpeedOffsetY != null) sbNetSpeedOffsetY.setProgress(Math.max(0, Math.min(20, offsetYDp + 10)));
        } finally {
            mUpdatingUI = false;
        }
    }
}
