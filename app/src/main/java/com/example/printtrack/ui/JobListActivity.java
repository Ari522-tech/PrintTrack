package com.example.printtrack.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.notifications.JobNotificationHelper;
import com.example.printtrack.util.ActivityUiHelper;
import com.example.printtrack.util.PrintRequestFilter;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays active or cancelled print requests scoped by role, with search, status chips, and pull-to-refresh.
 */
public class JobListActivity extends AppCompatActivity {

    public static final String EXTRA_VIEW_MODE = "extra_view_mode";
    public static final String VIEW_ACTIVE = "active";
    public static final String VIEW_CANCELLED = "cancelled";

    private SessionManager sessionManager;
    private PrintTrackApiClient apiClient;
    private User currentUser;
    private String viewMode;

    private PrintRequestAdapter adapter;
    private ProgressBar progressList;
    private SwipeRefreshLayout swipeRefreshJobs;
    private TextView tvListError;
    private TextView tvEmptyState;

    private final List<PrintRequest> allLoadedJobs = new ArrayList<>();
    private String searchQuery = "";
    private String selectedStatusFilter = PrintRequestFilter.FILTER_ALL;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_job_list);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);
        currentUser = sessionManager.getUser();

        String requestedMode = getIntent().getStringExtra(EXTRA_VIEW_MODE);
        viewMode = VIEW_CANCELLED.equals(requestedMode) ? VIEW_CANCELLED : VIEW_ACTIVE;

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        TextView tvListSubtitle = findViewById(R.id.tvListSubtitle);
        progressList = findViewById(R.id.progressList);
        swipeRefreshJobs = findViewById(R.id.swipeRefreshJobs);
        tvListError = findViewById(R.id.tvListError);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        MaterialButton btnRefreshList = findViewById(R.id.btnRefreshList);
        TextInputEditText etSearchJobs = findViewById(R.id.etSearchJobs);
        HorizontalScrollView hsvStatusFilters = findViewById(R.id.hsvStatusFilters);
        ChipGroup chipGroupStatus = findViewById(R.id.chipGroupStatus);
        RecyclerView rvJobs = findViewById(R.id.rvJobs);

        String title;
        String subtitle;
        if (VIEW_CANCELLED.equals(viewMode)) {
            title = getString(R.string.action_cancelled_history);
            subtitle = currentUser.isPrintOperator()
                    ? "All cancelled requests (soft-deleted records preserved)"
                    : "Your cancelled print requests";
            hsvStatusFilters.setVisibility(View.GONE);
        } else if (currentUser.isPrintOperator()) {
            title = getString(R.string.action_active_queue);
            subtitle = "Active requests from all staff members";
        } else {
            title = getString(R.string.action_my_jobs);
            subtitle = "Track status or tap a pending job to edit or cancel";
        }

        ActivityUiHelper.setupBackToolbar(this, toolbar, title);
        tvListSubtitle.setText(subtitle);

        ActivityUiHelper.styleSwipeRefresh(swipeRefreshJobs);
        swipeRefreshJobs.setOnRefreshListener(this::loadJobs);

        adapter = new PrintRequestAdapter(currentUser.isPrintOperator(), this::openJobDetails);
        rvJobs.setLayoutManager(new LinearLayoutManager(this));
        rvJobs.setAdapter(adapter);

        btnRefreshList.setOnClickListener(v -> loadJobs());

        etSearchJobs.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString() : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        chipGroupStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedStatusFilter = PrintRequestFilter.FILTER_ALL;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chipPending) {
                    selectedStatusFilter = PrintRequest.STATUS_PENDING;
                } else if (id == R.id.chipInProgress) {
                    selectedStatusFilter = PrintRequest.STATUS_IN_PROGRESS;
                } else if (id == R.id.chipReady) {
                    selectedStatusFilter = PrintRequest.STATUS_READY;
                } else {
                    selectedStatusFilter = PrintRequestFilter.FILTER_ALL;
                }
            }
            applyFilters();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadJobs();
    }

    private void loadJobs() {
        if (!swipeRefreshJobs.isRefreshing()) {
            progressList.setVisibility(View.VISIBLE);
        }
        tvListError.setVisibility(View.GONE);

        apiClient.listRequests(viewMode, response -> {
            progressList.setVisibility(View.GONE);
            swipeRefreshJobs.setRefreshing(false);
            if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
                return;
            }
            if (!response.isSuccess() || response.getData() == null) {
                tvListError.setText(response.getMessage());
                tvListError.setVisibility(View.VISIBLE);
                return;
            }

            allLoadedJobs.clear();
            allLoadedJobs.addAll(response.getData());
            if (VIEW_ACTIVE.equals(viewMode)) {
                JobNotificationHelper.processJobsSnapshot(this, currentUser, allLoadedJobs);
            }
            applyFilters();
        });
    }

    private void applyFilters() {
        List<PrintRequest> filtered = PrintRequestFilter.filter(allLoadedJobs, searchQuery, selectedStatusFilter);
        adapter.submitList(filtered);
        if (filtered.isEmpty()) {
            if (!allLoadedJobs.isEmpty()) {
                tvEmptyState.setText("No matching print jobs.");
            } else {
                tvEmptyState.setText(VIEW_CANCELLED.equals(viewMode)
                        ? "No cancelled jobs in history."
                        : "No active print jobs right now.");
            }
            tvEmptyState.setVisibility(View.VISIBLE);
        } else {
            tvEmptyState.setVisibility(View.GONE);
        }
    }

    private void openJobDetails(PrintRequest request) {
        Intent intent = new Intent(this, JobStatusActivity.class);
        intent.putExtra(JobStatusActivity.EXTRA_REQUEST, request);
        startActivity(intent);
    }
}
