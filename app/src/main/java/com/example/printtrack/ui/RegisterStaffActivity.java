package com.example.printtrack.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.util.ActivityUiHelper;
import com.example.printtrack.util.RequestValidator;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Operator-only activity for registering a staff_requester account without setting or knowing its password.
 * Generates a one-time setup code that the staff requester uses to choose their own password.
 */
public class RegisterStaffActivity extends AppCompatActivity {

    private PrintTrackApiClient apiClient;

    private TextInputLayout tilFullName;
    private TextInputLayout tilRegUsername;
    private TextInputEditText etFullName;
    private TextInputEditText etRegUsername;
    private TextView tvRegisterError;
    private ProgressBar progressRegister;
    private MaterialButton btnRegisterStaff;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn() || !sessionManager.getUser().isPrintOperator()) {
            Toast.makeText(this, "Only print operators can register staff accounts.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_register_staff);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        ActivityUiHelper.setupBackToolbar(this, toolbar, getString(R.string.register_title));

        tilFullName = findViewById(R.id.tilFullName);
        tilRegUsername = findViewById(R.id.tilRegUsername);
        etFullName = findViewById(R.id.etFullName);
        etRegUsername = findViewById(R.id.etRegUsername);
        tvRegisterError = findViewById(R.id.tvRegisterError);
        progressRegister = findViewById(R.id.progressRegister);
        btnRegisterStaff = findViewById(R.id.btnRegisterStaff);

        btnRegisterStaff.setOnClickListener(v -> validateAndRegister());
    }

    private void validateAndRegister() {
        tilFullName.setError(null);
        tilRegUsername.setError(null);
        tvRegisterError.setVisibility(View.GONE);

        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String username = etRegUsername.getText() != null ? etRegUsername.getText().toString().trim() : "";

        boolean valid = true;
        if (fullName.isEmpty() || fullName.length() > 100) {
            tilFullName.setError("Full name is required (max 100 characters).");
            valid = false;
        }

        String userErr = RequestValidator.validateUsername(username);
        if (userErr != null) {
            tilRegUsername.setError(userErr);
            valid = false;
        }

        if (!valid) {
            return;
        }

        setBusy(true);
        apiClient.registerStaff(fullName, username, response -> {
            setBusy(false);
            if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
                return;
            }
            if (response.isSuccess() && response.getData() != null) {
                showSetupCodeDialog(response.getData());
            } else {
                tvRegisterError.setText(response.getMessage());
                tvRegisterError.setVisibility(View.VISIBLE);
            }
        });
    }

    private void showSetupCodeDialog(PrintTrackApiClient.RegisterStaffResult result) {
        String username = result.user.getUsername();
        String setupCode = result.setupCode;
        String details = "Username: " + username + "\n"
                + "One-Time Setup Code: " + setupCode + "\n\n"
                + "Share this one-time setup code with " + result.user.getFullName()
                + ". They should enter their username and this setup code on the Sign In screen, then choose their own private password.";

        new AlertDialog.Builder(this)
                .setTitle("Staff Account Created")
                .setMessage(details)
                .setCancelable(false)
                .setNeutralButton("Copy Code", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText(
                                "PrintTrack Setup Code",
                                "Username: " + username + " | Setup Code: " + setupCode
                        ));
                        Toast.makeText(this, "Copied username and setup code.", Toast.LENGTH_SHORT).show();
                    }
                    setResult(RESULT_OK);
                    finish();
                })
                .setPositiveButton("Done", (dialog, which) -> {
                    setResult(RESULT_OK);
                    finish();
                })
                .show();
    }

    private void setBusy(boolean busy) {
        progressRegister.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnRegisterStaff.setEnabled(!busy);
    }
}
