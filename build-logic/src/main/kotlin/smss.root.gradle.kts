// Root-project conventions (platform-compose, D-15). Applied by the repository root build.gradle.kts.
// `./gradlew build` at the root also lints every contracts/<package>/ folder, including those of
// packages that are not JVM modules (platform-compose, web-workspace, dfa-mobile).
import com.smss.buildlogic.registerContractsLint

plugins {
    base
}

registerContractsLint(layout.projectDirectory.dir("contracts"))
