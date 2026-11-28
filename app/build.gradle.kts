plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing comes from the environment (set by CI from repository secrets).
// Without it, release builds fall back to the debug key so local `assembleRelease` still works.
val releaseKeystore: String? = System.getenv("LATTE_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "app.latte"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.latte"
        minSdk = 26
        targetSdk = 36
        // CI passes these from the git tag (v1.2.3 -> 1.2.3 / 10203).
        versionCode = (project.findProperty("latte.versionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("latte.versionName") as String?) ?: "0.1.0-dev"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("LATTE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LATTE_KEY_ALIAS")
                keyPassword = System.getenv("LATTE_KEY_PASSWORD")
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    dependenciesInfo {
        // Google-encrypted dependency metadata is only useful on Play; keep sideloaded APKs clean.
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                project.findProperty("pixelCopyMode")?.let { mode -> it.systemProperty("robolectric.pixelCopyRenderMode", mode.toString()) }
                it.maxHeapSize = "3g"
                // Screenshot tests are opt-in: ./gradlew testDebugUnitTest -Pscreenshots
                if (!project.hasProperty("screenshots")) it.exclude("**/ScreenshotTest*")
                it.systemProperty("latte.screenshotDir", rootProject.file("docs/screenshots").absolutePath)
                project.findProperty("robolectricDeps")?.let { dir ->
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", dir.toString())
                }
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.haze)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
