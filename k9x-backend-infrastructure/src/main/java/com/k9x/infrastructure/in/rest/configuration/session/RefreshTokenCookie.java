package com.k9x.infrastructure.in.rest.configuration.session;

import org.springframework.http.ResponseCookie;

import java.time.Duration;

/**
 * Centralises the {@code refresh_token} httpOnly cookie configuration so login, refresh and logout
 * all emit a consistent cookie. The path is the refresh endpoint as the browser sees it, so the
 * cookie only travels there: {@code /refresh} when the API is called directly, {@code /api/refresh}
 * in production, where the front proxies the API through its own origin and the cookie is first-party
 * ({@code SameSite=Lax}). Locally: {@code SameSite=Lax}, not {@code Secure}.
 */
public class RefreshTokenCookie {

    public static final String NAME = "refresh_token";

    private final Duration maxAge;
    private final String sameSite;
    private final boolean secure;
    private final String path;

    public RefreshTokenCookie(long refreshTtlDays, String sameSite, boolean secure, String path) {
        this.maxAge = Duration.ofDays(refreshTtlDays);
        this.sameSite = sameSite;
        this.secure = secure;
        this.path = path;
    }

    public ResponseCookie create(String refreshToken) {
        return ResponseCookie.from(NAME, refreshToken)
                .httpOnly(true)
                .path(path)
                .sameSite(sameSite)
                .secure(secure)
                .maxAge(maxAge)
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .path(path)
                .sameSite(sameSite)
                .secure(secure)
                .maxAge(0)
                .build();
    }
}
