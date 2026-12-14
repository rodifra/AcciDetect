# AcciDetect

Offener, plattformunabhängiger Kern zur **Erkennung von Gleitschirmunfällen** – auch solchen ohne harten Aufprall, etwa einer Baumlandung. Apps für Android und iOS binden den Kern ein und alarmieren im Ernstfall die hinterlegten Notfallkontakte.

> **Status: Entwurf (v0.1).** Die Standardwerte sind erste Annahmen und noch nicht mit Flugdaten validiert. Nicht für den Einsatz im Flug geeignet. Bitte den [Haftungsausschluss](DISCLAIMER.md) lesen.

## Grundsätze

- **Das Smartphone allein genügt.** Barometer, Vario und Verkehrsdaten verbessern die Erkennung, sind aber keine Voraussetzung.
- **Lieber eine Rückfrage zu viel als ein verpasster Unfall.** Gehen, Rennen oder Fliegen beendet jeden Verdacht.
- **Jede Entscheidung ist erklärbar.** Jedes Ereignis enthält eine Begründung mit Messwert und Schwelle.
- **Alles ist parametrisierbar.** Parameter stehen in einfachen, lesbaren Textdateien.
- **Der Kern entscheidet, die App führt aus.** Der Kern greift auf keine Sensoren, kein Netz und keine Uhr zu. Der Trägerschaft entstehen keine Betriebskosten.

Hintergrund und Konzept: [docs/01_Recherche_und_Ideen.md](docs/01_Recherche_und_Ideen.md) · [docs/02_Konzept.md](docs/02_Konzept.md)

## Umsetzungsstand

| Szenario | Stand |
|---|---|
| E1 Harter Aufprall, danach keine Fortbewegung | umgesetzt (erste Fassung) |
| N1 Lange keine Fortbewegung nach dem Flug (Auffangnetz) | umgesetzt (erste Fassung) |
| Entwarnung durch Gehen, Rennen, Fliegen, „OK“, „Flug beenden“ | umgesetzt (erste Fassung) |
| Eskalation: Wartezeit → Rückfrage → Sirene → Kontakte nacheinander → zugestellt/bestätigt | umgesetzt |
| Sensorerkennung und Fähigkeitsübersicht (Minimum GNSS + Bewegungssensor, Konzept 2.1) | umgesetzt |
| M1 Aufsetzverhalten (Barometer): verstärkt bzw. schwächt ab | umgesetzt (erste Fassung) |
| F1–F4, E2–E5, M2, N2, H1, H2 | geplant – siehe Konzept, Abschnitte 2.1 und 4 |

## Aufbau

```
core/            Kotlin-Multiplatform-Kern (JVM für Android, Framework für iOS)
  model/         Messwerte, Profil, Ereignisse, Eingaben
  params/        Parameter mit Standardwerten und Textformat
  motion/        Aufprall- und Schritterkennung
  flight/        Flugphase (Start, Flugende), Vario
  capabilities/  Bausteinkatalog, Sensorerkennung, Fähigkeitsübersicht
  scenarios/     Bausteine beim Flugende (E1, M1) und ihre Verrechnung
  escalation/    Zustandsautomat der Eskalationsstufen
  report/        Klartext und JSON-Zeilen für Anzeige und Tracking
  sim/           Synthetische Flüge für Tests und Demos (Sensoren wählbar)
tools-replay/    Kommandozeilen-Werkzeug: Logs abspielen, Ereignisse mit Begründung anzeigen
tools-tracker/   Test-Tracking: Server mit Web-Ansicht (Karte, Stufe, Verlauf mit Gründen)
android-testapp/ Android-Test-App (eigener Gradle-Build, braucht das Android-SDK)
parameter/       Beispiel-Parameterdateien
docs/            Recherche und Konzept
website/         Projekt-Website
```

## Bauen und testen

Voraussetzungen: JDK 17 oder neuer (getestet mit Temurin 21). Gradle selbst lädt der mitgelieferte Wrapper. Für die iOS-Ziele braucht es macOS mit Xcode.

```bash
./gradlew :core:jvmTest                  # Tests (unter Windows: .\gradlew.bat)
./gradlew :tools-replay:run --args="--demo"
./gradlew :tools-replay:run --args="--demo-gehen --mit-baro"
./gradlew :tools-replay:run --args="--szenarien"
./gradlew :tools-replay:run --args="--sensoren"
./gradlew :tools-replay:run --args="--parameter"
./gradlew :tools-tracker:run --args="--port 8080 --token geheim"
./gradlew -p android-testapp :app:assembleDebug   # APK in android-testapp/app/build/outputs/apk/debug
./gradlew :core:linkReleaseFrameworkIosArm64   # nur macOS
```

Liegt der Projektordner in OneDrive o. Ä., können gesperrte Dateien den Build stören. Dann die Build-Ausgabe auslagern: `./gradlew "-Paccidetect.buildRoot=C:/accidetect-build" …`

### Test mit Handy und Tracking

1. Tracker starten (PC, Raspberry Pi oder kleiner Server): `accidetect-tracker --port 8080 --token <geheim>`. Web-Ansicht unter `http://<adresse>:8080`, Token eingeben.
2. APK aufs Handy (`adb install` oder Datei kopieren), Tracker-Adresse, Token und Gerätename eintragen.
3. Zuerst am Boden mit „Simulation: Aufprall“ bzw. „Simulation: Gehen“ die ganze Kette prüfen (10-fach beschleunigt).
4. Im Flug: Rohdaten liegen unter `Android/data/org.accidetect.testapp/files/logs/` und lassen sich mit `tools-replay` erneut abspielen.

Für Tests im Gelände muss der Tracker aus dem Mobilnetz erreichbar sein (öffentliche Adresse, am besten mit HTTPS). Ohne Netz puffert die App und sendet später. Alarm-SMS gehen nur raus, wenn „Alarm-SMS wirklich senden“ eingeschaltet ist, und sind als TEST gekennzeichnet.

## Einbindung

**Android (Kotlin)** – der JVM-Teil des Kerns ist reines Kotlin und läuft direkt in Android-Apps:

```kotlin
val detector = AcciDetect(
    profile = PilotProfile(Discipline.GLEITSCHIRM, PhonePlacement.COCKPIT, ReserveType.RUNDKAPPE, contactCount = 2),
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

// Messwerte aus Sensoren, GNSS und angeschlossenen Geräten weiterreichen:
detector.onSample(ImuSample(tMs, ax, ay, az, gx, gy, gz))
detector.onSample(GnssSample(tMs, lat, lon, alt, speed, verticalSpeed, accuracy))
// Eingaben und Ergebnisse zurückmelden:
detector.onUserAction(UserAction.ImOk)
detector.onActionResult(ActionResult.AlarmDelivered(0))
```

**iOS (Swift)** – über das Framework `AcciDetectCore`; die Kotlin-Klassen erscheinen mit Swift-Namen (z. B. `DetectionEventAskPilot`).

Wichtige Hinweise für Apps:
- Der Kern ist nicht thread-sicher; alle Aufrufe aus demselben Thread.
- Auf iOS braucht die volle Lautstärke das Entitlement *Critical Alerts* (bei Apple zu beantragen).
- Hintergrundbetrieb und die Zustellung der Alarme liegen bei der App.

## Mitmachen

Siehe [CONTRIBUTING.md](CONTRIBUTING.md). Besonders gefragt: Flugaufzeichnungen mit hoher Abtastrate (auch Retter-Würfe aus Sicherheitstrainings), Erfahrung mit Sensorfusion und Rückmeldungen von Piloten zu den Szenarien.

## Lizenz und Haftung

[MPL-2.0](LICENSE). Änderungen am Kern müssen offengelegt werden; Apps, die ihn einbinden, dürfen geschlossen bleiben.

AcciDetect ist ein nicht-kommerzielles Projekt, ein ergänzendes Hilfsmittel und kein Ersatz für Notruf oder Notfallgeräte. Nutzung auf eigene Verantwortung, ohne Garantie, dass Unfälle erkannt oder Fehlalarme vermieden werden. Details: [DISCLAIMER.md](DISCLAIMER.md).
