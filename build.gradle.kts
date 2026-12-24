buildscript {
    dependencies {
        // The Android plugin brings a Kotlin of its own; this is the one the compiler plugins match.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
