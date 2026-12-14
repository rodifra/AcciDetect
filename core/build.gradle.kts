import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
}

group = "org.accidetect"
version = "0.1.0-SNAPSHOT"

kotlin {
    // JVM-Ziel: direkt nutzbar in Android-Apps (reines Kotlin, keine Android-Abhängigkeiten).
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iOS-Ziele: erzeugen das Framework "AcciDetectCore" für Swift (Build nur auf macOS).
    listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "AcciDetectCore"
            isStatic = true
        }
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
