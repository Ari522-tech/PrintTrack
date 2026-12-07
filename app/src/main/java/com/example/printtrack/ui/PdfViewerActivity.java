package com.example.printtrack.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.printtrack.R;
import com.example.printtrack.util.ActivityUiHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.IOException;

/**
 * In-app PDF viewer with continuous page scrolling, pinch-to-zoom, and external viewer fallback.
 */
public class PdfViewerActivity extends AppCompatActivity {

    public static final String EXTRA_PDF_PATH = "extra_pdf_path";
    public static final String EXTRA_TITLE = "extra_title";

    private File pdfFile;
    private ParcelFileDescriptor fileDescriptor;
    private PdfRenderer pdfRenderer;
    private PdfPageAdapter pageAdapter;
    private LinearLayoutManager layoutManager;
    private RecyclerView rvPdfPages;
    private int currentPageIndex = 0;

    private TextView tvPageIndicator;
    private MaterialButton btnPrevPage;
    private MaterialButton btnNextPage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String path = getIntent().getStringExtra(EXTRA_PDF_PATH);
        if (path == null || path.isEmpty()) {
            finish();
            return;
        }
        pdfFile = new File(path);
        if (!pdfFile.exists()) {
            Toast.makeText(this, "PDF file could not be opened.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_pdf_viewer);
        ActivityUiHelper.applyEdgeToEdge(this);

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        ActivityUiHelper.setupBackToolbar(
                this,
                toolbar,
                title != null && !title.isEmpty() ? title : getString(R.string.pdf_viewer_title)
        );

        rvPdfPages = findViewById(R.id.rvPdfPages);
        tvPageIndicator = findViewById(R.id.tvPageIndicator);
        btnPrevPage = findViewById(R.id.btnPrevPage);
        btnNextPage = findViewById(R.id.btnNextPage);
        MaterialButton btnOpenExternal = findViewById(R.id.btnOpenExternal);

        btnPrevPage.setOnClickListener(v -> jumpToPage(currentPageIndex - 1));
        btnNextPage.setOnClickListener(v -> jumpToPage(currentPageIndex + 1));
        btnOpenExternal.setOnClickListener(v -> openInExternalViewer());

        try {
            fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(fileDescriptor);
            if (pdfRenderer.getPageCount() == 0) {
                Toast.makeText(this, "PDF has no pages.", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            layoutManager = new LinearLayoutManager(this);
            rvPdfPages.setLayoutManager(layoutManager);
            pageAdapter = new PdfPageAdapter(pdfRenderer);
            rvPdfPages.setAdapter(pageAdapter);
            rvPdfPages.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    int visible = layoutManager.findFirstVisibleItemPosition();
                    if (visible != RecyclerView.NO_POSITION && visible != currentPageIndex) {
                        currentPageIndex = visible;
                        updatePageControls();
                    }
                }
            });
            updatePageControls();
        } catch (IOException | SecurityException e) {
            Toast.makeText(this, "Unable to render PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void jumpToPage(int index) {
        if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) {
            return;
        }
        currentPageIndex = index;
        rvPdfPages.smoothScrollToPosition(index);
        updatePageControls();
    }

    private void updatePageControls() {
        int total = pdfRenderer != null ? pdfRenderer.getPageCount() : 1;
        tvPageIndicator.setText("Page " + (currentPageIndex + 1) + " / " + total);
        btnPrevPage.setEnabled(currentPageIndex > 0);
        btnNextPage.setEnabled(currentPageIndex + 1 < total);
    }

    private void openInExternalViewer() {
        try {
            Uri uri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    pdfFile
            );
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open PDF with"));
        } catch (ActivityNotFoundException | IllegalArgumentException e) {
            Toast.makeText(this, "No external PDF viewer installed on this device.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (pageAdapter != null) {
            pageAdapter.release();
        }
        try {
            if (pdfRenderer != null) {
                synchronized (pdfRenderer) {
                    pdfRenderer.close();
                }
            }
            if (fileDescriptor != null) {
                fileDescriptor.close();
            }
        } catch (IOException ignored) {
        }
        super.onDestroy();
    }
}
