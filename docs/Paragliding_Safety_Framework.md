# Collaboration with the Paragliding Safety Framework

AcciDetect and the **[Paragliding Safety Framework](https://github.com/p-a-w/paragliding-safety-framework)** (PSF, by [@p-a-w](https://github.com/p-a-w)) work on the same question: how can software notice that a pilot may need help? The two projects agreed on 31.12.2026 to work together. For now they stay in **separate repositories** with their own licences and use **the same terms**. AcciDetect follows the PSF terminology wherever the two describe the same thing.

| | Paragliding Safety Framework | AcciDetect |
|---|---|---|
| Focus | Open contracts I1 (input) and I2 (judgement), reference analysis | Detection core on the phone, check-back and alarm |
| Data | Live-tracking windows on the server (SS) and device data on the client (CS) | Phone sensors: GNSS, accelerometer at 50 Hz, gyroscope, barometer if present |
| Language | PHP 8 command-line tools | Kotlin Multiplatform (Android, iOS), Android libraries |
| Licence | MIT | MPL-2.0 |

## How the parts fit

The PSF describes a pipeline of three modules:

```text
[ Data ]  -- I1 -->  [ Analysis ]  -- I2 -->  [ Alarm ]
```

| PSF module | In AcciDetect |
|---|---|
| Data | The app or `accidetect-android` reads the sensors and passes samples (`ImuSample`, `GnssSample`, `BaroSample`) to the core |
| Analysis | The core (`AcciDetect`, `SimpleDetector`): flight phase, scenarios, reasons. Comparable to the client-side pipeline (CS), with denser data |
| Alarm | `accidetect-android-ask` (check-back, siren) and `accidetect-android-alert` (contacts one after another) |

One difference stays: in the PSF the alarm acts on the judgement only. In AcciDetect the waiting times and the check-back are part of the core, because they depend on what the sensors show after the landing (steps, standstill).

AcciDetect's **integration stages 1–3** (detect, ask, alert) say how much of the alarm module a library takes over. They are not the same as the PSF's **Stage 1** (movement trace) and **Stage 2** (judgement), which are steps inside the analysis.

## Terminology

| PSF | AcciDetect | Note |
|---|---|---|
| `level` `normal` | `SafetyLevel.NORMAL` | No suspicion |
| `level` `watch` | `SafetyLevel.WATCH` | Flight ended, the pilot has not walked yet. Normal after every landing |
| `level` `warning` | – | Part of the I2 contract, set by neither project yet |
| `level` `critical_suspect` | `SafetyLevel.CRITICAL_SUSPECT` | An accident is possible, somebody has to look at it |
| `indicators` `no_data` | `SafetyLevel.NOT_READY`, sensor detection | AcciDetect says which sensor is missing |
| `indicators` `standstill` | Scenario N1, no locomotion after the flight | |
| `indicators` `movement` | All-clear by walking, running or flying (C1, C2) | |
| `modifiers` `imok` | `imOk()`, `UserAction.ImOk` | The pilot's own statement, may only downgrade |
| `modifiers` `notok` | `needHelp()`, `UserAction.NeedHelp` | Leads straight to the alarm |
| `action_class` `review` / `escalate` | `WATCH` / `CRITICAL_SUSPECT` | AcciDetect escalates itself: check-back, siren, contacts |
| `uncertainty` | – | AcciDetect gives reasons with measured values and thresholds instead |
| Stage 1 labels `flight`, `walk`, `still`, `gap` | Flight phase (`FLUG`), steps (walking, running), standstill, missing samples | |
| Stage 1 label `sink_strong` | Vario, scenario F1 (spiral) | AcciDetect uses the gyroscope only for spirals and SAT-like rotation |
| `session_id` | Device ID of the test tracking | Opaque in both |

Older versions of AcciDetect (up to 0.1.0-alpha1) called the levels `OK` and `SUSPECTED`.

## A first comparison

The speed landing of 30.12.2026 (test app, GNSS and motion sensors, no barometer) was evaluated by both:

| | Result |
|---|---|
| PSF, `igc_to_pgsf_i1_cs_dump_batch.php` | 49 windows: 15 `normal` (flight), 34 `watch` (standstill before the launch and after the landing), never `critical_suspect` |
| AcciDetect before 31.12.2026 | Suspicion HIGH from a flapping cockpit (F1), check-back |
| AcciDetect from 31.12.2026 | Steps at the landing give a provisional all-clear, walking after 78 s, no check-back |

The comparison shows how the projects complement each other: the PSF judges from GNSS alone and stays calm, AcciDetect sees the steps and the impact with the accelerometer. The PSF walk rule (at least 2 km/h over at least 40 m) can fill the gap where AcciDetect has no motion data.

## Planned together

- **I2 from the core:** AcciDetect emits its result additionally as an I2 object, so that both projects can be compared window by window.
- **Shared test cases:** synthetic flights in both directions (PSF fixtures as AcciDetect tests and the other way round).
- **Thresholds:** compare and agree, especially for walking, standstill and strong sink.
- **Flight data:** recordings are exchanged only privately. Accident recordings go into no repository, not even a private one.

A shared GitHub organisation (`open-paragliding-safety`) is prepared but not created yet.
