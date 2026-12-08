// The Android Gradle plugin is only put on the classpath when an Android SDK is present,
// so the pure Kotlin core modules can be built and tested on any machine.
buildscript {
    val hasAndroidSdk = providers.gradleProperty("jvmOnly").orNull != "true" &&
        (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
            file("local.properties").exists())
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        if (hasAndroidSdk) {
            classpath(libs.android.gradle.plugin)
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
