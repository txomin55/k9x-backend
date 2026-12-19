package com.k9x.application.crons.port;

import com.k9x.application.crons.use_case.dto.CronRunDTO;

import java.util.Optional;

public interface CreateCronRunPersistencePort {

    /**
     * Stores {@code run} unless a run of the same cron is still {@code RUNNING}, atomically.
     *
     * @return the run that is still going, in which case {@code run} was not stored; empty when it was.
     */
    Optional<CronRunDTO> createCronRunUnlessRunning(CronRunDTO run);
}
