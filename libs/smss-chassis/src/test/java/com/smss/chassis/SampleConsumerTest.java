package com.smss.chassis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * smss-chassis#01 AC 1: the artifact carries the chassis coordinates and a semantic version, and a
 * separate sample service build resolves it by group:artifact:version only, never project(...) (D-16).
 */
class SampleConsumerTest {

    private static final String VERSION = System.getProperty("smss.chassis.version");
    private static final Path REPO = Path.of(System.getProperty("smss.chassis.sampleRepo"));

    @Test
    void CH01_artifactIsVersionedSemanticallyUnderTheChassisCoordinates() throws IOException {
        assertTrue(VERSION.matches("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$"), "release semver");
        Path dir = REPO.resolve("com/smss/smss-chassis/" + VERSION);
        assertTrue(Files.isRegularFile(dir.resolve("smss-chassis-" + VERSION + ".jar")), "jar");
        String pom = Files.readString(dir.resolve("smss-chassis-" + VERSION + ".pom"));
        assertTrue(pom.contains("<groupId>com.smss</groupId>"), pom);
        assertTrue(pom.contains("<artifactId>smss-chassis</artifactId>"), pom);
        assertTrue(pom.contains("<version>" + VERSION + "</version>"), pom);
        // No runtime dependencies: the only POM entries are the optional ones of the test-fixtures
        // variant (RLS harness, smss-chassis#02), which Maven and Gradle do not pull in transitively.
        for (String dependency : pom.split("<dependency>")) {
            if (dependency.contains("</dependency>")) {
                assertTrue(dependency.contains("<optional>true</optional>"), "non-optional dependency:\n" + pom);
            }
        }
    }

    @Test
    void CH01_sampleServiceResolvesTheChassisByCoordinates(@TempDir Path sample) throws IOException {
        write(sample.resolve("settings.gradle.kts"), """
                rootProject.name = "sample-service"
                dependencyResolutionManagement {
                    repositories {
                        maven { url = uri("%s"); content { includeGroup("com.smss") } }
                    }
                }
                """.formatted(REPO.toUri()));
        write(sample.resolve("gradle.properties"), "org.gradle.jvmargs=-Xmx256m\n");
        write(sample.resolve("build.gradle.kts"), """
                plugins { java }
                dependencies { implementation("com.smss:smss-chassis:%s") }
                """.formatted(VERSION));
        write(sample.resolve("src/main/java/com/smss/sample/service/RepaymentService.java"), """
                package com.smss.sample.service;

                import com.smss.chassis.ChassisInfo;
                import com.smss.chassis.money.Money;
                import com.smss.chassis.outbox.OutboxPublisher;
                import java.math.BigDecimal;

                public class RepaymentService {
                    private final OutboxPublisher outbox = OutboxPublisher.unimplemented();
                    public String describe() {
                        return ChassisInfo.version() + " " + Money.of(new BigDecimal("184600.00")) + " " + outbox;
                    }
                }
                """);

        BuildResult result = GradleRunner.create()
                .withProjectDir(sample.toFile())
                .withArguments("compileJava", "--offline", "--stacktrace")
                .build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":compileJava").getOutcome(), result.getOutput());
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
