# Changelog

Changes of the libraries on Maven Central (`io.github.rodifra:accidetect-*`).

## 0.1.0-alpha2

**Breaking:** `SafetyLevel` follows the levels of the [Paragliding Safety Framework](https://github.com/p-a-w/paragliding-safety-framework): `OK` is now `NORMAL`, `SUSPECTED` is now `CRITICAL_SUSPECT` (see [docs/Paragliding_Safety_Framework.md](docs/Paragliding_Safety_Framework.md)).

New:
- **Base version with GPS only:** `gpsOnly = true` at all three stages leaves the motion sensors off and needs no wake lock. New scenario E7 (strong sink of 4 m/s or more before the end of flight) works with GPS alone; without motion sensor, walking 40 m away from the landing point gives the all-clear.
- **Battery:** motion data in batches from wake-up sensors where the phone allows it, gyroscope only in flight, no permanent wake lock. `addLocation(location)` lets an app share the positions it already has.
- New scenario E6: tumble or fall at the landing (impact of 4 g or more at 3 m/s or more).

Changed:
- The check-back after a suspected accident comes after 90 s instead of 20 s.
- F1 (unrecovered rotation) counts only rotations that start before or at the touchdown and go at least 70 % in one direction.
- Steps at the landing give a provisional all-clear: the check-back waits until 60 s without steps.

## 0.1.0-alpha1 (24 December 2026)

First preview: core, and the stages Detect, Ask and Alert for Android.
