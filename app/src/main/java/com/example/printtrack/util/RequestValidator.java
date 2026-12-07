package com.example.printtrack.util;

/**
 * Shared form validation helpers for print requests and staff registration.
 */
public final class RequestValidator {

    public static final int MAX_PAGE_COUNT = 600;
    public static final int MAX_COPIES = 500;

    private RequestValidator() {
    }

    public static String validateDocumentTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.trim().isEmpty()) {
            return "Document title is required.";
        }
        if (rawTitle.trim().length() > 255) {
            return "Document title must be 255 characters or fewer.";
        }
        return null;
    }

    public static Integer parsePageCount(String rawValue) {
        return parseIntInRange(rawValue, 1, MAX_PAGE_COUNT);
    }

    public static Integer parseCopies(String rawValue) {
        return parseIntInRange(rawValue, 1, MAX_COPIES);
    }

    public static Integer parsePositiveInt(String rawValue) {
        return parseIntInRange(rawValue, 1, Integer.MAX_VALUE);
    }

    public static Integer parseIntInRange(String rawValue, int min, int max) {
        if (rawValue == null || rawValue.trim().isEmpty()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(rawValue.trim());
            return (parsed >= min && parsed <= max) ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String validateUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.trim().isEmpty()) {
            return "Username is required.";
        }
        String trimmed = rawUsername.trim();
        if (!trimmed.matches("^[A-Za-z0-9_.-]{3,50}$")) {
            return "Username must be 3-50 characters (letters, numbers, _, ., -).";
        }
        return null;
    }

    public static String validatePassword(String password) {
        if (password == null || password.isEmpty()) {
            return "Password is required.";
        }
        if (password.length() < 6) {
            return "Password must be at least 6 characters.";
        }
        return null;
    }

    public static String validateSetupCode(String rawCode) {
        if (rawCode == null || rawCode.trim().isEmpty()) {
            return "One-time setup code is required.";
        }
        String normalized = rawCode.replaceAll("[\\s-]+", "");
        if (!normalized.matches("^[A-Za-z0-9]{8}$")) {
            return "Enter the 8-character setup code provided by the print operator.";
        }
        return null;
    }
}
