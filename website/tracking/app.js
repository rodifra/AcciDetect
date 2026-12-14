/* AcciDetect test tracking – web app. Reads the tracker's JSON lines and displays them.
 * The JSON keys and enum values are German identifiers of the tracking format.
 * Access works with the device ID alone: tracking/?geraet=<ID> opens the map of that device. */
'use strict';

const STAGES = [
  ['INAKTIV', '0 Observe'], ['WARTEN', '2 Waiting'], ['RUECKFRAGE', '3 Check-back'], ['SIRENE', '4 Siren'],
  ['ALARM', '5 Alarm'], ['ALLE_KONTAKTE', '5 all contacts'], ['BESTAETIGT', '6 Confirmed'], ['ERLEDIGT', 'All-clear'],
];
const SENSORS = { GNSS: 'GNSS', BESCHLEUNIGUNG: 'Accelerometer', GYROSKOP: 'Gyroscope', BAROMETER: 'Barometer', VERKEHR: 'Traffic', KARTEN: 'Maps' };
const STAND = { AKTIV: 'active', EINGESCHRAENKT: 'limited', FEHLT_SENSOR: 'sensor missing', GEPLANT: 'planned' };
const EFFECT = { BEGRUENDET: '●', VERSTAERKT: '▲', ABGESCHWAECHT: '▼', HINWEIS: 'i' };
const EFFECT_TITLE = { BEGRUENDET: 'grounds the suspicion', VERSTAERKT: 'amplifies', ABGESCHWAECHT: 'attenuates', HINWEIS: 'note' };
const EVENT_COLOR = {
  FlightEnded: '#c27a12', AskPilot: '#c27a12', Siren: '#d9661f', Alarm: '#b8322a', AllContactsTried: '#b8322a',
  AllClear: '#2f7d4f', AlarmDelivered: '#2f7d4f', ContactAcknowledged: '#2f7d4f', PhaseChanged: '#3b6ea8',
};

const $ = (id) => document.getElementById(id);
const DEVICE_ID = /^[A-Za-z0-9_-]{16,64}$/;
let device = null;
let records = new Map();   // seq -> record
let lineCount = 0;
let map, trackLine, posMarker, accuracyCircle, eventLayer, alertRing;
const baseTitle = document.title;

// --- Data -------------------------------------------------------------------------------------

async function api(path) {
  const res = await fetch(path);
  if (res.status === 403) { humanOk = null; ensureHuman(); throw new Error('Human check required'); }
  if (!res.ok) throw new Error(res.status + ' ' + await res.text());
  return res.text();
}

// --- Human check (hosted version): proof of work, solved in the browser ------------------------

let humanOk = null;
function ensureHuman() {
  if (!humanOk) humanOk = checkHuman().catch((e) => { humanOk = null; throw e; });
  return humanOk;
}

async function checkHuman() {
  const res = await fetch('api/v1/challenge');
  if (!res.ok) return;                                   // older or local tracker: no check
  const c = await res.json();
  if (!c.required || c.valid) return;
  $('gate').hidden = false;
  await new Promise((resolve) => $('gateBtn').addEventListener('click', resolve, { once: true }));
  $('gateBtn').className = 'busy';
  $('gateText').textContent = 'Checking…';
  const number = await solve(c);
  const v = await fetch('api/v1/verify', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ salt: c.salt, challenge: c.challenge, signature: c.signature, number }),
  });
  if (!v.ok) {
    $('gateBtn').className = '';
    $('gateText').textContent = 'I am human';
    $('gateMsg').textContent = 'The check did not work. Please try again.';
    return checkHuman();
  }
  $('gateBtn').className = 'done';
  $('gateText').textContent = 'Confirmed';
  $('gate').hidden = true;
}

async function solve(c) {
  const enc = new TextEncoder();
  for (let n = 0; n <= c.maxnumber; n++) {
    const buf = await crypto.subtle.digest('SHA-256', enc.encode(c.salt + n));
    const hex = [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
    if (hex === c.challenge) return n;
  }
  return -1;
}

// Devices opened in this browser, newest first. The server does not list devices.
function knownDevices() {
  try { return JSON.parse(localStorage.getItem('accidetect-devices') || '[]').filter((d) => DEVICE_ID.test(d)); } catch (e) { return []; }
}

function showDevices() {
  const sel = $('device');
  sel.innerHTML = knownDevices().map((d) => `<option value="${esc(d)}">${esc(d)}</option>`).join('');
  if (device) sel.value = device;
}

function selectDevice(name) {
  if (!DEVICE_ID.test(name)) { askDevice('This is not a valid device ID.'); return; }
  device = name;
  localStorage.setItem('accidetect-devices', JSON.stringify([name, ...knownDevices().filter((d) => d !== name)].slice(0, 10)));
  const k = new URLSearchParams(location.search).get('kontakt');
  history.replaceState(null, '', '?geraet=' + encodeURIComponent(name) + (k ? '&kontakt=' + encodeURIComponent(k) : ''));
  showDevices();
  $('timeline').innerHTML = '<li class="empty">No data received yet. Start monitoring or a simulation in the app.</li>';
  records = new Map();
  lineCount = 0;
  eventLayer.clearLayers();
  trackLine.setLatLngs([]);
  refresh(true);
}

let busy = null;
function refresh(fit = false) {
  // Requests one after another so that no lines are counted twice.
  busy = (busy || Promise.resolve()).then(() => doRefresh(fit)).catch((e) => console.error('Refresh', e));
  return busy;
}

async function doRefresh(fit) {
  if (!device) return;
  await ensureHuman();
  const name = device;
  const text = await api(`api/v1/log?geraet=${encodeURIComponent(device)}&ab=${lineCount}`);
  if (name !== device) return;
  const lines = text.split('\n').filter((l) => l.trim());
  lineCount += lines.length;
  let added = 0;
  for (const line of lines) {
    try {
      const r = JSON.parse(line);
      const key = r.seq != null ? r.seq : 'x' + lineCount + Math.random();
      if (!records.has(key)) { records.set(key, r); added++; }
    } catch (e) { console.warn('Invalid line', line); }
  }
  if (added || fit) render(fit);
}

// --- Display ---------------------------------------------------------------------------------

function sorted() { return [...records.values()].sort((a, b) => a.t - b.t || a.seq - b.seq); }
const fmtTime = (t) => new Date(t).toLocaleTimeString();
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function render(fit) {
  const all = sorted();
  const withPos = all.filter((r) => r.lat != null);
  const statuses = all.filter((r) => r.typ === 'status');
  const events = all.filter((r) => r.typ === 'ereignis');
  const last = statuses[statuses.length - 1];

  // Track and position
  trackLine.setLatLngs(statuses.filter((r) => r.lat != null).map((r) => [r.lat, r.lon]));
  const lastPos = withPos[withPos.length - 1];
  if (lastPos) {
    posMarker.setLatLng([lastPos.lat, lastPos.lon]).addTo(map);
    accuracyCircle.setLatLng([lastPos.lat, lastPos.lon]).setRadius(lastPos.genauigkeit || 0).addTo(map);
    if ($('follow').checked && !fit) map.panTo([lastPos.lat, lastPos.lon]);
  }
  if (fit && trackLine.getLatLngs().length) map.fitBounds(trackLine.getBounds(), { padding: [30, 30], maxZoom: 16 });

  // Event markers: at the last known position before the event
  eventLayer.clearLayers();
  let lp = null;
  for (const r of all) {
    if (r.lat != null) lp = r;
    if (r.typ === 'ereignis' && EVENT_COLOR[r.art] && lp) {
      const where = r.lat != null ? r : lp;
      L.circleMarker([where.lat, where.lon], { radius: 7, color: '#fff', weight: 2, fillColor: EVENT_COLOR[r.art] || '#555', fillOpacity: 1 })
        .bindPopup(`<b>${fmtTime(r.t)}</b><br>${esc(r.text)}`).addTo(eventLayer);
    }
  }

  // State
  updateBanner(all, last, lastPos);
  const state = last ? last.eskalation : 'INAKTIV';
  const idx = STAGES.findIndex(([k]) => k === state);
  $('stages').innerHTML = STAGES.map(([k, label], i) =>
    `<div class="${i === idx ? 'now s-' + k : i < idx && state !== 'ERLEDIGT' ? 'done' : ''}">${label}</div>`).join('');
  $('phase').textContent = last ? last.phase : '–';
  $('lastSeen').textContent = last ? `${fmtTime(last.t)} (${ago(last.t)} ago)` : '–';
  $('vario').textContent = last ? last.vario : '–';
  $('pos').textContent = lastPos ? `${lastPos.lat.toFixed(5)}, ${lastPos.lon.toFixed(5)} ±${Math.round(lastPos.genauigkeit)} m` +
    (lastPos.hoehe != null ? `, ${Math.round(lastPos.hoehe)} m` : '') : '–';
  const deadline = last && (last.frist || last.rueckfrage);
  $('deadline').textContent = deadline ? `${last.frist ? 'Alarm' : 'Check-back'} at ${fmtTime(deadline)}` : '–';

  // Sensors
  const sensorEvent = [...events].reverse().find((r) => r.art === 'SensorsChanged');
  const active = new Set((last && last.sensoren) || (sensorEvent && sensorEvent.sensoren) || []);
  $('sensors').innerHTML = Object.entries(SENSORS)
    .map(([k, label]) => `<span class="chip ${active.has(k) ? 'on' : 'off'}">${label}</span>`).join('');
  $('capSummary').textContent = sensorEvent ? sensorEvent.faehigkeiten : '';
  const mods = sensorEvent ? sensorEvent.module : [];
  $('modCount').textContent = mods.length ? `${mods.filter((m) => m.stand === 'AKTIV' || m.stand === 'EINGESCHRAENKT').length} active, ` +
    `${mods.filter((m) => m.stand === 'FEHLT_SENSOR').length} without sensor, ${mods.filter((m) => m.stand === 'GEPLANT').length} planned` : '';
  $('modules').innerHTML = mods.map((m) =>
    `<tr><td><span class="rid">${esc(m.id)}</span>${esc(m.name)}</td><td class="st st-${m.stand}">${STAND[m.stand] || m.stand}</td></tr>`).join('');

  // History (newest first). Changes of the escalation level from status messages are shown too.
  const showStatus = $('showStatus').checked;
  const items = [];
  let prevState = null;
  for (const r of all) {
    if (r.typ === 'status') {
      if (showStatus) items.push(r);
      else if (prevState !== null && r.eskalation !== prevState) items.push({ ...r, typ: 'stufe' });
      prevState = r.eskalation;
    } else items.push(r);
  }
  $('count').textContent = `${events.length} events, ${statuses.length} status messages`;
  $('timeline').innerHTML = items.reverse().map(item).join('') || '<li class="empty">No entries.</li>';
}

// Confirmation by an alerted contact: the alarm SMS links to ?geraet=<ID>&kontakt=<N>.
function setupAck() {
  const n = parseInt(new URLSearchParams(location.search).get('kontakt'), 10);
  if (!(n >= 1 && n <= 9)) return;
  $('ackNo').textContent = n;
  $('ackPanel').hidden = false;
  $('ackBtn').addEventListener('click', async () => {
    $('ackBtn').disabled = true;
    try {
      await ensureHuman();
      const res = await fetch(`api/v1/ack?geraet=${encodeURIComponent(device)}&kontakt=${n}`, { method: 'POST' });
      if (!res.ok) throw new Error(res.status + ' ' + await res.text());
      $('ackBtn').textContent = 'Confirmed – thank you';
      $('ackMsg').textContent = 'The pilot\'s phone stops alerting further contacts as soon as it has network.';
      refresh();
    } catch (e) {
      $('ackBtn').disabled = false;
      $('ackMsg').textContent = 'Sending failed (' + e.message + '). Please try again.';
    }
  });
}

// Banner above the map: what is going on, visible at a glance.
function updateBanner(all, last, lastPos) {
  const events = all.filter((r) => r.typ === 'ereignis');
  const lastOf = (...arts) => { for (let i = events.length - 1; i >= 0; i--) if (arts.includes(events[i].art)) return events[i]; return null; };
  const at = (t) => (t ? fmtTime(t) : '?');
  const contact = (r) => (r && r.kontakt != null ? `contact ${r.kontakt + 1}` : 'the broadcast channels');
  let cls = 'none';
  let text = all.length ? 'No event – monitoring, no suspicion.' : 'No data received yet.';
  const state = last ? last.eskalation : null;
  const q = all.filter((r) => r.typ === 'quittung').pop();
  if (q && (state === 'ALARM' || state === 'ALLE_KONTAKTE')) {
    cls = 'bad'; text = `ALARM – contact ${q.kontakt + 1} confirmed on the map at ${at(q.t)}; waiting for the pilot's phone`;
  } else if (state === 'BESTAETIGT') {
    const c = lastOf('ContactAcknowledged');
    cls = 'bad'; text = `ALARM – ${contact(c)} confirmed at ${at(c && c.t)} and is trying to reach the pilot`;
  } else if (state === 'ALLE_KONTAKTE') {
    cls = 'bad'; text = `ALARM – all contacts alerted, nobody has confirmed (since ${at((lastOf('AllContactsTried') || {}).t)})`;
  } else if (state === 'ALARM') {
    const a = lastOf('Alarm');
    cls = 'bad'; text = `ALARM since ${at(a && a.t)} – ${contact(a)} alerted, not yet confirmed`;
  } else if (state === 'SIRENE') {
    cls = 'warn2'; text = `Siren on the phone – alarm at ${at(last.frist)} unless the pilot answers`;
  } else if (state === 'RUECKFRAGE') {
    cls = 'warn2'; text = `Check-back "Are you OK?" – alarm at ${at(last.frist)} unless the pilot answers`;
  } else if (state === 'WARTEN') {
    const f = lastOf('FlightEnded');
    cls = 'warn'; text = `Suspicion after the end of flight at ${at(f && (f.flugende || f.t))} – check-back at ${at(last.rueckfrage)}`;
  } else {
    const p = lastOf('AllClear', 'AllContactsTried', 'ContactAcknowledged', 'Alarm', 'AskPilot', 'FlightEnded');
    if (p && p.art === 'AllClear') { cls = p.widerruf ? 'past' : 'ok'; text = `All-clear at ${at(p.t)}: ${esc(p.text)}`; }
    else if (p) { cls = 'past'; text = `Last event at ${at(p.t)}: ${esc(p.text)}`; }
  }
  const stale = last && Date.now() - last.t > 120000 ? `<small>last message ${ago(last.t)} ago</small>` : '';
  const n = events.filter((r) => EVENT_COLOR[r.art] && r.art !== 'PhaseChanged').length;
  $('alertBar').className = 'bar ' + cls;
  $('alertBar').innerHTML = text + stale + (n ? `<small>${n} events in the history</small>` : '');
  document.title = (cls === 'bad' ? '🔴 ALARM – ' : cls === 'warn' || cls === 'warn2' ? '🟠 ' : '') + baseTitle;
  if ((cls === 'bad' || cls === 'warn2') && lastPos) alertRing.setLatLng([lastPos.lat, lastPos.lon]).addTo(map);
  else alertRing.remove();
}

function item(r) {
  const attrs = r.lat != null ? ` data-lat="${r.lat}" data-lon="${r.lon}"` : '';
  if (r.typ === 'status') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>${esc(r.phase)} · ${esc(r.eskalation)} · ${(r.sensoren || []).length} sensors</li>`;
  }
  if (r.typ === 'stufe') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>Level according to status: ${esc(r.eskalation)}</li>`;
  }
  if (r.typ === 'quittung') {
    return `<li class="k-ContactAcknowledged"><span class="t">${fmtTime(r.t)}</span>${esc(r.text)}</li>`;
  }
  if (r.typ === 'notiz') {
    return `<li class="k-notiz"><span class="t">${fmtTime(r.t)}</span>App: ${esc(r.text)}</li>`;
  }
  const reasons = (r.gruende || []).map((g) =>
    `<li title="${EFFECT_TITLE[g.wirkung] || ''}"><span class="eff eff-${g.wirkung}">${EFFECT[g.wirkung] || '·'}</span><span class="rid">${esc(g.id)}</span>${esc(g.text)}</li>`).join('');
  return `<li class="k-${esc(r.art)}"${attrs}><span class="t">${fmtTime(r.t)}</span>${esc(r.text)}` +
    (reasons ? `<ul class="reasons">${reasons}</ul>` : '') + '</li>';
}

function ago(t) {
  const s = Math.max(0, Math.round((Date.now() - t) / 1000));
  return s < 90 ? `${s} s` : s < 5400 ? `${Math.round(s / 60)} min` : `${Math.round(s / 3600)} h`;
}

// --- Controls --------------------------------------------------------------------------------

function askDevice(message) {
  $('deviceMsg').textContent = message || '';
  $('deviceInput').value = '';
  if (!$('deviceDialog').open) $('deviceDialog').showModal();
}

function init() {
  map = L.map('map').setView([46.8, 8.2], 8);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  }).addTo(map);
  trackLine = L.polyline([], { color: '#3b6ea8', weight: 3 }).addTo(map);
  posMarker = L.circleMarker([0, 0], { radius: 8, color: '#1d232a', weight: 3, fillColor: '#fff', fillOpacity: 1 });
  accuracyCircle = L.circle([0, 0], { radius: 0, color: '#1d232a', weight: 1, fillOpacity: 0.08 });
  eventLayer = L.layerGroup().addTo(map);
  alertRing = L.circleMarker([0, 0], { radius: 16, color: '#b8322a', weight: 4, fill: false, className: 'pulse', interactive: false });

  $('device').addEventListener('change', (e) => selectDevice(e.target.value));
  $('showStatus').addEventListener('change', () => render(false));
  $('addDevice').addEventListener('click', () => askDevice(''));
  $('deviceDialog').addEventListener('close', () => {
    const id = $('deviceInput').value.trim();
    if ($('deviceDialog').returnValue === 'ok' && id) selectDevice(id);
  });
  $('timeline').addEventListener('click', (e) => {
    const li = e.target.closest('li[data-lat]');
    if (li) { $('follow').checked = false; map.setView([+li.dataset.lat, +li.dataset.lon], Math.max(map.getZoom(), 15)); }
  });

  ensureHuman().catch(() => {});
  setupAck();
  const fromUrl = new URLSearchParams(location.search).get('geraet');
  const start = fromUrl || knownDevices()[0];
  if (start) selectDevice(start); else { showDevices(); askDevice(''); }
  setInterval(() => refresh().catch(() => {}), 3000);
}

init();
