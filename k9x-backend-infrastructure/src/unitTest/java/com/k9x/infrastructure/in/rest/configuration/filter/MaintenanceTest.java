package com.k9x.infrastructure.in.rest.configuration.filter;

import com.k9x.application.maintenance.use_case.GetMaintenanceServiceCase;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import com.k9x.infrastructure.in.rest.configuration.session.TokenUserResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MaintenanceTest {

    private static final String SUPPORT_TOKEN = "Bearer support";
    private static final String USER_TOKEN = "Bearer user";

    private Long since;
    private final TokenUserResolver tokenUserResolver = mock(TokenUserResolver.class);
    private Maintenance filter;

    @BeforeEach
    void setUp() {
        filter = new Maintenance(new GetMaintenanceServiceCase(() -> since), tokenUserResolver);
        when(tokenUserResolver.resolve(any())).thenReturn(Optional.empty());
        when(tokenUserResolver.resolve(SUPPORT_TOKEN))
                .thenReturn(Optional.of(new UserInfoDTO("k9x.support@gmail.com", "k9x.support@gmail.com", "", true)));
        when(tokenUserResolver.resolve(USER_TOKEN))
                .thenReturn(Optional.of(new UserInfoDTO("user@example.com", "user@example.com", "", true)));
    }

    @Test
    void while_off_everything_passes_without_resolving_any_token() throws Exception {
        since = null;

        assertThat(passes("GET", "/dogs", USER_TOKEN)).isTrue();
        assertThat(passes("POST", "/secured/events", null)).isTrue();
        verifyNoInteractions(tokenUserResolver);
    }

    @Test
    void while_on_an_anonymous_request_gets_the_maintenance_503() throws Exception {
        since = 1L;
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request("GET", "/dogs", null), response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"maintenance\",\"on\":true}");
    }

    @Test
    void while_on_any_other_account_gets_the_503_on_public_and_secured_paths() throws Exception {
        since = 1L;

        assertThat(passes("GET", "/dogs", USER_TOKEN)).isFalse();
        assertThat(passes("GET", "/secured/user", USER_TOKEN)).isFalse();
        assertThat(passes("PUT", "/secured/admin/maintenance", USER_TOKEN)).isFalse();
        assertThat(passes("GET", "/secured/events", null)).isFalse();
        assertThat(passes("GET", "/dogs", "Bearer stale")).isFalse();
    }

    @Test
    void while_on_an_unrecognised_token_on_a_secured_path_goes_on_to_auth_for_its_401() throws Exception {
        // After a deploy the token cache is empty: support's token is unknown until the frontend refreshes it,
        // and only Auth's 401 makes it refresh.
        since = 1L;

        assertThat(passes("GET", "/secured/user", "Bearer stale")).isTrue();
        assertThat(passes("GET", "/secured/events", "Bearer stale")).isTrue();
    }

    @Test
    void while_on_the_support_account_passes_everywhere() throws Exception {
        since = 1L;

        assertThat(passes("GET", "/dogs", SUPPORT_TOKEN)).isTrue();
        assertThat(passes("GET", "/secured/user", SUPPORT_TOKEN)).isTrue();
        assertThat(passes("PUT", "/secured/admin/maintenance", SUPPORT_TOKEN)).isTrue();
        assertThat(passes("POST", "/secured/admin/crons", SUPPORT_TOKEN)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "OPTIONS, /secured/events",
            "OPTIONS, /dogs",
            "GET, /maintenance",
            "POST, /login",
            "POST, /refresh",
            "POST, /secured/logout",
            "GET, /actuator",
            "GET, /actuator/health",
            "GET, /actuator/health/readiness",
    })
    void while_on_the_exempt_requests_pass_for_anybody(String method, String path) throws Exception {
        since = 1L;

        assertThat(passes(method, path, null)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "PUT, /maintenance",
            "GET, /maintenance/x",
            "GET, /actuatorx",
            "GET, /loginx",
            "GET, /secured/logout/x",
    })
    void lookalikes_of_the_exempt_paths_are_not_exempt(String method, String path) throws Exception {
        since = 1L;

        assertThat(passes(method, path, null)).isFalse();
    }

    private boolean passes(String method, String path, String authorization) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request(method, path, authorization), response, chain);
        if (chain.getRequest() == null) {
            assertThat(response.getStatus()).isEqualTo(503);
            return false;
        }
        return true;
    }

    private MockHttpServletRequest request(String method, String path, String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        return request;
    }
}
