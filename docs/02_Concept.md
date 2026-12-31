# AcciDetect – Concept v0.1

As of: 13.12.2026 · Builds on [01_Research_and_Ideas.md](01_Research_and_Ideas.md) and replaces its sections 2 and 3.

---

## 0. Decisions

| Topic | Decision |
|---|---|
| Disciplines | All (paragliding, tandem, hike & fly, speedflying, hang gliding, paramotor …). The discipline is **set before use** → own parameter profile per discipline |
| Monitoring | Flight **and** the phase after the flight |
| Hardware | **The smartphone alone must be enough.** Note: a barometer is often missing or poor. Additional data sources are used when available (connecting devices as XCTrack does). **No additional sensors**, not even one on the reserve handle |
| Phone position | Mostly in the cockpit, trouser pocket possible |
| Core | Kotlin Multiplatform |
| Alerting | Several contacts who are tried **one after another**. All available channels (mobile network, FANET, Garmin inReach, the smartphone's satellite emergency call). Channels and order still to be clarified (Rega app, Garmin) |
| **No server run by the project** | The core is freely available and causes the project **neither costs nor responsibility**. It runs no server. Delivering alarms is the app's job (and possibly its own backend's) |
| After an "OK" | Monitoring ends for this flight |
| After the alarm | Once the alarm with coordinates has been delivered, the siren stops. The person is **reassured** and is told in every case that an alarm was raised |
| Map data | Offline packages per region are acceptable |
| Collision | Other aircraft involved are informed via FANET |
| Tandem | The passenger is not a separate case |
| Trade-off | **Better not to miss an accident than to prevent every false alarm** |
| Countdown | Up to 60 s. Cancelled as soon as walking or running is detected. **Shrill alarm at full volume** before the contacts are alerted |
| Licence | **MPL-2.0** for the core (see section 9) |
| Liability | 1. end user, 2. app developer, 3. the legal entity still to be founded |
| Accident data | Follows in a later stage |

---

## 1. Principles

- **G1 – The smartphone alone is enough:** every scenario must work with accelerometer, gyroscope and GNSS. Barometer, vario and traffic data make detection more accurate but are never a prerequisite.
- **G2 – Better a false alarm than a missed accident:** when in doubt, the system *checks back*. The check-back costs little because the pilot ends it with one tap, by walking or by running.
- **G3 – No absolute values alone:** the air mass moves. Descent values and ground speed only count in context (see S3 in document 01, section 2.2.1).
- **G4 – Flying, walking or running after the event means: no accident.** A waiting time is observed before every check-back so the pilot can get up. **Ending monitoring by hand always means "I'm OK"** (project owner, 22.12.2026): a running check-back or alarm ends, and contacts who have been alerted receive the all-clear.
- **G5 – Every decision is explainable:** every scenario gives a plain-language reason with measured values and thresholds.
- **G6 – Profile before the flight:** discipline and phone position (or detected automatically) determine the parameters. The reserve type is not asked for: the detection must work for every reserve.
- **G7 – The core decides, the app executes:** states, times and escalation levels come from the core so that all apps behave the same. The app displays, plays sounds and sends.
- **G8 – Missing data is information too:** if a sensor or the connection fails, individual features become less meaningful. This is reported, not hidden.

---

## 2. Sensors and data sources

| Source | Available | Use | Notes |
|---|---|---|---|
| Accelerometer | always | Impact, load factor, steps, swinging, free fall | Aim for 50–100 Hz |
| Gyroscope | almost always | Turn rate, coordinated vs. uncoordinated turning | |
| GNSS | always | Position, speed, **vertical speed** (Doppler) | Vertical speed from the Doppler effect is fairly accurate; GNSS altitude is inaccurate (±10–20 m) |
| Barometer | **optional**, quality varies widely | Vario, altitude | Estimate quality continuously (noise, comparison with GNSS). In the cockpit or a pocket, dynamic pressure distorts the measurement |
| Vario without barometer | computed | GNSS vertical speed + acceleration, fused with a Kalman filter | Substitute when there is no barometer |
| Platform activity recognition | optional | Walking, running, vehicle | Additional confirmation only. The core's own step detection is the main source (explainable and the same everywhere) |
| External devices via the app | optional | Barometer and vario of a vario device, FANET status; traffic (FLARM, FANET, ADS-L) only as a future extension | The app passes on data it has already read; the core does not read devices itself |
| Traffic via internet | future extension | OGN, ADS-L receivers, SafeSky | Not pursued for now (see 4.2). Mind latency and inaccuracy |
| Map data (offline) | download | Landability map, terrain model, landing fields | see section 3 |
| User interaction | always | Tap, unlock, "End flight" | Reported by the app |

**Phone position:** the position is detected automatically and can be set manually.
- In the **cockpit** the phone moves with the harness and is ideal for load factor and rotation.
- In a **trouser pocket** leg movements disturb the measurement in flight, but step detection after landing is very good.

**Correction:** Android does not provide vertical speed from the Doppler effect, iOS does. Without a barometer the core estimates it roughly from GNSS altitude on Android and then uses larger tolerances (parameters `…_grob`).

### 2.1 Sensor levels: what the system can do with which sensors

The core is **modular**. It runs with a minimum of sensors and becomes more reliable with every additional source. Each module states itself
- which sources it **strictly requires** (if one is missing, it is off and this is shown) and
- which sources **improve** it (if they are missing, it runs in a limited way).

**Minimum: GNSS + motion sensor (accelerometer and gyroscope).** Both are present in practically every smartphone. The accelerometer is needed for impact and steps, the gyroscope for rotation in flight (planned scenarios F1–F3).

**Base version: GNSS only** (decided with the project owner on 31.12.2026). For apps and devices that cannot or do not want to read the motion sensor, e.g. to save battery. It detects flight and landing (P1, P2), a strong sink right before the end of flight (E7, see 4.9) and, after the landing, the safety net N1. Instead of steps, **walking away** gives the all-clear (C4): a position at least `entwarnung.weggehen.distanz` (40 m) from the first accurate position after the landing, counting only positions with an accuracy of `entwarnung.weggehen.genauigkeit` (20 m) or better. 40 m follows the walking box of the Paragliding Safety Framework. Impacts (E1, E5, E6), steps, the provisional all-clear and rotation (F1) are not available. Consequence: a pilot who packs up at the landing spot gets the check-back after the waiting time without suspicion (5 min), unless they end the flight in the app. In the Android library: `gpsOnly = true` at every stage. C4 only runs without motion sensor; with it, steps decide, because being dragged by the wing can also move the position.

The core detects the available sources **itself** from the incoming samples (principle G8). On every change it emits the event `SensorsChanged` with a capability overview. The app shows this to the pilot, e.g. "Minimum met + barometer. Active: … Missing sensor for: …". If a sensor fails in flight, the overview changes as well.

**Modules** (in the code: `ModuleCatalog`):

| Kind | Effect |
|---|---|
| Basic function | Flight phase and vario |
| All-clear | Walking, running, flying again or using the phone ends monitoring |
| Scenario | Sets the **base level** of suspicion (e.g. E1 → HIGH) |
| Amplifier | Raises the suspicion by one level |
| Attenuator | Lowers the suspicion by one level |
| Note | Module not evaluated because a sensor is missing; appears in the reasons |

**Combining at the end of flight:** base level = highest level of the scenarios (otherwise NONE). Each amplifier raises it by one level, each attenuator lowers it by one. A scenario with HIGH drops at most to ELEVATED (G2: better one check-back too many). The level determines the waiting time until the check-back:

| Suspicion | Waiting time (default) |
|---|---|
| HIGH | 90 s |
| ELEVATED | 120 s |
| NONE | 300 s (N1) |
| LOW | 600 s |

Even with a strong suspicion the core waits 90 s: after landing, pilots usually stand for a while to take off the harness and switch off devices before they walk. With 20 s, a test flight with a perfectly soft speed landing (30 December 2026) led to a check-back while the pilot was still standing.

No end of flight goes without a check-back: even at LOW the core asks if no locomotion follows.

**Steps at the landing are a provisional all-clear** (decided with the project owner on 31.12.2026). If at least `entwarnung.landung.schritte` (4) steps are detected from `entwarnung.landung.fenster` (10 s) before the end of flight on, the waiting time above no longer applies, whatever the suspicion. The core keeps watching and asks only when no step was detected for `entwarnung.vorlaeufig.ruhe` (60 s); every further step, also an irregular one, restarts this time. Only peaks with a neighbouring peak at a step-like interval (1.2–4 Hz) count, so single bumps and slow swinging in a tree do not postpone the check-back. Regular walking or running still gives the final all-clear. The reasons contain a note (C1). In the test flight of 30.12.2026 the run-out and the handling afterwards gave 23 steps; walking followed after 78 s, without a check-back.

(In the code these levels are the enum values `HOCH`, `ERHOEHT`, `KEINE`, `NIEDRIG`.)

**Overview** (● full, ◐ limited, – not possible; each level includes the previous one). Generated with `accidetect-replay --sensors`:

| Module | Kind | Status | Minimum | + barometer | + maps | + traffic |
|---|---|---|---|---|---|---|
| P1 Flight phase (launch, end of flight) | Basic function | implemented | ◐ | ◐ | ● | ● |
| P2 Vario | Basic function | implemented | ◐ | ● | ● | ● |
| C1 Walking or running | All-clear | implemented | ● | ● | ● | ● |
| C2 Flying again | All-clear | implemented | ● | ● | ● | ● |
| C3 Phone use | All-clear | implemented | ● | ● | ● | ● |
| E1 Hard impact | Scenario | implemented | ● | ● | ● | ● |
| N1 No locomotion for a long time | Scenario | implemented | ● | ● | ● | ● |
| E5 Launch accident | Scenario | implemented | ● | ● | ● | ● |
| E6 Tumble or fall on the ground | Scenario | implemented | ● | ● | ● | ● |
| F1 Spiral, autorotation, twist | Scenario | implemented | ◐ | ◐ | ● | ● |
| F2 Collapse or stall close to the ground | Scenario | planned | ◐ | ◐ | ● | ● |
| F3 Descent under the reserve | Scenario | planned | ◐ | ● | ● | ● |
| F4 Collision | Scenario | planned | – | – | – | ● |
| H2 Phone lost | Scenario | planned | ◐ | ● | ● | ● |
| N2 Device goes silent | Scenario | planned | ● | ● | ● | ● |
| M1 Touchdown behaviour | Amplifier/attenuator | implemented | – | ● | ● | ● |
| E2 End of flight above ground (tree, cable) | Amplifier | planned | – | – | ● | ● |
| E3 Unlandable terrain | Amplifier | planned | – | – | ● | ● |
| E4 Water | Amplifier | planned | – | – | ● | ● |
| M2 Known landing field | Attenuator | planned | – | – | ● | ● |
| H1 Phone put down | Attenuator | planned | ● | ● | ● | ● |

**What the system cannot do, in plain words:**
- *Minimum only:* an end of flight without impact and without walking afterwards (e.g. a tree landing) is detected **only via N1**, i.e. after the 5 min waiting time. The system cannot tell whether someone is hanging in a tree.
- *With barometer:* it can also detect whether there was a flare before touchdown (M1). For a hard touchdown this shortens the waiting time to 2 min.
- *With maps:* the terrain at the end of flight (forest, rock, water, landing field) amplifies or attenuates. **Height above ground**, however, is not a reliable feature: GNSS altitude (±10–20 m), the terrain model and the canopy height map have overlapping error ranges. 18 m above ground and "on the ground" cannot be reliably distinguished. E2 therefore acts only as an **amplifier**, never as the sole trigger.
- *With traffic data:* only then can collisions (F4) be detected. Traffic data are a possible future extension and are not pursued for now (see 4.2).

**New modules** are entered in the catalogue (with `requires` and `improvedBy`) and implemented as a `FlightEndModule`. They then appear automatically in the capability overview, the reasons and the tracking.

---

## 3. Landability map (ground conditions)

Landings are only possible where there are no obstacles. A precomputed map assesses every location:

| Class | Sources (examples) |
|---|---|
| **Unlandable** | Forest (OSM `landuse=forest`, `natural=wood`), buildings, rock, scree and cliffs (`natural=bare_rock/scree/cliff`), glacier, water, slope steeper than N° (terrain model) |
| **Obstacle in the air** | Power lines (`power=line`), cable cars (`aerialway=*`) – relevant for hanging above ground |
| **Partly landable** | Moderately steep slope, edge of settlements, small clearings |
| **Landable** | Meadow, field |
| **Landing field** | Flying-site databases (SHV, DHV, paraglidingearth; licence to be clarified) |

- Height above ground = GNSS or baro altitude minus terrain model (Copernicus GLO-30 worldwide, swissALTI3D for Switzerland). A **canopy height map** (e.g. ETH Global Canopy Height, 10 m) can give a hint. Because the error ranges of GNSS altitude, terrain model and canopy height overlap, hanging in a tree **cannot be reliably** detected from it (see 2.1).
- GNSS inaccuracy (5–15 m) is taken into account. What is assessed is the *share* of unlandable area within a circle whose radius is the current accuracy, not a single point.
- Effect: if the pilot lands in unlandable terrain, this is a **strong amplifier** of the suspicion. A landing in landable terrain does *not* rule out an accident, for example a hard impact on a meadow.
- The maps are precomputed and downloaded as regional offline packages; there is often no network on site.

---

## 4. Scenarios (revised catalogue)

### 4.1 Overview

| ID | Scenario | Short logic | Old |
|---|---|---|---|
| **F1** | Spiral, autorotation, twist | High turn rate + load factor or uncoordinated rotation, without recovery down to near the ground (see 4.6) | S4 |
| **F2** | Collapse or stall close to the ground | Jerk or yaw signature, disturbed flight state, little height above ground | S5 |
| **F3** | Descent under the reserve | Chain A + B + C (document 01, section 2.2.1), **without** a sensor on the reserve handle | S3 |
| **F4** | **Collision or near miss** | Very close encounter according to traffic data, then an anomaly (see 4.2) | new |
| **E1** | Hard impact | Impact peak > X g, then no locomotion | S1 |
| **E2** | End of flight above ground (tree, cable, rock face) | Flight ends at a clearly positive height above ground or within canopy height. **Amplifier only**, because the error ranges overlap (2.1) | S2 |
| **E3** | End of flight in unlandable terrain | Landability map (section 3) | S7 |
| **E4** | Water | End of flight on a water surface, GNSS drops out | S8 |
| **E5** | Launch accident | Take-off run or short flight, then an impact and no walking, running or flying (see 4.7) | S6 |
| **E6** | Tumble or fall on the ground | Impact at the landing while the pilot was still moving fast, with or without rotation (see 4.8) | new |
| **E7** | Strong sink before the end of flight | Mean descent above 4 m/s just before the end of flight; GNSS is enough (see 4.9) | new |
| **N1** | **No locomotion for a long time after the flight** | Independent of height (see 4.3) | new |
| **N2** | Device goes silent | Only for partner apps with their own live-tracking backend: last message suspicious, then silence. The core provides the rule, the app's backend runs it | S9 |
| **H1** | **Landed safely, phone put down** | Special case against false alarms (see 4.4) | new |
| **H2** | **Phone lost** | Special case (see 4.5) | new |

Dropped: S10 (merged into N1) and S11 (sensor on the reserve handle, no additional sensors).

### 4.2 F4 – Collision with another aircraft

> **Status: possible future extension, not pursued for now** (decided on 31 December 2026 together with the Paragliding Safety Framework). Collisions in the air are covered as far as possible by F1–F3 without traffic data. The design below stays as a basis for later.

**Data:** traffic from FLARM, FANET, OGN and ADS-L, via a connected device or the internet. Each record contains ID, type, position, velocity vector, timestamp, source and estimated accuracy.

**Logic**
1. **Close encounter:** the closest point of approach is below d (e.g. 15–25 m, parameter). d is widened by the position inaccuracy and the latency of the source.
2. **And** an anomaly within t s (e.g. 10 s):
   - on the **own** device: impact peak in the air, abrupt rotation, loss of flight state (F1–F3), sudden change in descent,
   - **or** on the **other** aircraft: its track breaks off or shows strong descent.
3. This results in high suspicion. The reason names the other aircraft with ID and type.

**Important:** an approach alone triggers nothing. In a thermal gaggle, distances of 20–50 m are normal.

**Without traffic data:** an impact peak in the air followed by a disturbed flight state is detected via F1–F3. Only the reference to the other aircraft is missing.

**In addition:** if the other aircraft also gets into an anomaly, the message should name both parties.

### 4.3 N1 – No locomotion for a long time after the flight

- **Start:** the flight state ends, at whatever height. Anything between treetop and ground is possible.
- **Condition:** no *locomotion* for T_N1. Locomotion means walking, running or flying. Small movements do **not** count as all-clear, because an injured pilot moves too.
- **T_N1 depends on the suspicion** (parameter):

  | Situation | T_N1 (proposal) |
  |---|---|
  | Anomaly in flight or at the end of flight (F*, E*) | immediately, after the short waiting time |
  | Normal landing, but unlandable terrain | 2 min |
  | Normal landing in landable terrain | 5 min |
  | Normal landing on a known landing field | 10 min |

- N1 is the **safety net**: it also detects accidents that have no other signature.

### 4.4 H1 – Landed safely, phone put down

Without a countermeasure, N1 would trigger wrongly here.

1. **The most common case resolves itself:** after a landing the pilot almost always takes steps while the cockpit is still attached to the harness. G4 applies and monitoring of this flight ends. According to the project owner (14.12.2026) the phone often stays on the cockpit for a while before it goes into a pocket; the **steps between landing and taking off wing and harness** are therefore the central signal. Detecting these irregular steps (gathering the wing) reliably has priority over a put-down signature. **Implemented (first version):** besides regular walking, irregular steps also give the all-clear after the end of flight: at least `gehen.unregelmaessig.paare` (10) pairs of consecutive steps within `gehen.unregelmaessig.fenster` (30 s) whose interval matches a step frequency of 1.2–4 Hz, without requiring a steady rhythm. Swinging in a tree (below about 1 Hz) produces longer intervals and does not count. Still to be checked with real recordings: whether struggling or arm movements of an injured pilot can produce such step pairs.
2. **"End flight" in the app** (stopping the track) also acts as all-clear. Many pilots do that anyway.
3. **Put-down signature** as an attenuator, not as all-clear: the phone is first moved as if by a hand, then lies *completely* still in a stable position. No micro-tremor and no breathing pattern, as would occur on a body or on a hanging pilot. Whether this breathing or body signal can be measured reliably must be checked with data.
4. **The shrill alarm** brings back a pilot who is packing their wing nearby.
5. **Remote all-clear:** only possible if the partner app has its own backend. Otherwise the contact clarifies the situation, e.g. by phone.
6. **The message to the contacts contains the context**, e.g.: "Normal landing on landing field X, then 8 s of walking, phone has been lying still for 6 min (probably put down)". This lets a contact assess the situation before calling the rescue services.

### 4.5 H2 – Phone lost (fell out during the flight)

**Signature of the case**
- **Free fall:** the load factor stays at about 0 g for longer than t s. A pilot under the wing practically never reaches that for long.
- Then irregular **tumbling** around all axes with a very high turn rate.
- The vertical speed rises far above what pilot and wing can reach (e.g. > 25 m/s).
- The impact is very hard, followed by complete standstill.

**Problem:** a pilot falling without a wing produces a similar signature. That is extremely rare, but exactly the case that must not be missed.

**Procedure** (according to G2)
- The case is classified as "device probably lost – situation unclear", **with** escalation to the contacts, but without automatic alerting of the rescue services.
- The message contains the pilot's last position *before* the fall (normal flight?), where the phone was found and the request to reach the pilot another way.
- If the partner app has its own backend, the pilot can give the all-clear remotely (e.g. from a borrowed phone). Otherwise they call their contacts.
- The same logic applies to a phone that falls out of a pocket on the ground (short fall, about 1 m) *after* walking has already been detected. Monitoring has ended by then anyway.

### 4.6 F1 – Spiral, autorotation, twist (implemented in a first version)

Decided with the project owner on 14.12.2026:

- **Without terrain model and without barometer:** a rotation counts as an accident if the flight ends **without the spiral having been recovered**. "Not recovered" means: less than `f1.ausleitung` (15 s) of normal flight lie between the end of the rotation and the end of flight.
- **With barometer (and later the terrain model):** a spiral below **15 m** above ground is unintended, even if it was recovered. Without a terrain model the barometer only gives the height above the **landing point**; the comparison is therefore limited to rotations in the last 60 s before the end of flight (`f1.hoehe.fenster`). With the terrain model this becomes the real height above ground everywhere.
- **Ground spirals** (deliberate spirals close to the terrain, a dangerous manoeuvre flown by few pilots) can cause false alarms. The reason text says so; the pilot then answers the check-back with "OK".
- **Detection:** turn rate from the gyroscope (magnitude, independent of how the phone lies) of at least `f1.drehrate` (90 °/s) for at least `f1.dauer.min` (3 s). With a mean load factor of at least `f1.lastvielfaches` (2 g) the episode is called a spiral, below that an uncontrolled rotation (autorotation, twist).
- **Only rotations in flight:** a rotation counts only if it starts before or at the touchdown (the start of the standstill, about 15 s before the confirmed end of flight). Decided with the project owner on 31.12.2026 after a perfectly soft speed landing on 30.12.2026 raised F1: as soon as the pilot stands up and the harness is no longer under tension, the cockpit falls forward and swings. Before, rotations up to 2 s after the touchdown counted.
- **Gyroscope only for spirals and SAT-like configurations** (decided with the project owner on 31.12.2026): pilots often get out of the harness before the landing, and the cockpit tips forward and swings or flaps back and forth, in flight already and while running out. A rotation therefore counts only if at least `f1.gleichrichtung` (0.7) of it goes in one direction: the magnitude of the summed rotation vector divided by the summed rotation angle. A spiral or SAT turns about a fixed axis and stays close to 1; the flapping cockpit of the test flight of 30.12.2026 (250–500 °/s, direction changing 2–3 times per second) stays far below.
- **Without gyroscope** F1 is not evaluated; the reasons contain a note.
- **Thresholds:** 90 °/s for 3 s is realistic according to the project owner (14.12.2026). They must still be checked with real recordings, in particular wingovers and acro manoeuvres. A pre-alarm during the rotation (level 1) is not implemented yet.

### 4.7 E5 – Launch accident (implemented in a first version)

Decided with the project owner on 14.12.2026: the app may well already be running during the launch, launch accidents are detected mainly with the accelerometer, and it is only an accident if **no walking, running or flight follows**.

- **Before a detected launch:** running steps (take-off run, at least `e5.anlauf.schritte` steps at running cadence), then within `e5.fenster` (20 s) an impact peak of at least `e5.aufprall.schwelle` (4 g). The impact is treated as the end of flight with suspicion HIGH.
- **After a short flight:** a flight of at most `e5.flugdauer.max` (60 s) that ends with an impact of at least 4 g.
- In both cases the normal sequence follows: walking, running or flying gives the all-clear, otherwise the check-back starts after the short waiting time.
- **Threshold:** according to the project owner (14.12.2026) a hard take-off run with the wing on the back hardly exceeds 4 g in the cockpit, so 4 g stays. Whether a dropped phone exceeds it must be checked with data.

### 4.8 E6 – Tumble or fall on the ground (implemented in a first version)

Decided with the project owner on 31.12.2026: a pilot who tumbles at the landing, is pulled over by the wing or falls against a rock must be told apart from a cockpit that falls forward after a normal landing (see F1). The decisive difference is the speed at the moment of the impact, not the rotation: an accident can also happen without rotating, so there is **no minimum rotation**.

- **Detection:** an impact peak of at least `e6.aufprall.schwelle` (4 g) from 10 s before the end of flight (`e1.aufprall.fenster_vorher`) until it is confirmed, while the GNSS ground speed reached at least `e6.geschwindigkeit` (3 m/s) in the `e6.geschwindigkeit.fenster` (3 s) before the impact. Suspicion HIGH.
- **A cockpit falling after the landing** produces neither a speed nor, as a rule, a peak of 4 g: no E6.
- **Impacts of 6 g and more** are caught by E1 independently of the speed.
- **Thresholds** must still be checked with real recordings, in particular speed landings with a run-out and landings in strong wind.

### 4.9 E7 – Strong sink before the end of flight (implemented in a first version)

Added for the base version (GNSS only) on 31.12.2026, but it runs with every sensor combination. A normal final approach sinks at about 1–2 m/s; a descent under the reserve (4–7.5 m/s, see 4.10), a spiral or a collapse down to the ground sinks faster.

- **Detection:** the mean vertical speed (best available source: barometer, GNSS Doppler or GNSS altitude) over the `e7.fenster` (10 s) before the end of flight is a descent of at least `e7.sinken` (4 m/s), from at least 3 values. Suspicion ELEVATED, so the check-back comes after 2 min; steps at the landing still give the provisional all-clear.
- **Same threshold as the Paragliding Safety Framework** (movement label `sink_strong`, ≤ −4 m/s).
- **Without gyroscope** a spiral into the ground is not seen as rotation (F1), but as a strong sink.
- **Pitfalls:** a steep approach with big ears or a wingover close to the ground; with GNSS altitude alone the estimate is rough. To be checked with real recordings.

### 4.10 F3 – Descent under the reserve: data first

Sink rates, pendulum and down-plane behaviour under round, cruciform and Rogallo canopies, and whether the wing is pulled in, can only be decided with real data. Working range for the descent: **4–7.5 m/s** (project owner, 22.12.2026). The first own recording (collapse, cruciform canopy, about 1900 m, GNSS and barometer only) shows 5–7 m/s, a heading that changes by 50–150° per second, 9 s from collapse to steady descent and 12 s from there to the ground at about 100 m above ground. Recordings from safety training over water (reserve throws under supervision) are the source for this; the website asks for them. Nobody should provoke real accidents such as tree landings for data.

### 4.11 All-clear (G4 in detail)

| Signal | Condition (parameter) | Pitfalls |
|---|---|---|
| **Walking** | Regular step frequency 1.4–2.5 Hz, at least N steps in T s, if possible with change of position according to GNSS | Swinging in a tree has a lower frequency and no change of position. Being dragged by the wing is irregular and has no step pattern |
| **Running** | Step frequency 2.5–3.5 Hz, higher peaks | |
| **Walking away** (base version, C4) | Without motion sensor: an accurate position at least 40 m from the landing point | Only without motion sensor, because being dragged by the wing also moves the position |
| **Flying** | Flight state detected again (airspeed, gliding, climbing) | A top landing followed by another launch is a normal all-clear |
| **Skiing** (speedriding) | Profile-specific | |
| Phone use | Unlock, tap | Only as "OK" during an active check-back; otherwise an attenuator (could be a person helping) |
| "End flight" | By the pilot in the app | |
| Travelling in a vehicle | Attenuator | Can also be the transport after a rescue; then irrelevant |

---

## 5. Sequence and hand-over to the app

### 5.1 Levels

| Level | Name | What happens | Hand-over to the app |
|---|---|---|---|
| 0 | Observe | Normal flight, features are computed continuously | Status only (phase) |
| 1 | **Pre-alarm** | Suspicion in flight (F1–F4) | Event `PreAlarm` → the app raises the tracking rate, keeps the device awake and stores high-frequency raw data. Optionally a silent notification to flying buddies |
| 2 | **Waiting** | End of flight detected, waiting time running (e.g. 20–60 s, depending on suspicion) | `FlightEnded(suspicion, reasons)` |
| 3 | **Check-back** | Countdown of up to 60 s: vibration, sound, "Are you OK?" display | `AskPilot(deadline)` → the app shows and plays |
| 4 | **Shrill alarm** | Last part of the countdown (e.g. last 20 s): full volume, shrill | `Siren` |
| 5 | **Alarm to contacts** | Contacts one after another, each until confirmation (if the channel supports it) or until the deadline expires | `Alarm(contact n, message)` → sent by the app via the available channels (section 6) |
| 5a | **Alarm delivered** | As soon as an alarm with coordinates has demonstrably been delivered: siren off, **reassuring display or announcement**, e.g. "An alarm has been raised and your position sent. Stay calm, help has been informed." The contact sequence continues in the background | `AlarmDelivered` → the app stops the siren and shows the message |
| 6 | Rescue | A contact alerts the rescue services. Later directly, if there is an agreement with the rescue organisations | – |
| ✓ | **All-clear** | At any time through G4, "OK" or remote cancel | `AllClear(reason)` → running alarms are revoked and the contacts informed |

Example timeline (hard impact, pilot does not respond):

```
t=0      end of flight with impact peak 8 g (E1)    → suspicion HIGH, level 2, waiting 90 s
t=90 s   no locomotion                              → level 3, check-back, countdown 60 s
t=130 s                                             → level 4, siren at full volume
t=150 s  no response                                → level 5, contact 1 (deadline 3 min)
t=330 s  contact 1 does not confirm                 → contact 2 …
```

### 5.2 Who does what?

- **The core** manages states, times and levels and produces events with reasons. It uses **the timestamps of the data**, not the device clock. This means recorded flights can be replayed exactly the same way.
- **The app** executes: display, sound, sending. It reports results back: pilot cancelled, message sent, contact confirmed.
- **No server run by the project.** The core only knows abstract channels: the app reports which channels it has and whether a channel delivers confirmations. Without confirmation the core moves to the next contact when the deadline expires.
- **Consequences that must be stated openly:**
  - If the phone is destroyed or has no network, only an app backend (N2) or FANET can still help.
  - **On the iPhone an app without any backend cannot reach contacts automatically**: it cannot send an SMS without a tap and cannot call automatically. What remains is the partner app's backend, a hand-over to the Rega app (section 6) and FANET.
  - On Android, SMS and calls are possible without user action, but are subject to Google Play's permission rules.

### 5.3 Platform restrictions for the alarm

- **Android:** full volume can be forced via the alarm audio channel. Sending SMS without user action requires the `SEND_SMS` permission, which Google Play only allows in exceptional cases. The policy must be checked.
- **iOS:** full volume despite silent mode is only possible with the **Critical Alerts** entitlement. Apple reviews each app individually, and the user must also agree. According to developer reports, the sound is limited to about 30 s, so it must be repeated. Each partner app must apply for the entitlement itself. iOS does not send SMS without the user tapping (see 5.2).
- **Background operation:** this is the app's responsibility (active location in the background). The core reports when data stops arriving (G8).

---

## 6. Alerting channels

| Channel | Automatic? | Status |
|---|---|---|
| Partner app backend → contacts (push, SMS, call) | Yes, if the app has a backend | The app's responsibility, not the project's |
| **Rega app** | Unclear. The Rega app already has **activity monitoring**: if the user does not respond or does not move for a long time, up to three emergency contacts are called automatically (a feature for patrons). It transmits coordinates and battery level to the operations centre and falls back to SMS without a data network. No public interface for third parties was found | Open: is there a way to hand a suspicion over to the Rega app (e.g. via deep link or SDK)? That would close the gap on the iPhone |
| **Garmin Response** (emergency response centre, formerly GEOS IERCC) | Unclear. Other providers (e.g. Zoleo) reportedly have their emergency calls handled by the Garmin centre | Open: whether smartphone alarms can be passed on |
| SMS directly from the phone | Android only (Play policy) | Fallback |
| **FANET** | Yes, if a FANET device is connected. Ground messages (type 7) have a status *"Distress call automatically"*. OGN receivers forward it, and flyXC marks such tracks as an emergency | Clarify whether the devices allow sending via their interface. According to its own issue, XCTrack does not yet support FANET ground messages |
| **Garmin inReach** | Unclear. Garmin offers integrators a Bluetooth API (on request); whether an SOS can be triggered through it is not documented | Open |
| The smartphone's satellite emergency call (iOS, Android) | **No.** No interface for third-party apps, at most a hint to the user | Manual only |
| Rega or 112 directly | No (no API) | Aim for an agreement with the rescue organisations |

---

## 7. Discipline profiles

| Discipline | Specifics for detection |
|---|---|
| Paragliding | Base profile |
| Tandem | Higher wing loading and speeds; two people (only the pilot's phone is monitored) |
| Hike & fly | Walking *before* launch must not disturb the launch phase; launches at unusual places |
| Speedflying / speedriding | High speeds close to the terrain; often skiing after landing (own locomotion pattern) |
| Hang gliding | Prone position, different phone placement; higher airspeeds; landing on the feet or on wheels |
| Paramotor, trike | Engine vibration in the accelerometer (useful: the engine suddenly going quiet). Launch from flat ground; landing on roads or fields |

---

## 8. Architecture (Kotlin Multiplatform)

```
accidetect/
├─ core-model        Data types: samples, profile, parameters, events, reasons
├─ core-features     Signal processing: vario fusion, wind estimation, steps, load factor, rotation …
├─ core-detectors    Individual events with thresholds
├─ core-scenarios    Rule language in YAML (parser + evaluation), scenarios F*/E*/N*/H*
├─ core-escalation   State machine of levels 0–6, all-clear
├─ core-geo          Landability map, terrain model, landing fields (offline packages)
├─ api               Public interface for Android (Kotlin) and iOS (Swift via the KMP framework)
├─ tools-replay      Play back recorded flights, show a timeline with events (JVM, desktop/web)
└─ tools-dataset     Log format, labelling, evaluation (detection rate, false alarms)
```

Interface draft:

```kotlin
class AcciDetect(profile: PilotProfile, params: ParameterSet) {
    fun onSample(sample: Sample)          // Imu, Gnss, Baro, Traffic, ExternalVario, Tick …
    fun onUserAction(action: UserAction)  // ImOk, NeedHelp, EndFlight, RemoteCancel
    fun onActionResult(r: ActionResult)   // SirenPlaying, AlarmSent(n), AlarmDelivered(n), ContactAcknowledged(n)
    // Events via a listener (instead of Flow): easier to use from Swift, no coroutines needed
    // Phase, FlightEnded, AskPilot, Siren, Alarm, AlarmDelivered, ContactAcknowledged, AllContactsTried, AllClear
}
// Implemented in the skeleton: core/src/commonMain/kotlin/org/accidetect/core/AcciDetect.kt
// Every DetectionEvent contains: time, scenario IDs, reasons (feature, measured value, threshold), confidence
```

---

## 9. Licence and liability

**GPL vs. MPL – recommendation: MPL-2.0 for the core**
- With the **GPL**, every app that includes the core would also have to be under the GPL. As far as I know XCTrack is freeware but not open source; that would need to be confirmed. In addition, the GPL is considered hard to reconcile with App Store terms. Both would slow adoption.
- The **MPL-2.0** works at file level: whoever changes the core must disclose the changes. The app itself may remain closed. This fits the goal that as many apps as possible use the core and improvements flow back into it.
- Scenario and parameter files also under MPL-2.0. A later data set e.g. under CC BY 4.0. **Flight data is personal data** (GDPR or revised Swiss FADP), accident data possibly health data. Explicit consent and anonymisation are required.

**Liability** (not legal advice): for the order end user → app developer → project entity to apply, the following is needed:
- the licence's disclaimer of warranty (included in the MPL),
- terms of use in every app with explicit consent and the clear statement "supplementary aid, not a replacement for emergency devices",
- documentation of the known limits,
- a legal review before the first release (Switzerland: Product Liability Act, Code of Obligations).

---

## 10. Open questions

**Answered on 13.12.2026** (entered in section 0): no server run by the project, monitoring ends after "OK", the siren stops after the alarm has been delivered and the person is reassured, offline maps yes, FANET information on collision yes, MPL-2.0 yes, tandem passenger not a separate case.

**Still to be clarified** (by the project owner):
1. **Rega:** is there an interface to the Rega app (deep link, SDK)? The Rega app's activity monitoring with up to three contacts largely matches level 5.
2. **Garmin:** connecting inReach via the Bluetooth API (on request) – can an SOS be triggered automatically through it?
3. **Channels and order of contacts:** which channels, how long per contact, what happens after the last contact? Depends heavily on 1 and 2.
4. **iPhone without backend:** do we accept that an iOS app without its own backend and without a Rega hand-over cannot reach the contacts automatically? Or does a backend become a prerequisite for iOS partner apps?

---

## Sources (new in this document)

- [FANET protocol (glidernet/ogn-aprs-protocol)](https://github.com/glidernet/ogn-aprs-protocol/blob/master/FANET.protocol.txt) · [FANET protocol (3s1d/fanet-stm32)](https://github.com/3s1d/fanet-stm32/blob/master/Src/fanet/radio/protocol.txt) · [flyXC: emergency flag for FANET](https://github.com/vicb/flyXC/pull/490) · [XCTrack issue #380 FANET](https://gitlab.com/xcontest-public/xctrack-public/-/issues/380)
- [Rega app](https://www.rega.ch/en/our-missions/this-is-how-we-help-you/rega-app) · [Rega FAQ](https://www.rega.ch/de/ueber-uns/faq.aspx?kid=76) · [Garmin Response / Interactive SOS](https://www.garmin.com/en-US/inreach-professional/interactive-sos-and-garmin-response-team/) · [Panbo: Garmin buys GEOS](https://panbo.com/garmin-buys-geos-good-or-bad-for-send-distress-services/)
- [Garmin inReach Developer Portal](https://developer.garmin.com/inreach-portal/overview/) · [Garmin IPC Inbound](https://developer.garmin.com/inReach/IPC_Inbound.pdf)
- [Apple: Interruption Level Critical](https://developer.apple.com/tutorials/data/documentation/usernotifications/unnotificationinterruptionlevel/critical.md) · [Critical Alerts: sound duration](https://developer.apple.com/forums/thread/783705) · [Critical Alerts entitlement](https://newly.app/articles/critical-alerts-entitlement)
