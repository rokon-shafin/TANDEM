package com.tandem.service;

import com.tandem.repository.MobileDeviceTokenRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class FirebasePushDeliveryServiceTest {
    @Test
    void senderIsSafelyDisabledWithoutServiceAccountCredentials() {
        MobileDeviceTokenRepository tokens = mock(MobileDeviceTokenRepository.class);
        FirebasePushDeliveryService service = new FirebasePushDeliveryService("", tokens);

        assertFalse(service.isEnabled());
        service.deliver(new NotificationCreatedEvent(12L, 34L));

        verifyNoInteractions(tokens);
    }
}
