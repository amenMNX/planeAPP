package com.example.plane;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * AddModelActivity
 *
 * A full-screen form that lets the user enter:
 *   • A display name for their custom 3D model
 *   • A direct HTTPS URL to a .glb file
 *
 * On confirmation the validated data is sent back to ModelViewerFragment
 * via setResult() / onActivityResult().
 *
 * Keys used in the returned Intent:
 *   EXTRA_MODEL_LABEL  — the display name string
 *   EXTRA_MODEL_URL    — the validated .glb URL string
 */
public class AddModelActivity extends AppCompatActivity {

    // Intent keys — used both here (to put) and in ModelViewerFragment (to get)
    public static final String EXTRA_MODEL_LABEL = "model_label";
    public static final String EXTRA_MODEL_URL   = "model_url";

    private EditText etName;
    private EditText etUrl;
    private TextView tvError;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_model);

        // ── Wire up views ──────────────────────────────────────────────────
        etName  = findViewById(R.id.etModelName);
        etUrl   = findViewById(R.id.etModelUrl);
        tvError = findViewById(R.id.tvUrlError);

        Button btnConfirm = findViewById(R.id.btnConfirmModel);
        Button btnCancel  = findViewById(R.id.btnCancelModel);

        // ── Confirm: validate then return result ───────────────────────────
        btnConfirm.setOnClickListener(v -> {
            hideKeyboard(v);
            if (validate()) {
                returnResult();
            }
        });

        // ── Cancel: go back with no result ────────────────────────────────
        btnCancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });
    }

    // ── Back button also cancels cleanly ────────────────────────────────────
    @Override
    public void onBackPressed() {
        setResult(RESULT_CANCELED);
        super.onBackPressed();
    }

    // ────────────────────────────────────────────────────────────────────────
    // Validation
    // ────────────────────────────────────────────────────────────────────────

    /**
     * Validates both fields.
     * Returns true only when both pass; shows an inline error otherwise.
     */
    private boolean validate() {
        String name = etName.getText().toString().trim();
        String url  = etUrl.getText().toString().trim();

        // 1. Name must not be empty
        if (TextUtils.isEmpty(name)) {
            etName.setError("Please enter a model name");
            etName.requestFocus();
            return false;
        }

        // 2. URL must not be empty
        if (TextUtils.isEmpty(url)) {
            showUrlError("Please enter a URL");
            return false;
        }

        // 3. URL must use HTTPS (required by Android's network security policy
        //    and by <model-viewer> which won't load plain HTTP resources)
        if (!url.startsWith("https://")) {
            showUrlError("URL must start with https://");
            return false;
        }

        // 4. URL must point to a .glb file
        //    Strip any query string before checking the extension so URLs like
        //    https://example.com/model.glb?v=2 are still accepted.
        String urlWithoutQuery = url.contains("?") ? url.substring(0, url.indexOf('?')) : url;
        if (!urlWithoutQuery.toLowerCase().endsWith(".glb")) {
            showUrlError("URL must end with .glb");
            return false;
        }

        // All good — clear any previous error
        hideUrlError();
        return true;
    }

    private void showUrlError(String message) {
        tvError.setText(message);
        tvError.setVisibility(View.VISIBLE);
        etUrl.requestFocus();
    }

    private void hideUrlError() {
        tvError.setVisibility(View.GONE);
    }

    // ────────────────────────────────────────────────────────────────────────
    // Return result
    // ────────────────────────────────────────────────────────────────────────

    private void returnResult() {
        String label = etName.getText().toString().trim();
        String url   = etUrl.getText().toString().trim();

        Intent result = new Intent();
        result.putExtra(EXTRA_MODEL_LABEL, label);
        result.putExtra(EXTRA_MODEL_URL,   url);

        setResult(RESULT_OK, result);
        finish();
    }

    // ────────────────────────────────────────────────────────────────────────
    // Helpers
    // ────────────────────────────────────────────────────────────────────────

    private void hideKeyboard(View view) {
        InputMethodManager imm =
                (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
