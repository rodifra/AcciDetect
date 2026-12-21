// Integration stage 2 for Android. Built as part of the build in android-testapp/ (needs the Android SDK).
plugins {
    id("com.android.library")
    kotlin("android")
    id("com.vanniktech.maven.publish")
}

android {
    namespace = "org.accidetect.android.ask"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    testOptions { unitTests.isIncludeAndroidResources = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    // api: the types of the stages below are part of the interface.
    api(project(":accidetect-android"))
    testImplementation(kotlin("test-junit"))
    testImplementation("org.robolectric:robolectric:4.14.1")
}

apply(from = "../gradle/publishing.gradle")
extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
    // The Android plugin's own Javadoc task cannot read the sealed classes of the core.
    configure(com.vanniktech.maven.publish.AndroidSingleVariantLibrary("release", sourcesJar = true, publishJavadocJar = false))
    coordinates(artifactId = "accidetect-android-ask")
    pom {
        name.set("AcciDetect check-back for Android")
        description.set("Integration stage 2: detection plus a ready-made check-back with countdown and siren.")
    }
}

// Maven Central requires a Javadoc file; the documentation itself is in the sources and in docs/.
val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier.set("javadoc")
    from("../docs/Integration.md")
}
publishing.publications.withType<MavenPublication>().configureEach { artifact(javadocJar) }
