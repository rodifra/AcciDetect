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
        route($dir, authorized($config['token_sha256']));
    } catch (Throwable $e) {
        reply(500, 'text/plain', 'Error: ' . $e->getMessage());
    }
}

function route(string $dir, bool $admin): void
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
