plugins {
    jacoco
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

dependencies {
    // Provided by the server or other plugins at runtime
    compileOnly(libs.paper.api)
    compileOnly(libs.packetevents.spigot)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.tab.api)
    compileOnly(libs.fawe.core)
    compileOnly(libs.fawe.bukkit)

    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)

    // Shaded into the distribution jar
    implementation(libs.json)
    implementation(libs.hikaricp)
    implementation(libs.mariadb)
    implementation(libs.boostedyaml)
    implementation(libs.anvilgui)
    implementation(libs.bstats.bukkit)
    implementation(libs.faststats.bukkit)
    implementation(libs.scoreboard.library.api)
    runtimeOnly(libs.scoreboard.library.implementation)
    implementation(libs.zonepractice.api)

    // Tests
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.mockbukkit)
    testImplementation(libs.paper.api)
    testImplementation(libs.packetevents.spigot)
    testImplementation(libs.placeholderapi)
    testImplementation(libs.testcontainers.mariadb)
    testRuntimeOnly(libs.commons.lang2)
}

tasks.processResources {
    // Local builds share gradle.properties' release version, so mark them for the update checker.
    val pluginVersion = project.version.toString() + if (providers.environmentVariable("CI").isPresent) "" else "-local"
    inputs.property("version", pluginVersion)
    filesMatching("plugin.yml") {
        filter { line -> line.replace("\${project.version}", pluginVersion) }
    }
}

tasks.test {
    useJUnitPlatform { excludeTags("plugin") }
    inputs.dir("src/main/java")
    systemProperty(
        "zpp.updateSnapshots",
        providers.gradleProperty("updateSnapshots").map { "true" }.getOrElse("false"))
}

// Tests that boot the plugin in MockBukkit. Plugin state is static, so each test class gets its own JVM.
val pluginTest = tasks.register<Test>("pluginTest") {
    description = "Runs the tests that boot the plugin in MockBukkit."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("plugin"); excludeTags("mysql") }
    forkEvery = 1
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    systemProperty("zpp.test", "true")
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showCauses = true
        showStackTraces = true
        events("failed")
    }
}

tasks.register<Test>("mysqlTest") {
    description = "Runs the MySQL tests against a MariaDB container (needs Docker)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("mysql") }
    forkEvery = 1
    systemProperty("zpp.test", "true")
}

tasks.check { dependsOn(pluginTest) }

// Byte Buddy (used by MockBukkit) calls sun.misc.Unsafe, which Java 25 warns about in every test JVM.
tasks.withType<Test>().configureEach {
    jvmArgs("--sun-misc-unsafe-memory-access=allow")
}

// Merged coverage of every test task that has run; mysqlTest is included when run first.
tasks.register<JacocoReport>("coverageReport") {
    description = "Builds a JaCoCo report from the test, pluginTest and mysqlTest runs."
    group = "verification"
    dependsOn(tasks.test, pluginTest)
    executionData(fileTree(layout.buildDirectory.dir("jacoco")).include("*.exec"))
    sourceSets(sourceSets.main.get())
    reports {
        html.required = true
        xml.required = true
    }
}
