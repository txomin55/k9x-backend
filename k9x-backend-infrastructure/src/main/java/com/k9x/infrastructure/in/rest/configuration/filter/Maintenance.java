package com.k9x.infrastructure.in.rest.configuration.filter;

import com.k9x.application.maintenance.use_case.GetMaintenanceServiceCase;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import com.k9x.infrastructure.in.rest.configuration.session.TokenUserResolver;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/**
 * While the app is in maintenance, answers 503 {@code {"error": "maintenance", "on": true}} to every request but
 * the support account's, public endpoints included. The support account is recognised from its token, the same
 * way {@code Auth} does it.
 *
 * <p>Runs after {@code Cors} (so the browser can read the 503, and a preflight never gets here) and before
 * {@code Auth} (so an anonymous request to {@code /secured/} gets the 503, not a 401 that would send the frontend to
 * log in). Never blocked: {@link #isExempt}.
 *
 * <p>A request to {@code /secured/} that carries a token this machine does not recognise (expired, or issued before
 * a restart emptied the token cache) is let through to {@code Auth}, which answers 401: that 401 is what makes the
 * frontend refresh its token, and only with a fresh one can the support account be told apart. Answering 503 there
 * left support locked out after every deploy.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class Maintenance implements Filter {

    static final String BODY = "{\"error\":\"maintenance\",\"on\":true}";

    /**
     * Logging in, refreshing the access token and logging out, so the support account can get in while it is on.
     */
    static final Set<String> SESSION_PATHS = Set.of("/login", "/refresh", "/secured/logout");

    private final GetMaintenanceServiceCase getMaintenanceServiceCase;
    private final TokenUserResolver tokenUserResolver;

    public Maintenance(GetMaintenanceServiceCase getMaintenanceServiceCase, TokenUserResolver tokenUserResolver) {
        this.getMaintenanceServiceCase = getMaintenanceServiceCase;
        this.tokenUserResolver = tokenUserResolver;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;

        if (isExempt(request) || !getMaintenanceServiceCase.getMaintenance().on()) {
            chain.doFilter(req, res);
            return;
        }
        String authorization = request.getHeader(Auth.AUTHORIZATION_HEADER);
        Optional<UserInfoDTO> user = tokenUserResolver.resolve(authorization);
        if (user.isEmpty() && authorization != null && !authorization.isBlank()
                && request.getRequestURI().startsWith("/secured/")) {
            chain.doFilter(req, res);
            return;
        }
        String email = user.map(UserInfoDTO::getEmail).orElse(null);
        if (!getMaintenanceServiceCase.blocks(email)) {
            chain.doFilter(req, res);
            return;
        }

        HttpServletResponse response = (HttpServletResponse) res;
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(BODY);
    }

    /**
     * CORS preflights, {@code GET /maintenance} itself, {@link #SESSION_PATHS} and the actuator (Fly's health
     * check is {@code /actuator/health/readiness}).
     */
    static boolean isExempt(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();
        return "OPTIONS".equalsIgnoreCase(method)
                || ("GET".equalsIgnoreCase(method) && "/maintenance".equals(path))
                || SESSION_PATHS.contains(path)
                || "/actuator".equals(path) || path.startsWith("/actuator/");
    }
}
