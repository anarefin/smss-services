package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** platform-compose#01, AC 3: coverage gates (D-32). */
class CoverageGateTest {

    private val serviceClass = """
        package com.smss.demo.service;
        public class Calc {
            public int a(int x) { return x + 1; }
            public int b(int x) { int y = x * 2; y = y - 1; return y; }
            public int c(int x) { int y = x * 3; y = y - 2; return y; }
        }
    """

    private fun service(testBody: String) = Fixture().apply {
        module("services/demo", """plugins { id("smss.spring-service") }""")
        file("services/demo/src/main/java/com/smss/demo/service/Calc.java", serviceClass)
        file(
            "services/demo/src/test/java/com/smss/demo/service/CalcTest.java",
            """
            package com.smss.demo.service;
            import org.junit.jupiter.api.Test;
            import static org.junit.jupiter.api.Assertions.assertEquals;
            class CalcTest { @Test void t() { $testBody } }
            """,
        )
    }

    @Test
    fun PC01_serviceConventionFailsBuildWhenServicePackageLineCoverageBelow90Percent() {
        val result = service("assertEquals(2, new Calc().a(1));").fail(":services:demo:check")
        assertTrue(
            result.output.contains("lines covered ratio is"),
            "coverage gate must fail the build:\n" + result.output.takeLast(1500),
        )
    }

    @Test
    fun PC01_serviceConventionPassesWhenServicePackageFullyCovered() {
        service("Calc c = new Calc(); assertEquals(2, c.a(1)); assertEquals(1, c.b(1)); assertEquals(1, c.c(1));")
            .build(":services:demo:check")
    }

    @Test
    fun PC01_coverageGateAlsoCoversSubpackagesOfTheServicePackage() {
        val fx = Fixture().apply {
            module("services/demo", """plugins { id("smss.spring-service") }""")
            file("services/demo/src/main/java/com/smss/demo/service/loan/Calc.java", serviceClass.replace("demo.service;", "demo.service.loan;"))
            file(
                "services/demo/src/test/java/com/smss/demo/service/loan/CalcTest.java",
                """
                package com.smss.demo.service.loan;
                import org.junit.jupiter.api.Test;
                import static org.junit.jupiter.api.Assertions.assertEquals;
                class CalcTest { @Test void t() { assertEquals(2, new Calc().a(1)); } }
                """,
            )
        }
        val result = fx.fail(":services:demo:check")
        assertTrue(
            result.output.contains("lines covered ratio is"),
            "coverage gate must include com.smss.<svc>.service.* subpackages:\n" + result.output.takeLast(1500),
        )
    }

    private val branchyLib = """
        package com.smss.demo;
        public final class Sign {
            public static int of(int x) { if (x > 0) { return 1; } return x < 0 ? -1 : 0; }
        }
    """

    private fun library(gate: String) = Fixture().apply {
        module(
            "libs/demo-lib",
            """
            plugins { id("smss.library") }
            version = "1.0.0"
            $gate
            """,
        )
        file("libs/demo-lib/src/main/java/com/smss/demo/Sign.java", branchyLib)
        file(
            "libs/demo-lib/src/test/java/com/smss/demo/SignTest.java",
            """
            package com.smss.demo;
            import org.junit.jupiter.api.Test;
            import static org.junit.jupiter.api.Assertions.assertEquals;
            class SignTest { @Test void positive() { assertEquals(1, Sign.of(5)); } }
            """,
        )
    }

    @Test
    fun PC01_libraryConventionBranchGateFailsWhenSwitchedOnAndBranchesUncovered() {
        val result = library("smssLibrary { requireFullBranchCoverage.set(true) }").fail(":libs:demo-lib:check")
        assertTrue(
            result.output.contains("branches covered ratio is"),
            "100 % branch gate must fail the build:\n" + result.output.takeLast(1500),
        )
    }

    @Test
    fun PC01_libraryConventionBranchGateIsOffByDefault() {
        library("").build(":libs:demo-lib:check")
    }
}
