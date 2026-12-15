/* 🏖️ Mis vacaciones se construye APARTE de Mi plata (su propio Gradle y sus propias versiones).
   Así puede usar lo último (AGP 9, Kotlin 2.5, Compose 2026) sin arriesgar a Mis cosas,
   que sigue con las versiones probadas. Las cuentas compartidas (nucleo, ia) se leen de ../app. */
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "vacaciones"
