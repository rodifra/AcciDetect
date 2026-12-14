# Unfallflüge mit Spurdaten

Ziel: echte Flugaufzeichnungen (IGC oder Rohdaten) von Flügen, die nachweislich in einem Unfall geendet haben, um die Szenarien und Schwellwerte von AcciDetect zu prüfen.

**Stand Dezember 2026: Es ist keine Datei vorhanden.** Eine Recherche fand keine öffentlich herunterladbaren IGC-Dateien von Unfallflügen. Die Untersuchungsstellen und Verbände werten die Tracklogs zwar aus, veröffentlichen aber nur Berichte mit Grafiken und Zahlen, nicht die Dateien. Auf Plattformen wie XContest oder DHV-XC sind Unfallflüge nicht gekennzeichnet, und deren Nutzungsbedingungen erlauben keine Weitergabe.

Hinweis: `*.igc` in diesem Ordner wird von git ignoriert. Unfalldaten sind Daten Dritter, oft mit schweren Folgen für Betroffene und Angehörige. Sie bleiben lokal, werden nur für die Entwicklung verwendet, und Namen werden hier nicht genannt.

## Kategorien

Die Kategorien folgen den Bausteinen im Konzept ([docs/02_Konzept.md](../../docs/02_Konzept.md)):

| Kat. | Unfalltyp | Baustein | Was die Daten zeigen sollten |
|---|---|---|---|
| A | Klapper, Kaskade, Spirale bis zum Boden | F1, F2, E1 | Hohe Sinkrate und Drehrate, dann abruptes Ende |
| B | Rettungsschirm geöffnet | F3 | Sinken 4–6 m/s ohne Vorwärtsfahrt, Landung |
| C | Start- oder Landeunfall | E5, E1 | Kurzer Flug oder Aufprall in Bodennähe |
| D | Harte Landung ohne Flare | M1, E1 | Hohes Sinken bis zum Aufsetzen |
| E | Baumlandung, Hängen über Grund | N1, E2 | Flugende ohne Aufprall, danach keine Fortbewegung |
| F | Kollision in der Luft | F4 | Zwei Spuren, die sich treffen |
| G | Wasserlandung | E4 | Flugende über Wasser |

## Bekannte Fälle mit ausgewerteten Spurdaten

Keine dieser Quellen stellt die IGC-Datei bereit. Die Berichte enthalten aber Auswertungen, z. B. Sinkraten, Geschwindigkeiten und Zeitpunkte. Damit lassen sich synthetische Testflüge realistischer machen.

| Kat. | Datum, Ort | Was passiert ist | Spurdaten im Bericht | Quelle |
|---|---|---|---|---|
| A | 2024, Südafrika | Tödlicher Unfall, vorläufiger Bericht | IGC-Tracklog ausgewertet, dazu Tracklogs anderer Piloten | [SAHPA EV, v1.1](https://sahpa.co.za/wp-content/uploads/2025/10/EV-PRELIMINARY-ACCIDENT-REPORT-ver-1.1.pdf) |
| A | 24.01.2024, Südafrika | Tödlicher Unfall | GPS-Geschwindigkeit der letzten 30 s, GPS-Höhe der letzten 10 s | [SAHPA NF, v1.2](https://www.sahpa.co.za/wp-content/uploads/2025/10/NF-PRELIMINARY-ACCIDENT-REPORT-ver-1.2.pdf) |
| ? | 2005–2025, Südafrika | Weitere Schlussberichte, Unfalltyp noch nicht erfasst | unklar | [SAHPA, Übersicht](https://sahpa.co.za/accident-investigations/) |
| C? | 10.06.2021, Mont Yamaska (Kanada) | Gleitschirmunfall | GPS-Spur eines anderen Fluggeräts als Anhang | [HPAC-Bericht](https://www.hpac.ca/wp-content/uploads/2021/11/Flight-Safety-Accident-Investigation-Report-Paragliding-Accident-10-June-2021-Mont-Yamaska-QC_EN.pdf) |
| ? | 16.08.2024, Luskville (Kanada) | Schwerer Zwischenfall | unklar | [HPAC-Bericht](https://hpac.ca/wp-content/uploads/2024/10/20240816_HPAC_Major_Incident_Report_Luskville.pdf) |
| A, B | etwa 2015, Malvern Hills (UK) | Klapper mit Verhänger in der Kurve, nach etwa 20 s Rettungsschirm, Boden nach weiteren 17 s und 125 m, Beckenbruch | Zeitachse aus der Spur, keine Datei | [Flybubble, Incident Analysis](https://flybubble.com/blogs/blog/incident-analysis) |
| A | 17.04.2026, Vorarlberg (AT) | Klapper im Geradeausflug, Vorschiessen, Steilspirale, tödlich | unklar | [DHV-Unfallbericht](https://www.dhv.de/media/seiten/02_Sicherheit/Unfaelle/Dateien/Unfallberichte/2026/Unfallbericht_des_DHV_17.4.2026_Hochlicht_Vorarlberg.pdf) |
| A | ohne Datum, Lauterbrunnen (CH) | Verhänger, Spirale in Geländenähe, starkes Anbremsen kurz vor dem Boden | Erlebnisbericht, keine Spur | [Paragliding Forum](https://www.paraglidingforum.com/viewtopic.php?t=96688) |
| ? | 2018 | Forumsdiskussion zu einer IGC-Datei eines Absturzes | Datei vermutlich als Anhang. Die Seite war beim Abruf nicht erreichbar | [Paragliding Forum](https://www.paraglidingforum.com/viewtopic.php?t=88502) |

Weitere Berichtsquellen ohne Prüfung auf Spurdaten:
- [SUST Schweiz](https://www.sust.admin.ch)
- [DHV-Unfallberichte](https://www.dhv.de)
- [BHPA](https://www.bhpa.co.uk/safety/incidents/)
- [AAIB UK](https://www.gov.uk/aaib-reports)
- [CAA Neuseeland](https://www.aviation.govt.nz/)
- [AAIU Irland](https://aaiu.ie)
- [AAIA Hongkong](https://www.tlb.gov.hk/aaia/)

## Wie wir an echte Dateien kommen

1. **Verbände und Untersuchungsstellen anfragen:** SAHPA, DHV-Sicherheitsreferat, SUST, HPAC und BHPA. Um anonymisierte Tracklogs für die Forschung bitten, mit Verweis auf den nicht-kommerziellen Zweck und den Disclaimer. Die SAHPA-Berichte nennen ausdrücklich IGC-Auswertungen.
2. **Piloten direkt aufrufen:** Wer einen Unfall oder Rettungsschirmwurf überlebt hat, besitzt die Datei meist selbst. Ein Aufruf über die Website, Clubs und Fachmagazine ist der realistischste Weg.
3. **Sicherheitstrainings:** Bei SIV-Kursen über Wasser fallen Klapper, Spiralen und Rettungsschirmwürfe planmässig an. Kategorie A und B lassen sich so mit hoher Abtastrate und ohne Verletzte aufzeichnen.
4. **Eigene Tests mit der Test-App:** Harte Landungen am Übungshang, Baumlandungs-Attrappen und Gehen am Boden.

## Ablage, sobald Dateien da sind

```
daten/unfall-igc/
  A-spirale/2024-xx-yy_ort.igc
  B-rettung/...
  ...
  katalog.csv   # Datei, Kategorie, Quelle, Erlaubnis, Folgen, Anmerkungen (ohne Namen)
```
