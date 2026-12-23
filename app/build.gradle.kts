import java.util.Properties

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
        versionCode = 31
        versionName = "0.31"
    }

    // Firma fija: Android solo instala una actualización encima si tiene la misma firma.
    // La clave no está en el repositorio: se toma de las variables FIRMA_ALMACEN, FIRMA_CLAVE y
    // FIRMA_ALIAS (en GitHub, de los secretos del repositorio), o de app/firma/ si existe
    // localmente (ignorada por git).
    val propiedadesFirma = Properties().apply {
        val archivo = file("firma/firma.properties")
        if (archivo.exists()) archivo.inputStream().use { load(it) }
    }
    val almacenFirma = System.getenv("FIRMA_ALMACEN")?.takeIf { it.isNotBlank() }
        ?: file("firma/check-gnc.jks").takeIf { it.exists() }?.path
    val claveFirma = System.getenv("FIRMA_CLAVE")?.takeIf { it.isNotBlank() } ?: propiedadesFirma.getProperty("clave")
    val aliasFirma = System.getenv("FIRMA_ALIAS")?.takeIf { it.isNotBlank() } ?: propiedadesFirma.getProperty("alias")
    signingConfigs {
        if (almacenFirma != null && claveFirma != null && aliasFirma != null) {
            create("fija") {
                storeFile = file(almacenFirma)
                storePassword = claveFirma
                keyAlias = aliasFirma
                keyPassword = claveFirma
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sin la clave fija: en GitHub se firma con la de depuración (APK de prueba); en
            // cualquier otro lado (por ejemplo, F-Droid, que firma con su propia clave) queda sin firmar.
            signingConfig = signingConfigs.findByName("fija")
                ?: if (System.getenv("GITHUB_ACTIONS") == "true") signingConfigs.getByName("debug") else null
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
