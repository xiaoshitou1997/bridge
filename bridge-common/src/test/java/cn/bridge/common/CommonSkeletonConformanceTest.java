package cn.bridge.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommonSkeletonConformanceTest {

    private static final Set<String> EXPECTED_CLASS_NAMES = Set.of(
            "Asserts", "CommonErrorCodeEnum", "ErrorCode", "ServiceException",
            "I18nConfig", "LocaleKeys", "Localizable",
            "JacksonConfig",
            "GlobalExceptionHandler", "Page", "PageQuery", "RequestIdFilter", "Result",
            "Sensitive", "SensitiveSerializer", "SensitiveType", "ValidationError",
            "HttpBodyUtils");

    private final Path commonClasses = Paths.get(System.getProperty("basedir"),
            "target", "classes", "cn", "bridge", "common");

    @Test
    void fixedClassInventoryMatchesSkeleton() throws IOException {
        assertThat(topLevelClassNames()).isEqualTo(EXPECTED_CLASS_NAMES);
    }

    @Test
    void firstLevelPackagesAreClosed() throws IOException {
        try (Stream<Path> entries = Files.list(commonClasses)) {
            assertThat(entries.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString()))
                    .containsExactlyInAnyOrder("config", "error", "i18n", "util", "web");
        }
    }

    private Set<String> topLevelClassNames() throws IOException {
        try (Stream<Path> files = Files.walk(commonClasses)) {
            return files.filter(path -> path.toString().endsWith(".class"))
                    .filter(path -> !path.getFileName().toString().contains("$"))
                    .map(path -> path.getFileName().toString().replace(".class", ""))
                    .collect(Collectors.toSet());
        }
    }
}
