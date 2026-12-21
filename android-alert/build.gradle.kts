// Integration stage 3 for Android. Built as part of the build in android-testapp/ (needs the Android SDK).
plugins {
    id("com.android.library")
    kotlin("android")
    id("com.vanniktech.maven.publish")
}

android {
    namespace = "org.accidetect.android.alert"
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
    api(project(":accidetect-android-ask"))
    testImplementation(kotlin("test-junit"))
    testImplementation("org.robolectric:robolectric:4.14.1")
}

apply(from = "../gradle/publishing.gradle")
extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
    // The Android plugin's own Javadoc task cannot read the sealed classes of the core.
    configure(com.vanniktech.maven.publish.AndroidSingleVariantLibrary("release", sourcesJar = true, publishJavadocJar = false))
    coordinates(artifactId = "accidetect-android-alert")
    pom {
        name.set("AcciDetect alerting for Android")
        description.set("Integration stage 3: detection, check-back and alerting of contacts one after another.")
    }
}

// Maven Central requires a Javadoc file; the documentation itself is in the sources and in docs/.
val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier.set("javadoc")
    from("../docs/Integration.md")
}
publishing.publications.withType<MavenPublication>().configureEach { artifact(javadocJar) }
