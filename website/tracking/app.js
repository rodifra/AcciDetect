/* AcciDetect test tracking – web app. Reads the tracker's JSON lines and displays them.
 * The JSON keys and enum values are German identifiers of the tracking format.
 * Without parameters the page shows all pilots who tracked in the last 12 hours (api/v1/live).
 * tracking/?geraet=<ID> adds the details of that device; the alarm SMS links there, with
 * &kontakt=<N> for the confirmation by the alerted contact. */
'use strict';

// --- Languages: ?lang=de|fr|en (the app adds it to its links), otherwise the browser language ----

const LANG = (() => {
  const want = (new URLSearchParams(location.search).get('lang') || navigator.language || 'en').slice(0, 2).toLowerCase();
  return ['de', 'fr', 'en'].includes(want) ? want : 'en';
})();
const LOCALE = { de: 'de-CH', fr: 'fr-CH', en: 'en-GB' }[LANG];

const I18N = {
  en: {
    title: 'AcciDetect · Test tracking', brand: 'Test tracking', warn: 'for tests only – not an alerting service',
    device: 'Device', follow: 'Follow live', other: 'Other device…', state: 'State', phase: 'Phase', lastmsg: 'Last message',
    deadline: 'Deadline', position: 'Position', vario: 'Vario source', sensors_h: 'Sensors and modules', modules: 'Modules:',
    history: 'History', showstatus: 'Show status messages',
    gate_h: 'AcciDetect test tracking', gate_p: 'Please confirm that you are a person. The check runs in your browser and takes a few seconds; no data is passed to third parties.',
    gate_btn: 'I am human', gate_busy: 'Checking…', gate_done: 'Confirmed', gate_fail: 'The check did not work. Please try again.',
    dev_p: 'Device ID, as shown in the test app under "Test tracking". The app\'s button "Open tracking map" opens this page with the ID already filled in.',
    dev_invalid: 'This is not a valid device ID.', cancel: 'Cancel', open: 'Open',
    ack_p: '<b>You were alerted as contact {0}.</b> The pilot may have had an accident. Try to reach them now (call, message). If you cannot reach them, call the rescue service (Switzerland: Rega 1414, Europe: 112) and give the position shown on the map.',
    ack_btn: 'I will try to reach the pilot and send help if that fails', ack_done: 'Confirmed – thank you',
    ack_msg: 'The pilot\'s phone stops alerting further contacts as soon as it has network.', ack_fail: 'Sending failed ({0}). Please try again.',
    st_INAKTIV: '0 Observe', st_WARTEN: '2 Waiting', st_RUECKFRAGE: '3 Check-back', st_SIRENE: '4 Siren', st_ALARM: '5 Alarm',
    st_ALLE_KONTAKTE: '5 all contacts', st_BESTAETIGT: '6 Confirmed', st_ERLEDIGT: 'All-clear',
    se_GNSS: 'GNSS', se_BESCHLEUNIGUNG: 'Accelerometer', se_GYROSKOP: 'Gyroscope', se_BAROMETER: 'Barometer', se_VERKEHR: 'Traffic', se_KARTEN: 'Maps',
    sd_AKTIV: 'active', sd_EINGESCHRAENKT: 'limited', sd_FEHLT_SENSOR: 'sensor missing', sd_GEPLANT: 'planned',
    ef_BEGRUENDET: 'grounds the suspicion', ef_VERSTAERKT: 'amplifies', ef_ABGESCHWAECHT: 'attenuates', ef_HINWEIS: 'note',
    ago: '{0} ago', dl_alarm: 'Alarm at {0}', dl_ask: 'Check-back at {0}', mods: '{0} active, {1} without sensor, {2} planned',
    count: '{0} events, {1} status messages', no_entries: 'No entries.', no_data: 'No data received yet.',
    no_data_app: 'No data received yet. Start monitoring or a simulation in the app.', sensors_n: '{0} sensors',
    level: 'Level according to status: {0}', note: 'App: {0}', contact: 'contact {0}', broadcast: 'the broadcast channels',
    b_restart: 'Restarted at {0} – no current event.', restarted: 'New start: older entries are hidden',
    b_none: 'No event – monitoring, no suspicion.', b_quitt: 'ALARM – {0} confirmed on the map at {1}; waiting for the pilot\'s phone',
    b_confirmed: 'ALARM – {0} confirmed at {1} and is trying to reach the pilot', b_all: 'ALARM – all contacts alerted, nobody has confirmed (since {0})',
    b_alarm: 'ALARM since {0} – {1} alerted, not yet confirmed', b_siren: 'Siren on the phone – alarm at {0} unless the pilot answers',
    b_ask: 'Check-back "Are you OK?" – alarm at {0} unless the pilot answers', b_wait: 'Suspicion after the end of flight at {0} – check-back at {1}',
    b_clear: 'All-clear at {0}: {1}', b_last: 'Last event at {0}: {1}', b_stale: 'last message {0} ago', b_count: '{0} events in the history',
    ev_FlightEnded: 'End of flight detected, suspicion {0}', ev_AskPilot: 'Check-back "Are you OK?"', ev_Siren: 'Siren at full volume',
    ev_Alarm: 'Alarm to {0}', ev_AlarmDelivered: 'Alarm delivered', ev_ContactAcknowledged: '{0} has confirmed',
    ev_AllContactsTried: 'All contacts tried, no confirmation', ev_AllClear: 'All-clear', ev_PhaseChanged: 'Phase: {0}',
    ev_quittung: '{0} confirmed on the map: tries to reach the pilot and sends help if that fails',
    w3w_title: 'Open the position in what3words', osm_title: 'Open the position in OpenStreetMap',
  },
  de: {
    title: 'AcciDetect · Test-Tracking', brand: 'Test-Tracking', warn: 'nur für Tests – kein Alarmierungsdienst',
    device: 'Gerät', follow: 'Live folgen', other: 'Anderes Gerät…', state: 'Zustand', phase: 'Phase', lastmsg: 'Letzte Meldung',
    deadline: 'Frist', position: 'Position', vario: 'Vario-Quelle', sensors_h: 'Sensoren und Bausteine', modules: 'Bausteine:',
    history: 'Verlauf', showstatus: 'Statusmeldungen zeigen',
    gate_h: 'AcciDetect Test-Tracking', gate_p: 'Bitte bestätige, dass du ein Mensch bist. Die Prüfung läuft in deinem Browser und dauert einige Sekunden; es gehen keine Daten an Dritte.',
    gate_btn: 'Ich bin ein Mensch', gate_busy: 'Prüfe…', gate_done: 'Bestätigt', gate_fail: 'Die Prüfung hat nicht geklappt. Bitte nochmals versuchen.',
    dev_p: 'Geräte-ID, wie sie in der Test-App unter «Test tracking» steht. Der Knopf «Open tracking map» in der App öffnet diese Seite mit der ID.',
    dev_invalid: 'Das ist keine gültige Geräte-ID.', cancel: 'Abbrechen', open: 'Öffnen',
    ack_p: '<b>Du wurdest als Kontakt {0} alarmiert.</b> Die Pilotin oder der Pilot hatte möglicherweise einen Unfall. Versuche jetzt, sie oder ihn zu erreichen (Anruf, Nachricht). Gelingt das nicht, rufe die Rettung (Schweiz: Rega 1414, Europa: 112) und nenne die Position auf der Karte.',
    ack_btn: 'Ich versuche die Person zu erreichen und hole sonst Hilfe', ack_done: 'Bestätigt – danke',
    ack_msg: 'Das Handy der Pilotin oder des Piloten alarmiert keine weiteren Kontakte mehr, sobald es Netz hat.', ack_fail: 'Senden fehlgeschlagen ({0}). Bitte nochmals versuchen.',
    st_INAKTIV: '0 Beobachten', st_WARTEN: '2 Warten', st_RUECKFRAGE: '3 Rückfrage', st_SIRENE: '4 Sirene', st_ALARM: '5 Alarm',
    st_ALLE_KONTAKTE: '5 alle Kontakte', st_BESTAETIGT: '6 Bestätigt', st_ERLEDIGT: 'Entwarnt',
    se_GNSS: 'GNSS', se_BESCHLEUNIGUNG: 'Beschleunigung', se_GYROSKOP: 'Gyroskop', se_BAROMETER: 'Barometer', se_VERKEHR: 'Verkehr', se_KARTEN: 'Karten',
    sd_AKTIV: 'aktiv', sd_EINGESCHRAENKT: 'eingeschränkt', sd_FEHLT_SENSOR: 'Sensor fehlt', sd_GEPLANT: 'geplant',
    ef_BEGRUENDET: 'begründet den Verdacht', ef_VERSTAERKT: 'verstärkt', ef_ABGESCHWAECHT: 'schwächt ab', ef_HINWEIS: 'Hinweis',
    ago: 'vor {0}', dl_alarm: 'Alarm um {0}', dl_ask: 'Rückfrage um {0}', mods: '{0} aktiv, {1} ohne Sensor, {2} geplant',
    count: '{0} Ereignisse, {1} Statusmeldungen', no_entries: 'Keine Einträge.', no_data: 'Noch keine Daten empfangen.',
    no_data_app: 'Noch keine Daten empfangen. Starte in der App die Überwachung oder eine Simulation.', sensors_n: '{0} Sensoren',
    level: 'Stufe laut Status: {0}', note: 'App: {0}', contact: 'Kontakt {0}', broadcast: 'die Rundruf-Kanäle',
    b_restart: 'Neu gestartet um {0} – kein aktuelles Ereignis.', restarted: 'Neubeginn: ältere Einträge sind ausgeblendet',
    b_none: 'Kein Ereignis – Überwachung läuft, kein Verdacht.', b_quitt: 'ALARM – {0} hat um {1} auf der Karte bestätigt; das Handy der Pilotin/des Piloten wird informiert',
    b_confirmed: 'ALARM – {0} hat um {1} bestätigt und versucht, die Person zu erreichen', b_all: 'ALARM – alle Kontakte alarmiert, niemand hat bestätigt (seit {0})',
    b_alarm: 'ALARM seit {0} – {1} alarmiert, noch nicht bestätigt', b_siren: 'Sirene auf dem Handy – Alarm um {0}, wenn niemand antwortet',
    b_ask: 'Rückfrage «Alles OK?» – Alarm um {0}, wenn niemand antwortet', b_wait: 'Verdacht nach dem Flugende um {0} – Rückfrage um {1}',
    b_clear: 'Entwarnung um {0}: {1}', b_last: 'Letztes Ereignis um {0}: {1}', b_stale: 'letzte Meldung vor {0}', b_count: '{0} Ereignisse im Verlauf',
    ev_FlightEnded: 'Flugende erkannt, Verdacht {0}', ev_AskPilot: 'Rückfrage «Alles OK?»', ev_Siren: 'Sirene mit voller Lautstärke',
    ev_Alarm: 'Alarm an {0}', ev_AlarmDelivered: 'Alarm zugestellt', ev_ContactAcknowledged: '{0} hat bestätigt',
    ev_AllContactsTried: 'Alle Kontakte angegangen, keine Bestätigung', ev_AllClear: 'Entwarnung', ev_PhaseChanged: 'Phase: {0}',
    ev_quittung: '{0} hat auf der Karte bestätigt: versucht die Person zu erreichen und holt sonst Hilfe',
    w3w_title: 'Position in what3words öffnen', osm_title: 'Position in OpenStreetMap öffnen',
  },
  fr: {
    title: 'AcciDetect · Suivi de test', brand: 'Suivi de test', warn: 'uniquement pour des tests – pas un service d\'alerte',
    device: 'Appareil', follow: 'Suivre en direct', other: 'Autre appareil…', state: 'État', phase: 'Phase', lastmsg: 'Dernier message',
    deadline: 'Délai', position: 'Position', vario: 'Source vario', sensors_h: 'Capteurs et modules', modules: 'Modules :',
    history: 'Historique', showstatus: 'Afficher les messages d\'état',
    gate_h: 'AcciDetect – suivi de test', gate_p: 'Confirme que tu es une personne. La vérification se fait dans ton navigateur et dure quelques secondes ; aucune donnée n\'est transmise à des tiers.',
    gate_btn: 'Je suis un humain', gate_busy: 'Vérification…', gate_done: 'Confirmé', gate_fail: 'La vérification a échoué. Réessaie.',
    dev_p: 'Identifiant de l\'appareil, tel qu\'affiché dans l\'application de test sous « Test tracking ». Le bouton « Open tracking map » de l\'application ouvre cette page avec l\'identifiant.',
    dev_invalid: 'Ce n\'est pas un identifiant d\'appareil valide.', cancel: 'Annuler', open: 'Ouvrir',
    ack_p: '<b>Tu as été alerté·e en tant que contact {0}.</b> La personne a peut-être eu un accident. Essaie de la joindre maintenant (appel, message). Si tu n\'y parviens pas, appelle les secours (Suisse : Rega 1414, Europe : 112) et indique la position affichée sur la carte.',
    ack_btn: 'J\'essaie de joindre la personne et j\'appelle les secours sinon', ack_done: 'Confirmé – merci',
    ack_msg: 'Le téléphone de la personne n\'alertera plus d\'autres contacts dès qu\'il aura du réseau.', ack_fail: 'Échec de l\'envoi ({0}). Réessaie.',
    st_INAKTIV: '0 Observer', st_WARTEN: '2 Attente', st_RUECKFRAGE: '3 Question', st_SIRENE: '4 Sirène', st_ALARM: '5 Alerte',
    st_ALLE_KONTAKTE: '5 tous les contacts', st_BESTAETIGT: '6 Confirmé', st_ERLEDIGT: 'Fin d\'alerte',
    se_GNSS: 'GNSS', se_BESCHLEUNIGUNG: 'Accéléromètre', se_GYROSKOP: 'Gyroscope', se_BAROMETER: 'Baromètre', se_VERKEHR: 'Trafic', se_KARTEN: 'Cartes',
    sd_AKTIV: 'actif', sd_EINGESCHRAENKT: 'limité', sd_FEHLT_SENSOR: 'capteur manquant', sd_GEPLANT: 'prévu',
    ef_BEGRUENDET: 'fonde le soupçon', ef_VERSTAERKT: 'renforce', ef_ABGESCHWAECHT: 'atténue', ef_HINWEIS: 'remarque',
    ago: 'il y a {0}', dl_alarm: 'Alerte à {0}', dl_ask: 'Question à {0}', mods: '{0} actifs, {1} sans capteur, {2} prévus',
    count: '{0} événements, {1} messages d\'état', no_entries: 'Aucune entrée.', no_data: 'Aucune donnée reçue.',
    no_data_app: 'Aucune donnée reçue. Démarre la surveillance ou une simulation dans l\'application.', sensors_n: '{0} capteurs',
    level: 'Niveau selon l\'état : {0}', note: 'App : {0}', contact: 'le contact {0}', broadcast: 'les canaux de diffusion',
    b_restart: 'Redémarré à {0} – aucun événement en cours.', restarted: 'Nouveau départ : les entrées précédentes sont masquées',
    b_none: 'Aucun événement – surveillance en cours, aucun soupçon.', b_quitt: 'ALERTE – {0} a confirmé sur la carte à {1} ; le téléphone de la personne est informé',
    b_confirmed: 'ALERTE – {0} a confirmé à {1} et essaie de joindre la personne', b_all: 'ALERTE – tous les contacts alertés, personne n\'a confirmé (depuis {0})',
    b_alarm: 'ALERTE depuis {0} – {1} alerté, pas encore confirmé', b_siren: 'Sirène sur le téléphone – alerte à {0} sans réponse',
    b_ask: 'Question « Tout va bien ? » – alerte à {0} sans réponse', b_wait: 'Soupçon après la fin du vol à {0} – question à {1}',
    b_clear: 'Fin d\'alerte à {0} : {1}', b_last: 'Dernier événement à {0} : {1}', b_stale: 'dernier message il y a {0}', b_count: '{0} événements dans l\'historique',
    ev_FlightEnded: 'Fin de vol détectée, soupçon {0}', ev_AskPilot: 'Question « Tout va bien ? »', ev_Siren: 'Sirène à plein volume',
    ev_Alarm: 'Alerte à {0}', ev_AlarmDelivered: 'Alerte transmise', ev_ContactAcknowledged: '{0} a confirmé',
    ev_AllContactsTried: 'Tous les contacts sollicités, aucune confirmation', ev_AllClear: 'Fin d\'alerte', ev_PhaseChanged: 'Phase : {0}',
    ev_quittung: '{0} a confirmé sur la carte : essaie de joindre la personne et appelle les secours sinon',
    w3w_title: 'Ouvrir la position dans what3words', osm_title: 'Ouvrir la position dans OpenStreetMap',
  },
};

// Texts of the shared map.
const LIVE_TEXT = {
  en: {
    all_pilots: 'All pilots', pilots_h: 'Pilots', pilots_p: 'Everyone who has tracked in the last 12 hours. Click a name to show the pilot on the map.',
    pilots_none: 'Nobody has tracked in the last 12 hours.', pilots_n: '{0} in the last 12 h', unnamed: 'Pilot without name',
    p_ended: 'Tracking ended', p_alarm: 'ALARM', p_ask: 'Check-back running', p_wait: 'Suspicion after landing',
    p_alt: 'Altitude {0} m', p_last: 'Last event: {0}', p_seen: 'last message {0} ago', b_overview: '{0} tracking now, {1} ended – no alarm.',
    b_overview_alarm: 'ALARM – {0}', b_overview_none: 'Nobody is tracking right now.', p_stale: 'no message for {0}',
    p_flying: 'In the air', p_walking: 'On the ground, moving', p_waiting: 'On the ground, waiting',
    k_fly: 'flying', k_walk: 'walking or running', k_wait: 'waiting', k_alarm: 'check-back or alarm',
  },
  de: {
    all_pilots: 'Alle Piloten', pilots_h: 'Piloten', pilots_p: 'Alle, die in den letzten 12 Stunden getrackt haben. Klicke auf einen Namen, um den Piloten auf der Karte zu zeigen.',
    pilots_none: 'In den letzten 12 Stunden hat niemand getrackt.', pilots_n: '{0} in den letzten 12 h', unnamed: 'Pilot ohne Namen',
    p_ended: 'Tracking beendet', p_alarm: 'ALARM', p_ask: 'Rückfrage läuft', p_wait: 'Verdacht nach der Landung',
    p_alt: 'Höhe {0} m', p_last: 'Letztes Ereignis: {0}', p_seen: 'letzte Meldung vor {0}', b_overview: '{0} tracken gerade, {1} beendet – kein Alarm.',
    b_overview_alarm: 'ALARM – {0}', b_overview_none: 'Zurzeit trackt niemand.', p_stale: 'seit {0} keine Meldung',
    p_flying: 'In der Luft', p_walking: 'Am Boden, unterwegs', p_waiting: 'Am Boden, wartet',
    k_fly: 'fliegend', k_walk: 'gehend oder rennend', k_wait: 'wartend', k_alarm: 'Rückfrage oder Alarm',
  },
  fr: {
    all_pilots: 'Tous les pilotes', pilots_h: 'Pilotes', pilots_p: 'Toutes les personnes qui ont fait du suivi ces 12 dernières heures. Clique sur un nom pour afficher le pilote sur la carte.',
    pilots_none: 'Personne n\'a fait de suivi ces 12 dernières heures.', pilots_n: '{0} ces 12 dernières heures', unnamed: 'Pilote sans nom',
    p_ended: 'Suivi terminé', p_alarm: 'ALERTE', p_ask: 'Question en cours', p_wait: 'Soupçon après l\'atterrissage',
    p_alt: 'Altitude {0} m', p_last: 'Dernier événement : {0}', p_seen: 'dernier message il y a {0}', b_overview: '{0} en suivi, {1} terminé(s) – aucune alerte.',
    b_overview_alarm: 'ALERTE – {0}', b_overview_none: 'Personne ne fait de suivi en ce moment.', p_stale: 'aucun message depuis {0}',
    p_flying: 'En vol', p_walking: 'Au sol, en mouvement', p_waiting: 'Au sol, en attente',
    k_fly: 'en vol', k_walk: 'marche ou course', k_wait: 'en attente', k_alarm: 'question ou alerte',
  },
};
Object.entries(LIVE_TEXT).forEach(([l, t]) => Object.assign(I18N[l], t));

function tr(key, ...args) {
  let s = (I18N[LANG] && I18N[LANG][key]) || I18N.en[key] || key;
  args.forEach((a, i) => { s = s.split('{' + i + '}').join(a); });
  return s;
}

// Localised text of an event; falls back to the core's English text.
function evText(r) {
  const who = (i) => (i != null ? tr('contact', i + 1) : tr('broadcast'));
  if (r.typ === 'quittung') return tr('ev_quittung', who(r.kontakt));
  switch (r.art) {
    case 'FlightEnded': return tr('ev_FlightEnded', r.verdacht || '?');
    case 'AskPilot': return tr('ev_AskPilot');
    case 'Siren': return tr('ev_Siren');
    case 'Alarm': return tr('ev_Alarm', who(r.kontakt));
    case 'AlarmDelivered': return tr('ev_AlarmDelivered');
    case 'ContactAcknowledged': return tr('ev_ContactAcknowledged', who(r.kontakt));
    case 'AllContactsTried': return tr('ev_AllContactsTried');
    case 'AllClear': return tr('ev_AllClear') + (r.detail ? ': ' + r.detail : '');
    case 'PhaseChanged': return tr('ev_PhaseChanged', r.phase || '');
    default: return r.text || '';
  }
}


const STAGES = ['INAKTIV', 'WARTEN', 'RUECKFRAGE', 'SIRENE', 'ALARM', 'ALLE_KONTAKTE', 'BESTAETIGT', 'ERLEDIGT'].map((k) => [k, tr('st_' + k)]);
const SENSORS = Object.fromEntries(['GNSS', 'BESCHLEUNIGUNG', 'GYROSKOP', 'BAROMETER', 'VERKEHR', 'KARTEN'].map((k) => [k, tr('se_' + k)]));
const STAND = Object.fromEntries(['AKTIV', 'EINGESCHRAENKT', 'FEHLT_SENSOR', 'GEPLANT'].map((k) => [k, tr('sd_' + k)]));
const EFFECT = { BEGRUENDET: '●', VERSTAERKT: '▲', ABGESCHWAECHT: '▼', HINWEIS: 'i' };
const EFFECT_TITLE = Object.fromEntries(['BEGRUENDET', 'VERSTAERKT', 'ABGESCHWAECHT', 'HINWEIS'].map((k) => [k, tr('ef_' + k)]));
const EVENT_COLOR = {
  FlightEnded: '#c27a12', AskPilot: '#c27a12', Siren: '#d9661f', Alarm: '#b8322a', AllContactsTried: '#b8322a',
  AllClear: '#2f7d4f', AlarmDelivered: '#2f7d4f', ContactAcknowledged: '#2f7d4f', PhaseChanged: '#3b6ea8',
};

const $ = (id) => document.getElementById(id);
const DEVICE_ID = /^[A-Za-z0-9_-]{16,64}$/;
let device = null;
let records = new Map();   // seq -> record
let lineCount = 0;
let map, trackLine, posMarker, accuracyCircle, eventLayer, alertRing, pilotLayer;
const baseTitle = tr('title');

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
  $('gateText').textContent = tr('gate_busy');
  const number = await solve(c);
  const v = await fetch('api/v1/verify', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ salt: c.salt, challenge: c.challenge, signature: c.signature, number }),
  });
  if (!v.ok) {
    $('gateBtn').className = '';
    $('gateText').textContent = tr('gate_btn');
    $('gateMsg').textContent = tr('gate_fail');
    return checkHuman();
  }
  $('gateBtn').className = 'done';
  $('gateText').textContent = tr('gate_done');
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

function selectDevice(name) {
  device = name;
  $('timeline').innerHTML = `<li class="empty">${tr('no_data_app')}</li>`;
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

// Only what belongs to the current session: everything from the last start or reset on. The numbers
// (seq) of a new session are always higher; confirmations have none and are compared by time.
function currentSession(all) {
  const start = all.filter((r) => r.typ === 'neustart').sort((a, b) => a.seq - b.seq).pop();
  return start ? all.filter((r) => (r.seq != null ? r.seq >= start.seq : r.t > start.t)) : all;
}

function sorted() { return [...records.values()].sort((a, b) => a.t - b.t || a.seq - b.seq); }
const fmtTime = (t) => new Date(t).toLocaleTimeString(LOCALE);
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function render(fit) {
  const all = currentSession(sorted());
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
  } else {
    posMarker.remove();
    accuracyCircle.remove();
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
        .bindPopup(`<b>${fmtTime(r.t)}</b><br>${esc(evText(r))}`).addTo(eventLayer);
    }
  }

  // State
  updateBanner(all, last, lastPos);
  const state = last ? last.eskalation : 'INAKTIV';
  const idx = STAGES.findIndex(([k]) => k === state);
  $('stages').innerHTML = STAGES.map(([k, label], i) =>
    `<div class="${i === idx ? 'now s-' + k : i < idx && state !== 'ERLEDIGT' ? 'done' : ''}">${label}</div>`).join('');
  $('phase').textContent = last ? last.phase : '–';
  $('lastSeen').textContent = last ? `${fmtTime(last.t)} (${tr('ago', ago(last.t))})` : '–';
  $('vario').textContent = last ? last.vario : '–';
  showPosition(lastPos);
  const deadline = last && (last.frist || last.rueckfrage);
  $('deadline').textContent = deadline ? tr(last.frist ? 'dl_alarm' : 'dl_ask', fmtTime(deadline)) : '–';

  // Sensors
  const sensorEvent = [...events].reverse().find((r) => r.art === 'SensorsChanged');
  const active = new Set((last && last.sensoren) || (sensorEvent && sensorEvent.sensoren) || []);
  $('sensors').innerHTML = Object.entries(SENSORS)
    .map(([k, label]) => `<span class="chip ${active.has(k) ? 'on' : 'off'}">${label}</span>`).join('');
  $('capSummary').textContent = sensorEvent ? sensorEvent.faehigkeiten : '';
  const mods = sensorEvent ? sensorEvent.module : [];
  $('modCount').textContent = mods.length ? tr('mods', mods.filter((m) => m.stand === 'AKTIV' || m.stand === 'EINGESCHRAENKT').length,
    mods.filter((m) => m.stand === 'FEHLT_SENSOR').length, mods.filter((m) => m.stand === 'GEPLANT').length) : '';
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
  $('count').textContent = tr('count', events.length, statuses.length);
  $('timeline').innerHTML = items.reverse().map(item).join('') || `<li class="empty">${tr('no_entries')}</li>`;
}

// Confirmation by an alerted contact: the alarm SMS links to ?geraet=<ID>&kontakt=<N>.
function setupAck() {
  const n = parseInt(new URLSearchParams(location.search).get('kontakt'), 10);
  if (!(n >= 1 && n <= 9)) return;
  $('ackText').innerHTML = tr('ack_p', n);
  $('ackPanel').hidden = false;
  $('ackBtn').addEventListener('click', async () => {
    $('ackBtn').disabled = true;
    try {
      await ensureHuman();
      const res = await fetch(`api/v1/ack?geraet=${encodeURIComponent(device)}&kontakt=${n}`, { method: 'POST' });
      if (!res.ok) throw new Error(res.status + ' ' + await res.text());
      $('ackBtn').textContent = tr('ack_done');
      $('ackMsg').textContent = tr('ack_msg');
      refresh();
    } catch (e) {
      $('ackBtn').disabled = false;
      $('ackMsg').textContent = tr('ack_fail', e.message);
    }
  });
}

// Banner above the map: what is going on, visible at a glance.
function updateBanner(all, last, lastPos) {
  const events = all.filter((r) => r.typ === 'ereignis');
  const lastOf = (...arts) => { for (let i = events.length - 1; i >= 0; i--) if (arts.includes(events[i].art)) return events[i]; return null; };
  const at = (t) => (t ? fmtTime(t) : '?');
  const contact = (r) => (r && r.kontakt != null ? tr('contact', r.kontakt + 1) : tr('broadcast'));
  let cls = 'none';
  let text = last ? tr('b_none') : all.length ? tr('b_restart', at(all[0].t)) : tr('no_data');
  const state = last ? last.eskalation : null;
  const q = all.filter((r) => r.typ === 'quittung').pop();
  if (q && (state === 'ALARM' || state === 'ALLE_KONTAKTE')) {
    cls = 'bad'; text = tr('b_quitt', tr('contact', q.kontakt + 1), at(q.t));
  } else if (state === 'BESTAETIGT') {
    const c = lastOf('ContactAcknowledged');
    cls = 'bad'; text = tr('b_confirmed', contact(c), at(c && c.t));
  } else if (state === 'ALLE_KONTAKTE') {
    cls = 'bad'; text = tr('b_all', at((lastOf('AllContactsTried') || {}).t));
  } else if (state === 'ALARM') {
    const a = lastOf('Alarm');
    cls = 'bad'; text = tr('b_alarm', at(a && a.t), contact(a));
  } else if (state === 'SIRENE') {
    cls = 'warn2'; text = tr('b_siren', at(last.frist));
  } else if (state === 'RUECKFRAGE') {
    cls = 'warn2'; text = tr('b_ask', at(last.frist));
  } else if (state === 'WARTEN') {
    const f = lastOf('FlightEnded');
    cls = 'warn'; text = tr('b_wait', at(f && (f.flugende || f.t)), at(last.rueckfrage));
  } else {
    const p = lastOf('AllClear', 'AllContactsTried', 'ContactAcknowledged', 'Alarm', 'AskPilot', 'FlightEnded');
    if (p && p.art === 'AllClear') { cls = p.widerruf ? 'past' : 'ok'; text = tr('b_clear', at(p.t), esc(evText(p))); }
    else if (p) { cls = 'past'; text = tr('b_last', at(p.t), esc(evText(p))); }
  }
  const stale = last && Date.now() - last.t > 120000 ? `<small>${tr('b_stale', ago(last.t))}</small>` : '';
  const n = events.filter((r) => EVENT_COLOR[r.art] && r.art !== 'PhaseChanged').length;
  $('alertBar').className = 'bar ' + cls;
  $('alertBar').innerHTML = text + stale + (n ? `<small>${tr('b_count', n)}</small>` : '');
  document.title = (cls === 'bad' ? '🔴 ALARM – ' : cls === 'warn' || cls === 'warn2' ? '🟠 ' : '') + baseTitle;
  if ((cls === 'bad' || cls === 'warn2') && lastPos) alertRing.setLatLng([lastPos.lat, lastPos.lon]).addTo(map);
  else alertRing.remove();
}

function item(r) {
  const attrs = r.lat != null ? ` data-lat="${r.lat}" data-lon="${r.lon}"` : '';
  if (r.typ === 'status') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>${esc(r.phase)} · ${esc(r.eskalation)} · ${tr('sensors_n', (r.sensoren || []).length)}</li>`;
  }
  if (r.typ === 'stufe') {
    return `<li class="k-status"${attrs}><span class="t">${fmtTime(r.t)}</span>${tr('level', esc(r.eskalation))}</li>`;
  }
  if (r.typ === 'quittung') {
    return `<li class="k-ContactAcknowledged"><span class="t">${fmtTime(r.t)}</span>${esc(evText(r))}</li>`;
  }
  if (r.typ === 'neustart') {
    return `<li class="k-notiz"><span class="t">${fmtTime(r.t)}</span>${tr('restarted')}</li>`;
  }
  if (r.typ === 'notiz') {
    return `<li class="k-notiz"><span class="t">${fmtTime(r.t)}</span>${tr('note', esc(r.text))}</li>`;
  }
  const reasons = (r.gruende || []).map((g) =>
    `<li title="${EFFECT_TITLE[g.wirkung] || ''}"><span class="eff eff-${g.wirkung}">${EFFECT[g.wirkung] || '·'}</span><span class="rid">${esc(g.id)}</span>${esc(g.text)}</li>`).join('');
  return `<li class="k-${esc(r.art)}"${attrs}><span class="t">${fmtTime(r.t)}</span>${esc(evText(r))}` +
    (reasons ? `<ul class="reasons">${reasons}</ul>` : '') + '</li>';
}

// Position with links to what3words and OpenStreetMap; the three words themselves only if the
// tracker has a what3words API key (hosted version, optional).
let w3wKey = null;
function showPosition(p) {
  if (!p) { $('pos').textContent = '–'; return; }
  const lat = p.lat.toFixed(5), lon = p.lon.toFixed(5);
  $('pos').innerHTML = `${lat}, ${lon} ±${Math.round(p.genauigkeit)} m` + (p.hoehe != null ? `, ${Math.round(p.hoehe)} m` : '') +
    `<br><a href="https://what3words.com/${lat},${lon}" target="_blank" rel="noopener" title="${esc(tr('w3w_title'))}">what3words</a>` +
    `<span id="w3w"></span> · <a href="https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=16/${lat}/${lon}" target="_blank" rel="noopener" title="${esc(tr('osm_title'))}">OpenStreetMap</a>`;
  const key = `${p.lat.toFixed(4)},${p.lon.toFixed(4)}`;
  if (key === w3wKey && w3wWords) { $('w3w').textContent = ' ///' + w3wWords; return; }
  if (key === w3wKey) return;
  w3wKey = key; w3wWords = null;
  fetch(`api/v1/w3w?geraet=${encodeURIComponent(device)}&lat=${p.lat}&lon=${p.lon}&lang=${LANG}`)
    .then((r) => (r.ok ? r.text() : null))
    .then((w) => { if (w && key === w3wKey) { w3wWords = w.trim(); const el = $('w3w'); if (el) el.textContent = ' ///' + w3wWords; } })
    .catch(() => {});
}
let w3wWords = null;

function ago(t) {
  const s = Math.max(0, Math.round((Date.now() - t) / 1000));
  return s < 90 ? `${s} s` : s < 5400 ? `${Math.round(s / 60)} min` : `${Math.round(s / 3600)} h`;
}

// --- Shared map: all pilots -------------------------------------------------------------------

let pilots = [];
let fittedPilots = false;
let selectedPilot = null;
let redrawing = false;

const ALARM_STATES = ['ALARM', 'ALLE_KONTAKTE', 'BESTAETIGT'];

const STALE_MS = 15 * 60 * 1000;
/** From this ground speed on (km/h, over at least a minute) a pilot on the ground counts as walking. */
const WALK_KMH = 1.5;
const KIND_COLOR = { fly: '#1f5fa8', walk: '#1d7a46', wait: '#c27a12', alarm: '#a8322a', ended: '#a3a8b0' };

/** Small white pictograms inside the round map badges (own drawings, 24 × 24). */
const ICON_SVG = {
  fly: '<path d="M3 10.5Q12 2.5 21 10.5"/><path d="M4.5 10 12 18M19.5 10 12 18M12 9v9"/><circle cx="12" cy="19.5" r="1.6" fill="#fff"/>',
  walk: '<circle cx="13.5" cy="4.5" r="1.8" fill="#fff"/><path d="M12.5 8 10.5 13.5 7.5 20M10.5 13.5l3.5 2 1 4.5M12 9l3.5 2.5M12 9l-3.5 2.5"/>',
  wait: '<path d="M7 3h10M7 21h10M8 3c0 5 8 5.5 8 9s-8 4-8 9M16 3c0 5-8 5.5-8 9s8 4 8 9"/>',
  alarm: '<text x="12" y="15.5" text-anchor="middle" font-size="9.5" font-weight="700" font-family="Arial,sans-serif" fill="#fff" stroke="none">SOS</text>',
};

function badgeHtml(kind, color, size) {
  return `<span class="badge" style="background:${color};width:${size}px;height:${size}px">` +
    `<svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${ICON_SVG[kind]}</svg></span>`;
}

/** What the map shows for a pilot: icon (kind), colour, text and the class for the banner. */
function pilotState(p) {
  const ground = p.tempo != null && p.tempo >= WALK_KMH ? 'walk' : 'wait';
  // Ending by hand means "I'm OK": an ended pilot is shown grey, whatever the last stage was.
  if (p.ende) return { kind: p.phase === 'FLUG' ? 'fly' : ground, color: KIND_COLOR.ended, cls: 'ended', text: tr('p_ended') };
  if (ALARM_STATES.includes(p.eskalation)) return { kind: 'alarm', color: KIND_COLOR.alarm, cls: 'bad', text: tr('p_alarm'), pulse: true };
  if (p.eskalation === 'RUECKFRAGE' || p.eskalation === 'SIRENE') return { kind: 'alarm', color: KIND_COLOR.alarm, cls: 'warn2', text: tr('p_ask') };
  const kind = p.phase === 'FLUG' ? 'fly' : ground;
  let text = tr(kind === 'fly' ? 'p_flying' : kind === 'walk' ? 'p_walking' : 'p_waiting');
  if (p.eskalation === 'WARTEN') return { kind, color: KIND_COLOR[kind], cls: 'warn', text: tr('p_wait') };
  // Still tracking, but no message for a while (e.g. no mobile coverage): said, not hidden.
  if (Date.now() - p.t > STALE_MS) text += ' – ' + tr('p_stale', ago(p.t));
  return { kind, color: KIND_COLOR[kind], cls: 'ok', text };
}

function showLegend() {
  $('legend').innerHTML = ['fly', 'walk', 'wait', 'alarm'].map((k) =>
    `<span>${badgeHtml(k, KIND_COLOR[k], 20)} ${esc(tr('k_' + k))}</span>`).join('') +
    `<span>${badgeHtml('wait', KIND_COLOR.ended, 20)} ${esc(tr('p_ended'))}</span>`;
}

const pilotName = (p) => (p.name && p.name.trim()) || tr('unnamed');

async function refreshLive() {
  await ensureHuman();
  const text = await api('api/v1/live' + (device ? `?geraet=${encodeURIComponent(device)}` : ''));
  const data = JSON.parse(text);
  // Active pilots first, then those who have ended; within each group the latest message first.
  pilots = (data.piloten || []).filter((p) => p.id !== data.eigen)
    .sort((a, b) => (a.ende === b.ende ? b.t - a.t : a.ende ? 1 : -1));
  drawPilots();
}

function pilotPopup(p) {
  const s = pilotState(p);
  const last = (p.ereignisse || []).filter((e) => e.art !== 'PhaseChanged').pop();
  const lat = p.lat != null ? p.lat.toFixed(5) : null, lon = p.lon != null ? p.lon.toFixed(5) : null;
  return `<b>${esc(pilotName(p))}</b><br><span style="color:${s.color};font-weight:600">${esc(s.text)}</span> · ${tr('p_seen', ago(p.t))}` +
    (p.hoehe != null ? `<br>${tr('p_alt', Math.round(p.hoehe))}` : '') +
    (last ? `<br>${tr('p_last', fmtTime(last.t) + ' ' + esc(evText(last)))}` : '') +
    (lat ? `<br>${lat}, ${lon} · <a href="https://what3words.com/${lat},${lon}" target="_blank" rel="noopener">what3words</a> · ` +
      `<a href="https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=16/${lat}/${lon}" target="_blank" rel="noopener">OpenStreetMap</a>` : '');
}

function drawPilots() {
  redrawing = true;
  pilotLayer.clearLayers();
  redrawing = false;
  const bounds = [];
  for (const p of pilots) {
    const s = pilotState(p);
    const off = s.cls === 'ended';
    if (p.spur && p.spur.length > 1) L.polyline(p.spur, { color: s.color, weight: 2, opacity: off ? 0.4 : 0.55, dashArray: off ? '4 6' : null }).addTo(pilotLayer);
    if (p.lat == null) continue;
    bounds.push([p.lat, p.lon]);
    const size = off ? 22 : s.kind === 'alarm' ? 32 : 28;
    const icon = L.divIcon({ html: badgeHtml(s.kind, s.color, size), className: off ? 'pilotIcon off' : 'pilotIcon', iconSize: [size, size], iconAnchor: [size / 2, size / 2], popupAnchor: [0, -size / 2] });
    const m = L.marker([p.lat, p.lon], { icon, zIndexOffset: off ? -500 : s.kind === 'alarm' ? 1000 : 0 })
      .bindTooltip(esc(pilotName(p)), { permanent: true, direction: 'right', offset: [size / 2, 0], className: off ? 'pilotLabel off' : 'pilotLabel' })
      .bindPopup(pilotPopup(p)).addTo(pilotLayer);
    m.on('popupopen', () => { selectedPilot = p.id; });
    m.on('popupclose', () => { if (!redrawing && selectedPilot === p.id) selectedPilot = null; });
    p.marker = m;
    if (s.pulse) L.circleMarker([p.lat, p.lon], { radius: 22, color: KIND_COLOR.alarm, weight: 4, fill: false, className: 'pulse', interactive: false }).addTo(pilotLayer);
    if (selectedPilot === p.id) m.openPopup();
  }
  if (!device) {
    if (!fittedPilots && bounds.length) { map.fitBounds(bounds, { padding: [40, 40], maxZoom: 13 }); fittedPilots = true; }
    showPilotList();
    showLegend();
    overviewBanner();
  }
}

function showPilotList() {
  $('pilotCount').textContent = pilots.length ? tr('pilots_n', pilots.length) : '';
  $('pilots').innerHTML = pilots.map((p) => {
    const s = pilotState(p);
    return `<li data-id="${esc(p.id)}"${s.cls === 'ended' ? ' class="off"' : ''}>${badgeHtml(s.kind, s.color, 22)}<span class="who">${esc(pilotName(p))}</span>` +
      `<span class="what">${esc(s.text)}<br>${tr('ago', ago(p.t))}</span></li>`;
  }).join('') || `<li class="empty">${tr('pilots_none')}</li>`;
}

function overviewBanner() {
  const alarms = pilots.filter((p) => pilotState(p).cls === 'bad');
  const asks = pilots.filter((p) => ['warn', 'warn2'].includes(pilotState(p).cls));
  const active = pilots.filter((p) => !p.ende).length;
  let cls = 'none', text = active ? tr('b_overview', active, pilots.length - active) : tr('b_overview_none');
  if (alarms.length) { cls = 'bad'; text = tr('b_overview_alarm', alarms.map((p) => esc(pilotName(p))).join(', ')); }
  else if (asks.length) { cls = 'warn2'; text = asks.map((p) => `${esc(pilotName(p))}: ${esc(pilotState(p).text)}`).join(' · '); }
  $('alertBar').className = 'bar ' + cls;
  $('alertBar').innerHTML = text;
  document.title = (cls === 'bad' ? '🔴 ALARM – ' : cls === 'warn2' ? '🟠 ' : '') + baseTitle;
}

// --- Controls --------------------------------------------------------------------------------

function init() {
  document.documentElement.lang = LANG;
  document.title = tr('title');
  document.querySelectorAll('[data-i18n]').forEach((el) => { el.textContent = tr(el.dataset.i18n); });
  map = L.map('map').setView([46.8, 8.2], 8);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  }).addTo(map);
  trackLine = L.polyline([], { color: '#3b6ea8', weight: 3 }).addTo(map);
  posMarker = L.circleMarker([0, 0], { radius: 8, color: '#1d232a', weight: 3, fillColor: '#fff', fillOpacity: 1 });
  accuracyCircle = L.circle([0, 0], { radius: 0, color: '#1d232a', weight: 1, fillOpacity: 0.08 });
  eventLayer = L.layerGroup().addTo(map);
  alertRing = L.circleMarker([0, 0], { radius: 16, color: '#b8322a', weight: 4, fill: false, className: 'pulse', interactive: false });
  pilotLayer = L.layerGroup().addTo(map);

  $('showStatus').addEventListener('change', () => render(false));
  $('allLink').href = '?lang=' + LANG;
  $('pilots').addEventListener('click', (e) => {
    const li = e.target.closest('li[data-id]');
    const p = li && pilots.find((x) => x.id === li.dataset.id);
    if (!p || p.lat == null) return;
    selectedPilot = p.id;
    map.setView([p.lat, p.lon], Math.max(map.getZoom(), 13));
    if (p.marker) p.marker.openPopup();
  });
  $('timeline').addEventListener('click', (e) => {
    const li = e.target.closest('li[data-lat]');
    if (li) { $('follow').checked = false; map.setView([+li.dataset.lat, +li.dataset.lon], Math.max(map.getZoom(), 15)); }
  });

  ensureHuman().catch(() => {});
  setupAck();
  const fromUrl = new URLSearchParams(location.search).get('geraet');
  if (fromUrl && DEVICE_ID.test(fromUrl)) selectDevice(fromUrl);
  else document.body.classList.add('overview');
  const live = () => refreshLive().catch((e) => console.error('Live', e));
  live();
  setInterval(live, 5000);
  setInterval(() => refresh().catch(() => {}), 3000);
}

init();
