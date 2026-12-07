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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Shared sign-in activity for both Staff Requester and Print Operator accounts.
 */
public class LoginActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private PrintTrackApiClient apiClient;

    private TextInputLayout tilUsername;
    private TextInputLayout tilPassword;
    private TextInputEditText etUsername;
    private TextInputEditText etPassword;
    private TextView tvLoginError;
    private ProgressBar progressLogin;
    private MaterialButton btnSignIn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (sessionManager.isLoggedIn()) {
            navigateToDashboard();
            return;
        }

        setContentView(R.layout.activity_login);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);

        tilUsername = findViewById(R.id.tilUsername);
        tilPassword = findViewById(R.id.tilPassword);
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        tvLoginError = findViewById(R.id.tvLoginError);
        progressLogin = findViewById(R.id.progressLogin);
        btnSignIn = findViewById(R.id.btnSignIn);

        btnSignIn.setOnClickListener(v -> attemptLogin());
    }

    private void attemptLogin() {
        tilUsername.setError(null);
        tilPassword.setError(null);
        tvLoginError.setVisibility(View.GONE);

        String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        boolean valid = true;
        if (username.isEmpty()) {
            tilUsername.setError("Please enter your username.");
            valid = false;
        }
        if (password.isEmpty()) {
            tilPassword.setError("Please enter your password.");
            valid = false;
        }
        if (!valid) {
            return;
        }

        setLoading(true);
        apiClient.login(username, password, response -> {
            setLoading(false);
            if (response.isSuccess() && response.getData() != null) {
                PrintTrackApiClient.LoginResult result = response.getData();
                if (result.requiresPasswordSetup) {
                    Intent intent = new Intent(this, ActivateAccountActivity.class);
                    intent.putExtra(ActivateAccountActivity.EXTRA_USERNAME, username);
                    intent.putExtra(ActivateAccountActivity.EXTRA_SETUP_CODE, password);
                    intent.putExtra(ActivateAccountActivity.EXTRA_FULL_NAME, result.user.getFullName());
                    startActivity(intent);
                    return;
                }
                sessionManager.saveSession(result.token, result.user);
                Toast.makeText(
                        this,
                        "Signed in as " + result.user.getRoleDisplayName(),
                        Toast.LENGTH_SHORT
                ).show();
                navigateToDashboard();
            } else {
                tvLoginError.setText(response.getMessage());
                tvLoginError.setVisibility(View.VISIBLE);
            }
        });
    }

    private void setLoading(boolean loading) {
        progressLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSignIn.setEnabled(!loading);
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(this, DashboardActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
