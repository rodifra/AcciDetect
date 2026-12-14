"""English texts of the website. Values are HTML."""

T = {
    "title": "AcciDetect – accident detection for paragliding apps",
    "description": "Open core for detecting paragliding accidents in Android and iPhone apps: after a suspicious end of flight it asks the pilot and raises the alarm if nobody answers. Non-commercial, in development.",
    "nav_label": "Contents",
    "nav_why": "Why",
    "nav_flow": "How it works",
    "nav_sensors": "Sensors",
    "nav_test": "Testing",
    "nav_track": "Live tracking",
    "track_h2": "Live tracking of test flights",
    "track_p": "Anyone using the test app can show their flight live on a map: position, track, current alarm level and every event with its reason. The app opens the map with “Open tracking map” or shares the link with “Share map link”. The link contains the random device ID; without it nothing can be seen.",
    "track_label": "Device ID (shown in the app under “Test tracking”)",
    "track_btn": "Open map",
    "track_note": "Before the map opens you confirm with one click that you are a person. The check runs in your browser, without third parties. For tests only – not an alerting service.",
    "nav_join": "Get involved",
    "nav_disclaimer": "Disclaimer",
    "nav_privacy": "Privacy",
    "lang_label": "Language",

    "h1": "Using the sensors you already carry for more safety",
    "lead": "AcciDetect is an open core that flight apps on Android and iPhone can build in. It reads GNSS, the motion sensor and, if available, the barometer. After a suspicious end of flight it asks the pilot and raises the alarm if nobody answers. Anyone who walks or runs away is fine.",
    "status_note": "Status December 2026: draft and test phase. The thresholds are first assumptions, not yet checked against real flights. Not for real emergencies.",
    "scene_label": "Drawn alpine landscape. A paraglider takes off from a ridge on the left, the track leads down to a meadow. There an impact of 8 g, followed by a check-in prompt, a siren and alarms to two contacts.",
    "scene_caption": "Drawn from the project's replay demo: a synthetic test flight with a hard impact, evaluated by the core. Times from the start of recording.",

    "why_h2": "Why AcciDetect is needed",
    "why_intro": "Paragliding accidents often happen where nobody is looking: in a forest, in a gully, behind the next ridge. What matters then is how quickly someone finds out.",
    "why1_h": "Watches and phones are not built for flying",
    "why1_p": "Crash and fall detection on smartwatches and smartphones is designed for car accidents and everyday falls. In air sports, accelerations, altitudes and speeds are completely different, so these features are of very limited use: they can trigger falsely after a landing that is merely less than perfect, or miss an accident without a hard impact, such as a tree landing. An SOS button only helps if you can still press it.",
    "why2_h": "Flying alone means nobody notices",
    "why2_p": "Many pilots fly alone, especially cross-country. Anyone who can no longer call for help after an accident may not be found at all, or only once someone notices they are missing, happens to pass by or happens to be watching the live tracking. Valuable time goes by, and with serious injuries it is decisive.",
    "why3_h": "Safer competitions",
    "why3_p": "In competitions, participants rely on the organisers. In the past, some accidents where the alarm came too late might well not have ended tragically. A status display that is easy to understand, with clear indications of possible accidents, makes the sport safer.",
    "why_closing": "AcciDetect is an open core that any flight app can build in. That way no app has to close this gap on its own, and everyone benefits from the same tested rules.",

    "flow_h2": "The core always says why",
    "flow_p": "Every decision comes with its reasons: which module, which measurement, which threshold. The app shows them and the tracking records them. That way every alarm and every all-clear can be understood afterwards, and the thresholds can be tuned deliberately.",
    "log": """00:00:15  Phase: FLIGHT
00:03:21  End of flight detected, <span class="r">suspicion HIGH</span>
          ● [E1] Impact peak 8.0 g (threshold 6.0 g),
                 1.0 s before end of flight
00:03:26  CHECK-IN “Are you OK?”, deadline 60 s
          ● [N1] No movement for 0.3 min
00:04:06  <span class="r">SIREN</span> at full volume
00:04:26  <span class="r">ALARM to contact 1</span>, position ±5 m
00:07:26  ALARM to contact 2""",
    "log_caption": "Output of the replay demo, sensor messages omitted. The core itself logs in German; translated here.",
    "phone_label": "Phone showing the test app's check-in: alarm in 42 seconds, buttons I'm OK and Help",
    "phone_warn": "Test app – not a substitute for emergency alerting",
    "phone_state": "AFTER_FLIGHT · CHECK-IN",
    "phone_countdown": "Alarm in 42 s",
    "phone_reasons": "<b>●</b> [E1] Impact peak 8.0 g (threshold 6.0 g)<br><b>●</b> [N1] No movement for 0.3 min",
    "phone_sensors": "<i>gnss</i><i>accelerometer</i><i>gyroscope</i><i>barometer</i>",
    "phone_ok": "I'm OK",
    "phone_help": "Help!",

    "chain_h2": "After the flight: wait, ask, then alert",
    "chain_p": "How long the core waits depends on the suspicion. Walking, running, a new take-off or “I'm OK” ends the chain at any time.",
    "chain_note": "Bar length: defaults for suspicion HIGH. With suspicion ELEVATED the core waits 2 min, without suspicion 5 min, after a soft touchdown 10 min. All times are parameters.",
    "chain_c1": "<b>Contacts one after another.</b> If a contact does not confirm within 3 min, the next one is alerted. Once the alarm with coordinates has been delivered, the siren stops and the phone says: help has been informed.",
    "chain_c2": "<b>Better one check-in too many.</b> A missed accident weighs more than a false alarm. After every end of flight without movement afterwards, the core eventually asks.",
    "chain_c3": "<b>No server, no costs.</b> The core decides, the app acts. Which channels it uses (SMS, its own backend, FANET) is up to the app.",

    "sens_h2": "Runs on the minimum, gets better with every sensor",
    "sens_p": "The core detects by itself which sensors deliver data and reports which modules can run with them. If a sensor fails, it shows up immediately in the app and in the tracking.",
    "sens_legend": "● full &nbsp; ◐ limited &nbsp; – not possible. Below the line: planned, not yet implemented. Each tier includes the previous one.",


    "test_h2": "How we test",
    "test_p": "Before any of this can help in a real emergency, it needs many real flights. The project has three tools for that.",
    "tool1_h": "Android test app",
    "tool1_p": "Records raw data, shows state and reasons, all parameters are adjustable. Optionally sends real test SMS to stored contacts. Includes a simulation for dry runs on the ground.",
    "tool2_h": "Test tracking",
    "tool2_p": "Small server with a web view: map, track, current alarm stage, sensors and every status change with its reason. The app buffers data through coverage gaps and sends it later.",
    "tool3_h": "Replay",
    "tool3_p": "Replays recorded flights with different parameters. Same data, same result, because the core only uses the timestamps of the measurements.",
    "copy": "Copy",
    "cmds": """./gradlew :core:jvmTest                                  # core tests
./gradlew :tools-replay:run --args="--demo --with-baro"  # demo in the terminal
./gradlew :tools-replay:run --args="--sensors"           # sensor tier overview
./gradlew :tools-tracker:run --args="--port 8080"        # tracking with web view
./gradlew -p android-testapp :app:assembleDebug          # test app (Android SDK required)""",

    "join_h2": "Get involved",
    "join_p": "AcciDetect is a community project for all interested app developers. The core is licensed under the Mozilla Public License 2.0: building it in is free, changes to the core flow back.",
    "join_pilots": "<b>Pilots:</b> record flights with the test app and share the raw data. Normal flights are already valuable, because they show how often false alarms occur. Recordings from safety training over water are especially wanted: spirals, collapses, stalls and reserve throws under supervision. Please do not provoke accidents such as tree landings for this.",
    "join_apps": "<b>App teams and competitions:</b> build in the core and tell us what is missing. The interface is deliberately small: measurements in, events out. Contact: <a href=\"mailto:accidetect@zagboom.ch\">accidetect@zagboom.ch</a>",

    "disc_h2": "Notes and disclaimer",
    "disc_p": "AcciDetect is a <b>non-commercial community project</b> in its development and test phase. It is not for profit, sells nothing and collects no data.",
    "disc1_h": "Use at your own risk",
    "disc1_p": "Any use of the core, the test app and the tracking is at your own risk. The software is provided as is, without warranty. To the extent permitted by law, the contributors accept no liability for damage arising from use or non-use. The MPL-2.0 licence also applies.",
    "disc2_h": "No guarantee that an accident is detected",
    "disc2_list": "<li>The thresholds are untested assumptions.</li><li>Sensors may be missing or throttled.</li><li>Battery, phone or mobile network may fail.</li><li>Some accidents look like a normal landing to the sensors, for example hanging in a tree without impact.</li>",
    "disc3_h": "No guarantee against false alarms",
    "disc3_p": "AcciDetect may raise an alarm although nothing has happened, and deliberately accepts this. Anyone who stores contacts should tell them in advance that test alarms are possible and agree on how they should respond.",
    "disc4_h": "Not a substitute for emergency calls",
    "disc4_p": "If you can, call for help yourself: <b>112</b> (Europe), in Switzerland Rega <b>1414</b>. AcciDetect does not replace a reserve parachute, emergency beacon, live tracking, radio or a flying companion. It is not a certified emergency, protective or medical product. Please do not take more risks because of AcciDetect.",
    "disc5_h": "Test app",
    "disc5_p": "A tool for collecting data, not for real emergencies. SMS are only sent when enabled, are marked TEST and may incur costs. The siren is very loud.",
    "disc6_h": "Data and privacy",
    "disc6_p": "The core computes only on the phone. The test app only sends data to a tracking server that you enter yourself. Shared flight data is used only for development, anonymised before publication, and accident data is handled with respect for those affected.",
    "disc7_h": "Contributions welcome",
    "disc7_p": "Bug reports, flight data, experience from rescue missions, notes on thresholds and code are explicitly welcome:",

    "priv_h2": "Privacy",
    "priv1_h": "Responsible",
    "country": "Switzerland",
    "priv2_h": "What this website collects",
    "priv2_p": "Nothing. There are no cookies, no tracking, no analytics and no third-party content. Fonts and graphics are served from the same server.",
    "priv3_h": "Server logs",
    "priv3_p": "The hosting provider (Metanet AG, Switzerland) stores technically necessary data such as IP address, time and requested page in log files to ensure operation and security. They are not analysed and are deleted after the provider's retention period.",
    "priv6_h": "Test tracking",
    "priv6_p": "If you use the Android test app with tracking switched on, it sends your location, flight status and events to this server. The data is stored at Metanet in Switzerland, can only be viewed through the link with the random device ID created by the app, and is used solely to test the detection. Before the map is shown, the browser confirms with a small computing task that a person is accessing it; the server then sets a technically necessary cookie (acci_human, valid for 12 hours, no personal data). No third party is involved in this check. It is deleted once a device has sent nothing for 30 days, or earlier on request. The tracking map loads the Leaflet map library from unpkg.com and map tiles from OpenStreetMap; your IP address is transmitted to these services.",
    "priv4_h": "Email",
    "priv4_p": "If you write an email, your details are used only to reply and for collaboration in the project, and are not passed on.",
    "priv5_h": "Your rights",
    "priv5_p": "Under the Swiss Federal Act on Data Protection (FADP) you can request access to, correction and deletion of your data. An email to the address above is enough.",

    "footer_left": "AcciDetect · non-commercial · MPL-2.0 licence · draft, not for real emergencies",
    "contact": "Contact",
}

ACCI = {
    "start": "Take-off 0:15",
    "tags": [["3:06", "Impact 8 g", 1], ["3:26", "Check-in “Are you OK?”", 0], ["4:06", "Siren, full volume", 1],
             ["4:26", "Alarm to contact 1", 1], ["7:26", "Alarm to contact 2", 1]],
    "steps": [["w", "Wait", "Walking, running, flying?", 20, "20 s"],
              ["q", "Check-in", "“Are you OK?” with vibration", 40, "40 s"],
              ["s", "Siren", "full volume", 20, "20 s"],
              ["c", "Contact 1", "alarm with position", 180, "3 min"],
              ["c", "Contact 2 …", "if not confirmed", 180, "3 min"]],
    "tiers": [["Minimum", "GNSS + motion sensor"], ["+ Barometer", "vario, touchdown behaviour"],
              ["+ Maps", "terrain, landing fields"], ["+ Traffic", "FLARM, FANET, OGN"]],
    "head": "Module",
    "planned": ", planned",
    "rows": [["P1", "Flight phase", "core function"], ["P2", "Vario", "core function"],
             ["C1", "Walking or running", "all-clear"], ["C2", "New flight", "all-clear"],
             ["E1", "Hard impact", "scenario"], ["N1", "No movement for a long time", "scenario"],
             ["M1", "Touchdown behaviour", "amplifier / attenuator"], ["E5", "Take-off accident", "scenario"],
             ["F1", "Spiral, autorotation", "scenario"], ["F2", "Collapse near the ground", "scenario"],
             ["F3", "Under the reserve", "scenario"], ["F4", "Collision", "scenario"],
             ["H2", "Phone lost", "scenario"], ["E2", "Flight ends above ground", "amplifier only"],
             ["E3", "Unlandable terrain", "amplifier"], ["E4", "Water", "amplifier"],
             ["M2", "Known landing field", "attenuator"], ["H1", "Phone put down", "attenuator"]],
    "copy": ["Copy", "Copied", "Not possible"],
}
