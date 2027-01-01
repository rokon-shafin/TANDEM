package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.security.LoginRateLimiter;
import com.tandem.security.PasswordPolicy;
import com.tandem.security.RegistrationRateLimiter;
import com.tandem.service.RegistrationService;
import com.tandem.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Authentication endpoints for the Android client: login, refresh, logout and session listing. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthApiController extends ApiController {
    private final MobileSessionRepository sessions;
    private final MobileTokenService tokens;
    private final PasswordEncoder passwords;
    private final LoginRateLimiter loginLimiter;
    private final AccountService accounts;
    private final RegistrationService registration;
    private final RegistrationRateLimiter registrationLimiter;

    public AuthApiController(UserAccountRepository users, MobileSessionRepository sessions,
                             MobileTokenService tokens, PasswordEncoder passwords,
                             LoginRateLimiter loginLimiter, AccountService accounts,
                             RegistrationService registration, RegistrationRateLimiter registrationLimiter) {
        super(users);
        this.sessions = sessions;
        this.tokens = tokens;
        this.passwords = passwords;
        this.loginLimiter = loginLimiter;
        this.accounts = accounts;
        this.registration = registration;
        this.registrationLimiter = registrationLimiter;
    }

    /**
     * Invitation-code registration for the Android client, mirroring the web
     * /register flow: same validation, same RegistrationService (hashed
     * invitations), same rate limiter and generic failure message.
     */
    @PostMapping("/register")
    ResponseEntity<Void> register(@RequestBody ApiRequests.RegisterRequest request, HttpServletRequest http) {
        String email = request == null || request.email() == null ? "" : request.email().trim().toLowerCase(java.util.Locale.ROOT);
        String ip = http.getRemoteAddr();
        if (registrationLimiter.isBlocked(email, ip)) {
            throw ApiException.badRequest(RegistrationService.GENERIC_FAILURE);
        }
        boolean valid = request != null
                && email.length() <= 254 && email.contains("@") && !email.startsWith("@") && !email.endsWith("@")
                && request.displayName() != null && request.displayName().trim().length() >= 2
                && request.displayName().trim().length() <= 100
                && PasswordPolicy.isValid(request.password())
                && request.invitationCode() != null && !request.invitationCode().isBlank()
                && request.invitationCode().length() <= 80;
        if (!valid) {
            registrationLimiter.failed(email, ip);
            throw ApiException.badRequest(PasswordPolicy.isValid(request == null ? null : request.password())
                    ? RegistrationService.GENERIC_FAILURE : PasswordPolicy.MESSAGE);
        }
        String error = registration.register(email, request.displayName().trim(), request.password(), request.invitationCode());
        if (error != null) {
            registrationLimiter.failed(email, ip);
            throw ApiException.badRequest(error);
        }
        registrationLimiter.succeeded(email, ip);
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).build();
    }

    @PostMapping("/login")
    ApiDtos.TokenResponse login(@RequestBody ApiRequests.LoginRequest request, HttpServletRequest http) {
        if (request == null || request.email() == null || request.password() == null) {
            throw ApiException.badRequest("Email and password are required.");
        }
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        String ip = http.getRemoteAddr();
        if (loginLimiter.isBlocked(email, ip)) {
            throw ApiException.unauthorized("Too many sign-in attempts. Wait a few minutes and try again.");
        }
        Optional<UserAccount> found = users.findByEmailIgnoreCase(email);
        if (found.isEmpty() || !passwords.matches(request.password(), found.get().getPasswordHash())) {
            loginLimiter.failed(email, ip);
            throw ApiException.unauthorized("Email or password was not accepted.");
        }
        UserAccount user = found.get();
        if (!user.isActive()) {
            throw ApiException.forbidden("This account is not active.");
        }
        loginLimiter.succeeded(email, ip);

        MobileSession session = new MobileSession();
        session.setSessionIdForCreation(UUID.randomUUID().toString());
        session.setUserForCreation(user);
        session.setDeviceNameForCreation(
                request.deviceName() == null || request.deviceName().isBlank() ? "Android device" : request.deviceName().trim());
        session.setPlatformForCreation(
                request.platform() == null || request.platform().isBlank() ? "Android" : request.platform().trim());
        // The session is persisted by the token service, which sets the token columns first.
        MobileTokenService.IssuedTokens issued = tokens.issue(session);
        return tokenResponse(issued, session, user);
    }

    @PostMapping("/refresh")
    ApiDtos.TokenResponse refresh(@RequestBody ApiRequests.RefreshRequest request) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) {
            throw ApiException.badRequest("A refresh token is required.");
        }
        Optional<MobileTokenService.IssuedTokens> refreshed = tokens.refresh(request.refreshToken());
        if (refreshed.isEmpty()) {
            throw ApiException.unauthorized("Your session expired or was revoked. Sign in again.");
        }
        MobileSession session = tokens.resolve(refreshed.get().accessToken())
                .orElseThrow(() -> ApiException.unauthorized("Your session expired or was revoked. Sign in again."));
        return tokenResponse(refreshed.get(), session, session.getUser());
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest request,
                                @RequestBody(required = false) ApiRequests.LogoutRequest body) {
        MobileSession session = ApiAuthContext.session(request);
        if (body != null && body.refreshToken() != null && !body.refreshToken().isBlank()) {
            tokens.revokeRefreshToken(body.refreshToken());
        } else if (session != null) {
            tokens.revoke(session);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(HttpServletRequest request) {
        MobileSession session = ApiAuthContext.session(request);
        if (session != null) tokens.revokeAllFor(session.getUser());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    ApiDtos.ApiUser me(HttpServletRequest request) {
        UserAccount user = actor(request);
        return new ApiDtos.ApiUser(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRole().name(), user.getTimezone(), user.isMustChangePassword());
    }

    @GetMapping("/sessions")
    List<ApiDtos.DeviceSession> sessions(HttpServletRequest request) {
        UserAccount user = actor(request);
        MobileSession current = ApiAuthContext.session(request);
        String currentId = current == null ? null : current.getSessionId();
        return sessions.findAllByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(user.getId()).stream()
                .map(session -> sessionDto(session, currentId))
                .toList();
    }

    @DeleteMapping("/sessions/{id}")
    ResponseEntity<Void> revokeSession(@PathVariable String id, HttpServletRequest request) {
        UserAccount user = actor(request);
        if (!tokens.revokeSessionId(id, user)) {
            throw ApiException.notFound("That session could not be found.");
        }
        return ResponseEntity.noContent().build();
    }

    private ApiDtos.TokenResponse tokenResponse(MobileTokenService.IssuedTokens issued, MobileSession session, UserAccount user) {
        ApiDtos.DeviceSession sessionDto = sessionDto(session, session.getSessionId());
        ApiDtos.ApiUser userDto = new ApiDtos.ApiUser(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRole().name(), user.getTimezone(), user.isMustChangePassword());
        return new ApiDtos.TokenResponse(issued.accessToken(), issued.refreshToken(), "Bearer",
                tokens.accessTokenTtlSeconds(), sessionDto, userDto);
    }

    private ApiDtos.DeviceSession sessionDto(MobileSession session, String currentSessionId) {
        return new ApiDtos.DeviceSession(session.getSessionId(), session.getDeviceName(), session.getPlatform(),
                iso(session.getCreatedAt()), iso(session.getLastUsedAt()), iso(session.getExpiresAt()),
                session.getSessionId().equals(currentSessionId));
    }
}

