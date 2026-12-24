plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.serialization.json)
    api(libs.coroutines.core)
    api(libs.okhttp)
    implementation(libs.okhttp.coroutines)
    implementation(libs.okhttp.sse)
    implementation(libs.jsoup)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.sqlite.jdbc)
}

tasks.test {
    // The contract's files are what is tested, so a change to them runs the tests again.
    inputs.dir(rootProject.file("contract"))
    inputs.dir(rootProject.file("app/src/main/kotlin"))
    if (providers.gradleProperty("contract").isPresent) systemProperty("contract", "write")
}
