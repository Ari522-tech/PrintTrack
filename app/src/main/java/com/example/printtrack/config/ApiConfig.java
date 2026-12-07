package com.example.printtrack.config;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.printtrack.BuildConfig;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Manages and validates the PrintTrack API base URL.
 * Debug builds permit a local LAN/emulator IPv4 address for development;
 * release builds strictly require a public domain or subdomain.
 */
public final class ApiConfig {

    private static final String PREFS_NAME = "printtrack_config";
    private static final String KEY_BASE_URL = "api_base_url";

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^(\\d{1,3}\\.){3}\\d{1,3}$"
    );

    private ApiConfig() {
    }

    public static String getBaseUrl(Context context) {
        return normalizeUrl(BuildConfig.API_BASE_URL);
    }

    public static void setBaseUrl(Context context, String rawUrl) {
        String normalized = normalizeUrl(rawUrl);
        if (!isAllowedConfiguredUrl(normalized)) {
            throw new IllegalArgumentException(
                    BuildConfig.DEBUG
                            ? "Invalid API URL. Enter a valid http/https domain or IPv4 URL."
                            : "Invalid API URL. Use a public domain or subdomain (localhost and IP addresses are prohibited)."
            );
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_BASE_URL, normalized).apply();
    }

    public static void resetToDefault(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_BASE_URL).apply();
    }

    public static String normalizeUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        if (!trimmed.endsWith("/")) {
            trimmed = trimmed + "/";
        }
        return trimmed;
    }

    public static boolean isAllowedConfiguredUrl(String rawUrl) {
        return isAllowedUrl(rawUrl, BuildConfig.DEBUG);
    }

    /**
     * Strict public-domain validator (used for release builds).
     */
    public static boolean isAllowedDomainUrl(String rawUrl) {
        return isAllowedUrl(rawUrl, false);
    }

    public static boolean isAllowedUrl(String rawUrl, boolean allowIpv4ForDebug) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            return false;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            String lowerScheme = scheme.toLowerCase(Locale.US);
            if (!"https".equals(lowerScheme) && !"http".equals(lowerScheme)) {
                return false;
            }
            String lowerHost = host.toLowerCase(Locale.US);
            if ("localhost".equals(lowerHost)
                    || lowerHost.endsWith(".localhost")
                    || lowerHost.endsWith(".local")) {
                return false;
            }
            if (IPV4_PATTERN.matcher(lowerHost).matches()) {
                return allowIpv4ForDebug;
            }
            if (lowerHost.contains(":")) {
                return false;
            }
            return lowerHost.contains(".") && !lowerHost.startsWith(".") && !lowerHost.endsWith(".");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
