package com.example.printtrack.ui;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.notifications.JobNotificationHelper;
import com.example.printtrack.notifications.JobNotificationScheduler;
import com.example.printtrack.util.ActivityUiHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * Shared role-based dashboard reached by both Staff Requester and Print Operator.
 * Displays only the actions permitted for the signed-in user's role.
 */
public class DashboardActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private PrintTrackApiClient apiClient;
    private User currentUser;

    private TextView tvCountPending;
    private TextView tvCountInProgress;
    private TextView tvCountReady;
    private TextView tvDashboardError;
    private ProgressBar progressDashboard;
    private SwipeRefreshLayout swipeRefreshDashboard;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    JobNotificationHelper.ensureChannel(this);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        setContentView(R.layout.activity_dashboard);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);
        currentUser = sessionManager.getUser();

        TextView tvWelcomeName = findViewById(R.id.tvWelcomeName);
        TextView tvUsernameRole = findViewById(R.id.tvUsernameRole);
        TextView tvRoleBadge = findViewById(R.id.tvRoleBadge);
        tvCountPending = findViewById(R.id.tvCountPending);
        tvCountInProgress = findViewById(R.id.tvCountInProgress);
        tvCountReady = findViewById(R.id.tvCountReady);
        tvDashboardError = findViewById(R.id.tvDashboardError);
        progressDashboard = findViewById(R.id.progressDashboard);
        swipeRefreshDashboard = findViewById(R.id.main);
        ActivityUiHelper.styleSwipeRefresh(swipeRefreshDashboard);
        swipeRefreshDashboard.setOnRefreshListener(this::loadSummaryCounts);

        tvWelcomeName.setText(currentUser.getFullName());
        tvUsernameRole.setText("@" + currentUser.getUsername());
        tvRoleBadge.setText(currentUser.getRoleDisplayName());

        MaterialButton btnLogout = findViewById(R.id.btnLogout);
        MaterialButton btnRefreshSummary = findViewById(R.id.btnRefreshSummary);
        btnLogout.setOnClickListener(v -> {
            JobNotificationScheduler.cancel(this);
            sessionManager.clearSession();
            redirectToLogin();
        });
        btnRefreshSummary.setOnClickListener(v -> loadSummaryCounts());

        configureRoleActions();
        setupNotifications();
    }

    private void setupNotifications() {
        JobNotificationHelper.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !JobNotificationHelper.hasNotificationPermission(this)) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        JobNotificationScheduler.schedulePeriodicChecks(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionManager.isLoggedIn()) {
            loadSummaryCounts();
        }
    }

    private void configureRoleActions() {
        MaterialCardView cardSubmitJob = findViewById(R.id.cardSubmitJob);
        MaterialCardView cardMyJobs = findViewById(R.id.cardMyJobs);
        MaterialCardView cardActiveQueue = findViewById(R.id.cardActiveQueue);
        MaterialCardView cardCancelledHistory = findViewById(R.id.cardCancelledHistory);
        MaterialCardView cardRegisterStaff = findViewById(R.id.cardRegisterStaff);

        if (currentUser.isStaffRequester()) {
            cardSubmitJob.setVisibility(View.VISIBLE);
            cardMyJobs.setVisibility(View.VISIBLE);
            cardCancelledHistory.setVisibility(View.VISIBLE);

            cardSubmitJob.setOnClickListener(v ->
                    startActivity(new Intent(this, RequestFormActivity.class)));
            cardMyJobs.setOnClickListener(v ->
                    openJobList(JobListActivity.VIEW_ACTIVE));
            cardCancelledHistory.setOnClickListener(v ->
                    openJobList(JobListActivity.VIEW_CANCELLED));
        } else if (currentUser.isPrintOperator()) {
            cardActiveQueue.setVisibility(View.VISIBLE);
            cardCancelledHistory.setVisibility(View.VISIBLE);
            cardRegisterStaff.setVisibility(View.VISIBLE);

            cardActiveQueue.setOnClickListener(v ->
                    openJobList(JobListActivity.VIEW_ACTIVE));
            cardCancelledHistory.setOnClickListener(v ->
                    openJobList(JobListActivity.VIEW_CANCELLED));
            cardRegisterStaff.setOnClickListener(v ->
                    startActivity(new Intent(this, RegisterStaffActivity.class)));
        }
    }

    private void openJobList(String viewMode) {
        Intent intent = new Intent(this, JobListActivity.class);
        intent.putExtra(JobListActivity.EXTRA_VIEW_MODE, viewMode);
        startActivity(intent);
    }

    private void loadSummaryCounts() {
        progressDashboard.setVisibility(View.VISIBLE);
        tvDashboardError.setVisibility(View.GONE);

        apiClient.listRequests("active", response -> {
            progressDashboard.setVisibility(View.GONE);
            if (swipeRefreshDashboard != null) {
                swipeRefreshDashboard.setRefreshing(false);
            }
            if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
                return;
            }
            if (!response.isSuccess() || response.getData() == null) {
                tvDashboardError.setText(response.getMessage());
                tvDashboardError.setVisibility(View.VISIBLE);
                return;
            }

            List<PrintRequest> jobs = response.getData();
            JobNotificationHelper.processJobsSnapshot(this, currentUser, jobs);
            int pending = 0;
            int inProgress = 0;
            int ready = 0;
            for (PrintRequest job : jobs) {
                if (job.isPending()) {
                    pending++;
                } else if (job.isInProgress()) {
                    inProgress++;
                } else if (job.isReady()) {
                    ready++;
                }
            }
            tvCountPending.setText(String.valueOf(pending));
            tvCountInProgress.setText(String.valueOf(inProgress));
            tvCountReady.setText(String.valueOf(ready));
        });
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
