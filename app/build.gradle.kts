plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "ar.gncobd"
    compileSdk = 35

    defaultConfig {
        applicationId = "ar.gncobd"
        minSdk = 26
        targetSdk = 35
        versionCode = 51
        versionName = "0.51"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    // F-Droid no acepta el bloque cifrado con la lista de dependencias que agrega el plugin de Android.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

// La firma está en firma.gradle: F-Droid borra de build.gradle.kts todo lo que tiene que ver
// con la firma antes de compilar, y eso rompería este archivo.
apply(from = "firma.gradle")

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
}
