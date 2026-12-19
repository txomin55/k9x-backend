package com.k9x.application.crons.use_case;

import com.k9x.application.crons.exceptions.CronAlreadyRunningException;
import com.k9x.application.crons.exceptions.CronRunNotFoundException;
import com.k9x.application.crons.port.CreateCronRunPersistencePort;
import com.k9x.application.crons.port.GetCronRunPersistencePort;
import com.k9x.application.crons.port.UpdateCronRunPersistencePort;
import com.k9x.application.crons.port.payload.UpdateCronRunPersistencePayload;
import com.k9x.application.crons.use_case.command.CronJob;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.crons.use_case.dto.CronRunState;
import com.k9x.application.dogs.rank.use_case.GenerateDogRankHistoryServiceCase;
import com.k9x.application.events.snapshot.use_case.GenerateEventSnapshotsServiceCase;
import com.k9x.domain.exceptions.ForbiddenResourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RunCronServiceCaseTest {

    private static final String SUPPORT = "k9x.support@gmail.com";

    @Mock
    GenerateEventSnapshotsServiceCase generateEventSnapshotsServiceCase;
    @Mock
    GenerateDogRankHistoryServiceCase generateDogRankHistoryServiceCase;
    @Mock
    CreateCronRunPersistencePort createCronRunPersistencePort;
    @Mock
    UpdateCronRunPersistencePort updateCronRunPersistencePort;
    @Mock
    GetCronRunPersistencePort getCronRunPersistencePort;

    /** Holds the background work until the test runs it, so a test sees the run before and after the job. */
    private final List<Runnable> queued = new ArrayList<>();
    private final Executor executor = queued::add;

    private RunCronServiceCase serviceCase;

    @BeforeEach
    void setUp() {
        serviceCase = new RunCronServiceCase(generateEventSnapshotsServiceCase, generateDogRankHistoryServiceCase,
                createCronRunPersistencePort, updateCronRunPersistencePort, getCronRunPersistencePort, executor);
    }

    @Test
    void start_answers_a_running_run_before_the_job_has_done_anything() {
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.empty());

        CronRunDTO run = serviceCase.start(CronJob.SNAPSHOTS, SUPPORT);

        assertThat(run.cron()).isEqualTo(CronJob.SNAPSHOTS);
        assertThat(run.state()).isEqualTo(CronRunState.RUNNING);
        assertThat(run.run()).isNotBlank();
        assertThat(run.started()).isPositive();
        assertThat(run.ended()).isNull();
        assertThat(queued).hasSize(1);
        verify(createCronRunPersistencePort).createCronRunUnlessRunning(run);
        verifyNoInteractions(generateEventSnapshotsServiceCase, updateCronRunPersistencePort);
    }

    @Test
    void the_snapshots_run_ends_done_with_the_rows_written() {
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.empty());
        when(generateEventSnapshotsServiceCase.generateSnapshots()).thenReturn(16);

        CronRunDTO run = serviceCase.start(CronJob.SNAPSHOTS, SUPPORT);
        queued.getFirst().run();

        UpdateCronRunPersistencePayload payload = captureUpdate(run.run());
        assertThat(payload.state()).isEqualTo(CronRunState.DONE);
        assertThat(payload.written()).isEqualTo(16);
        assertThat(payload.error()).isNull();
        assertThat(payload.ended()).isGreaterThanOrEqualTo(run.started());
        verify(generateDogRankHistoryServiceCase, never()).generateDogRankHistory();
    }

    @Test
    void the_dog_rank_history_run_ends_done_with_the_rows_written() {
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.empty());
        when(generateDogRankHistoryServiceCase.generateDogRankHistory()).thenReturn(42);

        CronRunDTO run = serviceCase.start(CronJob.DOG_RANK_HISTORY, SUPPORT);
        queued.getFirst().run();

        assertThat(captureUpdate(run.run()).written()).isEqualTo(42);
        verify(generateEventSnapshotsServiceCase, never()).generateSnapshots();
    }

    @Test
    void a_job_that_throws_ends_failed_with_the_reason() {
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.empty());
        when(generateEventSnapshotsServiceCase.generateSnapshots()).thenThrow(new IllegalStateException("db down"));

        CronRunDTO run = serviceCase.start(CronJob.SNAPSHOTS, SUPPORT);
        queued.getFirst().run();

        UpdateCronRunPersistencePayload payload = captureUpdate(run.run());
        assertThat(payload.state()).isEqualTo(CronRunState.FAILED);
        assertThat(payload.written()).isNull();
        assertThat(payload.error()).isEqualTo("IllegalStateException: db down");
    }

    @Test
    void a_run_the_executor_refuses_ends_failed_instead_of_blocking_the_cron() {
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.empty());
        RunCronServiceCase refusing = new RunCronServiceCase(generateEventSnapshotsServiceCase,
                generateDogRankHistoryServiceCase, createCronRunPersistencePort, updateCronRunPersistencePort,
                getCronRunPersistencePort, task -> {
                    throw new RejectedExecutionException("shutting down");
                });

        assertThatThrownBy(() -> refusing.start(CronJob.SNAPSHOTS, SUPPORT))
                .isInstanceOf(RejectedExecutionException.class);

        ArgumentCaptor<UpdateCronRunPersistencePayload> payload = ArgumentCaptor.forClass(UpdateCronRunPersistencePayload.class);
        verify(updateCronRunPersistencePort).updateCronRun(any(), payload.capture());
        assertThat(payload.getValue().state()).isEqualTo(CronRunState.FAILED);
    }

    @Test
    void the_same_cron_still_running_is_refused_with_its_run() {
        CronRunDTO running = CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 1L);
        when(createCronRunPersistencePort.createCronRunUnlessRunning(any())).thenReturn(Optional.of(running));

        assertThatThrownBy(() -> serviceCase.start(CronJob.SNAPSHOTS, SUPPORT))
                .isInstanceOf(CronAlreadyRunningException.class)
                .extracting(e -> ((CronAlreadyRunningException) e).getRun())
                .isEqualTo("run-1");
        assertThat(queued).isEmpty();
        verifyNoInteractions(generateEventSnapshotsServiceCase, updateCronRunPersistencePort);
    }

    @Test
    void anybody_else_is_forbidden_to_start_without_running_anything() {
        assertThatThrownBy(() -> serviceCase.start(CronJob.SNAPSHOTS, "someone@example.com"))
                .isInstanceOf(ForbiddenResourceException.class);
        assertThat(queued).isEmpty();
        verifyNoInteractions(generateEventSnapshotsServiceCase, generateDogRankHistoryServiceCase,
                createCronRunPersistencePort, updateCronRunPersistencePort);
    }

    @Test
    void the_support_account_gets_a_run() {
        CronRunDTO done = new CronRunDTO(CronJob.SNAPSHOTS, "run-1", CronRunState.DONE, 3, null, 1L, 2L);
        when(getCronRunPersistencePort.getCronRun("run-1")).thenReturn(done);

        assertThat(serviceCase.getRun("run-1", SUPPORT)).isEqualTo(done);
    }

    @Test
    void an_unknown_run_is_not_found() {
        when(getCronRunPersistencePort.getCronRun("nope")).thenReturn(null);

        assertThatThrownBy(() -> serviceCase.getRun("nope", SUPPORT)).isInstanceOf(CronRunNotFoundException.class);
    }

    @Test
    void anybody_else_is_forbidden_to_read_a_run() {
        assertThatThrownBy(() -> serviceCase.getRun("run-1", "someone@example.com"))
                .isInstanceOf(ForbiddenResourceException.class);
        verifyNoInteractions(getCronRunPersistencePort);
    }

    @Test
    void the_query_names_map_to_their_job_and_nothing_else() {
        assertThat(CronJob.fromParam("snapshots")).contains(CronJob.SNAPSHOTS);
        assertThat(CronJob.fromParam("dog-rank-history")).contains(CronJob.DOG_RANK_HISTORY);
        assertThat(CronJob.fromParam("whatever")).isEmpty();
    }

    private UpdateCronRunPersistencePayload captureUpdate(String run) {
        ArgumentCaptor<UpdateCronRunPersistencePayload> payload = ArgumentCaptor.forClass(UpdateCronRunPersistencePayload.class);
        verify(updateCronRunPersistencePort).updateCronRun(eq(run), payload.capture());
        return payload.getValue();
    }
}
