package com.k9x.application.crons.port.payload;

import com.k9x.application.crons.use_case.dto.CronRunState;
import com.k9x.application.utils.date.DateUtils;

/**
 * How a run ended.
 */
public record UpdateCronRunPersistencePayload(CronRunState state, Integer written, String error, long ended) {

    public static UpdateCronRunPersistencePayload done(int written) {
        return new UpdateCronRunPersistencePayload(CronRunState.DONE, written, null, DateUtils.nowUtcMillis());
    }

    public static UpdateCronRunPersistencePayload failed(Throwable cause) {
        String error = cause.getMessage() != null ? cause.getClass().getSimpleName() + ": " + cause.getMessage()
                : cause.getClass().getSimpleName();
        return new UpdateCronRunPersistencePayload(CronRunState.FAILED, null, error, DateUtils.nowUtcMillis());
    }
}
