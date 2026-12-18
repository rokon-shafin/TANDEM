package com.tandem.service;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    @Test
    void returnsTheSameGenericFailureForAConcurrentDuplicateEmailRace() {
        RegistrationTransactionService transaction = mock(RegistrationTransactionService.class);
        when(transaction.register(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new DataIntegrityViolationException("unique email"));
        RegistrationService service = new RegistrationService(transaction);

        assertEquals(RegistrationService.GENERIC_FAILURE,
                service.register("user@example.test", "User Name", "Strong-password-123", "invite"));
    }

    @Test
    void rejectsOutOfRangePasswordsBeforeStartingRegistrationTransaction() {
        RegistrationTransactionService transaction = mock(RegistrationTransactionService.class);
        RegistrationService service = new RegistrationService(transaction);

        assertThrows(IllegalArgumentException.class,
                () -> service.register("user@example.test", "User Name", "short", "invite"));
        verifyNoInteractions(transaction);
    }
}
