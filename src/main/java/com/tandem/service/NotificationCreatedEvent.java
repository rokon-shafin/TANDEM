package com.tandem.service;

/** Post-commit signal for a user-scoped in-app notification. */
public record NotificationCreatedEvent(Long userId, Long notificationId) { }
