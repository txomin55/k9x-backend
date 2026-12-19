package com.k9x.infrastructure.in.rest.configuration.session;

import com.github.benmanes.caffeine.cache.Cache;
import com.k9x.application.users.port.GetUserInfoPersistencePort;
import com.k9x.application.users.use_case.dto.AuthTokenDTO;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import com.k9x.infrastructure.configuration.authentication.SecurityProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;

/**
 * Who a {@code Bearer} access token belongs to, checked the same way for every filter that needs to know: the
 * {@code Auth} filter, which rejects what does not check out on {@code /secured/}, and the {@code Maintenance}
 * filter, which lets the support account through.
 */
@Component
public class TokenUserResolver {

    private final AuthorizationExtractor authorizationExtractor;
    private final Cache<String, String> authTokenCache;
    private final Cache<String, UserInfoDTO> userInfoCache;
    private final GetUserInfoPersistencePort getUserInfoPort;
    private final Duration tokenTtl;

    public TokenUserResolver(
            AuthorizationExtractor authorizationExtractor,
            Cache<String, String> authTokenCache,
            Cache<String, UserInfoDTO> userInfoCache,
            GetUserInfoPersistencePort getUserInfoPort,
            SecurityProperties securityProperties
    ) {
        this.authorizationExtractor = authorizationExtractor;
        this.authTokenCache = authTokenCache;
        this.userInfoCache = userInfoCache;
        this.getUserInfoPort = getUserInfoPort;
        this.tokenTtl = Duration.ofMinutes(securityProperties.jwtCacheTtlMinutes());
    }

    /**
     * Best effort: the user of a valid token, empty for a missing, malformed, stale or unknown one. Never throws.
     */
    public Optional<UserInfoDTO> resolve(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.contains(" ")) {
            return Optional.empty();
        }
        try {
            AuthTokenDTO tokenDetails = parse(authorizationHeader);
            if (!isValidInCache(tokenDetails)) {
                return Optional.empty();
            }
            return Optional.ofNullable(findUser(tokenDetails.getSubject()));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    /**
     * The token's claims; throws on a malformed header or token.
     */
    public AuthTokenDTO parse(String authorizationHeader) {
        return authorizationExtractor.getDataFromToken(authorizationHeader.split(" ")[1]);
    }

    public UserInfoDTO findUser(String subject) {
        UserInfoDTO cached = userInfoCache.getIfPresent(subject);
        if (cached != null) {
            return cached;
        }
        UserInfoDTO userInfo = getUserInfoPort.findById(subject);
        if (userInfo != null) {
            userInfoCache.put(subject, userInfo);
        }
        return userInfo;
    }

    public boolean isValidInCache(AuthTokenDTO tokenDetails) {
        if (tokenDetails == null || tokenDetails.getSubject() == null) {
            return false;
        }

        String cached = authTokenCache.getIfPresent(tokenDetails.getSubject());
        if (cached == null) {
            return false;
        }

        AuthTokenDTO cachedDetails = authorizationExtractor.getDataFromToken(cached);
        if (cachedDetails == null) {
            return false;
        }

        if (!Objects.equals(cachedDetails.getSubject(), tokenDetails.getSubject())) {
            return false;
        }

        if (cachedDetails.getVersion() != tokenDetails.getVersion()) {
            return false;
        }

        if (!Objects.equals(cachedDetails.getIssuer(), tokenDetails.getIssuer())) {
            return false;
        }

        if (cachedDetails.getAudience() == null || tokenDetails.getAudience() == null) {
            return false;
        }
        if (!cachedDetails.getAudience().equals(tokenDetails.getAudience())) {
            return false;
        }

        Date issuedAt = cachedDetails.getIssuedAt();
        if (issuedAt == null) {
            return false;
        }
        Instant expiresAt = issuedAt.toInstant().plus(tokenTtl);
        return Instant.now().isBefore(expiresAt);
    }
}
