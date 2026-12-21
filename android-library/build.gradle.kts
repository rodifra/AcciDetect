// Integration stage 1 for Android. Built as part of the build in android-testapp/ (needs the Android SDK).
plugins {
    id("com.android.library")
    kotlin("android")
    id("com.vanniktech.maven.publish")
}

android {
    namespace = "org.accidetect.android"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    // api: the result types come from the core.
    api(project(":core"))
}

apply(from = "../gradle/publishing.gradle")
extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
    // The Android plugin's own Javadoc task cannot read the sealed classes of the core.
    configure(com.vanniktech.maven.publish.AndroidSingleVariantLibrary("release", sourcesJar = true, publishJavadocJar = false))
    coordinates(artifactId = "accidetect-android")
    pom {
        name.set("AcciDetect for Android")
        description.set("Detects suspected paragliding accidents with the phone's sensors (integration stage 1).")
    }
}

// Maven Central requires a Javadoc file; the documentation itself is in the sources and in docs/.
val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier.set("javadoc")
    from("../docs/Integration.md")
}
publishing.publications.withType<MavenPublication>().configureEach { artifact(javadocJar) }
