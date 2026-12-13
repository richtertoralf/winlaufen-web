# Sprecher-Web — Schnittstellenreferenz

Zielgruppe: Entwickler, Livestreamer und TV-Produzenten, die Wettkampfdaten aus
WinLaufen oder WinSpringen in eigene Grafiken, Anzeigen oder Anwendungen
übernehmen.
[Dokumentationsübersicht](INDEX.md).

## Überblick

Sprecher-Web liest, was WinLaufen oder WinSpringen über die
Sprecher-PC-Schnittstelle sendet, und stellt es auf jedem Live Server als JSON
bereit, nur lesend und ohne Anmeldung. Beide Programme liefern dasselbe Format;
die Felder unten gelten für beide, die Unterschiede stehen unter
[Welche Daten es gibt](#welche-daten-es-gibt). Daraus
entstehen Startgrafiken, Zieleinlaufgrafiken, Ergebnislisten, Zwischenstände
und eine Wettkampfuhr. Wie etwas im Bild erscheint, entscheidet die eigene
Anwendung; Sprecher-Web erzeugt keine Einblendungen.

| Endpunkt | Liefert |
|---|---|
| [`GET /api/v1/state`](#get-apiv1state) | den laufenden Stand: Wettkampfzeit, Ergebnistabellen je Klasse und Runde, aktueller Einlauf, Einlaufhinweise, Verbindungszustand |
| [`GET /api/v1/startlist`](#get-apiv1startlist) | die in Bridge Control importierte Startliste mit allen Teilnehmern und Staffeln |
| [`GET /api/v1/events`](#get-apiv1events) | einen Ereignisstrom (Server-Sent Events), der meldet, wann `state` oder `startlist` neu zu lesen ist |

```sh
curl http://192.168.1.30:44440/api/v1/state
curl http://192.168.1.30:44440/api/v1/startlist
curl -N http://192.168.1.30:44440/api/v1/events
```

Sprecher-Web gibt weiter, was die Quelle sendet. Es berechnet keine Ränge,
Zeiten, Rückstände oder Punkte, korrigiert keine Wettkampfzeit und führt keine
anderen Zeitnahmequellen zusammen. Was die Quelle nicht liefert, bleibt `null`
oder leer; nichts wird ergänzt oder geschätzt.

## Welche Daten es gibt

| Daten | Wo | Hinweis |
|---|---|---|
| Wettkampfzeit | `time.competitionTime` | Tageszeit der WinLaufen-Uhr mit Sekundenauflösung; WinSpringen sendet keine Uhr, dann `null` |
| Ergebnistabelle je Klasse | `state.competition.classes[].snapshot` | Spalten und Zellen wie geliefert, etwa Rang, StNr, Name, Verein, Laufzeit, Rückstand; im Biathlon zusätzlich Schießen, im Skispringen Weiten, Total, km/h, Wind und Luke |
| Tabelle je Runde oder Zeitnahme | `state.competition.classes[].rounds` | bei mehreren Zeitnahmen je Läufer und in der Staffel |
| aktueller Einlauf | `state.currentFinish` | Zeiger auf eine Zeile der Ergebnistabelle |
| Verlauf der Einlaufhinweise | `state.finishHistory` | die letzten bis zu 256 Hinweise, fortlaufend nummeriert |
| Nachricht | `state.message` | Text einer WinLaufen-Nachricht |
| Wettkampfart, Auswertungsart | `state.competition` | `type`, `evaluationMode` |
| Teilnehmer | `entries` in `/startlist` | Startnummer, Name, Verein, Verband, Nation, Klasse, Strecke, Jahrgang, Geschlecht, Startzeit; nur aus WinLaufen, eine Startliste aus WinSpringen gibt es noch nicht (#243) |
| Staffeln | `entries` in `/startlist` | Mannschaftsname und Mitglieder |
| Verbindungszustand | `connection` | ob die Kette WinLaufen → Bridge → Live Server gerade steht |
| Anzeigeeinstellungen | `presentation` | Spaltenauswahl der Ergebnisanzeige im Browser und Veranstaltung |

Nicht enthalten sind:

- eine Teilnehmer-ID, denn keine der beiden Quellen liefert eine;
- Zwischenzeiten als eigene Felder: Sie stehen in der Tabelle der jeweiligen
  Runde ([Zwischenstände](#zwischenstände));
- aus WinSpringen Haltungsnoten, Punkte je Sprung sowie Wind- und Lukenpunkte,
  denn WinSpringen sendet sie nicht
  ([Protokoll](WINLAUFEN_PROTOCOL.md#winspringen)).

## Adresse: lokal und im Internet

Jeder Live Server bietet dieselbe Schnittstelle auf Port 44440, unter derselben
Adresse wie die Ergebnisanzeige im Browser:

| Betrieb | Beispiel |
|---|---|
| im Netz der Veranstaltung | `http://192.168.1.30:44440`, die Adresse des Rechners mit Sprecher-Web; Bridge Control zeigt sie oben an |
| Server im Internet | `http://203.0.113.7:44440` ([Cloud-Kurzanleitung](QUICKSTART_CLOUD.md)) |
| hinter einem Reverse Proxy | `https://ergebnisse.example.org` ([HTTPS über einen Reverse Proxy](INSTALLATION.md#https-über-einen-reverse-proxy)) |

Die Daten sind überall dieselben: Die Bridge am WinLaufen-PC schickt sie an
jeden konfigurierten Live Server. Ein Grafiksystem kann also vor Ort im selben
Netz lesen oder im Studio vom Server im Internet. Abrufe erreichen weder den
WinLaufen-PC noch die Bridge; der Live Server antwortet aus seinem zuletzt
empfangenen Stand. Laufen auf einem Server mehrere Wettkämpfe, hat jeder eine
eigene Adresse ([Mehrere Wettkämpfe](INSTALLATION.md#mehrere-wettkämpfe-auf-einem-server)).

## Abrufen

### Regelmäßig abfragen

`/api/v1/state` ist für häufige Abrufe gedacht, auch mehrmals pro Sekunde.
Einmal je Sekunde genügt, denn die Wettkampfzeit ändert sich im
Sekundentakt. Beispiel in JavaScript (Node.js 18 oder neuer):

```js
const base = "http://192.168.1.30:44440";

setInterval(async () => {
  const s = await (await fetch(`${base}/api/v1/state`)).json();
  console.log(s.time.competitionTime, s.connection.status);
}, 1000);
```

Die Startliste ändert sich nur mit einem neuen Import. Ob es einen neuen gibt,
zeigen `startList.generation` und `startList.originStreamId` im kleinen
`/api/v1/state`; erst dann lohnt `/api/v1/startlist`.

### Mit dem Ereignisstrom

Der Ereignisstrom meldet jede neue Veröffentlichung sofort. Er trägt keine
Wettkampfdaten, nur die Aufforderung, neu zu lesen:

```text
$ curl -N http://192.168.1.30:44440/api/v1/events
retry: 1000
event: hello
data: {"apiVersion":1,"channelId":"local","streamId":null,"publicationRevision":0,"sourceRevision":-1,"startList":{"publicationRevision":0,"generation":0}}

event: startlist
data: {"publicationRevision":1,"generation":2,"originStreamId":"…"}

event: state
data: {"publicationRevision":1,"sourceRevision":3,"streamId":"…"}

: ping
```

Ablauf: den Strom offen halten, nach `hello` beide Endpunkte lesen, nach
`state` den Stand und nach `startlist` die Startliste. Jede
SSE-Bibliothek kann den Strom lesen. Einzelheiten:
[`GET /api/v1/events`](#get-apiv1events).

## Typische Anwendungen

### Wettkampfuhr

`time.competitionTime` ist die Uhrzeit, die WinLaufen meldet, als Zeichenkette
`HH:MM:SS`. Sie ist `null`, solange WinLaufen keine Uhr sendet; WinSpringen
sendet nie eine. Zählt eine
Grafik zwischen zwei Werten selbst weiter, ist `time.clockChangedAt` der
Zeitpunkt, zu dem Sprecher-Web den aktuellen Wert zuerst gesehen hat. Eine
Genauigkeit ist damit nicht zugesagt ([Zeitblock](#zeitblock-time)).

### Startgrafik

`/api/v1/startlist` liefert je Teilnehmer `bib`, `firstName`, `lastName`,
`club`, `association`, `nation`, `className`, `course` und `startTime`, in der
Reihenfolge des WinLaufen-Exports. Eine Staffel ist ein Eintrag mit
`teamName` und `members` ([Staffeln](#staffeln)). Die Startliste wird einmal
in Bridge Control importiert, als Export oder als Wettkampfdatei; eine
Anwendung muss keine Datei selbst einlesen. Titel, Ort und Datum stehen in
`competitionInfo` ([Wettkampfdatei](#wettkampfdatei-und-ausschreibungsdaten)).

### Zieleinlauf

`state.currentFinish` zeigt auf die Zeile, auf die der letzte Ergebnisblock
von WinLaufen zeigt: `classes[classIndex].snapshot.rows[rowIndex]`, gültig für
die Tabelle mit `revision` gleich `snapshotRevision`. Bei einer Auswertung nach
Altersklassen verbindet die Spalte `StNr` dieser Zeile sie mit der Startliste
über das Paar `(className, bib)`.

Damit kein Einlauf verloren geht, auch wenn mehrere in einer Sekunde kommen
oder ein Abruf ausfällt, liest eine Grafik den Verlauf
[`state.finishHistory`](#einlaufhinweise-finishhistory) und merkt sich die
zuletzt gezeigte `sequence`.

### Ergebnisliste

`state.competition.classes[].snapshot` ist die vollständige aktuelle Tabelle
einer Klasse: `headers` mit den Spaltenüberschriften, `rows` mit den Zeilen,
alle Zellen als Zeichenketten wie in WinLaufen. Die Spalten hängen von
Wettkampfart und Sportart ab. Ein Laufwettkampf liefert etwa `Rang`, `StNr`,
`Name, Vorname`, `Verein`, `Vbd`, `Laufzeit`, `Rückstand`, ein Biathlon
zusätzlich `Schießen` und `Gesamtzeit` statt `Laufzeit`. Ein Sprungwettkampf
aus WinSpringen liefert `1. Weite`, `2. Weite`, `Total`, `km/h`, `Wind` und
`Luke`, mit dem Durchgang in `roundOrHeat`. Ein DSV-Sprint liefert die Heats in
`H1`, `H2`, … als „Platz/Gruppe“
([Protokoll](WINLAUFEN_PROTOCOL.md#dsv-sprint-heats-in-h1h3)). Die Schnittstelle
gibt diese Spalten wie geliefert weiter. Die Gruppen je Heat bildet nur die
Ergebnisanzeige im Browser; eine eigene Heat-Struktur gibt es in der
Schnittstelle nicht. Eine Anwendung sucht Spalten deshalb über die Überschrift,
nicht über die Position.

Die Zelle `Schießen` enthält je Schießeinlage die Fehlerzahl, getrennt durch
Leerzeichen, mit allen Leerzeichen unverändert
([Biathlon](WINLAUFEN_PROTOCOL.md#biathlon)).

### Zwischenstände

Hat ein Wettkampf mehrere Zeitnahmen je Läufer, sendet WinLaufen je
Zeitnahme eine eigene Tabelle. `classes[].rounds` hält für jede gelieferte
Runde die jüngste Tabelle, aufsteigend nach `roundOrHeat`; `snapshot` ist die
zuletzt gelieferte, gleich welcher Runde. Beobachtet in Staffel und
Standardwettkampf: `roundOrHeat` ist die Position der Zeitnahme, bei 0
beginnend, und `roundsOrTeamSize` die Zahl der Zeitnahmen minus 1. Ob eine
Tabelle das Ziel oder eine Zwischenzeit zeigt, leitet Sprecher-Web nicht ab.
Beim Techniksprint ist `roundOrHeat` der Heat ([Techniksprint](#techniksprint)).

## GET /api/v1/state

Der laufende Stand. Antwort `200`, `Content-Type: application/json;
charset=utf-8`, `Cache-Control: no-store`. Beispiel, gekürzt auf eine Klasse:

```json
{
  "apiVersion" : 1,
  "type" : "snapshot",
  "channelId" : "local",
  "streamId" : "b7f1c2",
  "sourceRevision" : 41,
  "publicationRevision" : 17,
  "time" : {
    "competitionTime" : "10:14:37",
    "competitionTimeZone" : "Europe/Berlin",
    "competitionTimeZoneSource" : "APPLICATION_DEFAULT",
    "clockChangedAt" : "2026-09-10T08:14:37.150Z",
    "clockSampleRevision" : 1234,
    "bridge" : {
      "systemTimeAtReceipt" : "2026-09-10T08:12:57.100Z",
      "competitionMinusReferenceMs" : 99900,
      "referenceStatus" : "UNVERIFIED",
      "referenceSource" : "SYSTEM_CLOCK"
    },
    "liveServer" : {
      "systemTimeAtReceipt" : "2026-09-10T08:14:37.150Z",
      "competitionMinusReferenceMs" : -150,
      "referenceStatus" : "UNVERIFIED",
      "referenceSource" : "SYSTEM_CLOCK"
    },
    "apiGeneratedAt" : "2026-09-10T08:14:37.480Z"
  },
  "connection" : {
    "status" : "CONNECTED",
    "winlaufen" : "CONNECTED",
    "bridge" : "CONNECTED",
    "fresh" : true,
    "stateAvailable" : true,
    "lastUpdateAt" : "2026-09-10T08:14:37.150Z"
  },
  "startList" : {
    "present" : true,
    "originStreamId" : "b7f1c2",
    "generation" : 2,
    "source" : "IMPORT_CSV",
    "sourceLabel" : "Startliste.csv",
    "entryCount" : 120,
    "classCount" : 6
  },
  "state" : {
    "health" : "CONNECTED",
    "clock" : "10:14:37",
    "competition" : {
      "type" : "Standardwettkampf",
      "evaluationMode" : 1,
      "classCount" : 1,
      "winSpringenPosition" : 0,
      "roundOrHeat" : 0,
      "classes" : [ {
        "index" : 0,
        "name" : "H30",
        "roundsOrTeamSize" : 0,
        "snapshot" : {
          "revision" : 41,
          "roundOrHeat" : 0,
          "headers" : [ "Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Laufzeit", "Rückstand" ],
          "rows" : [ [ "1", "201", "MUSTERMANN Max", "SV Beispiel", "SVS", "0:31:12.4", "0:00:00.0" ] ]
        },
        "rounds" : [ {
          "revision" : 41,
          "roundOrHeat" : 0,
          "headers" : [ "Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Laufzeit", "Rückstand" ],
          "rows" : [ [ "1", "201", "MUSTERMANN Max", "SV Beispiel", "SVS", "0:31:12.4", "0:00:00.0" ] ]
        } ]
      } ]
    },
    "currentFinish" : {
      "classIndex" : 0,
      "rowIndex" : 0,
      "snapshotRevision" : 41
    },
    "finishHistory" : {
      "lastSequence" : 1,
      "hints" : [ {
        "sequence" : 1,
        "sourceRevision" : 41,
        "classIndex" : 0,
        "className" : "H30",
        "rowIndex" : 0,
        "headers" : [ "Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Laufzeit", "Rückstand" ],
        "row" : [ "1", "201", "MUSTERMANN Max", "SV Beispiel", "SVS", "0:31:12.4", "0:00:00.0" ],
        "roundOrHeat" : 0,
        "origin" : "pointer"
      } ]
    },
    "message" : null
  },
  "presentation" : {
    "showClub" : true,
    "showAssociation" : true,
    "showNation" : false,
    "showShooting" : true,
    "showPublicMessages" : false,
    "event" : { "title" : "Beispiellauf", "place" : "Musterberg", "date" : "21.11.2031",
                "origins" : { "title" : "OPERATOR", "place" : "IMPORT_WTK", "date" : "IMPORT_WTK" } }
  }
}
```

Zeitstempel sind ISO 8601 in UTC; die Zahl der Nachkommastellen schwankt.

### Kopffelder

| Feld | Bedeutung |
|---|---|
| `apiVersion` | Version des Antwortformats, `1` |
| `type` | `"snapshot"`; bei `/api/v1/startlist` `"startlist"` |
| `channelId` | Kanal dieses Live Servers, meist `"local"`, bei mehreren Wettkämpfen auf einem Server der Name des Wettkampfs |
| `streamId` | Lauf der Bridge, aus dem der Stand stammt; nach einem Neustart der Bridge und nach „Neuer Wettkampf“ ein anderer Wert. `null`, solange keine Bridge verbunden ist oder noch nie ein Stand ankam |
| `sourceRevision` | Revision der Bridge zu diesem Stand, nur innerhalb derselben `streamId` vergleichbar; `-1`, solange nie ein Stand ankam |
| `publicationRevision` | zählt die Veröffentlichungen dieses Live Servers; beginnt nach dessen Neustart wieder bei 0 |

### Zeitblock `time`

| Feld | Bedeutung |
|---|---|
| `competitionTime` | Wettkampfzeit aus WinLaufen, unverändert, Tageszeit ohne Datum. `null`, wenn WinLaufen nicht verbunden ist, keine Uhr sendet oder seit mehr als vier Sekunden kein Uhrtelegramm kam |
| `competitionTimeZone` | Zeitzone, in der `competitionTime` für die Differenzen unten gelesen wird, als IANA-Name; ohne Einstellung `Europe/Berlin` ([Wettkampf-Zeitzone](INSTALLATION.md#wettkampf-zeitzone)) |
| `competitionTimeZoneSource` | `CONFIGURED`: an der Bridge eingestellt, auch über die ältere Systemproperty `-Dwinlaufen.competition.timezone`. `APPLICATION_DEFAULT`: nichts oder ein unbrauchbarer Wert eingestellt; dann gilt `Europe/Berlin`, nie die Zone des Rechners |
| `clockChangedAt` | wann der Live Server den aktuellen Wert der Wettkampfzeit zuerst gesehen hat. Bleibt nach dem Ende der Uhr stehen |
| `clockSampleRevision` | Zahl der Uhrtelegramme in diesem Lauf der Bridge; steigt auch, wenn WinLaufen denselben Wert wiederholt |
| `bridge`, `liveServer` | Messung beim Empfang des letzten Uhrtelegramms, je in der Bridge und im Live Server, siehe unten |
| `apiGeneratedAt` | Systemzeit des Live Servers beim Erzeugen dieser Antwort; immer gesetzt |

Ohne aktuelle Uhr sind die übrigen Felder außer `apiGeneratedAt` `null`;
`clockChangedAt` behält seinen letzten Wert.

Jede Messung `bridge` und `liveServer` hat vier Felder:

| Feld | Bedeutung |
|---|---|
| `systemTimeAtReceipt` | Systemuhr dieses Rechners beim Empfang. Keine garantierte UTC: Eine Rechneruhr kann falsch gehen |
| `competitionMinusReferenceMs` | Wettkampfzeit minus `systemTimeAtReceipt` in Millisekunden, positiv, wenn die Wettkampfzeit vorausläuft; auf (−12 h, +12 h] gebracht, damit Mitternacht richtig zählt. `null`, wenn keine Differenz bildbar war |
| `referenceStatus` | `SYNCHRONIZED`, `UNVERIFIED` oder `UNAVAILABLE`. Heute immer `UNVERIFIED`: Ob die Rechneruhr stimmt, ist nicht feststellbar. Das ist der Normalfall, auch ohne Internet, und kein Fehler |
| `referenceSource` | woher die Zeitstempel stammen, `SYSTEM_CLOCK` |

Grenzen:

- Die WinLaufen-Uhr hat Sekundenauflösung. Wann WinLaufen innerhalb der
  Sekunde umschaltet und sendet, ist unbekannt. Eine einzelne Differenz ist
  deshalb kein Uhrenfehler des WinLaufen-PCs und kein Offset, den eine
  Anwendung ungeprüft als Korrektur anwenden sollte.
- Aus dem Abstand der beiden `systemTimeAtReceipt` folgt keine
  Übertragungsdauer, solange nicht beide Rechneruhren nachweislich
  übereinstimmen.
- `clockChangedAt` zeigt nicht, ob noch Daten fließen; eine Wettkampfzeit darf
  stillstehen. Dafür gibt es `connection`.

### Verbindung `connection`

`status` fasst die Kette WinLaufen → Bridge → Live Server zusammen. Die Namen
`WINLAUFEN_DISCONNECTED` und `winlaufen` gelten ebenso für WinSpringen; sie
meinen die Quelle, mit der die Bridge verbunden ist.

| `status` | Bedeutung | Was lesbar bleibt |
|---|---|---|
| `CONNECTED` | WinLaufen ist mit der Bridge verbunden, die Bridge liefert an diesen Live Server. Ob eine Wettkampfzeit kommt, zeigt `time.competitionTime` | alles |
| `WINLAUFEN_DISCONNECTED` | Bridge und Live Server laufen, die Bridge erreicht WinLaufen nicht | Ergebnisse und Startliste; Wettkampfzeit und Messungen sind `null` |
| `BRIDGE_DISCONNECTED` | dieser Live Server hat keine Verbindung zu einer Bridge | der zuletzt empfangene Stand mit der letzten Wettkampfzeit; `streamId` ist `null` |
| `NO_STATE` | seit dem Start dieses Live Servers kam noch kein Stand an | nur `apiGeneratedAt` |
| `STALE` | nur mit einer Bridge bis 0.5.0: verbunden, aber vier Sekunden ohne Uhr | alles |

| Feld | Bedeutung |
|---|---|
| `winlaufen` | was die Bridge über WinLaufen meldet: `CONNECTED`, `DISCONNECTED`, mit einer Bridge bis 0.5.0 auch `STALE`. Ohne Bridge der zuletzt gemeldete Wert |
| `bridge` | `CONNECTED`, solange eine Bridge mit diesem Live Server verbunden ist, sonst `DISCONNECTED` |
| `fresh` | Kurzform für `status == "CONNECTED"` |
| `stateAvailable` | ob schon einmal ein Stand ankam |
| `lastUpdateAt` | wann zuletzt ein Stand der Bridge ankam, gleich welchen Inhalts; `null`, solange keiner ankam |

Ein abgebrochener Datenstand wird nicht verworfen; `status` sagt, dass er
nicht mehr aktuell ist. Eine still abgerissene Netzverbindung zur Bridge
erkennt der Live Server erst nach etwa 10 bis 20 Sekunden; bis dahin altert
`lastUpdateAt`. Eine Anwendung, die Aktualität sicher erkennen muss, prüft
deshalb das Alter von `lastUpdateAt`.

### Wettkampfstand `state`

| Feld | Bedeutung |
|---|---|
| `health` | Zustand der Quelle für die Ergebnisanzeige: `CONNECTED` oder `DISCONNECTED`, auch ohne Bridge `DISCONNECTED`. Für die Diagnose gilt `connection` |
| `clock` | dieselbe Wettkampfzeit wie `time.competitionTime` |
| `competition` | Wettkampf und Ergebnistabellen; `null`, solange WinLaufen noch keinen Ergebnisblock gesendet hat, auch nach „Neuer Wettkampf“ |
| `currentFinish` | Zeiger auf den aktuellen Einlauf: `classIndex`, `rowIndex`, `snapshotRevision`; kein Rang und keine Zeit. `null`, solange keiner gemeldet wurde. Eine leere Tabelle ohne Einlauf ändert ihn nicht und erzeugt keinen Einlaufhinweis |
| `finishHistory` | Verlauf der Einlaufhinweise, [siehe unten](#einlaufhinweise-finishhistory) |
| `message` | Text einer WinLaufen-Nachricht oder `null`; an echten Wettkampfdaten bisher nicht belegt |

`competition`:

| Feld | Bedeutung |
|---|---|
| `type` | Wettkampfart wie von WinLaufen gemeldet; beobachtet `Standardwettkampf`, auch für Staffeln, und `Kombination 2. Rennen` für die Verfolgung |
| `evaluationMode` | Auswertungsart; beobachtet `1` nach Altersklassen, `2` nach Kategorien, `0` klassenunabhängig ([Auswertungsart](WINLAUFEN_PROTOCOL.md#auswertungsart)) |
| `classCount` | Anzahl der Klassen |
| `winSpringenPosition` | Wert von WinLaufen, unverändert |
| `roundOrHeat` | Runde des zuletzt empfangenen Blocks, gleich welcher Klasse; eine Korrektur in einer früheren Runde einer Klasse ändert sie nicht (#206) |
| `classes[]` | je Klasse `index`, `name`, `roundsOrTeamSize`, `snapshot` und `rounds`. `name` steht ohne Leerzeichen am Rand, wie `className` in den Einlaufhinweisen und in der Startliste (#177) |
| `classes[].snapshot` | jüngste Tabelle dieser Klasse: `revision`, `roundOrHeat`, `headers`, `rows`. Eine Korrektur in einer früheren Runde ersetzt nur deren Tabelle in `rounds`; sie ändert weder `snapshot` noch `currentFinish` und erzeugt keinen Einlaufhinweis. Als Korrektur gilt ein Block einer früheren Runde ohne neue Startnummer (#206). Ein Block, dessen Startnummern alle in Tabellen anderer Klassen stehen und keine in einer früheren Tabelle dieser Klasse, ändert nichts; WinLaufen und WinSpringen senden so nach „n“ oder „d“ die Tabelle einer anderen Klasse ([#222](WINLAUFEN_PROTOCOL.md#snapshot-semantik)) |
| `classes[].rounds` | je gelieferter Runde die jüngste Tabelle derselben Form, aufsteigend nach `roundOrHeat`; `[]`, solange kein Block vorliegt |

Eine Klasse ohne `snapshot` ist bekannt, hat aber noch keine Ergebnisse. Ein
`snapshot` mit leeren `rows` sagt ausdrücklich: aktuell keine Zeilen.

Jeder Abruf liefert den vollständigen aktuellen Stand, kein Protokoll von
Ereignissen. Eine spätere Tabelle darf vorhandene Zeilen ändern, etwa nach
einer Korrektur in WinLaufen. Ändern sich Wettkampfart, Auswertungsart oder
Klassenliste, entfallen die Tabellen der übrigen Klassen. Die bisherigen
Einlaufhinweise bleiben ([Einlaufhinweise](#einlaufhinweise-finishhistory)).
Einen Wechsel zu einem anderen Wettkampf erkennt Sprecher-Web nicht, weil
WinLaufen dafür kein Signal sendet. Bei gleicher Wettkampfart, Auswertungsart
und Klassenliste bleibt deshalb die Tabelle jeder Klasse, bis WinLaufen für sie
neu liefert.

**Neuer Wettkampf.** Den Wechsel kann der Bediener in Bridge Control ansagen.
Danach gilt: neuer `streamId`; `competition`, `currentFinish` und `message`
sind `null`, `connection.stateAvailable` ist `true`; der Verlauf der
Einlaufhinweise beginnt leer bei `lastSequence` 0; die Startliste ist leer
(`present: false`) oder die mitgegebene neue mit `generation` 1. Für eine
Anwendung sieht das aus wie ein Neustart der Bridge mit leerem Stand: Der
erste Abruf danach ist ein Ausgangsstand.

`name` ist der Bereich der gewählten Auswertungsart. Nach Kategorien oder
klassenunabhängig stimmt er nicht mit `className` der Startliste überein, die
Altersklassen nennt.

### Einlaufhinweise `finishHistory`

Jeder Ergebnisblock von WinLaufen zeigt auf eine Zeile. Sprecher-Web hält
diese Hinweise als Verlauf, damit keiner verloren geht, wenn mehrere in kurzer
Folge kommen:

| Feld | Bedeutung |
|---|---|
| `lastSequence` | Nummer des jüngsten Hinweises in diesem Lauf der Bridge |
| `hints[]` | die gehaltenen Hinweise, älteste zuerst |
| `hints[].sequence` | fortlaufende Nummer, innerhalb einer `streamId` lückenlos |
| `hints[].sourceRevision` | Revision des Blocks, alle Hinweise eines Blocks tragen dieselbe |
| `hints[].classIndex`, `className` | Klasse |
| `hints[].rowIndex` | Zeile der Tabelle zum Zeitpunkt des Blocks; weder Rang noch Startlistenposition |
| `hints[].headers`, `row` | Kopf und Zeile zum Zeitpunkt des Blocks; `row: []`, wenn der Zeiger keine Zeile traf |
| `hints[].roundOrHeat` | Runde des Blocks |
| `hints[].origin` | `pointer`: die Zeile, auf die WinLaufen zeigt. `table_new`: eine Startnummer, die in der vorigen Tabelle derselben Klasse und Runde fehlte |

- `table_new` gibt es, weil eine bestätigte Zeit in WinLaufen ohne eigenen
  Block bleiben kann. Solche Hinweise stehen vor dem `pointer` ihres Blocks,
  ohne Aussage zur Reihenfolge untereinander. Sie entstehen nur, wenn der
  Tabellenkopf eine Spalte `StNr` hat, keine Startnummer leer oder doppelt ist
  und es in diesem Lauf der Bridge schon eine Tabelle derselben Klasse und
  Runde gab.
- Kein `pointer` entsteht, wenn der Zeiger auf eine Zeile zeigt, die in der
  vorigen Tabelle derselben Klasse und Runde mit gleichem Kopf und gleichen
  Werten stand (`Rang` ausgenommen) und deren Startnummer dort schon einen
  gehaltenen Hinweis hat (#225). So sendet WinLaufen nach „d“ und WinSpringen
  beim erneuten Bestätigen einer Zeile; es ist niemand erneut eingelaufen.
  `currentFinish` folgt dem Zeiger trotzdem.
- Eine geänderte Zeit einer bekannten Startnummer und eine gelöschte Zeile
  ergeben keinen Hinweis. Kommt eine Startnummernkorrektur im selben Block wie
  eine weitere Bestätigung, erscheint die korrigierte Nummer als `table_new`.
- Ein Hinweis kann eine Korrektur oder eine Zwischenzeit sein. Ob er ein
  Zieleinlauf ist, entscheidet die Anwendung. Aktuelle Ergebnisse kommen aus
  `snapshot`, nicht aus älteren Hinweisen.
- Sprecher-Web erkennt einen Wettkampfwechsel nicht selbst (#254).
  Wettkampfart, Auswertungsart und Klassenliste ändern sich auch im laufenden
  Wettkampf
  ([Klassenliste und Wettkampfart](WINLAUFEN_PROTOCOL.md#klassenliste-und-wettkampfart-im-laufenden-wettkampf)),
  und der Strom nennt den Wettkampf nicht. Kein Block leert deshalb den
  Verlauf; das tut nur „Neuer Wettkampf“ (siehe unten). `classIndex` und
  `className` eines Hinweises nennen die Klasse zum Zeitpunkt seines Blocks.
- Gehalten werden höchstens 256 Hinweise und 262 144 JSON-Zeichen, die
  ältesten entfallen zuerst. `lastSequence` zählt auch einen Hinweis mit, der
  zu groß zum Halten ist. Fehlt der Anschluss an die zuletzt gelesene
  `sequence`, ist die Lücke erkennbar.
- Nach einer Wiederverbindung oder einem Neustart des Live Servers kommen die
  gehaltenen Hinweise erneut; die Anwendung erkennt sie am Paar
  `(streamId, sequence)`. Ein neuer `streamId` beginnt einen neuen Verlauf; der
  erste Abruf danach ist ein Ausgangsstand, keine Folge neuer Einläufe.
- Was die Bridge während einer Unterbrechung zu WinLaufen nicht empfangen hat,
  fehlt auch im Verlauf.

### Startlisten-Metadaten `startList`

| Feld | Bedeutung |
|---|---|
| `present` | ob eine Startliste vorliegt |
| `originStreamId` | Lauf der Bridge, aus dem diese Startliste stammt; kann kurz nach einem Neustart der Bridge vom äußeren `streamId` abweichen |
| `generation` | Zähler der Bridge, steigt mit jedem Import, auch bei gleichem Inhalt, und mit jeder Änderung der Freigabe von Heats ([Techniksprint](#techniksprint)); nur zusammen mit `originStreamId` vergleichbar; `0` ohne Liste |
| `source` | Art des letzten Imports: `IMPORT_CSV` (CSV oder TXT), `IMPORT_XLSX` oder `IMPORT_WTK` (Wettkampfdatei); `null` ohne Liste |
| `sourceLabel` | Dateiname des letzten Imports; `null` ohne Liste |
| `entryCount`, `classCount` | Anzahl der Einträge und der Klassen |

### Anzeigeeinstellungen `presentation`

`showClub`, `showAssociation`, `showNation`, `showShooting` und
`showPublicMessages` steuern, welche Spalten und Nachrichten die
Ergebnisanzeige im Browser zeigt. Sie filtern keine Daten; eine Anwendung kann
sie übernehmen oder ignorieren.

`event` (#193) ist die Veranstaltung, wie die Ergebnisanzeige sie über den
Reitern zeigt: `title`, `place` und `date` als Text, so wie eingegeben, ohne
Leerzeichen am Rand und ohne weitere Prüfung. Auch `date` ist Anzeigetext, kein
Datumswert; eine Anwendung kann ihn nicht umformatieren. Ein nicht gesetzter
Wert ist `""`. `origins` nennt je Wert die Herkunft:

- `OPERATOR`: vom Bediener in Bridge Control eingetragen; geht vor.
- `IMPORT_WTK`: aus der importierten Wettkampfdatei, aus dem Listenkopf
  „Ergebnisliste“, ist der leer, aus „Startliste“
  ([Ausschreibungsdaten](#wettkampfdatei-und-ausschreibungsdaten)).
- `null`: der Wert ist nicht gesetzt.

Die Bridge löst beide Quellen auf; eine Anwendung übernimmt das Ergebnis. Ist
keiner der drei Werte gesetzt, ist `event` `null`; fehlt der Schlüssel, kennt
der Live Server das Feld nicht. Eine neue Wettkampfdatei bringt ihre Werte und
löscht die Einträge des Bedieners, ebenso „Neuer Wettkampf“. Ein
Startlisten-Export enthält keine Veranstaltung und lässt sie stehen.

## GET /api/v1/startlist

Die vollständige Startliste. Antwort `200`, Kopf wie bei `/api/v1/state`.
Die Antwort enthält auch `time` und `connection` wie `/api/v1/state`, gültig
für diesen Abruf, nicht für den Zeitpunkt des Imports. Beispiel ohne diese
beiden Blöcke:

```json
{
  "apiVersion" : 1,
  "type" : "startlist",
  "channelId" : "local",
  "streamId" : "b7f1c2",
  "present" : true,
  "originStreamId" : "b7f1c2",
  "generation" : 2,
  "source" : "IMPORT_CSV",
  "sourceLabel" : "Startliste.csv",
  "entryCount" : 2,
  "classCount" : 2,
  "entries" : [ {
    "bib" : "201",
    "className" : "H30",
    "startTime" : "09:30:00",
    "lastName" : "Mustermann",
    "firstName" : "Max",
    "club" : "SV Beispiel",
    "association" : "SVS",
    "course" : "10 km",
    "birthYear" : "1990",
    "gender" : "M",
    "nation" : "GER",
    "teamName" : "",
    "members" : [ ]
  }, {
    "bib" : "1",
    "className" : "Staffel",
    "startTime" : "10:00:00",
    "lastName" : "",
    "firstName" : "",
    "club" : "SV Höhenweg",
    "association" : "SVS",
    "course" : "3x5 km",
    "birthYear" : "",
    "gender" : "",
    "nation" : "GER",
    "teamName" : "Waldläufer I",
    "members" : [
      { "position" : 1, "firstName" : "Anna", "lastName" : "MUSTER", "club" : "SV Höhenweg" },
      { "position" : 3, "firstName" : "Clara", "lastName" : "PROBE", "club" : "" }
    ]
  } ]
}
```

Die Metadaten bedeuten dasselbe wie [`startList`](#startlisten-metadaten-startlist)
in `/api/v1/state`. Dazu kommen `sources` und `competitionInfo`
([Wettkampfdatei](#wettkampfdatei-und-ausschreibungsdaten)). Jeder Eintrag hat
genau diese Felder, aus dem WinLaufen-Export oder aus der Wettkampfdatei:

| Feld | Inhalt |
|---|---|
| `bib` | Startnummer als Zeichenkette: `0012`, `12` und `A12` sind verschiedene Startnummern |
| `className` | Klasse |
| `startTime` | Startzeit als Tageszeit `H:MM:SS` oder `HH:MM:SS`, wie geliefert. Bruchteile der Sekunde nur, wenn die Quelle echte liefert, etwa Zehntel (`12:00:45.3`) oder Hundertstel (`12:00:25.37`); ein Bruchteil aus lauter Nullen entfällt (`12:00:45.0` wird `12:00:45`) |
| `lastName`, `firstName` | Name |
| `club`, `association` | Verein, Verband |
| `course` | Strecke |
| `birthYear` | Jahrgang |
| `gender` | Geschlecht |
| `nation` | Nation |
| `teamName`, `members` | Staffel, sonst `""` und `[]` |
| `heatStartTimes` | veröffentlichte Startzeiten je Heat bei Wettkampfarten mit Heats, Index = `roundOrHeat`, nicht freigegebene als `""`; sonst `[]` ([Techniksprint](#techniksprint)) |
| `computed` | Felder, die die Bridge aus der Wettkampfdatei berechnet hat: `className`, `startTime`, `course`, `heatStartTimes`; `[]` für übernommene Werte. Eine im Startprotokoll erfasste Startzeit ist übernommen, nicht berechnet; `heatStartTimes` steht dort, sobald mindestens eine Heat-Startzeit berechnet ist |

- Leere Felder sind `""`, nicht `null`. Das gilt auch für eine Startzeit, die
  die Bridge aus der Wettkampfdatei nicht belegt berechnen kann. `teamName` und `members` sind nur
  `null`, wenn eine Bridge vor 0.5.0 sie nicht geliefert hat.
- `entries` steht in der Reihenfolge des Exports, weder sortiert noch
  gruppiert. Aus der Wettkampfdatei allein ist sie nach Startnummer geordnet.
- Es gibt keine Teilnehmer-ID. Eindeutig ist das Paar `(className, bib)`;
  dieselbe Startnummer in verschiedenen Klassen ist erlaubt.
- Ohne Startliste: `present: false`, `generation: 0`, `entries: []`.
- Eine neue Startliste übernimmt eine Anwendung erst, wenn `originStreamId`
  und `generation` mit `startList` aus `/api/v1/state` übereinstimmen.

### Wettkampfdatei und Ausschreibungsdaten

Seit #158 kann Bridge Control auch die Wettkampfdatei von WinLaufen (`.wtk`)
importieren. Wie ein Export ersetzt sie die Startliste vollständig. Nur ihre
Ausschreibungsdaten bleiben erhalten, wenn danach ein Export importiert wird.

```json
"sources" : [
  { "source" : "IMPORT_CSV", "sourceLabel" : "Startliste.csv", "importedAt" : "2031-11-21T08:40:00Z" },
  { "source" : "IMPORT_WTK", "sourceLabel" : "Beispiel.wtk", "importedAt" : "2031-11-21T08:10:00Z" }
],
"competitionInfo" : {
  "season" : "2032", "sport" : "Langlauf",
  "listHeads" : [ { "list" : "Startliste", "listName" : "Startliste", "organizer" : "SV Beispiel",
                    "association" : "SVS", "title" : "Beispiellauf", "place" : "Musterberg",
                    "date" : "21.11.2031", "dateLine2" : "" } ],
  "correctnessName" : "Erika Beispiel", "receiptDate" : "",
  "officials" : [ { "label" : "JURY", "value" : "Max Muster" } ],
  "technical" : [ ], "competitionData" : [ ], "other" : [ ],
  "logos" : [ { "slot" : "header1", "fileName" : "logo.png" } ],
  "xmlHeader" : { "sector" : "CC", "…" : "…", "extra" : [ ] },
  "fisLive" : { "eventName" : "", "…" : "…", "free" : [ ] }
}
```

`sources`:

- Zuerst die Datei der Einträge, also der letzte Import (gleich `source` und
  `sourceLabel`). Stammen die Ausschreibungsdaten aus einer früher importierten
  Wettkampfdatei, folgt sie als zweiter Eintrag. `importedAt` ist der Zeitpunkt
  des Imports in UTC.
- Ohne Wettkampfdatei steht dort nur der letzte Export, mit `importedAt: null`.
  Ohne Startliste ist `sources` leer.

So entstehen die Einträge:

- Aus der Wettkampfdatei berechnet die Bridge Klasse, Startzeit und Strecke nach
  den Regeln von WinLaufen, auch die Startzeit eines Jagdstarts
  ([Regeln](WINLAUFEN_PROTOCOL.md#wettkampfdatei-wtk)). Sie stehen in
  `computed`.
- Was nicht belegt ist, bleibt leer, statt geschätzt zu werden. Teilnehmer, für
  die WinLaufen keine Klasse zeigt, übernimmt die Bridge nicht; Bridge Control
  nennt ihre Zahl beim Import.
- Jeder Import ersetzt alle Einträge; aus einer früheren Datei bleibt keiner.
  Nach einem Export gelten dessen Werte, `computed` ist dann `[]`. Die
  berechneten Jagdstartzeiten stehen dort, wenn die Wettkampfdatei zuletzt
  importiert wurde.
- Die Ausschreibungsdaten fallen erst mit einer neuen Wettkampfdatei oder mit
  „Neuer Wettkampf“ weg.

`competitionInfo` enthält die Ausschreibungsdaten aus „Ausschreibungsdaten
editieren“ der Wettkampfdatei:

- Die Werte sind unverändert aus WinLaufen, Text wie eingegeben, ohne Prüfung
  und ohne Gewähr. Die Bridge trifft keine Auswahl; eine Anwendung entscheidet
  selbst, was sie verwendet.
- Leer ausgefüllte Werte sind `""`. `null` steht für einen Wert, den die
  Bridge in der Datei nicht findet: `xmlHeader`, `fisLive` und einzelne Felder
  darin fehlen in Dateien älterer WinLaufen-Versionen.
- Ohne Wettkampfdatei ist `competitionInfo` `null`.

| Feld | Inhalt |
|---|---|
| `season`, `sport` | Saison und Sportart der Wettkampfdatei |
| `listHeads` | die Listenköpfe aller sieben Listen des aktuellen Wettkampfs: `list` (Meldeliste, Startliste, Ergebnisliste, Pokal-Wertung, Vereins-Pokal-Wertung, 220-Punkte-Wertung, Schießfehlerauswertung), `listName` (Listenbezeichnung), `organizer`, `association`, `title`, `place`, `date`, `dateLine2`. Die Listen können sich unterscheiden; eine Anwendung wählt die passende |
| `correctnessName` | „Für die Richtigkeit“ der Ergebnisliste |
| `receiptDate` | Quittungsdatum |
| `officials`, `technical`, `competitionData`, `other` | Karten Kampfgericht, Technische Daten, Wettkampfdaten, Sonstige Daten: je bis zu zwölf Paare `label`/`value` in der Reihenfolge des Dialogs; auch die Bezeichnungen sind in WinLaufen editierbar. Ein Paar mit leerer Bezeichnung und leerem Wert entfällt |
| `logos` | belegte Logoplätze `header1`, `footer1`, `header2`, `footer2`, `resultList`, `receipts`, je nur mit dem Dateinamen, nie mit dem Pfad des Zeitnahmerechners |
| `xmlHeader` | Karte XML-Header: `sector`, `gender`, `season`, `codex`, `nation`, `discipline`, `category`, `day`, `month`, `year`, `eventName`, `place` und zwölf weitere Felder in `extra` |
| `fisLive` | Karte FIS-Live: `eventName`, `competitionName`, `location`, `category`, `competition`, `gender`, `course`, fünf unbeschriftete Felder in `free`, `distanceKm`, `year`, `month`, `day`, `hour`, `minute`, `weather`, `temperatureAir`, `wind`, `temperatureSnow`, `snowCondition`, `humidity` |

Die Ausschreibungsdaten enthalten Namen aus Kampfgericht und Jury. Sie sind
wie die Startliste ohne Anmeldung lesbar
([Einsatzgrenzen](INSTALLATION.md#web-view-und-read-api-sind-ohne-anmeldung-lesbar)).

### Techniksprint

WinLaufen führt einen Techniksprint, „Alpine Fahrformen“ und „Target Sprint“
in bis zu vier Heats durch, jeden mit eigenen Startzeiten (#189). `heatStartTimes`
nennt je Eintrag die **veröffentlichten** Startzeiten der Heats (#199):

```json
"startTime" : "17:40:00",
"heatStartTimes" : [ "17:40:00", "18:00:01.20", "", "" ]
```

- Der Index ist `roundOrHeat` der Ergebnistabellen: `[0]` ist Heat 1, `[1]`
  Heat 2. `startTime` ist die Zeit von Heat 1.
- **Jede nicht leere Zeit ist ein veröffentlichter Start.** Ein Heat, der nicht
  freigegeben ist, steht als `""` an seiner Stelle; der Index bleibt
  `roundOrHeat`, auch bei einer Lücke (`["17:40:00", "", "19:00:00", ""]`).
  `startTime` ist `""`, solange Heat 1 nicht freigegeben ist.
- **Teilnehmer, Startnummern und Klassen** erscheinen sofort mit dem Import,
  auch ohne freigegebenen Heat, dann ohne Startzeiten.
- **Warum eine Freigabe:** WinLaufen füllt jeden Heat mit Startzeiten, auch
  ungenutzte, mit seiner Werkseinstellung (Heat n beginnt um 10:00 + (n − 1)
  × 30 min). Eine Zahl der Heats speichert WinLaufen nicht, weder im Export
  noch in der Wettkampfdatei; an der Sprecher-PC-Schnittstelle stehen keine
  Startzeiten. Welche Heats stattfinden, ist aus den Daten allein nicht zu
  erkennen, und die Bridge schätzt es nicht aus den Werkseinstellungen.
- **Freigegeben** ist ein Heat, wenn der Bediener ihn in Bridge Control
  freigibt, wenn WinLaufen Ergebnisse für ihn liefert (bei diesen
  Wettkampfarten und einer Klasse der Startliste) oder wenn die importierte
  Datei eine erfasste Startzeit in ihm enthält. Die Freigabe bleibt beim
  Import eines Exports; der Import einer Wettkampfdatei und „Neuer Wettkampf“
  setzen sie zurück, Heats mit Ergebnissen gibt die Bridge danach wieder frei. Eine geänderte Freigabe ist eine
  neue `generation`; eine zurückgenommene steht als `""` am weiter gelieferten
  Eintrag.
- Eine im Startprotokoll erfasste Startzeit ersetzt die geplante nur in ihrem
  Heat, mit Hundertsteln wie erfasst.
- Ohne Heat-Startzeiten in der Quelle ist die Liste `[]` und keine Freigabe
  nötig; die Startliste erscheint wie bei jeder anderen Wettkampfart sofort
  vollständig.
- Ergebnisse brauchen keine Freigabe. Sie stehen immer vollständig in
  `state`, auch für einen Heat ohne veröffentlichte Startzeiten.

In den Ergebnistabellen gilt bei diesen Wettkampfarten (`state.competition.type`
gleich `"Techniksprint"`, `"Alpine Fahrformen"` oder `"Target Sprint"`):

- `roundOrHeat` ist der Heat, bei 0 beginnend. Jede Heat-Tabelle ist ein
  eigenes Ergebnis.
- `Gesamtzeit` ist die Laufzeit des Heats ab dessen Startzeit, der erfassten,
  sonst der geplanten, plus die Strafzeit für die Fahrfehler dieses Heats,
  wenn in WinLaufen eine Zeit je Fehler eingestellt ist. Rang und Rückstand
  rechnet WinLaufen danach. Nur ohne Strafzeit ist die Startzeit des Heats aus
  `heatStartTimes` plus `Gesamtzeit` die Zielzeit als Uhrzeit.
- Ein nachgetragener Fahrfehler kommt erst mit dem nächsten Ergebnisblock
  derselben Klasse und desselben Heats an.
- `roundsOrTeamSize` sagt nichts über die Zahl der Heats. WinLaufen liefert
  weder die Zahl der Heats noch den laufenden Heat, weder die Zahl der
  Fahrfehler noch die Strafzeit getrennt, und keine Wertung über mehrere
  Heats; die steht nur in der Ergebnisliste von WinLaufen.

### Staffeln

Eine Staffel ist **ein Eintrag je Mannschaft**. `teamName` ist der
Mannschaftsname, `lastName` und `firstName` sind leer. `members` nennt die
Läufer mit `position`, `firstName`, `lastName` und `club`.

- `position` ist die Nummer der Spaltengruppe im Export, bei 1 beginnend. Eine
  leere Gruppe ergibt kein Mitglied, die Nummern werden nicht neu gezählt: Im
  Beispiel fehlt Position 2.
- Ein Mitglied hat keine eigene Startnummer. In den Ergebnistabellen ist `StNr`
  die Nummer der Staffel.
- Eine Anwendung, die `teamName` nicht auswertet, sieht bei einer Staffel
  einen leeren Namen.

## GET /api/v1/events

Ein Ereignisstrom nach dem Standard Server-Sent Events. Antwortkopf:
`Content-Type: text/event-stream; charset=utf-8`, `Cache-Control: no-cache`,
`X-Accel-Buffering: no`.

| Ereignis | Wann | Was die Anwendung tut |
|---|---|---|
| `hello` | sofort nach dem Verbinden, auch nach jedem Wiederverbinden | `/api/v1/state` und, wenn nötig, `/api/v1/startlist` lesen |
| `state` | bei jeder Veröffentlichung des Stands: jedes Uhrtelegramm, jedes Ergebnis, jede Korrektur, auch ein Abriss der Bridge-Verbindung | `/api/v1/state` lesen |
| `startlist` | bei jeder Veröffentlichung einer Startliste | `/api/v1/startlist` lesen |
| `: ping` | Kommentar nach 2 Sekunden ohne andere Nachricht | nichts; hält einen Lese-Timeout frisch |

- Die Ereignisse tragen nur Revisionen (`publicationRevision`,
  `sourceRevision`, `streamId`, `generation`, `originStreamId`). Sie sagen
  nichts über Start, Einlauf oder Ergebnis aus.
- `publicationRevision` steigt innerhalb einer Verbindung und beginnt nach
  einem Neustart des Live Servers neu. Verglichen wird nur innerhalb einer
  Verbindung; jedes `hello` heißt neu lesen. Eine Wiederaufnahme über
  `Last-Event-ID` gibt es nicht.
- Liest eine Anwendung langsam, fasst der Live Server Ereignisse zusammen.
  Blockiert ein Schreiben länger als 10 Sekunden, trennt er die Verbindung;
  die Anwendung verbindet nach `retry` neu.
- Angaben, die sich ohne neue Veröffentlichung ändern, etwa `apiGeneratedAt`,
  lösen kein Ereignis aus.
- Live Server vor 0.5.1 antworten mit `404`. Eine Anwendung, die auch dort
  laufen soll, fragt dann regelmäßig ab.

Hinter einem Reverse Proxy darf der Strom weder gepuffert noch komprimiert
werden ([HTTPS über einen Reverse Proxy](INSTALLATION.md#https-über-einen-reverse-proxy)).

## Größe und Last

| Antwort | Gemessen | mit Version |
|---|---|---|
| `/api/v1/state` ohne Ergebnisse | etwa 1,3 KB, unabhängig von der Größe der Startliste | 0.5.2 |
| `/api/v1/state` mit Ergebnissen | 300 Teilnahmen in 10 Klassen mit 256 Einlaufhinweisen: etwa 136 000 Zeichen bei einer Zeitnahme je Läufer, etwa 197 000 bei drei | 0.5.0, ohne `origin` |
| `/api/v1/startlist` | etwa 418 KB bei 1 978 Teilnehmern in 46 Klassen | vor 0.4.1, ohne `teamName` und `members` |
| `/api/v1/startlist`, Zusatz aus der Wettkampfdatei | `computed` mit allen drei Feldern: 46 Zeichen je Eintrag, bei 10 000 Einträgen etwa 0,46 MB; `competitionInfo` vollständig ausgefüllt: etwa 4,5 KB | #158 |
| `/api/v1/startlist`, Techniksprint | `heatStartTimes` mit vier Heats: 63 Zeichen je Eintrag, mit Hundertsteln 75; dazu 17 in `computed` | #189 |

Ein Abruf liest nur den Stand im Speicher des Live Servers, ohne Rückfrage bei
Bridge oder WinLaufen und ohne Dateizugriff.

## HTTP-Verhalten und Grenzen

- Nur `GET`. Eine andere Methode ergibt `405`, ein unbekannter Pfad `404`. Ein
  Live Server ohne Daten antwortet mit `200` und `connection.status`
  `NO_STATE`; einen Fehlercode für „keine Daten“ gibt es nicht.
- `Cache-Control: no-store`, kein `ETag` und kein `304`: Jede Antwort trägt die
  aktuelle Wettkampfzeit und den aktuellen Verbindungszustand, auch eine
  unveränderte Startliste.
- **Keine CORS-Freigabe.** Eine Webseite, die von einer anderen Adresse
  geladen wurde, darf die Antworten im Browser nicht lesen. Browserbasierte
  Grafiken lesen die Daten deshalb über einen eigenen Dienst oder über einen
  Reverse Proxy unter derselben Adresse wie die Grafikseite.
- Lesen kann jeder, der den Port erreicht, ohne Anmeldung. Die Startliste ist
  damit vollständig lesbar, auch Spalten, die die Ergebnisanzeige ausblendet
  ([Einsatzgrenzen](INSTALLATION.md#web-view-und-read-api-sind-ohne-anmeldung-lesbar)).
- Über `http` ist die Übertragung unverschlüsselt; verschlüsselt mit `https`
  über einen Reverse Proxy.

## Versionen

`/api/v1/` versioniert das Antwortformat, nicht das Produkt. Innerhalb von
`v1` kommen nur Felder, Endpunkte und Werte hinzu; eine Anwendung ignoriert
unbekannte Felder und verlässt sich nicht auf die Reihenfolge. Eine
Umbenennung oder Entfernung käme erst mit `v2`.

Felder, die später hinzukamen, sind `null`, wenn eine ältere Bridge den Live
Server beliefert: `classes[].snapshot.roundOrHeat`, `classes[].rounds` und
`hints[].roundOrHeat` vor 0.5.0, `finishHistory` vor 0.4.3, `origin` vor 0.5.1,
`teamName` und `members` vor 0.5.0. `null` heißt dort „nicht geliefert“, nicht
„leer“. Von einer Bridge vor #158 ist `computed` `[]`, `sources` nennt nur den
letzten Import mit `importedAt: null`, und `competitionInfo` ist `null`. Von
einer Bridge vor 0.5.5 ist `heatStartTimes` `[]` (#189). Welche Versionen von Bridge und Live Server zusammen laufen, steht
unter [Upgrade-Reihenfolge](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern).

## Interne Endpunkte

Die übrigen Endpunkte dienen der Ergebnisanzeige im Browser und der Bridge.
Für eigene Anwendungen sind sie nicht gedacht; beschrieben sind sie in den
[Architekturentscheidungen](MODULAR_ARCHITECTURE.md#13-http--und-websocket-schnittstellen):

| Port | Endpunkt | Zweck |
|---|---|---|
| 44440 | `GET /`, `/viewer`, `/renderer`, `/assets/ui-tokens.css`, `/assets/viewer.css`, `/assets/viewer.js`, `/api/v1/runtime` | [Web Viewer](MODULAR_ARCHITECTURE.md#web-viewer) |
| 44441 | WebSocket `/live/v1` | [Browser-WebSocket](MODULAR_ARCHITECTURE.md#browser-websocket-livev1) der Ergebnisanzeige |
| 44441 | WebSocket `/bridge/v1/channels/<channel>` | [Bridge-Ingest](MODULAR_ARCHITECTURE.md#bridge-ingest), nur für die Bridge |
| 44442 | `/api/v1/config`, `/api/v1/status` und weitere | [Bridge Control API](MODULAR_ARCHITECTURE.md#bridge-control-api), Verwaltung der Bridge |
