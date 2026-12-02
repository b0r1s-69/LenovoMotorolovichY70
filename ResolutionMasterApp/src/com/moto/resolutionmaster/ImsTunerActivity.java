package com.moto.resolutionmaster;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Activity for unlocking VoLTE, VoWiFi, VoNR, 5G SA, Cross-SIM, ViLTE, UT/LTE+,
 * and optional IMS APN via {@link ImsTunerInstrumentation}.
 */
public class ImsTunerActivity extends Activity {

    private Button btnBack;
    private Button btnSim1;
    private Button btnSim2;
    private Button btnApply;
    private Button btnRefresh;
    private Button btnReset;

    private TextView tvPrivBadge;
    private TextView tvSimStatus;

    private Switch swVolte;
    private Switch swVowifi;
    private Switch swWfcRoaming;
    private Switch swVonr;
    private Switch swSa;
    private Switch swCrossSim;
    private Switch swVt;
    private Switch swUtLtePlus;
    private Switch swCreateApn;
    private Switch swAutoBoot;

    private final List<ImsTunerHelper.SimStatus> mSims = new ArrayList<>();
    private int mSelectedIdx = 0;
    private boolean mUpdatingUI = false;
    private boolean mBusy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ims_tuner);

        initViews();
        setupListeners();
        loadData();
    }

    private void initViews() {
        btnBack = findViewById(R.id.btn_back);
        btnSim1 = findViewById(R.id.btn_sim_1);
        btnSim2 = findViewById(R.id.btn_sim_2);
        btnApply = findViewById(R.id.btn_ims_apply);
        btnRefresh = findViewById(R.id.btn_ims_refresh);
        btnReset = findViewById(R.id.btn_ims_reset);

        tvPrivBadge = findViewById(R.id.tv_ims_priv_badge);
        tvSimStatus = findViewById(R.id.tv_ims_sim_status);

        swVolte = findViewById(R.id.sw_ims_volte);
        swVowifi = findViewById(R.id.sw_ims_vowifi);
        swWfcRoaming = findViewById(R.id.sw_ims_wfc_roaming);
        swVonr = findViewById(R.id.sw_ims_vonr);
        swSa = findViewById(R.id.sw_ims_5g_sa);
        swCrossSim = findViewById(R.id.sw_ims_cross_sim);
        swVt = findViewById(R.id.sw_ims_vt);
        swUtLtePlus = findViewById(R.id.sw_ims_ut_lteplus);
        swCreateApn = findViewById(R.id.sw_ims_create_apn);
        swAutoBoot = findViewById(R.id.sw_ims_auto_boot);
    }

    private void setupListeners() {
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { finish(); }
            });
        }
        if (btnSim1 != null) {
            btnSim1.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mSelectedIdx = 0;
                    renderSelectedSim();
                }
            });
        }
        if (btnSim2 != null) {
            btnSim2.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mSims.size() > 1) {
                        mSelectedIdx = 1;
                        renderSelectedSim();
                    }
                }
            });
        }
        if (swAutoBoot != null) {
            swAutoBoot.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (mUpdatingUI) return;
                    ImsTunerHelper.setAutoBootEnabled(ImsTunerActivity.this, isChecked);
                }
            });
        }
        if (btnRefresh != null) {
            btnRefresh.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { loadData(); }
            });
        }
        if (btnApply != null) {
            btnApply.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyCurrentSim(); }
            });
        }
        if (btnReset != null) {
            btnReset.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { resetCurrentSim(); }
            });
        }
    }

    private void loadData() {
        if (mBusy) return;
        setBusy(true, "Опрос SIM и CarrierConfig...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean hasRoot = ShellHelper.isRootAvailable();
                final boolean hasShizuku = ShellHelper.isShizukuPermissionGranted();
                final List<ImsTunerHelper.SimStatus> queried =
                        (hasRoot || hasShizuku) ? ImsTunerHelper.querySims(ImsTunerActivity.this) : new ArrayList<ImsTunerHelper.SimStatus>();

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false, null);
                        if (tvPrivBadge != null) {
                            if (hasRoot) {
                                tvPrivBadge.setText("Root ✓");
                                tvPrivBadge.setTextColor(0xFF10B981);
                            } else if (hasShizuku) {
                                tvPrivBadge.setText("Shizuku ✓");
                                tvPrivBadge.setTextColor(0xFF06B6D4);
                            } else {
                                tvPrivBadge.setText("Нужен Shizuku / Root");
                                tvPrivBadge.setTextColor(0xFFF59E0B);
                            }
                        }
                        mSims.clear();
                        mSims.addAll(queried);
                        if (mSelectedIdx >= mSims.size()) mSelectedIdx = 0;

                        if (!hasRoot && !hasShizuku) {
                            if (tvSimStatus != null) {
                                tvSimStatus.setText("⚠️ Подключите Shizuku или Root на главном экране для чтения и разблокировки IMS / VoWiFi.");
                            }
                            updateSimButtons();
                            return;
                        }
                        updateSimButtons();
                        renderSelectedSim();
                    }
                });
            }
        }).start();
    }

    private void updateSimButtons() {
        if (btnSim1 != null) {
            if (!mSims.isEmpty()) {
                ImsTunerHelper.SimStatus s0 = mSims.get(0);
                btnSim1.setText("SIM " + (s0.slot + 1) + ": " + s0.name);
            } else {
                btnSim1.setText("SIM 1");
            }
            btnSim1.setTextColor(mSelectedIdx == 0 ? 0xFF3D82F6 : 0xFF9CA3AF);
        }
        if (btnSim2 != null) {
            if (mSims.size() > 1) {
                ImsTunerHelper.SimStatus s1 = mSims.get(1);
                btnSim2.setVisibility(View.VISIBLE);
                btnSim2.setText("SIM " + (s1.slot + 1) + ": " + s1.name);
                btnSim2.setTextColor(mSelectedIdx == 1 ? 0xFF3D82F6 : 0xFF9CA3AF);
            } else {
                btnSim2.setVisibility(View.GONE);
            }
        }
    }

    private void renderSelectedSim() {
        updateSimButtons();
        mUpdatingUI = true;
        try {
            if (swAutoBoot != null) {
                swAutoBoot.setChecked(ImsTunerHelper.isAutoBootEnabled(this));
            }
            if (mSims.isEmpty()) {
                if (tvSimStatus != null) {
                    tvSimStatus.setText("Активные SIM-карты не обнаружены или статус не получен.");
                }
                return;
            }
            ImsTunerHelper.SimStatus sim = mSims.get(mSelectedIdx);
            if (tvSimStatus != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("Оператор: ").append(sim.name)
                  .append(" (PLMN: ").append(sim.plmn.isEmpty() ? "—" : sim.plmn)
                  .append(", subId=").append(sim.subId).append(")\n");
                sb.append("Регистрация IMS: ").append(sim.imsReg ? "Зарегистрирован ✓" : "Не зарегистрирован ✕").append("\n");
                sb.append("Профиль CarrierConfig: ").append(sim.overrideActive ? "Патч Моторолыча активен ✓" : "Сток").append("\n");
                sb.append("Тумблеры в системе: VoLTE=").append(sim.userAdvCalling ? "Вкл" : "Выкл")
                  .append(" • VoWiFi=").append(sim.userWfc ? "Вкл" : "Выкл")
                  .append(" • IMS APN=").append(sim.hasImsApn ? "Есть ✓" : "Нет").append("\n");
                sb.append("Флаги профиля: ").append(sim.getActiveSummary());
                tvSimStatus.setText(sb.toString());
            }

            ImsTunerHelper.ApplyOptions opt = ImsTunerHelper.loadSavedOptionsOrFromStatus(this, sim);
            if (swVolte != null) swVolte.setChecked(opt.volte);
            if (swVowifi != null) swVowifi.setChecked(opt.vowifi);
            if (swWfcRoaming != null) swWfcRoaming.setChecked(opt.wfcRoam);
            if (swVonr != null) swVonr.setChecked(opt.vonr);
            if (swSa != null) swSa.setChecked(opt.sa);
            if (swCrossSim != null) swCrossSim.setChecked(opt.crossSim);
            if (swVt != null) swVt.setChecked(opt.vt);
            if (swUtLtePlus != null) swUtLtePlus.setChecked(opt.ut || opt.ltePlus);
            if (swCreateApn != null) swCreateApn.setChecked(opt.createImsApn);
        } finally {
            mUpdatingUI = false;
        }
    }

    private void applyCurrentSim() {
        if (mBusy || mSims.isEmpty()) {
            if (mSims.isEmpty()) Toast.makeText(this, "Нет активной SIM для применения", Toast.LENGTH_SHORT).show();
            return;
        }
        final ImsTunerHelper.SimStatus sim = mSims.get(mSelectedIdx);
        final ImsTunerHelper.ApplyOptions opt = new ImsTunerHelper.ApplyOptions();
        opt.volte = swVolte != null && swVolte.isChecked();
        opt.vowifi = swVowifi != null && swVowifi.isChecked();
        opt.wfcRoam = swWfcRoaming != null && swWfcRoaming.isChecked();
        opt.vonr = swVonr != null && swVonr.isChecked();
        opt.sa = swSa != null && swSa.isChecked();
        opt.crossSim = swCrossSim != null && swCrossSim.isChecked();
        opt.vt = swVt != null && swVt.isChecked();
        boolean utLte = swUtLtePlus != null && swUtLtePlus.isChecked();
        opt.ut = utLte;
        opt.ltePlus = utLte;
        opt.createImsApn = swCreateApn != null && swCreateApn.isChecked();

        setBusy(true, "Применение CarrierConfig и перезапуск IMS...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ImsTunerHelper.ActionResult res =
                        ImsTunerHelper.applyForSim(ImsTunerActivity.this, sim.subId, sim.slot, opt);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false, null);
                        if (res.ok) {
                            String msg = "Применено ✓";
                            try {
                                JSONObject o = new JSONObject(res.payload);
                                boolean reg = o.optBoolean("imsReg", false);
                                boolean pers = o.optBoolean("persistent", false);
                                boolean apn = o.optBoolean("apnCreated", false);
                                msg = "Применено ✓ (" + (pers ? "persistent" : "runtime")
                                        + (apn ? ", +IMS APN" : "")
                                        + ") • IMS: " + (reg ? "Зарегистрирован ✓" : "Ожидает");
                            } catch (Throwable ignored) {}
                            Toast.makeText(ImsTunerActivity.this, msg, Toast.LENGTH_LONG).show();
                            loadData();
                        } else {
                            Toast.makeText(ImsTunerActivity.this, "Ошибка: " + res.error, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void resetCurrentSim() {
        if (mBusy || mSims.isEmpty()) return;
        final ImsTunerHelper.SimStatus sim = mSims.get(mSelectedIdx);
        setBusy(true, "Сброс CarrierConfig на сток...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ImsTunerHelper.ActionResult res =
                        ImsTunerHelper.resetSim(ImsTunerActivity.this, sim.subId, sim.slot);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false, null);
                        if (res.ok) {
                            Toast.makeText(ImsTunerActivity.this, "Профиль SIM сброшен на сток ✓", Toast.LENGTH_SHORT).show();
                            loadData();
                        } else {
                            Toast.makeText(ImsTunerActivity.this, "Ошибка сброса: " + res.error, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void setBusy(boolean busy, String statusText) {
        mBusy = busy;
        if (btnApply != null) btnApply.setEnabled(!busy);
        if (btnRefresh != null) btnRefresh.setEnabled(!busy);
        if (btnReset != null) btnReset.setEnabled(!busy);
        if (busy && statusText != null && tvSimStatus != null) {
            tvSimStatus.setText(statusText);
        }
    }
}
