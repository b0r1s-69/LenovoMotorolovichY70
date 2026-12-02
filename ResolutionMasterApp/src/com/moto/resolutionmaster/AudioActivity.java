package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

public class AudioActivity extends Activity {

    private boolean mUpdatingUI = false;

    private Button btnBack;
    private Switch swAudioBtAbsVol;
    private Switch swAudioSafeVol;
    private TextView tvMediaVolumeVal;
    private SeekBar sbMediaVolume;
    private Button btnOpenMultiVolume;
    private Button btnOpenDolby;
    private TextView tvAudioDiag;
    private Button btnAudioApplyCombo;
    private TextView tvAudioKsuSub;
    private Switch swAudioKsuModule;

    // Silent Schedule Views
    private TextView tvSilentStatus;
    private Button btnSilentGrantPerms;
    private Button btnSilentAddProfile;
    private Button btnSilentToggleNow;
    private LinearLayout layoutSilentProfiles;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio);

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
        swAudioBtAbsVol = findViewById(R.id.sw_audio_bt_abs_vol);
        swAudioSafeVol = findViewById(R.id.sw_audio_safe_vol);
        tvMediaVolumeVal = findViewById(R.id.tv_media_volume_val);
        sbMediaVolume = findViewById(R.id.sb_media_volume);
        btnOpenMultiVolume = findViewById(R.id.btn_open_multivolume);
        btnOpenDolby = findViewById(R.id.btn_open_dolby);
        tvAudioDiag = findViewById(R.id.tv_audio_diag);
        btnAudioApplyCombo = findViewById(R.id.btn_audio_apply_combo);
        tvAudioKsuSub = findViewById(R.id.tv_audio_ksu_sub);
        swAudioKsuModule = findViewById(R.id.sw_audio_ksu_module);

        tvSilentStatus = findViewById(R.id.tv_silent_schedule_status);
        btnSilentGrantPerms = findViewById(R.id.btn_silent_grant_perms);
        btnSilentAddProfile = findViewById(R.id.btn_silent_add_profile);
        btnSilentToggleNow = findViewById(R.id.btn_silent_toggle_now);
        layoutSilentProfiles = findViewById(R.id.layout_silent_profiles);

        if (swAudioBtAbsVol != null) {
            swAudioBtAbsVol.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            boolean cur = AudioHelper.isBluetoothAbsoluteVolumeDisabled(AudioActivity.this);
                            if (cur != isChecked) {
                                AudioHelper.toggleBluetoothAbsoluteVolume(AudioActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    boolean disabled = AudioHelper.isBluetoothAbsoluteVolumeDisabled(AudioActivity.this);
                                    Toast.makeText(AudioActivity.this,
                                        "Раздельная громкость BT: " + (disabled ? "Включена 🎧" : "Выключена (Сток)"),
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swAudioSafeVol != null) {
            swAudioSafeVol.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                    if (mUpdatingUI) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            boolean cur = AudioHelper.isSafeVolumeBypassed(AudioActivity.this);
                            if (cur != isChecked) {
                                AudioHelper.toggleSafeVolumeBypass(AudioActivity.this);
                            }
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    boolean bypassed = AudioHelper.isSafeVolumeBypassed(AudioActivity.this);
                                    Toast.makeText(AudioActivity.this,
                                        "Обход лимита громкости: " + (bypassed ? "Активен 🛡️" : "Выключен (Сток)"),
                                        Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (sbMediaVolume != null) {
            int curVol = AudioHelper.getMediaVolumePercent(this);
            sbMediaVolume.setProgress(curVol);
            if (tvMediaVolumeVal != null) tvMediaVolumeVal.setText(curVol + "%");

            sbMediaVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && tvMediaVolumeVal != null) {
                        tvMediaVolumeVal.setText(progress + "%");
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    final int progress = seekBar.getProgress();
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            AudioHelper.setMediaVolumePercent(AudioActivity.this, progress);
                        }
                    }).start();
                    if (tvMediaVolumeVal != null) tvMediaVolumeVal.setText(progress + "%");
                }
            });
        }

        if (btnOpenMultiVolume != null) {
            btnOpenMultiVolume.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AudioHelper.launchMultiVolume(AudioActivity.this);
                }
            });
        }

        if (btnOpenDolby != null) {
            btnOpenDolby.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AudioHelper.launchDolbyAtmos(AudioActivity.this);
                }
            });
        }

        if (btnAudioApplyCombo != null) {
            btnAudioApplyCombo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            AudioHelper.applyFullBtAudioFix(AudioActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    updateUI();
                                    Toast.makeText(AudioActivity.this,
                                        "Применено! Переподключите BT-наушники для сброса потолка громкости",
                                        Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (swAudioKsuModule != null) {
            swAudioKsuModule.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, final boolean install) {
                    if (mUpdatingUI) return;
                    swAudioKsuModule.setEnabled(false);
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            AudioHelper.AudioDiagnostics diag = AudioHelper.getDiagnostics(AudioActivity.this);
                            if (!diag.hasRoot) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        swAudioKsuModule.setEnabled(true);
                                        updateUI();
                                        Toast.makeText(AudioActivity.this,
                                            "🔒 Для создания /data/adb/modules/ksu_bt_audio требуется Root", Toast.LENGTH_LONG).show();
                                    }
                                });
                                return;
                            }
                            final boolean ok = install
                                ? AudioHelper.installKsuBtAudioModule(AudioActivity.this)
                                : AudioHelper.removeKsuBtAudioModule(AudioActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    swAudioKsuModule.setEnabled(true);
                                    updateUI();
                                    Toast.makeText(AudioActivity.this,
                                        ok ? (install
                                            ? "Модуль ksu_bt_audio установлен ✓ Перезагрузите устройство для 20 шагов"
                                            : "Модуль ksu_bt_audio удалён (перезагрузите устройство)")
                                           : "Не удалось изменить /data/adb/modules/ksu_bt_audio",
                                        Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnSilentGrantPerms != null) {
            btnSilentGrantPerms.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final boolean grantedViaShell = SilentScheduleHelper.tryGrantPermissionsViaShell(AudioActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    refreshSilentScheduleUI();
                                    if (grantedViaShell) {
                                        Toast.makeText(AudioActivity.this, "Разрешения для расписания выданы ✓", Toast.LENGTH_SHORT).show();
                                    } else if (!SilentScheduleHelper.hasPolicyAccess(AudioActivity.this)) {
                                        SilentScheduleHelper.openNotificationPolicySettings(AudioActivity.this);
                                    } else if (!SilentScheduleHelper.hasExactAlarmAccess(AudioActivity.this)) {
                                        SilentScheduleHelper.openExactAlarmSettings(AudioActivity.this);
                                    }
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnSilentAddProfile != null) {
            btnSilentAddProfile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showProfileEditorDialog(null);
                }
            });
        }

        if (btnSilentToggleNow != null) {
            btnSilentToggleNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            SilentScheduleHelper.tryGrantPermissionsViaShell(AudioActivity.this);
                            final boolean ok = SilentScheduleHelper.toggleManualSilentNow(AudioActivity.this);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    refreshSilentScheduleUI();
                                    if (!ok && !SilentScheduleHelper.hasPolicyAccess(AudioActivity.this)) {
                                        Toast.makeText(AudioActivity.this,
                                                "Выдайте доступ «Не беспокоить» выше для режима Без звука",
                                                Toast.LENGTH_LONG).show();
                                    } else {
                                        Toast.makeText(AudioActivity.this,
                                                "Режим: " + SilentScheduleHelper.getCurrentRingerLabel(AudioActivity.this),
                                                Toast.LENGTH_SHORT).show();
                                    }
                                }
                            });
                        }
                    }).start();
                }
            });
        }
    }

    private void updateUI() {
        mUpdatingUI = true;
        try {
            if (swAudioBtAbsVol != null) {
                swAudioBtAbsVol.setChecked(AudioHelper.isBluetoothAbsoluteVolumeDisabled(this));
            }
            if (swAudioSafeVol != null) {
                swAudioSafeVol.setChecked(AudioHelper.isSafeVolumeBypassed(this));
            }

            int curVol = AudioHelper.getMediaVolumePercent(this);
            if (sbMediaVolume != null) sbMediaVolume.setProgress(curVol);
            if (tvMediaVolumeVal != null) tvMediaVolumeVal.setText(curVol + "%");
        } finally {
            mUpdatingUI = false;
        }

        refreshSilentScheduleUI();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final AudioHelper.AudioDiagnostics d = AudioHelper.getDiagnostics(AudioActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (tvAudioDiag != null) {
                            String missingPropNote = d.hasRoot ? "—" : "— (нужен Root / KSU)";
                            tvAudioDiag.setText(
                                "bluetooth_disable_absolute_volume = " + d.absVolSetting +
                                "\naudio_safe_volume_state = " + d.safeVolState + (d.safeVolState == 1 ? " (DISABLED ✓)" : (d.safeVolState == 3 ? " (ACTIVE)" : "")) +
                                "\nSTREAM_MUSIC Max шагов = " + d.streamMaxSteps + (d.propVolSteps.isEmpty() ? "" : " (prop=" + d.propVolSteps + ")") +
                                "\npersist.bluetooth.disableabsvol = " + (d.propDisableAbsVol.isEmpty() ? missingPropNote : d.propDisableAbsVol) +
                                "\naudio.safemedia.bypass = " + (d.propSafeBypass.isEmpty() ? missingPropNote : d.propSafeBypass) +
                                "\nKSU-модуль ksu_bt_audio = " + (d.ksuModuleInstalled ? "Установлен ✓" : "Нет") +
                                (d.hasRoot ? "" : "\n⚠️ Без Root prop-флаги закрыты SELinux: при переподключении BT-устройство может вернуть свой потолок (докрутите громкость кнопками на самих наушниках) или поставьте KSU-модуль с Root.")
                            );
                        }
                        mUpdatingUI = true;
                        try {
                            if (swAudioKsuModule != null) {
                                swAudioKsuModule.setChecked(d.ksuModuleInstalled);
                            }
                            if (tvAudioKsuSub != null) {
                                if (!d.hasRoot) {
                                    tvAudioKsuSub.setText("🔒 Требуется Root (Magisk / KernelSU)");
                                    tvAudioKsuSub.setTextColor(0xFFF59E0B);
                                } else if (d.ksuModuleInstalled) {
                                    tvAudioKsuSub.setText("Установлен ✓ • 20 шагов и BT-флаги на старте");
                                    tvAudioKsuSub.setTextColor(0xFF10B981);
                                } else {
                                    tvAudioKsuSub.setText("Root активен • Включите для 20 шагов громкости");
                                    tvAudioKsuSub.setTextColor(0xFF06B6D4);
                                }
                            }
                        } finally {
                            mUpdatingUI = false;
                        }
                    }
                });
            }
        }).start();
    }

    private void refreshSilentScheduleUI() {
        boolean hasPolicy = SilentScheduleHelper.hasPolicyAccess(this);
        boolean hasAlarm = SilentScheduleHelper.hasExactAlarmAccess(this);

        if (btnSilentGrantPerms != null) {
            btnSilentGrantPerms.setVisibility((hasPolicy && hasAlarm) ? View.GONE : View.VISIBLE);
        }

        if (btnSilentToggleNow != null) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            boolean isNormal = am == null || am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
            btnSilentToggleNow.setText(isNormal ? "🔕 Тихо сейчас" : "🔊 Включить звук");
        }

        if (tvSilentStatus != null) {
            SilentScheduleHelper.ScheduleProfile active = SilentScheduleHelper.findActiveProfile(this);
            SilentScheduleHelper.NextTrigger next = SilentScheduleHelper.findNextTrigger(this);
            StringBuilder sb = new StringBuilder();
            sb.append("Режим сейчас: ").append(SilentScheduleHelper.getCurrentRingerLabel(this)).append("\n");
            sb.append("Доступ DND: ").append(hasPolicy ? "Есть ✓" : "Нет ✕")
              .append(" • Точные таймеры: ").append(hasAlarm ? "Есть ✓" : "Нет ✕").append("\n");
            if (active != null) {
                sb.append("Сейчас в окне: ").append(active.name)
                  .append(" (").append(active.getTimeRangeLabel()).append(")");
            } else if (next != null) {
                sb.append(next.isStart ? "Ближайший старт: " : "Ближайшее завершение: ")
                  .append(SilentScheduleHelper.formatTriggerTime(next.timeMs))
                  .append(" (").append(next.profile.name).append(")");
            } else {
                sb.append("Нет включённых расписаний");
            }
            tvSilentStatus.setText(sb.toString());
        }

        if (layoutSilentProfiles == null) return;
        layoutSilentProfiles.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        List<SilentScheduleHelper.ScheduleProfile> list = SilentScheduleHelper.loadProfiles(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Список пуст. Нажмите «➕ Новый профиль», чтобы добавить расписание.");
            empty.setTextColor(0xFF9CA3AF);
            empty.setTextSize(12f);
            empty.setPadding(8, 12, 8, 4);
            layoutSilentProfiles.addView(empty);
            return;
        }

        for (final SilentScheduleHelper.ScheduleProfile sp : list) {
            View row = inflater.inflate(R.layout.item_silent_profile, layoutSilentProfiles, false);
            TextView tvTitle = row.findViewById(R.id.tv_sp_title);
            TextView tvSub = row.findViewById(R.id.tv_sp_subtitle);
            TextView tvHint = row.findViewById(R.id.tv_sp_hint);
            final Switch sw = row.findViewById(R.id.sw_sp_enabled);

            if (tvTitle != null) tvTitle.setText(sp.name);
            if (tvSub != null) {
                tvSub.setText(sp.getTimeRangeLabel() + " • " + sp.getDaysLabel() + "\n"
                        + sp.getModeLabel() + (sp.muteMedia ? " • Медиа 0%" : ""));
            }
            if (tvHint != null) {
                boolean activeNow = SilentScheduleHelper.isProfileActiveAt(sp, java.util.Calendar.getInstance());
                tvHint.setText(activeNow ? "Активен в текущем интервале ✓ (нажмите для правки)" : "Нажмите на карточку, чтобы изменить");
                tvHint.setTextColor(activeNow ? 0xFF10B981 : 0xFF6B7280);
            }
            if (sw != null) {
                sw.setChecked(sp.enabled);
                sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, final boolean isChecked) {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                if (isChecked) {
                                    SilentScheduleHelper.tryGrantPermissionsViaShell(AudioActivity.this);
                                }
                                SilentScheduleHelper.setProfileEnabled(AudioActivity.this, sp.id, isChecked);
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        refreshSilentScheduleUI();
                                        if (isChecked && !SilentScheduleHelper.hasPolicyAccess(AudioActivity.this)) {
                                            Toast.makeText(AudioActivity.this,
                                                    "Профиль включён; выдайте доступ DND кнопкой выше",
                                                    Toast.LENGTH_LONG).show();
                                        }
                                    }
                                });
                            }
                        }).start();
                    }
                });
            }
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showProfileEditorDialog(sp);
                }
            });
            layoutSilentProfiles.addView(row);
        }
    }

    private void showProfileEditorDialog(final SilentScheduleHelper.ScheduleProfile existing) {
        final boolean isNew = (existing == null);
        final SilentScheduleHelper.ScheduleProfile draft = new SilentScheduleHelper.ScheduleProfile();
        if (existing != null) {
            draft.id = existing.id;
            draft.name = existing.name;
            draft.enabled = existing.enabled;
            draft.mode = existing.mode;
            draft.startHour = existing.startHour;
            draft.startMinute = existing.startMinute;
            draft.endHour = existing.endHour;
            draft.endMinute = existing.endMinute;
            draft.daysMask = existing.daysMask;
            draft.muteMedia = existing.muteMedia;
        } else {
            draft.id = 0;
            draft.name = "Мой профиль";
            draft.enabled = true;
            draft.mode = SilentScheduleHelper.MODE_SILENT;
            draft.startHour = 23;
            draft.startMinute = 0;
            draft.endHour = 7;
            draft.endMinute = 0;
            draft.daysMask = SilentScheduleHelper.ALL_DAYS_MASK;
            draft.muteMedia = false;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad / 2, pad, pad / 2);

        final EditText etName = new EditText(this);
        etName.setHint("Название профиля");
        etName.setText(draft.name);
        root.addView(etName);

        // Mode RadioGroup
        final RadioGroup rgMode = new RadioGroup(this);
        rgMode.setOrientation(RadioGroup.VERTICAL);
        final RadioButton rbSilent = new RadioButton(this);
        rbSilent.setText("🔇 Без звука (будильники звонят)");
        final RadioButton rbVibrate = new RadioButton(this);
        rbVibrate.setText("📳 Только вибрация");
        final RadioButton rbDnd = new RadioButton(this);
        rbDnd.setText("🌙 Не беспокоить (DND)");
        rgMode.addView(rbSilent);
        rgMode.addView(rbVibrate);
        rgMode.addView(rbDnd);
        if (draft.mode == SilentScheduleHelper.MODE_VIBRATE) rbVibrate.setChecked(true);
        else if (draft.mode == SilentScheduleHelper.MODE_DND) rbDnd.setChecked(true);
        else rbSilent.setChecked(true);
        root.addView(rgMode);

        // Time pickers row
        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setPadding(0, pad / 2, 0, pad / 2);
        final Button btnStart = new Button(this);
        final Button btnEnd = new Button(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnStart.setLayoutParams(lp);
        btnEnd.setLayoutParams(lp);
        btnStart.setAllCaps(false);
        btnEnd.setAllCaps(false);
        btnStart.setText(String.format(Locale.US, "С: %02d:%02d", draft.startHour, draft.startMinute));
        btnEnd.setText(String.format(Locale.US, "До: %02d:%02d", draft.endHour, draft.endMinute));
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(AudioActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                        draft.startHour = hourOfDay;
                        draft.startMinute = minute;
                        btnStart.setText(String.format(Locale.US, "С: %02d:%02d", hourOfDay, minute));
                    }
                }, draft.startHour, draft.startMinute, true).show();
            }
        });
        btnEnd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(AudioActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                        draft.endHour = hourOfDay;
                        draft.endMinute = minute;
                        btnEnd.setText(String.format(Locale.US, "До: %02d:%02d", hourOfDay, minute));
                    }
                }, draft.endHour, draft.endMinute, true).show();
            }
        });
        timeRow.addView(btnStart);
        timeRow.addView(btnEnd);
        root.addView(timeRow);

        // Day checkboxes (2 compact rows)
        TextView tvDays = new TextView(this);
        tvDays.setText("Дни недели:");
        tvDays.setTextSize(12f);
        root.addView(tvDays);

        final String[] dayLabels = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        final CheckBox[] dayBoxes = new CheckBox[7];
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(dayLabels[i]);
            cb.setChecked((draft.daysMask & (1 << i)) != 0);
            dayBoxes[i] = cb;
            if (i < 4) row1.addView(cb);
            else row2.addView(cb);
        }
        root.addView(row1);
        root.addView(row2);

        final CheckBox cbMuteMedia = new CheckBox(this);
        cbMuteMedia.setText("Глушить мультимедиа (0%) на время профиля");
        cbMuteMedia.setChecked(draft.muteMedia);
        root.addView(cbMuteMedia);

        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        scroller.addView(root);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Новый профиль расписания" : "Настройка профиля")
                .setView(scroller)
                .setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String n = etName.getText().toString().trim();
                        draft.name = n.isEmpty() ? "Без имени" : n;
                        if (rbVibrate.isChecked()) draft.mode = SilentScheduleHelper.MODE_VIBRATE;
                        else if (rbDnd.isChecked()) draft.mode = SilentScheduleHelper.MODE_DND;
                        else draft.mode = SilentScheduleHelper.MODE_SILENT;

                        int mask = 0;
                        for (int i = 0; i < 7; i++) {
                            if (dayBoxes[i].isChecked()) mask |= (1 << i);
                        }
                        draft.daysMask = mask;
                        draft.muteMedia = cbMuteMedia.isChecked();

                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                if (draft.enabled) {
                                    SilentScheduleHelper.tryGrantPermissionsViaShell(AudioActivity.this);
                                }
                                SilentScheduleHelper.upsertProfile(AudioActivity.this, draft);
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        refreshSilentScheduleUI();
                                        Toast.makeText(AudioActivity.this, "Профиль «" + draft.name + "» сохранён ✓", Toast.LENGTH_SHORT).show();
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .setNegativeButton("Отмена", null);

        if (!isNew) {
            builder.setNeutralButton("Удалить", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    SilentScheduleHelper.deleteProfile(AudioActivity.this, existing.id);
                    refreshSilentScheduleUI();
                    Toast.makeText(AudioActivity.this, "Профиль удалён", Toast.LENGTH_SHORT).show();
                }
            });
        }
        builder.show();
    }
}
