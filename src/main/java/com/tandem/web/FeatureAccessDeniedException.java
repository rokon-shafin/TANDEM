package com.tandem.web;

public class FeatureAccessDeniedException extends org.springframework.security.access.AccessDeniedException {
    public FeatureAccessDeniedException(String message) { super(message); }
}
