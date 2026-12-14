# AcciDetect – Konzept v0.1

Stand: 13.12.2026 · Baut auf [01_Recherche_und_Ideen.md](01_Recherche_und_Ideen.md) auf und ersetzt dessen Abschnitte 2 und 3.

---

## 0. Entscheidungen

| Thema | Entscheidung |
|---|---|
| Disziplinen | Alle (Gleitschirm, Tandem, Hike & Fly, Speedflying, Hängegleiter, Motorschirm …). Die Disziplin wird **vor der Benutzung angegeben** → eigenes Parameterprofil je Disziplin |
| Überwachung | Flug **und** Phase nach dem Flug |
| Hardware | **Das Smartphone allein muss genügen.** Achtung: Oft fehlt ein Barometer oder es ist schlecht. Zusätzliche Datenquellen werden genutzt, wenn vorhanden (Anbindung von Geräten wie bei XCTrack). **Keine zusätzlichen Sensoren**, auch keiner am Retter-Griff |
| Position des Handys | Meist im Cockpit, Hosentasche möglich |
| Kern | Kotlin Multiplatform |
| Alarmierung | Mehrere Kontakte, die **nacheinander** angegangen werden. Alle verfügbaren Kanäle (Mobilfunk, FANET, Garmin inReach, Satelliten-Notruf des Smartphones). Kanäle und Abfolge werden noch geklärt (Rega-App, Garmin) |
| **Kein Server der Trägerschaft** | Der Kern ist frei zugänglich und verursacht der Trägerschaft **weder Kosten noch Verantwortung**. Sie betreibt keinen Server. Die Zustellung der Alarme ist Sache der App (und gegebenenfalls ihres eigenen Backends) |
| Nach einem „OK“ | Die Überwachung ist für diesen Flug beendet |
| Nach dem Alarm | Ist der Alarm mit Koordinaten übermittelt, verstummt die Sirene. Die Person wird **beruhigt** und erfährt in jedem Fall, dass ein Alarm ausgelöst wurde |
| Kartendaten | Offline-Pakete pro Region sind zumutbar |
| Kollision | Andere beteiligte Fluggeräte werden über FANET informiert |
| Tandem | Der Passagier ist kein eigener Fall |
| Abwägung | **Lieber keinen Unfall verpassen als jeden Fehlalarm verhindern** |
| Countdown | Bis 60 s. Abbruch, sobald Gehen oder Rennen erkannt wird. **Schriller Alarm mit voller Lautstärke**, bevor die Kontakte alarmiert werden |
| Lizenz | **MPL-2.0** für den Kern (siehe Abschnitt 9) |
| Haftung | 1. Endnutzer, 2. App-Entwickler, 3. die noch zu gründende Trägerschaft |
| Erste Partner-Apps | XCTrack, burnairGo, HF Switzerland (Kontakte stellt der Projektinhaber her) |
| Unfalldaten | Folgen in einer späteren Stufe |

---

## 1. Grundsätze

- **G1 – Das Smartphone allein genügt:** Jedes Szenario muss mit Beschleunigungssensor, Gyroskop und GNSS funktionieren. Barometer, Vario und Verkehrsdaten machen die Erkennung genauer, sind aber nie Voraussetzung.
- **G2 – Lieber ein Fehlalarm als ein verpasster Unfall:** Bei Unsicherheit wird *zurückgefragt*. Die Rückfrage kostet wenig, weil der Pilot sie mit einem Tippen, durch Gehen oder Rennen beendet.
- **G3 – Keine Absolutwerte allein:** Die Luftmasse bewegt sich. Sinkwerte und die Geschwindigkeit über Grund zählen nur im Zusammenhang (siehe S3 in Dokument 01, Abschnitt 2.2.1).
- **G4 – Fliegen, Gehen oder Rennen nach dem Ereignis heisst: kein Unfall.** Vor jeder Rückfrage wird eine Wartezeit eingehalten, damit der Pilot aufstehen kann.
- **G5 – Jede Entscheidung ist erklärbar:** Jedes Szenario liefert eine Begründung in Klartext mit Messwerten und Schwellen.
- **G6 – Profil vor dem Flug:** Disziplin, Position des Handys (oder automatisch erkannt) und Rettungstyp bestimmen die Parameter.
- **G7 – Der Kern entscheidet, die App führt aus:** Zustände, Zeiten und Eskalationsstufen kommen aus dem Kern, damit alle Apps sich gleich verhalten. Die App zeigt an, spielt Töne ab und versendet.
- **G8 – Fehlende Daten sind auch eine Information:** Fällt ein Sensor oder die Verbindung aus, sinkt die Aussagekraft einzelner Merkmale. Das wird ausgewiesen, nicht verschwiegen.

---

## 2. Sensoren und Datenquellen

| Quelle | Verfügbar | Nutzung | Hinweise |
|---|---|---|---|
| Beschleunigungssensor | immer | Aufprall, Lastvielfaches, Schritte, Pendeln, freier Fall | 50–100 Hz anstreben |
| Gyroskop | fast immer | Drehrate, koordinierte vs. unkoordinierte Drehung | |
| GNSS | immer | Position, Geschwindigkeit, **vertikale Geschwindigkeit** (Doppler) | Die vertikale Geschwindigkeit aus dem Doppler-Effekt ist recht genau; die GNSS-Höhe ist ungenau (±10–20 m) |
| Barometer | **optional**, Qualität sehr unterschiedlich | Vario, Höhe | Qualität laufend schätzen (Rauschen, Abgleich mit GNSS). Im Cockpit bzw. in der Tasche verfälscht der Staudruck die Messung |
| Vario ohne Barometer | berechnet | GNSS-Vertikalgeschwindigkeit + Beschleunigung, fusioniert mit Kalman-Filter | Ersatz, wenn kein Barometer vorhanden ist |
| Aktivitätserkennung der Plattform | optional | Gehen, Rennen, Fahrzeug | Nur zusätzliche Bestätigung. Die eigene Schrittzählung im Kern ist die Hauptquelle (erklärbar und überall gleich) |
| Externe Geräte über die App | optional | Barometer und Vario eines Varios, Verkehr (FLARM, FANET, ADS-L), FANET-Status | Die App reicht die bereits gelesenen Daten weiter; der Kern liest keine Geräte selbst |
| Verkehr über Internet | optional | OGN, ADS-L-Empfänger, SafeSky | Verzögerung und Ungenauigkeit beachten |
| Kartendaten (offline) | Download | Landbarkeitskarte, Geländemodell, Landeplätze | siehe Abschnitt 3 |
| Bedienung | immer | Tippen, Entsperren, „Flug beenden“ | Meldet die App |

**Position des Handys:** Die Position wird automatisch erkannt und kann manuell festgelegt werden.
- Im **Cockpit** bewegt sich das Handy mit dem Gurtzeug und ist ideal für Lastvielfaches und Drehung.
- In der **Hosentasche** überlagern Beinbewegungen die Messung im Flug, die Schritterkennung nach der Landung ist dafür sehr gut.

**Korrektur:** Android liefert keine vertikale Geschwindigkeit aus dem Doppler-Effekt, iOS schon. Ohne Barometer schätzt der Kern sie auf Android grob aus der GNSS-Höhe und verwendet dann grössere Toleranzen (Parameter `…_grob`).

### 2.1 Sensorstufen: was das System mit welchen Sensoren kann

Der Kern ist **modular**. Er läuft mit einem Minimum an Sensoren und wird mit jeder zusätzlichen Quelle zuverlässiger. Jeder Baustein sagt selbst,
- welche Quellen er **zwingend braucht** (fehlt eine, ist er aus und das wird angezeigt) und
- welche Quellen ihn **verbessern** (fehlen sie, läuft er eingeschränkt).

**Minimum: GNSS + Bewegungssensor (Beschleunigung und Gyroskop).** Beide sind in praktisch jedem Smartphone vorhanden. Die Beschleunigung braucht es für Aufprall und Schritte, das Gyroskop für Drehungen im Flug (geplante Szenarien F1–F3).

Der Kern erkennt die vorhandenen Quellen **selbst** aus den eintreffenden Messwerten (Grundsatz G8). Bei jeder Änderung meldet er das Ereignis `SensorsChanged` mit einer Fähigkeitsübersicht. Die App zeigt diese dem Piloten an, z. B. „Minimum erfüllt + Barometer. Aktiv: … Fehlender Sensor für: …“. Fällt ein Sensor im Flug aus, ändert sich die Übersicht ebenfalls.

**Bausteine** (Stand im Code: `ModuleCatalog`):

| Art | Wirkung |
|---|---|
| Grundfunktion | Flugphase und Vario |
| Entwarnung | Gehen, Rennen, erneuter Flug oder Bedienung beendet die Überwachung |
| Szenario | Setzt die **Grundstufe** des Verdachts (z. B. E1 → HOCH) |
| Verstärker | Hebt den Verdacht um eine Stufe |
| Abschwächer | Senkt den Verdacht um eine Stufe |
| Hinweis | Baustein nicht ausgewertet, weil ein Sensor fehlt; erscheint in der Begründung |

**Verrechnung beim Flugende:** Grundstufe = höchste Stufe der Szenarien (sonst KEINE). Jeder Verstärker hebt um eine Stufe, jeder Abschwächer senkt um eine. Ein Szenario mit HOCH sinkt höchstens auf ERHÖHT (G2: lieber eine Rückfrage zu viel). Die Stufe bestimmt die Wartezeit bis zur Rückfrage:

| Verdacht | Wartezeit (Standard) |
|---|---|
| HOCH | 20 s |
| ERHÖHT | 120 s |
| KEINE | 300 s (N1) |
| NIEDRIG | 600 s |

Ohne Rückfrage bleibt kein Flugende: auch bei NIEDRIG fragt der Kern nach, wenn keine Fortbewegung folgt.

**Übersicht** (● voll, ◐ eingeschränkt, – nicht möglich; jede Stufe enthält die vorherige). Erzeugt mit `accidetect-replay --sensoren`:

| Baustein | Art | Stand | Minimum | + Barometer | + Karten | + Verkehr |
|---|---|---|---|---|---|---|
| P1 Flugphase (Start, Flugende) | Grundfunktion | umgesetzt | ◐ | ◐ | ● | ● |
| P2 Vario | Grundfunktion | umgesetzt | ◐ | ● | ● | ● |
| C1 Gehen oder Rennen | Entwarnung | umgesetzt | ● | ● | ● | ● |
| C2 Erneuter Flug | Entwarnung | umgesetzt | ● | ● | ● | ● |
| C3 Bedienung | Entwarnung | umgesetzt | ● | ● | ● | ● |
| E1 Harter Aufprall | Szenario | umgesetzt | ● | ● | ● | ● |
| N1 Lange keine Fortbewegung | Szenario | umgesetzt | ● | ● | ● | ● |
| E5 Startunfall | Szenario | geplant | ● | ● | ● | ● |
| F1 Spirale, Autorotation, Twist | Szenario | geplant | ◐ | ◐ | ● | ● |
| F2 Kollaps oder Stall in Bodennähe | Szenario | geplant | ◐ | ◐ | ● | ● |
| F3 Abstieg am Rettungsschirm | Szenario | geplant | ◐ | ● | ● | ● |
| F4 Kollision | Szenario | geplant | – | – | – | ● |
| H2 Handy verloren | Szenario | geplant | ◐ | ● | ● | ● |
| N2 Gerät verstummt | Szenario | geplant | ● | ● | ● | ● |
| M1 Aufsetzverhalten | Verstärker/Abschwächer | umgesetzt | – | ● | ● | ● |
| E2 Flugende über Grund (Baum, Seil) | Verstärker | geplant | – | – | ● | ● |
| E3 Nicht landbares Gelände | Verstärker | geplant | – | – | ● | ● |
| E4 Wasser | Verstärker | geplant | – | – | ● | ● |
| M2 Bekannter Landeplatz | Abschwächer | geplant | – | – | ● | ● |
| H1 Handy abgelegt | Abschwächer | geplant | ● | ● | ● | ● |

**Was das System nicht kann, in Klartext:**
- *Nur Minimum:* Ein Flugende ohne Aufprall und ohne anschliessendes Gehen (z. B. Baumlandung) wird **nur über N1** erkannt, also nach der Wartezeit von 5 min. Ob jemand in einem Baum hängt, kann das System nicht unterscheiden.
- *Mit Barometer:* Zusätzlich lässt sich erkennen, ob vor dem Aufsetzen ein Flare gemacht wurde (M1). Das verkürzt bei einem harten Aufsetzen die Wartezeit auf 2 min.
- *Mit Karten:* Das Gelände am Flugende (Wald, Fels, Wasser, Landeplatz) verstärkt oder schwächt ab. Die **Höhe über Grund** ist dagegen kein sicheres Merkmal: GNSS-Höhe (±10–20 m), Geländemodell und Baumhöhenkarte haben Fehlerbereiche, die sich überlappen. 18 m über Grund und „am Boden“ sind damit nicht sicher unterscheidbar. E2 wirkt deshalb nur als **Verstärker**, nie als alleiniger Auslöser.
- *Mit Verkehrsdaten:* Erst damit sind Kollisionen (F4) erkennbar.

**Neue Bausteine** werden im Katalog eingetragen (mit `requires` und `improvedBy`) und als `FlightEndModule` umgesetzt. In Fähigkeitsübersicht, Begründungen und Tracking erscheinen sie dann automatisch.

---

## 3. Landbarkeitskarte (Bodenbeschaffenheit)

Landungen sind nur dort möglich, wo es keine Hindernisse gibt. Eine vorberechnete Karte beurteilt jeden Ort:

| Klasse | Quellen (Beispiele) |
|---|---|
| **Nicht landbar** | Wald (OSM `landuse=forest`, `natural=wood`), Gebäude, Felsen, Geröll und Wände (`natural=bare_rock/scree/cliff`), Gletscher, Wasser, Hang steiler als N° (Geländemodell) |
| **Hindernis in der Luft** | Stromleitungen (`power=line`), Seilbahnen (`aerialway=*`) – relevant für das Hängen über Grund |
| **Bedingt landbar** | Hang mittlerer Steilheit, Siedlungsrand, kleine Lichtungen |
| **Landbar** | Wiese, Feld |
| **Landeplatz** | Datenbanken der Fluggebiete (SHV, DHV, paraglidingearth; Lizenz klären) |

- Höhe über Grund = GNSS- bzw. Baro-Höhe minus Geländemodell (Copernicus GLO-30 weltweit, swissALTI3D für die Schweiz). Eine **Karte der Baumhöhen** (z. B. ETH Global Canopy Height, 10 m) kann einen Hinweis geben. Weil sich die Fehlerbereiche von GNSS-Höhe, Geländemodell und Baumhöhe überlappen, ist ein Hängen im Baum daraus aber **nicht sicher** erkennbar (siehe 2.1).
- Die Ungenauigkeit von GNSS (5–15 m) wird berücksichtigt. Bewertet wird der *Anteil* nicht landbarer Fläche in einem Kreis mit dem Radius der aktuellen Genauigkeit, nicht ein einzelner Punkt.
- Wirkung: Landet der Pilot in nicht landbarem Gelände, ist das ein **starker Verstärker** des Verdachts. Eine Landung in landbarem Gelände schliesst einen Unfall *nicht* aus, zum Beispiel einen harten Aufprall auf einer Wiese.
- Die Karten werden als regionale Offline-Pakete vorberechnet und heruntergeladen; vor Ort gibt es oft kein Netz.

---

## 4. Szenarien (überarbeiteter Katalog)

### 4.1 Übersicht

| ID | Szenario | Kurzlogik | Alt |
|---|---|---|---|
| **F1** | Spirale, Autorotation, Twist | Drehrate hoch + Lastvielfaches oder unkoordinierte Drehung, ohne Ausleitung bis in Bodennähe | S4 |
| **F2** | Kollaps oder Stall in Bodennähe | Ruck- oder Gier-Signatur, Flugzustand gestört, wenig Höhe über Grund | S5 |
| **F3** | Abstieg am Rettungsschirm | Kette A + B + C (Dokument 01, Abschnitt 2.2.1), **ohne** Sensor am Retter-Griff | S3 |
| **F4** | **Kollision bzw. Annäherung** | Sehr nahe Begegnung laut Verkehrsdaten, danach Anomalie (siehe 4.2) | neu |
| **E1** | Harter Aufprall | Aufprallspitze > X g, danach keine Fortbewegung | S1 |
| **E2** | Flugende über Grund (Baum, Seil, Wand) | Flug endet bei deutlich positiver Höhe über Grund bzw. im Bereich der Baumhöhe. **Nur Verstärker**, weil sich die Fehlerbereiche überlappen (2.1) | S2 |
| **E3** | Flugende in nicht landbarem Gelände | Landbarkeitskarte (Abschnitt 3) | S7 |
| **E4** | Wasser | Flugende auf einer Wasserfläche, GNSS bricht ab | S8 |
| **E5** | Startunfall | Startlauf, kurzer Flug, abruptes Ende | S6 |
| **N1** | **Lange keine Fortbewegung nach dem Flug** | Unabhängig von der Höhe (siehe 4.3) | neu |
| **N2** | Gerät verstummt | Nur für Partner-Apps mit eigenem Live-Tracking-Backend: letzte Meldung auffällig, danach Stille. Der Kern liefert die Regel, das Backend der App führt sie aus | S9 |
| **H1** | **Sicher gelandet, Handy abgelegt** | Sonderfall gegen Fehlalarme (siehe 4.4) | neu |
| **H2** | **Handy verloren** | Sonderfall (siehe 4.5) | neu |

Entfallen sind S10 (aufgegangen in N1) und S11 (Sensor am Retter-Griff, keine zusätzlichen Sensoren).

### 4.2 F4 – Kollision mit einem anderen Fluggerät

**Daten:** Verkehr aus FLARM, FANET, OGN und ADS-L, über ein angeschlossenes Gerät oder das Internet. Jeder Datensatz enthält Kennung, Typ, Position, Geschwindigkeitsvektor, Zeitstempel, Quelle und geschätzte Genauigkeit.

**Logik**
1. **Nahbegegnung:** Der kleinste Abstand (Closest Point of Approach) unterschreitet d (z. B. 15–25 m, Parameter). d wird um die Ungenauigkeit der Positionen und die Verzögerung der Quelle erweitert.
2. **Und** innerhalb von t s (z. B. 10 s) eine Anomalie:
   - beim **eigenen** Gerät: Aufprallspitze in der Luft, abrupte Drehung, Verlust des Flugzustands (F1–F3), plötzliche Änderung des Sinkens,
   - **oder** beim **anderen** Fluggerät: Seine Spur bricht ab oder zeigt starkes Sinken.
3. Daraus folgt ein hoher Verdacht. Die Begründung nennt das andere Fluggerät mit Kennung und Typ.

**Wichtig:** Eine Annäherung allein löst nichts aus. Im Thermik-Pulk sind Abstände von 20–50 m normal.

**Ohne Verkehrsdaten:** Eine Aufprallspitze in der Luft, gefolgt von gestörtem Flugzustand, wird über F1–F3 erkannt. Es fehlt nur der Hinweis auf das andere Fluggerät.

**Zusatz:** Gerät das andere Fluggerät ebenfalls in eine Anomalie, sollte die Meldung beide Beteiligten nennen.

### 4.3 N1 – Lange keine Fortbewegung nach dem Flug

- **Start:** Der Flugzustand endet, egal auf welcher Höhe. Zwischen Baumkrone und Boden ist alles möglich.
- **Bedingung:** Seit T_N1 keine *Fortbewegung*. Fortbewegung heisst Gehen, Rennen oder Fliegen. Kleine Bewegungen zählen **nicht** als Entwarnung, denn auch ein verletzter Pilot bewegt sich.
- **T_N1 hängt vom Verdacht ab** (Parameter):

  | Lage | T_N1 (Vorschlag) |
  |---|---|
  | Auffälligkeit im Flug oder beim Flugende (F*, E*) | sofort, nach der kurzen Wartezeit |
  | Normale Landung, aber nicht landbares Gelände | 2 min |
  | Normale Landung in landbarem Gelände | 5 min |
  | Normale Landung auf einem bekannten Landeplatz | 10 min |

- N1 ist das **Auffangnetz**: Es erkennt auch Unfälle, die keine andere Signatur haben.

### 4.4 H1 – Sicher gelandet, Handy abgelegt

Ohne Gegenmassnahme würde N1 hier fälschlich auslösen.

1. **Der häufigste Fall erledigt sich selbst:** Nach einer Landung macht der Pilot fast immer Schritte, solange das Cockpit noch am Gurtzeug hängt. Damit greift G4 und die Überwachung dieses Flugs ist beendet.
2. **„Flug beenden“ in der App** (Track stoppen) wirkt ebenfalls als Entwarnung. Viele Piloten tun das ohnehin.
3. **Ablege-Signatur** als Abschwächer, nicht als Entwarnung: Das Handy wird zuerst bewegt wie von einer Hand, dann liegt es *völlig* still in stabiler Lage. Kein Mikro-Zittern und kein Atemmuster, wie es am Körper oder an einem hängenden Piloten auftreten würde. Ob sich dieses Atem- bzw. Körpersignal zuverlässig messen lässt, muss mit Daten geprüft werden.
4. **Der schrille Alarm** holt einen Piloten zurück, der in der Nähe seinen Schirm packt.
5. **Entwarnung aus der Ferne:** Nur möglich, wenn die Partner-App ein eigenes Backend hat. Sonst klärt der Kontakt die Lage, z. B. per Anruf.
6. **Die Meldung an die Kontakte enthält den Zusammenhang**, z. B.: „Normale Landung auf Landeplatz X, danach 8 s Gehen, Handy liegt seit 6 min still (vermutlich abgelegt)“. So kann ein Kontakt die Lage einschätzen, bevor er die Rettung ruft.

### 4.5 H2 – Handy verloren (im Flug herausgefallen)

**Signatur des Falls**
- **Freier Fall:** Das Lastvielfache liegt länger als t s bei ungefähr 0 g. Ein Pilot unter dem Schirm erreicht das praktisch nie über längere Zeit.
- Danach unregelmässiges **Taumeln** um alle Achsen mit sehr hoher Drehrate.
- Die vertikale Geschwindigkeit steigt weit über das, was Pilot und Schirm erreichen (z. B. > 25 m/s).
- Der Aufprall ist sehr hart, danach herrscht völliger Stillstand.

**Problem:** Ein Pilot, der ohne Schirm fällt, liefert eine ähnliche Signatur. Das ist extrem selten, aber genau der Fall, der nicht verpasst werden darf.

**Vorgehen** (nach G2)
- Der Fall wird als „Gerät vermutlich verloren – Lage unklar“ eingestuft, **mit** Eskalation an die Kontakte, aber ohne automatische Rettungsalarmierung.
- Die Meldung enthält die letzte Pilotenposition *vor* dem Fall (normaler Flug?), den Fundort des Handys und die Bitte, den Piloten auf anderem Weg zu erreichen.
- Hat die Partner-App ein eigenes Backend, kann der Pilot aus der Ferne entwarnen (z. B. über ein geliehenes Handy). Sonst ruft er seine Kontakte an.
- Dieselbe Logik gilt für ein Handy, das am Boden aus der Tasche fällt (kurzer Fall, ca. 1 m), *nachdem* bereits Gehen erkannt wurde. Dann ist die Überwachung ohnehin beendet.

### 4.6 Entwarnung (G4 im Detail)

| Signal | Bedingung (Parameter) | Fallstricke |
|---|---|---|
| **Gehen** | Regelmässige Schrittfrequenz 1,4–2,5 Hz, mindestens N Schritte in T s, wenn möglich mit Ortswechsel laut GNSS | Pendeln im Baum hat eine tiefere Frequenz und keinen Ortswechsel. Schleifen durch den Schirm ist unregelmässig und ohne Schrittmuster |
| **Rennen** | Schrittfrequenz 2,5–3,5 Hz, höhere Spitzen | |
| **Fliegen** | Flugzustand wieder erkannt (Fluggeschwindigkeit, Gleitflug, Steigen) | Ein Toplanding mit erneutem Start ist eine normale Entwarnung |
| **Skifahren** (Speedriding) | Profil-spezifisch | |
| Bedienung des Handys | Entsperren, Tippen | Nur bei aktiver Rückfrage als „OK“; sonst Abschwächer (könnte eine helfende Person sein) |
| „Flug beenden“ | Durch den Piloten in der App | |
| Fahrt im Fahrzeug | Abschwächer | Kann auch der Abtransport nach der Rettung sein; ist dann irrelevant |

---

## 5. Ablauf und Übergabe an die App

### 5.1 Stufen

| Stufe | Name | Was passiert | Übergabe an die App |
|---|---|---|---|
| 0 | Beobachten | Normaler Flug, Merkmale werden laufend berechnet | Nur Status (Phase) |
| 1 | **Voralarm** | Verdacht im Flug (F1–F4) | Ereignis `Voralarm` → App erhöht die Tracking-Rate, hält das Gerät wach und speichert Rohdaten mit hoher Frequenz. Optional stille Benachrichtigung an Flugkollegen |
| 2 | **Wartezeit** | Flugende erkannt, Wartezeit läuft (z. B. 20–60 s, abhängig vom Verdacht) | `Flugende(Verdacht, Begründung)` |
| 3 | **Rückfrage** | Countdown von bis zu 60 s: Vibration, Ton, Anzeige „Alles OK?“ | `Rückfrage(Frist)` → App zeigt und spielt ab |
| 4 | **Schriller Alarm** | Letzter Abschnitt des Countdowns (z. B. letzte 20 s): volle Lautstärke, schrill | `Sirene` |
| 5 | **Alarm an Kontakte** | Kontakte nacheinander, jeweils bis zur Bestätigung (falls der Kanal eine kennt) oder bis die Frist abläuft | `Alarm(Kontakt n, Nachricht)` → Versand durch die App über die verfügbaren Kanäle (Abschnitt 6) |
| 5a | **Alarm übermittelt** | Sobald ein Alarm mit Koordinaten nachweislich zugestellt ist: Sirene aus, **beruhigende Anzeige bzw. Ansage**, z. B. „Alarm wurde ausgelöst und deine Position übermittelt. Bleib ruhig, Hilfe ist informiert.“ Abfolge der Kontakte läuft im Hintergrund weiter | `AlarmZugestellt` → App beendet Sirene und zeigt die Meldung |
| 6 | Rettung | Ein Kontakt alarmiert die Rettung. Später direkt, falls eine Vereinbarung mit den Rettungsorganisationen besteht | – |
| ✓ | **Entwarnung** | Jederzeit durch G4, „OK“ oder Abbruch aus der Ferne | `Entwarnung(Grund)` → laufende Alarme werden widerrufen und die Kontakte informiert |

Beispiel eines Zeitablaufs (harter Aufprall, Pilot reagiert nicht):

```
t=0      Flugende mit Aufprallspitze 8 g (E1)       → Verdacht HOCH, Stufe 2, Wartezeit 20 s
t=20 s   keine Fortbewegung                         → Stufe 3, Rückfrage, Countdown 60 s
t=60 s                                              → Stufe 4, Sirene mit voller Lautstärke
t=80 s   keine Reaktion                             → Stufe 5, Kontakt 1 (Frist 3 min)
t=260 s  Kontakt 1 bestätigt nicht                  → Kontakt 2 …
```

### 5.2 Wer macht was?

- **Der Kern** führt Zustände, Zeiten und Stufen und erzeugt Ereignisse mit Begründung. Er nutzt **die Zeitstempel der Daten**, nicht die Uhr des Geräts. Dadurch lassen sich aufgezeichnete Flüge exakt gleich nachspielen.
- **Die App** führt aus: Anzeige, Ton, Versand. Sie meldet Ergebnisse zurück: Pilot hat abgebrochen, Nachricht gesendet, Kontakt hat bestätigt.
- **Kein Server der Trägerschaft.** Der Kern kennt nur abstrakte Kanäle: Die App meldet, welche Kanäle sie hat und ob ein Kanal Bestätigungen liefert. Ohne Bestätigung geht der Kern nach Ablauf der Frist zum nächsten Kontakt.
- **Folgen, die offen benannt werden müssen:**
  - Ist das Handy zerstört oder ohne Netz, kann nur noch ein Backend der App (N2) oder FANET helfen.
  - **Auf dem iPhone kann eine App ohne jedes Backend Kontakte nicht automatisch erreichen**: Sie kann keine SMS ohne Tippen senden und nicht automatisch anrufen. Möglich bleiben das Backend der Partner-App, eine Übergabe an die Rega-App (Abschnitt 6) und FANET.
  - Auf Android sind SMS und Anrufe ohne Zutun möglich, unterliegen aber den Berechtigungsregeln von Google Play.

### 5.3 Einschränkungen der Plattformen beim Alarm

- **Android:** Über den Audiokanal für Alarme lässt sich die volle Lautstärke erzwingen. Für SMS ohne Zutun des Nutzers braucht es die Berechtigung `SEND_SMS`, die Google Play nur in Ausnahmen erlaubt. Die Richtlinie muss geprüft werden.
- **iOS:** Volle Lautstärke trotz Stummschaltung gibt es nur mit dem Entitlement **Critical Alerts**. Apple prüft jede App einzeln, ausserdem muss der Nutzer zustimmen. Laut Entwicklerberichten ist der Ton auf rund 30 s begrenzt, er muss also wiederholt werden. Jede Partner-App muss das Entitlement selbst beantragen. iOS sendet keine SMS ohne Tippen des Nutzers (siehe 5.2).
- **Hintergrundbetrieb:** Dafür ist die App zuständig (aktive Ortung im Hintergrund). Der Kern meldet, wenn Daten ausbleiben (G8).

---

## 6. Alarmierungswege

| Weg | Automatisch möglich? | Stand |
|---|---|---|
| Backend der Partner-App → Kontakte (Push, SMS, Anruf) | Ja, falls die App ein Backend hat | Verantwortung der App, nicht der Trägerschaft |
| **Rega-App** | Unklar. Die Rega-App hat bereits eine **Aktivitätsüberwachung**: Reagiert der Nutzer nicht oder bewegt er sich längere Zeit nicht, werden bis zu drei Notfallkontakte automatisch angerufen (Funktion für Gönner). Sie überträgt Koordinaten und Akkustand an die Einsatzzentrale und weicht ohne Datennetz auf SMS aus. Eine öffentliche Schnittstelle für Drittanbieter wurde nicht gefunden | **Bei der Rega anfragen:** Könnte AcciDetect einen Verdacht an die Rega-App übergeben (z. B. per Deep Link oder SDK), damit sie ihre Kontakte bzw. die Einsatzzentrale alarmiert? Das würde die Lücke auf dem iPhone schliessen |
| **Garmin Response** (Notrufzentrale, früher GEOS IERCC) | Unklar. Andere Anbieter (z. B. Zoleo) lassen ihre Notrufe laut Berichten über die Garmin-Zentrale abwickeln | Bei Garmin anfragen: Zusammenarbeit für Smartphone-Alarme bzw. inReach-Anbindung |
| SMS direkt vom Handy | Nur Android (Play-Richtlinie) | Rückfallebene |
| **FANET** | Ja, wenn ein FANET-Gerät angeschlossen ist. Die Bodenmeldungen (Typ 7) kennen einen Status *„Distress call automatically“*. OGN-Empfänger leiten ihn weiter, und flyXC markiert solche Spuren als Notfall | Klären, ob die Geräte das Senden über ihre Schnittstelle erlauben. XCTrack unterstützt die FANET-Bodenmeldungen laut eigenem Issue noch nicht |
| **Garmin inReach** | Unklar. Garmin bietet Integratoren eine Bluetooth-API an (auf Anfrage); ob darüber ein SOS ausgelöst werden kann, ist nicht dokumentiert | Bei Garmin anfragen |
| Satelliten-Notruf des Smartphones (iOS, Android) | **Nein.** Keine Schnittstelle für Drittanbieter-Apps, höchstens der Hinweis an den Nutzer | Nur manuell |
| Rega bzw. 112 direkt | Nein (keine API) | Vereinbarung mit den Rettungsorganisationen anstreben |

---

## 7. Disziplin-Profile

| Disziplin | Besonderheiten für die Erkennung |
|---|---|
| Gleitschirm | Basisprofil |
| Tandem | Höhere Flächenbelastung und Geschwindigkeiten; zwei Personen (nur das Handy des Piloten wird überwacht) |
| Hike & Fly | Gehen *vor* dem Start darf die Startphase nicht stören; Starts an unüblichen Orten |
| Speedflying / Speedriding | Hohe Geschwindigkeiten nahe am Gelände; nach der Landung oft Skifahren (eigenes Muster für Fortbewegung) |
| Hängegleiter | Liegende Position, andere Lage des Handys; höhere Fluggeschwindigkeiten; Landung auf den Füssen oder auf Rädern |
| Motorschirm, Trike | Motorvibration im Beschleunigungssensor (nützlich: plötzliches Verstummen des Motors). Start aus der Ebene; Landung auf Strassen bzw. Feldern |
| Rettungstyp (für alle) | Rundkappe, Kreuzkappe, steuerbar (Rogallo, Beamer …), unbekannt |

---

## 8. Architektur (Kotlin Multiplatform)

```
accidetect/
├─ core-model        Datentypen: Messwerte, Profil, Parameter, Ereignisse, Begründung
├─ core-features     Signalverarbeitung: Vario-Fusion, Windschätzung, Schritte, Lastvielfaches, Drehung …
├─ core-detectors    Einzelne Ereignisse mit Schwellwerten
├─ core-scenarios    Regelsprache in YAML (Parser + Auswertung), Szenarien F*/E*/N*/H*
├─ core-escalation   Zustandsautomat der Stufen 0–6, Entwarnung
├─ core-geo          Landbarkeitskarte, Geländemodell, Landeplätze (Offline-Pakete)
├─ api               Öffentliche Schnittstelle für Android (Kotlin) und iOS (Swift über das KMP-Framework)
├─ tools-replay      Aufgezeichnete Flüge abspielen, Zeitleiste mit Ereignissen anzeigen (JVM, Desktop/Web)
└─ tools-dataset     Logformat, Beschriftung, Auswertung (Erkennungsrate, Fehlalarme)
```

Entwurf der Schnittstelle:

```kotlin
class AcciDetect(profile: PilotProfile, params: ParameterSet) {
    fun onSample(sample: Sample)          // Imu, Gnss, Baro, Traffic, ExternalVario, Tick …
    fun onUserAction(action: UserAction)  // ImOk, NeedHelp, EndFlight, RemoteCancel
    fun onActionResult(r: ActionResult)   // SirenPlaying, AlarmSent(n), AlarmDelivered(n), ContactAcknowledged(n)
    // Ereignisse über einen Listener (statt Flow): einfacher aus Swift nutzbar, keine Coroutines nötig
    // Phase, FlightEnded, AskPilot, Siren, Alarm, AlarmDelivered, ContactAcknowledged, AllContactsTried, AllClear
}
// Umgesetzt im Grundgerüst: core/src/commonMain/kotlin/org/accidetect/core/AcciDetect.kt
// Jedes DetectionEvent enthält: Zeitpunkt, Szenario-IDs, Begründung (Merkmal, Messwert, Schwelle), Sicherheit
```

---

## 9. Lizenz und Haftung

**GPL vs. MPL – Empfehlung: MPL-2.0 für den Kern**
- Mit der **GPL** müsste jede App, die den Kern einbindet, ebenfalls unter GPL stehen. XCTrack ist meines Wissens Freeware, aber nicht quelloffen; das müsste bestätigt werden. Ausserdem gilt die GPL als schwer vereinbar mit den Bedingungen des App Stores. Beides würde die Verbreitung bremsen.
- Die **MPL-2.0** wirkt auf Ebene der Dateien: Wer den Kern verändert, muss die Änderungen offenlegen. Die App selbst darf geschlossen bleiben. Das passt zum Ziel, dass möglichst viele Apps den Kern nutzen und Verbesserungen an den Kern zurückfliessen.
- Szenario- und Parameterdateien ebenfalls unter MPL-2.0. Ein Datensatz später z. B. unter CC BY 4.0. **Flugdaten sind Personendaten** (DSGVO bzw. revDSG), Unfalldaten möglicherweise Gesundheitsdaten. Es braucht eine ausdrückliche Einwilligung und eine Anonymisierung.

**Haftung** (keine Rechtsberatung): Damit die Reihenfolge Endnutzer → App-Entwickler → Trägerschaft greift, braucht es:
- den Gewährleistungsausschluss der Lizenz (in der MPL enthalten),
- Nutzungsbedingungen in jeder App mit ausdrücklicher Zustimmung und dem klaren Hinweis „ergänzendes Hilfsmittel, kein Ersatz für Notfallgeräte“,
- eine Dokumentation der bekannten Grenzen,
- eine rechtliche Prüfung vor der ersten Veröffentlichung (Schweiz: Produktehaftpflichtgesetz, OR).

---

## 10. Offene Fragen

**Beantwortet am 13.12.2026** (eingetragen in Abschnitt 0): kein Server der Trägerschaft, Überwachung nach „OK“ beendet, Sirene verstummt nach übermitteltem Alarm und die Person wird beruhigt, Offline-Karten ja, FANET-Information bei Kollision ja, MPL-2.0 ja, Tandem-Passagier kein eigener Fall.

**Noch abzuklären** (durch den Projektinhaber):
1. **Rega:** Gibt es eine Schnittstelle zur Rega-App (Deep Link, SDK) oder ist eine Zusammenarbeit denkbar? Die Aktivitätsüberwachung der Rega-App mit bis zu drei Kontakten deckt sich weitgehend mit Stufe 5.
2. **Garmin:** Zusammenarbeit mit Garmin Response und Anbindung von inReach über die Bluetooth-API (auf Anfrage) – kann darüber automatisch ein SOS ausgelöst werden?
3. **Kanäle und Abfolge der Kontakte:** Welche Kanäle, wie lange pro Kontakt, was nach dem letzten Kontakt? Hängt stark von 1 und 2 ab.
4. **iPhone ohne Backend:** Akzeptieren wir, dass eine iOS-App ohne eigenes Backend und ohne Rega-Übergabe die Kontakte nicht automatisch erreichen kann? Oder wird ein Backend für iOS-Partner-Apps zur Voraussetzung?

---

## Quellen (neu in diesem Dokument)

- [FANET-Protokoll (glidernet/ogn-aprs-protocol)](https://github.com/glidernet/ogn-aprs-protocol/blob/master/FANET.protocol.txt) · [FANET-Protokoll (3s1d/fanet-stm32)](https://github.com/3s1d/fanet-stm32/blob/master/Src/fanet/radio/protocol.txt) · [flyXC: Notfall-Flag für FANET](https://github.com/vicb/flyXC/pull/490) · [XCTrack Issue #380 FANET](https://gitlab.com/xcontest-public/xctrack-public/-/issues/380)
- [Rega-App](https://www.rega.ch/en/our-missions/this-is-how-we-help-you/rega-app) · [Rega FAQ](https://www.rega.ch/de/ueber-uns/faq.aspx?kid=76) · [Garmin Response / Interactive SOS](https://www.garmin.com/en-US/inreach-professional/interactive-sos-and-garmin-response-team/) · [Panbo: Garmin kauft GEOS](https://panbo.com/garmin-buys-geos-good-or-bad-for-send-distress-services/)
- [Garmin inReach Developer Portal](https://developer.garmin.com/inreach-portal/overview/) · [Garmin IPC Inbound](https://developer.garmin.com/inReach/IPC_Inbound.pdf)
- [Apple: Interruption Level Critical](https://developer.apple.com/tutorials/data/documentation/usernotifications/unnotificationinterruptionlevel/critical.md) · [Critical Alerts: Dauer des Tons](https://developer.apple.com/forums/thread/783705) · [Critical Alerts Entitlement](https://newly.app/articles/critical-alerts-entitlement)
