package com.k9x.application.crons.use_case;

import com.k9x.application.crons.exceptions.CronAlreadyRunningException;
import com.k9x.application.crons.exceptions.CronRunNotFoundException;
import com.k9x.application.crons.port.CreateCronRunPersistencePort;
import com.k9x.application.crons.port.GetCronRunPersistencePort;
import com.k9x.application.crons.port.UpdateCronRunPersistencePort;
import com.k9x.application.crons.port.payload.UpdateCronRunPersistencePayload;
import com.k9x.application.crons.use_case.command.CronJob;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.dogs.rank.use_case.GenerateDogRankHistoryServiceCase;
import com.k9x.application.events.snapshot.use_case.GenerateEventSnapshotsServiceCase;
import com.k9x.application.utils.auth.AuthAssertions;
import com.k9x.application.utils.date.DateUtils;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Runs a scheduled job on demand, outside its schedule: the classification snapshots (daily, 01:00 UTC) or the
 * dog index history (02:00 UTC on the 1st and 16th). Only the support account may trigger it or ask how it went:
 * both read a lot at once, so it is an operation, not a feature.
 *
 * <p>The job runs in the background ({@code executor}) and {@link #start} returns at once with the run, whose state
 * {@link #getRun} reports until it is done or failed: a synchronous call is cut by the platform's proxy on a long
 * job. Only one run of each cron at a time; another one of the same cron is refused with the running one's id.
 *
 * <p>Both jobs are safe to repeat: the snapshots only cover events that do not have one yet, and the history only
 * appends what is newer than each dog's latest record. The {@code @Scheduled} runs do not go through here.
 */
public class RunCronServiceCase {

    private static final Logger log = System.getLogger(RunCronServiceCase.class.getName());

    private final GenerateEventSnapshotsServiceCase generateEventSnapshotsServiceCase;
    private final GenerateDogRankHistoryServiceCase generateDogRankHistoryServiceCase;
    private final CreateCronRunPersistencePort createCronRunPersistencePort;
    private final UpdateCronRunPersistencePort updateCronRunPersistencePort;
    private final GetCronRunPersistencePort getCronRunPersistencePort;
    private final Executor executor;

    public RunCronServiceCase(GenerateEventSnapshotsServiceCase generateEventSnapshotsServiceCase,
                              GenerateDogRankHistoryServiceCase generateDogRankHistoryServiceCase,
                              CreateCronRunPersistencePort createCronRunPersistencePort,
                              UpdateCronRunPersistencePort updateCronRunPersistencePort,
                              GetCronRunPersistencePort getCronRunPersistencePort,
                              Executor executor) {
        this.generateEventSnapshotsServiceCase = generateEventSnapshotsServiceCase;
        this.generateDogRankHistoryServiceCase = generateDogRankHistoryServiceCase;
        this.createCronRunPersistencePort = createCronRunPersistencePort;
        this.updateCronRunPersistencePort = updateCronRunPersistencePort;
        this.getCronRunPersistencePort = getCronRunPersistencePort;
        this.executor = executor;
    }

    /**
     * Starts {@code job} in the background.
     *
     * @return the new run, {@code RUNNING}
     * @throws CronAlreadyRunningException when a run of the same job has not ended yet
     */
    public CronRunDTO start(CronJob job, String email) {
        AuthAssertions.assertSupport(email);
        CronRunDTO run = CronRunDTO.running(job, UUID.randomUUID().toString(), DateUtils.nowUtcMillis());
        createCronRunPersistencePort.createCronRunUnlessRunning(run).ifPresent(running -> {
            throw new CronAlreadyRunningException(job.param(), running.run());
        });
        try {
            executor.execute(() -> execute(job, run.run()));
        } catch (RuntimeException e) {
            // Never leave a run RUNNING that nobody executes: it would refuse every later start.
            updateCronRunPersistencePort.updateCronRun(run.run(), UpdateCronRunPersistencePayload.failed(e));
            throw e;
        }
        return run;
    }

    public CronRunDTO getRun(String run, String email) {
        AuthAssertions.assertSupport(email);
        CronRunDTO found = getCronRunPersistencePort.getCronRun(run);
        if (found == null) {
            throw new CronRunNotFoundException(run);
        }
        return found;
    }

    private void execute(CronJob job, String run) {
        try {
            int written = switch (job) {
                case SNAPSHOTS -> generateEventSnapshotsServiceCase.generateSnapshots();
                case DOG_RANK_HISTORY -> generateDogRankHistoryServiceCase.generateDogRankHistory();
            };
            updateCronRunPersistencePort.updateCronRun(run, UpdateCronRunPersistencePayload.done(written));
            log.log(Level.INFO, "Cron {0} run {1} done: {2} rows written", job.param(), run, written);
        } catch (Throwable t) {
            // Throwable, not Exception: an Error must also end the run, or it stays RUNNING and blocks the cron.
            log.log(Level.ERROR, "Cron " + job.param() + " run " + run + " failed", t);
            updateCronRunPersistencePort.updateCronRun(run, UpdateCronRunPersistencePayload.failed(t));
            if (t instanceof Error error) {
                throw error;
            }
        }
    }
}
