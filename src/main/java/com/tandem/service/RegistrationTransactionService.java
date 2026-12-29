package com.tandem.service;

import com.tandem.model.Invitation;
import com.tandem.model.UserAccount;
import com.tandem.repository.InvitationRepository;
import com.tandem.repository.UserAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.time.ZoneId;
import java.util.Locale;

@Service
public class RegistrationTransactionService {
    private final UserAccountRepository users;
    private final InvitationRepository invitations;
    private final PasswordEncoder encoder;
    private String appTimeZone;

    @Value("${app.time-zone:Asia/Dhaka}")
    void configureAppTimeZone(String zone) { this.appTimeZone = ZoneId.of(zone).getId(); }

    public RegistrationTransactionService(UserAccountRepository users, InvitationRepository invitations, PasswordEncoder encoder) {
        this.users = users;
        this.invitations = invitations;
        this.encoder = encoder;
    }

    @Transactional
    public String register(String email, String displayName, String rawPassword, String invitationCode) {
        String presented = invitationCode.trim();
        Invitation invitation = invitations.findByCodeForUpdate(InvitationCodes.hash(presented))
                .filter(Invitation::isUsable)
                // Legacy invitations created before hashing stored the raw code.
                .or(() -> invitations.findByCodeForUpdate(presented).filter(Invitation::isUsable))
                .orElse(null);
        if (invitation == null) return RegistrationService.GENERIC_FAILURE;

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) return RegistrationService.GENERIC_FAILURE;

        UserAccount user = new UserAccount();
        user.setEmail(normalizedEmail);
        user.setDisplayName(displayName.trim());
        user.setPasswordHash(encoder.encode(rawPassword));
        user.setRole(UserAccount.Role.USER);
        if (appTimeZone != null) user.setTimezone(appTimeZone);
        // A blank invitation feature list means no selection was made, not
        // "no modules", and an explicit list chosen before sharing existed
        // must not silently block the new member's location/screen-time
        // uploads after they consent. See FeatureAccessService.
        user.setFeatureAccess(FeatureAccessService.ensureSharingModules(invitation.getAllowedFeatures()));
        users.saveAndFlush(user);

        invitation.setUsedCount(invitation.getUsedCount() + 1);
        return null;
    }
}
