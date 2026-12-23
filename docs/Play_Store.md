# Test app in the Play Store (internal test)

Goal: about ten pilots install the test app with a link through the Play Store, without the warnings for apps from other sources. An internal test allows up to 100 people. **Nothing has been published yet.**

## Once

1. **Developer account:** [play.google.com/console/signup](https://play.google.com/console/signup). For a personal account Google shows the legal name, the country and the developer e-mail publicly. An organisation needs a D-U-N-S number.
2. **Upload key:** create it outside the project folder and keep a backup. It only proves that an upload comes from us; the key for the phones is created and kept by Google (Play App Signing).

   ```powershell
   & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore "$HOME\AcciDetect-Upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=AcciDetect"
   ```

3. **Create the app** in the Play Console: name "AcciDetect Test", language German, app, free. The package name `org.accidetect.testapp` cannot be changed after the first upload.

## Every version

1. Increase `versionCode` in `android-testapp/app/build.gradle.kts`.
2. Build: `./gradlew -p android-testapp testDebugUnitTest :app:bundleRelease`. Result: `android-testapp/app/build/outputs/bundle/release/app-release.aab`, not signed.
3. Sign; the password is asked for and stored nowhere:

   ```powershell
   & "$env:JAVA_HOME\bin\jarsigner.exe" -keystore "$HOME\AcciDetect-Upload.jks" -sigalg SHA256withRSA -digestalg SHA-256 app-release.aab upload
   ```

4. Play Console → Testing → Internal testing → Create new release → upload the file.
5. Add the testers' Google addresses as an e-mail list and send them the opt-in link.

Anyone who has installed the APK from this project has to uninstall it first, because the signature is different. Settings and recordings are lost; save the recordings before.

## Declarations

Google may ask for these already for the internal test, and does so before any wider release. The answers must match the app.

| Topic | Answer |
|---|---|
| Privacy policy | `https://accidetect.zagboom.ch/#datenschutz` |
| SMS permission (`SEND_SMS`) | Use case "Physical safety / emergency alerts to send SMS": the app detects a possible paragliding accident, asks the pilot and, without an answer, sends the position to the contacts the pilot has entered. It reads no SMS. Google decides on this exception case by case. |
| Foreground service, type location | Tracking of a flight that the pilot starts and stops; the notification is visible all the time. |
| Full-screen notification | The question "Are you OK?" and the alarm must appear on the lock screen. |
| Data safety | Collected and shared with the project's server: precise location, app activity (flight events) and sensor recordings, for app functionality (shared live map, alarm) and for research on accident detection. The display name is chosen freely. Phone numbers of contacts stay on the phone and are only used to send the SMS. Collection is required for tracking, explained before the first start and agreed to in the app. Encrypted in transit; tracking data deleted after 30 days without use, recordings after the test phase, at most 2 years; deletion on request. No advertising, no analytics. |

## Before a wider release

- New personal accounts need a closed test with at least 12 people for 14 days.
- The SMS exception must be granted. Otherwise the app needs another way to alert.
- Enough real flights to assess false alarms and missed accidents.

Sources: [internal test](https://support.google.com/googleplay/android-developer/answer/9845334), [closed test](https://support.google.com/googleplay/android-developer/answer/14151465), [SMS permissions](https://support.google.com/googleplay/android-developer/answer/9047303), [target API level](https://support.google.com/googleplay/android-developer/answer/11926878), [account](https://support.google.com/googleplay/android-developer/answer/13628312).
