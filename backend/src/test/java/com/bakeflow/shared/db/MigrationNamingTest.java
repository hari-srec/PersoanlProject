package com.bakeflow.shared.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * ADR-029: migration files are named {@code V<yyyyMMddHHmm>__<module>_<description>.sql}, and the timestamp must be a
 * real date and time (for example minute 70 is rejected), so versions always sort in the order work was done.
 */
class MigrationNamingTest {

    private static final Pattern NAME = Pattern.compile("^V(\\d{12})__([a-z]+)_([a-z0-9_]+)\\.sql$");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("uuuuMMddHHmm").withResolverStyle(ResolverStyle.STRICT);

    @Test
    void everyMigrationHasAValidTimestampedName() throws IOException {
        List<String> problems = new ArrayList<>();
        List<Path> files = migrationFiles();

        for (Path file : files) {
            String name = file.getFileName().toString();
            Matcher m = NAME.matcher(name);
            if (!m.matches()) {
                problems.add(name + ": does not match V<yyyyMMddHHmm>__<module>_<description>.sql");
                continue;
            }
            if (!isValidTimestamp(m.group(1))) {
                problems.add(name + ": " + m.group(1) + " is not a valid yyyyMMddHHmm date-time");
            }
        }

        assertThat(files).isNotEmpty();
        assertThat(problems).isEmpty();
    }

    @Test
    void timestampCheckRejectsImpossibleTimes() {
        assertThat(isValidTimestamp("202612071055")).isTrue();
        assertThat(isValidTimestamp("202612071070")).as("minute 70").isFalse();
        assertThat(isValidTimestamp("202612071060")).as("minute 60").isFalse();
        assertThat(isValidTimestamp("202612072400")).as("hour 24").isFalse();
        assertThat(isValidTimestamp("202602300900")).as("30 February").isFalse();
    }

    @Test
    void versionsAreUniqueAcrossProductionAndTestMigrations() throws IOException {
        List<String> versions = migrationFiles().stream()
                .map(p -> p.getFileName().toString())
                .map(n -> n.substring(1, Math.min(13, n.length())))
                .toList();
        assertThat(versions).doesNotHaveDuplicates();
    }

    private static List<Path> migrationFiles() throws IOException {
        List<Path> result = new ArrayList<>();
        for (String dir : List.of("src/main/resources/db/migration", "src/test/resources/db/testmigration")) {
            try (Stream<Path> stream = Files.list(Path.of(dir))) {
                stream.filter(p -> p.toString().endsWith(".sql")).forEach(result::add);
            }
        }
        return result;
    }

    static boolean isValidTimestamp(String stamp) {
        try {
            LocalDateTime.parse(stamp, STAMP);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
