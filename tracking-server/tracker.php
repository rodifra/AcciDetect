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
 *   GET    api/v1/challenge            proof-of-work task for the human check
 *   POST   api/v1/verify               solved task → cookie, valid for HUMAN_HOURS
 *
 * Human check: reading a log (the map) requires the cookie from a solved check. The check is a
 * proof-of-work task in the style of ALTCHA: the browser has to find a number by trying, which
 * takes a person a moment but makes mass queries by bots expensive. It runs on this server; no
 * third-party service and no tracking cookie is involved. Uploads from the app need no check.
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
    if ((($method === 'GET' || $method === 'DELETE') && $route === 'v1/log' || $route === 'v1/ack') && !$admin && !is_human($secret)) {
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
        reply(200, 'application/json', '{"archiviert":true}');
    }
    reply(404, 'text/plain', 'Not found');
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

/** Deletes logs and archives that have not been changed for longer than RETENTION_DAYS. */
function cleanup(string $dir): void
{
    $limit = time() - RETENTION_DAYS * 86400;
    foreach (array_merge(glob("$dir/*.ndjson") ?: [], glob("$dir/*.archiv") ?: []) as $f) {
        if (filemtime($f) < $limit) @unlink($f);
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
