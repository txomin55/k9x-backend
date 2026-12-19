package com.k9x.infrastructure.out.memory.crons;

import com.k9x.application.crons.port.CreateCronRunPersistencePort;
import com.k9x.application.crons.port.GetCronRunPersistencePort;
import com.k9x.application.crons.port.UpdateCronRunPersistencePort;
import com.k9x.application.crons.port.payload.UpdateCronRunPersistencePayload;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.crons.use_case.dto.CronRunState;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The runs of the crons started by hand, kept in this process's memory: one adapter for the three ports, because
 * they share the store and "start unless one is running" has to be atomic.
 *
 * <p><b>Assumption: exactly one machine serves requests.</b> Production runs on Fly with one machine
 * ({@code --ha=false}, see CLAUDE.md "Deploys") and staging on a single Render instance, so the machine that
 * starts a run is the one asked about it, and it is the one that executes it. With a second machine, a
 * {@code GET /secured/admin/crons/{run}} landing on the other one would answer 404 and the same cron could run on
 * both at once: the runs would then have to move to the database. A restart forgets every run (the job it was
 * executing dies with the process anyway).
 *
 * <p>Only the latest {@value #KEPT} runs are kept, so the map cannot grow for ever.
 */
public class CronRunsInMemoryAdapter implements CreateCronRunPersistencePort, UpdateCronRunPersistencePort,
        GetCronRunPersistencePort {

    static final int KEPT = 50;

    private final Map<String, CronRunDTO> runs = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CronRunDTO> eldest) {
            return size() > KEPT && eldest.getValue().state() != CronRunState.RUNNING;
        }
    };

    @Override
    public synchronized Optional<CronRunDTO> createCronRunUnlessRunning(CronRunDTO run) {
        Optional<CronRunDTO> running = runs.values().stream()
                .filter(existing -> existing.cron() == run.cron() && existing.state() == CronRunState.RUNNING)
                .findFirst();
        if (running.isEmpty()) {
            runs.put(run.run(), run);
        }
        return running;
    }

    @Override
    public synchronized void updateCronRun(String run, UpdateCronRunPersistencePayload payload) {
        runs.computeIfPresent(run, (id, existing) -> new CronRunDTO(existing.cron(), id, payload.state(),
                payload.written(), payload.error(), existing.started(), payload.ended()));
    }

    @Override
    public synchronized CronRunDTO getCronRun(String run) {
        return runs.get(run);
    }
}
