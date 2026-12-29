package com.tandem.api;

import com.tandem.model.ApiIdempotencyRecord;
import com.tandem.model.MobileSession;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Makes API v1 writes idempotent per {@code X-Service-Operation-ID}.
 *
 * <p>The Android client already sends one operation id per user action on
 * task, planner, habit and most other writes, but the server used to accept
 * the header and ignore it, so any retry after a timeout or lost response
 * executed the write again and created a duplicate. This filter claims the
 * operation id for the authenticated account before the controller runs
 * (see {@link IdempotencyService}); a repeat of the same request replays the
 * original 2xx response, and a repeat that arrives while the first attempt
 * is still running waits briefly for it and then replays, instead of
 * executing twice. Reusing an operation id for a different request is
 * rejected with 409.
 *
 * <p>Deliberately excluded, because replaying them would mean persisting a
 * secret or because they are naturally repeatable telemetry/upserts:
 * auth endpoints (login/register/refresh/logout/session revoke; refresh has
 * its own grace window), invitation creation and admin password reset (the
 * response carries a one-time code / temporary password), password change
 * (the request carries credentials), device-token register/revoke (push
 * token in the request), attachment upload (multipart binary), and
 * location / screen-time uploads (high-frequency timestamped telemetry).
 * Writes without the header, and bodies too large to fingerprint in memory,
 * pass through unchanged for backwards compatibility.
 *
 * <p>Runs after the security chain and the feature-access filter, so an
 * unauthenticated or module-blocked request never reaches a replay.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 5)
public class ApiIdempotencyFilter extends OncePerRequestFilter {
    static final String HEADER = "X-Service-Operation-ID";
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Pattern OPERATION_ID = Pattern.compile("[A-Za-z0-9._-]{1,128}");
    /** Bodies above this are passed through unprotected rather than buffered. */
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024;
    /** How long a concurrent repeat waits for the first attempt to finish. */
    private static final long WAIT_MILLIS = 15_000;
    private static final long POLL_MILLIS = 150;

    private final ObjectProvider<IdempotencyService> idempotency;

    public ApiIdempotencyFilter(ObjectProvider<IdempotencyService> idempotency) {
        this.idempotency = idempotency;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String operationId = request.getHeader(HEADER);
        MobileSession session = ApiAuthContext.session(request);
        IdempotencyService service = idempotency.getIfAvailable();
        if (service == null || operationId == null || session == null || session.getUser() == null
                || session.getUser().getId() == null || !isCovered(request)) {
            chain.doFilter(request, response);
            return;
        }
        if (!OPERATION_ID.matcher(operationId).matches()) {
            writeError(request, response, 400, "invalid_request",
                    "X-Service-Operation-ID must be 1-128 letters, digits, dots, dashes or underscores.");
            return;
        }

        byte[] body = request.getInputStream().readAllBytes();
        if (body.length > MAX_BODY_BYTES) {
            chain.doFilter(new CachedBodyRequest(request, body), response);
            return;
        }

        Long userId = session.getUser().getId();
        String path = request.getRequestURI();
        String fingerprint = fingerprint(request, body);
        IdempotencyService.Claim claim = service.claim(userId, operationId, request.getMethod(), path, fingerprint);
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (claim.outcome() == IdempotencyService.Outcome.IN_PROGRESS
                && System.currentTimeMillis() < deadline) {
            if (!sleep()) break;
            Optional<IdempotencyService.Claim> current = service.lookup(userId, operationId, fingerprint);
            if (current.isEmpty()) {
                // The owner failed and released the claim; try to become the owner.
                claim = service.claim(userId, operationId, request.getMethod(), path, fingerprint);
            } else {
                claim = current.get();
            }
        }

        switch (claim.outcome()) {
            case REPLAY -> replay(response, claim.record());
            case CONFLICT -> writeError(request, response, 409, "idempotency_conflict",
                    "This operation id was already used for a different request.");
            case IN_PROGRESS -> {
                response.setHeader("Retry-After", "2");
                writeError(request, response, 409, "operation_in_progress",
                        "This operation is still being processed. Retry with the same operation id.");
            }
            case ACQUIRED -> execute(request, response, chain, service, userId, operationId, claim.claimToken(), body);
        }
    }

    private void execute(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
                         IdempotencyService service, Long userId, String operationId, String claimToken, byte[] body)
            throws ServletException, IOException {
        ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(new CachedBodyRequest(request, body), wrapped);
        } catch (ServletException | IOException | RuntimeException failure) {
            service.release(userId, operationId, claimToken);
            throw failure;
        }
        int status = wrapped.getStatus();
        if (status >= 200 && status < 300) {
            String responseBody = new String(wrapped.getContentAsByteArray(), StandardCharsets.UTF_8);
            service.complete(userId, operationId, claimToken, status, wrapped.getContentType(), responseBody);
        } else {
            // Validation and server errors are not replayed: the same
            // operation id may execute again on a corrected/transient retry.
            service.release(userId, operationId, claimToken);
        }
        wrapped.copyBodyToResponse();
    }

    private void replay(HttpServletResponse response, ApiIdempotencyRecord record) throws IOException {
        response.setStatus(record.getHttpStatus() == null ? 200 : record.getHttpStatus());
        if (record.getContentType() != null) response.setContentType(record.getContentType());
        response.setHeader("X-Idempotent-Replay", "true");
        String body = record.getResponseBody();
        if (body != null && !body.isEmpty()) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
        }
    }

    private boolean sleep() {
        try {
            Thread.sleep(POLL_MILLIS);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    static boolean isCovered(HttpServletRequest request) {
        if (!WRITE_METHODS.contains(request.getMethod())) return false;
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/v1/")) return false;
        if (path.startsWith("/api/v1/auth/")) return false;
        if (path.equals("/api/v1/admin/invitations") && "POST".equals(request.getMethod())) return false;
        if (path.startsWith("/api/v1/admin/users/") && path.endsWith("/reset-password")) return false;
        if (path.equals("/api/v1/settings/password")) return false;
        if (path.startsWith("/api/v1/notifications/device-token")) return false;
        if (path.startsWith("/api/v1/tasks/") && path.endsWith("/attachments")) return false;
        if (path.equals("/api/v1/sharing/location") || path.equals("/api/v1/sharing/screen-time")) return false;
        return true;
    }

    static String fingerprint(HttpServletRequest request, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String head = request.getMethod() + "\n" + request.getRequestURI() + "\n"
                    + (request.getQueryString() == null ? "" : request.getQueryString()) + "\n";
            digest.update(head.getBytes(StandardCharsets.UTF_8));
            digest.update(body);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required for request fingerprinting.", ex);
        }
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response,
                            int status, String code, String message) throws IOException {
        String requestId = request.getHeader("X-Request-ID");
        String body = "{\"timestamp\":\"" + java.time.Instant.now() + "\",\"status\":" + status
                + ",\"code\":\"" + code + "\",\"message\":\"" + message + "\",\"requestId\":"
                + (requestId == null ? "null" : "\"" + requestId.replace("\"", "") + "\"") + "}";
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(body);
    }

    /** Re-supplies the body this filter already read for fingerprinting. */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public int read(byte[] bytes, int offset, int length) {
                    return input.read(bytes, offset, length);
                }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { }
            };
        }

        @Override
        public java.io.BufferedReader getReader() {
            return new java.io.BufferedReader(
                    new java.io.InputStreamReader(new ByteArrayInputStream(body), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() { return body.length; }

        @Override
        public long getContentLengthLong() { return body.length; }
    }
}
