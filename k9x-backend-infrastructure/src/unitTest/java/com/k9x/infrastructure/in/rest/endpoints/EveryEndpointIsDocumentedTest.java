package com.k9x.infrastructure.in.rest.endpoints;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every endpoint this backend answers has its section in {@code docs/endpoints}, and no section describes one that
 * is gone. The endpoints are the generated delegates implemented here plus the hand-written controllers, so an
 * operation of the contract that nobody implements yet is not asked for.
 *
 * <p>That a section is reviewed when its code changes is checked by {@code scripts/check_endpoint_docs.py}.
 */
class EveryEndpointIsDocumentedTest {

    private static final Path DOCS = Path.of("../docs/endpoints");
    private static final Pattern SECTION =
            Pattern.compile("^## ((?:GET|POST|PUT|PATCH|DELETE) /\\S*)$", Pattern.MULTILINE);
    private static final Pattern CODE = Pattern.compile("^\\*\\*Code:\\*\\* `(\\w+)`", Pattern.MULTILINE);

    @Test
    void every_endpoint_has_one_section_that_names_its_class() {
        Map<String, String> endpoints = endpoints();

        assertThat(endpoints).as("endpoints found in the code").isNotEmpty();
        assertThat(sections())
                .as("sections of docs/endpoints (endpoint = class in its Code line)")
                .containsExactlyInAnyOrderElementsOf(
                        endpoints.entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).toList());
    }

    private static List<String> sections() {
        List<String> sections = new ArrayList<>();
        try (Stream<Path> pages = Files.list(DOCS)) {
            for (Path page : pages.filter(p -> p.toString().endsWith(".md")).sorted().toList()) {
                String text = Files.readString(page);
                Matcher section = SECTION.matcher(text);
                while (section.find()) {
                    int end = text.indexOf("\n## ", section.end());
                    Matcher code = CODE.matcher(text.substring(section.end(), end < 0 ? text.length() : end));
                    sections.add(section.group(1) + " = " + (code.find() ? code.group(1) : "no Code line"));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return sections;
    }

    private static Map<String, String> endpoints() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return definition.getMetadata().isConcrete();
            }
        };
        scanner.addIncludeFilter((reader, factory) -> true);

        Map<String, String> endpoints = new TreeMap<>();
        scanner.findCandidateComponents(EveryEndpointIsDocumentedTest.class.getPackageName()).forEach(definition -> {
            Class<?> type = ClassUtils.resolveClassName(definition.getBeanClassName(), null);
            Stream.concat(Stream.of(type), Arrays.stream(type.getInterfaces())
                            .filter(delegate -> delegate.getName().endsWith("ApiDelegate"))
                            .map(delegate -> ClassUtils.resolveClassName(
                                    delegate.getName().replaceFirst("Delegate$", ""), null)))
                    .flatMap(api -> Arrays.stream(api.getDeclaredMethods()))
                    .forEach(method -> operations(method).forEach(o -> endpoints.put(o, type.getSimpleName())));
        });
        return endpoints;
    }

    private static List<String> operations(Method method) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        if (mapping == null) {
            return List.of();
        }
        return Arrays.stream(mapping.method())
                .flatMap(verb -> Arrays.stream(mapping.path()).map(path -> verb + " " + path))
                .toList();
    }
}
