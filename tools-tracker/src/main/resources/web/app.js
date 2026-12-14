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
let map, trackLine, posMarker, accuracyCircle, eventLayer;

// --- Data -------------------------------------------------------------------------------------

async function api(path) {
  const res = await fetch(path);
  if (!res.ok) throw new Error(res.status + ' ' + await res.text());
  return res.text();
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
  history.replaceState(null, '', '?geraet=' + encodeURIComponent(name));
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

function item(r) {
  const attrs = r.lat != null ? ` data-lat="${r.lat}" data-lon="${r.lon}"` : '';
  if (r.typ === 'status') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>${esc(r.phase)} · ${esc(r.eskalation)} · ${(r.sensoren || []).length} sensors</li>`;
  }
  if (r.typ === 'stufe') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>Level according to status: ${esc(r.eskalation)}</li>`;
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

  const fromUrl = new URLSearchParams(location.search).get('geraet');
  const start = fromUrl || knownDevices()[0];
  if (start) selectDevice(start); else { showDevices(); askDevice(''); }
  setInterval(() => refresh().catch(() => {}), 3000);
}

init();
