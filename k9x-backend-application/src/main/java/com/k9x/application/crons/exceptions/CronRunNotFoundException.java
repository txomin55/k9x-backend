package com.k9x.application.crons.exceptions;

import com.k9x.domain.exceptions.NotFoundResourceException;
import com.k9x.domain.exceptions.error.ErrorEnum;

public class CronRunNotFoundException extends NotFoundResourceException {

    public CronRunNotFoundException(String run) {
        super(ErrorEnum.CRON_RUN_NOT_FOUND, new String[]{run});
    }
}
