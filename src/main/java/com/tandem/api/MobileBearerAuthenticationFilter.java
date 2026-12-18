package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Turns a resolved mobile session into a Spring Security authentication so that
 * {@code /api/**} routes are authorised by the same role rules as the web UI.
 */
public class MobileBearerAuthenticationFilter extends OncePerRequestFilter {
    private final MobileTokenService tokens;

    public MobileBearerAuthenticationFilter(MobileTokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, jakarta.servlet.FilterChain chain)
            throws IOException, jakarta.servlet.ServletException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            tokens.resolve(header).ifPresent(session -> {
                ApiAuthContext.set(request, session);
                authenticate(session, request);
            });
        }
        chain.doFilter(request, response);
    }

    private void authenticate(MobileSession session, HttpServletRequest request) {
        if (SecurityContextHolder.getContext().getAuthentication() != null) return;
        UserAccount user = session.getUser();
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user.getEmail(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
