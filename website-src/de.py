"""German texts of the website (Swiss spelling: ss instead of ß). Values are HTML."""

T = {
    "title": "AcciDetect – Unfallerkennung für Gleitschirm-Apps",
    "description": "Offener Kern zur Erkennung von Gleitschirmunfällen für Android- und iPhone-Apps: fragt nach einem auffälligen Flugende nach und alarmiert, wenn niemand antwortet. Nicht-kommerziell, in Entwicklung.",
    "nav_label": "Inhalt",
    "nav_why": "Warum",
    "nav_flow": "Ablauf",
    "nav_sensors": "Sensoren",
    "nav_test": "Testen",
    "nav_track": "Live-Tracking",
    "track_h2": "Live-Tracking der Testflüge",
    "track_p": "Wer die Test-App nutzt, kann seinen Flug live auf einer Karte zeigen: Position, Spur, aktuelle Alarmstufe und jedes Ereignis mit Begründung. Den Link zur Karte öffnet die App mit «Open tracking map» oder teilt ihn mit «Share map link». Er enthält die zufällige Geräte-ID; ohne sie ist nichts zu sehen.",
    "track_label": "Geräte-ID (steht in der App unter «Test tracking»)",
    "track_btn": "Karte öffnen",
    "track_note": "Vor der Karte bestätigen Sie mit einem Klick, dass Sie ein Mensch sind. Die Prüfung läuft im Browser, ohne Drittanbieter. Nur für Tests – kein Alarmierungsdienst.",
    "nav_join": "Mitmachen",
    "nav_disclaimer": "Hinweise",
    "nav_privacy": "Datenschutz",
    "lang_label": "Sprache",

    "h1": "Die vorhandenen Sensoren für mehr Sicherheit nutzen",
    "lead": "AcciDetect ist ein offener Kern, den Flug-Apps auf Android und iPhone einbauen können. Er liest GNSS, Bewegungssensor und, wenn vorhanden, Barometer. Nach einem auffälligen Flugende fragt er nach und alarmiert, wenn niemand antwortet. Wer weggeht oder wegrennt, ist ok.",
    "status_note": "Stand Dezember 2026: Entwurf und Testphase. Die Schwellwerte sind erste Annahmen, noch nicht mit echten Flügen geprüft. Nicht für den Ernstfall.",
    "scene_label": "Gezeichnete Alpenlandschaft. Ein Gleitschirm startet links auf einem Grat, die Flugspur führt hinunter auf eine Wiese. Dort Aufprall mit 8 g, danach folgen Rückfrage, Sirene und Alarm an zwei Kontakte.",
    "scene_caption": "Gezeichnet nach der Replay-Demo des Projekts: synthetischer Testflug mit hartem Aufprall, ausgewertet vom Kern. Zeiten ab Aufzeichnungsbeginn.",

    "why_h2": "Warum es AcciDetect braucht",
    "why_intro": "Gleitschirmunfälle passieren oft dort, wo niemand hinsieht: im Wald, in einer Rinne, hinter der nächsten Krete. Entscheidend ist dann, wie schnell jemand davon erfährt.",
    "why1_h": "Uhr und Handy sind nicht fürs Fliegen gebaut",
    "why1_p": "Die Unfall- und Sturzerkennung von Smartwatches und Smartphones ist auf Autounfälle und Stürze im Alltag ausgelegt. Im Flugsport sind Beschleunigungen, Höhen und Geschwindigkeiten ganz anders. Sie eignet sich darum nur sehr bedingt und kann bereits bei nicht perfekten Landungen falsch auslösen oder einen Unfall ohne harten Aufprall übersehen, etwa eine Baumlandung. Ein SOS-Knopf hilft nur, wenn man ihn noch drücken kann.",
    "why2_h": "Allein unterwegs heisst: niemand merkt es",
    "why2_p": "Viele Pilotinnen und Piloten fliegen allein, gerade auf Strecke. Wer nach einem Unfall nicht mehr selbst alarmieren kann, wird gar nicht gefunden, oder erst, wenn das Ausbleiben jemandem auffällt, zufällig jemand vorbeikommt oder man zufällig im Live-Tracking beobachtet wird. Bis dahin vergeht wertvolle Zeit, die bei schweren Verletzungen entscheidend ist.",
    "why3_h": "Mehr Sicherheit in Wettbewerben",
    "why3_p": "In Wettbewerben verlassen sich die Teilnehmenden auf die Organisation. In der Vergangenheit hätte bei Unfällen, die zu spät alarmiert wurden, wohl manch tragischer Ausgang verhindert werden können. Mit einer einfach verständlichen Statusanzeige und klaren Hinweisen auf mögliche Unfälle wird der Sport sicherer.",
    "why_closing": "AcciDetect ist ein offener Kern, den jede Flug-App einbauen kann. So muss nicht jede App diese Lücke allein schliessen, und alle profitieren von denselben geprüften Regeln.",

    "flow_h2": "Der Kern sagt immer, warum",
    "flow_p": "Jede Entscheidung kommt mit Begründung: welcher Baustein, welcher Messwert, welche Schwelle. Die App zeigt sie an, das Tracking zeichnet sie auf. So lässt sich jeder Alarm und jede Entwarnung im Nachhinein verstehen, und die Schwellen lassen sich gezielt anpassen.",
    "log": """00:00:15  Phase: FLUG
00:03:21  Flugende erkannt, <span class="r">Verdacht HOCH</span>
          ● [E1] Aufprallspitze 8.0 g (Schwelle 6.0 g),
                 1.0 s vor dem Flugende
00:03:26  RÜCKFRAGE „Alles OK?“, Frist 60 s
          ● [N1] Seit 0.3 min keine Fortbewegung
00:04:06  <span class="r">SIRENE</span> mit voller Lautstärke
00:04:26  <span class="r">ALARM an Kontakt 1</span>, Position ±5 m
00:07:26  ALARM an Kontakt 2""",
    "log_caption": "Ausgabe der Replay-Demo, gekürzt um die Sensormeldungen.",
    "phone_label": "Handy mit der Rückfrage der Test-App: Alarm in 42 Sekunden, Knöpfe Alles OK und Hilfe",
    "phone_warn": "Test-App – ersetzt keine Notfallalarmierung",
    "phone_state": "NACH_DEM_FLUG · RÜCKFRAGE",
    "phone_countdown": "Alarm in 42 s",
    "phone_reasons": "<b>●</b> [E1] Aufprallspitze 8.0 g (Schwelle 6.0 g)<br><b>●</b> [N1] Seit 0.3 min keine Fortbewegung",
    "phone_sensors": "<i>gnss</i><i>beschleunigung</i><i>gyroskop</i><i>barometer</i>",
    "phone_ok": "Alles OK",
    "phone_help": "Hilfe!",

    "chain_h2": "Nach dem Flugende: warten, fragen, dann alarmieren",
    "chain_p": "Wie lange der Kern wartet, hängt vom Verdacht ab. Jederzeit beenden Gehen, Rennen, ein neuer Start oder „Alles OK“ die Kette.",
    "chain_note": "Balkenlänge: Standardwerte bei Verdacht HOCH. Bei Verdacht ERHÖHT wartet der Kern 2 min, ohne Verdacht 5 min, nach sanftem Aufsetzen 10 min. Alle Zeiten sind Parameter.",
    "chain_c1": "<b>Kontakte nacheinander.</b> Bestätigt ein Kontakt nicht innerhalb von 3 min, kommt der nächste. Ist der Alarm mit Koordinaten zugestellt, verstummt die Sirene und das Handy sagt: Hilfe ist informiert.",
    "chain_c2": "<b>Lieber eine Rückfrage zu viel.</b> Ein verpasster Unfall wiegt schwerer als ein Fehlalarm. Nach jedem Flugende ohne anschliessende Bewegung fragt der Kern irgendwann nach.",
    "chain_c3": "<b>Kein Server, keine Kosten.</b> Der Kern entscheidet, die App führt aus. Welche Wege sie nutzt (SMS, eigenes Backend, FANET), entscheidet die App.",

    "sens_h2": "Läuft mit dem Minimum, wird mit jedem Sensor besser",
    "sens_p": "Der Kern erkennt selbst, welche Sensoren Daten liefern, und meldet, welche Bausteine damit laufen. Fällt ein Sensor aus, sieht man das sofort in der App und im Tracking.",
    "sens_legend": "● voll &nbsp; ◐ eingeschränkt &nbsp; – nicht möglich. Unter dem Strich: geplant, noch nicht umgesetzt. Jede Stufe enthält die vorherige.",


    "test_h2": "So testen wir",
    "test_p": "Bevor irgendetwas davon im Ernstfall hilft, braucht es viele echte Flüge. Dafür gibt es drei Werkzeuge im Projekt.",
    "tool1_h": "Android-Test-App",
    "tool1_p": "Zeichnet Rohdaten auf, zeigt Zustand und Begründungen, alle Parameter sind einstellbar. Auf Wunsch echte Test-SMS an hinterlegte Kontakte. Mit Simulation für Trockenübungen am Boden.",
    "tool2_h": "Test-Tracking",
    "tool2_p": "Kleiner Server mit Web-Ansicht: Karte, Spur, aktuelle Alarmstufe, Sensoren und jede Statusänderung mit Grund. Funklöcher puffert die App und sendet später nach.",
    "tool3_h": "Replay",
    "tool3_p": "Spielt aufgezeichnete Flüge mit anderen Parametern erneut ab. Gleiche Daten, gleiches Ergebnis, weil der Kern nur die Zeitstempel der Messwerte nutzt.",
    "copy": "Kopieren",
    "cmds": """./gradlew :core:jvmTest                                  # Tests des Kerns
./gradlew :tools-replay:run --args="--demo --with-baro"  # Demo im Terminal
./gradlew :tools-replay:run --args="--sensors"           # Übersicht Sensorstufen
./gradlew :tools-tracker:run --args="--port 8080"        # Tracking mit Web-Ansicht
./gradlew -p android-testapp :app:assembleDebug          # Test-App (Android-SDK nötig)""",

    "join_h2": "Mitmachen",
    "join_p": "AcciDetect ist ein Gemeinschaftsprojekt für alle interessierten App-Entwicklerinnen und -Entwickler. Der Kern steht unter der Mozilla Public License 2.0: einbauen ist frei, Änderungen am Kern fliessen zurück.",
    "join_pilots": "<b>Pilotinnen und Piloten:</b> Flüge mit der Test-App aufzeichnen und die Rohdaten teilen. Wertvoll sind schon normale Flüge, denn sie zeigen, wie oft Fehlalarme auftreten. Besonders gesucht sind Aufzeichnungen aus Sicherheitstrainings über Wasser: Spiralen, Klapper, Strömungsabrisse und Retterwürfe unter Aufsicht. Bitte provozieren Sie dafür keine Unfälle wie Baumlandungen.",
    "join_apps": "<b>App-Teams und Wettbewerbe:</b> Den Kern einbinden und rückmelden, was fehlt. Die Schnittstelle ist bewusst klein: Messwerte rein, Ereignisse raus. Kontakt: <a href=\"mailto:accidetect@zagboom.ch\">accidetect@zagboom.ch</a>",

    "disc_h2": "Hinweise und Haftungsausschluss",
    "disc_p": "AcciDetect ist ein <b>nicht-kommerzielles Gemeinschaftsprojekt</b> in der Entwicklungs- und Testphase. Es verfolgt keinen Gewinnzweck, verkauft nichts und sammelt keine Daten.",
    "disc1_h": "Nutzung auf eigene Verantwortung",
    "disc1_p": "Jede Nutzung von Kern, Test-App und Tracking geschieht auf eigene Verantwortung. Die Software wird bereitgestellt, wie sie ist, ohne Gewährleistung. Soweit gesetzlich zulässig, haften die Beteiligten nicht für Schäden aus Nutzung oder Nichtnutzung. Massgebend ist zudem die Lizenz MPL-2.0.",
    "disc2_h": "Keine Garantie, dass ein Unfall erkannt wird",
    "disc2_list": "<li>Die Schwellwerte sind ungeprüfte Annahmen.</li><li>Sensoren können fehlen oder gedrosselt werden.</li><li>Akku, Handy oder Mobilfunknetz können ausfallen.</li><li>Manche Unfälle sehen für die Sensoren aus wie eine normale Landung, etwa Hängen im Baum ohne Aufprall.</li>",
    "disc3_h": "Keine Garantie gegen Fehlalarme",
    "disc3_p": "AcciDetect kann alarmieren, obwohl nichts passiert ist, und nimmt das bewusst in Kauf. Wer Kontakte hinterlegt, informiert sie vorher, dass Testalarme möglich sind, und vereinbart, wie sie reagieren sollen.",
    "disc4_h": "Kein Ersatz für den Notruf",
    "disc4_p": "Wer kann, alarmiert selbst: Rega <b>1414</b>, Notruf <b>112</b>. AcciDetect ersetzt weder Rettungsschirm, Notfallsender, Live-Tracking, Funk noch Begleitung. Es ist kein zertifiziertes Notruf-, Schutz- oder Medizinprodukt. Bitte nicht wegen AcciDetect mehr riskieren.",
    "disc5_h": "Test-App",
    "disc5_p": "Ein Werkzeug zum Sammeln von Daten, nicht für den Ernstfall. SMS gehen nur, wenn sie eingeschaltet sind, sind als TEST markiert und können Kosten verursachen. Die Sirene ist sehr laut.",
    "disc6_h": "Daten und Privatsphäre",
    "disc6_p": "Der Kern rechnet nur auf dem Handy. Die Test-App sendet nur an einen Tracking-Server, den man selbst einträgt. Geteilte Flugdaten werden nur für die Entwicklung genutzt, vor Veröffentlichung anonymisiert, und Unfalldaten mit Respekt gegenüber Betroffenen behandelt.",
    "disc7_h": "Mitarbeit willkommen",
    "disc7_p": "Fehlerberichte, Flugdaten, Erfahrungen aus Rettungseinsätzen, Hinweise zu Schwellwerten und Code sind ausdrücklich willkommen:",

    "priv_h2": "Datenschutz",
    "priv1_h": "Verantwortlich",
    "country": "Schweiz",
    "priv2_h": "Was diese Website erhebt",
    "priv2_p": "Nichts. Es gibt keine Cookies, kein Tracking, keine Analyse-Werkzeuge und keine Inhalte von Dritten. Schriften und Grafiken liegen auf demselben Server.",
    "priv3_h": "Server-Protokolle",
    "priv3_p": "Der Hoster (Metanet AG, Schweiz) speichert beim Aufruf technisch nötige Angaben wie IP-Adresse, Zeitpunkt und aufgerufene Seite in Protokolldateien, um den Betrieb und die Sicherheit zu gewährleisten. Diese werden nicht ausgewertet und nach der Aufbewahrungsfrist des Hosters gelöscht.",
    "priv6_h": "Test-Tracking",
    "priv6_p": "Wer die Android-Test-App mit eingeschaltetem Tracking nutzt, sendet Standort, Flugstatus und Ereignisse an diesen Server. Die Daten liegen bei Metanet in der Schweiz, sind nur über den Link mit der zufälligen Geräte-ID einsehbar, die die App erzeugt, und dienen allein dem Testen der Erkennung. Vor dem Anzeigen der Karte bestätigt der Browser mit einer kleinen Rechenaufgabe, dass ein Mensch zugreift; danach setzt der Server ein technisch notwendiges Cookie (acci_human, 12 Stunden gültig, ohne Personenbezug). Es gibt keinen Drittanbieter für diese Prüfung. Sie werden gelöscht, sobald ein Gerät 30 Tage lang nichts mehr gesendet hat, oder früher auf Anfrage. Die Kartenansicht des Trackings lädt die Kartenbibliothek Leaflet von unpkg.com und Kartenkacheln von OpenStreetMap; dabei wird Ihre IP-Adresse an diese Dienste übermittelt.",
    "priv4_h": "E-Mail",
    "priv4_p": "Wer eine E-Mail schreibt, dessen Angaben werden nur zur Beantwortung und für die Zusammenarbeit im Projekt verwendet und nicht weitergegeben.",
    "priv5_h": "Ihre Rechte",
    "priv5_p": "Nach dem Schweizer Datenschutzgesetz (DSG) können Sie Auskunft, Berichtigung und Löschung Ihrer Daten verlangen. Eine E-Mail an die obige Adresse genügt.",

    "footer_left": "AcciDetect · nicht-kommerziell · Lizenz MPL-2.0 · Entwurf, nicht für den Ernstfall",
    "contact": "Kontakt",
}

ACCI = {
    "start": "Start 0:15",
    "tags": [["3:06", "Aufprall 8 g", 1], ["3:26", "Rückfrage „Alles OK?“", 0], ["4:06", "Sirene, volle Lautstärke", 1],
             ["4:26", "Alarm an Kontakt 1", 1], ["7:26", "Alarm an Kontakt 2", 1]],
    "steps": [["w", "Warten", "Gehen, Rennen, Fliegen?", 20, "20 s"],
              ["q", "Rückfrage", "„Alles OK?“ mit Vibration", 40, "40 s"],
              ["s", "Sirene", "volle Lautstärke", 20, "20 s"],
              ["c", "Kontakt 1", "Alarm mit Position", 180, "3 min"],
              ["c", "Kontakt 2 …", "falls keine Bestätigung", 180, "3 min"]],
    "tiers": [["Minimum", "GNSS + Bewegungssensor"], ["+ Barometer", "Vario, Aufsetzverhalten"],
              ["+ Karten", "Gelände, Landeplätze"], ["+ Verkehr", "FLARM, FANET, OGN"]],
    "head": "Baustein",
    "planned": ", geplant",
    "rows": [["P1", "Flugphase", "Grundfunktion"], ["P2", "Vario", "Grundfunktion"],
             ["C1", "Gehen oder Rennen", "Entwarnung"], ["C2", "Erneuter Flug", "Entwarnung"],
             ["E1", "Harter Aufprall", "Szenario"], ["N1", "Lange keine Fortbewegung", "Szenario"],
             ["M1", "Aufsetzverhalten", "Verstärker / Abschwächer"], ["E5", "Startunfall", "Szenario"],
             ["F1", "Spirale, Autorotation", "Szenario"], ["F2", "Kollaps in Bodennähe", "Szenario"],
             ["F3", "Am Rettungsschirm", "Szenario"], ["F4", "Kollision", "Szenario"],
             ["H2", "Handy verloren", "Szenario"], ["E2", "Flugende über Grund", "nur Verstärker"],
             ["E3", "Nicht landbares Gelände", "Verstärker"], ["E4", "Wasser", "Verstärker"],
             ["M2", "Bekannter Landeplatz", "Abschwächer"], ["H1", "Handy abgelegt", "Abschwächer"]],
    "copy": ["Kopieren", "Kopiert", "Nicht möglich"],
}
