// Versionen zentral; vor dem ersten Release auf die aktuellen stabilen Versionen heben.
plugins {
    kotlin("multiplatform") version "2.2.0" apply false
    kotlin("jvm") version "2.2.0" apply false
}

// Wahlweise Build-Ausgabe ausserhalb des Projekts, z. B. wenn der Projektordner von OneDrive o. Ä.
// synchronisiert wird (gesperrte Dateien):  ./gradlew -Paccidetect.buildRoot=C:/accidetect-build …
providers.gradleProperty("accidetect.buildRoot").orNull?.let { root ->
    allprojects { layout.buildDirectory.set(file("$root/${project.name}")) }
}
