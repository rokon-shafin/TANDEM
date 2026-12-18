package com.tandem.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;

/**
 * Answers API requests that no controller matches with the JSON error contract.
 *
 * <p>Without this, an unmatched {@code /api/v1/**} path falls through to the container error
 * page, which renders the shared Thymeleaf {@code error.html} and leaves the Android client
 * parsing HTML instead of the documented JSON body.
 */
public class ApiNotFoundFilter extends OncePerRequestFilter {
    private final RequestMappingHandlerMapping handlerMapping;

    public ApiNotFoundFilter(RequestMappingHandlerMapping handlerMapping) {
        this.handlerMapping = handlerMapping;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (hasHandler(request)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"timestamp\":\"" + java.time.Instant.now() + "\",\"status\":404,\"code\":\"not_found\","
                        + "\"message\":\"The requested endpoint could not be found.\",\"requestId\":"
                        + requestId(request) + "}");
        response.flushBuffer();
    }

    /** True when a controller method is mapped for this request path and method. */
    private boolean hasHandler(HttpServletRequest request) {
        try {
            return handlerMapping.getHandler(request) != null;
        } catch (Exception ex) {
            // When the mapping cannot be consulted, let the request continue to the normal handlers.
            return true;
        }
    }

    private static String requestId(HttpServletRequest request) {
        String requestId = request.getHeader("X-Request-ID");
        return requestId == null ? "null" : "\"" + requestId.replace("\"", "") + "\"";
    }
}
