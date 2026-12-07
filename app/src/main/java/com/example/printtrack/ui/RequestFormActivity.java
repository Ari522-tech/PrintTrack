package com.example.printtrack.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.notifications.JobNotificationHelper;
import com.example.printtrack.util.ActivityUiHelper;
import com.example.printtrack.util.PdfFileUtils;
import com.example.printtrack.util.RequestValidator;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;

/**
 * Form activity allowing a Staff Requester to submit a new job with a PDF or edit a pending job.
 */
public class RequestFormActivity extends AppCompatActivity {

    public static final String EXTRA_EDIT_REQUEST = "extra_edit_request";

    private PrintTrackApiClient apiClient;
    private PrintRequest editingRequest;

    private TextInputLayout tilDocumentTitle;
    private TextInputLayout tilPageCount;
    private TextInputLayout tilCopies;
    private TextInputEditText etDocumentTitle;
    private TextInputEditText etPageCount;
    private TextInputEditText etCopies;
    private RadioGroup rgPrintMode;
    private RadioButton rbBlackAndWhite;
    private RadioButton rbColor;
    private TextView tvSelectedPdf;
    private TextView tvFormError;
    private ProgressBar progressForm;
    private MaterialButton btnPickPdf;
    private MaterialButton btnPreviewPdf;
    private MaterialButton btnSubmitForm;

    private PdfFileUtils.SelectedPdf selectedPdf;

    private final ActivityResultLauncher<String[]> pdfPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onPdfPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn() || !sessionManager.getUser().isStaffRequester()) {
            Toast.makeText(this, "Only staff requesters can submit or edit print requests.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Object extra = getIntent().getSerializableExtra(EXTRA_EDIT_REQUEST);
        if (extra instanceof PrintRequest) {
            editingRequest = (PrintRequest) extra;
        }

        setContentView(R.layout.activity_request_form);
        ActivityUiHelper.applyEdgeToEdge(this);

        apiClient = new PrintTrackApiClient(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        tilDocumentTitle = findViewById(R.id.tilDocumentTitle);
        tilPageCount = findViewById(R.id.tilPageCount);
        tilCopies = findViewById(R.id.tilCopies);
        etDocumentTitle = findViewById(R.id.etDocumentTitle);
        etPageCount = findViewById(R.id.etPageCount);
        etCopies = findViewById(R.id.etCopies);
        rgPrintMode = findViewById(R.id.rgPrintMode);
        rbBlackAndWhite = findViewById(R.id.rbBlackAndWhite);
        rbColor = findViewById(R.id.rbColor);
        tvSelectedPdf = findViewById(R.id.tvSelectedPdf);
        tvFormError = findViewById(R.id.tvFormError);
        progressForm = findViewById(R.id.progressForm);
        btnPickPdf = findViewById(R.id.btnPickPdf);
        btnPreviewPdf = findViewById(R.id.btnPreviewPdf);
        btnSubmitForm = findViewById(R.id.btnSubmitForm);

        if (editingRequest != null) {
            ActivityUiHelper.setupBackToolbar(this, toolbar, getString(R.string.form_title_edit));
            prefillEditFields();
        } else {
            ActivityUiHelper.setupBackToolbar(this, toolbar, getString(R.string.form_title_submit));
        }

        btnPickPdf.setOnClickListener(v -> pdfPickerLauncher.launch(new String[]{"application/pdf"}));
        btnPreviewPdf.setOnClickListener(v -> previewSelectedOrExistingPdf());
        btnSubmitForm.setOnClickListener(v -> validateAndSubmit());
    }

    private void prefillEditFields() {
        etDocumentTitle.setText(editingRequest.getDocumentTitle());
        etPageCount.setText(String.valueOf(editingRequest.getPageCount()));
        etCopies.setText(String.valueOf(editingRequest.getCopies()));
        if (PrintRequest.MODE_COLOR.equals(editingRequest.getPrintMode())) {
            rbColor.setChecked(true);
        } else {
            rbBlackAndWhite.setChecked(true);
        }
        tvSelectedPdf.setText("Current PDF: " + editingRequest.getFileName());
        btnPickPdf.setText(R.string.btn_replace_pdf);
        btnPreviewPdf.setVisibility(View.VISIBLE);
        btnSubmitForm.setText(R.string.btn_save_changes);
    }

    private void onPdfPicked(Uri uri) {
        if (uri == null) {
            return;
        }
        tvFormError.setVisibility(View.GONE);
        try {
            PdfFileUtils.SelectedPdf picked = PdfFileUtils.readAndValidatePdf(this, uri);
            if (picked.pageCount > RequestValidator.MAX_PAGE_COUNT) {
                selectedPdf = null;
                btnPreviewPdf.setVisibility(editingRequest != null ? View.VISIBLE : View.GONE);
                setPageCountEditable(true);
                String msg = "PDF has " + picked.pageCount + " pages, exceeding the limit of "
                        + RequestValidator.MAX_PAGE_COUNT + " pages.";
                tilPageCount.setError(msg);
                tvFormError.setText(msg);
                tvFormError.setVisibility(View.VISIBLE);
                return;
            }
            selectedPdf = picked;
            tvSelectedPdf.setText(PdfFileUtils.formatSelectedSummary(selectedPdf));
            btnPreviewPdf.setVisibility(View.VISIBLE);
            if (selectedPdf.pageCount > 0) {
                etPageCount.setText(String.valueOf(selectedPdf.pageCount));
                tilPageCount.setError(null);
                setPageCountEditable(false);
            } else {
                setPageCountEditable(true);
            }
        } catch (IllegalArgumentException | IOException e) {
            selectedPdf = null;
            btnPreviewPdf.setVisibility(editingRequest != null ? View.VISIBLE : View.GONE);
            setPageCountEditable(true);
            tvFormError.setText(e.getMessage());
            tvFormError.setVisibility(View.VISIBLE);
        }
    }

    private void setPageCountEditable(boolean editable) {
        etPageCount.setEnabled(editable);
        etPageCount.setFocusable(editable);
        etPageCount.setFocusableInTouchMode(editable);
        etPageCount.setCursorVisible(editable);
        etPageCount.setLongClickable(editable);
        tilPageCount.setHelperText(editable ? "Max 600" : "Auto-detected from PDF (locked)");
    }

    private void validateAndSubmit() {
        tilDocumentTitle.setError(null);
        tilPageCount.setError(null);
        tilCopies.setError(null);
        tvFormError.setVisibility(View.GONE);

        String title = etDocumentTitle.getText() != null ? etDocumentTitle.getText().toString().trim() : "";
        String pagesRaw = etPageCount.getText() != null ? etPageCount.getText().toString().trim() : "";
        String copiesRaw = etCopies.getText() != null ? etCopies.getText().toString().trim() : "";

        boolean valid = true;

        String titleError = RequestValidator.validateDocumentTitle(title);
        if (titleError != null) {
            tilDocumentTitle.setError(titleError);
            valid = false;
        }

        Integer pageCount = RequestValidator.parsePageCount(pagesRaw);
        if (pageCount == null) {
            tilPageCount.setError("Enter a page count between 1 and " + RequestValidator.MAX_PAGE_COUNT + ".");
            valid = false;
        }

        Integer copies = RequestValidator.parseCopies(copiesRaw);
        if (copies == null) {
            tilCopies.setError("Enter copies between 1 and " + RequestValidator.MAX_COPIES + ".");
            valid = false;
        }

        String printMode = rgPrintMode.getCheckedRadioButtonId() == R.id.rbColor
                ? PrintRequest.MODE_COLOR
                : PrintRequest.MODE_BW;

        if (editingRequest == null && selectedPdf == null) {
            tvFormError.setText("Please select a PDF document to upload.");
            tvFormError.setVisibility(View.VISIBLE);
            valid = false;
        }

        if (!valid) {
            return;
        }

        setBusy(true);
        if (editingRequest == null) {
            apiClient.submitRequest(
                    title,
                    pageCount,
                    copies,
                    printMode,
                    selectedPdf.fileName,
                    selectedPdf.bytes,
                    this::handleSubmitResponse
            );
        } else {
            String pdfName = selectedPdf != null ? selectedPdf.fileName : null;
            byte[] pdfBytes = selectedPdf != null ? selectedPdf.bytes : null;
            apiClient.editRequest(
                    editingRequest.getRequestId(),
                    title,
                    pageCount,
                    copies,
                    printMode,
                    pdfName,
                    pdfBytes,
                    this::handleSubmitResponse
            );
        }
    }

    private void handleSubmitResponse(ApiResponse<PrintRequest> response) {
        setBusy(false);
        if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
            return;
        }
        if (response.isSuccess()) {
            if (editingRequest == null && response.getData() != null) {
                SessionManager sm = new SessionManager(this);
                JobNotificationHelper.recordSubmittedJob(this, sm.getUser().getUserId(), response.getData());
            }
            Toast.makeText(this, response.getMessage(), Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
        } else {
            tvFormError.setText(response.getMessage());
            tvFormError.setVisibility(View.VISIBLE);
        }
    }

    private void previewSelectedOrExistingPdf() {
        tvFormError.setVisibility(View.GONE);
        String title = etDocumentTitle.getText() != null && !etDocumentTitle.getText().toString().trim().isEmpty()
                ? etDocumentTitle.getText().toString().trim()
                : (selectedPdf != null ? selectedPdf.fileName : "Document Preview");

        if (selectedPdf != null) {
            try {
                File previewFile = PdfFileUtils.writePreviewCacheFile(this, selectedPdf.fileName, selectedPdf.bytes);
                launchPdfViewer(previewFile, title);
            } catch (IOException e) {
                tvFormError.setText("Unable to prepare PDF preview: " + e.getMessage());
                tvFormError.setVisibility(View.VISIBLE);
            }
            return;
        }

        if (editingRequest != null) {
            setBusy(true);
            File pdfDir = new File(getCacheDir(), "pdfs");
            File target = new File(pdfDir, "request_" + editingRequest.getRequestId() + ".pdf");
            apiClient.downloadPdf(editingRequest.getRequestId(), target, response -> {
                setBusy(false);
                if (ActivityUiHelper.handleUnauthorizedIfNeeded(this, response)) {
                    return;
                }
                if (response.isSuccess() && response.getData() != null) {
                    launchPdfViewer(response.getData(), editingRequest.getDocumentTitle());
                } else {
                    tvFormError.setText(response.getMessage());
                    tvFormError.setVisibility(View.VISIBLE);
                }
            });
        }
    }

    private void launchPdfViewer(File file, String title) {
        Intent intent = new Intent(this, PdfViewerActivity.class);
        intent.putExtra(PdfViewerActivity.EXTRA_PDF_PATH, file.getAbsolutePath());
        intent.putExtra(PdfViewerActivity.EXTRA_TITLE, title);
        startActivity(intent);
    }

    private void setBusy(boolean busy) {
        progressForm.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnPickPdf.setEnabled(!busy);
        btnPreviewPdf.setEnabled(!busy);
        btnSubmitForm.setEnabled(!busy);
    }
}
