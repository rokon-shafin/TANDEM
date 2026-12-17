package com.tandem.web;

/** Exception whose message is intentionally written for display to the current user. */
public class UserFacingException extends RuntimeException {
    public UserFacingException(String message) { super(message); }
    public UserFacingException(String message, Throwable cause) { super(message, cause); }
}
