package com.smss.loanmath;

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
 * smss-loan-math#01 AC 1: the library is published with a semantic version under
 * com.smss:smss-loan-math, and a separate service build declares it by version only, never as a
 * project dependency (D-16, D-17).
 */
class SampleConsumerTest {

    private static final String VERSION = System.getProperty("smss.loanmath.version");
    private static final Path REPO = Path.of(System.getProperty("smss.loanmath.sampleRepo"));

    @Test
    void LM01_artifactIsVersionedSemanticallyUnderTheLoanMathCoordinates() throws IOException {
        assertTrue(VERSION.matches("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$"), "release semver");
        Path dir = REPO.resolve("com/smss/smss-loan-math/" + VERSION);
        assertTrue(Files.isRegularFile(dir.resolve("smss-loan-math-" + VERSION + ".jar")), "jar");
        String pom = Files.readString(dir.resolve("smss-loan-math-" + VERSION + ".pom"));
        assertTrue(pom.contains("<groupId>com.smss</groupId>"), pom);
        assertTrue(pom.contains("<artifactId>smss-loan-math</artifactId>"), pom);
        assertTrue(pom.contains("<version>" + VERSION + "</version>"), pom);
        assertTrue(!pom.contains("<dependency>"), "pure Java: no runtime dependencies\n" + pom);
    }

    @Test
    void LM01_sampleServiceDeclaresTheLibraryByVersion(@TempDir Path sample) throws IOException {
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
                dependencies { implementation("com.smss:smss-loan-math:%s") }
                """.formatted(VERSION));
        write(sample.resolve("src/main/java/com/smss/sample/service/QuoteService.java"), """
                package com.smss.sample.service;

                import com.smss.loanmath.LoanMathInfo;
                import com.smss.loanmath.money.Amount;
                import com.smss.loanmath.money.AnnualRate;
                import com.smss.loanmath.param.RuleValue;
                import com.smss.loanmath.schedule.PeriodBasis;
                import com.smss.loanmath.schedule.Schedule;
                import com.smss.loanmath.schedule.ScheduleGenerator;
                import com.smss.loanmath.schedule.ScheduleMethod;
                import com.smss.loanmath.schedule.ScheduleRequest;
                import java.util.List;

                public class QuoteService {
                    public Schedule quote(RuleValue<Amount> roundingUnit) {
                        return ScheduleGenerator.generate(new ScheduleRequest(Amount.of(1000000), AnnualRate.of("0.36"),
                                ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 6, null, List.of(), Amount.zero(), roundingUnit));
                    }
                    public String libraryVersion() {
                        return LoanMathInfo.version();
                    }
                }
                """);

        BuildResult result = GradleRunner.create()
                .withProjectDir(sample.toFile())
                .withArguments("compileJava", "--offline", "--stacktrace")
                .build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":compileJava").getOutcome(), result.getOutput());
    }

    /** AC 5: the bundle and its schema are downloadable on their own, by coordinates and version (dfa-mobile). */
    @Test
    void LM01_goldenVectorBundleIsItsOwnDownloadableArtifact(@TempDir Path dfa) throws IOException {
        write(dfa.resolve("settings.gradle.kts"), """
                rootProject.name = "dfa-vectors"
                dependencyResolutionManagement {
                    repositories {
                        maven { url = uri("%s"); content { includeGroup("com.smss") } }
                    }
                }
                """.formatted(REPO.toUri()));
        write(dfa.resolve("gradle.properties"), "org.gradle.jvmargs=-Xmx256m\n");
        write(dfa.resolve("build.gradle.kts"), """
                plugins { base }
                val vectors by configurations.creating
                dependencies {
                    vectors("com.smss:smss-loan-math:%1$s:golden-vectors@json")
                    vectors("com.smss:smss-loan-math:%1$s:golden-vectors-schema@json")
                }
                tasks.register<Copy>("fetchVectors") {
                    from(vectors)
                    into(layout.buildDirectory.dir("vectors"))
                }
                """.formatted(VERSION));

        BuildResult result = GradleRunner.create()
                .withProjectDir(dfa.toFile())
                .withArguments("fetchVectors", "--offline", "--stacktrace")
                .build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":fetchVectors").getOutcome(), result.getOutput());
        Path out = dfa.resolve("build/vectors");
        assertEquals(Files.readString(Path.of(System.getProperty("smss.loanmath.contractsDir"), "golden-vectors.json")),
                Files.readString(out.resolve("smss-loan-math-" + VERSION + "-golden-vectors.json")));
        assertTrue(Files.isRegularFile(out.resolve("smss-loan-math-" + VERSION + "-golden-vectors-schema.json")));
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
