// customer-origination – one standalone Spring Boot app, schema `customer_origination` (D-27, D-29).
// Conventions (Boot, JPA, Flyway, MapStruct, actuator, coverage) come from build-logic.
plugins {
    id("smss.spring-service")
}

// Shared code is pinned by version, never project(...) (D-16, D-17).
// Uncomment once the libraries are published to Reposilite:
// val smssChassisVersion = "0.1.0-SNAPSHOT"
// val smssLoanMathVersion = "0.1.0-SNAPSHOT"

dependencies {
    // implementation("com.smss:smss-chassis:$smssChassisVersion")
    // implementation("com.smss:smss-loan-math:$smssLoanMathVersion")
}
