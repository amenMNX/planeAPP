package com.example.plane;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Calendar;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ProgressFragment extends Fragment {

    private static final String TAG = "ProgressFragment";
    private static final String ROUTES_FILE = "routes.json";

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextView routeCountView;
    private TextView countryCountView;
    private TextView countryListView;
    private TextView errorView;
    private TextView firstRouteBadgeView;
    private TextView routeCollectorBadgeView;
    private TextView countryExplorerBadgeView;
    private ProgressBar routeCollectorProgress;
    private ProgressBar countryExplorerProgress;
    private TextView dailyChallengeStatusView;

    // XP / Rank views
    private TextView  xpRankName;
    private TextView  xpTotal;
    private ProgressBar xpProgressBar;
    private TextView  xpNextRankLabel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_progress, container, false);

        routeCountView = root.findViewById(R.id.progressRouteCount);
        countryCountView = root.findViewById(R.id.progressCountryCount);
        countryListView = root.findViewById(R.id.progressCountryList);
        errorView = root.findViewById(R.id.progressError);
        firstRouteBadgeView = root.findViewById(R.id.badgeFirstRouteStatus);
        routeCollectorBadgeView = root.findViewById(R.id.badgeRouteCollectorStatus);
        countryExplorerBadgeView = root.findViewById(R.id.badgeCountryExplorerStatus);
        routeCollectorProgress = root.findViewById(R.id.routeCollectorProgress);
        countryExplorerProgress = root.findViewById(R.id.countryExplorerProgress);
        dailyChallengeStatusView = root.findViewById(R.id.dailyChallengeStatus);

        xpRankName      = root.findViewById(R.id.xpRankName);
        xpTotal         = root.findViewById(R.id.xpTotal);
        xpProgressBar   = root.findViewById(R.id.xpProgressBar);
        xpNextRankLabel = root.findViewById(R.id.xpNextRankLabel);

        loadProgress();
        loadXp();
        return root;
    }

    private void loadXp() {
        ioExecutor.execute(() -> {
            PlayerRepository.PlayerSnapshot snap =
                    PlayerRepository.get(requireContext()).read();
            mainHandler.post(() -> {
                if (getView() == null) return;
                xpRankName.setText(snap.rankName());
                xpTotal.setText(snap.totalXp + " XP");
                xpProgressBar.setProgress(snap.rankProgress());
                int toNext = snap.xpToNext();
                if (toNext < 0) {
                    xpNextRankLabel.setText(getString(R.string.xp_max_rank));
                } else {
                    int nextIdx = PlayerRepository.rankIndexFor(snap.totalXp) + 1;
                    xpNextRankLabel.setText(getString(R.string.xp_to_next_rank,
                            toNext, PlayerRepository.RANK_NAMES[nextIdx]));
                }
            });
        });
    }

    private void loadProgress() {
        File routesFile = new File(requireContext().getFilesDir(), ROUTES_FILE);

        ioExecutor.execute(() -> {
            try {
                ProgressSummary summary = readProgress(routesFile);

                mainHandler.post(() -> {
                    if (getView() == null) return;

                    routeCountView.setText(String.valueOf(summary.routeCount));
                    countryCountView.setText(String.valueOf(summary.countries.size()));
                    countryListView.setText(summary.countries.isEmpty()
                            ? getString(R.string.progress_no_countries)
                            : TextUtils.join(", ", summary.countries));
                    firstRouteBadgeView.setText(getString(
                            summary.routeCount >= 1 ? R.string.badge_unlocked : R.string.badge_locked));

                    routeCollectorBadgeView.setText(summary.routeCount >= 5
                            ? getString(R.string.badge_unlocked)
                            : getString(R.string.badge_route_progress, summary.routeCount, 5));

                    countryExplorerBadgeView.setText(summary.countries.size() >= 5
                            ? getString(R.string.badge_unlocked)
                            : getString(R.string.badge_country_progress, summary.countries.size(), 5));
                    routeCollectorProgress.setProgress(
                            Math.min(summary.routeCount, routeCollectorProgress.getMax()));
                    countryExplorerProgress.setProgress(
                            Math.min(summary.countries.size(), countryExplorerProgress.getMax()));

                    dailyChallengeStatusView.setText(getString(
                            summary.routeAddedToday
                                    ? R.string.daily_challenge_done
                                    : R.string.daily_challenge_pending));
                });
            } catch (IOException | JSONException e) {
                Log.e(TAG, "Could not read saved routes", e);
                mainHandler.post(() -> {
                    if (getView() != null) {
                        errorView.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private ProgressSummary readProgress(File routesFile) throws IOException, JSONException {
        if (!routesFile.exists()) {
            return new ProgressSummary(0, new LinkedHashSet<>(), false);
        }
        boolean routeAddedToday = false;
        Calendar startOfToday = Calendar.getInstance();
        startOfToday.set(Calendar.HOUR_OF_DAY, 0);
        startOfToday.set(Calendar.MINUTE, 0);
        startOfToday.set(Calendar.SECOND, 0);
        startOfToday.set(Calendar.MILLISECOND, 0);

        Calendar startOfTomorrow = (Calendar) startOfToday.clone();
        startOfTomorrow.add(Calendar.DAY_OF_YEAR, 1);
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(routesFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                content.append(line);
            }
        }

        JSONArray routes = new JSONArray(content.toString());
        Set<String> countries = new LinkedHashSet<>();

        for (int i = 0; i < routes.length(); i++) {
            JSONObject route = routes.getJSONObject(i);
            countries.add(route.getString("originName"));
            countries.add(route.getString("destName"));
            if (route.has("createdAt")) {
                long createdAt = route.getLong("createdAt");
                if (createdAt >= startOfToday.getTimeInMillis()
                        && createdAt < startOfTomorrow.getTimeInMillis()) {
                    routeAddedToday = true;
                }
            }
        }

        return new ProgressSummary(routes.length(), countries, routeAddedToday);
    }

    @Override
    public void onDestroyView() {
        mainHandler.removeCallbacksAndMessages(null);
        routeCountView = null;
        countryCountView = null;
        countryListView = null;
        errorView = null;
        firstRouteBadgeView = null;
        routeCollectorBadgeView = null;
        countryExplorerBadgeView = null;
        routeCollectorProgress = null;
        countryExplorerProgress = null;
        dailyChallengeStatusView = null;
        xpRankName = null;
        xpTotal = null;
        xpProgressBar = null;
        xpNextRankLabel = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        ioExecutor.shutdown();
        super.onDestroy();
    }

    private static class ProgressSummary {
        final int routeCount;
        final Set<String> countries;
        final boolean routeAddedToday;

        ProgressSummary(int routeCount, Set<String> countries, boolean routeAddedToday) {
            this.routeCount = routeCount;
            this.countries = countries;
            this.routeAddedToday = routeAddedToday;
        }
    }
}