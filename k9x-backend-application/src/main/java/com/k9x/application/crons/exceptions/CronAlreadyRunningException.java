package com.k9x.application.crons.exceptions;

import com.k9x.domain.exceptions.DomainException;
import com.k9x.domain.exceptions.error.ErrorEnum;

/**
 * A cron was asked to start while a run of the same cron is still going. Carries that run's id, so the caller
 * can follow it instead.
 */
public class CronAlreadyRunningException extends DomainException {

    private final String run;

    public CronAlreadyRunningException(String cron, String run) {
        super(ErrorEnum.CRON_ALREADY_RUNNING, new String[]{cron, run});
        this.run = run;
    }

    public String getRun() {
        return run;
    }
}
