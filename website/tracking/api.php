<?php
// Entry point of the tracking interface. The logic lives outside the web folder.
require dirname(__DIR__, 2) . '/tracking-server/tracker.php';
tracker_main();
