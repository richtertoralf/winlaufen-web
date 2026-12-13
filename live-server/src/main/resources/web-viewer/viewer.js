// Zustand der WinLaufen-Quelle als Wort; derselbe Text in Bridge Control und Web View
// (PRODUCT_SPEC, Verbindungszustand). Der Maschinenwert steht im Tooltip. Ein unbekannter
// Zustand wird roh gezeigt, statt ihn zu verschlucken.
const SOURCE_HEALTH_TEXT = {
  CONNECTED: 'Daten aktuell',
  STALE: 'Keine aktuellen Daten',
  DISCONNECTED: 'Keine Verbindung'
};

// #115: "Verbunden" means a working connection to WinLaufen; "Daten aktuell" additionally needs
// the running competition time. Without a clock the connection is still shown as connected.
function sourceHealthText(state, clock) {
  if (state === 'CONNECTED' && !clock) return 'Verbunden';
  return SOURCE_HEALTH_TEXT[state] || state;
}

let state = null;
let display = null;
let liveClassIndex = null;
let resultsClassIndex = null;
// #189: die in Ergebnisse gewaehlte Runde (roundOrHeat); null heisst die zuletzt gelieferte.
let resultsRound = null;
// #203: der im DSV-Sprint gewaehlte Heat (1, 2, …); null heisst Prolog, die Tabelle wie geliefert.
let resultsHeat = null;
let renderedClasses = null;
let publicationRevision = -1;
const health = document.querySelector('#health');
const clock = document.querySelector('#clock');
const clockBox = document.querySelector('#clock-box');
const select = document.querySelector('#class-select');
const publicMessage = document.querySelector('#public-message');
const statusButton = document.querySelector('#status-button');
const statusPanel = document.querySelector('#status-panel');
const statusSource = document.querySelector('#status-source');
const statusLink = document.querySelector('#status-link');
const statusClock = document.querySelector('#status-clock');
const statusBar = document.querySelector('#status-bar');

// Zustand der Verbindung dieses Browsers zum Live Server. Er ist nicht der Zustand der
// WinLaufen-Quelle (state.health) und nicht der Zustand Bridge -> Live Server. CONNECTED darf
// nur erscheinen, solange diese Seite tatsaechlich Live-Daten empfaengt.
let linkLive = false;
let socket = null;
let linkTimer = null;
let reconnectAttempt = 0;
let reconnectTimer = null;

// Der Live Server sendet Browsern alle 2 s ein Lebenszeichen; drei ausgefallene davon gelten
// als Verbindungsverlust. Der Wert liegt bewusst ueber dem 4-s-Stale-Fenster der Quelle, damit
// eine ruhende Veranstaltung nicht faelschlich als Verbindungsverlust erscheint.
const LINK_TIMEOUT_MILLIS = 6000;
// Wartezeiten wie beim Output-Reconnect der Bridge: sofort, 2 s, 5 s, danach 10 s.
const RECONNECT_DELAYS_MILLIS = [0, 2000, 5000, 10000];

document.querySelectorAll('.tabs button').forEach(button => button.addEventListener('click', () => {
  document.querySelectorAll('.tabs button').forEach(item => {
    const active = item === button;
    item.classList.toggle('active', active);
    if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current');
  });
  document.querySelectorAll('.view').forEach(item => item.classList.toggle('active', item.id === button.dataset.view));
  // Eine verborgene Tabelle laesst sich nicht vermessen; sichtbar geworden, waehlt sie ihre Spalten.
  updateStickyOffsets();
  layoutTable(document.querySelector(`#${button.dataset.view} .table-wrap`));
  showCurrentFinish(true);
}));
select.addEventListener('change', () => { resultsClassIndex = Number(select.value); renderResults(); });
const roundSelect = document.querySelector('#round-select');
roundSelect.addEventListener('change', () => {
  // #203: Im DSV-Sprint waehlt dieselbe Auswahl den Heat ("H1", …) oder den Prolog ("").
  if (roundSelect.dataset.mode === 'heats') resultsHeat = roundSelect.value ? Number(roundSelect.value.slice(1)) : null;
  else resultsRound = Number(roundSelect.value);
  renderResults();
});

// Technische Einzelheiten nur auf Antippen (#188): das Statussymbol oeffnet und schliesst die Tafel,
// Escape und ein Tippen daneben schliessen sie.
function setPanel(open) {
  statusPanel.hidden = !open;
  statusButton.setAttribute('aria-expanded', String(open));
}
statusButton.addEventListener('click', event => { event.stopPropagation(); setPanel(statusPanel.hidden); });
statusPanel.addEventListener('click', event => event.stopPropagation());
document.addEventListener('click', () => setPanel(false));
document.addEventListener('keydown', event => {
  if (event.key !== 'Escape') return;
  // Escape schliesst zuerst die Tafel, danach holt es die Bedienelemente zurueck (#133).
  if (!statusPanel.hidden) setPanel(false); else if (document.documentElement.classList.contains('reduced')) setReduced(false);
});

// Reduzierte Darstellung (#133), etwa fuer einen Bildschirm fuer Zuschauer: Titel, Reiter, Fusszeile und
// Bedienelemente treten zurueck, Veranstaltung, Klasse, Runde und Tabelle bleiben. Nur eine Klasse am
// html-Element; dieselbe Schaltflaeche oder Escape stellt die normale Ansicht wieder her.
const reduceToggle = document.querySelector('#reduce-toggle');
function setReduced(on) {
  document.documentElement.classList.toggle('reduced', on);
  try { localStorage.setItem('sw-reduced', on ? '1' : '0'); } catch (e) {}
  showReduceToggle();
  updateStickyOffsets();
  layoutTable(document.querySelector('.view.active .table-wrap'));
}
function showReduceToggle() {
  const on = document.documentElement.classList.contains('reduced');
  const label = on ? 'Bedienelemente einblenden' : 'Bedienelemente ausblenden';
  reduceToggle.setAttribute('aria-pressed', String(on));
  reduceToggle.setAttribute('aria-label', label);
  reduceToggle.title = label;
}
reduceToggle.addEventListener('click', () => setReduced(!document.documentElement.classList.contains('reduced')));
showReduceToggle();

function receive(message) {
  noteTraffic();
  // Ein Lebenszeichen traegt bewusst keinen Zustand und darf keine Tabelle anfassen.
  if (message.type === 'heartbeat') return;
  // Die Startliste ist eine eigene Nachricht mit eigener Revision. Sie kommt beim Verbinden und
  // nach einem Import, nicht mit jedem Uhrtelegramm, und ruehrt die Ergebnisansichten nicht an.
  if (message.type === 'startlist') { receiveStartList(message); return; }
  if (message.publicationRevision < publicationRevision) return;
  publicationRevision = message.publicationRevision;
  const hadState = state !== null;
  const previousDisplay = JSON.stringify(display);
  state = message.state;
  display = message.presentation;
  // Nur eine wirklich geaenderte Darstellungsauswahl baut die Startliste neu auf; ein
  // Uhrtelegramm darf ihre Tabelle nicht jede Sekunde neu zeichnen.
  if (JSON.stringify(display) !== previousDisplay) {
    renderEvent();
    if (startListClasses.length) renderStartList();
  }
  // LIVE follows the class of the newest result snapshot, exactly as WinLaufen transmitted it.
  // currentFinish carries the class index of the most recent result telegram.
  if (state.currentFinish) liveClassIndex = state.currentFinish.classIndex;
  // #189: Ohne eigene Wahl folgt die Startliste dem zuletzt gemeldeten Heat.
  if (startListHeats.length && startListHeat === null && shownHeat() !== renderedStartListHeat) renderStartList();
  renderChrome();
  if (message.type === 'snapshot' || !hadState) renderTables();
}
function render() { renderChrome(); renderTables(); }
function renderChrome() {
  // Ohne funktionierende Verbindung ist die zuletzt gemeldete Quellenlage keine Aussage mehr
  // ueber das Jetzt; dann gilt allein der Zustand dieser Verbindung.
  const shown = linkLive && state ? state.health : 'DISCONNECTED';
  // Das Symbol zeigt den Zustand in Farbe und Form. Das Wort lesen Bildschirmleser, und die
  // Tafel zeigt es auf Antippen (#188).
  health.textContent = sourceHealthText(shown, state?.clock);
  health.title = shown;
  health.className = `pill ${shown.toLowerCase()}`;
  statusButton.setAttribute('aria-label', `Verbindung: ${health.textContent}`);
  statusSource.textContent = health.textContent;
  // Zuschauer kennen keinen Live Server: Die Texte sagen, was die Stoerung fuer die Ergebnisse
  // bedeutet (#133, PRODUCT_SPEC §13).
  statusLink.textContent = linkLive ? 'verbunden' : 'Keine Verbindung, es wird automatisch neu verbunden';
  // Ohne Wettkampfzeit zeigt die Kopfzeile keine Uhr; die Tafel sagt es ohne Stoerungston, gleich fuer WinLaufen
  // und WinSpringen, das nie eine Uhr sendet (#133).
  clockBox.hidden = !state?.clock;
  clock.textContent = state?.clock || '';
  statusClock.textContent = state?.clock ? 'aus WinLaufen, keine Uhr dieses Geräts' : 'nicht geliefert';
  // Die letzten Ergebnisse bleiben lesbar, werden aber sichtbar als nicht aktuell markiert.
  document.body.classList.toggle('link-lost', !linkLive);
  // Eine Stoerung bleibt eindeutig: zum Symbol kommt eine einzeilige Leiste. Die Meldung zum
  // Live Server erscheint nur, wenn diese Verbindung fehlt; sonst spricht die WinLaufen-Quelle.
  const notice = !linkLive ? 'Keine Verbindung · Ergebnisse nicht aktuell, es wird neu verbunden'
    : shown !== 'CONNECTED' ? `WinLaufen: ${health.textContent}` : '';
  statusBar.textContent = notice;
  statusBar.hidden = !notice;
  updateStickyOffsets();
  const visible = Boolean(display?.showPublicMessages) && Boolean(state?.message);
  publicMessage.hidden = !visible;
  publicMessage.textContent = visible ? `Hinweis: ${state.message}` : '';
}

function setLink(live) {
  linkLive = live;
  renderChrome();
}

/** Jede empfangene Nachricht ist der Beweis, dass die Verbindung noch traegt. */
function noteTraffic() {
  clearTimeout(linkTimer);
  linkTimer = setTimeout(linkTimedOut, LINK_TIMEOUT_MILLIS);
  if (!linkLive) setLink(true);
}

/**
 * Eine tote TCP-Verbindung meldet sich nie von selbst: nach einem Reboot des Live-Server-Rechners
 * bleibt der Socket im Browser offen, ohne dass je wieder Daten kommen. Deshalb entscheidet das
 * ausbleibende Lebenszeichen, nicht onclose allein.
 */
function linkTimedOut() {
  setLink(false);
  if (socket) socket.close();
}
function displayRoundOrHeat(rawRoundOrHeat) { return rawRoundOrHeat + 1; }
// #200: "Heat" heisst eine Runde bei den Wettkampfarten mit Heats, wie WinLaufen sie selbst
// mitliefert; sonst bleibt die neutrale Bezeichnung, auch bei einer stehengebliebenen Startliste.
const HEAT_COMPETITIONS = new Set(['Techniksprint', 'Alpine Fahrformen', 'Target Sprint']);
// #207: Im Standardwettkampf, auch bei Staffel und mehreren Zeitnahmen, ist der Abschnitt die
// Position der Zeitnahme; WinLaufen nennt sie selbst "Runde".
// #225: Im Sprungwettkampf von WinSpringen ist der Abschnitt der Durchgang.
function roundLabel() {
  const type = state?.competition?.type?.trim();
  if (HEAT_COMPETITIONS.has(type)) return 'Heat';
  if (type === 'Sprungwettkampf') return 'Durchgang';
  return type === 'Standardwettkampf' ? 'Runde' : 'Runde/Durchgang';
}
// #250: Der NK-Laufwettkampf hat einen einzigen Abschnitt; WinSpringen liefert dazu die Runde
// des letzten Sprungdurchgangs mit. LIVE nennt dort deshalb keinen Abschnitt.
function liveRoundText() {
  if (!state.competition || state.competition.type?.trim() === 'NK-Laufwettkampf') return '';
  return ` · ${roundLabel()} ${displayRoundOrHeat(state.competition.roundOrHeat)}`;
}
function renderTables() {
  const classes = state.competition?.classes || [];
  // Ein Uhrtelegramm laesst die Klassenliste unveraendert. Die Auswahl wird deshalb nur
  // neu aufgebaut, wenn sich die angebotenen Klassen wirklich geaendert haben; ein
  // Neuaufbau bei jedem Snapshot wuerde eine gerade offene Auswahl zerstoeren.
  const signature = JSON.stringify(classes.map(item => [item.index, item.name]));
  if (signature !== renderedClasses) {
    renderedClasses = signature;
    const previous = resultsClassIndex;
    select.replaceChildren(...classes.map(item => new Option(item.name, item.index)));
    if (previous !== null && classes.some(item => item.index === previous)) resultsClassIndex = previous;
    else if (resultsClassIndex === null && classes.length) resultsClassIndex = classes[0].index;
    if (resultsClassIndex !== null) select.value = resultsClassIndex;
  }
  const live = classes.find(item => item.index === liveClassIndex);
  const round = liveRoundText();
  document.querySelector('#live-context').textContent = live ? `${live.name}${round}` : 'Noch keine aktuellen Ergebnisse von WinLaufen.';
  updateStickyOffsets();
  snapshotTable(document.querySelector('#live-table'), live, currentRow(live), 'Noch keine aktuellen Ergebnisse von WinLaufen.');
  showCurrentFinish(false);
  renderResults();
}

// LIVE folgt WinLaufen auch im Bild (#188): Ein neuer Einlauf und das Oeffnen von LIVE holen die
// Zeile des aktuellen Sportlers in die Mitte des sichtbaren Bereichs. Ergebnisse und Startliste
// bleiben, wo der Betrachter sie hingescrollt hat.
let shownFinish = null;
function showCurrentFinish(opened) {
  const view = document.querySelector('#live');
  const row = view.querySelector('tbody tr.current');
  const finish = state?.currentFinish;
  const key = finish ? `${finish.classIndex}|${finish.snapshotRevision}|${finish.rowIndex}` : null;
  if (!view.classList.contains('active') || !row || (!opened && key === shownFinish)) return;
  shownFinish = key;
  // Kopfzeile, Reiter, Klassenzeile, Spaltenkoepfe und der Fuehrende bleiben oben stehen und
  // verdecken diesen Teil des Bildschirms.
  const leader = view.querySelector('tbody tr:first-child');
  const covered = headerCover() + ['#event', '.tabs', '#live .context', '#live thead']
    .reduce((sum, selector) => sum + document.querySelector(selector).getBoundingClientRect().height, 0)
    + (leader && leader !== row ? leader.getBoundingClientRect().height : 0);
  // Unten bleibt die Fusszeile stehen.
  const bottom = window.innerHeight - document.querySelector('footer.version').getBoundingClientRect().height;
  const box = row.getBoundingClientRect();
  if (box.top >= covered && box.bottom <= bottom) return;
  window.scrollBy(0, box.top - covered - Math.max(0, (bottom - covered - box.height) / 2));
}
function currentRow(item) {
  const finish = state.currentFinish;
  return item?.snapshot && finish && finish.classIndex === item.index && finish.snapshotRevision === item.snapshot.revision ? finish.rowIndex : -1;
}
/**
 * Ergebnisse einer Klasse. Liegen mehrere Runden vor (#189: Heats, Staffellaeufer, Zeitnahmen),
 * waehlt der Betrachter eine aus den gelieferten; seine Wahl bleibt bei neuen Ergebnissen. Ohne Wahl
 * oder wenn die gewaehlte Runde in dieser Klasse fehlt, gilt die zuletzt gelieferte Tabelle.
 */
function renderResults() {
  const item = state?.competition?.classes.find(value => value.index === resultsClassIndex);
  const heats = groupHeats(item?.snapshot);
  if (heats.length) { renderGroupHeats(item, heats); return; }
  const rounds = item?.rounds || [];
  const shown = (resultsRound !== null && rounds.find(round => round.roundOrHeat === resultsRound)) || item?.snapshot;
  const picker = roundSelect.parentElement;
  picker.hidden = rounds.length < 2;
  if (!picker.hidden) {
    document.querySelector('#round-label').textContent = roundLabel();
    // Nur eine wirklich geaenderte Auswahl wird neu aufgebaut; sonst schloesse jedes Ergebnis sie.
    const signature = JSON.stringify([roundLabel(), rounds.map(round => round.roundOrHeat)]);
    if (signature !== roundSelect.dataset.signature) {
      roundSelect.dataset.signature = signature;
      roundSelect.dataset.mode = 'rounds';
      roundSelect.replaceChildren(...rounds.map(round =>
        new Option(`${roundLabel()} ${displayRoundOrHeat(round.roundOrHeat)}`, round.roundOrHeat)));
    }
    if (shown) roundSelect.value = String(shown.roundOrHeat);
  }
  snapshotTable(document.querySelector('#results-table'), item && {index: item.index, snapshot: shown}, -1,
    'Noch keine Ergebnisdaten verfügbar.');
}

// #203: Im DSV-Sprint bleibt die Runde 0. WinLaufen liefert die Heats in den Spalten H1, H2, …
// als "Platz/Gruppe" des jeweiligen Heats; "-/-" heisst kein Ergebnis. Das ist der aktuelle
// Rechenstand von WinLaufen: Nach einer Korrektur bildet es die Gruppen spaeterer Heats neu.
const GROUP_HEAT_COMPETITIONS = new Set(['DSV-Sprint', 'DSV-Sprint mit FF']);
const PLACE_AND_GROUP = /^(\d+)\/(\d+)$/;
/** Die Heats einer Tabelle des DSV-Sprints, die schon ein Ergebnis haben, mit ihrer Spalte. */
function groupHeats(snapshot) {
  if (!snapshot || !GROUP_HEAT_COMPETITIONS.has(state.competition?.type?.trim())) return [];
  return snapshot.headers.flatMap((header, column) => {
    const heat = /^H(\d+)$/.exec(header);
    return heat && snapshot.rows.some(row => PLACE_AND_GROUP.test(row[column] ?? ''))
      ? [{heat: Number(heat[1]), column}] : [];
  });
}
/**
 * Ergebnisse eines DSV-Sprints (#203). "Prolog" zeigt die Tabelle, wie WinLaufen sie liefert. Ein
 * Heat zeigt je Gruppe die Personen nach ihrem Platz, immer aus der juengsten Tabelle; wer dort
 * "-/-" hat, fehlt. Berechnet wird nichts. Rang, Zeit und Rueckstand gehoeren zum Prolog und
 * stehen deshalb nicht im Heat.
 */
function renderGroupHeats(item, heats) {
  roundSelect.parentElement.hidden = false;
  document.querySelector('#round-label').textContent = 'Heat';
  const signature = JSON.stringify(['heats', heats.map(value => value.heat)]);
  if (signature !== roundSelect.dataset.signature) {
    roundSelect.dataset.signature = signature;
    roundSelect.dataset.mode = 'heats';
    roundSelect.replaceChildren(new Option('Prolog', ''),
      ...heats.map(value => new Option(`Heat ${value.heat}`, `H${value.heat}`)));
  }
  const shown = heats.find(value => value.heat === resultsHeat);
  roundSelect.value = shown ? `H${shown.heat}` : '';
  const target = document.querySelector('#results-table');
  if (!shown) { snapshotTable(target, item, -1, 'Noch keine Ergebnisdaten verfügbar.'); return; }
  const snapshot = item.snapshot;
  const columns = snapshot.headers.map((header, index) => ({header, index})).filter(column =>
    (column.header === 'StNr' || NAME_HEADERS.includes(column.header) || ORIGIN_HEADERS.includes(column.header))
    && visibleColumn(column.header));
  const entries = snapshot.rows.flatMap(row => {
    const value = PLACE_AND_GROUP.exec(row[shown.column] ?? '');
    return value ? [{place: value[1], group: value[2], row}] : [];
  }).sort((a, b) => Number(a.group) - Number(b.group) || Number(a.place) - Number(b.place));
  renderTable(target, `${item.index}|H${shown.heat}`, ['Platz', ...columns.map(column => column.header)],
    entries.map(entry => [entry.place, ...columns.map(column => entry.row[column.index] ?? '')]), -1, false,
    entries.map(entry => `Heat ${shown.heat} · Gruppe ${entry.group}`));
}
function visibleColumn(header) {
  if (header === 'Verein') return display.showClub;
  if (header === 'Vbd') return display.showAssociation;
  if (header === 'Nation') return display.showNation;
  if (header === 'Schießen') return display.showShooting;
  return true;
}
const NUMERIC_COLUMNS = new Set([
  'Rang', 'Platz', 'StNr', 'Startzeit', 'Jahrgang', 'Strecke',
  'Schießen', 'Laufzeit', 'Gesamtzeit', 'Rückstand',
  '1. Weite', '2. Weite', 'Total', 'km/h', 'Wind', 'Luke'
]);
function isNumericColumn(header) { return NUMERIC_COLUMNS.has(header); }

/** Die Ergebnistabelle einer Klasse, wie WinLaufen sie liefert, ohne abgeschaltete Spalten. */
function snapshotTable(target, item, highlighted, emptyText) {
  const snapshot = item?.snapshot;
  if (!snapshot) { showEmpty(target, emptyText); return; }
  const columns = snapshot.headers.map((header, index) => ({header, index})).filter(column => visibleColumn(column.header));
  renderTable(target, String(item.index), columns.map(column => column.header),
    snapshot.rows.map(row => columns.map(column => row[column.index] ?? '')), highlighted, true);
}

// --- Tabellen auf jeder Bildschirmgroesse (#188, PRODUCT_SPEC §2 und §10) ----------------------

// Jede Spalte bekommt eine Rolle nach ihrem Kopf, wie WinLaufen ihn liefert, nie nach Sportart,
// Position oder Geraet. Unbekannte Koepfe zaehlen zu den Stammdaten und bleiben ueber die
// Teilnehmerdetails erreichbar.
const NAME_HEADERS = ['Staffel', 'Name, Vorname', 'Name'];
// #225: Im Sprungwettkampf steht die Wertung in "Total"; sie bleibt wie eine Zeit immer sichtbar.
const TIME_HEADERS = ['Gesamtzeit', 'Laufzeit', 'Total'];
// #225: Die Weiten je Durchgang wandern wie das Schiessen als letzte in die Details.
const LATE_HEADERS = ['Schießen', '1. Weite', '2. Weite'];
const ORIGIN_HEADERS = ['Verein', 'Vbd', 'Nation'];
function columnRoles(headers) {
  const name = NAME_HEADERS.find(header => headers.includes(header));
  const time = TIME_HEADERS.find(header => headers.includes(header));
  // #203: "Platz" ist der Platz in einem Heat des DSV-Sprints, aus "Platz/Gruppe" von WinLaufen.
  const rank = headers.includes('Rang') || headers.includes('Platz');
  return headers.map(header => {
    if (header === name) return 'name';
    if (header === 'Rang' || header === 'Platz' || header === 'Startzeit') return 'lead';
    if (header === time) return 'time';
    if (header === 'Rückstand') return time ? 'gap' : 'keep';
    if (header === 'Name, Vorname' && name === 'Staffel') return 'runner';
    if (header === 'StNr') return rank ? 'bib-paired' : 'bib';
    if (LATE_HEADERS.includes(header)) return 'shooting';
    if (ORIGIN_HEADERS.includes(header)) return 'origin';
    if (TIME_HEADERS.includes(header)) return 'keep';
    // Nur in den Treffern der Startlistensuche (#133); ohne die Klasse waeren sie nicht einzuordnen.
    if (header === 'Klasse') return 'class';
    return 'master';
  });
}

// Stufen, bis die Tabelle ohne seitliches Scrollen passt. Stufe 1: Stammdaten in die Details.
// Stufe 2: Paare in einer zweiten Zeile (Rueckstand unter der Zeit, StNr unter dem Rang, der
// Laeufer unter der Staffel); Verein, Vbd und Nation kommen dort unter den Namen zurueck, in den
// Treffern der Startlistensuche auch die Klasse, die nie in die Details wandert.
// Stufe 3: StNr in die Details. Stufe 4: Schiessen in die Details. Rang, Startzeit, Name, Zeit
// und Rueckstand bleiben immer sichtbar; viewer.css blendet je Stufe aus.
const MAX_LEVEL = 4;
// Auf den Stufen 0 und 1 bleibt jede Zeile einzeilig. Ab Stufe 2 darf der Name umbrechen, die
// Stufe passt aber erst, wenn er mindestens so viele Zeichenbreiten bekommt.
const MIN_NAME_EM = 9;
// Vor Stufe 1 rueckt die Tabelle zusammen (#133): schmalerer Abstand in den Zellen, alle Spalten
// bleiben. Ein Schritt ist deshalb Stufe und Abstand. Schritt 0 ist Stufe 0 mit vollem Abstand,
// ab Schritt 1 gilt der schmale; Schritt 2 ist Stufe 1 und so fort.
const MAX_STEP = MAX_LEVEL + 1;
function levelOf(step) { return Math.max(0, step - 1); }
function hiddenAt(role, level) {
  if (role === 'master') return level >= 1;
  if (role === 'origin') return level === 1;
  if (role === 'bib-paired' || role === 'bib') return level >= 3;
  if (role === 'shooting') return level >= 4;
  return false;
}
/** Spalten, die ab Stufe 2 unter der Spalte an dieser Stelle stehen. */
function pairedBelow(column, roles) {
  const all = wanted => roles.flatMap((role, index) => role === wanted ? [index] : []);
  if (column === roles.indexOf('lead')) return all('bib-paired');
  if (roles[column] === 'time') return all('gap');
  if (roles[column] === 'name') return [...all('runner'), ...all('class'), ...all('origin')];
  return [];
}

// Je Tabellenbereich der zuletzt gezeichnete Inhalt; der gewaehlte Schritt je Bereich, Spalten und
// Platz; die geoeffneten Details je Teilnehmer.
const tables = new Map();
const layoutSteps = new Map();
const openDetails = new Set();

/**
 * Zeichnet eine Tabelle neu und behaelt gewaehlte Stufe und geoeffnete Details. In einer
 * Ergebnistabelle (pinLeader) bleibt die erste Zeile, wie WinLaufen sie liefert, also der
 * Fuehrende, beim Scrollen unter den Spaltenkoepfen stehen (#188). Mit groups (#203) beginnt
 * jede Gruppe mit einer Zeile, die sie nennt.
 */
function renderTable(target, classKey, headers, rows, highlighted, pinLeader = false, groups = null) {
  const roles = columnRoles(headers);
  const node = document.createElement('table');
  node.classList.toggle('pin-leader', pinLeader);
  const head = node.createTHead().insertRow();
  headers.forEach((header, column) => {
    const th = document.createElement('th');
    th.scope = 'col';
    writeCell(th, column, headers, headers, roles);
    head.append(th);
  });
  head.append(toggleCell('th'));
  const body = node.createTBody();
  const bib = Math.max(roles.indexOf('bib-paired'), roles.indexOf('bib'));
  const name = roles.indexOf('name');
  rows.forEach((row, index) => {
    if (groups && groups[index] !== groups[index - 1]) {
      const heading = body.insertRow();
      heading.className = 'group-head';
      const cell = heading.insertCell();
      cell.colSpan = headers.length + 1;
      cell.textContent = groups[index];
    }
    const tr = body.insertRow();
    if (index === highlighted) { tr.className = 'current'; tr.setAttribute('aria-current', 'true'); }
    // Geoeffnete Details haengen am Teilnehmer: StNr, sonst Name, sonst Position in der Liste.
    tr.dataset.key = `${target.id}|${classKey}|${row[bib] || row[name] || `#${index}`}`;
    headers.forEach((header, column) => writeCell(tr.insertCell(), column, row, headers, roles));
    tr.append(toggleCell('td'));
  });
  const step = layoutSteps.get(layoutKey(target, headers)) ?? 0;
  const meta = {node, headers, roles, rows, level: levelOf(step)};
  tables.set(target.id, meta);
  // Mit gemerktem Schritt und offenen Details eingesetzt, wird die Tabelle nicht erst kuerzer und
  // der Bildlauf bleibt stehen.
  setStep(node, step);
  applyDetails(target);
  target.replaceChildren(node);
  layoutTable(target);
}
function layoutKey(target, headers) { return `${target.id}|${JSON.stringify(headers)}|${roomFor(target)}`; }
/**
 * Platz fuer die Tabelle: so breit, wie ihr Rahmen hoechstens werden darf. Der Rahmen selbst ist
 * nur so breit wie sein Inhalt (#133) und taugt deshalb nicht als Mass.
 */
function roomFor(target) { return target.parentElement.clientWidth - (target.offsetWidth - target.clientWidth); }

/** Eine Zelle mit ihrem Wert und den Werten, die ab Stufe 2 darunter stehen. */
function writeCell(cell, column, values, headers, roles) {
  cell.className = [`c-${roles[column]}`, isNumericColumn(headers[column]) ? 'numeric-cell' : '']
    .filter(Boolean).join(' ');
  // textContent statt Markup: Teilnehmerdaten kommen aus WinLaufen oder einer fremden Datei.
  cell.textContent = values[column] ?? '';
  const below = pairedBelow(column, roles).map(index => values[index]).filter(Boolean);
  if (below.length) {
    const sub = document.createElement(cell.tagName === 'TH' ? 'small' : 'span');
    sub.className = 'sub';
    sub.textContent = below.join(' · ');
    cell.append(sub);
  }
}

function toggleCell(tag) {
  const cell = document.createElement(tag);
  cell.className = 'toggle-cell';
  if (tag === 'td') {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'row-toggle';
    button.setAttribute('aria-expanded', 'false');
    button.setAttribute('aria-label', 'Teilnehmerdetails');
    cell.append(button);
  }
  return cell;
}

function setLevel(node, level) {
  for (let step = 1; step <= MAX_LEVEL; step += 1) node.classList.toggle(`l${step}`, step <= level);
}
function setStep(node, step) {
  node.classList.toggle('tight', step > 0);
  setLevel(node, levelOf(step));
}

/**
 * Waehlt den kleinsten Schritt, auf dem die Tabelle in den Platz passt. Die Wahl gilt je Spalten
 * und Platz. Ein neuer Einlauf beginnt beim bisherigen Schritt und erhoeht ihn nur, wenn die
 * Tabelle nicht mehr passt; so springt sie waehrend des Rennens nicht.
 */
function layoutTable(target) {
  const meta = target && tables.get(target.id);
  if (!meta || !meta.node.isConnected) return;
  const width = roomFor(target);
  if (!width) return;
  const key = layoutKey(target, meta.headers);
  // Das Vermessen kann die Seite kurz kuerzen; der Bildlauf des Betrachters bleibt trotzdem.
  const scroll = window.scrollY;
  let step = layoutSteps.get(key) ?? 0;
  while (step < MAX_STEP && !fits(meta, width, step)) step += 1;
  setStep(meta.node, step);
  layoutSteps.set(key, step);
  meta.level = levelOf(step);
  applyDetails(target);
  // Der Fuehrende steht direkt unter den Spaltenkoepfen, deren Hoehe von der Stufe abhaengt.
  meta.node.style.setProperty('--head-height', `${meta.node.tHead.getBoundingClientRect().height}px`);
  if (window.scrollY !== scroll) window.scrollTo(window.scrollX, scroll);
}
function fits(meta, width, step) {
  const node = meta.node;
  setStep(node, step);
  // Die Spalte mit dem Pfeil zaehlt nur mit, wenn auf dieser Stufe etwas in die Details wandert.
  const level = levelOf(step);
  meta.level = level;
  node.classList.toggle('with-details', meta.rows.some(row => hiddenValues(meta, row).length));
  if (node.offsetWidth > width) return false;
  // Namen bricht nur eine Tabelle um, die den ganzen Platz braucht; dann braucht der Name Raum.
  const name = node.querySelector('thead th.c-name');
  return level < 2 || !name || node.offsetWidth < width
    || name.offsetWidth >= MIN_NAME_EM * parseFloat(getComputedStyle(node).fontSize);
}

/** Was in einer Zeile auf der gewaehlten Stufe nicht zu sehen ist, als Kopf und Wert. */
function hiddenValues(meta, row) {
  return meta.headers.flatMap((header, column) =>
    hiddenAt(meta.roles[column], meta.level) && row[column] ? [[header, row[column]]] : []);
}

/** Markiert Zeilen mit ausgeblendeten Werten und oeffnet die gemerkten Details wieder. */
function applyDetails(target) {
  const meta = tables.get(target.id);
  meta.node.querySelectorAll('tr.details').forEach(row => row.remove());
  let any = false;
  meta.node.querySelectorAll('tbody tr:not(.group-head)').forEach((tr, index) => {
    const values = hiddenValues(meta, meta.rows[index]);
    const open = values.length > 0 && openDetails.has(tr.dataset.key);
    tr.classList.toggle('has-details', values.length > 0);
    tr.querySelector('.row-toggle').setAttribute('aria-expanded', String(open));
    if (open) tr.after(detailsRow(values, tr.cells.length));
    any = any || values.length > 0;
  });
  meta.node.classList.toggle('with-details', any);
}

function detailsRow(values, columns) {
  const row = document.createElement('tr');
  row.className = 'details';
  const cell = row.insertCell();
  cell.colSpan = columns;
  const list = document.createElement('dl');
  values.forEach(([header, value]) => {
    const term = document.createElement('dt');
    term.textContent = header;
    const detail = document.createElement('dd');
    detail.textContent = value;
    list.append(term, detail);
  });
  cell.append(list);
  return row;
}

// Antippen einer Zeile klappt ihre Details auf und zu; die Wahl ueberdauert jede Aktualisierung.
document.querySelectorAll('.table-wrap').forEach(target => target.addEventListener('click', event => {
  const tr = event.target.closest('tr.has-details');
  if (!tr || !target.contains(tr)) return;
  if (openDetails.has(tr.dataset.key)) openDetails.delete(tr.dataset.key); else openDetails.add(tr.dataset.key);
  applyDetails(target);
}));

// Drehen oder eine neue Fensterbreite waehlen die Spalten der sichtbaren Tabelle neu.
let layoutPending = false;
window.addEventListener('resize', () => {
  if (layoutPending) return;
  layoutPending = true;
  requestAnimationFrame(() => {
    layoutPending = false;
    updateStickyOffsets();
    layoutTable(document.querySelector('.view.active .table-wrap'));
  });
});

/** Hoehe, um die die Kopfzeile den Inhalt nach unten schiebt; in der reduzierten Darstellung schwebt sie oben rechts. */
function headerCover() {
  const header = document.querySelector('header');
  return getComputedStyle(header).position === 'fixed' ? 0 : header.getBoundingClientRect().height;
}

/** Hoehen der stehenden Zeilen; Stoerungsleiste, Breite und ein langer Klassenname aendern sie. */
function updateStickyOffsets() {
  const root = document.documentElement.style;
  root.setProperty('--header-height', `${headerCover()}px`);
  root.setProperty('--event-height', `${document.querySelector('#event').getBoundingClientRect().height}px`);
  root.setProperty('--context-height', `${document.querySelector('#live .context').getBoundingClientRect().height}px`);
}

function showEmpty(target, text) {
  tables.delete(target.id);
  target.replaceChildren(emptyNote(text));
}

function emptyNote(text) {
  const node = document.createElement('div');
  node.className = 'compact-empty';
  node.textContent = text;
  return node;
}
// --- Startliste --------------------------------------------------------------------------------

// Die Klassen entstehen als abgeleitete Sicht auf die gelieferten Einträge. Die Reihenfolge
// stammt vollstaendig aus dem Import: Klassen in der Reihenfolge ihres ersten Auftretens,
// Teilnehmer in der Reihenfolge der Datei. Es wird nirgends nachsortiert.
let startListClasses = [];
let startListClassIndex = 0;
let startListColumns = [];
// #199: die Heats, bei 0 beginnend wie roundOrHeat, fuer die die Startliste Startzeiten
// veroeffentlicht; nicht freigegebene liefert der Live Server leer. Dazu der gewaehlte Heat;
// null heisst der zuletzt gemeldete.
let startListHeats = [];
let startListHeat = null;
let renderedStartListHeat = null;
let startListPublicationRevision = -1;

const startListSelect = document.querySelector('#startlist-class');
const startListNav = document.querySelector('#startlist-nav');
const startListPosition = document.querySelector('#startlist-position');
const startListPrevious = document.querySelector('#startlist-previous');
const startListNext = document.querySelector('#startlist-next');
const startListSearch = document.querySelector('#startlist-search');
// So viele Treffer zeichnet die Suche hoechstens; eine Veranstaltung hat leicht Tausende Teilnehmer.
const SEARCH_LIMIT = 100;

/** Spalte, Ueberschrift und der Wert je Eintrag. Reihenfolge = Anzeigereihenfolge. */
const STARTLIST_FIELDS = [
  // #189: Mit Heats die Startzeit des gewaehlten Heats; ein Eintrag ohne Heats behaelt seine.
  {header: 'Startzeit', value: entry => startListHeats.length && entry.heatStartTimes?.length
    ? (entry.heatStartTimes[shownHeat()] ?? '') : entry.startTime},
  {header: 'StNr', value: entry => entry.bib},
  // Nachname vor Vorname, wie WinLaufen LIVE und Ergebnisse liefert (#133). Bei einer Staffel steht
  // der Mannschaftsname in teamName, Vor- und Nachname sind leer (#74); die Spalte heisst dann Name.
  {header: 'Name, Vorname', value: entry => entry.teamName || [entry.lastName, entry.firstName].filter(Boolean).join(' ')},
  {header: 'Verein', value: entry => entry.club, shown: () => display?.showClub !== false},
  {header: 'Vbd', value: entry => entry.association, shown: () => display?.showAssociation !== false},
  {header: 'Nation', value: entry => entry.nation, shown: () => display?.showNation === true},
  {header: 'Jahrgang', value: entry => entry.birthYear},
  {header: 'Strecke', value: entry => entry.course}
];

startListSelect.addEventListener('change', () => {
  startListClassIndex = Number(startListSelect.value);
  startListSearch.value = '';
  renderStartList();
});
// Jede Eingabe sucht sofort; wer eine Klasse waehlt oder blaettert, verlaesst die Suche.
startListSearch.addEventListener('input', () => renderStartList());
const startListHeatSelect = document.querySelector('#startlist-heat');
startListHeatSelect.addEventListener('change', () => {
  startListHeat = Number(startListHeatSelect.value);
  renderStartList();
});
/** Der angezeigte Heat: die Wahl des Betrachters, sonst der zuletzt gemeldete, sonst der erste. */
function shownHeat() {
  if (startListHeats.includes(startListHeat)) return startListHeat;
  const reported = state?.competition?.roundOrHeat;
  return startListHeats.includes(reported) ? reported : (startListHeats[0] ?? 0);
}
startListPrevious.addEventListener('click', () => stepStartListClass(-1));
startListNext.addEventListener('click', () => stepStartListClass(1));

function stepStartListClass(step) {
  const next = startListClassIndex + step;
  // An den Raendern wird nicht umgebrochen; die Schaltflaeche ist dort deaktiviert.
  if (next < 0 || next >= startListClasses.length) return;
  startListClassIndex = next;
  startListSearch.value = '';
  renderStartList();
}

function receiveStartList(message) {
  if (message.publicationRevision < startListPublicationRevision) return;
  startListPublicationRevision = message.publicationRevision;
  const previousName = startListClasses[startListClassIndex]?.name;
  startListClasses = groupByClass(message.entries || []);
  // #199: angeboten werden nur Heats mit veroeffentlichten Startzeiten; ohne sie erscheinen die
  // Teilnehmer ohne Startzeit.
  const entries = message.entries || [];
  const longest = entries.reduce((most, entry) => Math.max(most, entry.heatStartTimes?.length || 0), 0);
  startListHeats = Array.from({length: longest}, (_, heat) => heat)
    .filter(heat => entries.some(entry => entry.heatStartTimes?.[heat]));
  // Eine Spalte erscheint nur, wenn irgendein Eintrag sie fuellt. Das haelt die Tabelle schmal
  // und ueber alle Klassen hinweg gleich aufgebaut.
  startListColumns = STARTLIST_FIELDS.filter(field =>
    startListClasses.some(item => item.entries.some(entry => field.value(entry))));
  // Nach einem neuen Import und nach einem Reconnect bleibt der Betrachter bei seiner Klasse,
  // solange es sie noch gibt; sonst beginnt die Ansicht wieder bei der ersten.
  startListClassIndex = Math.max(0, startListClasses.findIndex(item => item.name === previousName));
  renderStartList();
}

/**
 * Datum, Ort und Titel der Veranstaltung (#193), wie die Bridge sie aus den Eintraegen in Bridge
 * Control und der Wettkampfdatei aufgeloest hat; ein Eintrag des Bedieners geht vor. Die Zeile
 * bleibt beim Scrollen stehen. Ohne Angaben erscheint nichts.
 */
function renderEvent() {
  const block = document.querySelector('#event');
  const meta = document.querySelector('#event-meta');
  const title = document.querySelector('#event-title');
  const event = display?.event;
  meta.textContent = event ? [event.date, event.place].filter(Boolean).join(' · ') : '';
  title.textContent = event?.title || '';
  meta.hidden = !meta.textContent;
  title.hidden = !title.textContent;
  block.hidden = !event;
  updateStickyOffsets();
}

/** Klassen in der Reihenfolge ihres ersten Auftretens, Eintraege in Dateireihenfolge. */
function groupByClass(entries) {
  const classes = [];
  const byName = new Map();
  for (const entry of entries) {
    let item = byName.get(entry.className);
    if (!item) {
      item = {name: entry.className, entries: []};
      byName.set(entry.className, item);
      classes.push(item);
    }
    item.entries.push(entry);
  }
  return classes;
}

function renderStartList() {
  const target = document.querySelector('#startlist-table');
  const total = startListClasses.length;
  startListNav.hidden = total === 0;
  // Bei nur einer Klasse ist die Tabelle selbst die Suche.
  const searchBox = startListSearch.parentElement;
  searchBox.hidden = total < 2;
  if (searchBox.hidden) startListSearch.value = '';
  startListSearch.placeholder = display?.showClub !== false ? 'StNr, Name oder Verein' : 'StNr oder Name';
  const heatPicker = startListHeatSelect.parentElement;
  heatPicker.hidden = total === 0 || startListHeats.length === 0;
  if (!heatPicker.hidden) {
    const signature = JSON.stringify(startListHeats);
    if (signature !== startListHeatSelect.dataset.signature) {
      startListHeatSelect.dataset.signature = signature;
      startListHeatSelect.replaceChildren(...startListHeats.map(heat => new Option(`Heat ${heat + 1}`, heat)));
    }
    startListHeatSelect.value = String(shownHeat());
  }
  renderedStartListHeat = startListHeats.length ? shownHeat() : null;
  startListSelect.parentElement.hidden = total === 0;
  if (total === 0) {
    startListSelect.replaceChildren();
    showEmpty(target, 'Keine Startliste verfügbar.');
    return;
  }
  if (startListClassIndex >= total) startListClassIndex = 0;
  // Wie bei den Ergebnisklassen: eine Signatur, die keine Trennzeichenkollision kennt.
  const signature = JSON.stringify(startListClasses.map(item => item.name));
  if (signature !== startListSelect.dataset.signature) {
    startListSelect.dataset.signature = signature;
    startListSelect.replaceChildren(...startListClasses.map((item, index) => new Option(item.name, index)));
  }
  startListSelect.value = String(startListClassIndex);
  startListPosition.textContent = `Klasse ${startListClassIndex + 1} von ${total}`;
  startListPrevious.disabled = startListClassIndex === 0;
  startListNext.disabled = startListClassIndex === total - 1;

  const columns = startListColumns.filter(field => !field.shown || field.shown());
  const words = fold(startListSearch.value).split(/\s+/).filter(Boolean);
  if (words.length) {
    renderStartListSearch(target, columns, words);
    return;
  }
  const item = startListClasses[startListClassIndex];
  // Dieselbe Tabelle wie LIVE und Ergebnisse; renderTable schreibt jeden Wert als Text.
  const teams = item.entries.some(entry => entry.teamName);
  renderTable(target, item.name, columns.map(column => teams && column.header === 'Name, Vorname' ? 'Name' : column.header),
    item.entries.map(entry => columns.map(column => column.value(entry) || '')), -1);
}

/**
 * Treffer der Suche aus allen Klassen in einer Tabelle, Klassen und Teilnehmer in ihrer
 * Reihenfolge, die Klasse als eigene Spalte hinter dem Namen (#133).
 */
function renderStartListSearch(target, columns, words) {
  const hits = startListClasses.flatMap(item => item.entries.filter(entry => matchesSearch(entry, words)));
  startListPosition.textContent = hits.length > SEARCH_LIMIT ? `Mehr als ${SEARCH_LIMIT} Treffer, die ersten ${SEARCH_LIMIT}`
    : hits.length ? `${hits.length} Treffer` : 'Keine Treffer';
  if (!hits.length) {
    showEmpty(target, 'Keine Treffer in der Startliste.');
    return;
  }
  const shown = hits.slice(0, SEARCH_LIMIT);
  const at = columns.findIndex(column => column.header === 'Name, Vorname') + 1;
  const withClass = [...columns.slice(0, at), {header: 'Klasse', value: entry => entry.className}, ...columns.slice(at)];
  const teams = shown.some(entry => entry.teamName);
  renderTable(target, 'Suche', withClass.map(column => teams && column.header === 'Name, Vorname' ? 'Name' : column.header),
    shown.map(entry => withClass.map(column => column.value(entry) || '')), -1);
}

/** Ohne Gross- und Kleinschreibung und ohne Akzente: „muller“ findet „MÜLLER“ und „Müller“. */
function fold(text) { return String(text ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase(); }

/** Jedes Suchwort steht am Anfang der StNr oder irgendwo in Name oder Verein; im Verein nur, wenn er gezeigt wird. */
function matchesSearch(entry, words) {
  const bib = fold(entry.bib);
  const text = fold([entry.lastName, entry.firstName, entry.teamName, display?.showClub !== false ? entry.club : ''].join(' '));
  return words.every(word => bib.startsWith(word) || text.includes(word));
}

/**
 * Ueber https steht immer ein Reverse Proxy davor, denn der Live Server selbst spricht kein TLS.
 * Der Proxy leitet den WebSocket-Pfad weiter; der Browser verbindet deshalb dieselbe Adresse wie
 * die Seite, ohne den internen Port (#14). Ohne Proxy gelten Host der Seite und gemeldeter Port.
 */
function webSocketUrl(runtime) {
  if (location.protocol === 'https:') return `wss://${location.host}${runtime.webSocketPath}`;
  return `ws://${location.hostname}:${runtime.webSocketPort}${runtime.webSocketPath}`;
}

function connect(runtime) {
  socket = new WebSocket(webSocketUrl(runtime));
  socket.onopen = () => {
    // Der Revisionszaehler gehoert zu genau einer Live-Server-Laufzeit. Ein neu gestarteter Live
    // Server beginnt wieder bei 0; ohne diesen Reset wuerde der Browser jeden neuen Snapshot als
    // veraltet verwerfen und trotz bestehender Verbindung nie wieder Daten anzeigen. Die erste
    // Nachricht jeder Verbindung ist ein vollstaendiger, autoritativer Snapshot.
    publicationRevision = -1;
    startListPublicationRevision = -1;
    reconnectAttempt = 0;
    noteTraffic();
  };
  socket.onmessage = event => receive(JSON.parse(event.data));
  // onerror wird laut Spezifikation stets von onclose gefolgt; der Reconnect steht nur dort.
  socket.onerror = () => socket.close();
  socket.onclose = () => {
    clearTimeout(linkTimer);
    setLink(false);
    retryLater(() => connect(runtime));
  };
}

/** Begrenzte, ansteigende Wartezeit statt schneller Endlosschleife; nach Erfolg zurueckgesetzt. */
function retryLater(action) {
  clearTimeout(reconnectTimer);
  const index = Math.min(reconnectAttempt, RECONNECT_DELAYS_MILLIS.length - 1);
  reconnectAttempt += 1;
  reconnectTimer = setTimeout(action, RECONNECT_DELAYS_MILLIS[index]);
}

/**
 * Auch der erste Aufruf kann in einen Ausfall laufen. Ohne eigenen Wiederholungsversuch bliebe
 * eine waehrend des Ausfalls geladene Seite dauerhaft leer und nur ein Reload wuerde helfen.
 */
function start() {
  Promise.all([
    fetch('/api/v1/state').then(response => response.json()),
    fetch('/api/v1/runtime').then(response => response.json())
  ]).then(([value, runtime]) => { receive(value); connect(runtime); })
    .catch(() => { setLink(false); retryLater(start); });
}
// Vor der ersten Nachricht steht bereits ein verstaendlicher Zustand statt einer Luecke.
renderStartList();
start();

// Umschalter Hell/Dunkel: nur data-mode am html-Element, gespeichert je Browser unter rp-mode.
// Die Schaltfläche nennt den Zielmodus; sichtbar ist sie ein Symbol in der Kopfzeile (#188).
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
