package com.k9x.infrastructure.out.memory.crons;

import com.k9x.application.crons.port.payload.UpdateCronRunPersistencePayload;
import com.k9x.application.crons.use_case.command.CronJob;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.crons.use_case.dto.CronRunState;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CronRunsInMemoryAdapterTest {

    private final CronRunsInMemoryAdapter adapter = new CronRunsInMemoryAdapter();

    @Test
    void stores_a_run_and_finishes_it() {
        CronRunDTO run = CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 10L);

        assertThat(adapter.createCronRunUnlessRunning(run)).isEmpty();
        assertThat(adapter.getCronRun("run-1")).isEqualTo(run);

        adapter.updateCronRun("run-1", new UpdateCronRunPersistencePayload(CronRunState.DONE, 4, null, 20L));

        assertThat(adapter.getCronRun("run-1"))
                .isEqualTo(new CronRunDTO(CronJob.SNAPSHOTS, "run-1", CronRunState.DONE, 4, null, 10L, 20L));
    }

    @Test
    void refuses_a_second_run_of_the_same_cron_while_the_first_is_running() {
        CronRunDTO first = CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 10L);
        adapter.createCronRunUnlessRunning(first);

        assertThat(adapter.createCronRunUnlessRunning(CronRunDTO.running(CronJob.SNAPSHOTS, "run-2", 11L)))
                .contains(first);
        assertThat(adapter.getCronRun("run-2")).isNull();
    }

    @Test
    void another_cron_or_a_finished_one_does_not_block() {
        adapter.createCronRunUnlessRunning(CronRunDTO.running(CronJob.SNAPSHOTS, "run-1", 10L));

        assertThat(adapter.createCronRunUnlessRunning(CronRunDTO.running(CronJob.DOG_RANK_HISTORY, "run-2", 11L)))
                .isEmpty();

        adapter.updateCronRun("run-1", new UpdateCronRunPersistencePayload(CronRunState.FAILED, null, "boom", 12L));
        assertThat(adapter.createCronRunUnlessRunning(CronRunDTO.running(CronJob.SNAPSHOTS, "run-3", 13L)))
                .isEmpty();
    }

    @Test
    void an_unknown_run_is_null_and_updating_it_creates_nothing() {
        adapter.updateCronRun("nope", new UpdateCronRunPersistencePayload(CronRunState.DONE, 1, null, 1L));

        assertThat(adapter.getCronRun("nope")).isNull();
    }

    @Test
    void keeps_only_the_latest_finished_runs() {
        for (int i = 0; i < CronRunsInMemoryAdapter.KEPT + 5; i++) {
            adapter.createCronRunUnlessRunning(CronRunDTO.running(CronJob.SNAPSHOTS, "run-" + i, i));
            adapter.updateCronRun("run-" + i, new UpdateCronRunPersistencePayload(CronRunState.DONE, 0, null, i));
        }

        assertThat(adapter.getCronRun("run-0")).isNull();
        assertThat(adapter.getCronRun("run-" + (CronRunsInMemoryAdapter.KEPT + 4))).isNotNull();
    }
}
