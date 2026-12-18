package com.tandem.api;

/**
 * JSON error body returned by every /api/v1 endpoint.
 * Field names must stay in sync with the Android {@code ApiError} model.
 */
public record ApiError(String timestamp, int status, String code, String message, String requestId) {
    public static ApiError of(int status, String code, String message, String requestId) {
        return new ApiError(java.time.Instant.now().toString(), status, code, message, requestId);
    }
}
