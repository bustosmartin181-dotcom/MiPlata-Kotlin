plugins {
    id("com.android.application") version "9.5.3" apply false
    // Desde AGP 9 el Kotlin viene incluido en el plugin de Android ("built-in Kotlin")
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
}
