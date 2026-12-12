const form = document.querySelector('#config');
const targets = document.querySelector('#targets');
const localTargets = document.querySelector('#local-targets');
const browserView = document.querySelector('#browser-view');
const template = document.querySelector('#target-template');
const localTemplate = document.querySelector('#local-target-template');
const message = document.querySelector('#message');

// Zustand der WinLaufen-Quelle als Wort; derselbe Text in Bridge Control und Web View
// (PRODUCT_SPEC, Verbindungszustand). Der Maschinenwert steht im Tooltip. Ein unbekannter
// Zustand wird roh gezeigt, statt ihn zu verschlucken.
const SOURCE_HEALTH_TEXT = {
  CONNECTED: 'Daten aktuell',
  STALE: 'Keine aktuellen Daten',
  DISCONNECTED: 'Keine Verbindung'
};

// Die Runtime-Zustände der Ziele bleiben unverändert; hier werden sie nur für die
// normale Benutzeransicht übersetzt.

const TARGET_STATE_TEXT = {
  CONNECTED: 'Verbunden',
  CONNECTING: 'Verbinde …',
  RETRY_WAIT: 'Nicht erreichbar – neuer Versuch läuft',
  STALE: 'Verbunden, aber keine Bestätigung',
  DISABLED: 'Nicht in Verwendung',
  AWAITING_APPROVAL: 'Wartet auf Freigabe am Live Server'
};

// #115: "Verbunden" means a working connection to WinLaufen; "Daten aktuell" additionally needs
// the running competition time. Without a clock the connection is still shown as connected.
function sourceHealthText(state, clock) {
  if (state === 'CONNECTED' && !clock) return 'Verbunden';
  return SOURCE_HEALTH_TEXT[state] || state;
}

function targetStateText(state) { return TARGET_STATE_TEXT[state] || state; }

function stateClass(state) {
  if (state === 'CONNECTED') return 'ok';
  if (state === 'DISABLED') return 'muted';
  return 'warn';
}

const hostField = document.querySelector('#source-host-field');
const hostInput = document.querySelector('#source-host');
let savedSourceHost;

/** Der Wert, der beim ausdrücklichen Wechsel auf "Auf diesem Computer" gesendet wird. */
const LOCAL_SOURCE_HOST = '127.0.0.1';

/** Nur eindeutige Loopback-Schreibweisen gelten als "dieser Computer". */
function isLocalSourceHost(host) {
  const value = String(host || '').trim().toLowerCase();
  return value === 'localhost' || value === '::1' || value === '[::1]'
      || value === '0:0:0:0:0:0:0:1' || /^127\.\d+\.\d+\.\d+$/.test(value);
}

function sourceLocation() {
  return form.elements.sourceLocation.value;
}

/**
 * Übernimmt den gespeicherten Host beim Laden unverändert. Ein bestehender Wert wird
 * hier nie umgeschrieben; das passiert erst, wenn der Benutzer die Auswahl selbst
 * ändert.
 */
function showSourceHost(host) {
  savedSourceHost = host;
  const local = isLocalSourceHost(host);
  form.elements.sourceLocation.value = local ? 'local' : 'remote';
  hostInput.value = local ? '' : host;
  form.sourceHost.value = host;
  updateSourceHostField();
  showSourceConfigWarning();
}

function updateSourceHostField() {
  const remote = sourceLocation() === 'remote';
  hostField.hidden = !remote;
  hostInput.required = false; // Ein leerer Remote-Host ist ausdrücklich noch nicht konfiguriert.
  if (!remote) {
    hostInput.setCustomValidity('');
  }
}

/** Wird nur durch eine Benutzeraktion ausgelöst und darf deshalb kanonisieren. */
function sourceLocationChanged() {
  updateSourceHostField();
  const remote = sourceLocation() === 'remote';
  form.sourceHost.value = remote ? hostInput.value.trim() : LOCAL_SOURCE_HOST;
  showSourceConfigWarning();
}

function sourceHostTyped() {
  const value = hostInput.value.trim();
  hostInput.setCustomValidity(/^[a-z][a-z0-9+.-]*:\/\//i.test(value)
    ? 'Bitte nur Hostname oder IP-Adresse eingeben, ohne http:// oder https://'
    : '');
  form.sourceHost.value = value;
  showSourceConfigWarning();
}

function showSourceConfigWarning() {
  const warning = document.querySelector('#source-config-warning');
  const missing = sourceLocation() === 'remote' && !hostInput.value.trim();
  const invalid = sourceLocation() === 'remote' && !hostInput.validity.valid;
  warning.textContent = missing
    ? savedSourceHost === ''
      ? 'WinLaufen noch nicht konfiguriert – es wird keine Quellverbindung gestartet.'
      : 'WinLaufen-Adresse fehlt. Diese Quelländerung ist nicht gespeichert; die bisherige Quelle bleibt aktiv. Mit Speichern werden Quellverbindungsversuche ausgesetzt.'
    : invalid
    ? 'WinLaufen-Konfiguration unvollständig oder ungültig – bitte Hostname oder IP-Adresse eintragen. Diese Quelländerung ist nicht gespeichert.'
    : '';
  warning.hidden = !missing && !invalid;
}

for (const radio of form.elements.sourceLocation) radio.onchange = sourceLocationChanged;
hostInput.oninput = sourceHostTyped;

/** Fester Portblock des Produkts; siehe installer/common/dist-manifest.env. */
const LIVE_WEBSOCKET_PORT = 44441;

/** Vertragswerte des Bridge-Ingest; siehe docs/MODULAR_ARCHITECTURE.md. */
const INGEST_PATH_PREFIX = '/bridge/v1/channels/';
const DEFAULT_CHANNEL = 'local';

function targetField(node, name) {
  return node.querySelector(`[data-name=${name}]`);
}

function advanced(node) {
  return node.querySelector('[data-role=advanced]');
}

function isIpv4Literal(value) {
  return /^\d{1,3}(\.\d{1,3}){3}$/.test(value)
    && value.split('.').every(part => Number(part) < 256);
}

function isIpv6Literal(value) {
  return value.includes(':') && /^[0-9a-f:.]+$/i.test(value);
}

/**
 * Aus einer IP-Adresse wird der Ingest-Endpunkt auf dem festen Port 44441 gebildet; die
 * Übertragung ist dann unverschlüsselt. Ein Hostname besitzt keinen solchen Standardport und wird
 * verschlüsselt über wss verbunden. Welche Kombination zulässig ist, entscheidet weiterhin allein
 * die EndpointPolicy im Backend.
 */
function derivedEndpoint(address, channel) {
  if (isIpv4Literal(address)) {
    return `ws://${address}:${LIVE_WEBSOCKET_PORT}${INGEST_PATH_PREFIX}${channel}`;
  }
  if (isIpv6Literal(address)) {
    return `ws://[${address}]:${LIVE_WEBSOCKET_PORT}${INGEST_PATH_PREFIX}${channel}`;
  }
  return `wss://${address}${INGEST_PATH_PREFIX}${channel}`;
}

function slug(value) {
  return String(value).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
}

/**
 * Deterministisch aus Adresse und Channel. Der Channel gehört bewusst dazu: derselbe Live-Server
 * kann später mehrere Veranstaltungen als getrennte Channels aufnehmen. Dieselbe Eingabe ergibt
 * wieder dieselbe ID, sodass ein bereits gespeicherter Verbindungsschlüssel erhalten bleibt.
 */
function derivedTargetId(address, channel) {
  return `selfhost-${slug(address)}-${slug(channel)}`.slice(0, 64).replace(/-+$/, '');
}

/** Stabil und nachvollziehbar statt zufällig: der erste freie Zähler gewinnt. */
function uniqueTargetId(base, node) {
  const taken = new Set(targetNodes()
    .filter(other => other !== node)
    .map(other => targetField(other, 'id').value));
  if (!taken.has(base)) {
    return base;
  }
  for (let suffix = 2; suffix <= 99; suffix++) {
    if (!taken.has(`${base}-${suffix}`)) {
      return `${base}-${suffix}`;
    }
  }
  return base;
}

/** Erkennt die eigene Ableitung wieder, auch mit angehängtem Kollisionszähler. */
function matchesDerivedId(id, base) {
  return id === base || new RegExp(`^${base}-\\d+$`).test(id);
}

function addressOf(endpoint) {
  if (!endpoint) {
    return '';
  }
  try {
    return new URL(endpoint).hostname.replace(/^\[|\]$/g, '');
  } catch (error) {
    return '';
  }
}

/**
 * Erkennt das vom Setup eingerichtete lokale Ziel konservativ: Typ LOCAL und ein
 * Endpunkt auf einen eindeutigen Loopback-Host. Im Zweifel wird auf die technische
 * Darstellung zurückgefallen, damit ein fremdes Target nie fälschlich als
 * eingebautes Standardziel behandelt wird.
 */
function isBuiltInLocalTarget(value) {
  if (value.type !== 'LOCAL' || !value.endpoint) return false;
  let host;
  try {
    host = new URL(value.endpoint).hostname;
  } catch (error) {
    return false;
  }
  return isLocalSourceHost(host);
}

/**
 * Zeigt das lokale Ziel als benannte Zeile statt als Konfigurationsblock. ID, Typ,
 * enabled, Endpunkt, Channel und Secret werden unverändert in versteckten Feldern
 * mitgeführt, damit der bestehende POST-Vertrag bitgleich erhalten bleibt und beim
 * Speichern kein überflüssiger Reconnect entsteht.
 */
function addLocalTarget(value, order) {
  const node = localTemplate.content.firstElementChild.cloneNode(true);
  node.dataset.order = order;
  const field = name => node.querySelector(`[data-name=${name}]`);
  field('id').value = value.id;
  field('type').value = value.type;
  field('enabled').value = value.enabled ? 'on' : '';
  field('endpoint').value = value.endpoint;
  field('channelId').value = value.channelId;
  field('secret').value = '';
  localTargets.append(node);
}

let nextTargetOrder = 0;

function addTarget(value = {}, saved = false) {
  const order = nextTargetOrder++;
  if (isBuiltInLocalTarget(value)) {
    addLocalTarget(value, order);
    return;
  }
  const node = template.content.firstElementChild.cloneNode(true);
  node.dataset.order = order;
  node.dataset.saved = String(saved);
  node.querySelector('output').textContent = saved ? 'Gespeichert · Noch kein Status' : 'Nicht gespeichert';
  node.addEventListener('input', () => {
    node.dataset.saved = 'false';
    node.querySelector('output').textContent = 'Nicht gespeichert';
  });
  for (const input of node.querySelectorAll('[data-name]')) {
    const name = input.dataset.name;
    if (input.type === 'checkbox') input.checked = Boolean(value[name]);
    else input.value = value[name] || '';
  }
  showTargetWarnings(node, value);
  prepareAddress(node);
  node.querySelector('.remove').onclick = () => { node.remove(); markScopeUnsaved('outputs'); };
  targets.append(node);
  if (!saved) markScopeUnsaved('outputs');
}

/**
 * Der Warntext kommt unverändert aus der Backend-Policy. Bridge Control stellt ihn nur dar und
 * entscheidet keine Sicherheitsfrage selbst. Die Kennung des Verbindungsschlüssels steht dabei,
 * damit der Betreiber sie mit der wartenden Bridge am Live Server vergleichen kann (#14).
 */
function showTargetWarnings(node, value) {
  const warning = node.querySelector('[data-role=transportWarning]');
  warning.textContent = value.transportWarning || '';
  warning.hidden = !value.transportWarning;
  const keyId = node.querySelector('[data-role=keyId]');
  keyId.textContent = value.keyId ? `Kennung für die Freigabe am Live Server: ${value.keyId}` : '';
  keyId.hidden = !value.keyId;
}

/**
 * Ein gespeichertes Target wird nur dann als einfache Adresse geführt, wenn Endpoint und ID exakt
 * seiner Ableitung entsprechen. Jede andere, von Hand gepflegte Konfiguration bleibt unangetastet
 * und wird nie neu berechnet.
 */
function prepareAddress(node) {
  const address = node.querySelector('[data-role=address]');
  const endpoint = targetField(node, 'endpoint').value;
  const id = targetField(node, 'id').value;
  address.value = addressOf(endpoint);
  address.oninput = () => addressTyped(node);
  targetField(node, 'channelId').oninput = () => deriveFromAddress(node);
  targetField(node, 'id').oninput = () => setManualTarget(node);
  targetField(node, 'endpoint').oninput = () => setManualTarget(node);
  // Ein Pflichtfeld im zugeklappten Bereich wäre sonst unsichtbar ungültig.
  node.addEventListener('invalid', event => {
    if (event.target.closest('[data-role=advanced]')) advanced(node).open = true;
  }, true);
  if (!isDerivedTarget(node, address.value, endpoint, id)) {
    setManualTarget(node);
  }
}

/** Ein eben angelegtes, noch leeres Target zählt als abgeleitet und startet einfach. */
function isDerivedTarget(node, address, endpoint, id) {
  if (!endpoint && !id) return true;
  if (!address) return false;
  const channel = targetField(node, 'channelId').value.trim();
  return endpoint === derivedEndpoint(address, channel)
    && matchesDerivedId(id, derivedTargetId(address, channel));
}

/**
 * In dieses Feld gehört nur die Adresse selbst. Eine mitkopierte URL oder ein angehängter Port
 * werden sofort erklärt, statt später als unverständlicher Endpoint-Fehler zurückzukommen.
 */
function addressProblem(value) {
  if (value.includes('/')) {
    return 'Bitte nur die Adresse eintragen, ohne http:// und ohne Pfad';
  }
  if (/^\d{1,3}(\.\d{1,3}){3}:\d+$/.test(value)) {
    return 'Bitte nur die IP-Adresse eintragen, ohne Port';
  }
  return '';
}

function addressTyped(node) {
  const address = node.querySelector('[data-role=address]');
  address.setCustomValidity(addressProblem(address.value.trim()));
  if (address.validity.valid) deriveFromAddress(node);
}

function deriveFromAddress(node) {
  if (node.dataset.manual === 'true') return;
  const address = node.querySelector('[data-role=address]').value.trim();
  const channel = targetField(node, 'channelId').value.trim();
  if (!address || !channel) return;
  targetField(node, 'endpoint').value = derivedEndpoint(address, channel);
  targetField(node, 'id').value = uniqueTargetId(derivedTargetId(address, channel), node);
}

/**
 * Sobald Endpoint oder ID von Hand gesetzt sind, bleiben sie stehen. Die Adresse beschreibt das
 * Target dann nicht mehr und wird deaktiviert, damit sie weder überschreibt noch als Pflichtfeld
 * blockiert.
 */
function setManualTarget(node) {
  node.dataset.manual = 'true';
  const address = node.querySelector('[data-role=address]');
  address.disabled = true;
  node.querySelector('[data-role=manual-hint]').hidden = false;
  advanced(node).open = true;
}

const resultAddressList = document.querySelector('#result-addresses');
const resultHints = document.querySelector('#result-hints');
const qrDialog = document.querySelector('#qr-dialog');
let resultAddressesShown = '';
let resultAddressCount = 0;
let qrUrl = '';

/** Der Abschnitt steht, sobald es eine lokale Ergebnisanzeige oder eine Adresse gibt. */
function updateBrowserView() {
  browserView.hidden = !localTargets.firstElementChild && resultAddressCount === 0;
}

/** Wofür eine Adresse gilt, in den Worten des Veranstalters. */
function addressLabel(address, networkCount) {
  if (address.scope === 'NETWORK') {
    return networkCount > 1 && address.adapter
      ? `Für andere Geräte im Netzwerk · ${address.adapter}` : 'Für andere Geräte im Netzwerk';
  }
  if (address.scope === 'LIVE_SERVER') {
    return address.url.startsWith('https://') ? 'Im Internet' : 'Über den weiteren Live-Server';
  }
  return 'Nur auf diesem Computer';
}

function actionButton(text, onclick) {
  const node = document.createElement('button');
  node.type = 'button';
  node.textContent = text;
  node.onclick = onclick;
  return node;
}

function resultAddressItem(address, networkCount) {
  const item = document.createElement('li');
  const scope = document.createElement('span');
  scope.className = 'scope';
  scope.textContent = addressLabel(address, networkCount);
  const link = document.createElement('a');
  link.href = address.url;
  link.target = '_blank';
  link.rel = 'noopener';
  link.textContent = address.url;
  item.append(scope, link);
  if (address.note) {
    // Warum die Adresse gerade nicht taugt, in den Worten der Bridge.
    const state = document.createElement('span');
    state.className = 'warn';
    state.textContent = address.note;
    item.append(state);
  }
  // localhost taugt nur auf diesem Rechner; ein Aushang damit führte ins Leere.
  if (address.scope === 'THIS_COMPUTER') return item;
  const actions = document.createElement('span');
  actions.className = 'actions';
  const copy = actionButton('Kopieren', async () => {
    copy.textContent = await copyText(address.url) ? 'Kopiert' : 'Nicht kopiert';
    setTimeout(() => { copy.textContent = 'Kopieren'; }, 2000);
  });
  actions.append(copy, actionButton('QR-Code', () => showQrCode(address.url)));
  item.append(actions);
  return item;
}

/**
 * #126: die Adressen zum Weitergeben, wie die Bridge sie ermittelt. Die Liste wird nur neu
 * aufgebaut, wenn sie sich ändert; sonst gingen Fokus und Rückmeldung jede Sekunde verloren.
 */
function showResultAddresses(view) {
  const value = view || {};
  const key = JSON.stringify(value);
  if (key === resultAddressesShown) return;
  resultAddressesShown = key;
  const addresses = Array.isArray(value.addresses) ? value.addresses : [];
  const networkCount = addresses.filter(address => address.scope === 'NETWORK').length;
  resultAddressCount = addresses.length;
  resultAddressList.replaceChildren(...addresses.map(address => resultAddressItem(address, networkCount)));
  const hints = Array.isArray(value.hints) ? value.hints : [];
  resultHints.replaceChildren(...hints.map(text => {
    const line = document.createElement('p');
    line.textContent = text;
    return line;
  }));
  resultHints.hidden = hints.length === 0;
  updateBrowserView();
}

/**
 * In die Zwischenablage. navigator.clipboard gibt es nur in einem sicheren Kontext, also über
 * localhost; aus dem Netzwerk über http hilft der ältere Weg über ein markiertes Textfeld. Bei
 * offenem QR-Dialog liegt es im Dialog, weil der Rest der Seite dann nicht bedienbar ist.
 */
async function copyText(text) {
  if (navigator.clipboard && window.isSecureContext) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch (error) {
      // weiter mit dem älteren Weg
    }
  }
  const field = document.createElement('textarea');
  field.value = text;
  field.readOnly = true;
  field.className = 'copy-buffer';
  (qrDialog.open ? qrDialog : document.body).append(field);
  field.select();
  let copied = false;
  try {
    copied = document.execCommand('copy');
  } catch (error) {
    copied = false;
  }
  field.remove();
  return copied;
}

/** Den QR-Code erzeugt die Bridge; die Seite holt ihn von dort und nirgends sonst. */
function qrSource(url) {
  return `/api/v1/qr?url=${encodeURIComponent(url)}`;
}

function qrMessage(text) {
  document.querySelector('#qr-message').textContent = text;
}

function showQrCode(url) {
  qrUrl = url;
  document.querySelector('#qr-image').src = qrSource(url);
  document.querySelector('#qr-url').textContent = url;
  qrMessage('');
  if (typeof qrDialog.showModal === 'function') qrDialog.showModal();
  else qrDialog.setAttribute('open', '');
}

function pictureName(url) {
  let host = 'adresse';
  try {
    host = new URL(url).host;
  } catch (error) {
    // Dateiname ohne Adresse
  }
  return `live-ergebnisse-${host.replace(/[^a-z0-9]+/gi, '-').replace(/^-+|-+$/g, '')}.png`;
}

/** Als PNG-Datei: das Bild der Bridge auf einer Zeichenfläche, ohne fremden Dienst. */
async function saveQrPicture(url) {
  const image = new Image();
  image.src = qrSource(url);
  await image.decode();
  const canvas = document.createElement('canvas');
  canvas.width = 1000;
  canvas.height = 1000;
  const context = canvas.getContext('2d');
  context.imageSmoothingEnabled = false;
  context.drawImage(image, 0, 0, canvas.width, canvas.height);
  const blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/png'));
  if (!blob) throw new Error('Das Bild ließ sich nicht erzeugen');
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download = pictureName(url);
  qrDialog.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(link.href), 10000);
}

/** Druckt nur den Aushang mit Überschrift, QR-Code und Adresse (siehe @media print). */
async function printQrCode(url) {
  document.querySelector('#print-url').textContent = url;
  const image = document.querySelector('#print-image');
  image.src = qrSource(url);
  try {
    await image.decode();
  } catch (error) {
    // Auch ohne geladenes Bild bleibt die Adresse auf dem Aushang.
  }
  window.print();
}

document.querySelector('#qr-close').onclick = () => qrDialog.close();
document.querySelector('#qr-copy').onclick = async () => {
  qrMessage(await copyText(qrUrl) ? 'Adresse kopiert.'
    : 'Kopieren nicht möglich. Bitte die Adresse markieren und kopieren.');
};
document.querySelector('#qr-save').onclick = () => {
  saveQrPicture(qrUrl).then(() => qrMessage('Bild gespeichert.'),
    error => qrMessage(`Nicht gespeichert: ${error.message}`));
};
document.querySelector('#qr-print').onclick = () => printQrCode(qrUrl);

/**
 * Die lokale Webansicht und die weiteren Live Server stehen in getrennten Abschnitten,
 * werden aber in ihrer ursprünglichen Reihenfolge serialisiert. Dadurch bleiben die
 * outputs.N-Indizes in der gespeicherten Konfiguration unverändert.
 */
function targetNodes() {
  return [...localTargets.children, ...targets.children]
    .sort((left, right) => Number(left.dataset.order) - Number(right.dataset.order));
}

function values() {
  const body = new URLSearchParams(new FormData(form));
  // Reine Bedienhilfe des Formulars; der bestehende POST-Vertrag kennt sie nicht.
  body.delete('sourceLocation');
  const nodes = targetNodes();
  body.set('targetCount', nodes.length);
  nodes.forEach((node, index) => node.querySelectorAll('[data-name]').forEach(input => {
    if (input.type !== 'checkbox' || input.checked) {
      body.set(`target.${index}.${input.dataset.name}`, input.type === 'checkbox' ? 'on' : input.value);
    }
  }));
  return body;
}

async function json(response) {
  let body;
  try {
    body = await response.json();
  } catch (error) {
    throw new Error(`Ungültige JSON-Antwort (${response.status})`);
  }
  if (!response.ok) throw new Error(body.error || `HTTP-Fehler ${response.status}`);
  return body;
}

async function load() {
  const [config, status] = await Promise.all([
    fetch('/api/v1/config').then(json),
    fetch('/api/v1/status').then(json)
  ]);
  showConfig(config);
  showStatus(status);
}

/**
 * #133: Nach dem Speichern eines Abschnitts zeigt nur dieser Abschnitt den gespeicherten Stand; offene
 * Eingaben in den anderen Abschnitten bleiben stehen. Beim Laden ist der Bereich „all“.
 */
function showConfig(config, scope = 'all') {
  const all = scope === 'all';
  for (const shown of all ? SCOPES : [scope]) {
    shownRevisions[shown] = config.revisions?.[shown];
    unsaved.delete(shown);
  }
  if (all || scope === 'source') {
    showSourceHost(config.sourceHost);
    form.elements.competitionTimeZone.value = config.competitionTimeZone || '';
    form.elements.sourceRecording.checked = config.sourceRecording === true;
    // Eine laufende Aufzeichnung bleibt sichtbar, auch wenn der Abschnitt sonst zugeklappt ist.
    if (config.sourceRecording === true) document.querySelector('#recording-settings').open = true;
  }
  if (all || scope === 'presentation') {
    for (const [name, checked] of Object.entries(config.presentation)) {
      if (name !== 'event') form.elements[name].checked = checked;
    }
  }
  if (all || scope === 'event') showOperatorEvent(config.presentation.event);
  if (!all && scope !== 'outputs') return;
  targets.replaceChildren();
  localTargets.replaceChildren();
  nextTargetOrder = 0;
  config.targets.forEach(value => addTarget(value, true));
  updateBrowserView();
}

/**
 * Fixed hints for updating and for a forgotten password, for the platform the bridge runs on
 * (#13). Nothing is fetched from the internet; an unknown platform shows nothing.
 */
const MAINTENANCE = {
  windows: [
    ['Aktualisieren: Startmenü „Sprecher-Web – aktualisieren“ oder ', 'winlaufen-web --upgrade', ''],
    ['Passwort vergessen? Startmenü „Sprecher-Web – Passwort ändern“ oder ',
      'winlaufen-web --reset-admin-password', ' (als Administrator)']
  ],
  linux: [
    ['Aktualisieren: ', 'sudo winlaufen-web --upgrade', ''],
    ['Passwort vergessen? ', 'sudo winlaufen-web --reset-admin-password', '']
  ]
};

function showMaintenance(platform) {
  const node = document.querySelector('#maintenance');
  const lines = MAINTENANCE[platform];
  if (!lines) {
    node.hidden = true;
    return;
  }
  node.replaceChildren(...lines.map(([before, command, after]) => {
    const line = document.createElement('p');
    const code = document.createElement('code');
    code.textContent = command;
    line.append(before, code, after);
    return line;
  }));
  node.hidden = false;
}

/**
 * #13: die Statusleiste unten. Ob es eine neuere Version gibt, weiß nur die Bridge; eine Prüfung,
 * die nicht möglich war, heißt nie „aktuell“. Neu gezeichnet wird nur bei einer Änderung.
 */
const updateDialog = document.querySelector('#update-dialog');
let updateShown = '';
let currentUpdate = null;
let currentSourceHealth = '';
let currentPlatform = '';

/**
 * #13, Weg B unter Windows: die feste Adresse, die der Installer für das Kommando einrichtet. Sie
 * trägt nichts; was installiert wird, bestimmt allein das Kommando.
 */
const UPGRADE_LINK = 'winlaufen-web-upgrade:';
/** So lange wartet die Seite auf das Setup, solange die Bridge nicht neu startet. */
const UPDATE_WAIT_MS = 5 * 60 * 1000;
/** Eine gestartete Aktualisierung: Version vorher, Startzeit, ob die Bridge inzwischen weg war. */
let updateRun = null;
let updateRunText = '';

function showUpdate(update, platform) {
  currentUpdate = update || null;
  currentPlatform = platform || '';
  const key = JSON.stringify(currentUpdate) + updateRunText;
  if (key === updateShown) return;
  updateShown = key;
  const status = document.querySelector('#update-status');
  const open = document.querySelector('#update-open');
  const state = currentUpdate ? currentUpdate.state : 'UNKNOWN';
  status.className = state === 'AVAILABLE' || updateRunText ? 'available' : 'muted';
  status.textContent = updateRunText ? updateRunText
    : state === 'AVAILABLE' ? `Neue Version verfügbar: ${currentUpdate.latest}`
    : state === 'CURRENT' ? 'aktuell'
    : state === 'FAILED' ? 'Ohne Internet keine Prüfung auf neue Versionen'
    : '';
  open.hidden = state !== 'AVAILABLE';
}

function setUpdateRunText(text) {
  updateRunText = text;
  updateShown = '';
  showUpdate(currentUpdate, currentPlatform);
}

/**
 * Das Ergebnis einer gestarteten Aktualisierung, allein aus dem Status: Ist die Bridge weg, läuft
 * das Setup. Kommt sie mit einer anderen Version zurück, lädt die Seite die neue Oberfläche. Kommt
 * sie mit derselben zurück oder war sie nach der Wartezeit nie weg, steht der Grund im Fenster am
 * Rechner (abgebrochen, Windows-Abfrage abgelehnt, Wettkampf läuft).
 */
function followUpdateRun(update) {
  if (!updateRun) return;
  if (!update) {
    updateRun.bridgeGone = true;
    setUpdateRunText('Aktualisierung läuft …');
    return;
  }
  if (update.installed && update.installed !== updateRun.from) {
    updateRun = null;
    location.reload();
    return;
  }
  if (updateRun.bridgeGone || Date.now() - updateRun.startedAt > UPDATE_WAIT_MS) {
    updateRun = null;
    setUpdateRunText('Nicht aktualisiert, Hinweis im Fenster am Rechner');
  }
}

/** Nur am Rechner selbst: von einem anderen Gerät aus lässt sich nichts aktualisieren. */
function onThisComputer() {
  return isLocalSourceHost(location.hostname);
}

/**
 * Wie die Aktualisierung hier ausgelöst wird. Unter Windows startet die Seite das vorhandene
 * Kommando über die vom Installer eingerichtete Adresse (Weg B, mit Windows-Abfrage); unter Linux
 * nennt sie den Befehl. Von einem anderen Gerät aus nur der Hinweis auf den Rechner.
 */
function showUpdateHow() {
  const how = document.querySelector('#update-how');
  const start = document.querySelector('#update-start');
  how.replaceChildren();
  start.hidden = true;
  const line = document.createElement('p');
  if (!onThisComputer()) {
    line.textContent = 'Aktualisieren Sie am Rechner mit Sprecher-Web.';
  } else if (currentPlatform === 'windows') {
    line.textContent = 'So aktualisieren Sie: Wählen Sie „Aktualisierung starten“. Der Browser fragt: '
      + '„Diese Website versucht, Sprecher-Web zu öffnen.“ Wählen Sie „Öffnen“. Danach fragt Windows nach '
      + 'der Berechtigung, und das Setup zeigt den Fortschritt; das Fenster nennt am Ende das Ergebnis. '
      + 'Geht das nicht, öffnen Sie im Startmenü „Sprecher-Web – aktualisieren“.';
    start.hidden = false;
    start.textContent = updateRun ? 'Erneut öffnen' : 'Aktualisierung starten';
  } else if (currentPlatform === 'linux') {
    const code = document.createElement('code');
    code.textContent = 'sudo winlaufen-web --upgrade';
    line.append('So aktualisieren Sie: Öffnen Sie auf diesem Rechner ein Terminal und führen Sie '
      + 'diesen Befehl aus; er fragt nach Ihrem Passwort und vor der Installation noch einmal nach. ',
      code, ' ');
    line.append(actionButton('Kopieren', async () => {
      updateMessage(await copyText('sudo winlaufen-web --upgrade') ? 'Befehl kopiert.' : 'Kopieren nicht möglich.');
    }));
  }
  how.append(line);
}

function updateMessage(text) {
  document.querySelector('#update-message').textContent = text;
}

/**
 * Nach der Bestätigung im Dialog: erst der Auftrag an die Bridge (angemeldet, nur an diesem
 * Rechner, eine Minute gültig), dann die feste Adresse des Kommandos. Das Kommando liest den
 * Auftrag aus dem Status und fragt deshalb nicht noch einmal; ohne Auftrag fragt es wie aus dem
 * Startmenü. „Erneut öffnen“ wiederholt beides, falls der Browser nicht gefragt hat.
 */
async function startUpdate() {
  const start = document.querySelector('#update-start');
  start.disabled = true;
  updateMessage('Starte …');
  try {
    await fetch('/api/v1/update/request', {
      method: 'POST',
      headers: {'Content-Type': 'application/x-www-form-urlencoded'},
      body: ''
    }).then(json);
  } catch (error) {
    updateMessage(`Nicht gestartet: ${error.message}`);
    start.disabled = false;
    return;
  }
  if (!updateRun) updateRun = {from: currentUpdate.installed, startedAt: Date.now(), bridgeGone: false};
  start.textContent = 'Erneut öffnen';
  start.disabled = false;
  updateMessage('Folgen Sie jetzt den Fragen am Rechner. Fragt der Browser nicht, wählen Sie „Erneut öffnen“.');
  setUpdateRunText('Aktualisierung gestartet …');
  location.href = UPGRADE_LINK;
}

function openUpdateDialog() {
  if (!currentUpdate) return;
  if (!updateRun && updateRunText) setUpdateRunText('');
  document.querySelector('#update-versions').textContent =
    `Installiert: ${currentUpdate.installed || 'unbekannt'} · Neu: ${currentUpdate.latest}`;
  document.querySelector('#update-competition').hidden = currentSourceHealth !== 'CONNECTED';
  showUpdateHow();
  updateMessage('');
  if (typeof updateDialog.showModal === 'function') updateDialog.showModal();
  else updateDialog.setAttribute('open', '');
}

document.querySelector('#update-open').onclick = openUpdateDialog;
document.querySelector('#update-start').onclick = startUpdate;
document.querySelector('#update-close').onclick = () => updateDialog.close();

function showStatus(status) {
  currentSourceHealth = status.sourceHealth;
  showUpdate(status.update, status.platform);
  const health = document.querySelector('#health');
  health.textContent = sourceHealthText(status.sourceHealth, status.clock);
  health.title = status.sourceHealth;
  health.className = stateClass(status.sourceHealth);
  document.querySelector('#clock').textContent = status.clock || '--:--:--';

  const sourceStatus = document.querySelector('#source-status');
  sourceStatus.textContent = sourceHealthText(status.sourceHealth, status.clock);
  sourceStatus.title = status.sourceHealth;
  sourceStatus.className = stateClass(status.sourceHealth);
  const protocolLabels = {UNKNOWN: 'Erkennung läuft', CURRENT: 'Aktuell', LEGACY: 'Legacy'};
  document.querySelector('#protocol-variant').textContent =
    `Protokoll: ${protocolLabels[status.protocolVariant] || protocolLabels.UNKNOWN}`;
  const protocolWarning = document.querySelector('#protocol-warning');
  protocolWarning.textContent = status.protocolWarning || '';
  protocolWarning.hidden = !status.protocolWarning;
  // The steps help without a connection and without a competition time: WinLaufen sends its clock
  // only with the Abwicklung window open and a time shown there (#115).
  document.querySelector('#source-help').hidden =
    status.sourceHealth === 'CONNECTED' && Boolean(status.clock);
  showMaintenance(status.platform);
  showSourceDiagnostics(status.sourceDiagnostics, status.sourceHealth);

  showResultAddresses(status.resultAddresses);
  showCompetitionTimeZone(status.competitionTimeZone);
  showConfigNotices(status.notices);
  showStartList(status.startList);
  followConfig(status.configRevisions);

  targetNodes().forEach(node => {
    const id = node.querySelector('[data-name=id]').value;
    const runtime = status.outputs.find(output => output.targetId === id);
    const output = node.querySelector('output');
    if (node.dataset.saved === 'false') {
      output.textContent = 'Nicht gespeichert';
      output.className = 'muted';
      return;
    }
    if (!runtime) {
      output.textContent = 'Gespeichert · Noch kein Status';
      output.className = 'muted';
      return;
    }
    const error = runtime.lastError ? ` · ${runtime.lastError}` : '';
    const ack = runtime.lastAckAt ? ` · letzte Bestätigung ${ageText(runtime.lastAckAt)}` : '';
    output.textContent = `${targetStateText(runtime.state)}${error}${ack}`;
    output.className = stateClass(runtime.state);
  });
}

/** „vor 12 s“, „vor 3 min“ — relativ zur Uhr dieses Browsers. */
function ageText(isoInstant) {
  const seconds = Math.max(0, Math.round((Date.now() - Date.parse(isoInstant)) / 1000));
  if (seconds < 120) return `vor ${seconds} s`;
  if (seconds < 7200) return `vor ${Math.round(seconds / 60)} min`;
  return `vor ${Math.round(seconds / 3600)} h`;
}

/**
 * Warum die Quelle in ihrem Zustand ist (#22), als eine Zeile unter dem Zustand. Verworfene
 * Daten stehen getrennt als Hinweis; der Zustand bleibt davon unberührt.
 */
function showSourceDiagnostics(diagnostics, health) {
  const line = document.querySelector('#source-diagnostics');
  const rejectedLine = document.querySelector('#source-rejected');
  const value = diagnostics || {};
  const parts = [];
  if (value.reason) parts.push(value.reason);
  if (value.lastDataAt) parts.push(`letzte Daten ${ageText(value.lastDataAt)}`);
  else if (health !== 'CONNECTED' && value.reason) parts.push('noch keine Daten');
  if (value.reconnects > 0) parts.push(`Wiederverbindungen: ${value.reconnects}`);
  line.textContent = parts.join(' · ');
  line.hidden = parts.length === 0;
  rejectedLine.textContent = value.rejectedLastMinute > 0
    ? `Ungültige Daten in der letzten Minute: ${value.rejectedLastMinute}` : '';
  rejectedLine.hidden = !(value.rejectedLastMinute > 0);
  showRecording(value);
}

/**
 * #26: Ob gerade aufgezeichnet wird und wohin. Ein Abbruch der Aufzeichnung steht als Warnung da;
 * die Verbindung zu WinLaufen bleibt davon unberührt.
 */
function showRecording(value) {
  const line = document.querySelector('#recording-status');
  const where = value.recordingDirectory ? `Ablage: ${value.recordingDirectory}` : '';
  if (value.recordingProblem) {
    line.textContent = [value.recordingProblem, where].filter(Boolean).join(' · ');
    line.className = 'warn';
  } else {
    line.textContent = [value.recording ? `Aufzeichnung läuft: ${value.recording}` : '', where]
      .filter(Boolean).join(' · ');
    line.className = 'hint';
  }
}

/**
 * Der aktuell geladene Startlistenbestand. Generation 0 heißt "noch keine importiert";
 * die Teilnehmerzahl ist dafür kein Kriterium, weil ein erfolgreicher Import nie leer ist.
 */
/**
 * Die Wettkampf-Zeitzone. Ohne Eintrag gilt der WinLaufen-Standard, und dann ist hier
 * nichts zu tun - deshalb steht das als schlichte Information da und nicht als Warnung.
 * Sichtbar bleibt sie trotzdem, damit ein Auslandseinsatz nachvollziehbar ist.
 */
function showCompetitionTimeZone(zone) {
  const node = document.querySelector('#competition-timezone');
  if (!zone || !zone.zone) {
    node.textContent = '';
    return;
  }
  const herkunft = zone.source === 'CONFIGURED' ? 'eingestellt' : 'Standard für WinLaufen';
  node.textContent = `Wettkampf-Zeitzone: ${zone.zone} · ${herkunft}`;
}

/**
 * Hinweise der Konfigurationsdatei, aktuell vor allem eine unbrauchbare
 * Wettkampf-Zeitzone. Der Fehler bricht den Start bewusst nicht ab, verschiebt aber
 * jede Zeitmessung um den Versatz zwischen gemeinter und ersatzweise verwendeter
 * Zone. Nur im Journal waere er fuer einen Veranstalter unsichtbar.
 */
function showConfigNotices(notices) {
  const node = document.querySelector('#config-notices');
  const lines = Array.isArray(notices) ? notices : [];
  node.textContent = lines.join(' ');
  node.hidden = lines.length === 0;
}

const SOURCE_NAMES = {IMPORT_CSV: 'Export (CSV/TXT)', IMPORT_XLSX: 'Export (XLSX)', IMPORT_WTK: 'Wettkampfdatei'};
const FIELD_NAMES = {startTime: 'Startzeit', course: 'Strecke', lastName: 'Name',
  firstName: 'Vorname', club: 'Verein', association: 'Verband', birthYear: 'Jahrgang',
  gender: 'Geschlecht', nation: 'Nation', teamName: 'Mannschaft', members: 'Mitglieder',
  heatStartTimes: 'Startzeiten der Heats'};

function localTime(iso) {
  const date = new Date(iso);
  return iso && !Number.isNaN(date.getTime()) ? date.toLocaleString('de-DE') : '';
}

/** #193: In der Konfiguration stehen nur die Einträge des Bedieners. */
let savedOperatorEvent = null;
let fileEvent = null;
function showOperatorEvent(event) {
  savedOperatorEvent = event || null;
  form.elements.eventTitle.value = (event && event.title) || '';
  form.elements.eventPlace.value = (event && event.place) || '';
  form.elements.eventDate.value = (event && event.date) || '';
  showEventShown();
}

/**
 * #133: Was jetzt über der Ergebnisanzeige steht, je Feld der gespeicherte Eintrag des Bedieners oder
 * sonst der Wert der Wettkampfdatei, wie die Bridge es auflöst. So sieht der Bediener ohne Knopf, dass
 * die Werte der Datei schon gelten.
 */
function showEventShown() {
  const pick = field => (savedOperatorEvent && savedOperatorEvent[field]) || (fileEvent && fileEvent[field]) || '';
  const values = [pick('date'), pick('place'), pick('title')].filter(Boolean);
  const own = Boolean(savedOperatorEvent && (savedOperatorEvent.title || savedOperatorEvent.place
    || savedOperatorEvent.date));
  // Werte kommen vom Server; textContent verhindert jede Auswertung als Markup.
  document.querySelector('#event-shown').textContent = values.length
    ? `Jetzt über der Ergebnisanzeige: ${values.join(' · ')}`
    : fileEvent ? 'Jetzt über der Ergebnisanzeige: nichts, die Wettkampfdatei nennt weder Titel noch Ort noch Datum'
      : 'Jetzt über der Ergebnisanzeige: nichts, es ist weder eine Wettkampfdatei importiert noch etwas eingetragen';
  // Nur eigene Einträge lassen sich entfernen; ohne Wettkampfdatei gäbe es danach nichts anzuzeigen.
  document.querySelector('#event-from-file').hidden = !(fileEvent && own);
}

/**
 * #229: Maßgeblich ist der gespeicherte Stand der Bridge, nicht der dieses Browsers. Je Abschnitt
 * merkt sich die Seite den Fingerabdruck dessen, was sie zeigt. Speichert jemand anderes einen
 * Abschnitt, auch ein Import, der die Einträge zur Veranstaltung leert, nennt der Status einen neuen
 * Fingerabdruck. Ohne eigene Eingaben übernimmt der Abschnitt dann den gespeicherten Stand; mit
 * eigenen Eingaben bleiben sie stehen, und der Abschnitt sagt, dass inzwischen gespeichert wurde.
 */
const SCOPES = ['source', 'outputs', 'presentation', 'event'];
const shownRevisions = {};
const unsaved = new Set();
let followingConfig = false;

function scopeNote(scope) {
  return document.querySelector(`button[data-scope="${scope}"]`)?.closest('section')?.querySelector('.save-message');
}

function markScopeUnsaved(scope) {
  unsaved.add(scope);
  const note = scopeNote(scope);
  if (!note || note.dataset.elsewhere) return;
  note.textContent = 'Nicht gespeichert';
  note.className = 'save-message warn';
}

async function showStoredSection(scope, text) {
  const config = await fetch('/api/v1/config').then(json);
  showConfig(config, scope);
  const note = scopeNote(scope);
  delete note.dataset.elsewhere;
  note.textContent = `${text} · ${timeOfDay(new Date())}`;
  note.className = 'save-message';
}

/** Die eigenen Eingaben bleiben; ab jetzt ersetzt „Speichern“ den neueren Stand bewusst. */
function showSavedElsewhere(scope, revision) {
  shownRevisions[scope] = revision;
  const note = scopeNote(scope);
  note.dataset.elsewhere = 'true';
  note.className = 'save-message warn';
  const take = document.createElement('button');
  take.type = 'button';
  take.className = 'neutral';
  take.textContent = 'Gespeicherten Stand zeigen';
  take.onclick = () => showStoredSection(scope, 'Gespeicherter Stand').catch(error => {
    note.textContent = `Laden fehlgeschlagen: ${error.message}`;
  });
  note.replaceChildren('Inzwischen an anderer Stelle gespeichert. „Speichern“ ersetzt das durch Ihre Eingaben. ', take);
}

async function followConfig(revisions) {
  if (!revisions || followingConfig) return;
  const changed = SCOPES.filter(scope => revisions[scope] !== shownRevisions[scope]);
  changed.filter(scope => unsaved.has(scope)).forEach(scope => showSavedElsewhere(scope, revisions[scope]));
  const clean = changed.filter(scope => !unsaved.has(scope));
  if (!clean.length) return;
  followingConfig = true;
  try {
    const config = await fetch('/api/v1/config').then(json);
    // Wer inzwischen tippt, behält seine Eingaben; der nächste Statusabruf meldet den Abschnitt.
    for (const scope of clean.filter(scope => !unsaved.has(scope))) {
      showConfig(config, scope);
      const note = scopeNote(scope);
      delete note.dataset.elsewhere;
      note.textContent = `An anderer Stelle gespeichert · ${timeOfDay(new Date())}`;
      note.className = 'save-message';
    }
  } catch (error) {
    // Der nächste Statusabruf versucht es wieder.
  } finally {
    followingConfig = false;
  }
}

/**
 * #193: Die Werte der Wettkampfdatei stehen als Platzhalter in den Feldern der Veranstaltung und
 * darunter mit Dateiname; so sieht der Bediener, was ein leeres Feld anzeigt.
 */
function showFileEvent(startList) {
  const file = startList && startList.competitionInfo;
  const event = (file && file.event) || {};
  fileEvent = file ? event : null;
  showEventShown();
  form.elements.eventTitle.placeholder = event.title || '';
  form.elements.eventPlace.placeholder = event.place || '';
  form.elements.eventDate.placeholder = event.date || '';
  const hint = document.querySelector('#event-file');
  const values = [event.date, event.place, event.title].filter(Boolean);
  hint.hidden = !values.length;
  // Dateiname und Werte kommen vom Server; textContent verhindert jede Auswertung als Markup.
  hint.textContent = values.length ? `Aus der Wettkampfdatei ${file.sourceLabel}: ${values.join(' · ')}` : '';
}
document.querySelector('#event-from-file').addEventListener('click', () => {
  form.elements.eventTitle.value = '';
  form.elements.eventPlace.value = '';
  form.elements.eventDate.value = '';
  unsaved.add('event');
  const note = document.querySelector('#event .save-message');
  delete note.dataset.elsewhere;
  note.textContent = 'Nicht gespeichert: Mit „Speichern“ gelten wieder die Werte der Wettkampfdatei.';
  note.className = 'save-message warn';
});

/**
 * #133: Wer in einem Abschnitt etwas ändert, sieht dort sofort „Nicht gespeichert“, bis er speichert.
 * Gilt für die Felder der Konfiguration und für die Häkchen der Heat-Freigabe; Dateiauswahl und
 * Passwort haben eigene Knöpfe und Meldungen.
 */
function markUnsaved(event) {
  const field = event.target;
  if (!(field instanceof HTMLInputElement || field instanceof HTMLSelectElement)) return;
  if (field.type === 'file' || field.type === 'password') return;
  const release = field.closest('#heat-release');
  if (!release && field.form !== form && !field.closest('#targets, #local-targets')) return;
  if (!release) {
    const scope = field.closest('section')?.querySelector('button[data-scope]')?.dataset.scope;
    if (scope) markScopeUnsaved(scope);
    return;
  }
  releaseUnsaved = true;
  const note = document.querySelector('#heat-release-message');
  if (note.dataset.elsewhere) return;
  note.textContent = 'Nicht gespeichert';
  note.className = 'warn';
}
document.addEventListener('input', markUnsaved);
document.addEventListener('change', markUnsaved);

/**
 * #199: Häkchen je Heat einer Startliste mit Heats. Durch Ergebnisse oder erfasste Startzeiten
 * freigegebene Heats sind angehakt und gesperrt; gespeichert wird nur die Wahl des Bedieners.
 * #229: Eine offene Wahl bleibt stehen, wenn der Status sich ändert; neue automatische Freigaben
 * kommen dazu. Ändert jemand anderes die Wahl des Bedieners, sagt der Abschnitt das, und erst ein
 * erneutes Speichern ersetzt sie. Eine neue Startliste verwirft eine offene Wahl hörbar.
 */
const heatRelease = document.querySelector('#heat-release');
const heatReleaseBoxes = document.querySelector('#heat-release-boxes');
const heatReleaseMessage = document.querySelector('#heat-release-message');
let releaseUnsaved = false;
let releaseShown = null;
let lastStartList = null;
function showHeatRelease(startList) {
  lastStartList = startList;
  const heats = startList && startList.generation && Array.isArray(startList.release?.manual) ? startList.heats : 0;
  heatRelease.hidden = !heats;
  if (!heats) {
    heatReleaseBoxes.dataset.signature = '';
    releaseShown = null;
    releaseUnsaved = false;
    return;
  }
  const release = startList.release;
  const signature = JSON.stringify([startList.generation, heats, release]);
  if (signature === heatReleaseBoxes.dataset.signature) return;
  // Dieselbe Startliste heißt derselbe Import; jede Freigabe, auch durch Ergebnisse, zählt die Generation hoch.
  const sameList = releaseShown && releaseShown.importedAt === (startList.importedAt || '');
  const changedElsewhere = sameList && JSON.stringify(releaseShown.manual) !== JSON.stringify(release.manual);
  const open = releaseUnsaved && sameList
    ? new Map([...heatReleaseBoxes.querySelectorAll('input')].map(box => [box.value, box.checked])) : null;
  if (releaseUnsaved && !sameList) {
    releaseUnsaved = false;
    delete heatReleaseMessage.dataset.elsewhere;
    heatReleaseMessage.textContent = 'Neue Startliste: Die offene Auswahl galt der vorigen und ist verworfen.';
    heatReleaseMessage.className = 'warn';
  }
  heatReleaseBoxes.dataset.signature = signature;
  releaseShown = {importedAt: startList.importedAt || '', manual: release.manual};
  heatReleaseBoxes.replaceChildren(...Array.from({length: heats}, (_, heat) => {
    const label = document.createElement('label');
    const box = document.createElement('input');
    box.type = 'checkbox';
    box.value = String(heat);
    const automatic = release.results.includes(heat) ? 'Ergebnisse liegen vor'
      : release.recorded.includes(heat) ? 'Startzeiten erfasst' : '';
    box.checked = Boolean(automatic) || release.manual.includes(heat);
    if (open && !automatic && open.has(box.value)) box.checked = open.get(box.value);
    box.dataset.manual = String(release.manual.includes(heat));
    box.disabled = Boolean(automatic);
    label.append(box, ` Heat ${heat + 1}` + (automatic ? ` (${automatic})` : ''));
    return label;
  }));
  if (open && changedElsewhere) showReleaseChangedElsewhere();
}
function showReleaseChangedElsewhere() {
  heatReleaseMessage.dataset.elsewhere = 'true';
  heatReleaseMessage.className = 'warn';
  const take = document.createElement('button');
  take.type = 'button';
  take.className = 'neutral';
  take.textContent = 'Gespeicherten Stand zeigen';
  take.onclick = () => {
    releaseUnsaved = false;
    delete heatReleaseMessage.dataset.elsewhere;
    heatReleaseMessage.textContent = `Gespeicherter Stand · ${timeOfDay(new Date())}`;
    heatReleaseMessage.className = '';
    heatReleaseBoxes.dataset.signature = '';
    showHeatRelease(lastStartList);
  };
  heatReleaseMessage.replaceChildren(
    'Die Freigabe wurde inzwischen an anderer Stelle geändert. „Freigabe speichern“ ersetzt sie durch Ihre Auswahl. ', take);
}
document.querySelector('#heat-release-save').addEventListener('click', async event => {
  const button = event.currentTarget;
  const message = heatReleaseMessage;
  // Ein gesperrtes Häkchen bleibt Teil der eigenen Freigabe, wenn es schon dazugehörte; sonst
  // nähme ein späterer Import ohne Ergebnisse oder erfasste Zeiten sie unbemerkt zurück.
  const heats = [...heatReleaseBoxes.querySelectorAll('input:checked')]
    .filter(box => !box.disabled || box.dataset.manual === 'true').map(box => box.value);
  const body = new URLSearchParams({heats: heats.join(',')});
  // #229: Startliste und Wahl des Bedieners, wie diese Seite sie zeigt.
  if (releaseShown) {
    body.set('importedAt', releaseShown.importedAt);
    body.set('manual', releaseShown.manual.join(','));
  }
  button.disabled = true;
  try {
    const response = await fetch('/api/v1/startlist/release', {
      method: 'POST',
      headers: {'Content-Type': 'application/x-www-form-urlencoded'},
      body
    });
    if (response.status === 409) {
      const startList = (await fetch('/api/v1/status').then(json)).startList;
      if (startList && (startList.importedAt || '') === releaseShown?.importedAt) {
        releaseShown = {importedAt: startList.importedAt || '', manual: startList.release.manual};
        showReleaseChangedElsewhere();
      } else {
        releaseUnsaved = false;
        heatReleaseBoxes.dataset.signature = '';
        showStartList(startList);
        delete message.dataset.elsewhere;
        message.textContent = 'Inzwischen wurde eine andere Startliste importiert. Bitte die Freigabe neu wählen.';
        message.className = 'warn';
      }
      return;
    }
    const result = await json(response);
    releaseUnsaved = false;
    delete message.dataset.elsewhere;
    message.textContent = `Freigabe gespeichert, Generation ${result.generation}`;
    message.className = 'ok';
    showStartList(result);
  } catch (error) {
    message.textContent = `Freigabe fehlgeschlagen: ${error.message}`;
    message.className = 'warn';
  } finally {
    button.disabled = false;
  }
});

function showStartList(startList) {
  const status = document.querySelector('#startlist-status');
  status.replaceChildren();
  status.removeAttribute('title');
  showFileEvent(startList);
  showChanges(startList);
  showHeatRelease(startList);
  if (!startList || !startList.generation) {
    status.className = 'startlist-summary empty';
    status.textContent = 'Keine Startliste importiert';
    return;
  }
  // #133: eine Zeile statt einer Liste; die Generation bleibt als Diagnose im Titel.
  status.className = 'startlist-summary';
  const imported = localTime(startList.importedAt);
  const parts = [
    startList.sourceLabel,
    SOURCE_NAMES[startList.source] || startList.source,
    `${startList.entryCount} Teilnehmer`,
    classesText(startList.classCount)
  ];
  // Dateiname und Quelle kommen vom Server; textContent verhindert jede Auswertung als Markup.
  status.textContent = parts.join(' · ');
  status.title = `Generation ${startList.generation}` + (imported ? `, importiert ${imported}` : '');
  const details = [];
  if (imported) details.push(`Importiert ${imported}`);
  const info = startList.competitionInfo;
  if (info && info.sourceLabel !== startList.sourceLabel) {
    details.push(`Ausschreibungsdaten aus ${info.sourceLabel} (${localTime(info.importedAt)})`);
  }
  if (details.length) {
    const line = document.createElement('small');
    line.textContent = details.join(' · ');
    status.append(line);
  }
}

// #158: Was der letzte Import gegenüber der vorigen Startliste geändert hat, nur zur Prüfung.
function changeText(change) {
  const where = `StNr ${change.bib} (${change.className})`;
  if (change.field === 'added') return `${where}: neu, ${change.after}`;
  if (change.field === 'removed') return `${where}: entfallen, ${change.before}`;
  return `${where}, ${FIELD_NAMES[change.field] || change.field}: „${change.before}“ → „${change.after}“`;
}

function showChanges(startList) {
  const node = document.querySelector('#startlist-changes');
  if (startList && startList.generation && !Array.isArray(startList.changes)) {
    return; // Importergebnis ohne Liste: die nächste Statusabfrage bringt sie.
  }
  const count = startList && startList.changeCount ? startList.changeCount : 0;
  const list = startList && Array.isArray(startList.changes) ? startList.changes : [];
  node.hidden = count === 0;
  node.querySelector('summary').textContent = (count === 1
    ? '1 Änderung gegenüber der vorigen Startliste'
    : `${count} Änderungen gegenüber der vorigen Startliste`)
    + (startList && startList.emptiedStartTimes
      ? `, davon ${startList.emptiedStartTimes} Startzeiten jetzt leer` : '');
  const items = list.map(change => {
    const item = document.createElement('li');
    item.textContent = changeText(change);
    return item;
  });
  if (count > list.length) {
    const more = document.createElement('li');
    more.textContent = `… und ${count - list.length} weitere`;
    items.push(more);
  }
  node.querySelector('ul').replaceChildren(...items);
}

const startListFile = document.querySelector('#startlist-file');
const startListMessage = document.querySelector('#startlist-message');

document.querySelector('#startlist-import').onclick = async () => {
  const button = document.querySelector('#startlist-import');
  const file = startListFile.files[0];
  if (!file) {
    startListMessage.textContent = 'Bitte zuerst eine Startlistendatei auswählen.';
    startListMessage.className = 'warn';
    return;
  }
  button.disabled = true;
  startListMessage.textContent = 'Importiere …';
  startListMessage.className = '';
  try {
    // Der Dateiname steht in der Query, der Dateiinhalt roh im Body. application/octet-stream
    // ist kein einfacher CORS-Inhaltstyp und ergänzt damit die Origin-Prüfung des Servers.
    const result = await fetch(`/api/v1/startlist?name=${encodeURIComponent(file.name)}`, {
      method: 'POST',
      headers: {'Content-Type': 'application/octet-stream'},
      body: file
    }).then(json);
    startListMessage.textContent = `Startliste erfolgreich importiert: ${result.entryCount} `
      + `Teilnehmer, ${result.classCount} Klassen, Generation ${result.generation}`
      + (result.encoding ? `, gelesen als ${result.encoding}` : '')
      + (result.changeCount ? `. Änderungen gegenüber der vorigen Startliste: ${result.changeCount}` : '')
      + (Array.isArray(result.notes) && result.notes.length ? `. ${result.notes.join(' ')}` : '');
    startListMessage.className = result.emptiedStartTimes ? 'warn' : 'ok';
    if (result.emptiedStartTimes) {
      startListMessage.textContent += `. Achtung: ${result.emptiedStartTimes} Startzeiten sind jetzt `
        + 'leer, die vorher gesetzt waren. Beim Jagdstart in WinLaufen zuerst die Startliste anzeigen '
        + 'und dann neu exportieren, oder die Wettkampfdatei importieren.';
    }
    startListFile.value = '';
    showStartList(result);
  } catch (error) {
    startListMessage.textContent = `Import fehlgeschlagen: ${error.message}`;
    startListMessage.className = 'warn';
  } finally {
    button.disabled = false;
  }
};

// #166: Neuer Wettkampf. Ohne Datei ein leerer Body ohne Namen; mit Datei wie beim Import der Name
// in der Query und der Inhalt roh im Body. Die Bridge prüft die Datei, bevor sie etwas löscht.
const competitionConfirm = document.querySelector('#competition-confirm');
const competitionOpen = document.querySelector('#competition-open');
const competitionFile = document.querySelector('#competition-file');
const competitionMessage = document.querySelector('#competition-message');
const competitionResult = document.querySelector('#competition-result');

// #133, UI-Standard: der zweite Schritt steht in derselben Kachel, nicht in einem eigenen Fenster.
function closeCompetitionConfirm() {
  competitionConfirm.hidden = true;
  competitionOpen.hidden = false;
}
competitionOpen.onclick = () => {
  competitionFile.value = '';
  competitionMessage.textContent = '';
  competitionMessage.className = 'hint';
  competitionResult.textContent = '';
  competitionOpen.hidden = true;
  competitionConfirm.hidden = false;
  document.querySelector('#competition-start').focus();
};
document.querySelector('#competition-close').onclick = closeCompetitionConfirm;

function classesText(count) {
  return count === 1 ? '1 Klasse' : `${count} Klassen`;
}

document.querySelector('#competition-start').onclick = async () => {
  const button = document.querySelector('#competition-start');
  const file = competitionFile.files[0];
  button.disabled = true;
  competitionMessage.textContent = 'Beginne neuen Wettkampf …';
  competitionMessage.className = 'hint';
  try {
    const query = file ? `?name=${encodeURIComponent(file.name)}` : '';
    const result = await fetch(`/api/v1/competition/new${query}`, {
      method: 'POST',
      headers: {'Content-Type': 'application/octet-stream'},
      body: file || new Blob([])
    }).then(json);
    competitionResult.textContent = result.generation
      ? `Neuer Wettkampf begonnen. Startliste importiert: ${result.entryCount} Teilnehmer, `
        + `${classesText(result.classCount)}.`
        + (Array.isArray(result.notes) && result.notes.length ? ` ${result.notes.join(' ')}` : '')
      : 'Neuer Wettkampf begonnen. Ergebnisse und Startliste sind gelöscht.';
    competitionResult.className = 'ok';
    showStartList(result);
    closeCompetitionConfirm();
  } catch (error) {
    competitionMessage.textContent = `Nicht ausgeführt: ${error.message}. Der bisherige Wettkampf `
      + 'und die Startliste bleiben unverändert.';
    competitionMessage.className = 'warn';
  } finally {
    button.disabled = false;
  }
};

const passwordFields = ['#password-old', '#password-new', '#password-repeat']
  .map(selector => document.querySelector(selector));
const passwordMessage = document.querySelector('#password-message');

document.querySelector('#password-change').onclick = async () => {
  const [oldPassword, newPassword, newPasswordRepeat] = passwordFields.map(field => field.value);
  if (!oldPassword || !newPassword) {
    passwordMessage.textContent = 'Bitte das bisherige und das neue Passwort eingeben.';
    passwordMessage.className = 'warn';
    return;
  }
  if (newPassword !== newPasswordRepeat) {
    passwordMessage.textContent = 'Die beiden neuen Passwörter stimmen nicht überein.';
    passwordMessage.className = 'warn';
    return;
  }
  const button = document.querySelector('#password-change');
  button.disabled = true;
  passwordMessage.textContent = 'Ändere …';
  passwordMessage.className = '';
  try {
    const result = await fetch('/api/v1/password', {
      method: 'POST',
      headers: {'Content-Type': 'application/x-www-form-urlencoded'},
      body: new URLSearchParams({oldPassword, newPassword, newPasswordRepeat})
    }).then(json);
    passwordMessage.textContent = ['Passwort geändert. Beim nächsten Speichern fragt der Browser nach '
      + 'dem neuen Passwort.', ...(result.notes || [])].join(' ');
    passwordMessage.className = 'ok';
    passwordFields.forEach(field => { field.value = ''; });
  } catch (error) {
    passwordMessage.textContent = `Nicht geändert: ${error.message}`;
    passwordMessage.className = 'warn';
  } finally {
    button.disabled = false;
  }
};

document.querySelector('#add').onclick =
  () => addTarget({type: 'SELFHOST', channelId: DEFAULT_CHANNEL, enabled: true});

/**
 * #133: Jeder Abschnitt speichert für sich. Der Knopf nennt seinen Bereich (data-scope); der Server
 * übernimmt nur dessen Felder und lässt alles andere, wie es gespeichert ist. Geprüft werden nur die
 * Felder dieses Abschnitts, deshalb tragen alle Speichern-Knöpfe formnovalidate.
 */
const SAVED_TEXT = {source: 'Gespeichert', outputs: 'Übertragungsziele gespeichert',
  presentation: 'Gespeichert, gilt sofort', event: 'Gespeichert, gilt sofort'};
form.onsubmit = async event => {
  event.preventDefault();
  const submitter = event.submitter;
  const scope = submitter?.dataset.scope || 'all';
  const outputsOnly = scope === 'outputs';
  const sectionMessage = submitter?.closest('section')?.querySelector('.save-message') || message;
  if (outputsOnly && targetNodes().some(node =>
    [...node.querySelectorAll('input, select')].some(input => !input.reportValidity()))) return;
  if (scope === 'source' && !hostInput.reportValidity()) return;
  if (scope === 'event' && ['eventTitle', 'eventPlace', 'eventDate']
    .some(name => !form.elements[name].reportValidity())) return;
  const body = values();
  body.set('scope', scope);
  // #229: der Fingerabdruck des gezeigten Abschnitts; ist er nicht mehr aktuell, lehnt die Bridge ab.
  if (shownRevisions[scope]) body.set('revision', shownRevisions[scope]);
  const buttons = document.querySelectorAll('button[type="submit"][data-scope]');
  buttons.forEach(button => { button.disabled = true; });
  sectionMessage.textContent = 'Speichere …';
  let persisted = false;
  try {
    const response = await fetch('/api/v1/config', {
      method: 'POST',
      headers: {'Content-Type': 'application/x-www-form-urlencoded'},
      body
    });
    if (response.status === 409) {
      showSavedElsewhere(scope, (await fetch('/api/v1/config').then(json)).revisions[scope]);
      return;
    }
    const savedConfig = await json(response);
    persisted = true;
    delete sectionMessage.dataset.elsewhere;
    sectionMessage.textContent = `${SAVED_TEXT[scope] || 'Gespeichert'} · ${timeOfDay(new Date())}`;
    sectionMessage.className = 'save-message';
    showConfig(savedConfig, scope);
    showSourceConfigWarning();
    showStatus(await fetch('/api/v1/status').then(json));
  } catch (error) {
    sectionMessage.textContent = persisted
      ? `Gespeichert; Aktualisieren der Anzeige fehlgeschlagen: ${error.message}`
      : `Speichern fehlgeschlagen: ${error.message}`;
  } finally {
    buttons.forEach(button => { button.disabled = false; });
  }
};

load().catch(error => { message.textContent = `Initialisierung fehlgeschlagen: ${error.message}`; });
/**
 * Verbindung dieser Seite zur Bridge selbst. Ein einzelner Aussetzer bleibt still;
 * erst nach STATUS_FAILURES_BEFORE_NOTICE Fehlschlägen in Folge zeigt die Seite,
 * seit wann sie die Bridge nicht erreicht, und meldet alle Zustände als unbekannt.
 * Der zuletzt gesehene Wert, etwa "Verbunden", würde sonst stehen bleiben.
 */
const STATUS_INTERVAL_MS = 1000;
const STATUS_TIMEOUT_MS = 2000;
const STATUS_FAILURES_BEFORE_NOTICE = 3;
const UNKNOWN_TEXT = 'Unbekannt – Bridge nicht erreichbar';
let statusFailures = 0;
let lastStatusAt = new Date();

function timeOfDay(date) {
  return date.toLocaleTimeString('de-DE', {hour: '2-digit', minute: '2-digit', second: '2-digit'});
}

function showBridgeReachable() {
  statusFailures = 0;
  lastStatusAt = new Date();
  document.querySelector('#control-link').hidden = true;
}

function showBridgeUnreachable() {
  const notice = document.querySelector('#control-link');
  notice.textContent = `Keine Verbindung zur Bridge seit ${timeOfDay(lastStatusAt)}`;
  notice.hidden = false;
  for (const node of [document.querySelector('#health'), document.querySelector('#source-status')]) {
    node.textContent = UNKNOWN_TEXT;
    node.title = '';
    node.className = 'warn';
  }
  document.querySelector('#clock').textContent = '--:--:--';
  document.querySelector('#source-help').hidden = true;
  document.querySelector('#source-diagnostics').hidden = true;
  document.querySelector('#source-rejected').hidden = true;
  targetNodes().forEach(node => {
    if (node.dataset.saved === 'false') return;
    const output = node.querySelector('output');
    output.textContent = UNKNOWN_TEXT;
    output.className = 'warn';
  });
}

/**
 * Ein Abruf nach dem anderen, jeder mit Zeitgrenze: Ein hängender Abruf bei
 * unterbrochenem Netz zählt so ebenfalls als Fehlschlag, statt nie zu enden.
 */
async function pollStatus() {
  const abort = new AbortController();
  const timer = setTimeout(() => abort.abort(), STATUS_TIMEOUT_MS);
  try {
    const status = await fetch('/api/v1/status', {signal: abort.signal}).then(json);
    showBridgeReachable();
    showStatus(status);
    followUpdateRun(status.update);
  } catch (error) {
    statusFailures += 1;
    if (statusFailures >= STATUS_FAILURES_BEFORE_NOTICE) {
      showBridgeUnreachable();
      followUpdateRun(null);
    }
  } finally {
    clearTimeout(timer);
    setTimeout(pollStatus, STATUS_INTERVAL_MS);
  }
}

setTimeout(pollStatus, STATUS_INTERVAL_MS);

// Umschalter Hell/Dunkel: nur data-mode am html-Element, gespeichert je Browser unter rp-mode.
// Die Schaltfläche nennt den Zielmodus.
function rpToggleMode() {
  var el = document.documentElement;
  var next = el.getAttribute('data-mode') === 'light' ? 'dark' : 'light';
  el.setAttribute('data-mode', next);
  try { localStorage.setItem('rp-mode', next); } catch (e) {}
  showModeToggle();
}
function showModeToggle() {
  document.querySelector('#mode-toggle').textContent =
    document.documentElement.getAttribute('data-mode') === 'dark' ? 'Hell' : 'Dunkel';
}
document.querySelector('#mode-toggle').addEventListener('click', rpToggleMode);
showModeToggle();

// Vorschläge für die Wettkampf-Zeitzone aus dem Browser. Maßgeblich ist die Prüfung der
// Bridge beim Speichern; fehlt die Liste im Browser, bleibt das Feld frei beschreibbar.
try {
  document.querySelector('#timezones').replaceChildren(
    ...Intl.supportedValuesOf('timeZone').map(zone => new Option(zone)));
} catch (e) {}
