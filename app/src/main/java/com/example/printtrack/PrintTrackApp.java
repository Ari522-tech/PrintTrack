package com.example.printtrack;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.network.PrintTrackApiClient;
import com.example.printtrack.notifications.JobNotificationHelper;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Application entry point that runs lightweight foreground polling so requesters
 * receive Ready notifications promptly while the app is active, complementing WorkManager.
 */
public class PrintTrackApp extends Application implements Application.ActivityLifecycleCallbacks {

    private static final long FOREGROUND_POLL_SECONDS = 10L;

    private final ScheduledExecutorService pollExecutor = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pollTask;
    private int startedActivities = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        JobNotificationHelper.ensureChannel(this);
        registerActivityLifecycleCallbacks(this);
    }

    private synchronized void startForegroundPolling() {
        if (pollTask != null && !pollTask.isCancelled()) {
            return;
        }
        pollTask = pollExecutor.scheduleWithFixedDelay(
                this::pollActiveJobs,
                FOREGROUND_POLL_SECONDS,
                FOREGROUND_POLL_SECONDS,
                TimeUnit.SECONDS
        );
    }

    private synchronized void stopForegroundPolling() {
        if (pollTask != null) {
            pollTask.cancel(false);
            pollTask = null;
        }
    }

    private void pollActiveJobs() {
        SessionManager sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            return;
        }
        User user = sessionManager.getUser();
        PrintTrackApiClient apiClient = new PrintTrackApiClient(this);
        ApiResponse<List<PrintRequest>> response = apiClient.listRequestsSync("active");
        if (response.isSuccess() && response.getData() != null) {
            JobNotificationHelper.processJobsSnapshot(this, user, response.getData());
        }
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (startedActivities == 0) {
            startForegroundPolling();
        }
        startedActivities++;
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        startedActivities = Math.max(0, startedActivities - 1);
        if (startedActivities == 0) {
            stopForegroundPolling();
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
    }
}
