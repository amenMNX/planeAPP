package com.example.plane;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import io.github.sceneview.SceneView;

public class ModelViewerFragment extends Fragment {

    private SceneView sceneView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_model_viewer, container, false);
        sceneView = root.findViewById(R.id.sceneView);
        // No model loaded yet — that's a later step.
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sceneView != null) sceneView.onResume();
    }

    @Override
    public void onPause() {
        if (sceneView != null) sceneView.onPause();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        if (sceneView != null) sceneView.destroy();
        super.onDestroyView();
    }
}