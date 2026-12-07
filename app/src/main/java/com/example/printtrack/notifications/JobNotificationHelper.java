package com.example.printtrack.notifications;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;

import com.example.printtrack.R;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.ui.DashboardActivity;
import com.example.printtrack.ui.JobStatusActivity;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Manages notification channels, job state diffing, and system notifications for PrintTrack.
 */
public final class JobNotificationHelper {

    public static final String CHANNEL_ID = "printtrack_job_updates";
    private static final String PREFS_NAME = "printtrack_notif_state";
    private static final String KEY_PREFIX_USER = "statuses_user_";

    public static final class NotificationEvent {
        public final int requestId;
        public final String title;
        public final String message;
        public final PrintRequest request;

        public NotificationEvent(int requestId, String title, String message, PrintRequest request) {
            this.requestId = requestId;
            this.title = title;
            this.message = message;
            this.request = request;
        }
    }

    private JobNotificationHelper() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) {
                return;
            }
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Print Job Updates",
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("Notifies staff when print jobs start or are ready, and notifies operators of new requests.");
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Compares current active jobs against the last recorded snapshot for the signed-in user,
     * posts notifications for relevant changes, and persists the updated snapshot.
     */
    public static synchronized int processJobsSnapshot(Context context, User user, List<PrintRequest> currentJobs) {
        if (context == null || user == null || user.getUserId() <= 0 || currentJobs == null) {
            return 0;
        }

        boolean hasBaseline = hasSavedSnapshot(context, user.getUserId());
        Map<Integer, String> previous = loadSnapshot(context, user.getUserId());

        int posted = 0;
        if (hasBaseline) {
            List<NotificationEvent> events = detectNotifications(user, previous, currentJobs);
            if (!events.isEmpty() && hasNotificationPermission(context)) {
                ensureChannel(context);
                for (NotificationEvent event : events) {
                    postNotification(context, event);
                    posted++;
                }
            }
        }

        Map<Integer, String> updated = new HashMap<>();
        for (PrintRequest job : currentJobs) {
            updated.put(job.getRequestId(), job.getStatus());
        }
        saveSnapshot(context, user.getUserId(), updated);
        return posted;
    }

    /**
     * Records a newly submitted job immediately so status transitions to Ready are always detected
     * even if the requester logs out before returning to the dashboard.
     */
    public static synchronized void recordSubmittedJob(Context context, int userId, PrintRequest request) {
        if (context == null || userId <= 0 || request == null || request.getRequestId() <= 0) {
            return;
        }
        Map<Integer, String> snapshot = loadSnapshot(context, userId);
        snapshot.put(request.getRequestId(), request.getStatus());
        saveSnapshot(context, userId, snapshot);
    }

    /**
     * Pure diffing logic shared by background polling and unit tests.
     */
    public static List<NotificationEvent> detectNotifications(
            User user,
            Map<Integer, String> previousStatuses,
            List<PrintRequest> currentJobs
    ) {
        List<NotificationEvent> events = new ArrayList<>();
        if (user == null || previousStatuses == null || currentJobs == null) {
            return events;
        }

        for (PrintRequest job : currentJobs) {
            if (job.isCancelled()) {
                continue;
            }
            int id = job.getRequestId();
            String prevStatus = previousStatuses.get(id);
            String currStatus = job.getStatus();

            if (user.isStaffRequester()) {
                if (job.getRequesterId() != user.getUserId() || prevStatus == null || prevStatus.equals(currStatus)) {
                    continue;
                }
                if (PrintRequest.STATUS_READY.equals(currStatus)) {
                    events.add(new NotificationEvent(
                            id,
                            "Print Job Ready for Pickup",
                            "\"" + job.getDocumentTitle() + "\" is ready at the campus print centre.",
                            job
                    ));
                } else if (PrintRequest.STATUS_IN_PROGRESS.equals(currStatus)) {
                    events.add(new NotificationEvent(
                            id,
                            "Printing Started",
                            "\"" + job.getDocumentTitle() + "\" is now in progress.",
                            job
                    ));
                }
            } else if (user.isPrintOperator()) {
                if (prevStatus == null && job.isPending()) {
                    String requester = job.getRequesterName().isEmpty()
                            ? "a staff member"
                            : job.getRequesterName();
                    String copyWord = job.getCopies() == 1 ? "copy" : "copies";
                    events.add(new NotificationEvent(
                            id,
                            "New Print Request",
                            "\"" + job.getDocumentTitle() + "\" (" + job.getPageCount()
                                    + " pages, " + job.getCopies() + " " + copyWord + ") from " + requester,
                            job
                    ));
                }
            }
        }
        return events;
    }

    public static void clearSnapshot(Context context, int userId) {
        if (context == null || userId <= 0) {
            return;
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_PREFIX_USER + userId).apply();
    }

    private static void postNotification(Context context, NotificationEvent event) {
        Intent detailIntent = new Intent(context, JobStatusActivity.class);
        detailIntent.putExtra(JobStatusActivity.EXTRA_REQUEST, event.request);

        TaskStackBuilder stackBuilder = TaskStackBuilder.create(context);
        stackBuilder.addNextIntent(new Intent(context, DashboardActivity.class));
        stackBuilder.addNextIntent(detailIntent);

        PendingIntent pendingIntent = stackBuilder.getPendingIntent(
                event.requestId,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_print)
                .setColor(ContextCompat.getColor(context, R.color.brand_primary))
                .setContentTitle(event.title)
                .setContentText(event.message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(event.message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(context).notify(event.requestId, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    private static boolean hasSavedSnapshot(Context context, int userId) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.contains(KEY_PREFIX_USER + userId);
    }

    private static Map<Integer, String> loadSnapshot(Context context, int userId) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PREFIX_USER + userId, "{}");
        Map<Integer, String> map = new HashMap<>();
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                try {
                    map.put(Integer.parseInt(k), obj.optString(k, ""));
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (JSONException ignored) {
        }
        return map;
    }

    private static void saveSnapshot(Context context, int userId, Map<Integer, String> statuses) {
        JSONObject obj = new JSONObject();
        for (Map.Entry<Integer, String> entry : statuses.entrySet()) {
            try {
                obj.put(String.valueOf(entry.getKey()), entry.getValue());
            } catch (JSONException ignored) {
            }
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_PREFIX_USER + userId, obj.toString()).apply();
    }
}
