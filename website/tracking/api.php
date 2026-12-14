<?php
// Einstieg für die Tracking-Schnittstelle. Die Logik liegt ausserhalb des Web-Verzeichnisses.
require dirname(__DIR__, 2) . '/tracking-server/tracker.php';
tracker_main();
