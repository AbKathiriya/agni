// Every GitHub Actions run bumps the version so installs and Play uploads always move forward.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
// Password for signing/agni-upload.jks, provided as the AGNI_KEYSTORE_PASSWORD repo secret.
val keystorePassword: String? = System.getenv("AGNI_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.akash.agni"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.akash.agni"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        // The pose detector brings large native code. Your phone needs only arm64; smoke.yml passes
        // -Pagni.emulator to add the emulator's x86_64.
        ndk {
            abiFilters += "arm64-v8a"
            if (project.hasProperty("agni.emulator")) abiFilters += "x86_64"
        }
    }

    // The pose detector is 28 MB of native code. Compressed in the APK, each update is a smaller download.
    packaging { jniLibs { useLegacyPackaging = true } }

    signingConfigs {
        if (keystorePassword != null) {
            create("upload") {
                storeFile = rootProject.file("signing/agni-upload.jks")
                storePassword = keystorePassword
                keyAlias = "agni"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            // R8 removes unused code and resources. smoke.yml starts the result on an emulator, because a
            // rule that R8 needs and does not have shows up only at run time.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the fixed upload key when the secret is present, so each new APK installs
            // over the last one (and the same key works for Google Play). Falls back to the debug key.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    // Screenshot tests (Roborazzi + Robolectric) render real Compose UI on the JVM.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Whole screens at a large font size run out of the default 512 MB.
            all { it.maxHeapSize = "2g" }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.play.services.wearable)
    // Opens Agni on the watch when a workout starts on the phone
    implementation(libs.wear.remote.interactions)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.health.connect)
    implementation(libs.kotlinx.coroutines.android)
    // Home screen widgets. Glance runs its updates with WorkManager and asks only for 2.7; the newer one
    // brings the R8 rules that a minified build needs.
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)
    // Camera form check (ui/form): the pose model is inside the library.
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.pose.detection)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
