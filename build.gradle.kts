// Versions in one place; raise to the current stable versions before the first release.
plugins {
    kotlin("multiplatform") version "2.2.0" apply false
    kotlin("jvm") version "2.2.0" apply false
    id("com.vanniktech.maven.publish") version "0.34.0" apply false
}

// Optionally put the build output outside the project, e.g. when the project folder is synced by
// OneDrive or similar (locked files):  ./gradlew -Paccidetect.buildRoot=C:/accidetect-build …
providers.gradleProperty("accidetect.buildRoot").orNull?.let { root ->
    allprojects { layout.buildDirectory.set(file("$root/${project.name}")) }
}
