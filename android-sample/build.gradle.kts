// Example app for docs/Integration.md: stage 3 with a foreground service, the smallest complete integration.
// Built as part of the build in android-testapp/:  ./gradlew -p android-testapp :sample:assembleDebug
// Your app uses the published library instead of the project:
//   implementation("io.github.rodifra:accidetect-android-alert:0.1.0-alpha1")
plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "org.accidetect.sample"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.accidetect.sample"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":accidetect-android-alert"))
}
