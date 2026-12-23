# Disclaimer and important notes

As of: December 2026

AcciDetect is a **non-commercial community project** in the development and testing phase. It does not aim to make a profit, sells nothing and does not collect data.

## Use at your own risk

Any use of the core, the test app, the tracking and all other parts is **at your own risk**. The software is provided as is, without warranty of any kind. To the extent permitted by law, the people involved are not liable for damage resulting from its use or non-use. The Mozilla Public License 2.0 also applies, in particular its sections 6 and 7.

## No guarantee that an accident is detected

AcciDetect can miss accidents. Reasons include:
- Thresholds are first assumptions and have not yet been checked against real accident flights.
- Sensors are missing, deliver wrong values or are throttled by the operating system.
- The battery is empty, the phone is damaged or lost in the accident, or the app is killed by the system.
- Without a mobile network no alarm can be sent.
- Some accidents cannot in principle be told apart from a normal landing with phone sensors, e.g. hanging in a tree without an impact.

## No guarantee against false alarms

AcciDetect can raise an alarm even though nothing has happened. The concept accepts this deliberately: a missed accident weighs more than one check-back too many. Anyone who enters contacts tells them beforehand that test alarms are possible and agrees with them how to react.

## No replacement for emergency calls and safety equipment

- AcciDetect does not replace raising the alarm yourself. If you can, call for help yourself: Rega **1414**, European emergency number **112**.
- AcciDetect replaces neither a reserve parachute nor a personal locator beacon (PLB), live tracking, radio or a companion.
- AcciDetect is not a certified product: neither personal protective equipment nor a medical device nor a recognised emergency call system.
- Please do not change your own risk behaviour because of AcciDetect. An alarm system does not make flying safer; at best it can speed up help.

## Test app

- The test app is a tool for collecting data, not for real emergencies.
- Every alarm is really sent as SMS to the contacts entered, also in a simulation. The SMS are marked as TEST and may incur costs with your mobile provider.
- The siren plays at full volume. Take care when testing close to your ear.
- The app is not distributed through an app store and has not been reviewed by third parties.

## Data and privacy

- The core computes exclusively on the phone and sends nothing itself.
- The test app stores raw data and events locally on the phone. During tracking, which only starts with the pilot's agreement, the app sends position and events to a shared map and uploads the recording after the flight for research, to the tracker address, which is pre-filled with the project's test tracking accidetect.zagboom.ch/tracking. On the shared map everyone with the link sees the display name, position and track of a pilot during tracking and up to 12 hours afterwards; the details are only visible with the random device ID that alerted contacts receive. Tracking data is deleted after 30 days without new data, recordings after the test phase, at most 2 years. Anyone can also run their own server.
- Anyone who shares flight data with the project decides about it themselves. Shared data is only used for development and anonymised before any publication.
- Data from accident flights is handled with particular care and respect for those affected and their relatives.

## Collaboration is welcome

Bug reports, flight data, experience from rescue missions, hints on thresholds and code contributions are explicitly welcome. Contact: accidetect@zagboom.ch. How to contribute is described in [CONTRIBUTING.md](CONTRIBUTING.md).
