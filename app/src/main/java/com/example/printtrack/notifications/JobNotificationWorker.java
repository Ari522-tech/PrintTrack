package com.example.printtrack.notifications;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.network.PrintTrackApiClient;

import java.util.List;

/**
 * Periodic WorkManager worker that checks the hosted API for job status updates or new requests.
 */
public class JobNotificationWorker extends Worker {

    public JobNotificationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SessionManager sessionManager = new SessionManager(context);
        if (!sessionManager.isLoggedIn()) {
            return Result.success();
        }

        User user = sessionManager.getUser();
        PrintTrackApiClient apiClient = new PrintTrackApiClient(context);
        ApiResponse<List<PrintRequest>> response = apiClient.listRequestsSync("active");

        if (response.getHttpStatus() == 401) {
            sessionManager.clearSession();
            JobNotificationHelper.clearSnapshot(context, user.getUserId());
            JobNotificationScheduler.cancel(context);
            return Result.success();
        }

        if (response.isSuccess() && response.getData() != null) {
            JobNotificationHelper.processJobsSnapshot(context, user, response.getData());
        }

        return Result.success();
    }
}
