# Installing and testing the Android test app

The test app runs the AcciDetect core on an Android phone. It reads the phone's sensors, shows every decision of the core with its reasons and can send its state to a test tracking map. It exists to collect data and to check the core in practice.

> **The test app is not a safety device.** Its thresholds are first guesses and have not been validated with flight data. Never rely on it to raise an alarm, and keep your usual safety equipment and procedures. See the [disclaimer](../DISCLAIMER.md).

## 1. Requirements

- An Android phone with Android 8.0 (API 26) or newer, GNSS and an accelerometer. A gyroscope and a barometer improve detection but are not required.
- To build the app yourself: JDK 17 or newer (tested with Temurin 21) and the Android SDK (for example from Android Studio).

## 2. Get the APK

There is no Play Store release yet (preparation: [Play_Store.md](Play_Store.md)). Build the APK from the project folder:

```bash
./gradlew -p android-testapp :app:assembleDebug        # Windows: .\gradlew.bat -p android-testapp :app:assembleDebug
```

The APK is written to `android-testapp/app/build/outputs/apk/debug/app-debug.apk`. If you received the APK from someone in the project, check that it comes from a person you trust.

If the project folder lives in OneDrive or a similar folder, locked files can break the build. Move the build output elsewhere: `./gradlew "-Paccidetect.buildRoot=C:/accidetect-build" …`

## 3. Install it on the phone

Either with a USB cable and developer mode switched on:

```bash
adb install -r android-testapp/app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone (cable, cloud storage, email) and open it in a file manager. Android asks once whether this app may install unknown apps; allow it for the file manager you use. Installing a new version over an old one keeps the settings.

## 4. First start and permissions

The app has three areas, chosen at the bottom: **Tracking**, **Flights** and **Settings**. All texts are in German, French or English, as chosen under Settings → App language.

Before the first tracking the app explains what happens, and tracking only starts once you tap **"I agree"**:

- **Live on the map:** during tracking, position, flight status and events go to the project's server in Switzerland. Everyone with the map link sees you there under your display name.
- **Recording and upload:** position, motion and air pressure are recorded, also with the screen off. After the flight the recording is uploaded to the project's server, also over mobile data (about 3 MB per flight hour). It is not public and is kept for research until the end of the test phase, at most 2 years.
- **SMS in an alarm:** your name and position go to the contacts you enter.

"Data and privacy" in the settings shows the explanation again. Anyone who agreed to version 0.3 is asked again, because more data is sent now.

The app then asks for:

| Permission | Why | Required |
|---|---|---|
| Location (precise) | GNSS position, speed and altitude | yes |
| Notifications (Android 13+) | check-back, alarm and the running tracking | strongly recommended |
| SMS | alarm SMS to the test contacts | as soon as a contact is entered |

**SMS on Android 13 and newer.** Android blocks the SMS permission for apps that were not installed from the Play Store, often without showing a dialog. The app then explains the steps:

1. Tap "Open app info".
2. Top right ⋮ → "Allow restricted settings" (on Samsung possibly under "Permissions"). If the entry is missing, tap "Permissions → SMS" once; then it appears.
3. Then "Permissions → SMS → Allow".

Without this permission **no alarm SMS can be sent**; alarms then only appear on the map. The checklist on the Tracking screen says whether everything is ready.

**Battery optimisation.** Some manufacturers stop background apps aggressively. If tracking stops during a flight, exempt the app from battery optimisation in the system settings (App info → Battery → Unrestricted).

## 5. Settings

| Field | Content |
|---|---|
| Name | Appears in the alarm SMS |
| Display name on the map | How you appear on the shared map, e.g. "Kim B.". Empty: "Pilot without name". |
| App language | German, French or English: all screens, the prompts ("Are you OK?", "I'm OK", "Help!") and your map link |
| Discipline | Selects the discipline profile of the core (e.g. `GLEITSCHIRM` = paraglider) |
| Emergency contacts 1–3 and language | Test contacts, alerted one after another, each with their own language for the SMS and the map. Only use people who know about the test: **every alarm is really sent as SMS, also in a simulation.** The SMS are marked as TEST and may incur costs. |

Settings are saved automatically when you leave the settings or the app.

**Test tools** (in the settings, folded away): the simulations, "Try library: stage 3", "End flight", "Contact confirmed (test)", "Reset – start over", the tracker address, "Test connection", the device ID, "Edit parameters" and the history of the core. The tracker address is pre-filled with the project's test tracking `https://accidetect.zagboom.ch/tracking`; change it only for your own tracker (section 9). The device ID is created on installation and is the key to the details of this phone: do not pass it on. "Edit parameters" lists every parameter of the core with description, unit and default value; changes apply from the next start.

## 6. Test on the ground first

Do the first tests at home without a contact. Then no SMS is sent.

1. Under Settings → Test tools tap **"Test connection"**. The app sends one test line and says what happened. Fix any error shown before you go on (section 11).
2. Tap **"Simulation: impact"**. The app plays a synthetic flight through the whole chain: the flight runs at ten times speed, from the end of flight on in real time. Expected order:
   - end of flight with impact detected, waiting time,
   - check-back "Are you OK?" with countdown,
   - siren at full volume,
   - alarm to contact 1, then the next contacts.
   Tap "I'm OK" at any stage to give the all-clear. "Contact confirmed (test)" simulates a contact who has answered.
3. On the Tracking screen tap **"Open map"**. Before the map appears, confirm with one click that you are a person; the check runs in the browser and is remembered for 12 hours. The map shows everyone who has tracked in the last 12 hours, with their display name. The bar above the map shows at a glance whether there is an event: grey = nothing, orange = suspicion or check-back, flashing red = alarm.
4. Tap **"Simulation: walking"**. After a normal landing the simulated pilot walks away; there must be no check-back.
5. Then enter the number of a second phone as contact 1 and tap **"Test SMS to contact 1"**. The app says whether the phone has sent it and otherwise why not. The checklist on the Tracking screen must show "Alarm SMS ready". Then repeat the impact simulation and wait until the alarm (do not tap "I'm OK"). Check the SMS: it is in the contact's language and contains the coordinates, a what3words link (or the three words, if the tracker has a what3words API key) and the personal link to the live map.
6. On the second phone open the link in the alarm SMS. It opens the details of this phone, with all events and reasons. Above the map it says "You were alerted as contact 1"; tap **"I will try to reach the pilot and send help if that fails"**. The test phone checks for confirmations every 10 seconds while an alarm runs. It then shows "Contact 1 has confirmed", alerts no further contacts and sends the contact a short SMS with what to do next.

   The app deliberately does not read SMS replies: the permission to receive SMS makes Google Play Protect block apps installed from outside the Play Store.

**Trying the library.** "Try library: stage 3 (alert)" runs a simulated impact exactly as another app would experience it that integrates this library (see [Integration.md](Integration.md)). About 90 s after the simulated landing the screen "Are you OK?" appears; lock the phone beforehand to check that it also appears on the lock screen. The messages to the contacts appear in the history and are sent as SMS, marked as TEST. "Contact confirmed (test)" confirms.

**Starting over.** "Reset – start over" ends tracking, a simulation or an alarm at any point and brings the app back to its initial state; no reinstallation is needed. Settings, contacts, the device ID and the recordings are kept. If contacts have already been alerted, they receive the all-clear. Every new start of tracking begins with an empty track on the map; confirmations of an earlier alarm no longer count.

The siren uses the alarm volume. Warn the people around you before you test it.

## 7. Test in flight

1. Before take-off tap **"Start tracking"**. A notification shows that tracking is running; "Share map link" sends the link of the shared map, which does not contain your device ID.
2. Fly as usual. The app follows take-off, flight and end of flight. After landing, walking away ends any suspicion.
3. If the app asks "Are you OK?" after a normal landing, answer with "I'm OK" and note the situation. Every false alarm helps to tune the parameters.
4. At the end **hold "Hold to stop"** for a moment. Stopping by hand always means "I'm OK": a running check-back or alarm ends, and alerted contacts receive the all-clear.

Without mobile coverage the app keeps the tracking data and sends it later. After tracking stops, the recording is compressed and uploaded in parts of 1 MB; if the connection breaks, the upload continues the next time the app is opened.

## 8. Analyse the data

The **Flights** screen lists the recordings with their upload state (uploaded, waiting for upload, or only on this phone for recordings from before version 0.4) and saves a copy wherever you like with **"Save a copy"**. "Upload now" sends what is waiting. The app keeps its files in `Android/data/org.accidetect.testapp/files/logs/` on the phone (reachable by USB):

- `<date>-<time>.igc`: the flight with all sensor values, see [IGC_Format.md](IGC_Format.md); simulations start with `sim-`
- `<date>-<time>-tracking.ndjson`: everything that was sent to the tracker

On the server the recordings are stored compressed under `tracking-data/aufzeichnungen/<device ID>/`. They are not reachable from the web.

Replay a flight with the core on a computer, optionally with other parameters:

```bash
./gradlew :tools-replay:run --args="path/to/flight.igc"
./gradlew :tools-replay:run --args="path/to/flight.igc --params params/example-speedflying.params"
```

The output lists every event with its reasons, measured values and thresholds. Recordings of real accidents are never published in the repository.

## 9. Your own tracker (optional)

Instead of the hosted tracker you can run the tracker on your computer, a Raspberry Pi or a small server:

```bash
./gradlew :tools-tracker:run --args="--port 8080 --token <secret>"
```

The web view is at `http://<address>:8080`. In the app enter `http://<address>:8080` as tracker address. The token printed at start-up is only needed for the device list (`api/v1/geraete`) and for short device names such as those of `tools-replay`. For tests outside your home network the tracker must be reachable from the mobile network (public address, preferably with HTTPS). How the hosted PHP version is set up is described in [Website_Hosting.md](Website_Hosting.md).

## 10. Testing without a phone

The core and the tools also run without a phone:

```bash
./gradlew :core:jvmTest                                     # unit tests of the core
./gradlew :tools-replay:run --args="--demo"                 # synthetic flight with impact
./gradlew :tools-replay:run --args="--demo-walk --with-baro"
./gradlew :tools-replay:run --args="--demo --tracking http://localhost:8080 --token <secret> --device demo"   # feed a local tracker
```

`--help` lists all options of the replay tool.

## 11. Troubleshooting: the device does not appear on the map

First tap "Test connection" under Settings → Test tools. While tracking runs, the Tracking screen shows when data was last sent, and the test tools show the line "Tracking: …" with details.

| Message | Cause and fix |
|---|---|
| Error 400: the tracker rejected the device ID | The tracker runs an older version or the address points to something else. Check the address. |
| Error 401: this tracker still requires a token | The tracker runs an older version. Update it. |
| Error 404: tracker address wrong | The address must end in `/tracking`, e.g. `https://accidetect.zagboom.ch/tracking` (not the address of a single file). |
| Error 301/302: redirected | The address starts with `http://`; use `https://`. |
| Tracker not found / no network | No mobile data or Wi-Fi, or a typo in the host name. Data recorded meanwhile is sent later. |
| Connection OK, but nothing on the map | The shared map only shows who has tracked in the last 12 hours. Start tracking or a simulation, then reload the map. |
