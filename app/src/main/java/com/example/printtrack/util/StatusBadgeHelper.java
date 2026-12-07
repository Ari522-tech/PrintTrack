package com.example.printtrack.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.example.printtrack.R;
import com.example.printtrack.model.PrintRequest;

/**
 * Applies consistent status text and badge colors across lists and detail views.
 */
public final class StatusBadgeHelper {

    private StatusBadgeHelper() {
    }

    public static void bindStatusBadge(TextView badgeView, PrintRequest request) {
        Context context = badgeView.getContext();
        badgeView.setText(request.getDisplayStatusLabel());

        int bgRes;
        int fgRes;
        if (request.isCancelled()) {
            bgRes = R.color.status_cancelled_bg;
            fgRes = R.color.status_cancelled_fg;
        } else if (request.isInProgress()) {
            bgRes = R.color.status_progress_bg;
            fgRes = R.color.status_progress_fg;
        } else if (request.isReady()) {
            bgRes = R.color.status_ready_bg;
            fgRes = R.color.status_ready_fg;
        } else {
            bgRes = R.color.status_pending_bg;
            fgRes = R.color.status_pending_fg;
        }

        badgeView.setTextColor(ContextCompat.getColor(context, fgRes));
        ViewCompat.setBackgroundTintList(
                badgeView,
                ColorStateList.valueOf(ContextCompat.getColor(context, bgRes))
        );
    }
}
