package com.k9x.infrastructure.in.rest.configuration.filter;

import com.k9x.application.users.use_case.dto.AuthTokenDTO;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import com.k9x.infrastructure.in.rest.configuration.session.TokenUserResolver;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Runs after {@code Cors} and {@code Maintenance}: demands a valid token on {@code /secured/} and resolves the
 * optional one on public paths, so the endpoint can tell who is asking.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class Auth implements Filter {

    private static final Logger log = LoggerFactory.getLogger(Auth.class);

    public static final String USER_DETAILS = "USER_DETAILS";
    static final String AUTHORIZATION_HEADER = "Authorization";

    private final TokenUserResolver tokenUserResolver;

    public Auth(TokenUserResolver tokenUserResolver) {
        this.tokenUserResolver = tokenUserResolver;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String path = request.getRequestURI();
        if (!path.startsWith("/secured/")) {
            // Public paths authenticate optionally: if a token happens to come along it is resolved so the
            // endpoint can tell who is asking, but a missing or invalid one is never rejected.
            resolveOptionalUser(request);
            chain.doFilter(req, res);
            return;
        }

        String authorization = request.getHeader(AUTHORIZATION_HEADER);
        if (authorization == null) {
            log.warn("Auth 401 [{} {}]: missing Authorization header", request.getMethod(), path);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        try {
            AuthTokenDTO userDetails = tokenUserResolver.parse(authorization);
            if (!tokenUserResolver.isValidInCache(userDetails)) {
                log.warn("Auth 401 [{} {}]: token not valid in cache (subject={})",
                        request.getMethod(), path, userDetails != null ? userDetails.getSubject() : null);
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            UserInfoDTO userInfo = tokenUserResolver.findUser(userDetails.getSubject());

            if (userInfo == null) {
                log.warn("Auth 401 [{} {}]: no user found for subject={}",
                        request.getMethod(), path, userDetails.getSubject());
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            request.setAttribute(USER_DETAILS, userInfo);

            chain.doFilter(req, res);
        } catch (RuntimeException ex) {
            log.warn("Auth 401 [{} {}]: {}", request.getMethod(), path, ex.toString());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        }
    }

    /**
     * Best-effort resolution for public paths: sets the user when a valid token is present and stays silent
     * otherwise, so an anonymous request is indistinguishable from one with a stale token.
     */
    private void resolveOptionalUser(HttpServletRequest request) {
        tokenUserResolver.resolve(request.getHeader(AUTHORIZATION_HEADER))
                .ifPresent(userInfo -> request.setAttribute(USER_DETAILS, userInfo));
    }
}
