# Contributing to AcciDetect

Thank you for your interest! AcciDetect depends on pilots, app developers and sensor experts working together.

## How you can contribute

- **Assess scenarios:** read the catalogue in [docs/02_Concept.md](docs/02_Concept.md) (section 4). Do the assumptions match your flying experience? What is missing?
- **Provide data:** recordings with accelerometer (≥ 50 Hz), GNSS and – if available – barometer. Especially valuable: normal flights (for the false-alarm rate) and reserve throws from safety training. Only with the consent of everyone involved and without personal data, please. How to record with the test app is described in [docs/Install_and_Test.md](docs/Install_and_Test.md).
- **Code:** new scenarios, better signal processing, tools.

## Rules for code

1. **Every rule provides a reason** (`Reason`) with measured value and threshold in plain language.
2. **Every threshold is a parameter** in `Params` with unit and description – no numbers hidden in the code.
3. **No platform dependencies in the core** (`commonMain`): no sensors, no network, no clock. Time comes only from the timestamps of the samples.
4. **Principle G3:** never base a decision on absolute descent values or ground speed alone – the air mass moves.
5. **Tests:** every scenario needs tests for "is detected" and for the typical false-alarm situations.
6. **Licence:** every new file carries the MPL-2.0 header (see existing files).
7. **Language:** code, comments and documentation are in English. Enum values and keys of the data formats are partly German (e.g. `RUECKFRAGE`, `geraet`); they are part of the interface and stay as they are so that existing logs, apps and servers remain compatible.

## Adding a scenario (short guide)

1. Add an entry to `ModuleCatalog` (set `implemented = true` once the module works).
2. Add parameters to `Params`.
3. Implement the rule as a `FlightEndModule` (or later as an in-flight rule) in `scenarios/` and register it.
4. Write tests with `SyntheticFlight` or real logs.
5. Use `accidetect-replay` on a log to check that the reason is understandable.
