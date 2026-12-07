package com.example.printtrack.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.util.ActivityUiHelper;
import com.example.printtrack.util.StatusBadgeHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.io.File;

/**
 * Displays job details, status tracking, PDF retrieval, and role-permitted actions.
 */
public class JobStatusActivity extends AppCompatActivity {

    public static final String EXTRA_REQUEST = "extra_request";

    private SessionManager sessionManager;
    private PrintTrackApiClient apiClient;
    private User currentUser;
    private PrintRequest request;

    private ProgressBar progressStatus;
    private TextView tvStatusError;
    private TextView tvDetailTitle;
    private TextView tvDetailStatusBadge;
    private TextView tvDetailRequester;
    private TextView tvDetailPages;
    private TextView tvDetailCopies;
    private TextView tvDetailMode;
    private TextView tvDetailPdfName;
    private TextView tvDetailCreatedAt;
    private TextView tvDetailDeletedAt;
    private TextView tvProgressSummary;

    private MaterialButton btnOpenPdf;
    private MaterialButton btnEditJob;
    private MaterialButton btnCancelJob;
    private MaterialButton btnMarkInProgress;
    private MaterialButton btnMarkReady;

    private final ActivityResultLauncher<Intent> editJobLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    refreshJobDetails();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            finish();
            return;
        }

        Object extra = getIntent().getSerializableExtra(EXTRA_REQUEST);
        if (!(extra instanceof PrintRequest)) {
            finish();
            return;
        }
        request = (PrintRequest) extra;

        setContentView(R.layout.activity_job_status);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);
        currentUser = sessionManager.getUser();

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        ActivityUiHelper.setupBackToolbar(this, toolbar, getString(R.string.status_title));

        progressStatus = findViewById(R.id.progressStatus);
        tvStatusError = findViewById(R.id.tvStatusError);
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailStatusBadge = findViewById(R.id.tvDetailStatusBadge);
        tvDetailRequester = findViewById(R.id.tvDetailRequester);
        tvDetailPages = findViewById(R.id.tvDetailPages);
        tvDetailCopies = findViewById(R.id.tvDetailCopies);
        tvDetailMode = findViewById(R.id.tvDetailMode);
        tvDetailPdfName = findViewById(R.id.tvDetailPdfName);
        tvDetailCreatedAt = findViewById(R.id.tvDetailCreatedAt);
        tvDetailDeletedAt = findViewById(R.id.tvDetailDeletedAt);
        tvProgressSummary = findViewById(R.id.tvProgressSummary);

        btnOpenPdf = findViewById(R.id.btnOpenPdf);
        btnEditJob = findViewById(R.id.btnEditJob);
        btnCancelJob = findViewById(R.id.btnCancelJob);
        btnMarkInProgress = findViewById(R.id.btnMarkInProgress);
        btnMarkReady = findViewById(R.id.btnMarkReady);

        btnOpenPdf.setOnClickListener(v -> openUploadedPdf());
        btnEditJob.setOnClickListener(v -> launchEditForm());
        btnCancelJob.setOnClickListener(v -> confirmCancelJob());
        btnMarkInProgress.setOnClickListener(v -> updateJobStatus(PrintRequest.STATUS_IN_PROGRESS));
        btnMarkReady.setOnClickListener(v -> updateJobStatus(PrintRequest.STATUS_READY));

        bindRequestDetails();
        refreshJobDetails();
    }

    private void bindRequestDetails() {
        tvDetailTitle.setText(request.getDocumentTitle());
        StatusBadgeHelper.bindStatusBadge(tvDetailStatusBadge, request);

        if (!request.getRequesterName().isEmpty()) {
            tvDetailRequester.setVisibility(View.VISIBLE);
            tvDetailRequester.setText("Requested by: " + request.getRequesterName());
        } else {
            tvDetailRequester.setVisibility(View.GONE);
        }

        tvDetailPages.setText("Page Count: " + request.getPageCount());
        tvDetailCopies.setText("Copies: " + request.getCopies());
        tvDetailMode.setText("Print Mode: " + request.getPrintModeLabel());
        tvDetailPdfName.setText("PDF File: " + request.getFileName());
        tvDetailCreatedAt.setText("Submitted: " + request.getCreatedAt());

        if (request.isCancelled() && request.getDeletedAt() != null) {
            tvDetailDeletedAt.setVisibility(View.VISIBLE);
            tvDetailDeletedAt.setText("Cancelled at: " + request.getDeletedAt());
        } else {
            tvDetailDeletedAt.setVisibility(View.GONE);
        }

        tvProgressSummary.setText(buildProgressExplanation(request));
        updateActionButtons();
    }

    private String buildProgressExplanation(PrintRequest job) {
        if (job.isCancelled()) {
            return "Status: Cancelled. Record and uploaded PDF are preserved in history.";
        }
        if (job.isReady()) {
            return "Pending -> In Progress -> [Ready]\nYour printed document is ready for pickup at the print centre.";
        }
        if (job.isInProgress()) {
            return "Pending -> [In Progress] -> Ready\nThe print operator is currently printing this job.";
        }
        return "[Pending] -> In Progress -> Ready\nWaiting for the print operator to start processing.";
    }

    private void updateActionButtons() {
        boolean isOwnerPending = currentUser.isStaffRequester()
                && request.getRequesterId() == currentUser.getUserId()
                && request.isPending();

        btnEditJob.setVisibility(isOwnerPending ? View.VISIBLE : View.GONE);
        btnCancelJob.setVisibility(isOwnerPending ? View.VISIBLE : View.GONE);

        boolean canMarkInProgress = currentUser.isPrintOperator() && request.isPending();
        boolean canMarkReady = currentUser.isPrintOperator() && request.isInProgress();

        btnMarkInProgress.setVisibility(canMarkInProgress ? View.VISIBLE : View.GONE);
        btnMarkReady.setVisibility(canMarkReady ? View.VISIBLE : View.GONE);
    }

    private void refreshJobDetails() {
        setBusy(true);
        tvStatusError.setVisibility(View.GONE);
        apiClient.getRequest(request.getRequestId(), response -> {
            setBusy(false);
            if (response.isSuccess() && response.getData() != null) {
                request = response.getData();
                bindRequestDetails();
            } else if (!response.isSuccess()) {
                handleFailure(response);
            }
        });
    }

    private void openUploadedPdf() {
        setBusy(true);
        tvStatusError.setVisibility(View.GONE);
        File pdfDir = new File(getCacheDir(), "pdfs");
        File target = new File(pdfDir, "request_" + request.getRequestId() + ".pdf");

        apiClient.downloadPdf(request.getRequestId(), target, response -> {
            setBusy(false);
            if (response.isSuccess() && response.getData() != null) {
                Intent intent = new Intent(this, PdfViewerActivity.class);
                intent.putExtra(PdfViewerActivity.EXTRA_PDF_PATH, response.getData().getAbsolutePath());
                intent.putExtra(PdfViewerActivity.EXTRA_TITLE, request.getDocumentTitle());
                startActivity(intent);
            } else {
                handleFailure(response);
            }
        });
    }

    private void launchEditForm() {
        Intent intent = new Intent(this, RequestFormActivity.class);
        intent.putExtra(RequestFormActivity.EXTRA_EDIT_REQUEST, request);
        editJobLauncher.launch(intent);
    }

    private void confirmCancelJob() {
        new AlertDialog.Builder(this)
                .setTitle("Cancel Print Job?")
                .setMessage("Are you sure you want to cancel \"" + request.getDocumentTitle()
                        + "\"? It will be moved to Cancelled history.")
                .setPositiveButton("Cancel Job", (dialog, which) -> performCancelJob())
                .setNegativeButton("Keep Job", null)
                .show();
    }

    private void performCancelJob() {
        setBusy(true);
        tvStatusError.setVisibility(View.GONE);
        apiClient.cancelRequest(request.getRequestId(), response -> {
            setBusy(false);
            if (response.isSuccess()) {
                Toast.makeText(this, response.getMessage(), Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK);
                finish();
            } else {
                handleFailure(response);
            }
        });
    }

    private void updateJobStatus(String targetStatus) {
        setBusy(true);
        tvStatusError.setVisibility(View.GONE);
        apiClient.updateStatus(request.getRequestId(), targetStatus, response -> {
            setBusy(false);
            if (response.isSuccess() && response.getData() != null) {
                request = response.getData();
                bindRequestDetails();
                setResult(RESULT_OK);
                Toast.makeText(this, response.getMessage(), Toast.LENGTH_SHORT).show();
            } else {
                handleFailure(response);
            }
        });
    }

    private void handleFailure(ApiResponse<?> response) {
        if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
            return;
        }
        tvStatusError.setText(response.getMessage());
        tvStatusError.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean busy) {
        progressStatus.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnOpenPdf.setEnabled(!busy);
        btnEditJob.setEnabled(!busy);
        btnCancelJob.setEnabled(!busy);
        btnMarkInProgress.setEnabled(!busy);
        btnMarkReady.setEnabled(!busy);
    }
}
