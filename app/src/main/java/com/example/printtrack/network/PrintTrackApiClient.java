package com.example.printtrack.network;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.printtrack.config.ApiConfig;
import com.example.printtrack.data.SessionManager;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * HTTP client for the hosted PrintTrack PHP & MySQL API.
 */
public class PrintTrackApiClient {

    public interface Callback<T> {
        void onComplete(ApiResponse<T> response);
    }

    public static final class LoginResult {
        public final String token;
        public final User user;
        public final boolean requiresPasswordSetup;

        public LoginResult(String token, User user, boolean requiresPasswordSetup) {
            this.token = token;
            this.user = user;
            this.requiresPasswordSetup = requiresPasswordSetup;
        }
    }

    public static final class RegisterStaffResult {
        public final User user;
        public final String setupCode;

        public RegisterStaffResult(User user, String setupCode) {
            this.user = user;
            this.setupCode = setupCode;
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private final Context appContext;
    private final SessionManager sessionManager;

    public PrintTrackApiClient(Context context) {
        this.appContext = context.getApplicationContext();
        this.sessionManager = new SessionManager(this.appContext);
    }

    public void login(String username, String password, Callback<LoginResult> callback) {
        EXECUTOR.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("username", username);
                body.put("password", password);
            } catch (JSONException e) {
                postResult(callback, ApiResponse.error(0, "Failed to encode login request."));
                return;
            }
            ApiResponse<LoginResult> result = postJson("login.php", body, false, this::parseLoginResult);
            postResult(callback, result);
        });
    }

    private LoginResult parseLoginResult(JSONObject json) throws JSONException {
        boolean requiresSetup = json.optBoolean("requires_password_setup", false);
        String token = json.optString("token", "");
        JSONObject userObj = json.optJSONObject("user");
        if (userObj == null || (!requiresSetup && token.isEmpty())) {
            throw new JSONException("Missing token or user in response.");
        }
        return new LoginResult(token, User.fromJson(userObj), requiresSetup);
    }

    public void listRequests(String view, Callback<List<PrintRequest>> callback) {
        EXECUTOR.execute(() -> postResult(callback, listRequestsSync(view)));
    }

    /**
     * Synchronous list request intended for background WorkManager workers.
     */
    public ApiResponse<List<PrintRequest>> listRequestsSync(String view) {
        String safeView = (view == null || view.isEmpty()) ? "active" : view;
        return getJson("list_requests.php?view=" + safeView, json -> {
            JSONArray array = json.optJSONArray("requests");
            List<PrintRequest> items = new ArrayList<>();
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item != null) {
                        items.add(PrintRequest.fromJson(item));
                    }
                }
            }
            return items;
        });
    }

    public void getRequest(int requestId, Callback<PrintRequest> callback) {
        EXECUTOR.execute(() -> {
            ApiResponse<PrintRequest> result = getJson("get_request.php?request_id=" + requestId, json -> {
                JSONObject reqObj = json.optJSONObject("request");
                if (reqObj == null) {
                    throw new JSONException("Missing request details.");
                }
                return PrintRequest.fromJson(reqObj);
            });
            postResult(callback, result);
        });
    }

    public void submitRequest(
            String documentTitle,
            int pageCount,
            int copies,
            String printMode,
            String pdfFileName,
            byte[] pdfBytes,
            Callback<PrintRequest> callback
    ) {
        EXECUTOR.execute(() -> {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("document_title", documentTitle);
            fields.put("page_count", String.valueOf(pageCount));
            fields.put("copies", String.valueOf(copies));
            fields.put("print_mode", printMode);

            ApiResponse<PrintRequest> result = postMultipart(
                    "submit_request.php",
                    fields,
                    "pdf_file",
                    pdfFileName,
                    pdfBytes,
                    json -> {
                        JSONObject reqObj = json.optJSONObject("request");
                        return reqObj != null ? PrintRequest.fromJson(reqObj) : null;
                    }
            );
            postResult(callback, result);
        });
    }

    public void editRequest(
            int requestId,
            String documentTitle,
            int pageCount,
            int copies,
            String printMode,
            String optionalPdfFileName,
            byte[] optionalPdfBytes,
            Callback<PrintRequest> callback
    ) {
        EXECUTOR.execute(() -> {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("request_id", String.valueOf(requestId));
            fields.put("document_title", documentTitle);
            fields.put("page_count", String.valueOf(pageCount));
            fields.put("copies", String.valueOf(copies));
            fields.put("print_mode", printMode);

            ApiResponse<PrintRequest> result = postMultipart(
                    "edit_request.php",
                    fields,
                    "pdf_file",
                    optionalPdfFileName,
                    optionalPdfBytes,
                    json -> {
                        JSONObject reqObj = json.optJSONObject("request");
                        return reqObj != null ? PrintRequest.fromJson(reqObj) : null;
                    }
            );
            postResult(callback, result);
        });
    }

    public void cancelRequest(int requestId, Callback<PrintRequest> callback) {
        EXECUTOR.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("request_id", requestId);
            } catch (JSONException e) {
                postResult(callback, ApiResponse.error(0, "Failed to encode request."));
                return;
            }
            ApiResponse<PrintRequest> result = postJson("cancel_request.php", body, true, json -> {
                JSONObject reqObj = json.optJSONObject("request");
                return reqObj != null ? PrintRequest.fromJson(reqObj) : null;
            });
            postResult(callback, result);
        });
    }

    public void updateStatus(int requestId, String status, Callback<PrintRequest> callback) {
        EXECUTOR.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("request_id", requestId);
                body.put("status", status);
            } catch (JSONException e) {
                postResult(callback, ApiResponse.error(0, "Failed to encode request."));
                return;
            }
            ApiResponse<PrintRequest> result = postJson("update_status.php", body, true, json -> {
                JSONObject reqObj = json.optJSONObject("request");
                return reqObj != null ? PrintRequest.fromJson(reqObj) : null;
            });
            postResult(callback, result);
        });
    }

    public void registerStaff(String fullName, String username, Callback<RegisterStaffResult> callback) {
        EXECUTOR.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("full_name", fullName);
                body.put("username", username);
            } catch (JSONException e) {
                postResult(callback, ApiResponse.error(0, "Failed to encode request."));
                return;
            }
            ApiResponse<RegisterStaffResult> result = postJson("register_staff.php", body, true, json -> {
                JSONObject userObj = json.optJSONObject("user");
                String setupCode = json.optString("setup_code", "");
                if (userObj == null || setupCode.isEmpty()) {
                    throw new JSONException("Missing created user or setup code in response.");
                }
                return new RegisterStaffResult(User.fromJson(userObj), setupCode);
            });
            postResult(callback, result);
        });
    }

    public void activateAccount(String username, String setupCode, String password, Callback<LoginResult> callback) {
        EXECUTOR.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("username", username);
                body.put("setup_code", setupCode);
                body.put("password", password);
            } catch (JSONException e) {
                postResult(callback, ApiResponse.error(0, "Failed to encode request."));
                return;
            }
            ApiResponse<LoginResult> result = postJson("activate_account.php", body, false, this::parseLoginResult);
            postResult(callback, result);
        });
    }

    public void downloadPdf(int requestId, File destinationFile, Callback<File> callback) {
        EXECUTOR.execute(() -> {
            ApiResponse<File> result = downloadPdfSync(requestId, destinationFile);
            postResult(callback, result);
        });
    }

    private interface JsonParser<T> {
        T parse(JSONObject json) throws JSONException;
    }

    private <T> ApiResponse<T> getJson(String endpoint, JsonParser<T> parser) {
        HttpURLConnection conn = null;
        try {
            conn = openConnection(endpoint, "GET", true);
            return readJsonResponse(conn, parser);
        } catch (IOException e) {
            return ApiResponse.networkFailure(buildNetworkErrorMessage(e));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private <T> ApiResponse<T> postJson(
            String endpoint,
            JSONObject payload,
            boolean authenticated,
            JsonParser<T> parser
    ) {
        HttpURLConnection conn = null;
        try {
            conn = openConnection(endpoint, "POST", authenticated);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (DataOutputStream out = new DataOutputStream(conn.getOutputStream())) {
                out.write(bytes);
                out.flush();
            }
            return readJsonResponse(conn, parser);
        } catch (IOException e) {
            return ApiResponse.networkFailure(buildNetworkErrorMessage(e));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private <T> ApiResponse<T> postMultipart(
            String endpoint,
            Map<String, String> fields,
            String fileFieldName,
            String fileName,
            byte[] fileBytes,
            JsonParser<T> parser
    ) {
        HttpURLConnection conn = null;
        String boundary = "----PrintTrackBoundary" + UUID.randomUUID().toString().replace("-", "");
        try {
            conn = openConnection(endpoint, "POST", true);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            try (DataOutputStream out = new DataOutputStream(conn.getOutputStream())) {
                for (Map.Entry<String, String> entry : fields.entrySet()) {
                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"" + entry.getKey() + "\"\r\n");
                    out.writeBytes("Content-Type: text/plain; charset=UTF-8\r\n\r\n");
                    out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                    out.writeBytes("\r\n");
                }

                if (fileBytes != null && fileBytes.length > 0 && fileName != null && !fileName.isEmpty()) {
                    String safeName = fileName.replace("\"", "_");
                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"" + fileFieldName
                            + "\"; filename=\"" + safeName + "\"\r\n");
                    out.writeBytes("Content-Type: application/pdf\r\n\r\n");
                    out.write(fileBytes);
                    out.writeBytes("\r\n");
                }

                out.writeBytes("--" + boundary + "--\r\n");
                out.flush();
            }

            return readJsonResponse(conn, parser);
        } catch (IOException e) {
            return ApiResponse.networkFailure(buildNetworkErrorMessage(e));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private ApiResponse<File> downloadPdfSync(int requestId, File destinationFile) {
        HttpURLConnection conn = null;
        try {
            conn = openConnection("download_pdf.php?request_id=" + requestId, "GET", true);
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                File parent = destinationFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                try (InputStream is = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream fos = new FileOutputStream(destinationFile)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        fos.write(buffer, 0, read);
                    }
                    fos.flush();
                }
                return ApiResponse.ok(code, "PDF downloaded.", destinationFile);
            }
            String errBody = readStream(conn.getErrorStream());
            String message = extractErrorMessage(errBody, "Failed to download PDF (HTTP " + code + ").");
            return ApiResponse.error(code, message);
        } catch (IOException e) {
            return ApiResponse.networkFailure(buildNetworkErrorMessage(e));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private HttpURLConnection openConnection(String endpoint, String method, boolean authenticated) throws IOException {
        String baseUrl = ApiConfig.getBaseUrl(appContext);
        if (!ApiConfig.isAllowedConfiguredUrl(baseUrl)) {
            throw new IOException("Hosted API domain is invalid. Localhost and IP addresses are prohibited in release builds.");
        }
        URL url = new URL(baseUrl + endpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestProperty("Accept", "application/json");
        if (authenticated) {
            String token = sessionManager.getToken();
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
        }
        return conn;
    }

    private <T> ApiResponse<T> readJsonResponse(HttpURLConnection conn, JsonParser<T> parser) throws IOException {
        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String rawBody = readStream(stream);
        if (rawBody.trim().isEmpty()) {
            return ApiResponse.error(code, "Empty response from server (HTTP " + code + ").");
        }
        try {
            JSONObject json = new JSONObject(rawBody);
            boolean success = json.optBoolean("success", code >= 200 && code < 300);
            String message = json.optString("message", success ? "Success" : "Request failed.");
            if (success && code >= 200 && code < 300) {
                T data = parser.parse(json);
                return ApiResponse.ok(code, message, data);
            }
            return ApiResponse.error(code, message);
        } catch (JSONException e) {
            return ApiResponse.error(code, "Invalid server response (HTTP " + code + ").");
        }
    }

    private static String extractErrorMessage(String rawBody, String fallback) {
        if (rawBody == null || rawBody.trim().isEmpty()) {
            return fallback;
        }
        try {
            JSONObject json = new JSONObject(rawBody);
            String msg = json.optString("message", "");
            return msg.isEmpty() ? fallback : msg;
        } catch (JSONException e) {
            return fallback;
        }
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        while ((read = stream.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return buffer.toString(StandardCharsets.UTF_8.name());
    }

    private static String buildNetworkErrorMessage(IOException e) {
        String detail = e.getMessage() != null ? e.getMessage() : "";
        if (detail.contains("Localhost and IP addresses are prohibited")) {
            return detail;
        }
        return "Cannot reach the PrintTrack server. Check your internet connection and hosted API URL.";
    }

    private <T> void postResult(Callback<T> callback, ApiResponse<T> response) {
        if (callback == null) {
            return;
        }
        MAIN_HANDLER.post(() -> callback.onComplete(response));
    }
}
