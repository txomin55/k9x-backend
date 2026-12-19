package com.k9x.application.crons.port;

import com.k9x.application.crons.port.payload.UpdateCronRunPersistencePayload;

public interface UpdateCronRunPersistencePort {
    void updateCronRun(String run, UpdateCronRunPersistencePayload payload);
}
