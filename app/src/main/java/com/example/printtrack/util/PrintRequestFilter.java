package com.example.printtrack.util;

import com.example.printtrack.model.PrintRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Filters print requests by search query (title or requester name) and status.
 */
public final class PrintRequestFilter {

    public static final String FILTER_ALL = "all";

    private PrintRequestFilter() {
    }

    public static List<PrintRequest> filter(
            List<PrintRequest> source,
            String rawQuery,
            String statusFilter
    ) {
        List<PrintRequest> result = new ArrayList<>();
        if (source == null || source.isEmpty()) {
            return result;
        }

        String query = rawQuery != null ? rawQuery.trim().toLowerCase(Locale.US) : "";
        String normalizedStatus = (statusFilter == null || statusFilter.isEmpty())
                ? FILTER_ALL
                : statusFilter;

        for (PrintRequest item : source) {
            if (!matchesStatus(item, normalizedStatus)) {
                continue;
            }
            if (!matchesQuery(item, query)) {
                continue;
            }
            result.add(item);
        }
        return result;
    }

    private static boolean matchesStatus(PrintRequest item, String statusFilter) {
        if (FILTER_ALL.equals(statusFilter)) {
            return true;
        }
        if (PrintRequest.STATUS_CANCELLED.equals(statusFilter)) {
            return item.isCancelled();
        }
        return !item.isCancelled() && statusFilter.equals(item.getStatus());
    }

    private static boolean matchesQuery(PrintRequest item, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String title = item.getDocumentTitle() != null
                ? item.getDocumentTitle().toLowerCase(Locale.US)
                : "";
        String requester = item.getRequesterName() != null
                ? item.getRequesterName().toLowerCase(Locale.US)
                : "";
        String username = item.getRequesterUsername() != null
                ? item.getRequesterUsername().toLowerCase(Locale.US)
                : "";
        return title.contains(query) || requester.contains(query) || username.contains(query);
    }
}
