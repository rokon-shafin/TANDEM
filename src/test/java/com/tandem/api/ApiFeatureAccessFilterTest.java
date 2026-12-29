package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.service.FeatureAccessService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * The filter is registered explicitly by SecurityConfig, not as a component:
 * a {@code @Component} filter requiring {@code @Service} beans breaks every
 * {@code @WebMvcTest} slice, which includes component filters but excludes
 * services (CI run #1: 46 ApplicationContext errors).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApiFeatureAccessFilterTest {
    @Mock MobileTokenService tokens;
    @Mock FeatureAccessService featureAccess;

    private ApiFeatureAccessFilter filter;
    private final AtomicInteger executions = new AtomicInteger();
    private final FilterChain chain = (request, response) -> executions.incrementAndGet();

    @BeforeEach
    void setUp() {
        filter = new ApiFeatureAccessFilter(tokens, featureAccess);
        when(featureAccess.requiredForApiPath("/api/v1/tasks"))
                .thenReturn(Optional.of(FeatureAccessService.Feature.TASKS));
    }

    @Test
    void filterIsNotAComponentSoWebSlicesDoNotRequireServiceBeans() {
        assertFalse(ApiFeatureAccessFilter.class.isAnnotationPresent(Component.class));
    }

    @Test
    void restrictedMemberGets403AndChainDoesNotRun() throws Exception {
        UserAccount user = member();
        when(tokens.resolve("Bearer token")).thenReturn(Optional.of(sessionFor(user)));
        when(featureAccess.enabled(user, FeatureAccessService.Feature.TASKS)).thenReturn(false);

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("Bearer token"), response, chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("Tasks"));
        assertEquals(0, executions.get());
    }

    @Test
    void enabledMemberPassesThrough() throws Exception {
        UserAccount user = member();
        when(tokens.resolve("Bearer token")).thenReturn(Optional.of(sessionFor(user)));
        when(featureAccess.enabled(user, FeatureAccessService.Feature.TASKS)).thenReturn(true);

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("Bearer token"), response, chain);

        assertEquals(200, response.getStatus());
        assertEquals(1, executions.get());
    }

    @Test
    void unauthenticatedRequestPassesThroughForSecurityChainToAnswer401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request(null), response, chain);

        assertEquals(1, executions.get());
    }

    private MockHttpServletRequest request(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tasks");
        request.setRequestURI("/api/v1/tasks");
        if (authorization != null) request.addHeader("Authorization", authorization);
        return request;
    }

    private UserAccount member() {
        UserAccount user = new UserAccount();
        user.setEmail("member@example.test");
        user.setDisplayName("Member");
        return user;
    }

    private MobileSession sessionFor(UserAccount user) {
        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(user);
        return session;
    }
}
