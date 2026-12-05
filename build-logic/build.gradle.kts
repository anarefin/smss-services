plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.spring.boot.gradle.plugin)
    implementation(libs.json.schema.validator)

    // Convention plugins are tested with Gradle TestKit against throwaway fixture builds.
    testImplementation(gradleTestKit())
    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Fixtures copy the real catalog from the repo root; root-layout tests read settings.gradle.kts.
    systemProperty("smss.repoRoot", layout.projectDirectory.dir("..").asFile.absolutePath)
    maxParallelForks = 1
}
