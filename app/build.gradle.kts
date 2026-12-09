import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.lordoftheepgs.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lordoftheepgs.tv"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time on API 23-25 boxes (older Fire OS sticks) needs desugaring.
        isCoreLibraryDesugaringEnabled = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-opt-in=androidx.tv.material3.ExperimentalTvMaterial3Api")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:designsystem"))
    implementation(project(":feature:guide"))
    implementation(project(":feature:player"))
    implementation(project(":core:data"))
    implementation(project(":core:ingest"))
    implementation(project(":core:pairing"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:wizard"))
    implementation(project(":feature:vod"))
    implementation(project(":feature:dvr"))
    implementation(project(":feature:channels"))
    implementation(libs.room.runtime)
    // Sample lineup shown until the first playlist is added.
    implementation(project(":core:testing"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.session)
    debugImplementation(libs.compose.ui.tooling)
}
