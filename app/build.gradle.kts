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
        // Each published build counts up, so a box always sees it as an update.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(100) ?: 1
        versionName = "0.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // One stable key for every published build, so installed apps update in place. CI writes the
    // keystore from repository secrets; without them (local builds) the usual debug key is used.
    val stableKeystore = System.getenv("MATRIARCH_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (stableKeystore != null) {
            create("stable") {
                storeFile = stableKeystore
                storeType = "pkcs12"
                storePassword = System.getenv("MATRIARCH_KEYSTORE_PASSWORD")
                keyAlias = "matriarch"
                keyPassword = System.getenv("MATRIARCH_KEYSTORE_PASSWORD")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        // Published builds are release builds: not debuggable (ART compiles them properly), shrunk and
        // optimised by R8. Our own classes are kept whole and names aren't obfuscated, so crash reports stay
        // readable and nothing found by reflection or by name can go missing.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (stableKeystore != null) signingConfig = signingConfigs.getByName("stable")
        }
        debug {
            if (stableKeystore != null) signingConfig = signingConfigs.getByName("stable")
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
    // Applies the bundled baseline profiles (ours and the Compose/Media3 libraries') on a sideloaded install,
    // where Play's cloud profiles never arrive.
    implementation(libs.androidx.profileinstaller)
    debugImplementation(libs.compose.ui.tooling)
}
