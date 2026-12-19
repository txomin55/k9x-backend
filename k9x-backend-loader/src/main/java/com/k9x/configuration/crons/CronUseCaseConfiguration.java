package com.k9x.configuration.crons;

import com.k9x.application.crons.port.CreateCronRunPersistencePort;
import com.k9x.application.crons.port.GetCronRunPersistencePort;
import com.k9x.application.crons.port.UpdateCronRunPersistencePort;
import com.k9x.application.crons.use_case.RunCronServiceCase;
import com.k9x.application.dogs.rank.use_case.GenerateDogRankHistoryServiceCase;
import com.k9x.application.events.snapshot.use_case.GenerateEventSnapshotsServiceCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.Executors;

@Configuration
public class CronUseCaseConfiguration {

    /**
     * The runs started by hand go on a virtual thread each, like the rest of the application
     * ({@code spring.threads.virtual.enabled}). The executor is not a bean of its own on purpose: an
     * {@code Executor} bean would replace Spring Boot's {@code applicationTaskExecutor}.
     */
    @Bean
    public RunCronServiceCase runCronServiceCase(GenerateEventSnapshotsServiceCase generateEventSnapshotsServiceCase,
                                                 GenerateDogRankHistoryServiceCase generateDogRankHistoryServiceCase,
                                                 CreateCronRunPersistencePort createCronRunPersistencePort,
                                                 UpdateCronRunPersistencePort updateCronRunPersistencePort,
                                                 GetCronRunPersistencePort getCronRunPersistencePort) {
        return new RunCronServiceCase(generateEventSnapshotsServiceCase, generateDogRankHistoryServiceCase,
                createCronRunPersistencePort, updateCronRunPersistencePort, getCronRunPersistencePort,
                Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("cron-run-", 0).factory()));
    }
}
