package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** platform-compose#01, AC 7: version-catalog template; each service pins its own library versions (D-16, D-17). */
class ServiceCatalogTemplateTest {

    private val template = File(repoRoot, "gradle/templates/service.versions.toml")

    @Test
    fun PC01_templateDocumentsHowAServicePinsChassisAndLoanMathVersions() {
        assertTrue(template.isFile, "template at gradle/templates/service.versions.toml")
        val text = template.readText()
        listOf("smss-chassis", "smss-loan-math", "services/<name>/gradle/smss.versions.toml", "never project(").forEach {
            assertTrue(text.contains(it), "template mentions '$it'")
        }
    }

    @Test
    fun PC01_serviceCopyOfTemplateBecomesItsOwnCatalogPinningLibraryVersions() {
        val fx = Fixture().apply {
            settingsPlugins = "id(\"smss.service-catalogs\")"
            module(
                "services/loan-desk",
                """
                plugins { id("smss.java-conventions") }
                tasks.register("probe") {
                    val chassis = smssLoanDesk.smss.chassis.get().toString()
                    val loanMath = smssLoanDesk.smss.loan.math.get().toString()
                    val temporal = smssLoanDesk.temporal.sdk.get().toString()
                    doLast { println("CHASSIS=" + chassis); println("LOANMATH=" + loanMath); println("TEMPORAL=" + temporal) }
                }
                """,
            )
        }
        val pinned = template.readText()
            .replace(Regex("""smss-chassis = "[^"]*""""), "smss-chassis = \"0.3.1\"")
            .replace(Regex("""smss-loan-math = "[^"]*""""), "smss-loan-math = \"0.2.0\"")
        fx.file("services/loan-desk/gradle/smss.versions.toml", pinned)

        val out = fx.build(":services:loan-desk:probe").output
        assertTrue(out.contains("CHASSIS=com.smss:smss-chassis:0.3.1"), out)
        assertTrue(out.contains("LOANMATH=com.smss:smss-loan-math:0.2.0"), out)
        // CHANGE-REQUESTS #5: the Temporal SDK version smss-chassis compiles against (D-24)
        assertTrue(out.contains("TEMPORAL=io.temporal:temporal-sdk:1.41.1"), out)
    }

    @Test
    fun PC01_serviceUsingAnotherServicesCatalogFailsTheBuild() {
        val toml = template.readText()
        val fx = Fixture().apply {
            settingsPlugins = "id(\"smss.service-catalogs\")"
            module("services/teller", """plugins { id("smss.java-conventions") }""")
            module(
                "services/loan-desk",
                """
                plugins { id("smss.java-conventions") }
                dependencies { implementation(smssTeller.smss.chassis) }
                """,
            )
        }
        fx.file("services/teller/gradle/smss.versions.toml", toml)
        fx.file("services/loan-desk/gradle/smss.versions.toml", toml)

        val out = fx.fail(":services:loan-desk:help").output
        assertTrue(out.contains("smssTeller") && out.contains("D-16"), out.takeLast(2000))
    }
}
