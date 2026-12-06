// Root-project conventions (platform-compose, D-15). Applied by the repository root build.gradle.kts.
// `./gradlew build` at the root also lints the <pkg-dir>/contracts/ folders of packages that are not
// JVM modules (platform-compose, web-workspace, dfa-mobile); JVM modules lint their own (smss.java-conventions).
import com.smss.buildlogic.registerContractsLint

plugins {
    base
}

registerContractsLint(
    layout.projectDirectory.dir("deploy/contracts"),
    layout.projectDirectory.dir("apps/web-workspace/contracts"),
    layout.projectDirectory.dir("apps/dfa-android/contracts"),
)
