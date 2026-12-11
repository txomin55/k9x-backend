package com.k9x.infrastructure.out.cache;

import com.k9x.application.competitions.port.SaveCompetitionPersistencePort;
import com.k9x.application.events.obdx.use_case.port.ClassificationCacheManagerPort;
import com.k9x.application.events.use_case.port.EventClassificationCacheManagerPort;
import com.k9x.domain.competitions.aggregates.CompetitionAggregate;
import com.k9x.domain.competitions.commands.ScoreUpdated;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassificationEvictingSaveCompetitionAdapterTest {

    @Mock SaveCompetitionPersistencePort delegate;
    @Mock ClassificationCacheManagerPort classificationCacheManagerPort;
    @Mock EventClassificationCacheManagerPort eventClassificationCacheManagerPort;

    private ClassificationEvictingSaveCompetitionAdapter adapter;
    private CompetitionAggregate competition;

    @BeforeEach
    void setUp() {
        adapter = new ClassificationEvictingSaveCompetitionAdapter(delegate, classificationCacheManagerPort,
                eventClassificationCacheManagerPort);
        competition = mock(CompetitionAggregate.class);
        when(competition.pendingChanges()).thenReturn(List.of(
                new ScoreUpdated("evt-1", "judge-1", "ex-1", "dog-1", BigDecimal.TEN, 1L)));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void evicts_the_scored_event_after_saving() {
        adapter.save(competition);

        InOrder order = inOrder(delegate, classificationCacheManagerPort, eventClassificationCacheManagerPort);
        order.verify(delegate).save(competition);
        order.verify(classificationCacheManagerPort).evict("evt-1");
        order.verify(eventClassificationCacheManagerPort).evict("evt-1");
    }

    @Test
    void waits_for_the_commit_before_evicting_inside_a_transaction() {
        TransactionSynchronizationManager.initSynchronization();

        adapter.save(competition);

        verify(classificationCacheManagerPort, never()).evict(any());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(classificationCacheManagerPort).evict("evt-1");
        verify(eventClassificationCacheManagerPort).evict("evt-1");
    }

    @Test
    void evicts_nothing_when_no_event_changed() {
        when(competition.pendingChanges()).thenReturn(List.of());

        adapter.save(competition);

        verify(delegate).save(competition);
        verify(classificationCacheManagerPort, never()).evict(any());
        verify(eventClassificationCacheManagerPort, never()).evict(any());
    }
}
