# Integrating AcciDetect into an app

The detection is the same at every stage. The stages differ only in how much the app has to do itself.

| Stage | The library does | The app has to | Status |
|---|---|---|---|
| 1 Detect | read the sensors, detect flights and suspected accidents, end the suspicion when the pilot walks, runs or flies | start, stop, react to the result | Android: first version, not yet tested in flight |
| 2 Ask | also a ready-made "Are you OK?" screen with countdown and siren | adapt texts and colours | planned |
| 3 Alert | also the order of the contacts and their confirmation | send the messages, manage the contacts | planned |
| 4 Full core | evaluation only | sensors, display, alerting | available (Android/JVM; iOS framework untested) |

> The default values have not been validated with flight data. Do not present the result to pilots as a safety function yet. See the [disclaimer](../DISCLAIMER.md).

## Stage 1 on Android

Requirements: Android 8.0 (API 26), Kotlin or Java 17.

```kotlin
implementation("io.github.rodifra:accidetect-android:0.1.0-SNAPSHOT")
```

The library is **not published yet**; for now, build it locally with `./gradlew -p android-testapp publishToMavenLocal` and add `mavenLocal()` to the repositories of your app. See [Publishing.md](Publishing.md).

```kotlin
val safety = AcciDetectMonitor.start(context) { result ->
    if (result.level == SafetyLevel.SUSPECTED) {
        // ask the pilot, show it on the live tracking, inform somebody …
    }
}

safety.imOk()       // the pilot says that everything is fine
safety.endFlight()  // the pilot has ended the flight in the app
safety.stop()
```

The callback runs on the main thread whenever the level or `flying` changes:

| Level | Meaning | What to do |
|---|---|---|
| `NOT_READY` | GNSS or motion data is missing, nothing can be detected. `reasons` says what is missing. | Show it to the pilot. Never show it as "everything fine". |
| `OK` | no suspicion | nothing |
| `WATCH` | The flight has ended and the pilot has not walked yet. Normal after every landing. | nothing |
| `SUSPECTED` | The pilot has not moved as expected. An accident is possible. | Somebody has to look at it. |

`result` also contains the time, the last known position, `flying` and the `reasons` in plain English.

**The library alerts nobody.** `SUSPECTED` is a suspicion, not an established accident. It stays until the pilot walks, runs or flies, or until the app calls `imOk()` or `endFlight()`.

What remains the app's responsibility:

- **Location permission:** the app has to ask for the precise location. The library notices by itself when it is granted.
- **Screen off:** Android only delivers positions in the background while a foreground service of type `location` is running. Tracking apps usually have one; start and stop the library together with it.
- **Battery:** the library keeps the processor awake while it runs. Always call `stop()`.

**Trying it on the ground:** `AcciDetectMonitor.start(context, simulate = true) { … }` plays a synthetic flight with an impact, ten times faster up to the end of flight and then in real time.

Apps that already read the sensors themselves can use `SimpleDetector` from the core directly: the same result, but the app passes in the samples.

## Stage 4: full core

See the section "Integration" in the [README](../README.md). On Android, `PhoneSensors` from `accidetect-android` can take over reading the sensors; the test app works this way.

## iOS

There is no stage 1 for iOS yet. The core contains `SimpleDetector`, but the part that reads the iPhone's sensors is missing, and the framework has not been tested on a device.
