# AcciDetect – Research, ideas and open questions

As of: 13.12.2026 · Status: draft, step 1

---

## 1. Existing solutions

### 1.1 Paragliding-specific

| Solution | Type | Detection | Alerting | Assessment |
|---|---|---|---|---|
| **SUPAIR Skymate** | Integrated harness system (hardware, AI mainboard, 3G/4G) | Detects collapse, cravat, autorotation, an open reserve handle and an open chest strap. The logic is not published. | "Automatic emergency contact" | Closest to the idea, but proprietary, tied to expensive hardware and closed. Detection *during the flight* (autorotation, reserve handle) is a valuable hint. |
| **OutDare** (iOS) | App | "Hard landing + no movement" | Emergency contacts and nearby pilots, with a cancel countdown | Exactly this pattern, with its known weaknesses (requires an impact, does not detect a tree landing) |
| **KalyndaFly** (iOS) | App | Free fall, impact, fast descent, signal loss, no movement → "Are you OK?" | Escalation to "Operations" | Several signals, but also a black box. Signal loss as a criterion is interesting. |
| **Gaggle** | App | "Automatic emergency notifications", how it works is not documented | Emergency contacts | Cannot be verified |
| **FlyBuddy** | Service on XContest live data | Analyses flight data for possible incidents | Flying buddies via Telegram, no rescue | Interesting because it is server-side: works even if the phone is destroyed |
| **XCTrack** | App | No accident detection. Open feature request #1163 "report safe landing" for live followers | – | Shows that the community wants this. Possible integration partner. |
| **Flyskyhy, SeeYou Navigator, varios (Skytraxx, Flymaster, Syride, XCTracer)** | App/device | No automatic accident detection found | Live tracking only | Possible users of an open library |
| **Rega app** | Emergency app | No automatic detection, only a manual alarm with coordinates | Rega directly (CH, LI, D, A, F, I) | The most important alerting channel in Switzerland, but no public API found |
| **Garmin inReach, SPOT** | Satellite messenger | Manual SOS only | IERCC/rescue | The usual way without mobile network |

**Conclusion:** There is **no open, transparent and configurable algorithm** for paragliding accidents. The existing app solutions are proprietary and undocumented. Almost all follow the pattern "impact + standstill". The only solution that evaluates events *during the flight* (Skymate) is tied to special hardware. Other apps confirm the problem: Oksigenia SOS explicitly disables its fall detection for paragliding because flight movements cannot be interpreted reliably.

### 1.2 Generic accident detection (smartphone and smartwatch)

- **Apple Crash Detection / Fall Detection:** relies on the accelerometer and gyroscope and on algorithms trained with car-crash data. According to Apple, only the combination of sensors triggers it. After 20 seconds without a response the emergency number is called. Roller coasters, skiing and paragliding flights caused **many false alarms**; one district reported around 75 % false alarms. The function is not available to third-party apps.
- **Garmin Incident Detection:** accelerometer + GPS. According to Garmin "primarily designed for road use". After a 30-second countdown the contacts are notified. Thresholds are not published.
- **Google Pixel Car Crash Detection:** also designed for car accidents and only available through the default dialer.

→ What we learn: **countdown with cancel**, **feedback on false alarms** as a data source and **fusion of several sensors**. We also learn what to avoid: pure impact logic and an opaque black box.

### 1.3 Research

- **University of Göttingen, "Automated Sensor-Fusion Based Emergency Rescue for Extreme Sports"** (climbing falls): uses barometer + IMU, confirms only after a plausibility check and offers a way to cancel. The code is open on GitHub (`bleidingGOE/ESA-climber-fall-detection`). A good methodological template.
- **No scientific work** was found on accident detection specifically in paragliding. That is a gap which also makes the project academically interesting (cooperation with a university?).
- There are patents on automatic reserve deployment using an accelerometer. Before publishing, the patent situation regarding *detection* should be checked briefly.

### 1.4 Alerting: technical limits

- **No public API** for Rega, 112/AML or the iPhone's satellite emergency call. On iOS there is no SDK for emergency calls, and AML only works through the default dialer.
- Commercial emergency APIs (RapidSOS, Bandwidth) focus mainly on the USA.
- A case from Sweden shows that automatic emergency calls by third parties need a **verifiable call-back path**.
- → Direct, automatic alerting of rescue services probably requires **an agreement with the rescue organisations** (Rega, Air Zermatt, Bergwacht, PGHM …) or a staged process via people.

### 1.5 Platform restrictions

- **iOS:** background operation only with an active location session. There are reports of suspended updates and a decalibrated `CMAltimeter` (barometer). Sensor behaviour in the background must therefore be tested early.
- **Android:** a foreground service of type location is required. Manufacturers' battery optimisations (Samsung, Xiaomi …) kill services.
- The phone is usually **in a pocket of the harness**. Orientation and damping are unknown, and the orientation can change during the flight.

---

## 2. Ideas

> **Note:** The scenario catalogue and the architecture have been revised in [02_Concept.md](02_Concept.md). Only the detailed description of S3 (section 2.2.1) remains valid here; it is called F3 there.

### 2.1 Basic principle: state machine + scenarios as rules + reasons

```
 READY ─▶ LAUNCH ─▶ FLIGHT ─▶ END OF FLIGHT ─▶ ASSESSMENT AFTER LANDING ─▶ OK
                      │             │                      │
                      └─ in-flight anomalies ──────────────┴─▶ SUSPICION ─▶ CHECK-BACK ─▶ ESCALATION
```

1. **A signal layer (feature extraction)** computes understandable quantities from the raw data, e.g. `vario_baro`, `vario_gps`, `height_above_ground` (DEM), `horiz_speed`, `g_load`, `turn_rate`, `pendulum_frequency`, `steps`, `standstill_duration`, `gps_accuracy`.
2. **Event detectors** recognise simple events with thresholds, e.g. `IMPACT`, `ABRUPT_STOP_IN_THE_AIR`, `SPIRAL`, `RESERVE_DESCENT`, `STANDSTILL`, `NO_WALKING`, `UNUSUAL_LANDING`.
3. **Scenarios** are *declarative* combinations of events with time windows, e.g. in YAML, so that people can read, assess and change them without touching code.
4. **Every decision produces a reason**, e.g. "Scenario S2 tree landing: descent ended abruptly at 22 m above ground (threshold 8 m), no change of position for 4:10 min, swinging at 0.7 Hz".

Example scenario definition:

```yaml
id: S2_tree_landing
name: "Landing in a tree / cable / rock face (hanging above ground)"
conditions:
  - event: ABRUPT_STOP_IN_THE_AIR
    param: { min_height_above_ground_m: 8, max_descent_after_ms: 0.3 }
  - event: STANDSTILL
    param: { radius_m: 15, duration_s: 120 }
    within_s: 60             # after the previous event
  - not: WALKING             # no step patterns
suspicion_level: high
action: check_back(countdown_s: 90)
```

### 2.2 Scenario catalogue (draft, to be extended with the existing ideas)

| # | Scenario | Signature (combination) | Main sensors |
|---|---|---|---|
| S1 | **Hard impact + no movement** | g-load peak > X g **and** afterwards no walking or standstill > N min | IMU, GPS |
| S2 | **Tree, cable or rock-face landing** | Descent ends abruptly **well above ground** (GPS or baro altitude vs. terrain model), then standstill, possibly swinging, no walking | Baro, GPS, DEM, IMU |
| S3 | **Descent under the reserve** (revised, see 2.2.1) | An emergency in flight, then permanently no normal gliding any more, measured relative to the air mass, down to the ground, then touchdown without flare. Descent alone is never a criterion. | IMU, baro, GPS, wind estimate |
| S4 | **Spiral, autorotation or twist down to the ground** | Turn rate > Y °/s + descent > Z m/s without recovery until a low height above ground is reached | Gyro, baro, GPS |
| S5 | **Collapse or stall close to the ground** | Irregular acceleration, yaw, briefly very high descent at < 100 m above ground | IMU, baro |
| S6 | **Launch accident** | Take-off run detected → short flight (< 30 s) or little height loss → abrupt stop + no walking | IMU, GPS |
| S7 | **Landing at an unusual place** | Landing on a steep slope (slope from DEM), water, glacier or forest (OSM) → *suspicion amplifier*, no alarm on its own | GPS, map data |
| S8 | **Water landing** | Landing on a water surface according to the map, GPS signal lost or baro jumps | GPS, baro |
| S9 | **Device goes silent (dead man)** | Server-side: last live position with high descent rate or low height above ground, then no more messages | Backend |
| S10 | **No confirmation after landing** | Landing detected, but no active "OK" confirmation within T min, *only* if there are grounds for suspicion or the pilot has enabled it | App |

#### 2.2.1 S3 in detail: descent under the reserve

**Why the first version is not good enough**

| Situation | What the first version sees | Result |
|---|---|---|
| Sinking air mass (lee, strong sink) | 4–7 m/s descent | False alarm |
| Headwind ≈ own trim speed | Vertical descent, "only wind drift" | False alarm |
| Big ears + speed bar, steep spiral as a descent technique | High, steady descent | False alarm |
| B-stall as a descent technique | High descent without forward speed | False alarm |
| Steerable reserve with forward speed (e.g. High Adventure Beamer, Rogallo types) | Forward speed, possibly turns | Accident is missed |

**Principle for all scenarios:** absolute descent values and ground speed say nothing on their own, because the air mass itself moves. Useful features are those measured **relative to the air mass** (airspeed), those that capture the **transition** between flight states, or those that show whether a pilot is **steering** or not. This principle also applies to the descent criteria in S4 and S5.

**New structure: a chain of evidence instead of a snapshot**

S3 triggers only if **A and B and C** are met. D strengthens the suspicion, E weakens it.

**A – Trigger: an emergency immediately before** (time window e.g. 60 s, configurable), at least one of:
- Spiral signature: turn rate > X °/s **and** load factor > n g for more than t s
- Uncontrolled rotation (twist, autorotation, negative spin): high turn rate, but without the matching centripetal acceleration
- Collapse signature: jerky, irregular acceleration with sudden yaw
- Brief weightlessness (load factor near 0 g), e.g. diving or falling into the wing
- **Opening shock:** within 1–3 s the vertical speed drops from a high value (spiral or fall) to a level of 4–7.5 m/s, with an acceleration peak

**B – Afterwards no normal gliding any more**, continuously down to below a height above ground H (e.g. 30 m), at least one of:
- **Airspeed below the minimum speed of a paraglider.** Airspeed is computed from ground speed minus the estimated wind. The wind is estimated from previously flown circles, as varios already do.
  - Headwind case: if the pilot flies into a 35 km/h wind, they stand still over the ground but have an airspeed of about 35 km/h. That gives **no** suspicion.
  - Under a round reserve the pilot drifts with the wind. The airspeed is close to 0, so suspicion.
  - Steerable reserves keep some forward speed. The reserve type is not asked for in the profile, so the features must cover them without it (section "Reserve types").
- **Uncoordinated turning:** in a turn, turn rate and centripetal acceleration match (a = v · ω). Under the reserve the pilot rotates (canopy, entangled wing, down-plane) without this acceleration.
- **Pendulum or down-plane pattern:** include as a candidate and check with data. The frequency depends on the length of the bridle.
- **No more steering:** no alternation between straight flight and deliberate turns, no headings into the wind

**C – The pattern lasts down to the ground** (distinguishes the case from B-stall, big ears and spiral as descent techniques, which the pilot ends at altitude):
- B is met until ground contact
- **Touchdown without flare:** in the last 3–5 s before ground contact the descent is still well above 2 m/s (barometer) and the impact peak is correspondingly high. In a normal landing the pilot bleeds off almost all descent and speed before touching down. Reserves are certified for up to 5.5 m/s descent (EN 12491), so impact landings are typical. Note: close to the ground the air mass can hardly sink vertically, so the feature is more meaningful here than at altitude.

**D – Amplifiers:** landing away from a landing field, on a steep slope, in a tree or in water (S2, S7, S8), then no walking

**E – Attenuators:**
- Wind estimate uncertain (old estimate, large height difference, no circling) → the "airspeed" feature is weighted less and not counted as met
- Known site for safety training over water and active **SIV mode**: the reserve is thrown deliberately there and a boat is on site.
- Steps or walking shortly after landing, phone being used

**Reserve types** (not part of the pilot profile, decision of 22.12.2026; the detection must work for all of them). Expected descent for all non-steerable reserves: **4–7.5 m/s**, including swinging and altitude. Recorded example: cruciform canopy at about 1900 m, 5–7 m/s.

| Type | Expected airspeed | Expected descent | Feature B relies mainly on |
|---|---|---|---|
| Round / cruciform | ≈ 0 | 4–7.5 m/s | Airspeed, rotation, swinging |
| Steerable (Rogallo, Beamer …) | low, *parameter* | *parameter* | Airspeed below paraglider minimum speed, glide ratio to the air, little steering |

**What S3 triggers**
- **In flight (A + B):** no alarm, but a *pre-alarm*: live tracking at a higher rate, start of high-frequency recording, optionally a silent notification to flying buddies
- **After ground contact (A + B + C):** raised suspicion level → check-back on the device with a shortened countdown; without an answer it escalates
- Anyone who lands under the reserve uninjured confirms briefly. This also provides labelled data for validation.

**Open points on S3:** how reliable is the wind estimate without previous circling? Is there a pendulum pattern that does not occur in flight under the paraglider? How do a steep spiral used as a descent technique and an uncontrolled spiral differ? Answering these questions needs recordings of reserve throws from safety training, with the phone in the harness, barometer and GPS.

Important: combine **suspicion amplifiers and attenuators** instead of applying hard single rules.
- *Amplifiers:* in-flight anomaly (S3–S5), location is not a landing field, no walking, no screen interaction.
- *Attenuators:* known landing field (database), preceding normal final approach (glide into the wind, flare), steps after landing, phone being used, flight mode ended.

### 2.3 Staged escalation (prevents false alarms reaching the rescue services)

1. **Check-back on the device:** sound, vibration, smartwatch if available, countdown (configurable)
2. **Flying buddies and emergency contacts** nearby (live-tracking link, reason, position, height above ground)
3. **Rescue:** first semi-automatic ("contact confirmed → Rega alarm with prepared data"), later – after an agreement with the rescue organisations – directly
4. **Without network:** SMS fallback, pairing with a satellite messenger (to be checked) and FANET/FLARM relay via ground stations (Open Glider Network)

### 2.4 Architecture for the collaborative project

- **Platform-independent core** as a pure function library: timestamped sensor data in, state, events and reasons out. No I/O and no platform APIs in the core.
  Options: **Kotlin Multiplatform** (natural for Android, on iOS via a framework), **Rust** (bindings with UniFFI for Swift/Kotlin, also suitable for varios/embedded) or **C++**.
- **Scenarios and parameters as data** (YAML/JSON), versioned and separate from the code
- **Common sensor log format** (e.g. an IGC extension or CSV/Parquet with IMU at 50–100 Hz, baro and GPS) + **recording mode** in the apps
- **Replay and simulation tool:** play back logs, visualise a timeline with events and triggered scenarios. This is central so that people can understand and assess the scenarios.
- **Annotated data set:** normal flights (for the false-alarm rate), simulated accidents (safety training over water, reserve throws, tree-landing simulation with a dummy) and real accident logs (very rare → contact SHV/DHV/SUST)
- **Metrics:** detection rate per scenario, false alarms per 1000 flights (separately for the *check-back* and *alarm* levels), time to alert
- **Sensors from varios** via BLE (e.g. LK8EX1/NMEA) as an optional, more precise source

---

## 3. Open questions

> **Note:** These questions were answered on 13.12.2026. The decisions are in [02_Concept.md](02_Concept.md), section 0.

**Existing ideas and scope**
1. Which event combinations have you already sketched? I would place them in the catalogue (section 2.2).
2. Which disciplines should be covered: paragliding only, or also hang gliding, speedflying, paramotor, tandem, hike & fly?
3. Should the *flight* itself be monitored too (S3–S5), or only the phase after landing for now?

**Hardware and platform**
4. Smartphone only, or also smartwatch, varios and external sensors (e.g. on the reserve handle)?
5. Where do pilots typically carry the phone (cockpit, harness pocket, trouser pocket)? This determines the IMU analysis.
6. Do you have a preference for the core's language (Kotlin Multiplatform, Rust, C++)? What skills does the community you want to reach have?

**Alerting**
7. Who exactly should be alerted: Rega directly, contacts, nearby flying buddies? In which countries?
8. Are there already contacts with Rega, SHV, DHV or Air Zermatt? An agreement with the rescue services is probably a prerequisite for an automatic alarm.
9. How should alerting work without a mobile network?

**Data and validation**
10. Is there access to logs of real accidents or to accident reports with raw data?
11. What ratio of false alarms to missed accidents is acceptable? How long may the countdown to escalation last?

**Project and legal**
12. Which open-source licence? Apache-2.0 allows use in commercial apps; GPL/MPL enforces openness of changes.
13. Liability and regulation: who is responsible for a missed alarm? Disclaimer, legal entity (association/foundation?), possibly clarification regarding medical-device law
14. Should existing apps (XCTrack, Flyskyhy, Gaggle …) be approached early so that the algorithm is integrated there?

---

## Sources

- [SUPAIR Skymate](https://skymate.supair.com/en/) · [Skymate Brochure](https://skymate.supair.com/wp-content/uploads/2024/12/brochure-marque-skymate-en.pdf) · [XCMag on Skymate](https://xcmag.com/gear-guide/design-insights/coupe-icare-2024-supair-skymate-system)
- [OutDare App Store](https://apps.apple.com/app/id6768607246) · [KalyndaFly App Store](https://apps.apple.com/tr/app/kalyndafly/id6801907235) · [Gaggle App Store](https://apps.apple.com/app/id1556694314) · [FlyBuddy](https://flybuddy.fr/en)
- [XCTrack Issues (GitLab)](https://gitlab.com/xcontest-public/xctrack-public/-/issues) · [Oksigenia SOS (F-Droid)](https://f-droid.org/packages/com.oksigenia.oksigenia_sos/)
- [Rega app](https://rega.ch/en/our-missions/this-is-how-we-help-you/rega-app/regas-emergency-app) · [Rega alerting brochure (German)](https://www.rega.ch/fileadmin/seiteninhalt/2_Im_Einsatz/1_So_helfen_wir_Ihnen/4_Alarmierung/200515_Rega_1414_Nr94_De_Wissen_RZ_Web.pdf)
- [Apple Crash Detection – interview](https://www.macrumors.com/2022/10/10/iphone-14-crash-detection-apple-interview/) · [False alarms (Intego)](https://www.intego.com/mac-security-blog/is-apples-crash-detection-causing-too-many-false-positives/) · [Hackaday ski season](https://hackaday.com/2023/02/09/ski-season-sees-apples-crash-detection-system-fire-deluge-of-false-positives)
- [Garmin Incident Detection manual](https://www8.garmin.com/manuals/webhelp/edge1030/EN-US/GUID-F109FB24-B55D-49D2-B388-D042E7FBA965.html) · [the5krunner](https://the5krunner.com/garmin-features/safety/incident-detection/)
- [Uni Göttingen – Sensor-Fusion Emergency Rescue (PDF)](https://www.uni-goettingen.de/de/document/download/e38194a7876009f630f9656855fac512.pdf/FallDetectorCSPReady.pdf)
- [Patent crash detection/paraglider deployment](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/12030628)
- [Advanced Mobile Location (EENA)](https://eena.org/portfolio/advanced-mobile-location/) · [Android ELS](https://www.android.com/intl/en_us/safety/emergency-help/emergency-location-service/how-it-works/) · [Apple forum: no emergency SDK](https://developer.apple.com/forums/thread/704411) · [RapidSOS API](https://developer.rapidsos.com/node/105)
- [Apple forum: background location](https://developer.apple.com/forums/thread/726945) · [Apple forum: CMAltimeter](https://developer.apple.com/forums/thread/774541)
- [DHV accident statistics 2023 (German)](https://www.dhv.de/media/seiten/02_fliegen/Sicherheit/Unfaelle/Dateien/Unfallstatistik/Gleitschirm/250_Unfallstatistik_Gleitschirm_2023.pdf) · [FANET overview](https://static.dross.net/aviation/faq/fanet/)
