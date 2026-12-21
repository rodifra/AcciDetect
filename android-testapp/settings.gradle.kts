// Android test app. Separate Gradle build so the core can still be built without the Android SDK.
// Build from the project folder:  ./gradlew -p android-testapp :app:assembleDebug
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
// The core is built directly from its source folder.
include(":core")
project(":core").projectDir = file("../core")
// Android library (integration stage 1); the test app uses its sensor code.
include(":accidetect-android")
project(":accidetect-android").projectDir = file("../android-library")
