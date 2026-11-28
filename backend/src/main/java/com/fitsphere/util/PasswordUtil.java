package com.fitsphere.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * BCrypt password hashing and verification, plus the password policy:
 * at least 6 characters and no whitespace.
 */
public final class PasswordUtil {

    public static final int MIN_LENGTH = 6;
    /** BCrypt only uses the first 72 bytes of a password. */
    public static final int MAX_LENGTH = 72;
    private static final int COST = 10;

    private PasswordUtil() {
    }

    /** Returns the BCrypt hash of a plaintext password. */
    public static String hash(String plaintext) {
        return BCrypt.hashpw(plaintext, BCrypt.gensalt(COST));
    }

    /** True when {@code plaintext} matches the stored BCrypt {@code hash}. */
    public static boolean verify(String plaintext, String hash) {
        if (plaintext == null || hash == null || hash.isEmpty()) {
            return false;
        }
        try {
            return BCrypt.checkpw(plaintext, hash);
        } catch (RuntimeException e) {
            return false; // malformed hash in the database
        }
    }

    /**
     * Checks the password policy.
     *
     * @return null when the password is acceptable, otherwise the reason it is not
     */
    public static String policyViolation(String password) {
        if (password == null || password.isEmpty()) {
            return "is required.";
        }
        if (password.length() < MIN_LENGTH) {
            return "must be at least " + MIN_LENGTH + " characters.";
        }
        if (password.length() > MAX_LENGTH) {
            return "must be at most " + MAX_LENGTH + " characters.";
        }
        for (int i = 0; i < password.length(); i++) {
            if (Character.isWhitespace(password.charAt(i))) {
                return "cannot contain spaces.";
            }
        }
        return null;
    }
}
