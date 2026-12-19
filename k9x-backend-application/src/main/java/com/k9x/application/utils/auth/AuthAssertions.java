package com.k9x.application.utils.auth;

import com.k9x.domain.exceptions.ForbiddenResourceException;
import com.k9x.domain.exceptions.UnauthorizedResourceException;

/**
 * Shared authorization guards for the service-case layer, so cross-cutting rules live in a single place
 * instead of being duplicated in every service case.
 */
public final class AuthAssertions {

    /**
     * The support account: it owns the imports, runs the operator endpoints ({@code /secured/admin/...}) and is
     * the only one that gets through while the app is in maintenance. The one place its address is written.
     */
    public static final String SUPPORT_EMAIL = "k9x.support@gmail.com";

    private AuthAssertions() {}

    /**
     * Organizer-only gate.
     */
    public static void assertOrganizer(boolean organizer, String userId) {
        if (!organizer) {
            throw new UnauthorizedResourceException();
        }
    }

    public static boolean isSupport(String email) {
        return SUPPORT_EMAIL.equalsIgnoreCase(email);
    }

    /**
     * Support-only gate: anybody else is authenticated but not allowed, a 403.
     */
    public static void assertSupport(String email) {
        if (!isSupport(email)) {
            throw new ForbiddenResourceException();
        }
    }
}
