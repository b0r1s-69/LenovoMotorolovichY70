package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AppCloneActivity extends Activity {

    private TextView tvCloneStatus;
    private EditText etSearch;
    private Button btnFilterAll;
    private Button btnFilterCloned;
    private Button btnOpenStock;
    private Button btnRemoveProfile;
    private ProgressBar pbLoading;
    private ListView lvApps;

    private final List<AppCloneHelper.CloneAppItem> allApps = new ArrayList<>();
    private final List<AppCloneHelper.CloneAppItem> filteredApps = new ArrayList<>();
    private final List<Integer> activeCloneUsers = new ArrayList<>();
    private CloneAdapter adapter;
    private boolean onlyCloned = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_clone);

        Button btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        tvCloneStatus = findViewById(R.id.tv_clone_status);
        etSearch = findViewById(R.id.et_search_clone);
        btnFilterAll = findViewById(R.id.btn_clone_filter_all);
        btnFilterCloned = findViewById(R.id.btn_clone_filter_cloned);
        btnOpenStock = findViewById(R.id.btn_open_stock_clone);
        btnRemoveProfile = findViewById(R.id.btn_remove_clone_profile);
        pbLoading = findViewById(R.id.pb_loading_clone);
        lvApps = findViewById(R.id.lv_clone_apps);

        adapter = new CloneAdapter();
        if (lvApps != null) {
            lvApps.setAdapter(adapter);
            lvApps.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    if (position >= 0 && position < filteredApps.size()) {
                        onAppClicked(filteredApps.get(position));
                    }
                }
            });
        }

        if (btnOpenStock != null) {
            btnOpenStock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final SystemTweaksHelper.LaunchResult res =
                                SystemTweaksHelper.enableAndLaunch(AppCloneActivity.this, SystemTweaksHelper.COMP_CLONED_APPS);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (!res.launched) {
                                        Toast.makeText(AppCloneActivity.this, res.message, Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                        }
                    }).start();
                }
            });
        }

        if (btnFilterAll != null) {
            btnFilterAll.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onlyCloned = false;
                    updateFilterButtons();
                    applyFilter();
                }
            });
        }

        if (btnFilterCloned != null) {
            btnFilterCloned.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onlyCloned = true;
                    updateFilterButtons();
                    applyFilter();
                }
            });
        }

        if (btnRemoveProfile != null) {
            btnRemoveProfile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
                        Toast.makeText(AppCloneActivity.this, "Требуется Shizuku или Root", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    new AlertDialog.Builder(AppCloneActivity.this)
                        .setTitle("Удалить профиль клона?")
                        .setMessage("Полностью удалит системный профиль CloneApps (" + activeCloneUsers + ") вместе со всеми клонированными приложениями, данными и фоновыми системными копиями (Google Play, Gboard и т.д.).")
                        .setPositiveButton("Удалить профиль", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Toast.makeText(AppCloneActivity.this, "⏳ Удаление профиля клона...", Toast.LENGTH_SHORT).show();
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        final AppCloneHelper.CloneResult res = AppCloneHelper.removeAllCloneProfiles(AppCloneActivity.this);
                                        runOnUiThread(new Runnable() {
                                            @Override
                                            public void run() {
                                                Toast.makeText(AppCloneActivity.this, res.message, Toast.LENGTH_LONG).show();
                                                loadData();
                                            }
                                        });
                                    }
                                }).start();
                            }
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                }
            });
        }

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    applyFilter();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        updateFilterButtons();
        loadData();
    }

    private void updateFilterButtons() {
        if (btnFilterAll != null) {
            btnFilterAll.setBackgroundResource(onlyCloned ? R.drawable.btn_chip : R.drawable.btn_primary);
            btnFilterAll.setTextColor(onlyCloned ? 0xFFD1D5DB : 0xFFFFFFFF);
        }
        if (btnFilterCloned != null) {
            btnFilterCloned.setBackgroundResource(onlyCloned ? R.drawable.btn_primary : R.drawable.btn_chip);
            btnFilterCloned.setTextColor(onlyCloned ? 0xFFFFFFFF : 0xFFD1D5DB);
        }
    }

    private void loadData() {
        if (pbLoading != null) pbLoading.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean hasShell = ShellHelper.isShizukuPermissionGranted() || ShellHelper.isRootAvailable();
                final List<Integer> cloneUsers = AppCloneHelper.getCloneUserIds(AppCloneActivity.this);
                final List<AppCloneHelper.CloneAppItem> list = AppCloneHelper.loadApps(AppCloneActivity.this, false);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (pbLoading != null) pbLoading.setVisibility(View.GONE);
                        allApps.clear();
                        allApps.addAll(list);
                        activeCloneUsers.clear();
                        if (cloneUsers != null) activeCloneUsers.addAll(cloneUsers);
                        if (btnRemoveProfile != null) {
                            boolean hasProf = !activeCloneUsers.isEmpty() && hasShell;
                            btnRemoveProfile.setVisibility(hasProf ? View.VISIBLE : View.GONE);
                            if (hasProf) {
                                btnRemoveProfile.setText("🗑️ Удалить профиль клона " + activeCloneUsers + " (и системные копии)");
                            }
                        }
                        applyFilter();

                        if (tvCloneStatus != null) {
                            if (!hasShell) {
                                tvCloneStatus.setText("⚠️ Требуется Shizuku или Root для клонирования");
                                tvCloneStatus.setTextColor(0xFFF59E0B);
                            } else {
                                int clonedCount = 0;
                                for (AppCloneHelper.CloneAppItem item : list) {
                                    if (item.cloneUserId > 0) clonedCount++;
                                }
                                tvCloneStatus.setText("Moto AppClone готов ✓ • Приложений: " + list.size()
                                    + " • Клонировано: " + clonedCount
                                    + (cloneUsers.isEmpty() ? "" : (" (профиль " + cloneUsers + ")")));
                                tvCloneStatus.setTextColor(0xFF10B981);
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void applyFilter() {
        String q = (etSearch != null && etSearch.getText() != null)
            ? etSearch.getText().toString().trim().toLowerCase(Locale.ROOT)
            : "";
        filteredApps.clear();
        for (AppCloneHelper.CloneAppItem item : allApps) {
            if (onlyCloned && item.cloneUserId <= 0) continue;
            if (!q.isEmpty()) {
                boolean match = item.label.toLowerCase(Locale.ROOT).contains(q)
                    || item.packageName.toLowerCase(Locale.ROOT).contains(q);
                if (!match) continue;
            }
            filteredApps.add(item);
        }
        adapter.notifyDataSetChanged();
    }

    private void onAppClicked(final AppCloneHelper.CloneAppItem item) {
        if (!ShellHelper.isShizukuPermissionGranted() && !ShellHelper.isRootAvailable()) {
            Toast.makeText(this, "Подключите Shizuku на главном экране", Toast.LENGTH_LONG).show();
            return;
        }

        if (item.cloneUserId > 0) {
            final String[] actions = new String[] {
                "🚀 Открыть клон (Профиль #" + item.cloneUserId + ")",
                "📌 Ярлык на рабочий стол",
                "🗑️ Удалить клон"
            };
            new AlertDialog.Builder(this)
                .setTitle(item.label + " (Клон #" + item.cloneUserId + ")")
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final AppCloneHelper.CloneResult res =
                                        AppCloneHelper.launchClone(AppCloneActivity.this, item.packageName, item.cloneUserId);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (!res.success) {
                                                Toast.makeText(AppCloneActivity.this, res.message, Toast.LENGTH_LONG).show();
                                            }
                                        }
                                    });
                                }
                            }).start();
                        } else if (which == 1) {
                            AppCloneHelper.CloneResult pinRes = AppCloneHelper.pinCloneShortcut(
                                AppCloneActivity.this, item.packageName, item.label, item.cloneUserId);
                            Toast.makeText(AppCloneActivity.this, pinRes.message, Toast.LENGTH_LONG).show();
                        } else if (which == 2) {
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final AppCloneHelper.CloneResult res =
                                        AppCloneHelper.removeClone(AppCloneActivity.this, item.packageName, item.cloneUserId);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            Toast.makeText(AppCloneActivity.this, res.message, Toast.LENGTH_SHORT).show();
                                            loadData();
                                        }
                                    });
                                }
                            }).start();
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
        } else {
            new AlertDialog.Builder(this)
                .setTitle("Клонировать " + item.label + "?")
                .setMessage("Пакет: " + item.packageName + "\n\nСоздаст независимую копию в системном профиле CLONE без Root.\n\n⚠️ Штатный лаунчер Motorola RETEU не показывает иконки CLONE в меню всех приложений — сразу после создания мы предложим закрепить ярлык «" + item.label + " (Клон)» на рабочем столе (также его можно запустить или закрепить повторно прямо из этого списка).")
                .setPositiveButton("Создать клон", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Toast.makeText(AppCloneActivity.this, "⏳ Создание клона...", Toast.LENGTH_SHORT).show();
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final AppCloneHelper.CloneResult res =
                                    AppCloneHelper.addClone(AppCloneActivity.this, item.packageName, item.label);
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (res.success && res.cloneUserId > 0) {
                                            AppCloneHelper.CloneResult pinRes = AppCloneHelper.pinCloneShortcut(
                                                AppCloneActivity.this, item.packageName, item.label, res.cloneUserId);
                                            Toast.makeText(AppCloneActivity.this,
                                                res.message + "\n" + pinRes.message, Toast.LENGTH_LONG).show();
                                        } else {
                                            Toast.makeText(AppCloneActivity.this, res.message, Toast.LENGTH_LONG).show();
                                        }
                                        loadData();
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

    private class CloneAdapter extends BaseAdapter {
        @Override
        public int getCount() { return filteredApps.size(); }

        @Override
        public Object getItem(int position) { return filteredApps.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            ImageView ivIcon;
            TextView tvTitle;
            TextView tvPkg;
            TextView tvBadge;

            if (convertView == null) {
                row = new LinearLayout(AppCloneActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                int pad = Math.round(10 * getResources().getDisplayMetrics().density);
                row.setPadding(pad, pad, pad, pad);

                ivIcon = new ImageView(AppCloneActivity.this);
                int iconSize = Math.round(38 * getResources().getDisplayMetrics().density);
                LinearLayout.LayoutParams lpIcon = new LinearLayout.LayoutParams(iconSize, iconSize);
                lpIcon.setMarginEnd(pad);
                row.addView(ivIcon, lpIcon);

                LinearLayout mid = new LinearLayout(AppCloneActivity.this);
                mid.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams lpMid = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                tvTitle = new TextView(AppCloneActivity.this);
                tvTitle.setTextColor(0xFFF3F4F6);
                tvTitle.setTextSize(14f);
                tvPkg = new TextView(AppCloneActivity.this);
                tvPkg.setTextColor(0xFF9CA3AF);
                tvPkg.setTextSize(11f);
                mid.addView(tvTitle);
                mid.addView(tvPkg);
                row.addView(mid, lpMid);

                tvBadge = new TextView(AppCloneActivity.this);
                tvBadge.setTextSize(11f);
                tvBadge.setPadding(pad, pad / 2, pad, pad / 2);
                row.addView(tvBadge);

                row.setTag(new View[] { ivIcon, tvTitle, tvPkg, tvBadge });
            } else {
                row = (LinearLayout) convertView;
                View[] tags = (View[]) row.getTag();
                ivIcon = (ImageView) tags[0];
                tvTitle = (TextView) tags[1];
                tvPkg = (TextView) tags[2];
                tvBadge = (TextView) tags[3];
            }

            AppCloneHelper.CloneAppItem item = filteredApps.get(position);
            ivIcon.setImageDrawable(item.icon);
            tvTitle.setText(item.label);
            tvPkg.setText(item.packageName);
            if (item.cloneUserId > 0) {
                tvBadge.setText("Клон #" + item.cloneUserId + " ✓ • Открыть");
                tvBadge.setTextColor(0xFF10B981);
                tvBadge.setBackgroundResource(R.drawable.btn_chip);
            } else {
                tvBadge.setText("+ Клон");
                tvBadge.setTextColor(0xFF60A5FA);
                tvBadge.setBackgroundResource(R.drawable.btn_chip);
            }
            return row;
        }
    }
}
