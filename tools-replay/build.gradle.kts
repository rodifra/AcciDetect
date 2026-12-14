plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":core"))
}

application {
    mainClass.set("org.accidetect.replay.MainKt")
    applicationName = "accidetect-replay"
}
