// Android-Test-App. Eigener Gradle-Build, damit der Kern ohne Android-SDK baubar bleibt.
// Bauen aus dem Projektordner:  ./gradlew -p android-testapp :app:assembleDebug
pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "accidetect-testapp"

include(":app")
// Der Kern wird direkt aus dem Quellordner mitgebaut.
include(":core")
project(":core").projectDir = file("../core")
