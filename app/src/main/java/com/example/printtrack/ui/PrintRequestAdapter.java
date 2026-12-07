package com.example.printtrack.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.printtrack.R;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.util.StatusBadgeHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying print request summary cards.
 */
public class PrintRequestAdapter extends RecyclerView.Adapter<PrintRequestAdapter.ViewHolder> {

    public interface OnJobClickListener {
        void onJobClick(PrintRequest request);
    }

    private final List<PrintRequest> items = new ArrayList<>();
    private final boolean showRequesterName;
    private final OnJobClickListener listener;

    public PrintRequestAdapter(boolean showRequesterName, OnJobClickListener listener) {
        this.showRequesterName = showRequesterName;
        this.listener = listener;
    }

    public void submitList(List<PrintRequest> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_print_request, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        PrintRequest item = items.get(position);
        holder.tvTitle.setText(item.getDocumentTitle());
        StatusBadgeHelper.bindStatusBadge(holder.tvStatusBadge, item);

        if (showRequesterName && !item.getRequesterName().isEmpty()) {
            holder.tvRequester.setVisibility(View.VISIBLE);
            holder.tvRequester.setText("Requester: " + item.getRequesterName());
        } else {
            holder.tvRequester.setVisibility(View.GONE);
        }

        String specs = item.getPageCount() + " pages  •  "
                + item.getCopies() + (item.getCopies() == 1 ? " copy  •  " : " copies  •  ")
                + item.getPrintModeLabel();
        holder.tvSpecs.setText(specs);

        String timeText = item.isCancelled() && item.getDeletedAt() != null
                ? "Cancelled: " + item.getDeletedAt()
                : "Submitted: " + item.getCreatedAt();
        holder.tvTimestamp.setText(timeText);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onJobClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvStatusBadge;
        final TextView tvRequester;
        final TextView tvSpecs;
        final TextView tvTimestamp;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvItemTitle);
            tvStatusBadge = itemView.findViewById(R.id.tvItemStatusBadge);
            tvRequester = itemView.findViewById(R.id.tvItemRequester);
            tvSpecs = itemView.findViewById(R.id.tvItemSpecs);
            tvTimestamp = itemView.findViewById(R.id.tvItemTimestamp);
        }
    }
}
