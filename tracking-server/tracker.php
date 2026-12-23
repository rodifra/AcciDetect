<?php
/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

/*
 * AcciDetect test tracking, PHP version for ordinary web hosting.
 * Same interface as the Java tracker in tools-tracker/ (German parameter names are part of it):
 *
 *   POST   api/v1/upload?geraet=ID     append NDJSON lines
 *   GET    api/v1/log?geraet=ID&ab=N   lines from number N
 *   DELETE api/v1/log?geraet=ID        archive the log
 *   GET    api/v1/geraete              list of devices (admin token only)
 *   POST   api/v1/ack?geraet=ID&kontakt=N  an alerted contact (1-based) confirms the alarm
 *   GET    api/v1/acks?geraet=ID       confirmations since the last start or reset (polled by the app, no human check)
 *   GET    api/v1/w3w?geraet=ID&lat=&lon=&lang=  what3words address (only if a key is stored)
 *   GET    api/v1/live[?geraet=ID]     all pilots active in the last LIVE_HOURS, for the shared map
 *   POST   api/v1/aufzeichnung?geraet=ID&flug=NAME&teil=N[&ende=1]  one part of a recording (gzip)
 *   GET    api/v1/challenge            proof-of-work task for the human check
 *   POST   api/v1/verify               solved task → cookie, valid for HUMAN_HOURS
 *
 * Human check: reading a log (the map) requires the cookie from a solved check. The check is a
 * proof-of-work task in the style of ALTCHA: the browser has to find a number by trying, which
 * takes a person a moment but makes mass queries by bots expensive. It runs on this server; no
 * third-party service and no tracking cookie is involved. Uploads from the app need no check.
 *
 * Shared map: every upload also updates a small summary per device (live/<ID>.json: display name,
 * last position and state, recent events, thinned-out track). api/v1/live returns these summaries
 * without the device IDs, which stay secret: each pilot appears under an alias derived from the ID.
 *
 * Recordings: after a flight the app uploads its IGC file, compressed with gzip, in parts of at
 * most MAX_UPLOAD_BYTES. They are kept for RECORDING_DAYS for research and are not public.
 *
 * Access: the device ID is the key. The test app creates a random ID of at least 16 characters,
 * and whoever knows it can send and read the data of this one device. The admin token (hash in
 * config.php) is only needed for the device list and for short device names (tools-replay).
 *
 * FOR TESTS ONLY. Not part of the core and not an alerting service.
 *
 * This file deliberately lives outside the public web folder. It is called by
 * website/tracking/api.php. The data lives in tracking-data/ next to this folder, also not public.
 */

declare(strict_types=1);

const DEVICE_NAME = '/^[A-Za-z0-9._-]{1,64}$/';
const DEVICE_ID = '/^[A-Za-z0-9_-]{16,64}$/';
const MAX_UPLOAD_BYTES = 4 * 1024 * 1024;
const MAX_FILE_BYTES = 20 * 1024 * 1024;
const MAX_DEVICES = 500;
const HUMAN_HOURS = 12;
const CHALLENGE_MAX_NUMBER = 60000;
const CHALLENGE_SECONDS = 600;
const HUMAN_COOKIE = 'acci_human';
const RETENTION_DAYS = 30;
const RECORDING_DAYS = 730;
const LIVE_HOURS = 12;
const MIN_FREE_BYTES = 2 * 1024 * 1024 * 1024;
const FLIGHT_NAME = '/^[A-Za-z0-9._-]{1,80}$/';
const TRACK_POINTS = 400;
const LIVE_EVENTS = 8;
/** Ground speed for the map: measured over at least 60 s within the last 180 s, so GNSS jitter does not count as walking. */
const SPEED_MIN_MS = 60000;
const SPEED_WINDOW_MS = 180000;

function tracker_main(): void
{
    header('Cache-Control: no-store');
    header('X-Content-Type-Options: nosniff');
    try {
        $config = require __DIR__ . '/config.php';
        $dir = dirname(__DIR__) . '/tracking-data';
        if (!is_dir($dir) && !mkdir($dir, 0700, true) && !is_dir($dir)) {
            reply(500, 'text/plain', 'Cannot create the data folder');
        }
        route($dir, authorized($config['token_sha256']), secret($dir));
    } catch (Throwable $e) {
        reply(500, 'text/plain', 'Error: ' . $e->getMessage());
    }
}

function route(string $dir, bool $admin, string $secret): void
{
    $method = $_SERVER['REQUEST_METHOD'] ?? 'GET';
    $route = trim((string)($_GET['r'] ?? ''), '/');
    $device = (string)($_GET['geraet'] ?? '');
    $validDevice = preg_match($admin ? DEVICE_NAME : DEVICE_ID, $device) === 1;

    if ($method === 'POST' && $route === 'v1/upload') {
        if (!$validDevice) reply(400, 'text/plain', 'Parameter geraet (device ID) missing or invalid');
        $body = file_get_contents('php://input', false, null, 0, MAX_UPLOAD_BYTES + 1);
        if ($body === false) reply(400, 'text/plain', 'No content');
        if (strlen($body) > MAX_UPLOAD_BYTES) reply(413, 'text/plain', 'Too large');
        $lines = array_values(array_filter(array_map('trim', preg_split('/\r?\n/', $body)), 'strlen'));
        $bad = 0;
        foreach ($lines as $l) {
            if (!(str_starts_with($l, '{') && str_ends_with($l, '}'))) $bad++;
        }
        if ($bad > 0) reply(400, 'text/plain', "$bad lines are not a JSON object");
        $file = "$dir/$device.ndjson";
        if (!is_file($file) && count(glob("$dir/*.ndjson") ?: []) >= MAX_DEVICES) {
            cleanup($dir);
            if (count(glob("$dir/*.ndjson") ?: []) >= MAX_DEVICES) reply(507, 'text/plain', 'Too many devices');
        }
        if (is_file($file) && filesize($file) + strlen($body) > MAX_FILE_BYTES) reply(507, 'text/plain', 'Log full');
        if ($lines) {
            $ok = file_put_contents($file, implode("\n", $lines) . "\n", FILE_APPEND | LOCK_EX);
            if ($ok === false) reply(500, 'text/plain', 'Saving failed');
            live_update($dir, $device, $lines);
        }
        reply(200, 'application/json', json_encode(['angenommen' => count($lines)]));
    }
    if ($method === 'GET' && $route === 'v1/geraete') {
        if (!$admin) reply(401, 'text/plain', 'Admin token missing or wrong');
        cleanup($dir);
        $files = glob("$dir/*.ndjson") ?: [];
        usort($files, fn($a, $b) => filemtime($b) <=> filemtime($a));
        $list = array_map(fn($f) => [
            'geraet' => basename($f, '.ndjson'),
            'geaendert' => filemtime($f) * 1000,
            'bytes' => filesize($f),
        ], $files);
        reply(200, 'application/json', json_encode($list));
    }
    if ($method === 'POST' && $route === 'v1/aufzeichnung') {
        $flight = (string)($_GET['flug'] ?? '');
        $part = filter_var($_GET['teil'] ?? '', FILTER_VALIDATE_INT);
        if (!$validDevice || preg_match(FLIGHT_NAME, $flight) !== 1 || $part === false || $part < 0) {
            reply(400, 'text/plain', 'Parameters geraet, flug or teil invalid');
        }
        $body = file_get_contents('php://input', false, null, 0, MAX_UPLOAD_BYTES + 1);
        if ($body === false) reply(400, 'text/plain', 'No content');
        if (strlen($body) > MAX_UPLOAD_BYTES) reply(413, 'text/plain', 'Too large');
        reply(200, 'application/json', json_encode(save_recording_part($dir, $device, $flight, $part, $body, ($_GET['ende'] ?? '') === '1')));
    }
    if ($method === 'GET' && $route === 'v1/challenge') {
        if ($admin || is_human($secret)) reply(200, 'application/json', '{"required":true,"valid":true}');
        $salt = bin2hex(random_bytes(12)) . '?expires=' . (time() + CHALLENGE_SECONDS);
        $challenge = hash('sha256', $salt . random_int(0, CHALLENGE_MAX_NUMBER));
        reply(200, 'application/json', json_encode([
            'required' => true, 'valid' => false, 'algorithm' => 'SHA-256', 'salt' => $salt,
            'challenge' => $challenge, 'maxnumber' => CHALLENGE_MAX_NUMBER,
            'signature' => hash_hmac('sha256', $challenge, $secret),
        ]));
    }
    if ($method === 'POST' && $route === 'v1/verify') {
        $in = json_decode((string)file_get_contents('php://input', false, null, 0, 4096), true);
        if (!is_array($in) || !verify_solution($dir, $secret, $in)) reply(403, 'text/plain', 'Check failed, please try again');
        $expires = time() + HUMAN_HOURS * 3600;
        setcookie(HUMAN_COOKIE, $expires . '.' . hash_hmac('sha256', "human:$expires", $secret), [
            'expires' => $expires, 'path' => '/tracking/', 'secure' => true, 'httponly' => true, 'samesite' => 'Strict',
        ]);
        reply(200, 'application/json', '{"ok":true}');
    }
    if ($method === 'GET' && $route === 'v1/w3w') {
        // Optional: the what3words API key lives in tracking-data/w3w.key (never in the repository).
        $keyFile = "$dir/w3w.key";
        if (!$validDevice || !is_file($keyFile)) reply(404, 'text/plain', 'what3words not available');
        $lat = filter_var($_GET['lat'] ?? '', FILTER_VALIDATE_FLOAT);
        $lon = filter_var($_GET['lon'] ?? '', FILTER_VALIDATE_FLOAT);
        $lang = in_array($_GET['lang'] ?? '', ['de', 'fr', 'en'], true) ? $_GET['lang'] : 'en';
        if ($lat === false || $lon === false || abs($lat) > 90 || abs($lon) > 180) reply(400, 'text/plain', 'Invalid position');
        $url = 'https://api.what3words.com/v3/convert-to-3wa?' . http_build_query([
            'coordinates' => sprintf('%.6F,%.6F', $lat, $lon), 'language' => $lang, 'key' => trim((string)file_get_contents($keyFile)),
        ]);
        $ctx = stream_context_create(['http' => ['timeout' => 4, 'ignore_errors' => true]]);
        $res = json_decode((string)@file_get_contents($url, false, $ctx), true);
        if (!is_array($res) || empty($res['words'])) reply(502, 'text/plain', 'what3words lookup failed');
        reply(200, 'text/plain', (string)$res['words']);
    }
    if ($method === 'GET' && $route === 'v1/acks') {
        if (!$validDevice) reply(400, 'text/plain', 'Parameter geraet (device ID) missing or invalid');
        $file = "$dir/$device.ndjson";
        $acks = [];
        $restart = 0;
        if (is_file($file)) {
            foreach (file($file, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES) ?: [] as $line) {
                if (str_contains($line, '"typ":"quittung"')) $acks[] = $line;
                elseif (str_contains($line, '"typ":"neustart"')) $restart = max($restart, line_time($line));
            }
        }
        // A confirmation of an earlier alarm must not confirm a new one.
        $out = array_filter($acks, fn($l) => line_time($l) > $restart);
        reply(200, 'application/x-ndjson', implode("\n", $out));
    }
    if ((($method === 'GET' || $method === 'DELETE') && $route === 'v1/log' || $route === 'v1/ack' || $route === 'v1/live') && !$admin && !is_human($secret)) {
        reply(403, 'text/plain', 'Human check required');
    }
    if ($method === 'POST' && $route === 'v1/ack') {
        $contact = (int)($_GET['kontakt'] ?? 0);
        if (!$validDevice || $contact < 1 || $contact > 9) reply(400, 'text/plain', 'Parameters geraet or kontakt invalid');
        $file = "$dir/$device.ndjson";
        if (!is_file($file)) reply(404, 'text/plain', 'Unknown device');
        $line = json_encode(['geraet' => $device, 'typ' => 'quittung', 't' => (int)round(microtime(true) * 1000),
            'kontakt' => $contact - 1, 'text' => "Contact $contact confirmed on the map: tries to reach the pilot and sends help if that fails"]);
        file_put_contents($file, $line . "\n", FILE_APPEND | LOCK_EX);
        live_update($dir, $device, [$line]);
        reply(200, 'application/json', '{"ok":true}');
    }
    if ($method === 'GET' && $route === 'v1/log') {
        if (!$validDevice) reply(400, 'text/plain', 'Parameter geraet (device ID) missing or invalid');
        $from = max(0, (int)($_GET['ab'] ?? 0));
        $file = "$dir/$device.ndjson";
        $out = '';
        if (is_file($file)) {
            $fh = fopen($file, 'rb');
            flock($fh, LOCK_SH);
            $lines = [];
            $n = 0;
            while (($line = fgets($fh)) !== false) {
                if ($n++ >= $from) $lines[] = rtrim($line, "\r\n");
            }
            flock($fh, LOCK_UN);
            fclose($fh);
            $out = implode("\n", $lines);
        }
        reply(200, 'application/x-ndjson', $out);
    }
    if ($method === 'DELETE' && $route === 'v1/log') {
        if (!$validDevice) reply(400, 'text/plain', 'Parameter geraet (device ID) missing or invalid');
        $file = "$dir/$device.ndjson";
        if (is_file($file)) rename($file, "$dir/$device." . round(microtime(true) * 1000) . '.archiv');
        @unlink("$dir/live/$device.json");
        reply(200, 'application/json', '{"archiviert":true}');
    }
    if ($method === 'GET' && $route === 'v1/live') {
        if (random_int(1, 200) === 1) cleanup($dir);
        $pilots = [];
        $limit = time() - LIVE_HOURS * 3600;
        foreach (glob("$dir/live/*.json") ?: [] as $f) {
            if (filemtime($f) < $limit) continue;
            $s = json_decode((string)file_get_contents($f), true);
            if (!is_array($s)) continue;
            $s['id'] = alias(basename($f, '.json'), $secret);
            unset($s['probe'], $s['tspur']);
            $pilots[] = $s;
        }
        usort($pilots, fn($a, $b) => ($b['t'] ?? 0) <=> ($a['t'] ?? 0));
        $own = $validDevice ? alias($device, $secret) : null;
        reply(200, 'application/json', json_encode(['eigen' => $own, 'piloten' => $pilots]));
    }
    reply(404, 'text/plain', 'Not found');
}

/** Public name of a device on the shared map: derived from the ID, which itself stays secret. */
function alias(string $device, string $secret): string
{
    return substr(hash_hmac('sha256', "alias:$device", $secret), 0, 12);
}

/**
 * Updates the summary of a device for the shared map with newly arrived lines. A restart line
 * starts a new flight: track and events begin anew, the display name comes from that line.
 */
function live_update(string $dir, string $device, array $lines): void
{
    $liveDir = "$dir/live";
    if (!is_dir($liveDir)) @mkdir($liveDir, 0700, true);
    $file = "$liveDir/$device.json";
    $fh = fopen($file, 'c+');
    if ($fh === false) return;
    flock($fh, LOCK_EX);
    $s = json_decode((string)stream_get_contents($fh), true);
    if (!is_array($s)) $s = ['name' => '', 'start' => 0, 't' => 0, 'ende' => false, 'ereignisse' => [], 'spur' => []];
    foreach ($lines as $line) {
        $r = json_decode($line, true);
        if (!is_array($r) || !isset($r['typ'])) continue;
        $t = (int)($r['t'] ?? 0);
        switch ($r['typ']) {
            case 'neustart':
                $s = ['name' => (string)($r['name'] ?? $s['name']), 'start' => $t, 't' => $t, 'ende' => false, 'ereignisse' => [], 'spur' => []];
                break;
            case 'status':
                foreach (['phase', 'eskalation'] as $k) if (isset($r[$k])) $s[$k] = (string)$r[$k];
                foreach (['frist', 'rueckfrage'] as $k) $s[$k] = isset($r[$k]) ? (int)$r[$k] : null;
                live_position($s, $r, $t);
                break;
            case 'ereignis':
                if (($r['art'] ?? '') === 'SensorsChanged') break;
                $e = ['t' => $t];
                foreach (['art', 'kontakt', 'verdacht', 'phase', 'detail', 'widerruf', 'text'] as $k) if (isset($r[$k])) $e[$k] = $r[$k];
                $s['ereignisse'][] = $e;
                live_position($s, $r, $t);
                break;
            case 'quittung':
                $s['ereignisse'][] = ['t' => $t, 'typ' => 'quittung', 'kontakt' => (int)($r['kontakt'] ?? 0)];
                break;
            case 'ende':
                $s['ende'] = true;
                break;
        }
        $s['t'] = max((int)$s['t'], $t);
    }
    $s['ereignisse'] = array_slice($s['ereignisse'], -LIVE_EVENTS);
    ftruncate($fh, 0);
    rewind($fh);
    fwrite($fh, json_encode($s));
    flock($fh, LOCK_UN);
    fclose($fh);
}

/** Last position; the track gets a point at most every 20 s and is thinned out when it gets long. */
function live_position(array &$s, array $r, int $t): void
{
    if (!isset($r['lat'], $r['lon'])) return;
    $s['lat'] = (float)$r['lat'];
    $s['lon'] = (float)$r['lon'];
    $s['hoehe'] = isset($r['hoehe']) ? (float)$r['hoehe'] : null;
    $s['genauigkeit'] = isset($r['genauigkeit']) ? (float)$r['genauigkeit'] : null;
    $s['tpos'] = $t;
    // Recent positions for the ground speed (walking or waiting on the map).
    $probe = array_values(array_filter($s['probe'] ?? [], fn($p) => $p[2] >= $t - SPEED_WINDOW_MS && $p[2] < $t));
    $probe[] = [$s['lat'], $s['lon'], $t];
    $s['probe'] = $probe;
    $ref = null;
    foreach ($probe as $p) if ($p[2] <= $t - SPEED_MIN_MS) $ref = $p;
    $s['tempo'] = $ref === null ? null : round(distance_m($ref[0], $ref[1], $s['lat'], $s['lon']) / (($t - $ref[2]) / 1000) * 3.6, 1);
    $last = end($s['spur']);
    if ($last === false || $t - (int)($s['tspur'] ?? 0) >= 20000) {
        $s['spur'][] = [round($s['lat'], 5), round($s['lon'], 5)];
        $s['tspur'] = $t;
        if (count($s['spur']) > TRACK_POINTS) {
            $s['spur'] = array_values(array_filter($s['spur'], fn($k) => $k % 2 === 0, ARRAY_FILTER_USE_KEY));
        }
    }
}

/** Distance in metres between two positions (haversine). */
function distance_m(float $lat1, float $lon1, float $lat2, float $lon2): float
{
    $r = 6371000.0;
    $dLat = deg2rad($lat2 - $lat1);
    $dLon = deg2rad($lon2 - $lon1);
    $a = sin($dLat / 2) ** 2 + cos(deg2rad($lat1)) * cos(deg2rad($lat2)) * sin($dLon / 2) ** 2;
    return 2 * $r * asin(min(1.0, sqrt($a)));
}

/**
 * Stores one part of a recording. Parts arrive in order; a part sent twice is acknowledged without
 * storing it again, so the app can simply resend after a broken connection.
 */
function save_recording_part(string $dir, string $device, string $flight, int $part, string $body, bool $last): array
{
    $recDir = "$dir/aufzeichnungen/$device";
    if (!is_dir($recDir) && !mkdir($recDir, 0700, true) && !is_dir($recDir)) reply(500, 'text/plain', 'Cannot create the folder');
    $done = "$recDir/$flight.igc.gz";
    if (is_file($done)) return ['naechster' => $part + 1, 'fertig' => true];
    $partial = "$done.part";
    $state = "$recDir/$flight.next";
    $fh = fopen($state, 'c+');
    flock($fh, LOCK_EX);
    $next = (int)trim((string)stream_get_contents($fh));
    if ($part > $next) {
        flock($fh, LOCK_UN);
        fclose($fh);
        http_response_code(409);
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode(['naechster' => $next, 'fertig' => false]);
        exit;
    }
    if ($part === $next) {
        $free = @disk_free_space($recDir);
        if ($free !== false && $free < MIN_FREE_BYTES + strlen($body)) {
            flock($fh, LOCK_UN);
            fclose($fh);
            reply(507, 'text/plain', 'Storage full');
        }
        if (file_put_contents($partial, $body, FILE_APPEND) === false) reply(500, 'text/plain', 'Saving failed');
        $next++;
        ftruncate($fh, 0);
        rewind($fh);
        fwrite($fh, (string)$next);
        if ($last) {
            rename($partial, $done);
            flock($fh, LOCK_UN);
            fclose($fh);
            @unlink($state);
            return ['naechster' => $next, 'fertig' => true];
        }
    }
    flock($fh, LOCK_UN);
    fclose($fh);
    return ['naechster' => $next, 'fertig' => false];
}

function line_time(string $line): int
{
    return preg_match('/"t":(\d+)/', $line, $m) ? (int)$m[1] : 0;
}

/** Server secret for signatures, created on first use next to the data (never in the repository). */
function secret(string $dir): string
{
    $file = "$dir/.secret";
    if (!is_file($file)) {
        file_put_contents($file, bin2hex(random_bytes(32)), LOCK_EX);
        @chmod($file, 0600);
    }
    return trim((string)file_get_contents($file));
}

function is_human(string $secret): bool
{
    $parts = explode('.', (string)($_COOKIE[HUMAN_COOKIE] ?? ''), 2);
    if (count($parts) !== 2 || !ctype_digit($parts[0]) || (int)$parts[0] < time()) return false;
    return hash_equals(hash_hmac('sha256', "human:{$parts[0]}", $secret), $parts[1]);
}

/** Checks a solved task: own signature, not expired, correct number, not used before. */
function verify_solution(string $dir, string $secret, array $in): bool
{
    $salt = (string)($in['salt'] ?? '');
    $challenge = (string)($in['challenge'] ?? '');
    $number = $in['number'] ?? null;
    if (!is_int($number) || $number < 0 || $number > CHALLENGE_MAX_NUMBER) return false;
    if (!hash_equals(hash_hmac('sha256', $challenge, $secret), (string)($in['signature'] ?? ''))) return false;
    if (!preg_match('/\?expires=(\d+)$/', $salt, $m) || (int)$m[1] < time()) return false;
    if (!hash_equals($challenge, hash('sha256', $salt . $number))) return false;
    // Each task only once: remember used tasks until they expire.
    $file = "$dir/.used-challenges";
    $fh = fopen($file, 'c+');
    flock($fh, LOCK_EX);
    $keep = [];
    $seen = false;
    while (($line = fgets($fh)) !== false) {
        [$exp, $c] = array_pad(explode(' ', trim($line), 2), 2, '');
        if ((int)$exp >= time()) $keep[] = "$exp $c";
        if ($c === $challenge) $seen = true;
    }
    if (!$seen) $keep[] = $m[1] . ' ' . $challenge;
    ftruncate($fh, 0);
    rewind($fh);
    fwrite($fh, implode("\n", $keep) . "\n");
    flock($fh, LOCK_UN);
    fclose($fh);
    return !$seen;
}

/**
 * Deletes logs, archives and map summaries that have not been changed for longer than
 * RETENTION_DAYS, and recordings older than RECORDING_DAYS.
 */
function cleanup(string $dir): void
{
    $limit = time() - RETENTION_DAYS * 86400;
    foreach (array_merge(glob("$dir/*.ndjson") ?: [], glob("$dir/*.archiv") ?: [], glob("$dir/live/*.json") ?: []) as $f) {
        if (filemtime($f) < $limit) @unlink($f);
    }
    $recLimit = time() - RECORDING_DAYS * 86400;
    foreach (glob("$dir/aufzeichnungen/*/*") ?: [] as $f) {
        if (filemtime($f) < $recLimit) @unlink($f);
    }
}

function authorized(string $expectedSha256): bool
{
    $header = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
    if ($header === '' && function_exists('getallheaders')) {
        foreach (getallheaders() as $k => $v) {
            if (strcasecmp($k, 'Authorization') === 0) $header = $v;
        }
    }
    if (!str_starts_with($header, 'Bearer ')) return false;
    $given = trim(substr($header, 7));
    return $given !== '' && hash_equals($expectedSha256, hash('sha256', $given));
}

function reply(int $status, string $type, string $body): void
{
    http_response_code($status);
    header("Content-Type: $type; charset=utf-8");
    echo $body;
    exit;
}
