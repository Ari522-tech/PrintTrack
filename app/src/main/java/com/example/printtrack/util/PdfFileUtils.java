package com.example.printtrack.util;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Helpers for validating and reading PDF files picked via Android Storage Access Framework.
 */
public final class PdfFileUtils {

    public static final int MAX_PDF_BYTES = 15 * 1024 * 1024; // 15 MB

    public static final class SelectedPdf {
        public final String fileName;
        public final byte[] bytes;
        public final int pageCount;

        public SelectedPdf(String fileName, byte[] bytes, int pageCount) {
            this.fileName = fileName;
            this.bytes = bytes;
            this.pageCount = pageCount;
        }
    }

    private PdfFileUtils() {
    }

    public static String getDisplayName(Context context, Uri uri) {
        if (uri == null) {
            return "";
        }
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "document.pdf";
    }

    public static SelectedPdf readAndValidatePdf(Context context, Uri uri) throws IOException {
        if (uri == null) {
            throw new IllegalArgumentException("Please select a PDF file.");
        }

        ContentResolver resolver = context.getContentResolver();
        String mimeType = resolver.getType(uri);
        String displayName = getDisplayName(context, uri);

        if (mimeType != null && !mimeType.equalsIgnoreCase("application/pdf")
                && !displayName.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Only PDF files are supported.");
        }

        byte[] bytes;
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) {
                throw new IOException("Unable to open the selected PDF file.");
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = is.read(chunk)) != -1) {
                total += read;
                if (total > MAX_PDF_BYTES) {
                    throw new IllegalArgumentException("PDF file must be 15 MB or smaller.");
                }
                buffer.write(chunk, 0, read);
            }
            bytes = buffer.toByteArray();
        }

        if (!isValidPdfHeader(bytes)) {
            throw new IllegalArgumentException("Selected file is not a valid PDF document.");
        }

        if (!displayName.toLowerCase().endsWith(".pdf")) {
            displayName = displayName + ".pdf";
        }

        int pageCount = countPdfPages(context, uri);
        return new SelectedPdf(displayName, bytes, pageCount);
    }

    /**
     * Counts PDF pages using Android's PdfRenderer without rendering bitmaps.
     * Returns 0 if the PDF is encrypted or page count cannot be determined.
     */
    public static int countPdfPages(Context context, Uri uri) {
        if (context == null || uri == null) {
            return 0;
        }
        ContentResolver resolver = context.getContentResolver();
        try (ParcelFileDescriptor pfd = resolver.openFileDescriptor(uri, "r")) {
            if (pfd == null) {
                return 0;
            }
            try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                return Math.max(0, renderer.getPageCount());
            }
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            return 0;
        }
    }

    public static String formatSelectedSummary(SelectedPdf pdf) {
        String sizeText = formatFileSize(pdf.bytes.length);
        if (pdf.pageCount > 0) {
            String pageLabel = pdf.pageCount == 1 ? "1 page" : pdf.pageCount + " pages";
            return "Selected: " + pdf.fileName + " (" + sizeText + " • " + pageLabel + ")";
        }
        return "Selected: " + pdf.fileName + " (" + sizeText + " • enter page count manually)";
    }

    public static boolean isValidPdfHeader(byte[] bytes) {
        if (bytes == null || bytes.length < 5) {
            return false;
        }
        return bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
    }

    public static File writePreviewCacheFile(Context context, String fileName, byte[] bytes) throws IOException {
        File pdfDir = new File(context.getCacheDir(), "pdfs");
        if (!pdfDir.exists() && !pdfDir.mkdirs() && !pdfDir.exists()) {
            throw new IOException("Unable to create preview cache directory.");
        }
        String safeName = (fileName != null && !fileName.trim().isEmpty())
                ? fileName.replaceAll("[^A-Za-z0-9._-]", "_")
                : "preview.pdf";
        File outFile = new File(pdfDir, "preview_" + safeName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(bytes);
            fos.flush();
        }
        return outFile;
    }

    public static String formatFileSize(int byteCount) {
        if (byteCount < 1024) {
            return byteCount + " B";
        }
        double kb = byteCount / 1024.0;
        if (kb < 1024.0) {
            return String.format(java.util.Locale.US, "%.1f KB", kb);
        }
        return String.format(java.util.Locale.US, "%.2f MB", kb / 1024.0);
    }
}
