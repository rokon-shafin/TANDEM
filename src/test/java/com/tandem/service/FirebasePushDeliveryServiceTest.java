package com.tandem.service;

import com.tandem.repository.MobileDeviceTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class FirebasePushDeliveryServiceTest {
    @Test
    void afterCommitDeliveryUsesItsOwnTransaction() throws Exception {
        var method = FirebasePushDeliveryService.class.getMethod("deliver", NotificationCreatedEvent.class);
        var listener = method.getAnnotation(TransactionalEventListener.class);
        var transaction = method.getAnnotation(Transactional.class);

        assertNotNull(listener);
        assertEquals(org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT, listener.phase());
        assertNotNull(transaction);
        assertEquals(Propagation.REQUIRES_NEW, transaction.propagation());
    }

    @Test
    void senderIsSafelyDisabledWithoutServiceAccountCredentials() {
        MobileDeviceTokenRepository tokens = mock(MobileDeviceTokenRepository.class);
        FirebasePushDeliveryService service = new FirebasePushDeliveryService("", tokens);

        assertFalse(service.isEnabled());
        service.deliver(new NotificationCreatedEvent(12L, 34L));

        verifyNoInteractions(tokens);
    }
}
