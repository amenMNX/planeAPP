package com.example.plane;

import android.os.Bundle;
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

public class ModelViewerFragment extends Fragment {

    private final String[] modelLabels = {
            "Aeroplane", "Jet", "Airplane (detailed)", "Airplane (simple)", "Spaceship"
    };
    private final String[] modelFiles = {
            "Aeroplane.glb", "Jet.glb", "Airplane1.glb", "Airplane2.glb", "Spaceship.glb"
    };

    private WebView webView;
    private boolean pageReady = false;
    private String pendingModel = null;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        WebView.setWebContentsDebuggingEnabled(true);

        View root = inflater.inflate(R.layout.fragment_model_viewer, container, false);

        webView = root.findViewById(R.id.modelWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        // Serves app/src/main/assets/ under https://appassets.androidplatform.net/assets/
        // instead of file://, which avoids ES module CORS restrictions.
        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(requireContext()))
                .build();

        webView.setWebViewClient(new WebViewClientCompat() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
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

        Spinner spinner = root.findViewById(R.id.modelSpinner);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, modelLabels);
        spinner.setAdapter(adapter);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                setModel(modelFiles[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        return root;
    }

    private void setModel(String fileName) {
        if (!pageReady) {
            pendingModel = fileName;
            return;
        }
        String js = "document.getElementById('viewer').src = '" + fileName + "';";
        webView.evaluateJavascript(js, null);
    }
}