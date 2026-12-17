// Top-level build file — Circadia
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}

// Override opcional de diretório de build (usado só em ambientes com FS lento):
//   ./gradlew assembleDebug -PcircadiaBuildDir=/var/tmp/circadia-build
val customBuildDir: String? = providers.gradleProperty("circadiaBuildDir").orNull
if (customBuildDir != null) {
    allprojects {
        layout.buildDirectory = file("$customBuildDir/${project.name}")
    }
}

