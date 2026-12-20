// Versiones al día (dic 2026, verificadas en developer.android.com y Maven Central).
// Desde AGP 9 el Kotlin viene incluido en el plugin de Android ("built-in Kotlin").
plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
}

/* 🏖️ Mis vacaciones: una app aparte (su propio APK e ícono), en el mismo repositorio que Mi plata.
   Usa la misma lógica ya probada de Mi plata (nucleo: divisas, ruta, peajes, alojamiento; ia: Gemini y Poe)
   sin copiarla: se compila desde las carpetas de la app. Las pantallas son propias. */

// Número de versión: en GitHub Actions sale del número de ejecución (igual que Mi plata)
val numero = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.miplata.vacaciones"
    // Compose nuevo pide compilar contra Android 17 "37.1" (no cambia cómo se comporta la app: eso es targetSdk)
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.miplata.vacaciones"
        minSdk = 26
        targetSdk = 35
        versionCode = numero
        versionName = "1.0.$numero"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // La misma clave fija que Mi plata: así cada APK nuevo se instala encima, y las dos apps pueden compartir datos entre ellas
    val rutaClave = System.getenv("MIPLATA_KEYSTORE")
    val contrasena = System.getenv("MIPLATA_CLAVE")
    val hayClaveFija = !rutaClave.isNullOrEmpty() && !contrasena.isNullOrEmpty()
    signingConfigs {
        if (hayClaveFija) create("fija") {
            storeFile = file(rutaClave!!)
            storePassword = contrasena
            keyAlias = "miplata"
            keyPassword = contrasena
        }
    }

    buildTypes {
        val firma = if (hayClaveFija) signingConfigs.getByName("fija") else signingConfigs.getByName("debug")
        getByName("release") {
            isMinifyEnabled = false   // R8 rompió Mi plata una vez: no se prende sin probarlo con cuidado
            signingConfig = firma
        }
        getByName("debug") { signingConfig = firma }
    }

    // Con el Kotlin incluido de AGP 9, las carpetas extra de Kotlin van en "kotlin" (en "java" no las compila)
    sourceSets["main"].kotlin.srcDirs(
        "../app/src/main/java/com/miplata/kotlin/nucleo",
        "../app/src/main/java/com/miplata/kotlin/ia",
    )

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")      // la IA (Gemini en vivo) la usa
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    // 🗺️ El mapa con calles (OpenStreetMap por OpenFreeMap, gratis y sin clave), con mapas guardados para usar sin señal
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    // 📷 Cámara conversora: CameraX + el lector de texto de Google ADENTRO de la app (anda sin internet)
    val camara = "1.7.0"
    implementation("androidx.camera:camera-camera2:$camara")
    implementation("androidx.camera:camera-lifecycle:$camara")
    implementation("androidx.camera:camera-view:$camara")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // 🔄 Cotizaciones una vez por día con wifi, en segundo plano
    implementation("androidx.work:work-runtime:2.12.0")
    // 👫 Viajar de a dos: Firebase gratis (plan Spark). Firestore guarda en el teléfono y manda solo cuando hay señal.
    // BoM 35.3.0 (9/12/2026, firebase.google.com/support/release-notes/android): firestore 27.3.0, auth 25.0.0, minSdk 24.
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
}
