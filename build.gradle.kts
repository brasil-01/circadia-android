// Top-level build file — Circadia
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}

// Intermediários em FS local (evita I/O lento do volume remoto em CI/sandbox)
allprojects {
    layout.buildDirectory = file("/var/tmp/circadia-build/${project.name}")
}

