package com.eaglepoint.campus.domain;

public final class ErrorCodes {
    public static final String AUTH_INVALID = "AUTH_INVALID";
    public static final String SCOPE_DENIED = "SCOPE_DENIED";
    public static final String ADMIN_ONLY = "ADMIN_ONLY";
    public static final String REAUTH_REQUIRED = "REAUTH_REQUIRED";
    public static final String RESERVATION_FROZEN_USER = "RESERVATION_FROZEN_USER";
    public static final String RESERVATION_DUPLICATE = "RESERVATION_DUPLICATE";
    public static final String RESERVATION_CONFLICT = "RESERVATION_CONFLICT";
    public static final String RESERVATION_TIMEDOUT = "RESERVATION_TIMEDOUT";
    public static final String CAPACITY_FULL = "CAPACITY_FULL";
    public static final String LOT_CLOSED = "LOT_CLOSED";
    public static final String OPTIMISTIC_LOCK = "OPTIMISTIC_LOCK";
    public static final String INVALID_STATE = "INVALID_STATE";
    public static final String UNIQUE_VIOLATION = "UNIQUE_VIOLATION";
    public static final String VALIDATION = "VALIDATION";
    public static final String PRINTER_UNAVAILABLE = "PRINTER_UNAVAILABLE";
    public static final String RETRY_EXHAUSTED = "RETRY_EXHAUSTED";
    private ErrorCodes() {}
}
