package com.example.plane;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ModelViewerFragment — Gamified Hangar
 *
 * Layout: header + GridView (plane cards) + WebView (3D viewer)
 *
 * Gamification added:
 *  - X/N "flown" counter in the header
 *  - Per-plane first-flight tracking (SharedPreferences "hangar_prefs")
 *  - +50 XP toast + spin-up animation on first view of each plane
 *  - 🏆 Collector toast when all bundled planes have been flown
 *  - Gold border highlight on the selected card
 *  - "✓ flown" label on previously-viewed cards
 *  - "NEW" badge on custom models added this session
 *  - Long-press → BottomSheet with emoji, name, fun fact + "Set as Active" button
 */
public class ModelViewerFragment extends Fragment {

    private static final int    REQUEST_ADD_MODEL  = 1001;
    private static final String CUSTOM_MODELS_FILE = "custom_models.json";
    private static final String PREFS_HANGAR       = "hangar_prefs";
    private static final String PREFS_FLOWN_PREFIX = "flown_";     // key: flown_<fileName>
    private static final int    FIRST_FLIGHT_XP    = 50;

    // ── Bundled models ────────────────────────────────────────────────────
    private static final String[] BUNDLED_LABELS = {
            "Aeroplane", "Jet", "Airplane (detailed)", "Airplane (simple)", "Spaceship"
    };
    private static final String[] BUNDLED_FILES = {
            "Aeroplane.glb", "Jet.glb", "Airplane1.glb", "Airplane2.glb", "Spaceship.glb"
    };
    private static final String[] BUNDLED_EMOJIS = {
            "✈️", "🛩️", "🛫", "🛬", "🚀"
    };

    // ── Fun facts keyed by fileName ───────────────────────────────────────
    // Index matches BUNDLED_FILES; custom models fall back to funfact_custom
    private static final int[] BUNDLED_FUN_FACTS = {
            R.string.funfact_aeroplane,
            R.string.funfact_jet,
            R.string.funfact_airplane1,
            R.string.funfact_airplane2,
            R.string.funfact_spaceship
    };

    // ── Runtime model list (bundled + custom) ─────────────────────────────
    private final ArrayList<PlaneModel> models = new ArrayList<>();

    // ── UI ────────────────────────────────────────────────────────────────
    private WebView      webView;
    private GridView     hangarGrid;
    private TextView     hangarCounter;
    private HangarAdapter adapter;
    private int          selectedPosition = 0;

    // ── WebView readiness ─────────────────────────────────────────────────
    private boolean pageReady    = false;
    private String  pendingModel = null;

    // ── Persistence helpers ───────────────────────────────────────────────
    private final ExecutorService ioExecutor  = Executors.newSingleThreadExecutor();
    private final Handler         mainHandler = new Handler(Looper.getMainLooper());
    private File                  customModelsFile;
    private SharedPreferences     hangarPrefs;

    // ─────────────────────────────────────────────────────────────────────
    // Data model
    // ─────────────────────────────────────────────────────────────────────

    static class PlaneModel {
        String label;
        String fileName;
        String emoji;
        boolean isNew;   // true for custom models added this session

        PlaneModel(String label, String fileName, String emoji, boolean isNew) {
            this.label    = label;
            this.fileName = fileName;
            this.emoji    = emoji;
            this.isNew    = isNew;
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Fragment lifecycle
    // ─────────────────────────────────────────────────────────────────────

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        WebView.setWebContentsDebuggingEnabled(false);

        customModelsFile = new File(requireContext().getFilesDir(), CUSTOM_MODELS_FILE);
        hangarPrefs      = requireContext().getSharedPreferences(PREFS_HANGAR, Context.MODE_PRIVATE);

        View root = inflater.inflate(R.layout.fragment_model_viewer, container, false);

        // ── WebView ───────────────────────────────────────────────────────
        webView = root.findViewById(R.id.modelWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/",
                        new WebViewAssetLoader.AssetsPathHandler(requireContext()))
                .build();

        webView.setWebViewClient(new WebViewClientCompat() {
            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                if (pendingModel != null) {
                    swapModel(pendingModel);
                    pendingModel = null;
                }
            }
        });

        webView.loadUrl("https://appassets.androidplatform.net/assets/model_viewer.html");

        // ── Header counter ────────────────────────────────────────────────
        hangarCounter = root.findViewById(R.id.hangarCounter);

        // ── Hangar grid ───────────────────────────────────────────────────
        hangarGrid = root.findViewById(R.id.hangarGrid);
        adapter    = new HangarAdapter();
        hangarGrid.setAdapter(adapter);

        hangarGrid.setOnItemClickListener((parent, view, position, id) ->
                onPlaneSelected(position, view));

        hangarGrid.setOnItemLongClickListener((parent, view, position, id) -> {
            showPlaneDetail(models.get(position), position);
            return true; // consume the event
        });

        // ── FAB ───────────────────────────────────────────────────────────
        FloatingActionButton fab = root.findViewById(R.id.fabAddModel);
        fab.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), AddModelActivity.class);
            startActivityForResult(intent, REQUEST_ADD_MODEL);
        });

        // ── Populate models ───────────────────────────────────────────────
        resetToBundled();
        loadCustomModelsFromFile();
        updateCounter();

        return root;
    }

    @Override
    public void onDestroyView() {
        ioExecutor.shutdown();
        super.onDestroyView();
    }

    // ─────────────────────────────────────────────────────────────────────
    // Plane selection — first-flight logic lives here
    // ─────────────────────────────────────────────────────────────────────

    private void onPlaneSelected(int position, View cardView) {
        int previous = selectedPosition;
        selectedPosition = position;

        PlaneModel plane = models.get(position);
        boolean wasFlown = hasFlown(plane.fileName);

        // Update the WebView
        swapModel(plane.fileName);

        // Animate the WebView (spin-up feel)
        animateViewerSpin();

        // Mark as flown + fire first-flight rewards if brand new
        if (!wasFlown) {
            markFlown(plane.fileName);
            plane.isNew = false;
            // Persist XP on a background thread, then show toast on main
            ioExecutor.execute(() -> {
                PlayerRepository.get(requireContext())
                        .recordFirstFlight(FIRST_FLIGHT_XP);
                mainHandler.postDelayed(() -> {
                    showXpToast(FIRST_FLIGHT_XP);
                    if (allBundledFlown()) {
                        mainHandler.postDelayed(() ->
                                Toast.makeText(requireContext(),
                                        getString(R.string.hangar_collector_toast),
                                        Toast.LENGTH_LONG).show(), 800);
                    }
                }, 400);
            });
        }

        // Refresh grid (selected border + flown label + NEW badge)
        adapter.notifyDataSetChanged();
        updateCounter();
    }

    // ─────────────────────────────────────────────────────────────────────
    // Animation — WebView spin-up
    // ─────────────────────────────────────────────────────────────────────

    private void animateViewerSpin() {
        // Fade-out → rotate a little → fade back in
        webView.animate()
                .alpha(0.3f)
                .setDuration(120)
                .withEndAction(() -> {
                    webView.setRotationY(15f);
                    webView.animate()
                            .alpha(1f)
                            .rotationY(0f)
                            .setDuration(350)
                            .setInterpolator(new AccelerateDecelerateInterpolator())
                            .start();
                }).start();
    }

    // ─────────────────────────────────────────────────────────────────────
    // XP toast
    // ─────────────────────────────────────────────────────────────────────

    private void showXpToast(int xp) {
        Toast.makeText(requireContext(),
                getString(R.string.hangar_first_flight_toast),
                Toast.LENGTH_SHORT).show();
    }

    // ─────────────────────────────────────────────────────────────────────
    // Plane detail BottomSheet (long-press)
    // ─────────────────────────────────────────────────────────────────────

    private void showPlaneDetail(PlaneModel plane, int position) {
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        View sheetView = LayoutInflater.from(requireContext())
                .inflate(R.layout.bottom_sheet_plane_detail, null);

        ((TextView) sheetView.findViewById(R.id.detailEmoji)).setText(plane.emoji);
        ((TextView) sheetView.findViewById(R.id.detailName)).setText(plane.label);
        ((TextView) sheetView.findViewById(R.id.detailFunFact)).setText(funFactFor(plane));

        sheetView.findViewById(R.id.detailSetActiveBtn).setOnClickListener(v -> {
            sheet.dismiss();
            onPlaneSelected(position, null);
            // Scroll the grid to the selected card so the user sees the gold border
            hangarGrid.smoothScrollToPosition(position);
        });

        sheet.setContentView(sheetView);

        // Match the BottomSheet background to our dark theme
        if (sheet.getWindow() != null) {
            sheet.getWindow().findViewById(
                    com.google.android.material.R.id.design_bottom_sheet)
                    .setBackgroundResource(android.R.color.transparent);
        }

        sheet.show();
    }

    /** Returns the fun-fact string for a plane (bundled or custom). */
    private String funFactFor(PlaneModel plane) {
        for (int i = 0; i < BUNDLED_FILES.length; i++) {
            if (BUNDLED_FILES[i].equals(plane.fileName)) {
                return getString(BUNDLED_FUN_FACTS[i]);
            }
        }
        return getString(R.string.funfact_custom);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Flown tracking (SharedPreferences)
    // ─────────────────────────────────────────────────────────────────────

    private boolean hasFlown(String fileName) {
        return hangarPrefs.getBoolean(PREFS_FLOWN_PREFIX + fileName, false);
    }

    private void markFlown(String fileName) {
        hangarPrefs.edit().putBoolean(PREFS_FLOWN_PREFIX + fileName, true).apply();
    }

    private int flownCount() {
        int count = 0;
        for (PlaneModel m : models) {
            if (hasFlown(m.fileName)) count++;
        }
        return count;
    }

    private boolean allBundledFlown() {
        for (String f : BUNDLED_FILES) {
            if (!hasFlown(f)) return false;
        }
        return true;
    }

    // ─────────────────────────────────────────────────────────────────────
    // Header counter
    // ─────────────────────────────────────────────────────────────────────

    private void updateCounter() {
        if (hangarCounter != null) {
            hangarCounter.setText(
                    getString(R.string.hangar_counter, flownCount(), models.size()));
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // WebView model swap
    // ─────────────────────────────────────────────────────────────────────

    private void swapModel(String fileNameOrUrl) {
        if (!pageReady) {
            pendingModel = fileNameOrUrl;
            return;
        }
        String safe = fileNameOrUrl.replace("'", "\\'");
        webView.evaluateJavascript(
                "document.getElementById('viewer').src = '" + safe + "';", null);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Model list helpers
    // ─────────────────────────────────────────────────────────────────────

    private void resetToBundled() {
        models.clear();
        for (int i = 0; i < BUNDLED_LABELS.length; i++) {
            models.add(new PlaneModel(
                    BUNDLED_LABELS[i], BUNDLED_FILES[i], BUNDLED_EMOJIS[i], false));
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void appendModel(String label, String url) {
        // Pick a generic emoji for custom models
        models.add(new PlaneModel(label, url, "🛸", true));
        if (adapter != null) adapter.notifyDataSetChanged();
        updateCounter();
        // Auto-select the new model
        int pos = models.size() - 1;
        onPlaneSelected(pos, null);
        hangarGrid.smoothScrollToPosition(pos);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Hangar grid adapter
    // ─────────────────────────────────────────────────────────────────────

    private class HangarAdapter extends BaseAdapter {

        @Override public int getCount()              { return models.size(); }
        @Override public PlaneModel getItem(int i)   { return models.get(i); }
        @Override public long getItemId(int i)       { return i; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder holder;
            if (convertView == null) {
                convertView = LayoutInflater.from(requireContext())
                        .inflate(R.layout.item_hangar_plane, parent, false);
                holder           = new ViewHolder();
                holder.cardBody  = convertView.findViewById(R.id.planeCardBody);
                holder.emoji     = convertView.findViewById(R.id.planeEmoji);
                holder.name      = convertView.findViewById(R.id.planeName);
                holder.flownLbl  = convertView.findViewById(R.id.planeFlownLabel);
                holder.newBadge  = convertView.findViewById(R.id.planeNewBadge);
                convertView.setTag(holder);
            } else {
                holder = (ViewHolder) convertView.getTag();
            }

            PlaneModel plane = models.get(position);
            boolean    flown = hasFlown(plane.fileName);

            holder.emoji.setText(plane.emoji);
            holder.name.setText(plane.label);

            // ✓ flown label
            holder.flownLbl.setVisibility(flown ? View.VISIBLE : View.GONE);

            // NEW badge (custom models added this session, not yet viewed)
            holder.newBadge.setVisibility(plane.isNew ? View.VISIBLE : View.GONE);

            // Selected border (gold) vs default (blue)
            holder.cardBody.setBackgroundResource(
                    position == selectedPosition
                            ? R.drawable.bg_plane_card_selected
                            : R.drawable.bg_plane_card);

            return convertView;
        }

        private class ViewHolder {
            View     cardBody;
            TextView emoji;
            TextView name;
            TextView flownLbl;
            TextView newBadge;
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Result from AddModelActivity
    // ─────────────────────────────────────────────────────────────────────

    @Override
    public void onActivityResult(int requestCode, int resultCode,
                                 @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != REQUEST_ADD_MODEL
                || resultCode != Activity.RESULT_OK
                || data == null) return;

        String label = data.getStringExtra(AddModelActivity.EXTRA_MODEL_LABEL);
        String url   = data.getStringExtra(AddModelActivity.EXTRA_MODEL_URL);
        if (label == null || url == null) return;

        appendModel(label, url);
        saveCustomModelToFile(label, url);
    }

    // ─────────────────────────────────────────────────────────────────────
    // JSON persistence  —  custom_models.json (unchanged schema)
    // ─────────────────────────────────────────────────────────────────────

    private void loadCustomModelsFromFile() {
        ioExecutor.execute(() -> {
            if (!customModelsFile.exists()) return;
            try {
                byte[]    bytes   = Files.readAllBytes(customModelsFile.toPath());
                String    content = new String(bytes, StandardCharsets.UTF_8);
                JSONArray array   = new JSONArray(content);

                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj   = array.getJSONObject(i);
                    String     label = obj.getString("label");
                    String     url   = obj.getString("url");
                    // Custom models loaded from disk are NOT "new"
                    mainHandler.post(() -> {
                        models.add(new PlaneModel(label, url, "🛸", false));
                        adapter.notifyDataSetChanged();
                        updateCounter();
                    });
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
        });
    }

    private void saveCustomModelToFile(String label, String url) {
        ioExecutor.execute(() -> {
            try {
                JSONArray array = new JSONArray();
                if (customModelsFile.exists()) {
                    byte[] bytes   = Files.readAllBytes(customModelsFile.toPath());
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    array          = new JSONArray(content);
                }
                JSONObject entry = new JSONObject();
                entry.put("label", label);
                entry.put("url",   url);
                array.put(entry);

                try (FileOutputStream fos = new FileOutputStream(customModelsFile)) {
                    fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
        });
    }
}
