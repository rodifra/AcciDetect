# AcciDetect

Open, platform-independent core for **detecting paragliding accidents** – including those without a hard impact, such as a tree landing. Android and iOS apps embed the core and alert the stored emergency contacts when it matters.

> **Status: draft (v0.1).** The default values are first assumptions and have not yet been validated with flight data. Not suitable for use in flight. Please read the [disclaimer](DISCLAIMER.md).

## Principles

- **The smartphone alone is enough.** Barometer and vario improve detection but are not required. Traffic data (FLARM, FANET, OGN) are a possible future extension.
- **Better one check-back too many than a missed accident.** Walking, running or flying ends every suspicion.
- **Every decision can be explained.** Every event contains a reason with the measured value and the threshold.
- **Everything is configurable.** Parameters live in simple, readable text files.
- **The core decides, the app acts.** The core accesses no sensors, no network and no clock. The project has no running costs.

Background and concept: [docs/01_Research_and_Ideas.md](docs/01_Research_and_Ideas.md) · [docs/02_Concept.md](docs/02_Concept.md)

## Collaboration with the Paragliding Safety Framework

AcciDetect works together with the **[Paragliding Safety Framework](https://github.com/p-a-w/paragliding-safety-framework)** by [@p-a-w](https://github.com/p-a-w). The framework defines open contracts for the input (I1) and the judgement (I2) of a safety analysis and evaluates live-tracking data on the server and device data on the phone. AcciDetect runs on the phone with dense sensor data and adds the check-back and the alarm.

The two projects stay in separate repositories for now and use the same terms: the levels are called `normal`, `watch` and `critical_suspect` in both, a pilot's own statement is `imok`. How the parts fit, the terminology and what is planned together: **[docs/Paragliding_Safety_Framework.md](docs/Paragliding_Safety_Framework.md)**.

## Integrate it into your Android app

Three ready-made stages on Maven Central, each integrated with one line. Each stage brings along the ones below it.

| Stage | The library does | Your app does | Add to `build.gradle.kts` |
|---|---|---|---|
| 1 Detect | reads the sensors, detects flight, landing and a suspected accident (`NORMAL`, `WATCH`, `CRITICAL_SUSPECT`) | asks the pilot, informs somebody | `implementation("io.github.rodifra:accidetect-android:0.1.0-alpha2")` |
| 2 Ask | also "Are you OK?" with countdown and siren, also on the lock screen | informs somebody if nobody answers | `implementation("io.github.rodifra:accidetect-android-ask:0.1.0-alpha2")` |
| **3 Alert** (recommended) | also the emergency contacts one after another, ready-made texts (de/fr/en), all-clear | sends the ready-made messages | `implementation("io.github.rodifra:accidetect-android-alert:0.1.0-alpha2")` |

```kotlin
val safety = AcciDetectAlert.start(context, pilotName, contacts) { message ->
    mySender.send(message.contact.address, message.text, onSuccess = { message.delivered() })
}
safety.stop()   // ending by hand means "I'm OK"
```

Try it on the ground with `simulate = true`. Which stage fits, what happens when, the foreground service and Google Play: **[docs/Integration.md](docs/Integration.md)**. A complete example app: [android-sample/](android-sample). Preview version, not yet tested on real phones or in flight.

**Installing and testing the Android test app:** [docs/Install_and_Test.md](docs/Install_and_Test.md)

## Implementation status

| Scenario | Status |
|---|---|
| E1 Hard impact, no movement afterwards | implemented (first version) |
| N1 No movement for a long time after the flight (safety net) | implemented (first version) |
| All-clear through walking, running, flying, "OK", "End flight" | implemented (first version) |
| Escalation: waiting time → check-back → siren → contacts one after another → delivered/confirmed | implemented |
| Sensor detection and capability overview (minimum GNSS + motion sensor, concept 2.1) | implemented |
| M1 Touchdown behaviour (barometer): amplifies or attenuates | implemented (first version) |
| F1 Uncontrolled flight without recovery, E5 launch accident, E6 tumble or fall at the landing | implemented (first version) |
| Base version with GNSS only: E7 strong sink before the end of flight, C4 all-clear by walking 40 m away from the landing point | implemented (first version) |
| Integration stages 1–3 for Android (detect, ask, alert) | implemented (first version, not yet tested on real phones) |
| F2–F4, E2–E4, M2, N2, H1, H2 | planned – see concept, sections 2.1 and 4 |

## Structure

```
core/            Kotlin Multiplatform core (JVM for Android, framework for iOS)
  model/         Samples, profile, events, inputs
  params/        Parameters with default values and text format
  motion/        Impact and step detection
  flight/        Flight phase (take-off, end of flight), vario
  capabilities/  Module catalogue, sensor detection, capability overview
  scenarios/     Modules at the end of flight (E1, M1) and how they are combined
  escalation/    State machine of the escalation levels
  report/        Plain text and JSON lines for display and tracking
  sim/           Synthetic flights for tests and demos (selectable sensors)
  simple/        Integration stage 1: one simple result
android-library/ Android library for integration stage 1 (reads the sensors)
android-ask/     Stage 2: "Are you OK?" screen, countdown, siren
android-alert/   Stage 3: contacts one after another, ready-made messages
android-sample/  Example app for docs/Integration.md (stage 3 with a foreground service)
tools-replay/    Command-line tool: replay logs, show events with reasons
tools-tracker/   Test tracking: server with web view (map, level, history with reasons)
tracking-server/ PHP version of the test tracking for ordinary web hosting
android-testapp/ Android test app (separate Gradle build, needs the Android SDK)
params/          Example parameter files
data/            Notes on flight data (accident recordings are never committed)
docs/            Research, concept, installation and hosting
website/         Project website (generated from website-src/)
```

Code, comments and documentation are in English. Some enum values and keys of the data formats are German (e.g. `RUECKFRAGE`, `GLEITSCHIRM`, `geraet`); they are part of the interface and stay unchanged so that existing logs, apps and servers remain compatible.

## Build and test

Requirements: JDK 17 or newer (tested with Temurin 21). The included wrapper downloads Gradle itself. The iOS targets need macOS with Xcode.

```bash
./gradlew :core:jvmTest                  # tests (on Windows: .\gradlew.bat)
./gradlew :tools-replay:run --args="--demo"
./gradlew :tools-replay:run --args="--demo-walk --with-baro"
./gradlew :tools-replay:run --args="--scenarios"
./gradlew :tools-replay:run --args="--sensors"
./gradlew :tools-replay:run --args="--params-list"
./gradlew :tools-tracker:run --args="--port 8080 --token secret"
./gradlew -p android-testapp testDebugUnitTest    # tests of the Android libraries
./gradlew -p android-testapp :app:assembleDebug   # APK in android-testapp/app/build/outputs/apk/debug
./gradlew :core:linkReleaseFrameworkIosArm64   # macOS only
```

If the project folder lives in OneDrive or similar, locked files can disturb the build. Move the build output elsewhere: `./gradlew "-Paccidetect.buildRoot=C:/accidetect-build" …`

### Test with a phone and tracking

1. During tracking the app sends to the project's hosted test tracking `https://accidetect.zagboom.ch/tracking`, where a shared map shows everyone who is tracking, and uploads the recording after the flight. It explains this before the first start and only tracks with the pilot's agreement. You can also start your own tracker: `accidetect-tracker --port 8080`.
2. Install the APK on the phone. It creates a random device ID, the key to the details of this phone; contacts get it with the link in the alarm SMS. No token is needed.
3. First check the whole chain on the ground with "Simulation: impact" and "Simulation: walking" (flight 10× faster, then real time).
4. In flight: every flight is recorded as an IGC file with acceleration data ([docs/IGC_Format.md](docs/IGC_Format.md)). "Save last IGC file…" saves a copy; `tools-replay` can replay it.

With tracking on, the app buffers without network and sends later. As soon as a contact is entered, every alarm is really sent as SMS, also in a simulation; the SMS are marked as TEST. Step-by-step instructions: [docs/Install_and_Test.md](docs/Install_and_Test.md).

## Integration

**The short way (Android):** see [Integrate it into your Android app](#integrate-it-into-your-android-app) above and [docs/Integration.md](docs/Integration.md).

The following shows the full core (stage 4), where the app takes care of sensors, display and alerting.

**Android (Kotlin)** – the JVM part of the core is pure Kotlin and runs directly in Android apps:

```kotlin
val detector = AcciDetect(
    profile = PilotProfile(Discipline.GLEITSCHIRM, PhonePlacement.COCKPIT, contactCount = 2),
    params = ParameterSet.parse(paramText),
) { event ->
    when (event) {
        is DetectionEvent.AskPilot -> showAreYouOk(event.deadlineMs, event.reasons)
        is DetectionEvent.Siren -> playSirenAtFullVolume()
        is DetectionEvent.Alarm -> sendAlarm(event.contactIndex, event.position, event.reasons)
        is DetectionEvent.AlarmDelivered -> stopSirenAndReassure()
        is DetectionEvent.AllClear -> { stopEverything(); if (event.revokeAlarm) informContacts() }
        else -> Unit
    }
}

// Pass on samples from sensors, GNSS and connected devices:
detector.onSample(ImuSample(tMs, ax, ay, az, gx, gy, gz))
detector.onSample(GnssSample(tMs, lat, lon, alt, speed, verticalSpeed, accuracy))
// Report inputs and results back:
detector.onUserAction(UserAction.ImOk)
detector.onActionResult(ActionResult.AlarmDelivered(0))
```

**iOS (Swift)** – through the framework `AcciDetectCore`; the Kotlin classes appear with Swift names (e.g. `DetectionEventAskPilot`).

Important notes for apps:
- The core is not thread-safe; make all calls from the same thread.
- On iOS, full volume requires the *Critical Alerts* entitlement (to be requested from Apple).
- Background operation and delivery of the alarms are the app's responsibility.

## Get involved

See [CONTRIBUTING.md](CONTRIBUTING.md). Especially welcome: flight recordings with a high sample rate (including reserve throws from safety training), experience with sensor fusion and feedback from pilots on the scenarios.

## Licence and liability

[MPL-2.0](LICENSE). Changes to the core must be disclosed; apps that embed it may stay closed source.

AcciDetect is a non-commercial project, a supplementary aid and no substitute for emergency calls or emergency devices. Use at your own risk, without any guarantee that accidents are detected or false alarms avoided. Details: [DISCLAIMER.md](DISCLAIMER.md).
