import com.android.build.api.variant.FilterConfiguration
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.aravind9643.punchnotch"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.aravind9643.punchnotch"
        minSdk = 26
        targetSdk = 36
        // versionCode must strictly increase with every release.
        versionCode = 1
        versionName = "1.0.0"
    }

    // The release key comes from RELEASE_* environment variables (CI), or
    // keystore.properties (gitignored) locally. Without either,
    // assembleRelease falls back to the debug key for local testing.
    val keystore = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }
            ?.inputStream()?.use { load(it) }
    }
    fun signing(property: String, env: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystore.getProperty(property)
    signing("storeFile", "RELEASE_KEYSTORE_PATH")?.let { path ->
        signingConfigs.create("release") {
            storeFile = rootProject.file(path)
            storePassword = signing("storePassword", "RELEASE_KEYSTORE_PASSWORD")
            keyAlias = signing("keyAlias", "RELEASE_KEY_ALIAS")
            keyPassword = signing("keyPassword", "RELEASE_KEY_PASSWORD") ?: storePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
        }
    }

    // One APK per processor type, plus a universal one that runs on all.
    splits.abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        isUniversalApk = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "2g"
            it.maxParallelForks = 3
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
}

// PunchNotch-1.0.0-arm64-v8a.apk rather than app-arm64-v8a-release.apk. The updater looks for the ending.
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier ?: "universal"
            output.outputFileName.set(output.versionName.map { "PunchNotch-$it-$abi.apk" })
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.core.ui)
    implementation(libs.core.update)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
