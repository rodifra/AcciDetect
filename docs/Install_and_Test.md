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

## 4. Permissions

The first start explains in German, French or English what is recorded, what is sent and who can see it. "Data and privacy" at the bottom of the app shows it again.

On the first start the app asks for:

| Permission | Why | Required |
|---|---|---|
| Location (precise) | GNSS position, speed and altitude | yes |
| Notifications (Android 13+) | check-back, alarm and the running monitoring | strongly recommended |
| SMS | alarm SMS to the test contacts | as soon as a contact is entered |

**SMS on Android 13 and newer.** Android blocks the SMS permission for apps that were not installed from the Play Store, often without showing a dialog. The app then explains the steps:

1. Tap "Open app info".
2. Top right ⋮ → "Allow restricted settings" (on Samsung possibly under "Permissions"). If the entry is missing, tap "Permissions → SMS" once; then it appears.
3. Then "Permissions → SMS → Allow".

Without this permission **no alarm SMS can be sent**; alarms then only appear in the tracking. The line "Alarm SMS" at the top of the app says whether everything is ready.

**Battery optimisation.** Some manufacturers stop background apps aggressively. If monitoring stops during a flight, exempt the app from battery optimisation in the system settings (App info → Battery → Unrestricted).

## 5. Settings

| Field | Content |
|---|---|
| Name | Appears in the alarm SMS |
| Your language | German, French or English: prompts on your phone ("Are you OK?", "I'm OK", "Help!") and your own map link |
| Phone number contact 1–3 and language | Test contacts, alerted one after another, each with their own language for the SMS and the map. Only use people who know about the test: **every alarm is really sent as SMS, also in a simulation.** The SMS are marked as TEST and may incur costs. |
| Discipline | Selects the discipline profile of the core (e.g. `GLEITSCHIRM` = paraglider) |
| Live tracking | **Off by default.** Only when it is on does the app send position and events to the tracker, and only then can contacts confirm on the map. When it is off, the alarm SMS contains the position but no map link, and data that has not been sent yet is deleted. |
| Tracker address | Pre-filled with the project's test tracking `https://accidetect.zagboom.ch/tracking`. Change it only for your own tracker (see section 9). |
| Device ID | Created by the app on installation, shown read-only. It identifies the phone on the tracker. No token is needed. |
| Record flight as IGC file | Writes track, altitude, acceleration, turn rate and air pressure, see [IGC_Format.md](IGC_Format.md). On by default. |

"Edit parameters" lists every parameter of the core with description, unit and default value. Empty fields keep the default. Changes apply from the next start of monitoring.

To use the map, switch on "Live tracking", tap "Save settings", then **"Test tracking connection"**. The app sends one test line and says what happened. Fix any error shown before you go on (see section 11).

**"Open tracking map"** opens the map of this phone in the browser. **"Share map link"** sends the same link, e.g. to a person who follows the test. The device ID in the link is the only key to the data: anyone with the link sees the position of this phone, so only share it with people who should see it. Reinstalling the app creates a new ID.

Note: apart from this test, the app only sends data while live tracking is on and monitoring or a simulation is running.

## 6. Test on the ground first

Do the first tests at home, with live tracking on and without a contact. Then no SMS is sent.

1. Tap "Open tracking map" in the app (or open the shared link on a computer). Before the map appears, confirm with one click that you are a person; the check runs in the browser and is remembered for 12 hours. The coloured bar above the map shows at a glance whether there is an event: grey = nothing, orange = suspicion or check-back, flashing red = alarm, green = all-clear. During a check-back or alarm the browser tab title and a pulsing ring at the position also show it.
2. In the app tap **"Simulation: impact"**. The app plays a synthetic flight through the whole chain: the flight runs at ten times speed, from the end of flight on in real time. Expected order:
   - end of flight with impact detected, waiting time,
   - check-back "Are you OK?" with countdown,
   - siren at full volume,
   - alarm to contact 1, then the next contacts.
   Tap "I'm OK" at any stage to give the all-clear. "Contact confirmed (test)" simulates a contact who has answered.
3. Tap **"Simulation: walking"**. After a normal landing the simulated pilot walks away; there must be no check-back.
4. Then enter the number of a second phone as contact 1 and tap **"Send test SMS to contact 1"**. The app says whether the phone has sent it and otherwise why not. The line "Alarm SMS" at the top must say "ready". Then repeat the impact simulation and wait until the alarm (do not tap "I'm OK"). Check the SMS: it is in the contact's language and contains the coordinates, a what3words link (or the three words, if the tracker has a what3words API key) and the personal link to the live map.
5. On the second phone open the link in the alarm SMS. Above the map it says "You were alerted as contact 1"; tap **"I will try to reach the pilot and send help if that fails"**. The test phone checks for confirmations every 10 seconds while an alarm runs. It then shows "Contact 1 has confirmed", alerts no further contacts and sends the contact a short SMS with what to do next. The map shows "ALARM – contact 1 confirmed".

   The app deliberately does not read SMS replies: the permission to receive SMS makes Google Play Protect block apps installed from outside the Play Store.

**Trying the library.** "Try library: stage 3 (alert)" runs a simulated impact exactly as another app would experience it that integrates this library (see [Integration.md](Integration.md)). After about 40 s the screen "Are you OK?" appears; lock the phone beforehand to check that it also appears on the lock screen. The messages to the contacts appear in the history and are sent as SMS, marked as TEST. "Contact confirmed (test)" confirms.

**Starting over.** "Reset – start over" ends monitoring, a simulation or an alarm at any point and brings the app back to its initial state; no reinstallation is needed. The history in the app and the tracking map start empty. Settings, contacts, the device ID (and so the shared map links) and the recorded files are kept. If contacts have already been alerted, they receive the all-clear. Every new start of monitoring also begins with an empty map; confirmations of an earlier alarm no longer count.

The siren uses the alarm volume. Warn the people around you before you test it.

## 7. Test in flight

1. Tap "Start monitoring" before take-off. A notification shows that monitoring is active.
2. Fly as usual. The app follows take-off, flight and end of flight. After landing, walking away ends any suspicion; "End flight" stops the evaluation explicitly.
3. If the app asks "Are you OK?" after a normal landing, answer with "I'm OK" and note the situation. Every false alarm helps to tune the parameters.
4. Tap "Stop monitoring" at the end of the day.

Without mobile coverage the app keeps the tracking data and sends it later. Data that has not been sent when monitoring stops is resent the next time the app is opened with network access.

## 8. Analyse the data

**"Save last IGC file…"** in the app saves a copy of the latest recording wherever you like, e.g. in Downloads or in a cloud. The app itself keeps its files in `Android/data/org.accidetect.testapp/files/logs/` on the phone (reachable by USB):

- `<date>-<time>.igc`: the flight with all sensor values (if "Record flight as IGC file" is on); simulations start with `sim-`
- `<date>-<time>-tracking.ndjson`: everything that was sent to the tracker (only with live tracking)

Replay a flight with the core on a computer, optionally with other parameters:

```bash
./gradlew :tools-replay:run --args="path/to/flight.igc"
./gradlew :tools-replay:run --args="path/to/flight.igc --params params/example-speedflying.params"
```

The output lists every event with its reasons, measured values and thresholds. If you want to share a recording with the project, see [CONTRIBUTING.md](../CONTRIBUTING.md). Recordings of real accidents are never published in the repository.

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

First tap "Test tracking connection" in the app. While monitoring runs, the line "Tracking: …" under the status shows the same information.

| Message | Cause and fix |
|---|---|
| Error 400: the tracker rejected the device ID | The tracker runs an older version or the address points to something else. Check the address. |
| Error 401: this tracker still requires a token | The tracker runs an older version. Update it. |
| Error 404: tracker address wrong | The address must end in `/tracking`, e.g. `https://accidetect.zagboom.ch/tracking` (not the address of a single file). |
| Error 301/302: redirected | The address starts with `http://`; use `https://`. |
| Tracker not found / no network | No mobile data or Wi-Fi, or a typo in the host name. Data recorded meanwhile is sent later. |
| Connection OK, but nothing on the map | Open the map with "Open tracking map" from the app, so that the device ID is in the link. Compare the ID on the map with the one shown in the app. |

If the app shows "Tracking off" during monitoring, switch on "Live tracking" and start monitoring again.
