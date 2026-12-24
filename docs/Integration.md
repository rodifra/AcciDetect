# Integrating AcciDetect into an app

The detection is the same at every stage. The stages differ only in how much the app has to do itself.

| Stage | The library does | The app has to | The one line (`implementation(…)`) |
|---|---|---|---|
| 1 Detect | read the sensors, detect flights and suspected accidents, end the suspicion when the pilot walks, runs or flies | start, stop, react to the result | `"io.github.rodifra:accidetect-android:<version>"` |
| 2 Ask | also a ready-made "Are you OK?" screen with countdown and siren | inform somebody if nobody answers | `"io.github.rodifra:accidetect-android-ask:<version>"` |
| 3 Alert | also the order of the contacts, ready-made messages, all-clear | send the messages, manage the contacts | `"io.github.rodifra:accidetect-android-alert:<version>"` |
| 4 Full core | evaluation only | sensors, display, alerting | `"io.github.rodifra:accidetect-core:<version>"` |

Each line is sufficient on its own; it brings along everything it needs. Stages 1 to 3 are for Android and have been checked with automated tests, but **not yet on real phones or in flight**.

The libraries are on **Maven Central**. The current version is the preview `0.1.0-alpha1`; `mavenCentral()` is already in the repositories of every new Android project:

```kotlin
dependencies {
    implementation("io.github.rodifra:accidetect-android-alert:0.1.0-alpha1")
}
```

Versions and changes: [Maven Central](https://central.sonatype.com/namespace/io.github.rodifra). To try changes of your own before a release, build them with `./gradlew -p android-testapp publishToMavenLocal`, add `mavenLocal()` to the repositories and use the version `0.1.0-SNAPSHOT`. See [Publishing.md](Publishing.md).

> The default values have not been validated with flight data. Do not present the result to pilots as a safety function yet. See the [disclaimer](../DISCLAIMER.md).

## Stage 1 on Android

Requirements: Android 8.0 (API 26), Kotlin or Java 17.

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

## Stage 2 on Android

```kotlin
val safety = AcciDetectAsk.start(context) { result ->
    when (result.outcome) {
        AskOutcome.HELP_NEEDED -> { informSomebody(result.position); result.helpInformed() }
        AskOutcome.ALL_CLEAR -> if (result.revoke) informThatAllIsWell()
        AskOutcome.ASKING -> Unit   // for information; the library shows the screen itself
    }
}
```

What happens: the screen "Are you OK?" appears with a 60 s countdown, also on the lock screen. For the last 20 s the siren sounds. Without an answer, or with "Help!", `HELP_NEEDED` follows. The siren goes on until the app calls `helpInformed()`, so call it only when the message has really gone out.

- **Texts and colours** are ready in German, French and English in the language of the phone. To adapt them: `AskStyle(texts = AskTexts.forLanguage("de").copy(ok = "Mir geht's gut"), ok = Color.BLUE)`.
- **Permissions:** `AcciDetectAsk.missingPermissions(context)` lists what is missing: precise location, notifications (Android 13+) and the right to show the screen on the lock screen (Android 14+, granted in the system settings). Without the last one a banner with the buttons appears instead.
- **Google Play:** the library declares `USE_FULL_SCREEN_INTENT`, which has to be declared in the Play Console. Apps that do not want it can remove it from their manifest with `tools:node="remove"`.
- Also available: `imOk()`, `needHelp()` (for a help button in the app), `endFlight()`, `stop()` (ending by hand always means "I'm OK": during a check-back or alarm you get one last `ALL_CLEAR`, with `revoke` if help was informed), and the results of stage 1 with the parameter `onStatus`. Use `onStatus` to show when sensors are missing.

## Stage 3 on Android

```kotlin
val contacts = listOf(AlertContact("Anna", "+41 …", "de"), AlertContact("Luc", "+33 …", "fr"))

val safety = AcciDetectAlert.start(context, pilotName, contacts) { message ->
    mySender.send(message.contact.address, message.text, onSuccess = { message.delivered() })
}

safety.contactConfirmed(0)   // the first contact looks after it
```

- The contacts are alerted one after another, 180 s apart, until `contactConfirmed(…)` is called.
- `message.text` is ready to send in the contact's language (de, fr, en) with position and what3words link. With `confirmLink`, a personal confirmation link per contact is added.
- **Sending long SMS:** on some phones `SmsManager.divideMessage()` aborts with a `SecurityException` ("getGroupIdLevel1") for texts longer than one SMS, unless the app may read the phone state. Divide the text yourself, as `SmsSender.split` in the test app does.
- **The app sends the messages itself**, because only it knows a suitable way. This also saves apps the SMS permission, which Google Play only grants in exceptional cases.
- If a message could not be sent, do not call `delivered()`: the siren goes on and the next contact follows.
- If the pilot turns out to be fine, everybody who has been alerted receives a message with `kind == ALL_CLEAR`. `stop()` counts as "I'm OK": ending monitoring by hand during an alarm also sends the all-clear.
- At least one contact is required. For pilots without contacts, use stage 2.

The requirements of stages 1 and 2 (permissions, foreground service) also apply here. If Android ends the app, a running check-back or alarm is lost.

## Stage 4: full core

See the section "Integration" in the [README](../README.md). On Android, `PhoneSensors` from `accidetect-android` can take over reading the sensors; the test app works this way.

## iOS

Stages 1 to 3 do not exist for iOS yet. The core contains `SimpleDetector`, but the part that reads the iPhone's sensors is missing, and the framework has not been tested on a device.
