package com.example.plane;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.ITileSource;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LiveMapFragment extends Fragment {

    private static final String ROUTES_FILE = "routes.json";

    private final String[] modelLabels = {
            "Aeroplane", "Jet", "Airplane (detailed)", "Airplane (simple)", "Spaceship"
    };

    private final Map<String, GeoPoint> countries = new LinkedHashMap<>();
    private MapView map;
    private final Handler animationHandler = new Handler(Looper.getMainLooper());
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private File routesFile;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context ctx = requireContext().getApplicationContext();
        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx));
        Configuration.getInstance().setUserAgentValue(ctx.getPackageName());
        Configuration.getInstance().setOsmdroidBasePath(ctx.getExternalFilesDir(null));
        Configuration.getInstance().setOsmdroidTileCache(new File(ctx.getCacheDir(), "osmdroid/tiles"));

        routesFile = new File(ctx.getFilesDir(), ROUTES_FILE);

        setupCountries();

        View root = inflater.inflate(R.layout.fragment_live_map, container, false);
        map = root.findViewById(R.id.map);

        ITileSource openTopoMap = new XYTileSource(
                "OpenTopoMap", 0, 17, 256, ".png",
                new String[]{
                        "https://a.tile.opentopomap.org/",
                        "https://b.tile.opentopomap.org/",
                        "https://c.tile.opentopomap.org/"
                }
        );
        map.setTileSource(openTopoMap);
        map.setMultiTouchControls(true);
        map.getController().setZoom(3.0);
        map.getController().setCenter(new GeoPoint(30.0, 10.0));

        FloatingActionButton fab = root.findViewById(R.id.fabAddRoute);
        fab.setOnClickListener(v -> showAddRouteDialog());

        loadSavedRoutes();

        return root;
    }

    private void setupCountries() {
        countries.put("France", new GeoPoint(48.8566, 2.3522));
        countries.put("United States", new GeoPoint(38.9072, -77.0369));
        countries.put("United Kingdom", new GeoPoint(51.5074, -0.1278));
        countries.put("Germany", new GeoPoint(52.5200, 13.4050));
        countries.put("Spain", new GeoPoint(40.4168, -3.7038));
        countries.put("Italy", new GeoPoint(41.9028, 12.4964));
        countries.put("Japan", new GeoPoint(35.6762, 139.6503));
        countries.put("China", new GeoPoint(39.9042, 116.4074));
        countries.put("India", new GeoPoint(28.6139, 77.2090));
        countries.put("Brazil", new GeoPoint(-15.7939, -47.8828));
        countries.put("Canada", new GeoPoint(45.4215, -75.6972));
        countries.put("Australia", new GeoPoint(-35.2809, 149.1300));
        countries.put("Egypt", new GeoPoint(30.0444, 31.2357));
        countries.put("Tunisia", new GeoPoint(36.8065, 10.1815));
        countries.put("Morocco", new GeoPoint(34.0209, -6.8417));
        countries.put("Turkey", new GeoPoint(39.9334, 32.8597));
        countries.put("Russia", new GeoPoint(55.7558, 37.6173));
        countries.put("South Africa", new GeoPoint(-25.7479, 28.2293));
        countries.put("Mexico", new GeoPoint(19.4326, -99.1332));
        countries.put("UAE", new GeoPoint(24.4539, 54.3773));
    }

    private void showAddRouteDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_route, null);

        Spinner modelSpinner = dialogView.findViewById(R.id.spinnerModel);
        Spinner originSpinner = dialogView.findViewById(R.id.spinnerOrigin);
        Spinner destinationSpinner = dialogView.findViewById(R.id.spinnerDestination);

        String[] countryNames = countries.keySet().toArray(new String[0]);

        modelSpinner.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, modelLabels));
        originSpinner.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, countryNames));
        destinationSpinner.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, countryNames));
        if (countryNames.length > 1) destinationSpinner.setSelection(1);

        new AlertDialog.Builder(requireContext())
                .setTitle("Add a flight route")
                .setView(dialogView)
                .setPositiveButton("Add", (dialog, which) -> {
                    String model = modelLabels[modelSpinner.getSelectedItemPosition()];
                    String origin = (String) originSpinner.getSelectedItem();
                    String destination = (String) destinationSpinner.getSelectedItem();
                    if (!origin.equals(destination)) {
                        addRoute(model, origin, countries.get(origin), destination, countries.get(destination));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // Draws + persists a new route
    private void addRoute(String modelName, String originName, GeoPoint origin,
                          String destinationName, GeoPoint destination) {
        drawRoute(modelName, originName, origin, destinationName, destination);
        saveRouteToFile(modelName, originName, origin, destinationName, destination);
    }

    // Just draws (used both for new routes and ones loaded from disk)
    private void drawRoute(String modelName, String originName, GeoPoint origin,
                           String destinationName, GeoPoint destination) {
        Polyline line = new Polyline();
        line.setPoints(Arrays.asList(origin, destination));
        line.getOutlinePaint().setStrokeWidth(5f);
        line.getOutlinePaint().setColor(Color.parseColor("#1E88E5"));
        map.getOverlays().add(line);

        Marker originMarker = new Marker(map);
        originMarker.setPosition(origin);
        originMarker.setTitle(originName);
        map.getOverlays().add(originMarker);

        Marker destinationMarker = new Marker(map);
        destinationMarker.setPosition(destination);
        destinationMarker.setTitle(destinationName);
        map.getOverlays().add(destinationMarker);

        Marker planeMarker = new Marker(map);
        Drawable planeIcon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_plane);
        planeMarker.setIcon(planeIcon);
        planeMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        planeMarker.setTitle(modelName + ": " + originName + " \u2192 " + destinationName);
        planeMarker.setRotation((float) origin.bearingTo(destination));
        planeMarker.setPosition(origin);
        map.getOverlays().add(planeMarker);

        map.invalidate();
        animateAlongLine(planeMarker, origin, destination);
    }

    private void animateAlongLine(Marker marker, GeoPoint start, GeoPoint end) {
        final long durationMs = 6000;
        final long startTime = System.currentTimeMillis();

        Runnable step = new Runnable() {
            @Override
            public void run() {
                float t = (System.currentTimeMillis() - startTime) / (float) durationMs;
                if (t >= 1f) t = 1f;
                double lat = start.getLatitude() + (end.getLatitude() - start.getLatitude()) * t;
                double lon = start.getLongitude() + (end.getLongitude() - start.getLongitude()) * t;
                marker.setPosition(new GeoPoint(lat, lon));
                map.invalidate();
                if (t < 1f) animationHandler.postDelayed(this, 30);
            }
        };
        animationHandler.post(step);
    }

    // ---------- JSON persistence ----------

    private void loadSavedRoutes() {
        ioExecutor.execute(() -> {
            List<JSONObject> saved = readRoutesFromFile();
            mainHandler.post(() -> {
                for (JSONObject obj : saved) {
                    try {
                        String model = obj.getString("model");
                        String originName = obj.getString("originName");
                        GeoPoint origin = new GeoPoint(obj.getDouble("originLat"), obj.getDouble("originLng"));
                        String destName = obj.getString("destName");
                        GeoPoint dest = new GeoPoint(obj.getDouble("destLat"), obj.getDouble("destLng"));
                        drawRoute(model, originName, origin, destName, dest);
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                }
            });
        });
    }

    private List<JSONObject> readRoutesFromFile() {
        List<JSONObject> result = new ArrayList<>();
        if (!routesFile.exists()) return result;
        try {
            String content = new String(Files.readAllBytes(routesFile.toPath()), StandardCharsets.UTF_8);
            JSONArray array = new JSONArray(content);
            for (int i = 0; i < array.length(); i++) {
                result.add(array.getJSONObject(i));
            }
        } catch (IOException | JSONException e) {
            e.printStackTrace();
        }
        return result;
    }

    private void saveRouteToFile(String modelName, String originName, GeoPoint origin,
                                 String destinationName, GeoPoint destination) {
        ioExecutor.execute(() -> {
            try {
                JSONArray array = new JSONArray();
                for (JSONObject obj : readRoutesFromFile()) {
                    array.put(obj);
                }

                JSONObject newRoute = new JSONObject();
                newRoute.put("model", modelName);
                newRoute.put("originName", originName);
                newRoute.put("originLat", origin.getLatitude());
                newRoute.put("originLng", origin.getLongitude());
                newRoute.put("destName", destinationName);
                newRoute.put("destLat", destination.getLatitude());
                newRoute.put("destLng", destination.getLongitude());
                newRoute.put("createdAt", System.currentTimeMillis());
                array.put(newRoute);

                try (FileOutputStream fos = new FileOutputStream(routesFile)) {
                    fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
        });
    }

    // ---------- lifecycle ----------

    @Override
    public void onResume() {
        super.onResume();
        if (map != null) map.onResume();
    }

    @Override
    public void onPause() {
        if (map != null) map.onPause();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        animationHandler.removeCallbacksAndMessages(null);
        ioExecutor.shutdown();
        super.onDestroyView();
    }
}