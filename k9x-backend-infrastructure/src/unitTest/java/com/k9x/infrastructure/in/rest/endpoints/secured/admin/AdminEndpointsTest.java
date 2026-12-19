package com.k9x.infrastructure.in.rest.endpoints.secured.admin;

import com.k9x.application.crons.exceptions.CronAlreadyRunningException;
import com.k9x.application.crons.use_case.RunCronServiceCase;
import com.k9x.application.crons.use_case.command.CronJob;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.crons.use_case.dto.CronRunState;
import com.k9x.application.maintenance.use_case.UpdateMaintenanceServiceCase;
import com.k9x.application.maintenance.use_case.command.UpdateMaintenanceCommand;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The JSON shapes of the operator endpoints: the ETL reads these field names.
 */
class AdminEndpointsTest {

    private static final String SUPPORT = "k9x.support@gmail.com";

    private final UserInfoDTO support = new UserInfoDTO(SUPPORT, SUPPORT, "", true);
    private final RunCronServiceCase runCronServiceCase = mock(RunCronServiceCase.class);
    private final UpdateMaintenanceServiceCase updateMaintenanceServiceCase = mock(UpdateMaintenanceServiceCase.class);
    private final RunCron runCron = new RunCron(runCronServiceCase, support);
    private final UpdateMaintenance updateMaintenance = new UpdateMaintenance(updateMaintenanceServiceCase, support);

    @Test
    void starting_a_cron_is_a_202_with_its_run() {
        when(runCronServiceCase.start(CronJob.SNAPSHOTS, SUPPORT))
                .thenReturn(CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 5L));

        ResponseEntity<Map<String, Object>> response = runCron.runCron("snapshots");

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).containsExactly(
                Map.entry("cron", "snapshots"), Map.entry("run", "run-1"), Map.entry("state", "running"));
    }

    @Test
    void a_cron_already_running_is_a_409_with_that_run() {
        when(runCronServiceCase.start(CronJob.DOG_RANK_HISTORY, SUPPORT))
                .thenThrow(new CronAlreadyRunningException("dog-rank-history", "run-0"));

        ResponseEntity<Map<String, Object>> response = runCron.runCron("dog-rank-history");

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody()).isEqualTo(Map.of("error", "already running", "run", "run-0"));
    }

    @Test
    void an_unknown_cron_is_a_400_listing_the_valid_ones() {
        ResponseEntity<Map<String, Object>> response = runCron.runCron("whatever");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).containsEntry("valid", List.of("snapshots", "dog-rank-history"));
        verifyNoInteractions(runCronServiceCase);
    }

    @Test
    void a_running_run_carries_its_nulls() {
        when(runCronServiceCase.getRun("run-1", SUPPORT)).thenReturn(CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 5L));

        Map<String, Object> body = runCron.getCronRun("run-1").getBody();

        assertThat(body).containsExactly(
                Map.entry("cron", "snapshots"), Map.entry("run", "run-1"), Map.entry("state", "running"),
                entry("written", null), entry("error", null), Map.entry("started", 5L), entry("ended", null));
    }

    @Test
    void a_finished_run_carries_its_result() {
        when(runCronServiceCase.getRun("run-1", SUPPORT)).thenReturn(
                new CronRunDTO(CronJob.DOG_RANK_HISTORY, "run-1", CronRunState.FAILED, null, "boom", 5L, 9L));

        Map<String, Object> body = runCron.getCronRun("run-1").getBody();

        assertThat(body).containsEntry("cron", "dog-rank-history").containsEntry("state", "failed")
                .containsEntry("error", "boom").containsEntry("ended", 9L);
    }

    @Test
    void maintenance_answers_on_and_since() {
        when(updateMaintenanceServiceCase.updateMaintenance(new UpdateMaintenanceCommand(false), SUPPORT))
                .thenReturn(new MaintenanceDTO(false, null));

        ResponseEntity<Map<String, Object>> response = updateMaintenance.updateMaintenance(Map.of("on", false));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).containsExactly(Map.entry("on", false), entry("since", null));
    }

    @Test
    void a_maintenance_body_without_a_boolean_on_is_a_400() {
        Map<String, Object> notBoolean = new HashMap<>();
        notBoolean.put("on", "yes");

        assertThat(updateMaintenance.updateMaintenance(Map.of()).getStatusCode().value()).isEqualTo(400);
        assertThat(updateMaintenance.updateMaintenance(notBoolean).getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(updateMaintenanceServiceCase);
    }

    private static Map.Entry<String, Object> entry(String key, Object value) {
        return new java.util.AbstractMap.SimpleEntry<>(key, value);
    }
}
