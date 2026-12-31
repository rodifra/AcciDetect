# Integrating AcciDetect into an app

AcciDetect detects suspected accidents after a paragliding flight with the phone's own sensors. For Android there are three ready-made stages; each is integrated with one line and brings along the stages below it.

> The default values have not been validated with flight data, and the libraries have not been tested on real phones or in flight yet. Do not present the result to pilots as a safety function yet. See the [disclaimer](../DISCLAIMER.md).

## Contents

1. [Which stage?](#which-stage)
2. [What happens when](#what-happens-when)
3. [Quick start](#quick-start) (stage 3, with a foreground service)
4. [Stage 1: detect](#stage-1-detect)
5. [Stage 2: ask](#stage-2-ask)
6. [Stage 3: alert](#stage-3-alert)
7. [What every stage needs](#what-every-stage-needs)
8. [Testing on the ground](#testing-on-the-ground)
9. [Google Play](#google-play)
10. [Questions](#questions)
11. [Stage 4: full core, iOS](#stage-4-full-core)

## Which stage?

| Stage | The library does | Your app does | The one line |
|---|---|---|---|
| **1 Detect** | reads the sensors, detects take-off, landing and a suspected accident; walking, running or flying ends the suspicion | reacts to the suspicion: asks the pilot, informs somebody | `implementation("io.github.rodifra:accidetect-android:0.1.0-alpha2")` |
| **2 Ask** | also shows "Are you OK?" with countdown and siren, also on the lock screen | informs somebody if nobody answers | `implementation("io.github.rodifra:accidetect-android-ask:0.1.0-alpha2")` |
| **3 Alert** (recommended) | also alerts the emergency contacts one after another, with ready-made texts in German, French and English, and sends the all-clear | sends the ready-made messages (own server, SMS, messenger …) | `implementation("io.github.rodifra:accidetect-android-alert:0.1.0-alpha2")` |

Three questions lead to the right stage:

1. **Does your app already ask the pilot after a suspected accident?** Yes → stage 1.
2. **Does your app know the pilot's emergency contacts?** No → stage 2: your app decides whom it informs (e.g. its own emergency service).
3. Otherwise → **stage 3**. It fits most flight apps.

`mavenCentral()` is already in the repositories of every new Android project. Requirements: Android 8.0 (API 26), Kotlin or Java 17. Versions: [Maven Central](https://central.sonatype.com/namespace/io.github.rodifra).

## What happens when

The times are the default values of the core; every value can be changed with a `ParameterSet` (see "Edit parameters" in the test app).

```mermaid
flowchart LR
    F[Flight] --> L[End of flight]
    L -->|walking, running, flying| OK[All clear]
    L -->|"no movement: 90 s with a suspicion,<br/>120 s elevated, 300 s otherwise"| A["Are you OK?<br/>60 s countdown"]
    A -->|"I'm OK"| OK
    A -->|last 20 s| S[Siren]
    S -->|"no answer or Help!"| C1[Contact 1]
    C1 -->|"180 s without confirmation"| C2[Contact 2, 3 …]
    C1 -->|confirmed| D[Contact looks after it]
    C2 -->|confirmed| D
```

| Step | Stage 1 | Stage 2 | Stage 3 |
|---|---|---|---|
| Detect flight, end of flight, suspicion | library | library | library |
| Ask "Are you OK?", siren | **your app** | library | library |
| Inform somebody | **your app** | **your app** (`HELP_NEEDED`) | library: order and texts; **your app** sends |
| All-clear to those informed | **your app** | **your app** (`revoke`) | library: texts; **your app** sends |

## Quick start

The smallest complete integration is in [`android-sample/`](../android-sample): stage 3 in a foreground service, with the permission requests. It is built and checked together with the libraries, so it stays correct. The essentials:

**1. Gradle** (`app/build.gradle.kts`):

```kotlin
dependencies {
    implementation("io.github.rodifra:accidetect-android-alert:0.1.0-alpha2")
}
```

**2. Manifest:** the library brings location, notifications and the check-back screen. Your app adds its foreground service:

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<!-- From Android 14 on, a service of type "location" needs a location permission in the app's own manifest. -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />

<application>
    <service android:name=".FlightService" android:exported="false" android:foregroundServiceType="location" />
</application>
```

**3. Service:** start the library together with the foreground service and stop it with it:

```kotlin
class FlightService : Service() {
    private var safety: AcciDetectAlert? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)   // API 29+; see the sample
        safety = safety ?: AcciDetectAlert.start(this, pilotName, contacts) { message ->
            mySender.send(message.contact.address, message.text, onSuccess = { message.delivered() })
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        safety?.stop()   // ending by hand means "I'm OK": alerted contacts receive the all-clear
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
```

**4. Permissions** before starting the service: `AcciDetectAlert.missingPermissions(context)` lists what is missing. Request location and notifications as usual; `USE_FULL_SCREEN_INTENT` (Android 14+) is granted in the system settings (`Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`).

**5. Try it on the ground** with `simulate = true`, see [Testing on the ground](#testing-on-the-ground).

## Stage 1: detect

```kotlin
val safety = AcciDetectMonitor.start(context) { result ->
    if (result.level == SafetyLevel.CRITICAL_SUSPECT) {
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
| `NORMAL` | no suspicion | nothing |
| `WATCH` | The flight has ended and the pilot has not walked yet. Normal after every landing. | nothing |
| `CRITICAL_SUSPECT` | The pilot has not moved as expected. An accident is possible. | Somebody has to look at it. |

`result` also contains the time, the last known position, `flying` and the `reasons` in plain English.

The level names follow the [Paragliding Safety Framework](https://github.com/p-a-w/paragliding-safety-framework) (I2 `level`), see [Paragliding_Safety_Framework.md](Paragliding_Safety_Framework.md). Up to version 0.1.0-alpha1 they were called `OK` and `SUSPECTED`.

**Stage 1 alerts nobody.** `CRITICAL_SUSPECT` is a suspicion, not an established accident. It stays until the pilot walks, runs or flies, or until the app calls `imOk()` or `endFlight()`.

Apps that already read the sensors themselves can use `SimpleDetector` from the core directly: the same result, but the app passes in the samples.

**From Java** (compiled in [`android-sample/…/JavaUsage.java`](../android-sample/src/main/java/org/accidetect/sample/JavaUsage.java)):

```java
AcciDetectMonitor safety = AcciDetectMonitor.start(context, result -> {
    if (result.getLevel() == SafetyLevel.CRITICAL_SUSPECT) {
        informSomebody(result.getPosition());
    }
    return Unit.INSTANCE;
});
```

## Stage 2: ask

```kotlin
val safety = AcciDetectAsk.start(context) { result ->
    when (result.outcome) {
        AskOutcome.HELP_NEEDED -> { informSomebody(result.position); result.helpInformed() }
        AskOutcome.ALL_CLEAR -> if (result.revoke) informThatAllIsWell()
        AskOutcome.ASKING -> Unit   // for information; the library shows the screen itself
    }
}
```

The screen "Are you OK?" appears with a 60 s countdown, also on the lock screen. For the last 20 s the siren sounds. Without an answer, or with "Help!", `HELP_NEEDED` follows. The siren goes on until the app calls `helpInformed()`, so call it only when the message has really gone out.

| Call | Effect |
|---|---|
| `imOk()` | same as the button "I'm OK" |
| `needHelp()` | for a help button in your app: alarm without waiting |
| `endFlight()` | the pilot has ended the flight in the app: no check-back for this flight |
| `stop()` | ends everything; during a check-back or alarm you get one last `ALL_CLEAR`, with `revoke` if help was informed |
| `onStatus = { … }` (parameter) | the results of stage 1, e.g. to show missing sensors |

**Texts and colours** are ready in German, French and English, in the language of the phone. To adapt them: `AskStyle(texts = AskTexts.forLanguage("de").copy(ok = "Mir geht's gut"), ok = Color.BLUE)`.

## Stage 3: alert

```kotlin
val contacts = listOf(AlertContact("Anna", "+41 …", "de"), AlertContact("Luc", "+33 …", "fr"))

val safety = AcciDetectAlert.start(context, pilotName, contacts) { message ->
    mySender.send(message.contact.address, message.text, onSuccess = { message.delivered() })
}

safety.contactConfirmed(0)   // the first contact looks after it
```

- The contacts are alerted one after another, 180 s apart, until `contactConfirmed(…)` is called.
- `message.text` is ready to send in the contact's language (de, fr, otherwise en) with position and what3words link. With the parameter `confirmLink = { index -> … }`, a personal confirmation link per contact is added.
- **Your app sends the messages**, because only it knows a suitable way. This also saves your app the SMS permission, which Google Play only grants in exceptional cases.
- If a message could not be sent, do not call `delivered()`: the siren goes on and the next contact follows.
- If the pilot turns out to be fine, everybody who has been alerted receives a message with `kind == ALL_CLEAR`. `stop()` counts as "I'm OK".
- At least one contact is required. For pilots without contacts, use stage 2.
- **Sending long SMS:** on some phones `SmsManager.divideMessage()` aborts with a `SecurityException` ("getGroupIdLevel1") for texts longer than one SMS, unless the app may read the phone state. Divide the text yourself, as `SmsSender.split` in the test app does.

`imOk()`, `needHelp()`, `endFlight()`, `stop()` and `onStatus` work as in stage 2.

## What every stage needs

- **Location permission (precise):** your app asks for it. The library notices by itself when it is granted; until then the level is `NOT_READY`.
- **Notifications (Android 13+):** needed for the check-back of stages 2 and 3.
- **Screen off:** Android only delivers positions in the background while a foreground service of type `location` is running, see the [Quick start](#quick-start). Tracking apps usually have one already; start and stop the library together with it.
- **Battery:** where the phone allows it, the library receives the motion data in batches every 2 s from wake-up sensors and lets the processor sleep in between; otherwise it keeps the processor awake. The gyroscope only runs in flight (spirals, SAT). The accelerometer stays at 50 Hz, because impacts, take-off runs and steps need it. Always call `stop()`.
- **Base version (GPS only):** `gpsOnly = true` (all stages) leaves the motion sensors off and uses the least battery; no wake lock is needed. The core then detects flight, landing and a strong sink before the end of flight. Instead of steps, walking 40 m away from the landing point gives the all-clear. Impacts and steps are not detected, so after most landings the check-back comes after 5 min unless the pilot walks away or your app calls `endFlight()`. Stage 1 reports `NORMAL` with the note "Base version" in `reasons`.
- **Sharing GNSS:** if your app tracks anyway, pass its locations with `addLocation(location)` (all stages). As long as they arrive at least every 10 s, the library's own GNSS pauses; it starts again by itself when they stop.
- **Discipline:** `discipline = Discipline.SPEEDFLYING` (or `TANDEM`, `HIKE_AND_FLY`, `HAENGEGLEITER`, `MOTORSCHIRM`) selects the profile; the default is `GLEITSCHIRM` (paraglider).

## Testing on the ground

Every stage has the parameter `simulate = true`: instead of the sensors it plays a synthetic flight with an impact, ten times faster up to the end of flight and then in real time. The check-back appears about 90 s after the simulated landing; lock the phone beforehand to see it on the lock screen.

**In stage 3 the messages are passed on for real**: use test contacts or mark the texts as a test in your sender.

The [test app](Install_and_Test.md) shows every step in the history and on a live map; "Try library: stage 3" runs exactly what an integrating app experiences.

## Google Play

- Stages 2 and 3 declare `USE_FULL_SCREEN_INTENT`, which has to be declared in the Play Console (alarm-type use). Apps that do not want it can remove it from their manifest with `tools:node="remove"`; a banner with the buttons then appears instead of the full screen.
- The foreground service of type `location` has to be declared in the Play Console, with a description and a short video of the function.
- The location is used in the background: describe it in the data safety section.

## Questions

**What if Android ends the app?** A running check-back or alarm is lost. A foreground service makes this unlikely; some manufacturers stop apps anyway, so ask pilots to exempt the app from battery optimisation.

**Why does the library not send SMS itself?** Google Play grants the SMS permission only in exceptional cases, and many apps have better ways (their own server, push). The texts are ready; your app only sends them.

**Does it work without mobile coverage?** The detection and the check-back work offline. Whether a message gets through depends on your way of sending.

**Can I change the times?** Yes, with a `ParameterSet`. The defaults are first assumptions, see the [concept](02_Concept.md).

**Does it cost anything?** No. The libraries are open source under the [MPL-2.0](../LICENSE); whoever distributes changed library files publishes those changes; your own app code stays yours.

## Stage 4: full core

The app takes care of sensors, display and alerting and uses the core directly: `implementation("io.github.rodifra:accidetect-core:0.1.0-alpha2")`. See the section "Integration" in the [README](../README.md). On Android, `PhoneSensors` from `accidetect-android` can take over reading the sensors; the test app works this way.

## iOS

Stages 1 to 3 do not exist for iOS yet. The core contains `SimpleDetector`, but the part that reads the iPhone's sensors is missing, and the framework has not been tested on a device.
