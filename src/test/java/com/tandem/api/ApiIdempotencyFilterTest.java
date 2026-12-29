package com.tandem.api;

import com.tandem.model.ApiIdempotencyRecord;
import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies that a repeated write replays the original response instead of
 * executing again, and that secret-bearing endpoints are never stored.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApiIdempotencyFilterTest {
    @Mock IdempotencyService service;
    @Mock ObjectProvider<IdempotencyService> provider;

    private ApiIdempotencyFilter filter;
    private final AtomicInteger executions = new AtomicInteger();

    @BeforeEach
    void setUp() {
        when(provider.getIfAvailable()).thenReturn(service);
        filter = new ApiIdempotencyFilter(provider);
    }

    @Test
    void aRepeatedCreateReplaysTheOriginalResponseWithoutExecutingAgain() throws Exception {
        ApiIdempotencyRecord stored = new ApiIdempotencyRecord(42L, "op-1", "token-1",
                "POST", "/api/v1/tasks", "a".repeat(64), Instant.now().plus(Duration.ofDays(7)));
        stored.complete(201, "application/json", "{\"id\":7}", Instant.now().plus(Duration.ofDays(7)));
        when(service.claim(anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new IdempotencyService.Claim(IdempotencyService.Outcome.ACQUIRED, "token-1", null))
                .thenReturn(new IdempotencyService.Claim(IdempotencyService.Outcome.REPLAY, null, stored));

        MockHttpServletResponse first = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/tasks", "op-1"), first, chain(201, "{\"id\":7}"));
        MockHttpServletResponse second = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/tasks", "op-1"), second, chain(201, "{\"id\":8}"));

        assertEquals(1, executions.get());
        assertEquals(201, first.getStatus());
        assertEquals(201, second.getStatus());
        assertEquals("{\"id\":7}", second.getContentAsString());
        assertEquals("true", second.getHeader("X-Idempotent-Replay"));
        verify(service).complete(eq(42L), eq("op-1"), eq("token-1"), eq(201), anyString(), eq("{\"id\":7}"));
    }

    @Test
    void aConcurrentRepeatWaitsAndThenReplays() throws Exception {
        ApiIdempotencyRecord stored = new ApiIdempotencyRecord(42L, "op-2", "token-1",
                "POST", "/api/v1/planner", "a".repeat(64), Instant.now().plus(Duration.ofDays(7)));
        stored.complete(200, "application/json", "{\"id\":3}", Instant.now().plus(Duration.ofDays(7)));
        when(service.claim(anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new IdempotencyService.Claim(IdempotencyService.Outcome.IN_PROGRESS, null, stored));
        when(service.lookup(anyLong(), anyString(), anyString()))
                .thenReturn(Optional.of(new IdempotencyService.Claim(IdempotencyService.Outcome.REPLAY, null, stored)));

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/planner", "op-2"), response, chain(200, "{\"id\":4}"));

        assertEquals(0, executions.get());
        assertEquals("{\"id\":3}", response.getContentAsString());
    }

    @Test
    void reusingAnOperationIdForADifferentRequestIsRejected() throws Exception {
        when(service.claim(anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new IdempotencyService.Claim(IdempotencyService.Outcome.CONFLICT, null, null));

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/habits", "op-3"), response, chain(201, "{}"));

        assertEquals(0, executions.get());
        assertEquals(409, response.getStatus());
        assertTrue(response.getContentAsString().contains("idempotency_conflict"));
    }

    @Test
    void aFailedWriteReleasesTheClaimSoARetryCanExecute() throws Exception {
        when(service.claim(anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new IdempotencyService.Claim(IdempotencyService.Outcome.ACQUIRED, "token-1", null));

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/tasks", "op-4"), response, chain(400, "{\"code\":\"invalid_request\"}"));

        assertEquals(400, response.getStatus());
        verify(service).release(42L, "op-4", "token-1");
        verify(service, never()).complete(anyLong(), anyString(), anyString(), anyInt(), any(), any());
    }

    @Test
    void secretBearingAndTelemetryWritesAreNeverStored() throws Exception {
        MockHttpServletResponse invitation = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/admin/invitations", "op-5"), invitation, chain(201, "{\"code\":\"secret\"}"));
        MockHttpServletResponse location = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/sharing/location", "op-6"), location, chain(200, "{}"));

        assertEquals(2, executions.get());
        verify(service, never()).claim(anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void writesWithoutAnOperationIdPassThroughUnchanged() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/tasks", null), response, chain(201, "{\"id\":9}"));

        assertEquals(1, executions.get());
        assertEquals("{\"id\":9}", response.getContentAsString());
        verify(service, never()).claim(anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aMalformedOperationIdIsRejected() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/v1/tasks", "not a valid id!"), response, chain(201, "{}"));

        assertEquals(0, executions.get());
        assertEquals(400, response.getStatus());
    }

    @Test
    void coverageIncludesTaskPlannerAndHabitWritesAndExcludesAuth() {
        assertTrue(ApiIdempotencyFilter.isCovered(request("POST", "/api/v1/tasks", "op")));
        assertTrue(ApiIdempotencyFilter.isCovered(request("POST", "/api/v1/planner", "op")));
        assertTrue(ApiIdempotencyFilter.isCovered(request("POST", "/api/v1/habits/3/completions", "op")));
        assertTrue(ApiIdempotencyFilter.isCovered(request("DELETE", "/api/v1/admin/invitations/3", "op")));
        assertFalse(ApiIdempotencyFilter.isCovered(request("POST", "/api/v1/auth/refresh", "op")));
        assertFalse(ApiIdempotencyFilter.isCovered(request("POST", "/api/v1/settings/password", "op")));
        assertFalse(ApiIdempotencyFilter.isCovered(request("GET", "/api/v1/tasks", "op")));
    }

    private FilterChain chain(int status, String body) {
        return (request, response) -> {
            executions.incrementAndGet();
            HttpServletResponse http = (HttpServletResponse) response;
            http.setStatus(status);
            http.setContentType("application/json");
            http.getWriter().write(body);
        };
    }

    private MockHttpServletRequest request(String method, String path, String operationId) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        request.setContent("{\"title\":\"Task\"}".getBytes(StandardCharsets.UTF_8));
        request.setContentType("application/json");
        if (operationId != null) request.addHeader(ApiIdempotencyFilter.HEADER, operationId);
        UserAccount user = new UserAccount();
        user.setEmail("member@example.test");
        user.setDisplayName("Member");
        try {
            java.lang.reflect.Field id = UserAccount.class.getDeclaredField("id");
            id.setAccessible(true);
            id.set(user, 42L);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(user);
        ApiAuthContext.set(request, session);
        return request;
    }
}
