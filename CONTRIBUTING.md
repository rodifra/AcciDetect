# Mitmachen bei AcciDetect

Danke für dein Interesse! AcciDetect lebt davon, dass Piloten, App-Entwickler und Fachleute für Sensorik zusammenarbeiten.

## Wie du beitragen kannst

- **Szenarien beurteilen:** Lies den Katalog in [docs/02_Konzept.md](docs/02_Konzept.md) (Abschnitt 4). Stimmen die Annahmen mit deiner Flugerfahrung überein? Was fehlt?
- **Daten liefern:** Aufzeichnungen mit Beschleunigungssensor (≥ 50 Hz), GNSS und – falls vorhanden – Barometer. Besonders wertvoll: normale Flüge (für die Fehlalarmrate) und Retter-Würfe aus Sicherheitstrainings. Bitte nur mit Einwilligung aller Beteiligten und ohne Personendaten.
- **Code:** Neue Szenarien, bessere Signalverarbeitung, Werkzeuge.

## Regeln für Code

1. **Jede Regel liefert eine Begründung** (`Reason`) mit Messwert und Schwelle in Klartext.
2. **Jede Schwelle ist ein Parameter** in `Params` mit Einheit und Beschreibung – keine Zahlen im Code verstecken.
3. **Keine Plattform-Abhängigkeiten im Kern** (`commonMain`): keine Sensoren, kein Netz, keine Uhr. Zeit kommt nur aus den Zeitstempeln der Messwerte.
4. **Grundsatz G3:** Keine Entscheidung allein auf absolute Sinkwerte oder die Geschwindigkeit über Grund stützen – die Luftmasse bewegt sich.
5. **Tests:** Jedes Szenario braucht Tests für „wird erkannt“ und für die typischen Fehlalarm-Situationen.
6. **Lizenz:** Jede neue Datei trägt den MPL-2.0-Hinweis (siehe bestehende Dateien).

## Szenario hinzufügen (Kurzanleitung)

1. Eintrag in `ScenarioCatalog` (Status `GEPLANT` → `UMGESETZT`).
2. Parameter in `Params` ergänzen.
3. Regel als `FlightEndRule` (oder später als Flug-Regel) in `scenarios/` umsetzen und in `flightEndRules` aufnehmen.
4. Tests mit `SyntheticFlight` bzw. echten Logs schreiben.
5. Mit `accidetect-replay` an einem Log prüfen, ob die Begründung verständlich ist.
