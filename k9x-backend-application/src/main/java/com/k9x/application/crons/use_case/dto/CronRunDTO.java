package com.k9x.application.crons.use_case.dto;

import com.k9x.application.crons.use_case.command.CronJob;

/**
 * One run of a cron started by hand.
 *
 * @param run     its id
 * @param written rows the job wrote, once it is {@code DONE}
 * @param error   why it failed, once it is {@code FAILED}
 * @param started epoch ms
 * @param ended   epoch ms, {@code null} while it runs
 */
public record CronRunDTO(CronJob cron, String run, CronRunState state, Integer written, String error,
                         long started, Long ended) {

    public static CronRunDTO running(CronJob cron, String run, long started) {
        return new CronRunDTO(cron, run, CronRunState.RUNNING, null, null, started, null);
    }
}
