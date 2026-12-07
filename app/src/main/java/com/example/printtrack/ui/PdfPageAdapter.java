package com.example.printtrack.ui;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.printtrack.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Renders PDF pages lazily on a single background thread with an LRU bitmap cache.
 */
public class PdfPageAdapter extends RecyclerView.Adapter<PdfPageAdapter.PageViewHolder> {

    private final PdfRenderer pdfRenderer;
    private final int pageCount;
    private final ExecutorService renderExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<Integer, Bitmap> pageCache;
    private volatile boolean closed = false;

    public PdfPageAdapter(PdfRenderer pdfRenderer) {
        this.pdfRenderer = pdfRenderer;
        this.pageCount = pdfRenderer.getPageCount();
        int maxCacheKb = Math.min(16 * 1024, (int) (Runtime.getRuntime().maxMemory() / 1024 / 8));
        this.pageCache = new LruCache<Integer, Bitmap>(Math.max(2048, maxCacheKb)) {
            @Override
            protected int sizeOf(@NonNull Integer key, @NonNull Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_pdf_page, parent, false);
        return new PageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        holder.boundPosition = position;
        holder.tvCaption.setText("Page " + (position + 1) + " of " + pageCount);

        Bitmap cached = pageCache.get(position);
        if (cached != null && !cached.isRecycled()) {
            holder.ivPage.setImageBitmap(cached);
            return;
        }

        holder.ivPage.setImageBitmap(null);
        renderExecutor.execute(() -> {
            if (closed) {
                return;
            }
            Bitmap rendered = renderPage(position);
            if (rendered != null && !closed) {
                pageCache.put(position, rendered);
                mainHandler.post(() -> {
                    if (!closed && holder.boundPosition == position) {
                        holder.ivPage.setImageBitmap(rendered);
                    }
                });
            }
        });
    }

    private Bitmap renderPage(int index) {
        synchronized (pdfRenderer) {
            if (closed || index < 0 || index >= pageCount) {
                return null;
            }
            try (PdfRenderer.Page page = pdfRenderer.openPage(index)) {
                int scale = 2;
                int width = Math.max(1, page.getWidth() * scale);
                int height = Math.max(1, page.getHeight() * scale);
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    @Override
    public int getItemCount() {
        return pageCount;
    }

    public void release() {
        closed = true;
        renderExecutor.shutdownNow();
        pageCache.evictAll();
    }

    static class PageViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivPage;
        final TextView tvCaption;
        int boundPosition = -1;

        PageViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPage = itemView.findViewById(R.id.ivPdfPageItem);
            tvCaption = itemView.findViewById(R.id.tvPdfPageCaption);
        }
    }
}
