package com.k9x.infrastructure.out.cache;

import com.k9x.application.competitions.port.SaveCompetitionPersistencePort;
import com.k9x.application.events.obdx.use_case.port.ClassificationCacheManagerPort;
import com.k9x.application.events.use_case.port.EventClassificationCacheManagerPort;
import com.k9x.domain.competitions.aggregates.CompetitionAggregate;
import com.k9x.domain.competitions.commands.CompetitionChange;
import com.k9x.domain.competitions.commands.CompetitorNotCompetingUpdated;
import com.k9x.domain.competitions.commands.DogEnrolled;
import com.k9x.domain.competitions.commands.EventDeleted;
import com.k9x.domain.competitions.commands.ObdxEventInfoUpdated;
import com.k9x.domain.competitions.commands.RedCardRegistered;
import com.k9x.domain.competitions.commands.ScoreUpdated;
import com.k9x.domain.competitions.commands.YellowCardRegistered;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class ClassificationEvictingSaveCompetitionAdapter implements SaveCompetitionPersistencePort {

    private final SaveCompetitionPersistencePort delegate;
    private final ClassificationCacheManagerPort classificationCacheManagerPort;
    private final EventClassificationCacheManagerPort eventClassificationCacheManagerPort;

    public ClassificationEvictingSaveCompetitionAdapter(SaveCompetitionPersistencePort delegate,
                                                        ClassificationCacheManagerPort classificationCacheManagerPort,
                                                        EventClassificationCacheManagerPort eventClassificationCacheManagerPort) {
        this.delegate = delegate;
        this.classificationCacheManagerPort = classificationCacheManagerPort;
        this.eventClassificationCacheManagerPort = eventClassificationCacheManagerPort;
    }

    @Override
    public void save(CompetitionAggregate competition) {
        Set<String> eventIds = competition.pendingChanges().stream()
                .map(ClassificationEvictingSaveCompetitionAdapter::eventIdOf)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        delegate.save(competition);
        if (eventIds.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(eventIds);
                }
            });
            return;
        }
        evict(eventIds);
    }

    private void evict(Set<String> eventIds) {
        for (String eventId : eventIds) {
            classificationCacheManagerPort.evict(eventId);
            eventClassificationCacheManagerPort.evict(eventId);
        }
    }

    private static String eventIdOf(CompetitionChange change) {
        return switch (change) {
            case ScoreUpdated c -> c.eventId();
            case YellowCardRegistered c -> c.eventId();
            case RedCardRegistered c -> c.eventId();
            case CompetitorNotCompetingUpdated c -> c.eventId();
            case ObdxEventInfoUpdated c -> c.eventId();
            case DogEnrolled c -> c.eventId();
            case EventDeleted c -> c.id();
            default -> null;
        };
    }
}
