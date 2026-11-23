package com.example.plane;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;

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
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ModelViewerFragment
 *
 * Displays an interactive 3D model viewer.
 *
 * Custom models added via AddModelActivity are:
 *   1. Appended to the in-memory lists (spinner + WebView update immediately)
 *   2. Saved to custom_models.json in internal storage (persist across sessions)
 *   3. Loaded back from that file on every fragment start
 */
public class ModelViewerFragment extends Fragment {

    private static final int    REQUEST_ADD_MODEL  = 1001;
    private static final String CUSTOM_MODELS_FILE = "custom_models.json";

    // ── Bundled models (always present, never modified) ───────────────────
    private static final String[] BUNDLED_LABELS = {
            "Aeroplane", "Jet", "Airplane (detailed)", "Airplane (simple)", "Spaceship"
    };
    private static final String[] BUNDLED_FILES = {
            "Aeroplane.glb", "Jet.glb", "Airplane1.glb", "Airplane2.glb", "Spaceship.glb"
    };

    // ── Runtime lists (bundled + custom, rebuilt on every start) ─────────
    private final ArrayList<String> modelLabels = new ArrayList<>();
    private final ArrayList<String> modelFiles  = new ArrayList<>();

    private WebView             webView;
    private ArrayAdapter<String> spinnerAdapter;
    private boolean             pageReady    = false;
    private String              pendingModel = null;

    // ── Background I/O (single thread — same pattern as LiveMapFragment) ──
    private final ExecutorService ioExecutor  = Executors.newSingleThreadExecutor();
    private final Handler         mainHandler = new Handler(Looper.getMainLooper());
    private File                  customModelsFile;

    // ─────────────────────────────────────────────────────────────────────
    // Fragment lifecycle
    // ─────────────────────────────────────────────────────────────────────

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        WebView.setWebContentsDebuggingEnabled(false);

        customModelsFile = new File(
                requireContext().getFilesDir(), CUSTOM_MODELS_FILE);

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
                    setModel(pendingModel);
                    pendingModel = null;
                }
            }
        });

        webView.loadUrl("https://appassets.androidplatform.net/assets/model_viewer.html");

        // ── Spinner ───────────────────────────────────────────────────────
        Spinner spinner = root.findViewById(R.id.modelSpinner);

        spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                modelLabels);
        spinner.setAdapter(spinnerAdapter);

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view,
                                       int position, long id) {
                setModel(modelFiles.get(position));
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // ── FAB ───────────────────────────────────────────────────────────
        FloatingActionButton fab = root.findViewById(R.id.fabAddModel);
        fab.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), AddModelActivity.class);
            startActivityForResult(intent, REQUEST_ADD_MODEL);
        });

        // ── Load bundled models first, then append saved custom ones ──────
        resetToBundled();
        loadCustomModelsFromFile();

        return root;
    }

    @Override
    public void onDestroyView() {
        ioExecutor.shutdown();
        super.onDestroyView();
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

        // 1. Update the UI immediately
        appendModel(label, url);

        // 2. Persist to JSON on a background thread
        saveCustomModelToFile(label, url);
    }

    // ─────────────────────────────────────────────────────────────────────
    // In-memory list helpers
    // ─────────────────────────────────────────────────────────────────────

    /** Resets lists to the five bundled models only. */
    private void resetToBundled() {
        modelLabels.clear();
        modelFiles.clear();
        modelLabels.addAll(Arrays.asList(BUNDLED_LABELS));
        modelFiles.addAll(Arrays.asList(BUNDLED_FILES));
        if (spinnerAdapter != null) spinnerAdapter.notifyDataSetChanged();
    }

    /** Appends one model to the lists and refreshes the spinner. */
    private void appendModel(String label, String url) {
        modelLabels.add(label);
        modelFiles.add(url);
        spinnerAdapter.notifyDataSetChanged();
        setModel(url);
    }

    // ─────────────────────────────────────────────────────────────────────
    // WebView
    // ─────────────────────────────────────────────────────────────────────

    private void setModel(String fileNameOrUrl) {
        if (!pageReady) {
            pendingModel = fileNameOrUrl;
            return;
        }
        String safeSrc = fileNameOrUrl.replace("'", "\\'");
        String js = "document.getElementById('viewer').src = '" + safeSrc + "';";
        webView.evaluateJavascript(js, null);
    }

    // ─────────────────────────────────────────────────────────────────────
    // JSON persistence  —  custom_models.json
    //
    // Schema (array of objects):
    // [
    //   { "label": "My Jet",  "url": "https://example.com/jet.glb" },
    //   ...
    // ]
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Reads custom_models.json on a background thread, then posts each
     * saved model back to the UI thread to be appended to the spinner.
     */
    private void loadCustomModelsFromFile() {
        ioExecutor.execute(() -> {
            if (!customModelsFile.exists()) return;

            try {
                byte[] bytes = Files.readAllBytes(customModelsFile.toPath());
                String content = new String(bytes, StandardCharsets.UTF_8);
                JSONArray array = new JSONArray(content);

                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj   = array.getJSONObject(i);
                    String label     = obj.getString("label");
                    String url       = obj.getString("url");

                    // Post each model to the UI thread
                    mainHandler.post(() -> appendModel(label, url));
                }

            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
        });
    }

    /**
     * Appends one new custom model to custom_models.json.
     * Reads the existing file first, appends the new entry, then overwrites —
     * same read-then-write strategy as LiveMapFragment uses for routes.json.
     * Runs entirely on the background ioExecutor thread.
     */
    private void saveCustomModelToFile(String label, String url) {
        ioExecutor.execute(() -> {
            try {
                // 1. Read existing entries
                JSONArray array = new JSONArray();
                if (customModelsFile.exists()) {
                    byte[] bytes   = Files.readAllBytes(customModelsFile.toPath());
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    array          = new JSONArray(content);
                }

                // 2. Append new entry
                JSONObject entry = new JSONObject();
                entry.put("label", label);
                entry.put("url",   url);
                array.put(entry);

                // 3. Write back
                try (FileOutputStream fos = new FileOutputStream(customModelsFile)) {
                    fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
                }

            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
        });
    }
}