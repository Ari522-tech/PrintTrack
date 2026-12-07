package com.example.printtrack.network;

/**
 * Represents a parsed response or network failure from the PrintTrack API.
 */
public class ApiResponse<T> {

    private final boolean success;
    private final int httpStatus;
    private final String message;
    private final T data;
    private final boolean networkError;

    public ApiResponse(boolean success, int httpStatus, String message, T data, boolean networkError) {
        this.success = success;
        this.httpStatus = httpStatus;
        this.message = message;
        this.data = data;
        this.networkError = networkError;
    }

    public static <T> ApiResponse<T> ok(int httpStatus, String message, T data) {
        return new ApiResponse<>(true, httpStatus, message, data, false);
    }

    public static <T> ApiResponse<T> error(int httpStatus, String message) {
        return new ApiResponse<>(false, httpStatus, message, null, false);
    }

    public static <T> ApiResponse<T> networkFailure(String message) {
        return new ApiResponse<>(false, 0, message, null, true);
    }

    public boolean isSuccess() {
        return success;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public boolean isNetworkError() {
        return networkError;
    }
}
