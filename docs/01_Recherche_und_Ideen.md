# AcciDetect – Recherche, Ideen und offene Fragen

Stand: 13.12.2026 · Status: Entwurf, Schritt 1

---

## 1. Bestehende Lösungen

### 1.1 Gleitschirm-spezifisch

| Lösung | Typ | Erkennung | Alarmierung | Einschätzung |
|---|---|---|---|---|
| **SUPAIR Skymate** | Integriertes Gurtzeug-System (Hardware, KI-Mainboard, 3G/4G) | Erkennt Kollaps, Verhänger, Autorotation, offenen Retter-Griff und offenen Brustgurt. Die Logik ist nicht veröffentlicht. | „Automatic emergency contact“ | Kommt der Idee am nächsten, ist aber proprietär, an teure Hardware gebunden und geschlossen. Die Erkennung *während des Flugs* (Autorotation, Retter-Griff) ist ein wertvoller Hinweis. |
| **OutDare** (iOS) | App | „Harte Landung + keine Bewegung“ | Notfallkontakte und Piloten in der Nähe, mit Countdown zum Abbrechen | Genau das Muster mit den bekannten Schwächen (verlangt Impact, erkennt keine Baumlandung) |
| **KalyndaFly** (iOS) | App | Freier Fall, Impact, schnelles Sinken, Signalverlust, keine Bewegung → Frage „Are you OK?“ | Eskalation an „Operations“ | Mehrere Signale, aber ebenfalls eine Black Box. Signalverlust als Kriterium ist interessant. |
| **Gaggle** | App | „Automatic emergency notifications“, die Funktionsweise ist nicht dokumentiert | Notfallkontakte | Nicht prüfbar |
| **FlyBuddy** | Dienst auf XContest-Live-Daten | Analysiert Flugdaten auf mögliche Zwischenfälle | Flugkollegen über Telegram, keine Rettung | Interessant, weil serverseitig: funktioniert auch, wenn das Handy zerstört ist |
| **XCTrack** | App | Keine Unfallerkennung. Offener Feature-Request #1163 „report safe landing“ für Live-Follower | – | Zeigt, dass die Community das Thema wünscht. Möglicher Integrationspartner. |
| **Flyskyhy, SeeYou Navigator, Varios (Skytraxx, Flymaster, Syride, XCTracer)** | App/Gerät | Keine automatische Unfallerkennung gefunden | Nur Live-Tracking | Mögliche Abnehmer einer offenen Bibliothek |
| **Rega-App** | Notfall-App | Keine automatische Erkennung, nur manueller Alarm mit Koordinatenübermittlung | Rega direkt (CH, LI, D, A, F, I) | Der wichtigste Alarmierungskanal in der Schweiz, aber keine öffentliche API gefunden |
| **Garmin inReach, SPOT** | Satelliten-Messenger | Nur manueller SOS | IERCC/Rettung | Der übliche Weg ohne Netz |

**Fazit:** Es gibt **keinen offenen, transparenten und parametrisierbaren Algorithmus** für Gleitschirmunfälle. Die vorhandenen App-Lösungen sind proprietär und undokumentiert. Fast alle folgen dem Muster „Impact + Stillstand“. Die einzige Lösung, die Ereignisse *während des Flugs* auswertet (Skymate), ist an spezielle Hardware gebunden. Andere Apps bestätigen das Problem: Oksigenia SOS deaktiviert seine Sturzerkennung beim Gleitschirmfliegen ausdrücklich, weil Flugbewegungen nicht zuverlässig interpretiert werden können.

### 1.2 Generische Unfallerkennung (Smartphone und Smartwatch)

- **Apple Crash Detection / Fall Detection:** stützt sich auf Beschleunigungssensor und Gyroskop sowie auf Algorithmen, die mit Autounfall-Daten trainiert wurden. Laut Apple führt erst die Kombination der Sensoren zum Auslösen. Nach 20 Sekunden ohne Reaktion wird der Notruf gewählt. Achterbahnen, Skifahren und Gleitschirmflüge lösten **viele Fehlalarme** aus; ein Bezirk meldete rund 75 % Fehlalarme. Für Drittanbieter-Apps ist die Funktion nicht nutzbar.
- **Garmin Incident Detection:** Beschleunigungssensor + GPS. Laut Garmin „primarily designed for road use“. Nach 30 Sekunden Countdown werden die Kontakte benachrichtigt. Schwellwerte sind nicht veröffentlicht.
- **Google Pixel Car Crash Detection:** ebenfalls auf Autounfälle ausgelegt und nur über den Standard-Dialer verfügbar.

→ Daraus lernen wir: **Countdown mit Abbruch**, **Rückmeldung bei Fehlalarmen** als Datenquelle und **Fusion mehrerer Sensoren**. Wir lernen auch, was zu vermeiden ist: reine Impact-Logik und eine undurchsichtige Black Box.

### 1.3 Forschung

- **Universität Göttingen, „Automated Sensor-Fusion Based Emergency Rescue for Extreme Sports“** (Kletterstürze): nutzt Barometer + IMU, bestätigt erst nach einer Plausibilitätsprüfung und bietet eine Abbruchmöglichkeit. Der Code liegt offen auf GitHub (`bleidingGOE/ESA-climber-fall-detection`). Gute methodische Vorlage.
- Zur Unfallerkennung speziell im Gleitschirmsport wurde **keine wissenschaftliche Arbeit** gefunden. Das ist eine Lücke, die das Projekt auch akademisch interessant macht (Zusammenarbeit mit einer Hochschule?).
- Es gibt Patente zur automatischen Retter-Auslösung per Beschleunigungssensor. Vor einer Veröffentlichung sollte man die Patentlage zur *Erkennung* kurz prüfen.

### 1.4 Alarmierung: technische Grenzen

- **Keine öffentliche API** für die Rega, 112/AML oder den Satelliten-Notruf des iPhones. Auf iOS gibt es kein SDK für Notrufe, und AML funktioniert nur über den Standard-Dialer.
- Kommerzielle Notruf-APIs (RapidSOS, Bandwidth) sind vorwiegend auf die USA ausgerichtet.
- Ein Fall aus Schweden zeigt, dass automatische Notrufe Dritter einen **verifizierbaren Rückruf-Weg** brauchen.
- → Eine direkte, automatische Alarmierung der Rettungskräfte erfordert vermutlich **eine Vereinbarung mit den Rettungsorganisationen** (Rega, Air Zermatt, Bergwacht, PGHM …) oder einen gestuften Ablauf über Personen.

### 1.5 Plattform-Einschränkungen

- **iOS:** Hintergrundbetrieb nur mit aktiver Location-Session. Es gibt Berichte über ausgesetzte Updates und ein dekalibriertes `CMAltimeter` (Barometer). Das Verhalten der Sensoren im Hintergrund muss deshalb früh getestet werden.
- **Android:** Foreground Service mit Location-Typ nötig. Die Batterie-Optimierungen der Hersteller (Samsung, Xiaomi …) beenden Dienste.
- Das Handy steckt meist **in einer Tasche im Gurtzeug**. Ausrichtung und Dämpfung sind unbekannt, und die Ausrichtung kann sich während des Flugs ändern.

---

## 2. Ideen

> **Hinweis:** Der Szenarien-Katalog und die Architektur sind in [02_Konzept.md](02_Konzept.md) überarbeitet. Gültig bleibt hier nur die Detailbeschreibung von S3 (Abschnitt 2.2.1); sie heisst dort F3.

### 2.1 Grundprinzip: Zustandsautomat + Szenarien als Regeln + Begründung

```
 BEREIT ─▶ START ─▶ FLUG ─▶ FLUGENDE ─▶ BEURTEILUNG NACH DER LANDUNG ─▶ OK
                     │          │                    │
                     └─ Flug-Anomalien ──────────────┴─▶ VERDACHT ─▶ RÜCKFRAGE ─▶ ESKALATION
```

1. **Eine Signalschicht (Feature-Extraktion)** berechnet aus den Rohdaten verständliche Grössen, z. B. `vario_baro`, `vario_gps`, `hoehe_ueber_grund` (DEM), `horiz_speed`, `g_last`, `drehrate`, `pendelfrequenz`, `schritte`, `stillstand_dauer`, `gps_genauigkeit`.
2. **Ereignis-Detektoren** erkennen einfache Ereignisse mit Schwellwerten, z. B. `IMPACT`, `ABRUPTER_STOPP_IN_DER_LUFT`, `SPIRALE`, `RETTER_SINKFLUG`, `STILLSTAND`, `KEIN_GEHEN`, `LANDUNG_UNTYPISCH`.
3. **Szenarien** sind *deklarative* Kombinationen von Ereignissen mit Zeitfenstern, z. B. in YAML, damit Menschen sie lesen, beurteilen und ändern können, ohne Code anzufassen.
4. **Jede Entscheidung erzeugt eine Begründung**, z. B. „Szenario S2 Baumlandung: Sinken bei 22 m über Grund abrupt beendet (Schwelle 8 m), seit 4:10 min kein Ortswechsel, Pendeln mit 0,7 Hz“.

Beispiel einer Szenario-Definition:

```yaml
id: S2_baumlandung
name: "Landung in Baum / Seil / Felswand (Hängen über Grund)"
bedingungen:
  - ereignis: ABRUPTER_STOPP_IN_DER_LUFT
    param: { min_hoehe_ueber_grund_m: 8, max_sinken_danach_ms: 0.3 }
  - ereignis: STILLSTAND
    param: { radius_m: 15, dauer_s: 120 }
    innerhalb_s: 60          # nach dem vorherigen Ereignis
  - nicht: GEHEN             # keine Schrittmuster
verdachtsstufe: hoch
aktion: rueckfrage(countdown_s: 90)
```

### 2.2 Szenarien-Katalog (Entwurf, zu ergänzen mit den bestehenden Ideen)

| # | Szenario | Signatur (Kombination) | Hauptsensoren |
|---|---|---|---|
| S1 | **Harter Aufprall + Bewegungslosigkeit** | Spitze der g-Last > X g **und** danach kein Gehen bzw. Stillstand > N min | IMU, GPS |
| S2 | **Baum-, Seil- oder Felswandlandung** | Das Sinken endet abrupt **deutlich über Grund** (GPS- bzw. Baro-Höhe vs. Geländemodell), danach Stillstand, eventuell Pendeln, kein Gehen | Baro, GPS, DEM, IMU |
| S3 | **Abstieg am Rettungsschirm** (überarbeitet, siehe 2.2.1) | Eine Notsituation im Flug, danach dauerhaft kein normaler Gleitflug mehr, gemessen relativ zur Luftmasse, bis zum Boden, dann Aufsetzen ohne Flare. Das Sinken allein ist nie ein Kriterium. | IMU, Baro, GPS, Windschätzung |
| S4 | **Spirale, Autorotation oder Twist bis zum Boden** | Drehrate > Y °/s + Sinken > Z m/s ohne Ausleitung, bis eine geringe Höhe über Grund erreicht ist | Gyro, Baro, GPS |
| S5 | **Kollaps oder Strömungsabriss in Bodennähe** | Unregelmässige Beschleunigung, Gierbewegung, kurzzeitig sehr hohes Sinken bei < 100 m über Grund | IMU, Baro |
| S6 | **Startunfall** | Startlauf erkannt → kurzer Flug (< 30 s) bzw. wenig Höhenverlust → abrupter Stopp + kein Gehen | IMU, GPS |
| S7 | **Landung an untypischem Ort** | Landung in Steilhang (Neigung im DEM), Wasser, Gletscher oder Wald (OSM) → *Verdachtsverstärker*, kein Alarm für sich allein | GPS, Kartendaten |
| S8 | **Wasserlandung** | Landung auf einer Wasserfläche laut Karte, GPS-Signal geht verloren oder Baro springt | GPS, Baro |
| S9 | **Gerät verstummt (Dead Man)** | Serverseitig: letzte Live-Position mit hoher Sinkrate bzw. niedriger Höhe über Grund, danach keine Meldungen mehr | Backend |
| S10 | **Keine Bestätigung nach der Landung** | Landung erkannt, aber in T min keine aktive „OK“-Bestätigung, *nur* wenn Verdachtsmomente vorhanden sind oder der Pilot das aktiviert hat | App |

#### 2.2.1 S3 im Detail: Abstieg am Rettungsschirm

**Warum die erste Fassung nicht taugt**

| Situation | Was die erste Fassung sieht | Ergebnis |
|---|---|---|
| Absinkende Luftmasse (Lee, starkes Sinken) | 4–7 m/s Sinken | Fehlalarm |
| Gegenwind ≈ eigene Trimmgeschwindigkeit | Senkrechter Abstieg, „nur Windversatz“ | Fehlalarm |
| Ohren anlegen + Beschleuniger, Steilspirale als Abstiegshilfe | Hohes, gleichmässiges Sinken | Fehlalarm |
| B-Stall als Abstiegshilfe | Hohes Sinken ohne Vorwärtsfahrt | Fehlalarm |
| Steuerbare Rettung mit Vorwärtsfahrt (z. B. High Adventure Beamer, Rogallo-Typen) | Vorwärtsfahrt, eventuell Kurven | Unfall wird verpasst |

**Grundsatz für alle Szenarien:** Absolute Sinkwerte und die Geschwindigkeit über Grund sagen allein nichts aus, weil sich die Luftmasse selbst bewegt. Taugliche Merkmale sind solche, die **relativ zur Luftmasse** gemessen werden (Fluggeschwindigkeit), die den **Übergang** zwischen Flugzuständen erfassen, oder die zeigen, ob ein Pilot **steuert** oder nicht. Dieser Grundsatz gilt auch für die Sinkkriterien in S4 und S5.

**Neue Struktur: eine Indizienkette statt einer Momentaufnahme**

S3 löst nur aus, wenn **A und B und C** erfüllt sind. D verstärkt den Verdacht, E schwächt ihn ab.

**A – Auslöser: eine Notsituation unmittelbar davor** (Zeitfenster z. B. 60 s, parametrisierbar), mindestens eines davon:
- Spiralsignatur: Drehrate > X °/s **und** Lastvielfaches > n g über mehr als t s
- Unkontrollierte Rotation (Twist, Autorotation, Negativdreh): Drehrate hoch, aber ohne die dazu passende Zentripetalbeschleunigung
- Kollaps- oder Klappersignatur: ruckartige, unregelmässige Beschleunigung mit plötzlichem Gieren
- Kurze Schwerelosigkeit (Lastvielfaches nahe 0 g), z. B. Abtauchen oder Fallen in den Schirm
- **Öffnungsstoss:** Die vertikale Geschwindigkeit fällt innerhalb von 1–3 s von einem hohen Wert (Spirale oder Fall) auf ein Niveau von 4–6 m/s, mit einer Beschleunigungsspitze

**B – Danach kein normaler Gleitflug mehr**, durchgehend bis unter eine Höhe über Grund H (z. B. 30 m), mindestens eines davon:
- **Fluggeschwindigkeit unter der Mindestfahrt eines Gleitschirms.** Die Fluggeschwindigkeit wird aus der Geschwindigkeit über Grund minus dem geschätzten Wind berechnet. Der Wind wird aus den zuvor geflogenen Kreisen geschätzt, wie es Varios ohnehin tun.
  - Gegenwindfall: Fährt der Pilot gegen 35 km/h Wind, steht er über Grund still, hat aber eine Fluggeschwindigkeit von rund 35 km/h. Das ergibt **keinen** Verdacht.
  - Unter einer Rundkappe bewegt sich der Pilot mit dem Wind. Die Fluggeschwindigkeit liegt nahe 0, also Verdacht.
  - Für steuerbare Rettungen gilt der Rettungstyp im Pilotenprofil (Abschnitt „Parameter je Rettungstyp“).
- **Unkoordinierte Drehungen:** Im Kurvenflug passen Drehrate und Zentripetalbeschleunigung zusammen (a = v · ω). Unter dem Rettungsschirm dreht sich der Pilot (Kappe, eingehängter Schirm, Down-Plane) ohne diese Beschleunigung.
- **Pendel- oder Down-Plane-Muster:** Als Kandidat aufnehmen und mit Daten prüfen. Die Frequenz hängt von der Länge der Verbindungsleine ab.
- **Kein Steuern mehr:** Kein Wechsel zwischen Geradeausflug und gezielten Kurven, keine Kurse gegen den Wind

**C – Das Muster hält bis zum Boden an** (unterscheidet den Fall von B-Stall, Ohrenanlegen und Spirale als Abstiegshilfe, die der Pilot in der Höhe wieder beendet):
- B ist bis zum Bodenkontakt erfüllt
- **Aufsetzen ohne Flare:** In den letzten 3–5 s vor dem Bodenkontakt liegt das Sinken noch deutlich über 2 m/s (Barometer) und die Aufprallspitze ist entsprechend hoch. Bei einer normalen Landung baut der Pilot Sinken und Fahrt vor dem Aufsetzen fast vollständig ab. Rettungsschirme sind für bis zu 5,5 m/s Sinken zugelassen (EN 12491), Aufprall-Landungen sind also typisch. Hinweis: Nahe am Boden kann die Luftmasse kaum noch senkrecht sinken, deshalb ist das Merkmal hier aussagekräftiger als in der Höhe.

**D – Verstärker:** Landung abseits eines Landeplatzes, in Steilhang, Baum oder Wasser (S2, S7, S8), danach kein Gehen

**E – Abschwächer:**
- Wind unsicher geschätzt (alte Schätzung, grosser Höhenunterschied, nicht gekreist) → Merkmal „Fluggeschwindigkeit“ wird schwächer gewichtet, nicht als erfüllt gewertet
- Bekanntes Gelände für Sicherheitstrainings über Wasser und aktiver **SIV-Modus**: Dort wird die Rettung bewusst ausgelöst, ein Boot ist vor Ort.
- Schritte bzw. Gehen kurz nach der Landung, Handy wird bedient

**Parameter je Rettungstyp** (im Pilotenprofil wählbar, Werte aus Herstellerangaben bzw. eigenen Messungen):

| Typ | Erwartete Fluggeschwindigkeit | Erwartetes Sinken | Merkmal B stützt sich vor allem auf |
|---|---|---|---|
| Rundkappe / Kreuzkappe | ≈ 0 | 4–5,5 m/s | Fluggeschwindigkeit, Drehung, Pendeln |
| Steuerbar (Rogallo, Beamer …) | gering, *Parameter* | *Parameter* | Fluggeschwindigkeit unter Gleitschirm-Mindestfahrt, Gleitverhältnis zur Luft, kaum Steuern |
| Unbekannt | – | – | A + C erhalten mehr Gewicht |

**Was S3 auslöst**
- **Im Flug (A + B):** Kein Alarm, aber ein *Voralarm*: Live-Tracking mit höherer Rate, Beginn einer Aufzeichnung mit hoher Frequenz, optional eine stille Benachrichtigung an Flugkollegen
- **Nach dem Bodenkontakt (A + B + C):** Erhöhte Verdachtsstufe → Rückfrage am Gerät mit verkürztem Countdown; ohne Antwort wird eskaliert
- Wer am Rettungsschirm landet und unverletzt ist, bestätigt kurz. Das liefert zugleich beschriftete Daten für die Validierung.

**Offene Punkte zu S3:** Wie zuverlässig ist die Windschätzung ohne vorheriges Kreisen? Gibt es ein Pendelmuster, das im Flug unter dem Gleitschirm nicht vorkommt? Wie unterscheiden sich Steilspirale als Abstiegshilfe und unkontrollierte Spirale? Um diese Fragen zu klären, braucht es Aufzeichnungen von Retter-Würfen aus Sicherheitstrainings, mit Handy im Gurtzeug, Barometer und GPS.

Wichtig: **Verdachtsverstärker und -abschwächer** kombinieren, statt harte Einzelregeln anzuwenden.
- *Verstärker:* Anomalie im Flug (S3–S5), Ort ist kein Landeplatz, kein Gehen, kein Bildschirmkontakt.
- *Abschwächer:* Bekannter Landeplatz (Datenbank), vorangehender normaler Endanflug (Gleitflug gegen den Wind, Abflachen), Schritte nach der Landung, Handy wird bedient, Flugmodus beendet.

### 2.3 Gestufte Eskalation (verhindert Fehlalarme bei der Rettung)

1. **Rückfrage am Gerät:** Ton, Vibration, gegebenenfalls Smartwatch, Countdown (parametrisierbar)
2. **Flugkollegen und Notfallkontakte** in der Nähe (Live-Tracking-Link, Begründung, Position, Höhe über Grund)
3. **Rettung:** zuerst halbautomatisch („Kontakt bestätigt → Rega-Alarm mit vorbereiteten Daten“), später – nach Vereinbarung mit den Rettungsorganisationen – direkt
4. **Ohne Netz:** SMS-Fallback, Kopplung mit einem Satelliten-Messenger (prüfen) und FANET/FLARM-Relais über Bodenstationen (Open Glider Network)

### 2.4 Architektur für das Kollaborationsprojekt

- **Plattformunabhängiger Kern** als reine Funktionsbibliothek: Sensordaten mit Zeitstempel rein, Zustand, Ereignisse und Begründung raus. Kein I/O und keine Plattform-APIs im Kern.
  Optionen: **Kotlin Multiplatform** (natürlich für Android, auf iOS via Framework), **Rust** (Bindings mit UniFFI für Swift/Kotlin, auch für Varios/Embedded geeignet) oder **C++**.
- **Szenarien und Parameter als Daten** (YAML/JSON), versioniert und getrennt vom Code
- **Einheitliches Sensor-Log-Format** (z. B. IGC-Erweiterung oder CSV/Parquet mit IMU in 50–100 Hz, Baro und GPS) + **Aufzeichnungsmodus** in den Apps
- **Replay- und Simulationswerkzeug:** Logs abspielen, Zeitlinie mit Ereignissen und ausgelösten Szenarien visualisieren. Das ist zentral, damit Menschen die Szenarien verstehen und beurteilen können.
- **Annotierter Datensatz:** normale Flüge (für die Fehlalarmrate), simulierte Unfälle (Sicherheitstrainings über Wasser, Retter-Würfe, Baumlandungs-Simulation mit Dummy) und reale Unfall-Logs (sehr selten → Kontakt zu SHV/DHV/SUST)
- **Messgrössen:** Erkennungsrate je Szenario, Fehlalarme je 1000 Flüge (getrennt nach Stufe *Rückfrage* und *Alarm*), Zeit bis zur Alarmierung
- **Sensoren aus Varios** über BLE (z. B. LK8EX1/NMEA) als optionale, präzisere Quelle

---

## 3. Offene Fragen

> **Hinweis:** Diese Fragen sind am 13.12.2026 beantwortet worden. Die Entscheidungen stehen in [02_Konzept.md](02_Konzept.md), Abschnitt 0.

**Bestehende Ideen und Umfang**
1. Welche Ereigniskombinationen haben Sie schon skizziert? Ich würde sie in den Katalog (Abschnitt 2.2) einordnen.
2. Welche Disziplinen sollen abgedeckt werden: nur Gleitschirm, oder auch Hängegleiter, Speedflying, Motorschirm, Tandem, Hike & Fly?
3. Soll auch der *Flug* selbst überwacht werden (S3–S5), oder vorerst nur die Phase nach der Landung?

**Hardware und Plattform**
4. Nur Smartphone, oder auch Smartwatch, Varios und externe Sensoren (z. B. am Retter-Griff)?
5. Wo tragen Piloten das Handy typischerweise (Cockpit, Gurtzeug-Tasche, Hosentasche)? Das bestimmt die IMU-Auswertung.
6. Haben Sie eine Präferenz für die Sprache des Kerns (Kotlin Multiplatform, Rust, C++)? Welche Fähigkeiten hat die Community, die Sie ansprechen wollen?

**Alarmierung**
7. Wer soll konkret alarmiert werden: Rega direkt, Kontakte, Flugkollegen in der Nähe? In welchen Ländern?
8. Gibt es bereits Kontakte zu Rega, SHV, DHV oder Air Zermatt? Eine Vereinbarung mit der Rettung ist für einen automatischen Alarm wohl Voraussetzung.
9. Wie soll ohne Mobilfunknetz alarmiert werden?

**Daten und Validierung**
10. Gibt es Zugang zu Logs echter Unfälle oder zu Unfallberichten mit Rohdaten?
11. Welches Verhältnis von Fehlalarmen zu verpassten Unfällen ist akzeptabel? Wie lange darf der Countdown bis zur Eskalation dauern?

**Projekt und Recht**
12. Welche Open-Source-Lizenz? Apache-2.0 erlaubt die Nutzung in kommerziellen Apps; GPL/MPL erzwingt Offenheit bei Änderungen.
13. Haftung und Regulierung: Wer verantwortet einen verpassten Alarm? Disclaimer, Trägerschaft (Verein/Stiftung?), eventuell Abklärung zum Medizinprodukterecht
14. Sollen bestehende Apps (XCTrack, Flyskyhy, Gaggle …) früh angesprochen werden, damit der Algorithmus dort integriert wird?

---

## Quellen

- [SUPAIR Skymate](https://skymate.supair.com/en/) · [Skymate Brochure](https://skymate.supair.com/wp-content/uploads/2024/12/brochure-marque-skymate-en.pdf) · [XCMag zu Skymate](https://xcmag.com/gear-guide/design-insights/coupe-icare-2024-supair-skymate-system)
- [OutDare App Store](https://apps.apple.com/app/id6768607246) · [KalyndaFly App Store](https://apps.apple.com/tr/app/kalyndafly/id6801907235) · [Gaggle App Store](https://apps.apple.com/app/id1556694314) · [FlyBuddy](https://flybuddy.fr/en)
- [XCTrack Issues (GitLab)](https://gitlab.com/xcontest-public/xctrack-public/-/issues) · [Oksigenia SOS (F-Droid)](https://f-droid.org/packages/com.oksigenia.oksigenia_sos/)
- [Rega-App](https://rega.ch/en/our-missions/this-is-how-we-help-you/rega-app/regas-emergency-app) · [Rega Alarmierungsbroschüre](https://www.rega.ch/fileadmin/seiteninhalt/2_Im_Einsatz/1_So_helfen_wir_Ihnen/4_Alarmierung/200515_Rega_1414_Nr94_De_Wissen_RZ_Web.pdf)
- [Apple Crash Detection – Interview](https://www.macrumors.com/2022/10/10/iphone-14-crash-detection-apple-interview/) · [Fehlalarme (Intego)](https://www.intego.com/mac-security-blog/is-apples-crash-detection-causing-too-many-false-positives/) · [Hackaday Skisaison](https://hackaday.com/2023/02/09/ski-season-sees-apples-crash-detection-system-fire-deluge-of-false-positives)
- [Garmin Incident Detection Manual](https://www8.garmin.com/manuals/webhelp/edge1030/EN-US/GUID-F109FB24-B55D-49D2-B388-D042E7FBA965.html) · [the5krunner](https://the5krunner.com/garmin-features/safety/incident-detection/)
- [Uni Göttingen – Sensor-Fusion Emergency Rescue (PDF)](https://www.uni-goettingen.de/de/document/download/e38194a7876009f630f9656855fac512.pdf/FallDetectorCSPReady.pdf)
- [Patent Crash-Detection/Paraglider-Deployment](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/12030628)
- [Advanced Mobile Location (EENA)](https://eena.org/portfolio/advanced-mobile-location/) · [Android ELS](https://www.android.com/intl/en_us/safety/emergency-help/emergency-location-service/how-it-works/) · [Apple Forum: kein Emergency-SDK](https://developer.apple.com/forums/thread/704411) · [RapidSOS API](https://developer.rapidsos.com/node/105)
- [Apple Forum: Background Location](https://developer.apple.com/forums/thread/726945) · [Apple Forum: CMAltimeter](https://developer.apple.com/forums/thread/774541)
- [DHV Unfallstatistik 2023](https://www.dhv.de/media/seiten/02_fliegen/Sicherheit/Unfaelle/Dateien/Unfallstatistik/Gleitschirm/250_Unfallstatistik_Gleitschirm_2023.pdf) · [FANET-Übersicht](https://static.dross.net/aviation/faq/fanet/)
