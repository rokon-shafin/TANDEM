package com.tandem.service;

import com.tandem.security.PasswordPolicy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class RegistrationService {
    public static final String GENERIC_FAILURE = "Unable to register with these details.";

    private final RegistrationTransactionService registrationTransaction;

    public RegistrationService(RegistrationTransactionService registrationTransaction) {
        this.registrationTransaction = registrationTransaction;
    }

    public String register(String email, String displayName, String rawPassword, String invitationCode) {
        PasswordPolicy.requireValid(rawPassword);
        try {
            return registrationTransaction.register(email, displayName, rawPassword, invitationCode);
        } catch (DataIntegrityViolationException duplicateRace) {
            // Translate a concurrent unique-email race outside the transaction
            // and keep the response indistinguishable from an invalid invitation.
            return GENERIC_FAILURE;
        }
    }
}
