package com.k9x.application.maintenance.use_case;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetMaintenanceServiceCaseTest {

    private static final String SUPPORT = "k9x.support@gmail.com";

    @Mock
    GetMaintenancePersistencePort getMaintenancePersistencePort;

    private GetMaintenanceServiceCase serviceCase;

    @BeforeEach
    void setUp() {
        serviceCase = new GetMaintenanceServiceCase(getMaintenancePersistencePort);
    }

    @Test
    void on_since_when_it_was_turned_on() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(1_700_000_000_000L);

        assertThat(serviceCase.getMaintenance()).isEqualTo(new MaintenanceDTO(true, 1_700_000_000_000L));
    }

    @Test
    void off_without_since() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(null);

        assertThat(serviceCase.getMaintenance()).isEqualTo(new MaintenanceDTO(false, null));
    }

    @Test
    void while_on_it_blocks_anonymous_requests_and_every_account_but_support() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(1L);

        assertThat(serviceCase.blocks(null)).isTrue();
        assertThat(serviceCase.blocks("someone@example.com")).isTrue();
        assertThat(serviceCase.blocks(SUPPORT)).isFalse();
        assertThat(serviceCase.blocks("K9X.Support@gmail.com")).isFalse();
    }

    @Test
    void while_off_it_blocks_nobody() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(null);

        assertThat(serviceCase.blocks(null)).isFalse();
        assertThat(serviceCase.blocks("someone@example.com")).isFalse();
    }
}
