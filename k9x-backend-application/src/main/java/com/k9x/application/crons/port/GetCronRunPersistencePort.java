package com.k9x.application.crons.port;

import com.k9x.application.crons.use_case.dto.CronRunDTO;

public interface GetCronRunPersistencePort {

    /**
     * @return the run, or {@code null} when there is none with that id.
     */
    CronRunDTO getCronRun(String run);
}
