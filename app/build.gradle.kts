import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.attendance.zoho"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.attendance.zoho"
        minSdk = 26          // WebView + exact-alarm behaviour we rely on
        targetSdk = 35
        // Bump both for every release. versionCode must strictly increase or
        // Android refuses to install over the previous build.
        versionCode = 1
        versionName = "1.0.0"
    }

    // A real keystore is used when keystore.properties exists; otherwise the
    // release build falls back to the debug key so `assembleRelease` still
    // produces an installable APK. See README for generating a keystore.
    val keystoreProps = Properties()
    rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f ->
        FileInputStream(f).use { keystoreProps.load(it) }
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                // Resolved against the project root, not app/, so
                // keystore.properties can name the file as you see it there.
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystoreProps.isNotEmpty()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // TopAppBar and SegmentedButton are still marked experimental in
        // Material 3, though they are the standard components for this UI.
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }

    buildFeatures { compose = true }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Compose. The BOM keeps the artifact versions consistent.
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Lifecycle registers androidx.startup's InitializationProvider in the
    // merged manifest. Without the dependency declared, the provider is in
    // the manifest but its resources are not in the APK, and the process
    // dies on androidx.startup.R$string before Application starts.
    implementation("androidx.startup:startup-runtime:1.2.0")
}
