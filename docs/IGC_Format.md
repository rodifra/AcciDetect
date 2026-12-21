# Recordings as IGC files

The test app records every flight and every simulation as an IGC file. Flight analysis programs can open it like any other track; `tools-replay` can replay the complete flight from it, because it also contains the motion data. Written and read by `IgcWriter` and `Igc.read` in the core (`core/.../report/Igc.kt`).

Basis: IGC GNSS Flight Recorder Specification, 2nd edition with Amendment 8 (2023). It provides three-letter codes for linear acceleration (`ACX`, `ACY`, `ACZ`) and turn rates (`ANX`, `ANY`, `ANZ`), but does not define their number format. The formats below are therefore our own choice.

| Record | Content |
|---|---|
| `A` | `AXYYACCIDT`; `XYY` stands for recorders without IGC approval |
| `H` | Date (UTC), pilot, phone, app version, altitude references. The glider type of simulations is `SIMULATION`. |
| `B` | One per GNSS fix (about 1 per second) |
| `K` | One per motion sample (about 50 per second) |
| `L` | `LXYYHHMMSSsss,` followed by `ACTION,…` (input), `RESULT,…` (feedback on alerting) or `EVENT,…` (event of the core) |

**Additions to the B record**

| Bytes | Code | Content |
|---|---|---|
| 36–38 | `FXA` | Accuracy in m (95 %, twice the value of the phone) |
| 39–41 | `TDS` | Milliseconds |
| 42–43, 44–45 | `LAD`, `LOD` | Fourth and fifth decimal of the minutes of latitude and longitude |
| 46–50 | `GSP` | Ground speed in 0.01 km/h |
| 51–54 | `ACZ` | Highest total load since the previous fix in 0.01 g, independent of the position of the phone |

**K record.** The `J` record says which columns are present; without a gyroscope or barometer theirs are missing.

| Code | Content |
|---|---|
| `TDS` | Milliseconds |
| `ACX`, `ACY`, `ACZ` | Acceleration including gravity in 0.001 g, six characters |
| `ANX`, `ANY`, `ANZ` | Turn rate in 0.1 °/s, six characters; `999999` = unknown |
| `XXP` | Air pressure in 0.01 hPa (own code; the prefix `X` is provided for this) |

**Deviations and limits**

- The axes of the K record are those of the **phone** (x to the right, y up, z out of the screen), not those of the glider, because nobody knows how the phone lies in the pocket.
- The specification intends K records for data needed less often than fixes. We use them the other way round, because additional B records would confuse analysis programs. Programs that do not know the codes should skip them.
- The file has no `G` record (signature). It is not valid as proof for competitions or records.
- An hour of flight takes about 10 MB, compressed about a tenth.
- The file contains the pilot's name and the exact track. Remove the name before you share a recording if you wish to remain anonymous.

Files of other recorders can be replayed too, but only with position and altitude: without motion data the core cannot detect impacts.
