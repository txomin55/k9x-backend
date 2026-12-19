package com.k9x.application.maintenance.use_case;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import com.k9x.application.maintenance.use_case.command.UpdateMaintenanceCommand;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import com.k9x.domain.exceptions.ForbiddenResourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpdateMaintenanceServiceCaseTest {

    private static final String SUPPORT = "k9x.support@gmail.com";

    @Mock
    GetMaintenancePersistencePort getMaintenancePersistencePort;
    @Mock
    UpdateMaintenancePersistencePort updateMaintenancePersistencePort;

    private UpdateMaintenanceServiceCase serviceCase;

    @BeforeEach
    void setUp() {
        serviceCase = new UpdateMaintenanceServiceCase(getMaintenancePersistencePort, updateMaintenancePersistencePort);
    }

    @Test
    void anybody_but_support_is_forbidden_and_nothing_changes() {
        assertThatThrownBy(() -> serviceCase.updateMaintenance(new UpdateMaintenanceCommand(true), "someone@example.com"))
                .isInstanceOf(ForbiddenResourceException.class);
        assertThatThrownBy(() -> serviceCase.updateMaintenance(new UpdateMaintenanceCommand(false), null))
                .isInstanceOf(ForbiddenResourceException.class);
        verifyNoInteractions(getMaintenancePersistencePort, updateMaintenancePersistencePort);
    }

    @Test
    void turning_it_on_stamps_since() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(null);

        MaintenanceDTO result = serviceCase.updateMaintenance(new UpdateMaintenanceCommand(true), SUPPORT);

        assertThat(result.on()).isTrue();
        assertThat(result.since()).isPositive();
        verify(updateMaintenancePersistencePort).updateMaintenance(new UpdateMaintenancePersistencePayload(result.since()));
    }

    @Test
    void turning_it_on_again_keeps_the_original_since() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(123L);

        MaintenanceDTO result = serviceCase.updateMaintenance(new UpdateMaintenanceCommand(true), SUPPORT);

        assertThat(result).isEqualTo(new MaintenanceDTO(true, 123L));
        verify(updateMaintenancePersistencePort).updateMaintenance(new UpdateMaintenancePersistencePayload(123L));
    }

    @Test
    void turning_it_off_clears_since_whatever_it_was() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(123L, (Long) null);

        assertThat(serviceCase.updateMaintenance(new UpdateMaintenanceCommand(false), SUPPORT))
                .isEqualTo(new MaintenanceDTO(false, null));
        assertThat(serviceCase.updateMaintenance(new UpdateMaintenanceCommand(false), SUPPORT))
                .isEqualTo(new MaintenanceDTO(false, null));

        ArgumentCaptor<UpdateMaintenancePersistencePayload> payload =
                ArgumentCaptor.forClass(UpdateMaintenancePersistencePayload.class);
        verify(updateMaintenancePersistencePort, times(2)).updateMaintenance(payload.capture());
        assertThat(payload.getAllValues()).allMatch(p -> p.since() == null);
    }

    @Test
    void the_support_account_is_recognised_whatever_the_case() {
        when(getMaintenancePersistencePort.getMaintenanceSince()).thenReturn(null);

        serviceCase.updateMaintenance(new UpdateMaintenanceCommand(true), "K9X.SUPPORT@gmail.com");

        verify(updateMaintenancePersistencePort).updateMaintenance(any());
    }
}
