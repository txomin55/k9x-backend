package com.k9x.application.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A read answers from a query projection, never from an aggregate: loading one reads every competitor, exercise and
 * score below it, and that has already pushed Supabase over its egress quota once. Aggregates are for writes.
 *
 * <p>It looks at the sources of the {@code Get*ServiceCase} classes and of the read DTOs, and fails when one imports
 * an aggregate or uses a port that carries one.
 */
class ReadsDoNotLoadAggregatesTest {

    private static final Path SOURCES = Path.of("src/main/java/com/k9x/application");

    private static final Pattern AGGREGATE_IMPORT = Pattern.compile(
            "import com\\.k9x\\.domain\\.\\w+\\.aggregates\\."
                    + "(CompetitionAggregate|CompetitionSnapshot|StageSnapshot|EventSnapshot|Ranking|Dog|Judge|\\*);");

    /** Reads from before the rule. Only ever remove from here: a new read uses a projection. */
    private static final Set<String> KNOWN_DEBT = Set.of(
            "EventClassificationContextDTO",
            "GetCollectionServiceCase",
            "GetDogIndexTimelineServiceCase",
            "GetDogParticipationsServiceCase",
            "GetEventClassificationServiceCase",
            "GetEventServiceCase",
            "GetJudgeListServiceCase",
            "GetObdxClassificationServiceCase",
            "GetPublicDogServiceCase",
            "GetRankingClassificationServiceCase",
            "PublicDogDetailDTO");

    @Test
    void reads_use_projections_instead_of_aggregates() throws IOException {
        List<Path> files = javaFiles();
        Set<String> aggregatePorts = files.stream()
                .filter(file -> name(file).endsWith("Port"))
                .filter(file -> AGGREGATE_IMPORT.matcher(read(file)).find())
                .map(ReadsDoNotLoadAggregatesTest::name)
                .collect(Collectors.toSet());

        Set<String> readsLoadingAggregates = files.stream()
                .filter(ReadsDoNotLoadAggregatesTest::isRead)
                .filter(file -> loadsAggregate(read(file), aggregatePorts))
                .map(ReadsDoNotLoadAggregatesTest::name)
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(aggregatePorts).as("ports that carry an aggregate").isNotEmpty();
        assertThat(readsLoadingAggregates)
                .as("reads that load an aggregate; use a projection, and drop from KNOWN_DEBT those already fixed")
                .containsExactlyInAnyOrderElementsOf(KNOWN_DEBT);
    }

    private static boolean isRead(Path file) {
        String name = name(file);
        return name.startsWith("Get") && name.endsWith("ServiceCase") || file.getParent().endsWith("dto");
    }

    private static boolean loadsAggregate(String source, Set<String> aggregatePorts) {
        return AGGREGATE_IMPORT.matcher(source).find()
                || aggregatePorts.stream().anyMatch(port -> source.contains("." + port + ";"));
    }

    private static List<Path> javaFiles() throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList();
        }
    }

    private static String name(Path file) {
        return file.getFileName().toString().replace(".java", "");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
