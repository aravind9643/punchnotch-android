plugins {
    id("io.aravind9643.android-app") version "1.1.0"
}

coreApp {
    fileName = "PunchNotch"   // PunchNotch-<version>-<abi>.apk
}

android {
    namespace = "io.aravind9643.punchnotch"

    defaultConfig {
        applicationId = "io.aravind9643.punchnotch"
        // versionCode must strictly increase with every release.
        versionCode = 1
        versionName = "1.0.0"
    }

    testOptions.unitTests.all {
        it.maxHeapSize = "2g"
        it.maxParallelForks = 3
        it.systemProperty("robolectric.graphicsMode", "NATIVE")
        it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    }
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

dependencies {
    implementation(core.androidx.core.ktx)
    implementation(core.androidx.activity.compose)
    implementation(core.androidx.lifecycle.runtime.compose)
    implementation(platform(core.compose.bom))
    implementation(core.compose.ui)
    implementation(core.compose.material3)
    implementation(core.compose.material.icons.extended)
    implementation(core.core.ui)
    implementation(core.core.update)
    implementation(core.core.format)
    implementation(core.core.lock)

    testImplementation(core.junit)
    testImplementation(core.robolectric)
    testImplementation(platform(core.compose.bom))
    testImplementation(core.compose.ui.test.junit4)
    debugImplementation(core.compose.ui.test.manifest)
}