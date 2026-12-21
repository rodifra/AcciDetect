import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.vanniktech.maven.publish")
}

kotlin {
    // JVM target: usable directly in Android apps (pure Kotlin, no Android dependencies).
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iOS targets: produce the framework "AcciDetectCore" for Swift (build on macOS only).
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

apply(from = "../gradle/publishing.gradle")
extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
    coordinates(artifactId = "accidetect-core")
    pom {
        name.set("AcciDetect core")
        description.set("Platform-independent detection of paragliding accidents, without dependencies.")
    }
}
