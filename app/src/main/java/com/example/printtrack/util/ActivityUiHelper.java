package com.example.printtrack.util;

import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.printtrack.R;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.notifications.JobNotificationHelper;
import com.example.printtrack.notifications.JobNotificationScheduler;
import com.example.printtrack.ui.LoginActivity;
import com.google.android.material.appbar.MaterialToolbar;

/**
 * Shared activity setup helpers for edge-to-edge insets, toolbars, swipe refresh, and 401 expiry.
 */
public final class ActivityUiHelper {

    private ActivityUiHelper() {
    }

    public static void applyEdgeToEdge(AppCompatActivity activity) {
        EdgeToEdge.enable(activity);
        View root = activity.findViewById(R.id.main);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }
    }

    public static void setupBackToolbar(AppCompatActivity activity, MaterialToolbar toolbar, String title) {
        if (toolbar == null) {
            return;
        }
        if (title != null) {
            toolbar.setTitle(title);
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> activity.finish());
    }

    public static void styleSwipeRefresh(SwipeRefreshLayout swipeRefresh) {
        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.brand_primary, R.color.brand_secondary);
        }
    }

    /**
     * Redirects to LoginActivity when an API response returns HTTP 401 (expired/invalid token).
     * Returns true if handled so callers can stop processing the response.
     */
    public static boolean handleUnauthorizedIfNeeded(AppCompatActivity activity, ApiResponse<?> response) {
        if (response != null && response.getHttpStatus() == 401) {
            SessionManager sessionManager = new SessionManager(activity);
            JobNotificationScheduler.cancel(activity);
            sessionManager.clearSession();
            Toast.makeText(activity, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(activity, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
            activity.finish();
            return true;
        }
        return false;
    }
}
