package com.fitsphere.util;

/**
 * A request failure that maps to the standard error envelope of
 * docs/API_CONTRACT.md: an HTTP status, an error code and a message.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public static ApiException validation(String message) {
        return new ApiException(400, "VALIDATION_ERROR", message);
    }

    public static ApiException invalidCurrentPassword() {
        return new ApiException(400, "INVALID_CURRENT_PASSWORD", "The current password is incorrect.");
    }

    public static ApiException classNotBookable() {
        return new ApiException(400, "CLASS_NOT_BOOKABLE", "Class is not available for booking.");
    }

    public static ApiException authenticationRequired() {
        return new ApiException(401, "AUTHENTICATION_REQUIRED", "You need to log in to access this resource.");
    }

    public static ApiException invalidCredentials() {
        return new ApiException(401, "INVALID_CREDENTIALS", "Incorrect email or password.");
    }

    public static ApiException accessDenied() {
        return new ApiException(403, "ACCESS_DENIED", "You do not have permission to access this resource.");
    }

    public static ApiException accessDenied(String message) {
        return new ApiException(403, "ACCESS_DENIED", message);
    }

    public static ApiException subscriptionRequired() {
        return new ApiException(403, "SUBSCRIPTION_REQUIRED", "Active subscription required.");
    }

    public static ApiException notFound(String what) {
        return new ApiException(404, "RESOURCE_NOT_FOUND", what + " not found.");
    }

    public static ApiException duplicateBooking() {
        return new ApiException(409, "DUPLICATE_BOOKING", "You have already booked this class.");
    }

    public static ApiException classFull() {
        return new ApiException(409, "CLASS_FULL", "Class is full.");
    }

    public static ApiException emailAlreadyExists() {
        return new ApiException(409, "EMAIL_ALREADY_EXISTS", "This email address is already in use.");
    }

    public static ApiException rateLimitExceeded(String message) {
        return new ApiException(429, "RATE_LIMIT_EXCEEDED", message);
    }

    public static ApiException aiServiceUnavailable(String message) {
        return new ApiException(503, "AI_SERVICE_UNAVAILABLE", message);
    }

    public static ApiException aiTimeout(String message) {
        return new ApiException(504, "AI_TIMEOUT", message);
    }

    public static ApiException internal() {
        return new ApiException(500, "INTERNAL_SERVER_ERROR", "An unexpected error occurred. Please try again.");
    }
}
