package com.tandem.api;

import com.tandem.model.MobileSession;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Holds the mobile session resolved for the current request.
 *
 * <p>The session is attached as a request attribute by the bearer-token filter, so
 * controllers can read it without re-parsing the token.
 */
public final class ApiAuthContext {
    static final String ATTRIBUTE = ApiAuthContext.class.getName();

    private ApiAuthContext() { }

    public static void set(HttpServletRequest request, MobileSession session) {
        request.setAttribute(ATTRIBUTE, session);
    }

    public static MobileSession session(HttpServletRequest request) {
        if (request == null) return null;
        Object attribute = request.getAttribute(ATTRIBUTE);
        return attribute instanceof MobileSession resolved ? resolved : null;
    }
}
