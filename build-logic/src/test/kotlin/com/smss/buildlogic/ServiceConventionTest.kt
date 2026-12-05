package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** platform-compose#01, AC 2: service convention stack (D-15, D-27 to D-32). */
class ServiceConventionTest {

    private fun serviceFixture() = Fixture().module(
        "services/demo",
        """
        plugins { id("smss.spring-service") }
        tasks.register("probe") {
            val lang = java.toolchain.languageVersion
            val image = tasks.named("dockerImage").get().name
            doLast {
                println("TOOLCHAIN=" + lang.get())
                println("IMAGE_TASK=" + image)
            }
        }
        """,
    )

    @Test
    fun PC01_serviceConventionAppliesJava25BootJpaFlywayMapStructAndImageBuild() {
        val fx = serviceFixture()
        val probe = fx.build(":services:demo:probe").output
        assertTrue(probe.contains("TOOLCHAIN=25"), "Java 25 toolchain")
        assertTrue(probe.contains("IMAGE_TASK=dockerImage"), "container image build task")

        val compile = fx.build(":services:demo:dependencies", "--configuration", "compileClasspath").output
        listOf(
            "org.springframework.boot:spring-boot-starter-data-jpa",
            "org.springframework.boot:spring-boot-starter-flyway",
            "org.mapstruct:mapstruct",
            // CHANGE-REQUESTS #3: Spring Security resource server + jose for service-to-service JWTs (D-14)
            "org.springframework.boot:spring-boot-starter-oauth2-resource-server",
            "org.springframework.security:spring-security-oauth2-jose",
        ).forEach { assertTrue(compile.contains(it), "compileClasspath has $it") }
        assertTrue(Regex("""org\.springframework\.boot:spring-boot:4\.""").containsMatchIn(compile), "Spring Boot 4")

        val apt = fx.build(":services:demo:dependencies", "--configuration", "annotationProcessor").output
        assertTrue(apt.contains("org.mapstruct:mapstruct-processor"), "MapStruct annotation processing")

        val runtime = fx.build(":services:demo:dependencies", "--configuration", "testRuntimeClasspath").output
        listOf("spring-modulith", "org.jooq", "lombok", "archunit").forEach {
            assertFalse(runtime.contains(it, ignoreCase = true), "must not add $it")
        }
    }

    /**
     * PC04 regression: with OpenTelemetry tracing and the Prometheus registry, Boot's lazy exemplar SpanContext
     * resolves the Tracer from the JVM GC "Notification Thread" while the context is still starting, which
     * deadlocks the bean factory (seen as service test JVMs hanging for hours). Exemplars are not required, so
     * every service test JVM runs with them off; Compose does the same through the x-service env.
     */
    @Test
    fun PC04_serviceTestsRunWithPrometheusExemplarsOffSoStartupCannotDeadlock() {
        val fx = Fixture().module(
            "services/demo",
            """
            plugins { id("smss.spring-service") }
            tasks.register("probe") {
                val props = tasks.named<Test>("test").map { it.systemProperties }
                doLast { println("EXEMPLARS=" + props.get()["management.tracing.exemplars.include"]) }
            }
            """,
        )
        assertTrue(fx.build(":services:demo:probe").output.contains("EXEMPLARS=none"), "exemplars off in service tests")
    }
}
