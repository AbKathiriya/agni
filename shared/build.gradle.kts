// Code used by both the phone app and the watch app: the workout plan, units and the watch sync format.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.akash.agni.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Robolectric gives JVM tests the real org.json that the sync format uses.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
