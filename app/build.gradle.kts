plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

val emulatorProperty = providers.gradleProperty("useFirebaseEmulators").orNull?.trim()
val useFirebaseEmulators = when (emulatorProperty?.lowercase()) {
    "true" -> true
    "false", null -> false
    else -> throw GradleException(
        "useFirebaseEmulators must be true or false; received '$emulatorProperty'"
    )
}

android {
    namespace = "com.example.ck_mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.ck_mobile"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "USE_FIREBASE_EMULATORS", useFirebaseEmulators.toString())
    }

    buildTypes {
        debug {
            // Permit local HTTP endpoints only in the explicitly opted-in Emulator build.
            manifestPlaceholders["allowCleartextTraffic"] = useFirebaseEmulators.toString()
        }
        release {
            manifestPlaceholders["allowCleartextTraffic"] = "false"
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.camera.video)
    implementation(libs.mlkit.face.detection)
    implementation(libs.exifInterface)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.firebase:firebase-functions")

    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.7")
    implementation("androidx.lifecycle:lifecycle-livedata:2.8.7")
}
