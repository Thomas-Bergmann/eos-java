plugins {
    id("java-platform")
}

javaPlatform.allowDependencies()

// Quarkus enforces the versions of the libraries it manages (for example Jackson and JUnit), also for
// the tests. List only libraries here that the Quarkus BOM does not manage.
dependencies {
    api(enforcedPlatform("io.quarkus.platform:quarkus-bom:4.0.2.1"))

    constraints {

        api("org.apache.commons:commons-csv:1.14.1")

        // time/metrics export
        api("com.influxdb:influxdb-client-java:8.0.0")

    }
}

tasks.withType<GenerateModuleMetadata> {
    enabled = false
}
