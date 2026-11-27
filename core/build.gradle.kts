import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What PocketSearch understands of a request, as plain Kotlin: the commands, the parser and the words,
// numbers, dates and units it reads. No Android, so it builds and is tested on the JVM alone.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    testImplementation(libs.junit)
}

// The Android modules test with `testDebugUnitTest`; the same task here runs these tests, so one
// command still tests everything.
tasks.register("testDebugUnitTest") {
    dependsOn(tasks.test)
}
