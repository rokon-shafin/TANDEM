package com.tandem.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Message;
import com.tandem.model.MobileDeviceToken;
import com.tandem.repository.MobileDeviceTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Optional FCM sender. It uses only user-scoped notification IDs in push data. */
@Service
public class FirebasePushDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(FirebasePushDeliveryService.class);
    private final FirebaseMessaging messaging;
    private final MobileDeviceTokenRepository tokens;

    public FirebasePushDeliveryService(
            @Value("${TANDEM_FIREBASE_SERVICE_ACCOUNT_JSON:}") String serviceAccountJson,
            MobileDeviceTokenRepository tokens) {
        this.tokens = tokens;
        this.messaging = createMessaging(serviceAccountJson);
    }

    private FirebaseMessaging createMessaging(String json) {
        if (json == null || json.isBlank()) {
            log.info("Firebase push delivery is disabled: service-account credentials are not configured.");
            return null;
        }
        try {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(new ByteArrayInputStream(
                            json.getBytes(StandardCharsets.UTF_8))))
                    .build();
            String appName = "tandem-push";
            FirebaseApp app = FirebaseApp.getApps().stream()
                    .filter(candidate -> candidate.getName().equals(appName))
                    .findFirst().orElseGet(() -> FirebaseApp.initializeApp(options, appName));
            return FirebaseMessaging.getInstance(app);
        } catch (Exception failure) {
            log.error("Firebase push delivery is disabled: service-account credentials could not be initialized.");
            return null;
        }
    }

    public boolean isEnabled() { return messaging != null; }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deliver(NotificationCreatedEvent event) {
        if (messaging == null || event == null || event.userId() == null || event.notificationId() == null) return;
        List<MobileDeviceToken> recipients = tokens.findAllByUserIdAndRevokedAtIsNull(event.userId());
        for (MobileDeviceToken token : recipients) {
            try {
                messaging.send(Message.builder().setToken(token.getToken())
                        .putData("accountId", event.userId().toString())
                        .putData("notificationId", event.notificationId().toString())
                        .build());
            } catch (FirebaseMessagingException failure) {
                if (failure.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                    token.revoke();
                    tokens.save(token);
                } else {
                    log.warn("Firebase push send failed for device token record {} with code {}.",
                            token.getId(), failure.getMessagingErrorCode());
                }
            }
        }
    }
}
