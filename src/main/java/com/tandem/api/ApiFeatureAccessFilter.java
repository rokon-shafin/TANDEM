package com.tandem.api;

import com.tandem.service.FeatureAccessService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Enforces the admin-managed per-member module access on /api/v1, matching the
 * web FeatureAccessInterceptor. Unauthenticated requests pass through so the
 * security chain can answer 401; settings/auth/dashboard stay reachable so a
 * restricted member can still sign in and change a temporary password.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class ApiFeatureAccessFilter extends OncePerRequestFilter {
    private final MobileTokenService tokens;
    private final FeatureAccessService featureAccess;

    public ApiFeatureAccessFilter(MobileTokenService tokens, FeatureAccessService featureAccess) {
        this.tokens = tokens;
        this.featureAccess = featureAccess;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var required = featureAccess.requiredForApiPath(request.getRequestURI());
        if (required.isPresent()) {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                var session = tokens.resolve(header);
                if (session.isPresent() && !featureAccess.enabled(session.get().getUser(), required.get())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"code\":\"forbidden\",\"message\":\"The Master Admin has not enabled "
                            + required.get().label() + " for your account.\"}");
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }
}
