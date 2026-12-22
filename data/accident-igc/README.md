# Accident flights with track data

Goal: real flight recordings (IGC or raw data) of flights that demonstrably ended in an accident, to check AcciDetect's scenarios and thresholds.

**As of December 2026: one file, kept locally:** a reserve descent from 2022 (category B), recorded with GNSS and barometer only, without motion data. A search found no publicly downloadable IGC files of accident flights. Investigation bodies and associations do analyse the track logs, but they only publish reports with graphics and figures, not the files. On platforms such as XContest or DHV-XC accident flights are not marked, and their terms of use do not allow redistribution.

Note: `*.igc` in this folder is ignored by git. Accident data is third-party data, often with severe consequences for those affected and their relatives. It stays local, is used only for development, and no names are given here.

## Categories

The categories follow the modules in the concept ([docs/02_Concept.md](../../docs/02_Concept.md)):

| Cat. | Accident type | Module | What the data should show |
|---|---|---|---|
| A | Collapse, cascade, spiral down to the ground | F1, F2, E1 | High descent rate and turn rate, then an abrupt end |
| B | Reserve deployed | F3 | Descent 4–7.5 m/s without forward speed, landing |
| C | Launch or landing accident | E5, E1 | Short flight or impact close to the ground |
| D | Hard landing without flare | M1, E1 | High descent until touchdown |
| E | Tree landing, hanging above ground | N1, E2 | End of flight without impact, then no locomotion |
| F | Mid-air collision | F4 | Two tracks that meet |
| G | Water landing | E4 | End of flight over water |

## Known cases with analysed track data

None of these sources provides the IGC file. The reports do contain analyses, e.g. descent rates, speeds and times. These can be used to make synthetic test flights more realistic.

| Cat. | Date, place | What happened | Track data in the report | Source |
|---|---|---|---|---|
| A | 2024, South Africa | Fatal accident, preliminary report | IGC track log analysed, plus track logs of other pilots | [SAHPA EV, v1.1](https://sahpa.co.za/wp-content/uploads/2025/10/EV-PRELIMINARY-ACCIDENT-REPORT-ver-1.1.pdf) |
| A | 24.01.2024, South Africa | Fatal accident | GPS speed of the last 30 s, GPS altitude of the last 10 s | [SAHPA NF, v1.2](https://www.sahpa.co.za/wp-content/uploads/2025/10/NF-PRELIMINARY-ACCIDENT-REPORT-ver-1.2.pdf) |
| ? | 2005–2025, South Africa | Further final reports, accident type not yet recorded | unclear | [SAHPA, overview](https://sahpa.co.za/accident-investigations/) |
| C? | 10.06.2021, Mont Yamaska (Canada) | Paragliding accident | GPS track of another aircraft as an appendix | [HPAC report](https://www.hpac.ca/wp-content/uploads/2021/11/Flight-Safety-Accident-Investigation-Report-Paragliding-Accident-10-June-2021-Mont-Yamaska-QC_EN.pdf) |
| ? | 16.08.2024, Luskville (Canada) | Major incident | unclear | [HPAC report](https://hpac.ca/wp-content/uploads/2024/10/20240816_HPAC_Major_Incident_Report_Luskville.pdf) |
| A, B | around 2015, Malvern Hills (UK) | Collapse with cravat in a turn, reserve after about 20 s, ground after another 17 s and 125 m, pelvic fracture | Timeline from the track, no file | [Flybubble, Incident Analysis](https://flybubble.com/blogs/blog/incident-analysis) |
| A | 17.04.2026, Vorarlberg (AT) | Collapse in straight flight, surge, steep spiral, fatal | unclear | [DHV accident report (German)](https://www.dhv.de/media/seiten/02_Sicherheit/Unfaelle/Dateien/Unfallberichte/2026/Unfallbericht_des_DHV_17.4.2026_Hochlicht_Vorarlberg.pdf) |
| A | undated, Lauterbrunnen (CH) | Cravat, spiral close to the terrain, hard braking just before the ground | First-hand account, no track | [Paragliding Forum](https://www.paraglidingforum.com/viewtopic.php?t=96688) |
| ? | 2018 | Forum discussion about an IGC file of a crash | File probably attached. The page was unreachable when accessed | [Paragliding Forum](https://www.paraglidingforum.com/viewtopic.php?t=88502) |

Further report sources, not checked for track data:
- [SUST Switzerland](https://www.sust.admin.ch)
- [DHV accident reports](https://www.dhv.de)
- [BHPA](https://www.bhpa.co.uk/safety/incidents/)
- [AAIB UK](https://www.gov.uk/aaib-reports)
- [CAA New Zealand](https://www.aviation.govt.nz/)
- [AAIU Ireland](https://aaiu.ie)
- [AAIA Hong Kong](https://www.tlb.gov.hk/aaia/)

## How we get real files

1. **Ask associations and investigation bodies:** SAHPA, DHV safety department, SUST, HPAC and BHPA. Ask for anonymised track logs for research, referring to the non-commercial purpose and the disclaimer. The SAHPA reports explicitly mention IGC analyses.
2. **Appeal to pilots directly:** anyone who has survived an accident or a reserve throw usually has the file themselves. An appeal via the website, clubs and specialist magazines is the most realistic way.
3. **Safety training:** in SIV courses over water, collapses, spirals and reserve throws happen as planned. Categories A and B can be recorded this way at a high sample rate and without injuries.
4. **Own tests with the test app:** hard landings on a training slope, tree-landing mock-ups and walking on the ground.

## Storage once files are available

```
data/accident-igc/
  A-spiral/2024-xx-yy_place.igc
  B-reserve/...
  ...
  catalogue.csv   # file, category, source, permission, sensors, consequences, remarks (no names)
```

The catalogue also stays local, because together with the files it can identify the people involved.
