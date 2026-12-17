package com.tandem.web;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.FeatureAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.HandlerInterceptor;

public class FeatureAccessInterceptor implements HandlerInterceptor {
    private final FeatureAccessService access;
    private final UserAccountRepository users;

    public FeatureAccessInterceptor(FeatureAccessService access, UserAccountRepository users) {
        this.access = access;
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var feature = access.requiredForPath(request.getServletPath());
        if (feature.isEmpty()) return true;
        Authentication authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) return true;
        UserAccount user = users.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        if (user == null || access.enabled(user, feature.get())) return true;
        throw new FeatureAccessDeniedException("Your account does not have access to the "
                + feature.get().label() + " feature. Ask the Master Admin to enable it.");
    }
}
