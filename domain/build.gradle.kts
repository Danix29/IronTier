plugins {
    alias(libs.plugins.kotlin.jvm)
    jacoco
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// Lets `./gradlew testDebugUnitTest` cover this pure JVM module as well as :app.
tasks.register("testDebugUnitTest") {
    group = "verification"
    description = "Alias of :domain:test."
    dependsOn(tasks.test)
}
