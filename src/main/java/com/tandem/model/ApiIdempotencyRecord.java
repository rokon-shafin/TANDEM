package com.tandem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * One claimed {@code X-Service-Operation-ID} for one account.
 *
 * <p>The row is inserted as {@link #IN_PROGRESS} before the write executes;
 * the unique constraint on {@code (user_id, operation_id)} is what stops two
 * concurrent repeats of the same user action from both executing. On a 2xx
 * response the row becomes {@link #COMPLETED} and keeps that response so a
 * later repeat can be answered with the original result. {@code claimToken}
 * identifies the request that owns the claim, so a request whose lease
 * expired and was taken over cannot overwrite the new owner's result.
 */
@Entity
@Table(name = "api_idempotency_records",
        uniqueConstraints = @UniqueConstraint(name = "api_idempotency_records_user_operation_key",
                columnNames = {"user_id", "operation_id"}))
public class ApiIdempotencyRecord {
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String COMPLETED = "COMPLETED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "user_id", nullable = false) private Long userId;

    @Column(name = "operation_id", nullable = false, length = 128) private String operationId;

    @Column(name = "claim_token", nullable = false, length = 36) private String claimToken;

    @Column(name = "request_method", nullable = false, length = 10) private String requestMethod;

    @Column(name = "request_path", nullable = false, length = 512) private String requestPath;

    /** SHA-256 hex of method + path + query + body; the body itself is not stored. */
    @Column(name = "request_fingerprint", nullable = false, length = 64) private String requestFingerprint;

    @Column(nullable = false, length = 20) private String status = IN_PROGRESS;

    @Column(name = "http_status") private Integer httpStatus;

    @Column(name = "content_type", length = 255) private String contentType;

    @Column(name = "response_body", columnDefinition = "TEXT") private String responseBody;

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();

    /** Lease deadline while in progress; retention deadline once completed. */
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;

    public ApiIdempotencyRecord() { }

    public ApiIdempotencyRecord(Long userId, String operationId, String claimToken, String requestMethod,
                                String requestPath, String requestFingerprint, Instant expiresAt) {
        this.userId = userId;
        this.operationId = operationId;
        this.claimToken = claimToken;
        this.requestMethod = requestMethod;
        this.requestPath = requestPath;
        this.requestFingerprint = requestFingerprint;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getOperationId() { return operationId; }
    public String getClaimToken() { return claimToken; }
    public String getRequestMethod() { return requestMethod; }
    public String getRequestPath() { return requestPath; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public String getStatus() { return status; }
    public Integer getHttpStatus() { return httpStatus; }
    public String getContentType() { return contentType; }
    public String getResponseBody() { return responseBody; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getExpiresAt() { return expiresAt; }

    public boolean isCompleted() { return COMPLETED.equals(status); }

    public void complete(int httpStatus, String contentType, String responseBody, Instant expiresAt) {
        this.status = COMPLETED;
        this.httpStatus = httpStatus;
        this.contentType = contentType;
        this.responseBody = responseBody;
        this.expiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }
}
