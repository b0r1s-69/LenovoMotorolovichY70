package com.moto.resolutionmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GameDownscaleActivity extends Activity {

    private TextView tvServiceStatus;
    private CheckBox cbForceStop;
    private EditText etSearch;
    private Button btnFilterGames;
    private Button btnFilterAllUser;
    private Button btnResetAll;
    private ProgressBar pbLoading;
    private ListView lvGames;

    private final List<GameDownscaleHelper.GameAppItem> allApps = new ArrayList<>();
    private final List<GameDownscaleHelper.GameAppItem> filteredApps = new ArrayList<>();
    private GameAdapter adapter;
    private boolean onlyGamesAndModified = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_downscale);

        Button btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        tvServiceStatus = findViewById(R.id.tv_downscale_service_status);
        cbForceStop = findViewById(R.id.cb_force_stop_after);
        etSearch = findViewById(R.id.et_search_game);
        btnFilterGames = findViewById(R.id.btn_filter_games);
        btnFilterAllUser = findViewById(R.id.btn_filter_all_user);
        btnResetAll = findViewById(R.id.btn_reset_all_downscale);
        pbLoading = findViewById(R.id.pb_loading_games);
        lvGames = findViewById(R.id.lv_games);

        if (tvServiceStatus != null) {
            if (GameDownscaleHelper.isDirectBinderAvailable(this)) {
                tvServiceStatus.setText("Сервис moto_perf: Прямой доступ (без Shizuku ✓)");
                tvServiceStatus.setTextColor(0xFF10B981);
            } else if (GameDownscaleHelper.isShellDownscaleAvailable()) {
                tvServiceStatus.setText("Shizuku Downscale: Готов ✓ (am compat + moto_perf)");
                tvServiceStatus.setTextColor(0xFF10B981);
            } else {
                tvServiceStatus.setText("Требуется Shizuku или Root для изменения масштаба");
                tvServiceStatus.setTextColor(0xFFF59E0B);
            }
        }

        adapter = new GameAdapter();
        if (lvGames != null) {
            lvGames.setAdapter(adapter);
            lvGames.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    if (position >= 0 && position < filteredApps.size()) {
                        showRatioPickerDialog(filteredApps.get(position));
                    }
                }
            });
        }

        if (btnFilterGames != null) {
            btnFilterGames.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onlyGamesAndModified = true;
                    updateFilterButtons();
                    applyFilter();
                }
            });
        }

        if (btnFilterAllUser != null) {
            btnFilterAllUser.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onlyGamesAndModified = false;
                    updateFilterButtons();
                    applyFilter();
                }
            });
        }

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    applyFilter();
                }
                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnResetAll != null) {
            btnResetAll.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    resetAllModified();
                }
            });
        }

        updateFilterButtons();
        loadAppList();
    }

    private void updateFilterButtons() {
        if (btnFilterGames != null) {
            btnFilterGames.setBackgroundResource(onlyGamesAndModified ? R.drawable.btn_primary : R.drawable.btn_chip);
            btnFilterGames.setTextColor(onlyGamesAndModified ? 0xFFFFFFFF : 0xFF9CA3AF);
        }
        if (btnFilterAllUser != null) {
            btnFilterAllUser.setBackgroundResource(!onlyGamesAndModified ? R.drawable.btn_primary : R.drawable.btn_chip);
            btnFilterAllUser.setTextColor(!onlyGamesAndModified ? 0xFFFFFFFF : 0xFF9CA3AF);
        }
    }

    private void loadAppList() {
        if (pbLoading != null) pbLoading.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<GameDownscaleHelper.GameAppItem> loaded = GameDownscaleHelper.loadApps(GameDownscaleActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        allApps.clear();
                        allApps.addAll(loaded);
                        if (pbLoading != null) pbLoading.setVisibility(View.GONE);
                        applyFilter();
                    }
                });
            }
        }).start();
    }

    private void applyFilter() {
        String q = etSearch != null ? etSearch.getText().toString().trim().toLowerCase(Locale.US) : "";
        filteredApps.clear();
        int gamesOrModifiedCount = 0;
        for (GameDownscaleHelper.GameAppItem item : allApps) {
            if (item.isGame || item.currentRatio < 0.99f) gamesOrModifiedCount++;
        }
        for (GameDownscaleHelper.GameAppItem item : allApps) {
            if (onlyGamesAndModified && q.isEmpty() && gamesOrModifiedCount > 0) {
                if (!item.isGame && item.currentRatio >= 0.99f) continue;
            }
            if (!q.isEmpty()) {
                if (!item.label.toLowerCase(Locale.US).contains(q) &&
                    !item.packageName.toLowerCase(Locale.US).contains(q)) {
                    continue;
                }
            }
            filteredApps.add(item);
        }
        adapter.notifyDataSetChanged();
    }

    private void showRatioPickerDialog(final GameDownscaleHelper.GameAppItem item) {
        final float[] ratios = GameDownscaleHelper.SUPPORTED_RATIOS;
        String[] labels = new String[ratios.length];
        for (int i = 0; i < ratios.length; i++) {
            float r = ratios[i];
            int pct = Math.round(r * 100f);
            String mark = Math.abs(r - item.currentRatio) < 0.02f ? "  ✓ (Текущее)" : "";
            if (pct == 100) {
                labels[i] = "100% — Родное " + GameDownscaleHelper.formatEffectiveRes(this, r) + mark;
            } else {
                labels[i] = pct + "% — " + GameDownscaleHelper.formatEffectiveRes(this, r) + mark;
            }
        }

        new AlertDialog.Builder(this)
            .setTitle(item.label)
            .setItems(labels, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final float chosen = ratios[which];
                    final boolean stopAfter = cbForceStop != null && cbForceStop.isChecked();
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final GameDownscaleHelper.ApplyResult res =
                                GameDownscaleHelper.setAppDownscale(GameDownscaleActivity.this, item.packageName, chosen, stopAfter);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    item.currentRatio = res.actualRatio;
                                    adapter.notifyDataSetChanged();
                                    Toast.makeText(GameDownscaleActivity.this, res.message, Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    }).start();
                }
            })
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void resetAllModified() {
        final List<GameDownscaleHelper.GameAppItem> modified = new ArrayList<>();
        for (GameDownscaleHelper.GameAppItem item : allApps) {
            if (item.currentRatio < 0.99f) modified.add(item);
        }
        if (modified.isEmpty()) {
            Toast.makeText(this, "Все приложения уже на 100%", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean stopAfter = cbForceStop != null && cbForceStop.isChecked();
                int ok = 0;
                for (GameDownscaleHelper.GameAppItem item : modified) {
                    GameDownscaleHelper.ApplyResult r =
                        GameDownscaleHelper.setAppDownscale(GameDownscaleActivity.this, item.packageName, 1.0f, stopAfter);
                    item.currentRatio = r.actualRatio;
                    if (r.success) ok++;
                }
                final int okCount = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        adapter.notifyDataSetChanged();
                        Toast.makeText(GameDownscaleActivity.this,
                            "Сброшено в 100%: " + okCount + " из " + modified.size(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private class GameAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return filteredApps.size();
        }

        @Override
        public Object getItem(int position) {
            return filteredApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder vh;
            if (convertView == null) {
                convertView = LayoutInflater.from(GameDownscaleActivity.this).inflate(R.layout.item_game_downscale, parent, false);
                vh = new ViewHolder();
                vh.ivIcon = convertView.findViewById(R.id.iv_game_icon);
                vh.tvName = convertView.findViewById(R.id.tv_game_name);
                vh.tvPkg = convertView.findViewById(R.id.tv_game_package);
                vh.tvRes = convertView.findViewById(R.id.tv_game_effective_res);
                vh.tvBadge = convertView.findViewById(R.id.tv_game_ratio_badge);
                convertView.setTag(vh);
            } else {
                vh = (ViewHolder) convertView.getTag();
            }

            GameDownscaleHelper.GameAppItem item = filteredApps.get(position);
            vh.ivIcon.setImageDrawable(item.icon);
            vh.tvName.setText((item.isGame ? "🎮 " : "") + item.label);
            vh.tvPkg.setText(item.packageName);

            int pct = Math.round(item.currentRatio * 100f);
            String resText = GameDownscaleHelper.formatEffectiveRes(GameDownscaleActivity.this, item.currentRatio);
            if (pct >= 99) {
                vh.tvRes.setText("Сток 100% (" + resText + ")");
                vh.tvBadge.setText("100%");
                vh.tvBadge.setTextColor(0xFF9CA3AF);
            } else {
                vh.tvRes.setText("Downscale " + pct + "% → " + resText);
                vh.tvBadge.setText(pct + "%");
                vh.tvBadge.setTextColor(0xFF10B981);
            }
            return convertView;
        }
    }

    private static class ViewHolder {
        ImageView ivIcon;
        TextView tvName;
        TextView tvPkg;
        TextView tvRes;
        TextView tvBadge;
    }
}
