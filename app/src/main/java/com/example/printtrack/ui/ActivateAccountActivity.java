package com.example.printtrack.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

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
 * Shown automatically on first sign-in with a one-time setup code so the staff requester
 * can choose their own private password without the print operator ever knowing it.
 */
public class ActivateAccountActivity extends AppCompatActivity {

    public static final String EXTRA_USERNAME = "extra_username";
    public static final String EXTRA_SETUP_CODE = "extra_setup_code";
    public static final String EXTRA_FULL_NAME = "extra_full_name";

    private PrintTrackApiClient apiClient;
    private SessionManager sessionManager;
    private String username;
    private String setupCode;

    private TextInputLayout tilPassword;
    private TextInputLayout tilConfirmPassword;
    private TextInputEditText etPassword;
    private TextInputEditText etConfirmPassword;
    private TextView tvActivateError;
    private ProgressBar progressActivate;
    private MaterialButton btnActivate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        username = getIntent().getStringExtra(EXTRA_USERNAME);
        setupCode = getIntent().getStringExtra(EXTRA_SETUP_CODE);
        String fullName = getIntent().getStringExtra(EXTRA_FULL_NAME);

        if (username == null || username.isEmpty() || setupCode == null || setupCode.isEmpty()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_activate_account);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);
        sessionManager = new SessionManager(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        ActivityUiHelper.setupBackToolbar(this, toolbar, getString(R.string.activate_title));

        TextView tvWelcomeSetup = findViewById(R.id.tvWelcomeSetup);
        String displayName = (fullName != null && !fullName.trim().isEmpty()) ? fullName.trim() : username;
        tvWelcomeSetup.setText("Welcome, " + displayName + " (@" + username + ")");

        tilPassword = findViewById(R.id.tilActPassword);
        tilConfirmPassword = findViewById(R.id.tilActConfirmPassword);
        etPassword = findViewById(R.id.etActPassword);
        etConfirmPassword = findViewById(R.id.etActConfirmPassword);
        tvActivateError = findViewById(R.id.tvActivateError);
        progressActivate = findViewById(R.id.progressActivate);
        btnActivate = findViewById(R.id.btnActivateAccount);

        btnActivate.setOnClickListener(v -> validateAndActivate());
    }

    private void validateAndActivate() {
        tilPassword.setError(null);
        tilConfirmPassword.setError(null);
        tvActivateError.setVisibility(View.GONE);

        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";
        String confirm = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString() : "";

        boolean valid = true;
        String passErr = RequestValidator.validatePassword(password);
        if (passErr != null) {
            tilPassword.setError(passErr);
            valid = false;
        } else if (!password.equals(confirm)) {
            tilConfirmPassword.setError("Passwords do not match.");
            valid = false;
        }

        if (!valid) {
            return;
        }

        setBusy(true);
        apiClient.activateAccount(username, setupCode, password, response -> {
            setBusy(false);
            if (response.isSuccess() && response.getData() != null) {
                PrintTrackApiClient.LoginResult result = response.getData();
                sessionManager.saveSession(result.token, result.user);
                Toast.makeText(this, "Password saved. Welcome to PrintTrack!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(this, DashboardActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            } else {
                tvActivateError.setText(response.getMessage());
                tvActivateError.setVisibility(View.VISIBLE);
            }
        });
    }

    private void setBusy(boolean busy) {
        progressActivate.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnActivate.setEnabled(!busy);
    }
}
