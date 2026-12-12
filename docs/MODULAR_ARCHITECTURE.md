# Modulare Zielarchitektur: Bridge, Live Server und Web Viewer

Zielgruppe: Entwickler und Integratoren.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

Status: implementierte und verbindliche Architektur, umgesetzt im
Refactoring-Block auf Basis des Checkpoints `6481a3b`. Der Weg vom früheren
Monolithen dorthin ist nicht mehr Teil dieses Dokuments — siehe Git-Historie.

## 1. Scope

Drei fachliche Ebenen, zwei unabhängig installierbare Java-Runtimes:

- **Bridge** — liest proprietäre Quellen, erzeugt den kanonischen Live-State.
- **Live Server** — nimmt den Bridge-Vertrag entgegen, veröffentlicht den
  State.
- **Web Viewer** — zeigt ausschließlich die öffentliche Live-Server-Sicht.

Unverändert: TCP/4444 read-only, Java-Serialisierungsreferenzen,
ObjectInputFilter, Clock-/Heartbeat-Regeln, vollständige Klassensnapshots,
dynamische Header, Current Finish, Biathlon-Schießen, Nachrichten. Keine
WinSpringen-Annahmen und **kein** angenommenes Startlistenprotokoll auf
TCP 4444: Startlisten kommen als Dateiexport über Bridge Control und sind
Veranstalterdaten, nicht Quelldaten (§5.1).

Nicht Teil dieses Scopes: persönliche Browseroptionen, Remote-Output-
Produkte, Datenbank, Broker, komplexe PKI. SELFHOST und RICHTER_PROJECTS
erhalten vorerst denselben technischen Zielvertrag; produktive
Bereitstellung/Betrieb bleibt gesonderte Arbeit.

## 2. Begriffe

- **Bridge** — Backend beim Veranstalter/an der Zeitnahme. Einzige Instanz,
  die WinLaufen (oder künftige proprietäre Quellsysteme) kennt. Besitzt
  einzige Veranstalter-Konfiguration, kanonischen State, 0..n unabhängige
  Output-Verbindungen.
- **Live Server** — unabhängig betreibbares Backend für lokale/LAN/
  öffentliche Verteilung. Kennt nur den Bridge-Live-Server-Vertrag, hält
  zuletzt akzeptierten veröffentlichten State, bedient Browser über HTTP und
  WebSocket.
- **Web Viewer** — vom Live Server ausgeliefertes Browser-Frontend (HTML/
  CSS/JS). Ersetzt den früheren Begriff „Renderer".
- **Bridge Control** — einzige Veranstalter-Oberfläche, Teil der Bridge.
  Konfiguriert Quelle, Output Targets, Presentation Config. Ist nicht der
  Web Viewer und keine Live-Server-Administration.

## 3. Implementierte modulare Architektur

```mermaid
flowchart LR
    SRC[WinLaufen<br/>später verifizierte Quellen] -->|TCP 4444, read-only| BA[Bridge Source Adapter]
    BA --> CBS[Canonical Bridge State<br/>memory-only]
    CUI --> SLS[Canonical StartList<br/>persistent]
    SLS --> OT
    BC[Bridge Config Store] --> BA
    BC --> OT[Output Target Manager]
    BC --> CBS
    CUI[Bridge Control<br/>HTTP 44442] --> BC
    CBS --> OT
    OT -->|eigene ausgehende WS-Verbindung| LS1[LOCAL Live Server]
    OT -->|eigene ausgehende WSS-Verbindung| LS2[SELFHOST Live Server]
    OT -->|eigene ausgehende WSS-Verbindung| LS3[RICHTER_PROJECTS Live Server]
    LS1 --> PSL1[Published StartList<br/>memory-only]
    PSL1 --> API1
    LS1 --> PSS1[Published State]
    LS2 --> PSS2[Published State]
    LS3 --> PSS3[Published State]
    PSS1 --> API1[Public HTTP/API + Browser WS]
    API1 --> WV1[Web Viewer]
```

Verbindliche Regeln:

- Nur Source Adapter kennen proprietäre Protokolle.
- Der kanonische Bridge-State ist outputneutral.
- Jeder konfigurierte Output besitzt Adapterinstanz, Worker,
  Verbindungszustand, Retry und Resync unabhängig von allen anderen Outputs.
- Der Live Server importiert nur das Contract-Modul, nie das Bridge-Modul.
- Der Web Viewer wird nur vom Live Server ausgeliefert und kennt nur dessen
  öffentliche API.
- LOCAL verwendet exakt denselben Output-Adapter und Vertrag wie ein
  entferntes Ziel. Lediglich Endpoint, TLS-Policy und Credentials sind
  Konfiguration.

## 4. Prozess- und Installationsgrenzen

Mindestens zwei ausführbare Runtime-Artefakte:

- `winlaufen-web-bridge` — Source Adapter, Canonical State, Fan-out, Bridge
  Config Store, Bridge Control.
- `winlaufen-web-live-server` — Contract-Empfang, Published State, Public
  API, Browser-WebSocket, statischer Web Viewer.
- `winlaufen-web-contract` — kleine Bibliothek, kein Prozess.

Ein All-in-One-Installer darf beide Runtimes gemeinsam installieren, startet
aber zwei Prozesse — kein In-Process-Kurzschluss, kein gemeinsamer Store.

Unterstützte Installationen:

```text
Bridge allein:
  winlaufen-web-bridge

Live Server + Web Viewer allein:
  winlaufen-web-live-server

All-in-One:
  winlaufen-web-bridge process --WS--> winlaufen-web-live-server process
```

- Live-Server-Classpath braucht weder `ObjectInputStream`-basierte Adapter
  noch WinLaufen-Protokollklassen.
- Reine Bridge-Installation braucht keine Viewer-Ressourcen und keinen
  öffentlichen Browser-WebSocket-Server.

### Fester Netzwerkvertrag

| Quelle | Ziel | Protokoll/Port | Zweck |
|---|---|---|---|
| Bridge | WinLaufen-PC | TCP 4444 | read-only Sprecher-PC-Protokoll; nur ausgehend |
| Viewer | Live Server | TCP 44440, Bind `0.0.0.0` | Web View / Public HTTP / API |
| Browser | Live Server | TCP 44441, Bind `0.0.0.0` | Browser-Live |
| Bridge | Live Server | TCP 44441, gleicher Listener | Bridge-Ingest |
| Admin | Bridge | TCP 44442, Bind `0.0.0.0` | Bridge Control im vertrauenswürdigen LAN |

- Bridge Control bindet standardmäßig an alle lokalen Interfaces
  (Administration im vertrauenswürdigen LAN).
- Port 44441 bedient Browser-WebSockets und, über getrennte Pfade/
  Handshake-Regeln, Bridge-Ingestion — kein separater Listener.

HTTP-/WebSocket-Pfade und Handshake-Regeln stehen in
[Abschnitt 13](#13-http--und-websocket-schnittstellen), die Read API für externe
Anwendungen in [API.md](API.md). Die Schnittstelle liest den
veröffentlichten Zustand ohne synchrone Rückfrage bei Bridge oder WinLaufen.

- Installer prüft vor Start nur die Listener des gewählten Profils; TCP
  4444 ist kein lokaler Preflight-Port.
- Nach Start werden Dienste, Listener und lokale HTTP-Endpunkte validiert.
- Linux-Firewalls bleiben unverändert; Windows erhält nach
  Administratorprüfung nur die profilabhängigen Private-/Domain-Regeln,
  Uninstall entfernt nur eigene Regeln.

## 4.1 Modulverantwortung in einem Satz

| Modul | Verantwortung |
|---|---|
| **contract** | gemeinsame Datenmodelle und Regeln: Snapshot, ACK, Startliste, `ClockSample`, `TimeReference`, Limits. Bibliothek ohne Laufzeit. |
| **bridge** | WinLaufen read-only lesen, Clock-Samples erfassen, Startliste importieren und persistent halten, kanonischen Zustand an 0..n Ziele veröffentlichen, Bridge Control bereitstellen. |
| **live-server** | Bridge-Ingest annehmen, eigenen Messpunkt zum Clock-Sample ergänzen, veröffentlichten Zustand halten, Read API und Web Viewer ausliefern, WebSocket-Fan-out an Browser. |
| **Consumer** | interpretiert die gelieferten Daten selbst — Zeitkorrektur, Offsetwahl, Zielzeiten. **Nicht Teil von Sprecher-Web.** |

## 5. State Ownership

| Ebene | Autoritativer Owner | Kopie/Revision | Persistenz | Neustart und Resync |
|---|---|---|---|---|
| A. Source State | WinLaufen bzw. verifizierte Quelle | Wirewerte und Reihenfolge sind allein maßgeblich | Quelle entscheidet | Bridge eröffnet neue Source-Verbindung und neue Deserialisierungskontexte |
| B. Canonical Bridge State | Bridge | immutable State; `sourceRevision` steigt pro Bridge-Stream | memory-only | startet leer; neue `streamId`; Quelle füllt ihn wieder; letzte Werte werden nie aus lokaler Uhr rekonstruiert |
| C. Published Live Server State | je Live-Server-Channel der Live Server | Kopie des zuletzt akzeptierten vollständigen Bridge-Snapshots; eigene `publicationRevision` für Browser (nur prozesslaufzeitgültig, startet nach Neustart wieder bei 0) | memory-only in v0.1 | startet leer; Bridge-Verbindung liefert sofort Vollsnapshot; bleibt bei Ausfall als stale/disconnected markierte letzte Kopie sichtbar |
| D. Browser State | jeweiliger Browser | flüchtige Kopie des letzten Live-Server-Snapshots; Revisionsschutz pro Verbindung | keine Serverpersistenz; optionaler Browser-UI-State out of scope | WebSocket-Reconnect erhält sofort autoritativen Vollsnapshot |

- Die [Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) (#26)
  speichert die empfangenen Bytes der Quelle, keinen Canonical State. Die
  Bridge liest sie nie zurück; nach einem Neustart füllt allein die Quelle den
  Zustand.
- `sourceRevision` monoton innerhalb einer `streamId`; jeder
  Bridge-Prozessstart erzeugt eine neue zufällige `streamId` (eindeutiger
  Revision-Neustart).
- Die WinLaufen-Wettkampfzeit ist ein reiner Durchreichewert. Keine Stufe
  dieser Kette erzeugt, korrigiert, zählt oder interpoliert sie; siehe
  `docs/WINLAUFEN_PROTOCOL.md`.
- `competition == null` bedeutet **„von der Quelle noch nicht empfangen"**,
  nicht „die Quelle meldet nichts". Ein autoritativ leerer Stand ist eine
  echte `Competition` mit Klassen ohne Zeilen. Kein Bridge-Codepfad setzt
  `competition` je wieder auf `null`, sobald ein Klassensnapshot vorlag.
  Wer eine letzte bekannte Kopie hält — der Live Server — behält seinen
  Wettkampfstand deshalb, solange ein eintreffender Snapshot keine
  `competition` mitbringt, und ersetzt ihn bei jedem autoritativen Stand.
  Die Current-Finish-Markierung wandert mit der Competition, in die sie
  zeigt.
- Live Server vergibt zusätzlich `publicationRevision` (monoton innerhalb
  der Prozesslaufzeit) — Fortführung der Browser-Revisionsgarantie.
- Target-ACK referenziert `streamId`/`sourceRevision`; Browser sehen
  `publicationRevision`.
- Presentation Config ist Teil jedes vollständigen Bridge-Snapshots —
  Published State = Competition State + atomar veröffentlichte
  Presentation Config.
- Output-Runtime-Health ist Bridge-Telemetrie, nicht Teil des kanonischen
  Wettkampf-State.
- Kein Disk-Persistieren des **Quell-State** — nach Neustart keine
  vorgetäuscht aktuellen alten Daten aus einer Datei. Das betrifft alles,
  was aus WinLaufen kommt: Wettkampfzeit, Klassenstände, Current Finish,
  Health. Diese Werte sind nur so lange gültig, wie die Quelle sie liefert.
- **Ausgenommen sind manuell importierte Veranstalterdaten.** Eine in
  Bridge Control importierte Startliste ist kein Quell-State, sondern eine
  Eingabe des Veranstalters wie die Konfiguration; sie ist exakt so aktuell
  wie sein letzter Import und täuscht deshalb nichts vor. Sie wird neben der
  Organisationskonfiguration abgelegt und überlebt einen Bridge-Neustart —
  ohne dass der Neustart als neuer Import zählt. Siehe §5.1.

### 5.1 Startliste

Die Startliste ist ein eigener, von A–D getrennter Bestand in der Bridge.

| Eigenschaft | Regel |
|---|---|
| Herkunft | manueller Import in Bridge Control: Startlisten-Export aus WinLaufen (CSV, TXT, XLSX) und/oder die Wettkampfdatei (`.wtk`, #158) |
| Autorität | der Veranstalter, nicht WinLaufen. Ein verifiziertes Startlisten-Wireformat existiert nicht und wird nicht erfunden. |
| Ablage | `startlist.properties` neben der Organisationskonfiguration, geschrieben über Temporärdatei und atomares Ersetzen. Seit #158 zusätzlich Importzeitpunkt, `computed` je Eintrag und die Ausschreibungsdaten mit eigener Herkunft (Dateiname, Importzeitpunkt der Wettkampfdatei); seit #189 die Startzeiten je Heat, ein Schlüssel je Heat; seit #199 die Freigabe der Heats (Bediener, Ergebnisse, erfasste Startzeiten) |
| Version | eigene `generation`, steigt genau einmal je angenommenem Import und je geänderter Freigabe von Heats (#199); „Neuer Wettkampf“ beginnt mit dem neuen Datenstrom bei 0 oder, mit Datei, bei 1 (#166) |
| Ersetzung | ein erfolgreicher Import ersetzt den **vollständigen** Bestand, ob Export oder Wettkampfdatei; kein Merge, kein Patch. Alte Startnummern-, Klassen- und Startzeitzuordnungen sind danach weg. Nur die Ausschreibungsdaten der letzten Wettkampfdatei überstehen den Import eines Exports (#158). „Neuer Wettkampf“ löscht den Bestand samt Ausschreibungsdaten oder ersetzt ihn durch die mitgegebene Datei (#166). |
| Prüfhilfe (#158) | Bridge Control zeigt nach jedem Import die Änderungen gegenüber dem vorigen Bestand (neu, entfallen, geändert, verglichen über `(className, bib)`) und warnt bei leer gewordenen Startzeiten. Sie ändert am Ersetzen nichts, wird nicht veröffentlicht und nicht gespeichert |
| Berechnete Werte (#158) | Klasse, Startzeit, Strecke und beim Techniksprint die Startzeiten je Heat (#189) aus der Wettkampfdatei berechnet die Bridge nach den an WinLaufen belegten Regeln ([Wettkampfdatei](WINLAUFEN_PROTOCOL.md#wettkampfdatei-wtk)), gekennzeichnet in `computed`. Nur belegte Fälle, sonst bleibt der Wert leer. Laufzeiten des Bezugswettkampfs dienen allein der Jagdstartzeit; die Bridge berechnet keine Ergebnisse und Ränge |
| Fehlerfall | Parsen, Validieren, Persistieren, Umschalten in dieser Reihenfolge. Jeder Fehler lässt den bisherigen Bestand und die `generation` unverändert. |
| Unlesbare Datei | die Bridge startet ohne Startliste und meldet es. Liveergebnisse hängen nicht von einer Startliste ab. |
| Verteilung | eigene Nachricht an jedes aktivierte Output Target, **nicht** Teil des Competition-Snapshots |
| Live Server | hält den zuletzt angenommenen Bestand memory-only, ersetzt ihn vollständig, persistiert nichts |
| Web Viewer | zeigt ihn klassenweise in der Importreihenfolge |

`generation` versioniert ausschließlich den Startlistenbestand. Sie ist keine
Wettkampf-, Lauf- oder Teilnehmerkennung: Ein neuer Import kann eine
Korrektur, eine Nachmeldung oder ein anderer Wettkampf sein, und die Bridge
entscheidet diese fachliche Frage nicht. Einen neuen Wettkampf sagt nur der
Bediener an, mit „Neuer Wettkampf“ in Bridge Control (#166).

Die Startliste wird **nicht** mit dem Competition State übertragen. Der
Snapshot begleitet jedes Uhrtelegramm, also etwa sekündlich; ein realer
Bestand hat rund 2 000 Teilnehmer und etwa 430 KB. Im Snapshot mitgeschickt
wäre das eine dauernde Neuübertragung der Teilnehmerliste. Die Startliste ist
deshalb eine eigene Nachricht mit eigener Sendedisziplin (§6, Startliste).

Wann sie übertragen wird:

| Anlass | Wirkung |
|---|---|
| erfolgreicher Import | sofortige Veröffentlichung an alle aktivierten Targets |
| neue oder wiederhergestellte Output-Verbindung | vollständiger Resync des aktuellen Bestands |
| Bridge-Start mit persistierter Liste | Veröffentlichung, sobald das Target verbunden ist |
| Uhr-, Ergebnis-, Health- oder Präsentationsänderung | **keine** Übertragung |
| abgelehnter Import | **keine** Übertragung |

Ein Live-Server-Neustart braucht deshalb keinen erneuten Import: Die Bridge
verbindet sich neu und sendet den Bestand von selbst wieder vollständig.

## 6. Bridge → Live Server Contract

### Modul und Versionierung

`winlaufen-web-contract` enthält ausschließlich:

- immutable DTOs für kanonischen Competition State und Presentation Config;
- immutable DTOs der Startliste (`StartListEnvelope`, `StartListRow`);
- Envelopes und ACKs des Bridge-Live-Server-Vertrags;
- zentrale JSON-Codec- und strikte Validierungsregeln für diesen Vertrag;
- `schemaVersion = 1` und kompatibilitätsrelevante Limits.

Enthält NICHT: Source Adapter, Sockets, Retrylogik, Stores, HTTP-Handler,
Browsermodelle, Output-spezifische Implementierung. Eine kleine, etablierte
JSON-Bibliothek ist gerechtfertigt (Live Server muss erstmals untrusted
JSON sicher lesen); Nutzung bleibt strikt auf Contract-Codec begrenzt.

### V1-Nachricht

- Bridge sendet bei jeder kanonischen Revision einen vollständigen
  autoritativen Snapshot (kein Delta-Zustand im Output).
- Spätere Optimierungen dürfen additive Nachrichtentypen ergänzen, aber nie
  den verpflichtenden Resync-Snapshot ersetzen.

Normative Form (Feldnamen verbindlich, Beispielwerte illustrativ):

```json
{
  "type": "snapshot",
  "schemaVersion": 1,
  "channelId": "event-2026",
  "streamId": "550e8400-e29b-41d4-a716-446655440000",
  "sourceRevision": 42,
  "state": {
    "sourceHealth": "CONNECTED",
    "clock": "99:99:99",
    "competition": {
      "type": "Standardwettkampf",
      "evaluationMode": 1,
      "classCount": 2,
      "winSpringenPosition": 0,
      "roundOrHeat": 0,
      "classes": [
        {
          "index": 0,
          "name": "U13 m",
          "roundsOrTeamSize": 0,
          "snapshot": {
            "sourceRevision": 41,
            "roundOrHeat": 0,
            "headers": ["Rang", "StNr"],
            "rows": [["1", "101"]]
          },
          "rounds": [
            {
              "sourceRevision": 41,
              "roundOrHeat": 0,
              "headers": ["Rang", "StNr"],
              "rows": [["1", "101"]]
            }
          ]
        }
      ]
    },
    "currentFinish": {
      "classIndex": 0,
      "rowIndex": 0,
      "snapshotSourceRevision": 41
    },
    "message": "Start verschiebt sich"
  },
  "presentation": {
    "showClub": true,
    "showAssociation": true,
    "showNation": false,
    "showShooting": true,
    "showPublicMessages": false
  }
}
```

- `null` zulässig für noch nicht empfangene `clock`, `competition`,
  `currentFinish`, `message`; `snapshot.roundOrHeat`, `rounds` und
  `finishHistory.hints[].roundOrHeat` sind `null`, wenn eine ältere Bridge sie
  nicht liefert.
- `rounds` enthält je gelieferter `roundOrHeat` höchstens eine Tabelle,
  aufsteigend sortiert; jede trägt ihr `roundOrHeat`.
- Header, Zellen, Reihenfolge, Indizes, Clock, Nachrichten: ohne fachliche
  Korrektur übertragen.
- Strukturelle Größenlimits gelten auch hier.
- `competitionCleared: true` (#166) steht im `state`, wenn der Bediener in
  Bridge Control einen neuen Wettkampf begonnen hat: `competition` und
  `currentFinish` sind dann `null`, weil sie gelöscht wurden, nicht weil noch
  nichts angekommen ist. Die Bridge sendet das Feld in jedem Snapshot vom
  Reset bis zum ersten Ergebnisblock, damit auch ein später verbundener Live
  Server es erhält. Ohne Reset fehlt es, und das Format ist das bisherige.
  Neben einem `competition` ist es ungültig.

### Startliste

Eigener Nachrichtentyp auf derselben Ingest-Verbindung, additiv zum Snapshot
und ohne dessen Resync-Pflicht zu ersetzen. `schemaVersion` bleibt 1.

```json
{
  "type": "startlist",
  "schemaVersion": 1,
  "channelId": "event-2026",
  "streamId": "550e8400-e29b-41d4-a716-446655440000",
  "generation": 3,
  "source": "IMPORT_CSV",
  "sourceLabel": "Startliste.csv",
  "entries": [
    {
      "bib": "0012", "className": "Schüler U12 m", "startTime": "10:00:15",
      "lastName": "MÜLLER", "firstName": "Anna", "club": "SV Beispiel",
      "association": "SVSAC", "course": "0.8", "birthYear": "2015",
      "gender": "m", "nation": "GER"
    }
  ]
}
```

- Vollständiger Bestand, kein Delta: jede Nachricht ersetzt die Startliste
  des Empfängers vollständig.
- Alle Werte bleiben Text. `bib` wird nie zur Zahl — `0012`, `12` und `A12`
  sind verschiedene Startnummern. `startTime` bleibt eine
  WinLaufen-Tageszeit ohne Datum und ohne Zeitzone. Es gibt keine
  Teilnehmerkennung; die Quelle liefert keine.
- Bei Wettkampfarten mit Heats trägt ein Eintrag `heatStartTimes`, die
  Startzeiten je Heat mit dem Index `roundOrHeat`; `startTime` ist die von
  Heat 1. Die Bridge sendet nur freigegebene Heats, nicht freigegebene als
  `""` an ihrer Stelle; der interne Bestand behält alle (#199). Ohne Heats
  fehlt das Feld (#189, [Techniksprint](API.md#techniksprint)).
- Die Reihenfolge der Einträge ist die des Imports und wird nicht verändert.
- `generation` zählt die Importe und Änderungen der Heat-Freigabe **einer** Bridge und ist deshalb nur
  innerhalb derselben `streamId` vergleichbar. Innerhalb eines Streams ist
  eine kleinere Generation veraltet und wird abgelehnt; bei neuer `streamId`
  ist eine kleinere Generation normal — eine neu gestartete Bridge zählt
  wieder ab 1 — und muss angenommen werden. Gleiche Generation im gleichen
  Stream ist idempotent.
- `generation: 0` mit `entries: []` ist die autoritative Aussage **diese
  Bridge hat keine Startliste**. Sie wird auf jeder frischen Verbindung
  gesendet, damit ein Live Server keine Liste weiterzeigt, die seine aktuelle
  Quelle nicht mehr besitzt. Beides muss zusammenpassen: Einträge ohne
  Generation und eine Generation ohne Einträge sind je ein Vertragsfehler.
- **Kein eigener ACK.** Der Competition State bestätigt bei jeder Revision,
  dass dieser Live Server verarbeitet; eine unbrauchbare Startliste schließt
  die Verbindung wie ein unbrauchbarer Snapshot, worauf der vorhandene
  Reconnect samt Resync sie erneut liefert. Ein zweiter ACK-Typ wäre eine
  parallele Liveness-Infrastruktur für eine Nachricht, die einige Male pro
  Tag auftritt.
- Größe: gemessen rund 437 KB für 1 999 Teilnehmer. Die Obergrenze
  `MAX_START_LIST_ENTRIES` (10 000) ist bewusst dieselbe Zahl für Import und
  Transport, damit ein importierbarer Bestand immer auch publizierbar ist,
  auch mit vier Heat-Startzeiten je Eintrag (#189). WinLaufen nimmt höchstens
  2 000 Teilnehmer je Wettkampf an.

Der Live Server antwortet nach atomarer Annahme:

```json
{
  "type": "ack",
  "schemaVersion": 1,
  "channelId": "event-2026",
  "streamId": "550e8400-e29b-41d4-a716-446655440000",
  "sourceRevision": 42
}
```

Verhalten:

- Nach erfolgreichem WebSocket-Handshake sendet die Bridge immer sofort
  ihren kompletten aktuellen Snapshot, auch wenn seit dem Disconnect nichts
  änderte.
- Innerhalb derselben `streamId` lehnt der Live Server niedrigere
  Revisionen ab und darf gleiche Revisionen idempotent bestätigen.
- Eine neue authentifizierte `streamId` beginnt einen neuen Bridge-Stream
  und darf bei Revision 0 beginnen.
- Ein Snapshot ersetzt den kompletten Published State des Channels atomar.
- ACK bedeutet „validiert und im Published-State-Store übernommen", nicht
  nur „TCP-Bytes empfangen".
- Schema-Versionen werden explizit geprüft; unbekannte Majorversionen
  führen zu einer klaren Protokollschließung, nicht zu stiller
  Teilinterpretation.

## 7. Transportentscheidung

### Vergleich

| Kandidat | Vorteil | Nachteil | Entscheidung |
|---|---|---|---|
| HTTP Push (`POST` pro Snapshot) | sehr einfach, gut durch Proxies | eigenes Retry/ACK je Request; häufige Clock-Updates erzeugen neue Requests; Liveness weniger direkt | nicht gewählt |
| HTTP + separates WebSocket | flexible Zusatz-API | zwei Mechanismen für einen kleinen Bridge-Vertrag | nicht gewählt |
| SSE | gut für Server→Client | falsche Hauptrichtung; Bridge→Server benötigt zusätzlich HTTP | nicht gewählt |
| WebSocket-only | dauerhafte ausgehende Bridge-Verbindung, bidirektionale ACK/Ping-Pong, Vollsnapshot nach Reconnect, lokal/LAN/WSS gleich | benötigt bereits vorhandene kleine WS-Bibliothek und klare Backpressure | **gewählt** |

### Verbindliche v0.1-Entscheidung

- Bridge → Live Server: persistenter, von der Bridge ausgehender WebSocket
  pro aktiviertem Output Target.
- `ws` lokal/vertrauenswürdiges LAN sowie für ein `SELFHOST`-Ziel an einem
  öffentlichen IP-Adressliteral; `wss` sonst verpflichtend für Internetziele.
  Transport trägt ausschließlich V1-JSON-Envelopes aus dem Contract-Modul.
- Adapter hält pro Target höchstens den neuesten unbestätigten Vollsnapshot
  plus aktuellen kanonischen Snapshot — keine globale Output-Queue, kein
  unbeschränktes Event-Backlog.
- Solange die vorige Nachricht nicht geschrieben ist, wird keine weitere
  eingereiht; dieselbe Revision wird pro Verbindung höchstens einmal
  gesendet.
- Bei langsamen Zielen dürfen ältere ungesendete Vollsnapshots durch den
  neuesten ersetzt werden (jeder Snapshot ist vollständig und autoritativ).
- Nach Reconnect wird unabhängig vom Queuezustand der aktuelle Vollsnapshot
  gesendet.
- Gleiches `LiveOutputAdapter`-Interface für LOCAL, SELFHOST,
  RICHTER_PROJECTS — Zieltyp steuert nur Defaults/Verfügbarkeitsmetadaten,
  nicht State oder Pipeline.

## 8. Output-Target-Modell und Fan-out

Der aktuelle Vollsnapshot enthält zusätzlich einen begrenzten Verlauf originaler
Ergebnisblock-Zeilenhinweise (`finishHistory`). Dadurch gehen Hinweise innerhalb
der Retention nicht verloren, wenn der Output-Slot Zwischenstände zusammenfasst.
Der aktuelle Ergebnisbestand bleibt ein Snapshot; der Verlauf klassifiziert
weder Korrekturen noch neue sportliche Einläufe. Grenzen, Sequenzprüfung und
Reconnect stehen im [API-Vertrag](API.md#einlaufhinweise-finishhistory), die
[Upgrade-Reihenfolge](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern) in RELEASE.md.

Das exklusive `OutputMode` entfällt, ersetzt durch getrennte Config- und
Runtime-Modelle:

```text
OutputTargetConfig (persistent, Bridge)
  id              stabile, eindeutige ID
  type            LOCAL | SELFHOST | RICHTER_PROJECTS
  enabled         boolean
  endpoint        ws://... oder wss://...
  channelId       Ziel-Channel/Instanz
  credentialRef   Verweis auf lokal gespeichertes Secret, nie das Secret im State

OutputTargetRuntime (flüchtig, Bridge)
  targetId
  state           DISABLED | CONNECTING | CONNECTED | STALE | RETRY_WAIT
  lastAckedStreamId
  lastAckedSourceRevision
  retryAttempt
  lastError        sanitisiert, ohne Secret
```

- `STALE`: Transport offen, Ziel bestätigt seit längerer Zeit keine neuen
  Revisionen — darf dem Veranstalter nicht als gesund angezeigt werden.
- `type` ist ein Enum, keine globale Auswahl — `List<OutputTargetConfig>`
  erlaubt mehrere Ziele/mehrere Instanzen desselben Typs. Deaktivierte
  Produktfähigkeit startet keinen Adapter.

LOCAL ist ein normales, standardmäßig vorkonfiguriertes Target. Der Endpoint
verwendet den lokalen [Bridge-Ingest](#bridge-ingest):

```text
id=local
type=LOCAL
enabled=true
channelId=local
```

- Auch LOCAL darf fehlschlagen, ohne Source-Verbindung oder Bridge zu
  stoppen. All-in-One installiert/startet beide gemeinsam, aber ohne
  prozessweites Warten oder direkten Java-Aufruf als Abkürzung.
- Retry pro Target: sofort, dann 2s, 5s, danach alle 10s — eigene
  Zustandsmaschine/Konstanten, unabhängig vom Source-Reconnect. Laufende
  Retry-Wartezeit nur durch Shutdown verkürzbar, nie durch neue Snapshots.
- Target-Listen-Änderung wird inkrementell angewendet: unveränderte Targets
  behalten Adapter/Verbindung/ACK-Stand/Retryzähler — kein globaler
  Neuaufbau, nie zwei Adapter für dasselbe unveränderte Target.

## 9. Konfigurationsbesitz

### Einzige Veranstalter-Konfiguration: Bridge

Persistent in `${user.home}/.winlaufen-web/config.properties` bzw. einer
kompatiblen Bridge-spezifischen Weiterentwicklung:

- Source Type und Source Host;
- protokollspezifisch feste Parameter (WinLaufen-Port bleibt 4444);
- 0..n Output Targets;
- Presentation Config: Verein, Verband, Nation, Schießen und öffentliche
  WinLaufen-Nachrichten;
- Credential-Referenzen bzw. Secrets der Output Targets.

Bridge Control ist die einzige UI hierfür. Änderungen der Presentation
Config erzeugen eine neue kanonische Revision und werden an **alle** aktiven
Targets als Teil des nächsten Vollsnapshots verteilt.

### Rein technische Live-Server-Konfiguration

Der Live Server darf lokal/deploymentseitig konfigurieren:

- HTTP-/WebSocket-Bind-Adresse und Ports;
- erlaubte `channelId`;
- Empfangs-Credentials bzw. deren Hash/Referenz;
- TLS-/Proxy-Deploymentparameter;
- optionale Instanzkennung und technische Limits.

Der Live Server hat keine Veranstalterseite für Quelle, Outputs oder
Presentation. Seine technische Konfiguration wird nicht an Browser
ausgeliefert.

### Öffentliche Browser-Konfiguration

Der Web Viewer erhält aus der öffentlichen Live-Server-API ausschließlich
die für die Darstellung benötigte Presentation Config, idealerweise
zusammen mit dem Public State. Er erhält nie Source Host, Output-Liste,
Endpoints, Credential-Referenzen oder Bridge-Control-Ports.

## 10. Failure Isolation und Reconnect

Vier unabhängige Zustandsmaschinen sind verbindlich:

### Source Connection: Quelle → Bridge

- Verbindung und Uhr sind getrennt (#115,
  [WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md#gemeinsame-uhr--und-heartbeat-semantik)):
  CONNECTED, sobald TCP steht und der Kopf des Serialisierungsstroms
  angekommen ist, mit oder ohne Clock.
- Mehr als vier Sekunden ohne Clock machen nur die Wettkampfzeit nicht
  verfügbar (`clock: null`); ein Reconnect folgt erst auf Ende des Stroms,
  Lesefehler oder TCP-Keepalive.
- Letzter Competition State bleibt im Bridge-State sichtbar, aber Source
  Health wird DISCONNECTED und wird so an alle erreichbaren Targets
  publiziert.
- Source-Ausfall beendet keinen Output-Worker und keinen Live Server.

### Output Connection A: Bridge → Live Server A

- eigener Worker, Socket, Retryzähler, ACK-Stand und letzter Fehler;
- Ausfall verändert weder Source-Verbindung noch Canonical State;
- keine synchronen Sends auf dem Source-Reader-Thread;
- Reconnect sendet sofort den neuesten vollständigen Snapshot;
- Ziel bleibt RETRY_WAIT/DISCONNECTED in Bridge Control sichtbar.

### Output Connection B: Bridge → Live Server B

- vollständig unabhängig von A;
- keine gemeinsame Queue, kein globaler Retry und kein „alle Targets neu
  verbinden";
- ein blockiertes A darf Zustellung und ACK-Verarbeitung von B nicht
  verzögern.

### Browser Connection: Live Server → Browser

- Browserdisconnect verändert Published State, Bridge-Ingest und andere
  Browser nicht;
- Browser verbindet mit eigenem Retry erneut (sofort, 2 s, 5 s, dann 10 s);
- Live Server sendet unmittelbar einen vollständigen Public Snapshot;
- `publicationRevision` verhindert Rückschritte durch wartende Sends; der
  Schutz gilt pro Verbindung und wird vom Browser bei jeder neuen Verbindung
  zurückgesetzt, weil die Revision nur für eine Live-Server-Laufzeit gilt;
- Live Server sendet Browsern alle 2 s ein zustandsloses Lebenszeichen; ein
  Browser wertet dessen Ausbleiben über 6 s als Verbindungsverlust und zeigt
  dann nicht mehr `CONNECTED`;
- das technische Lebenszeichen verändert weder Wettkampfzeit noch
  `SourceHealth`, `publicationRevision` oder Ergebnisdaten; es beantwortet
  ausschließlich die Frage nach der Verbindung Browser ↔ Live Server;
- verliert der Live Server seinen Bridge-Ingest, veröffentlicht er seine letzte
  Kopie mit `SourceHealth` `DISCONNECTED` und löst die Streambindung, damit der
  Resync der zurückkehrenden Bridge auch bei gleicher `sourceRevision` wieder
  angenommen wird. Ergebnisse und letzte Wettkampfzeit bleiben sichtbar.

### Konkrete Ausfallszenarien

| Ereignis | Verhalten |
|---|---|
| WinLaufen verschwindet | Bridge markiert Source disconnected, behält letzten State, publiziert Status soweit Outputs erreichbar sind und reconnectet nur Source |
| LOCAL Live Server verschwindet | nur LOCAL-Target retryt; WinLaufen und andere Targets laufen weiter |
| Cloud Live Server verschwindet | nur dieses Target retryt ausgehend; kein Portforwarding, kein lokaler globaler Stau |
| Browser verschwindet | nur dessen WS-Verbindung endet; Live Server und Bridge bleiben unverändert |
| Output kommt zurück | Authentifizierung, dann aktueller Vollsnapshot, ACK, danach neueste Revisionen |
| Bridge kommt zurück | neue `streamId`; jedes Ziel erhält vollständigen State, sobald verfügbar. Die frisch gestartete Bridge kennt Uhr und Health vor den Klassendaten; der Live Server behält deshalb seinen letzten bekannten Wettkampfstand, bis WinLaufen wieder einen Klassensnapshot liefert |
| „Neuer Wettkampf“ in Bridge Control (#166) | die Bridge schließt alle Ausgänge, löscht Wettkampfstand, Einlaufhinweise, Nachricht und Startliste und verbindet jedes Ziel in einem neuen `streamId` neu. Der Snapshot trägt `competitionCleared`; der Live Server übernimmt den leeren Stand, statt den letzten Wettkampf zu behalten |
| Live Server startet neu | Published State zunächst leer; die weiter retryende Bridge liefert Vollsnapshot |
| WebSocket-Bibliothek verliert eine Schreibanforderung (#240) | Java-WebSocket 1.6.0 lässt einen Frame gelegentlich in der Warteschlange einer Verbindung liegen, bis dort das nächste Mal geschrieben wird. Der Live Server fordert deshalb alle 2 s, zusammen mit dem Lebenszeichen, für jede Verbindung mit wartender Ausgabe einen Schreibvorgang an. Ein ACK oder ein Close-Frame kommt so spätestens nach etwa 2 s an, statt erst mit der nächsten Nachricht oder gar nicht |

## 11. Security Boundary

### Bridge / proprietäre Quelle

- WinLaufen-Verbindung bleibt strikt read-only; Bridge schreibt keine
  Anwendungsdaten zurück.
- `ObjectInputStream`, Java-Serialisierungskontext und der restriktive
  `WinLaufenObjectFilter` bleiben ausschließlich Bridge-Verantwortung.
- Jeder Reconnect erzeugt Socket, Stream und Deserialisierungskontext neu.
- Source-Wiredaten passieren strukturelle Limits, aber keine fachliche
  Plausibilisierung.

### Bridge → Live Server

- Jeder Ingest-Handshake authentifiziert die Bridge mit einem Bearer-Schlüssel,
  den die Bridge je Ziel selbst erzeugt. Der Live Server nimmt ihn erst an,
  nachdem der Betreiber ihn einmal freigegeben hat (`winlaufen-web --approve`);
  bei All-in-One gibt der Installer die lokale Bridge frei. Der Live Server
  speichert nur den Hash. Ein ausdrücklich konfigurierter Schlüssel bleibt
  zulässig; der frühere Standardschlüssel wird nicht angenommen (#14, #34).
  Gesperrt wird nur das Schreiben; Lesen bleibt unberührt.
- Schlüssel liegen nur in der Bridge-Target-Konfiguration; sie sind weder
  Contract-State noch Public API.
- `ws://` oder `wss://` wählt der Betreiber mit der Adresse; nach Art der
  Adresse wird nichts gesperrt (Entscheidung vom 29.11.2026, #14). `wss://` wird
  immer mit der regulären Zertifikats- und Hostnamenprüfung verbunden, ohne
  Rückfall auf `ws://`. Jedes `ws://`-Ziel außerhalb dieses Rechners trägt einen
  dauerhaften Hinweis (`EndpointPolicy.transportWarning`), sichtbar in Bridge
  Control und im Bridge-Log, weil mit der Verbindung auch der Schlüssel der
  Bridge unverschlüsselt übertragen wird. Wildcard- und Multicast-Adressen sind
  kein Ziel. `RICHTER_PROJECTS` erfordert immer `wss://`.
- Eingehende WebSocket-Nachrichten sind hart begrenzt, bevor sie im Heap
  zusammengesetzt werden: Ingest höchstens ein Vertragssnapshot, Browser-
  Pfad nur eine sehr kleine Nutzlast.
- Der Live Server validiert Channelbindung, Schema, Größen, Feldtypen und
  Revisionen vor atomarer Übernahme. Die Source-Adapter der Bridge
  erzwingen dieselben strukturellen Grenzen bereits an ihrer
  Eintrittsgrenze, damit der kanonische State nie einen Wert annimmt, der
  anschließend unpublizierbar wäre.
- Ob ein Live Server im LAN oder im Internet steht, entscheidet der Betreiber;
  die Software behandelt beides gleich. Was öffentlich lesbar ist:
  [INSTALLATION.md, Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen).
- Browser- und Bridge-WebSocket-Pfade haben getrennte Handshake-Policies:
  Browser benötigen gültige Same-Host-Origin; Bridge-Ingest benötigt
  Authentifizierung und ist nicht von einem Browser-Origin abhängig.
- Keine Java-Deserialisierung wird über die Ingest- oder Public-Grenze
  exponiert.
- Bridge Control auf TCP 44442 ist ein Administrationsport. Jede Änderung
  verlangt eine Anmeldung nach dem Standard „Lokale Benutzerkonten“ (#56):
  Kontendatei neben `bridge.properties`, PBKDF2-HMAC-SHA-256, HTTP Basic,
  fail closed nur für das Schreiben. Lesende Abfragen bleiben offen
  (ADR-005 Punkt 2).
  Die Control-API gibt Target-Secrets nicht aus; das ist kein Ersatz für
  diese Netzgrenze.

### Browser

- Browser erhalten ausschließlich Published State und Presentation Config.
- Bridge-Konfiguration, Source-Ziel, Outputstatus, Credentials und
  technische Ingest-Daten sind nicht öffentlich.
- CORS bleibt aus; Browser-WebSocket-Originprüfung bleibt erhalten. Für ein
  Internetdeployment kann TLS vor oder im Live Server terminiert werden,
  ohne eine eingehende Verbindung zur Bridge zu verlangen.

## 12. Empfohlene Maven-/Repository-Struktur

```text
winlaufen-web/
├── pom.xml                         # Parent/Aggregator, keine Runtime-Klassen
├── contract/
│   └── src/{main,test}/java/.../contract/
├── bridge/
│   ├── pom.xml                     # winlaufen-web-bridge, ausführbares JAR
│   ├── src/main/java/.../bridge/
│   │   ├── BridgeMain.java
│   │   ├── config/
│   │   ├── source/winlaufen/
│   │   ├── state/
│   │   ├── output/
│   │   └── control/
│   └── src/main/resources/bridge-control/
├── live-server/
│   ├── pom.xml                     # winlaufen-web-live-server, ausführbares JAR
│   ├── src/main/java/.../liveserver/
│   │   ├── LiveServerMain.java
│   │   ├── config/
│   │   ├── ingest/
│   │   ├── state/
│   │   └── web/
│   └── src/main/resources/web-viewer/
├── testdata/protocol/              # unveränderte reale Evidenz
├── docs/
└── devtools/
```

Abhängigkeitsrichtung:

```text
contract             (keine Abhängigkeit auf bridge/live-server)
   ↑       ↑
bridge   live-server
            ↑
       web-viewer resources

bridge -X-> live-server Java packages
live-server -X-> bridge Java packages
contract -X-> Source-/HTTP-/Store-Implementierung
```

Ein separates drittes Runtime- oder „core"-Modul ist nicht empfohlen.
Weitere Module sind erst bei nachgewiesenem Bedarf sinnvoll. Insbesondere
wird `shared`, `common` oder `util` nicht als Sammelbecken angelegt.

## 13. HTTP- und WebSocket-Schnittstellen

Die Read API für externe Anwendungen (`/api/v1/state`, `/api/v1/startlist`,
`/api/v1/events`) beschreibt [API.md](API.md). Dieser Abschnitt beschreibt die
übrigen, internen Schnittstellen: Web Viewer, Browser-WebSocket, Bridge-Ingest
und Bridge Control.

### Endpunktübersicht

| Komponente | Protokoll | Methode | Endpunkt | Zweck | Zielgruppe |
|---|---|---|---|---|---|
| Live Server | HTTP 44440 | GET | `/api/v1/state` | laufender Zustand ([API.md](API.md#get-apiv1state)) | externe Consumer, Viewer-Start |
| Live Server | HTTP 44440 | GET | `/api/v1/startlist` | vollständiger Startlistenbestand ([API.md](API.md#get-apiv1startlist)) | externe Consumer |
| Live Server | HTTP 44440 | GET | `/api/v1/events` | Ereignisstrom (SSE) ([API.md](API.md#get-apiv1events)) | externe Consumer |
| Live Server | HTTP 44440 | GET | `/api/v1/runtime` | Laufzeitkonfiguration des Web Viewers (nennt Port und Pfad des Browser-WebSockets) | Web Viewer |
| Live Server | HTTP 44440 | GET | `/`, `/viewer` | HTML des Web Viewers | Browser |
| Live Server | HTTP 44440 | GET | `/renderer` | Weiterleitung auf `/` | alte Lesezeichen |
| Live Server | HTTP 44440 | GET | `/assets/ui-tokens.css`, `/assets/viewer.css`, `/assets/viewer.js` | Viewer-Ressourcen | Browser |
| Live Server | WebSocket 44441 | — | `/live/v1` | Live-Nachrichten an Browser | Browser |
| Live Server | WebSocket 44441 | — | `/bridge/v1/channels/<channel>` | authentifizierter Ingest | ausschließlich die Bridge |
| Bridge Control | HTTP 44442 | GET | `/` | Oberfläche | Veranstalter |
| Bridge Control | HTTP 44442 | GET | `/assets/ui-tokens.css`, `/assets/control.css`, `/assets/control.js` | Oberflächen-Ressourcen | Veranstalter |
| Bridge Control | HTTP 44442 | GET | `/api/v1/config` | aktuelle Konfiguration | Veranstalter |
| Bridge Control | HTTP 44442 | GET | `/api/v1/status` | Laufzeitzustand von Quelle, Targets, Startliste, Ergebnisadressen | Veranstalter |
| Bridge Control | HTTP 44442 | GET | `/api/v1/qr?url=…` | QR-Code einer angebotenen Ergebnisadresse (SVG) | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/config` | Konfiguration speichern | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/startlist?name=<datei>` | Startliste importieren | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/startlist/release` | Heats freigeben (#199) | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/password` | eigenes Passwort ändern (angemeldet) | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/update/request` | Aktualisierung anfordern, nur unter Windows und am Rechner selbst (#13) | Veranstalter |
| Bridge Control | HTTP 44442 | POST | `/api/v1/competition/new?name=<datei>` | neuen Wettkampf beginnen, optional mit Startliste (#166) | Veranstalter |

Gezählt sind das **20 Pfade** (je Komponente; `/`, `/api/v1/startlist` und
`/api/v1/config` kommen in beiden Komponenten oder mit beiden Methoden vor),
**21 HTTP-Operationen** aus Methode und Pfad — `/api/v1/config` beantwortet `GET`
und `POST` — und **2 WebSocket-Endpunkte**. Weitere öffentliche Routen gibt es
nicht; alles andere antwortet mit `404`.

### Web Viewer

| Endpunkt | Inhalt |
|---|---|
| `GET /` und `GET /viewer` | HTML des Web Viewers |
| `GET /renderer` | `302` auf `/`; Kompatibilitätsroute der früheren Renderer-URL |
| `GET /assets/ui-tokens.css` | Farben, Schrift und Raster (gemeinsame Token-Datei) |
| `GET /assets/viewer.css` | Stylesheet |
| `GET /assets/viewer.js` | Skript |
| `GET /api/v1/runtime` | `{"webSocketPort":44441,"webSocketPath":"/live/v1"}`, `Cache-Control: no-store` |

Ausgeliefert mit `Cache-Control: no-cache` und `X-Content-Type-Options: nosniff`.
Der Viewer ist reines HTML/CSS/JavaScript ohne Framework.

Ablauf im Browser: HTML laden, `GET /api/v1/state` und `GET /api/v1/runtime`
für den Startzustand, dann WebSocket verbinden und Live-Nachrichten empfangen.
`/api/v1/runtime` ist selbst kein WebSocket, sondern nennt dem Viewer Port und
Pfad des Browser-WebSockets, damit dieser sie nicht erraten muss.

### Browser-WebSocket `/live/v1`

Port 44441. **Read-only**: Sendet ein Browser eine Anwendungsnachricht, wird die
Verbindung geschlossen.

Handshake: Der `Origin` muss vom selben Host stammen wie die Anfrage; geprüft
wird der Host, nicht der Port. Ein fremder oder fehlender Origin führt zur
Ablehnung. Nachrichten eines Browsers sind auf 4 096 Byte begrenzt.

Hinter einem Reverse Proxy mit `https` verbindet der Web Viewer seinen
WebSocket über dieselbe Adresse wie die Seite (`wss://<host>/live/v1`); der
Proxy leitet den Pfad an 44441 weiter und muss dabei den `Host` erhalten
([Installation](INSTALLATION.md#https-über-einen-reverse-proxy)).

Der Server sendet drei Nachrichtenarten, jeweils JSON mit einem `type`:

| `type` | Wann | Inhalt |
|---|---|---|
| `snapshot` | beim Verbinden und bei jeder neuen Veröffentlichung | `publicationRevision`, `state`, `presentation` |
| `startlist` | beim Verbinden und nach jedem angenommenen Import | `publicationRevision`, `generation`, `source`, `sourceLabel`, `entries` |
| `heartbeat` | alle 2 Sekunden | nur `type` |

Die Veranstaltung über den Reitern (#193) liest die Ergebnisanzeige aus
`presentation.event` des `snapshot`; die Bridge hat sie aus den Einträgen in
Bridge Control und der Wettkampfdatei aufgelöst
([Read API](API.md#anzeigeeinstellungen-presentation)).

`state` und `presentation` eines `snapshot` sind inhaltsgleich mit denselben
Feldern der Antwort von [`/api/v1/state`](API.md#get-apiv1state) zur selben
`publicationRevision`; beide entstehen aus demselben Code. Nur die Read API
trägt die Kopffelder außer `type` und `publicationRevision` sowie `time`,
`connection` und `startList`. Ein `snapshot` geht bei jeder neuen
Veröffentlichung an jeden Browser, mit jeder neuen Wettkampfzeit also etwa
einmal je Sekunde; seine Größe entspricht der von `state`
([Größe](API.md#größe-und-last)).

Der `heartbeat` ist bewusst zustandslos: Ein Browser kann eine tote
TCP-Verbindung sonst nicht von einem ruhigen Wettkampf unterscheiden, und
während eines Quellenausfalls veröffentlicht die Bridge gar nichts. Der
`snapshot` dieser Nachrichten trägt **nicht** den Zeitblock der Read API — dieser
Weg dient der Anzeige, nicht der Zeitmessung.

Innerhalb einer Verbindung sinkt die ausgelieferte `publicationRevision`
niemals. Sie gilt nur für die Laufzeit eines Live-Server-Prozesses; ein Browser
setzt seinen Schutz deshalb bei jeder neuen Verbindung zurück.

### Bridge-Ingest

WebSocket `/bridge/v1/channels/<channel>` auf Port 44441, derselbe Listener wie
der Browserpfad, getrennt über Pfad und Handshake-Regeln. `<channel>` ist die
Kanalkennung des Live Servers, üblicherweise `local`.

**Ausschließlich für die Bridge.** Der Handshake verlangt
`Authorization: Bearer <schlüssel>`; der `Origin` spielt hier keine Rolle.
Nachrichten sind auf 16 MB begrenzt. Optional nennt `X-Bridge-Name` den Namen
der Bridge; er erscheint nur beim Betreiber.

Wer schreiben darf (#14):

| Schlüssel | Ergebnis |
|---|---|
| freigegeben (Hash in der Freigabedatei) | Verbindung angenommen |
| ausdrücklich konfiguriert (`winlaufen.live.secret`), Vergleich zeitkonstant | Verbindung angenommen |
| unbekannt, Freigabedatei konfiguriert | Handshake angenommen, sofort geschlossen mit **4001** „Freigabe ausstehend: <Kennung>“; die Anfrage erscheint in `winlaufen-web --status` |
| Freigabe entzogen, während verbunden | Verbindung geschlossen mit **4003** „Freigabe entzogen“ |
| fehlt, früherer Standardschlüssel, oder unbekannt ohne Freigabedatei | Handshake abgelehnt |

**Ein Schreiber je Live Server (#15).** Solange eine Bridge-Verbindung offen
ist, schließt der Live Server jede weitere angenommene Verbindung sofort mit
**4009** „Andere Bridge schreibt bereits“. Die abgewiesene Verbindung übernimmt
nichts, und ihr Schließen ändert den veröffentlichten Zustand nicht; nur das
Ende der schreibenden Verbindung setzt `bridge` auf `DISCONNECTED`. Eine
Übergabe geschieht durch Trennen der ersten Verbindung; die abgewiesene Bridge
versucht es mit ihrer üblichen Wartezeit (bis 10 s) erneut. Eine Verbindung,
die ohne Abmeldung verschwindet (Netz weg), erkennt der Live Server an
ausbleibenden WebSocket-Pings und gibt sie nach etwa 10 bis 20 Sekunden frei.

Eine wartende oder abgelehnte Verbindung übernimmt nichts. Web View, Read API
und Browser-WebSocket sind davon nie betroffen. Wartende Anfragen und Kennungen
erscheinen in keiner öffentlichen Schnittstelle.

Die Bridge sendet zwei Nachrichtentypen ([Contract](#6-bridge--live-server-contract)):

| `type` | Wann | Antwort des Live Servers |
|---|---|---|
| `snapshot` | bei jeder Revision des kanonischen Zustands | `ack` mit `channelId`, `streamId`, `sourceRevision` |
| `startlist` | nach jedem Import und bei jedem Verbindungsaufbau | keine — siehe unten |

Der Snapshot trägt `channelId`, `streamId`, `sourceRevision`, `state` und
`presentation`; im `state` steckt zusätzlich das `clockSample`. Eine
Startliste wird **nicht** quittiert: Der Zustandsstrom belegt bei jeder Revision,
dass dieser Live Server verarbeitet, was er empfängt, und eine unbrauchbare
Startliste schließt die Verbindung, was die Bridge mit Reconnect und
vollständigem Resync beantwortet. Eine zweite ACK-Infrastruktur für eine
Nachricht, die einige Male am Tag kommt, gibt es bewusst nicht.

Eine ungültige Nachricht führt zum Schließen der Verbindung mit einem Grund, der
benennt, welche Nachricht fehlerhaft war. Revisionen, Reconnect und Resync:
[Abschnitt 10](#10-failure-isolation-und-reconnect).

Verliert der Live Server seinen Bridge-Ingest, veröffentlicht er seine letzte
Kopie mit `streamId: null` (siehe
[Browser Connection](#browser-connection-live-server--browser)).

### Bridge Control API

Port 44442, **administrativ**. Lesende Aufrufe (`GET`) brauchen keine
Anmeldung. **Jeder `POST` verlangt eine Anmeldung** mit HTTP Basic (#56):

| Antwort | Bedeutung |
|---|---|
| `401` mit `WWW-Authenticate: Basic realm="Bridge Control", charset="UTF-8"` | Anmeldedaten fehlen oder sind falsch |
| `503` mit Fehlertext | keine gültige Kontendatei; Speichern gesperrt. Der Text nennt die Abhilfe der Plattform der Bridge: unter Linux `sudo winlaufen-web --reset-admin-password`, unter Windows den Startmenü-Eintrag „Sprecher-Web – Passwort ändern“ oder `winlaufen-web --reset-admin-password` als Administrator ([Anmeldung](INSTALLATION.md#bridge-control-anmeldung)) |

Details unter [Security Boundary](#11-security-boundary) und
[Installation](INSTALLATION.md#bridge-control-anmeldung).

Schreibende Aufrufe sind ausschließlich `POST` und verlangen einen `Origin`, der
zum `Host` der Anfrage passt. **CORS wird nie aktiviert.**

**Mehrere Browser zugleich (#229):** Maßgeblich ist der gespeicherte Stand der
Bridge. Es gibt keine Sitzung und keine Sperre; dasselbe Konto darf in mehreren
Browsern angemeldet sein, und fällt ein Rechner aus, geht es an einem anderen
sofort weiter. Damit ein Browser keinen neueren Stand unbemerkt überschreibt,
tragen Konfiguration und Status je Abschnitt einen Fingerabdruck
(`revisions`, `configRevisions`). Wer beim Speichern den Fingerabdruck eines
älteren Stands mitschickt, erhält `409`; die Heat-Freigabe prüft ebenso
Startliste und Freigabe des Bedieners.

#### GET /api/v1/config

Die aktuelle Konfiguration:

| Feld | Inhalt |
|---|---|
| `sourceType` | immer `"WINLAUFEN"` |
| `sourceHost` | Adresse des WinLaufen-PCs; `""` bedeutet Remote-Quelle noch nicht konfiguriert, ohne Verbindungsversuch |
| `sourcePort` | immer `4444` |
| `targets` | je Ziel: `id`, `type` (`LOCAL`/`SELFHOST`/`RICHTER_PROJECTS`), `enabled`, `endpoint`, `channelId`, `secretConfigured`, `transportWarning`, `keyId` |
| `presentation` | `showClub`, `showAssociation`, `showNation`, `showShooting`, `showPublicMessages` |
| `competitionTimeZone` | eingestellte Wettkampf-Zeitzone (IANA-Name) oder `null`; dann gilt `Europe/Berlin` (#23) |
| `sourceRecording` | `true`, wenn die Bridge die Daten von WinLaufen aufzeichnet ([Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung), #26); sonst `false` |
| `revisions` | Fingerabdruck je Abschnitt (#229): `source`, `outputs`, `presentation`, `event`, je 16 Hexadezimalzeichen. Gebildet aus der öffentlichen Ansicht des Abschnitts, also ohne Geheimnis; dieselbe gespeicherte Konfiguration ergibt auch nach einem Neustart dieselben Werte |

**Verbindungsschlüssel werden nie ausgegeben.** `secretConfigured` sagt nur, ob
einer hinterlegt ist. `keyId` ist die Kennung des Schlüssels für die
[Freigabe am Live Server](#bridge-ingest), aus seinem Hash gebildet und kein
Geheimnis.

#### GET /api/v1/status

Der Laufzeitzustand:

| Feld | Inhalt |
|---|---|
| `sourceRevision` | aktuelle Revision des kanonischen Zustands |
| `sourceHealth` | `CONNECTED` (verbunden, mit oder ohne Uhr) oder `DISCONNECTED`; `STALE` nur bis 0.5.0 |
| `protocolVariant` | lokale Erkennung: `UNKNOWN`, `CURRENT` oder `LEGACY`; wird bei jedem neuen Verbindungsversuch zurückgesetzt |
| `protocolWarning` | bei `LEGACY`: „Legacy-Protokoll erkannt – Update auf WinLaufen 18+ empfohlen.“; sonst `null` |
| `clock` | zuletzt gemeldete Wettkampfzeit oder `null` |
| `outputs` | je Ziel: `targetId`, `state` (`DISABLED`, `CONNECTING`, `CONNECTED`, `STALE`, `RETRY_WAIT`, `AWAITING_APPROVAL`), `lastAckedSourceRevision`, `retryAttempt`, `lastError`, `lastAckAt`. `AWAITING_APPROVAL`: Der Live Server wartet auf die Freigabe dieser Bridge; `lastError` nennt den Befehl mit der Kennung. `lastAckAt`: Zeit der letzten Bestätigung (UTC) oder `null` |
| `startList` | `generation`, `source`, `sourceLabel`, `entryCount`, `classCount` |
| `configRevisions` | dieselben Fingerabdrücke wie `revisions` in `GET /api/v1/config` (#229). Jede offene Seite vergleicht sie mit dem, was sie zeigt, und lädt einen anderswo gespeicherten Abschnitt nach |
| `platform` | Plattform der Bridge: `windows`, `linux` oder `other`. Bridge Control nennt danach unter der Versionsangabe die Befehle zum Aktualisieren und für ein vergessenes Passwort; bei `other` keine |
| `sourceDiagnostics` | lokale Diagnose der WinLaufen-Quelle (#22): `reason` (Grund einer Störung als Text oder `null`), `lastDataAt` (letzte gültige Daten, UTC, oder `null`), `reconnects` (Wiederverbindungen seit dem Start), `rejectedLastMinute` (verworfene Objekte der letzten 60 s, auch übersprungene Datenblöcke nach #108; ändert den Zustand nicht), `recording` (Dateiname der laufenden [Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) oder `null`, #26), `recordingProblem` (warum die letzte Aufzeichnung vorzeitig endete oder nicht beginnen konnte, als Text, sonst `null`), `recordingDirectory` (Verzeichnis der Aufzeichnungen) |
| `update` | Hinweis auf eine neuere Version (#13): `installed` (Version dieser Bridge), `latest` (neuestes veröffentlichtes Release aus der letzten erfolgreichen Prüfung oder `null`), `state` (`UNKNOWN` vor der ersten Antwort, `CURRENT`, `AVAILABLE` oder `FAILED`, wenn die letzte Prüfung nicht möglich war), `requestPending` (`true`, solange eine Anforderung aus Bridge Control jünger als 60 Sekunden ist, siehe [`POST /api/v1/update/request`](#post-apiv1updaterequest)). Die Bridge fragt `https://api.github.com/repos/richtertoralf/winlaufen-web/releases/latest` beim ersten Abruf und danach alle sechs Stunden, nach einem Fehlschlag nach 30 Minuten; nie bei jedem Statusabruf |
| `resultAddresses` | Adressen der Live-Ergebnisse zum Weitergeben (#126): `addresses`, je Adresse `scope` (`NETWORK`: dieser Rechner für andere Geräte; `LIVE_SERVER`: ein weiterer Live Server; `THIS_COMPUTER`: nur auf diesem Rechner), `url`, `adapter` (Name des Netzwerkadapters bei `NETWORK`, sonst `null`), `usable` (der Live Server dahinter ist verbunden) und `note` (warum die Adresse gerade nicht taugt, als Text, sonst `null`); `hints`: verständliche Hinweise zur Erreichbarkeit. Ableitung: [INSTALLATION.md](INSTALLATION.md#ergebnisadressen-in-bridge-control) |

Die Protokolldiagnose bleibt in Bridge Control. Sie wird nicht an den Live
Server oder dessen externe Verbraucher übertragen. Erkennung und Evidenz:
[WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md).

#### GET /api/v1/qr

`GET /api/v1/qr?url=<adresse>` liefert den QR-Code einer Ergebnisadresse als SVG
(`image/svg+xml`), schwarz auf weiß mit Ruhezone, erzeugt in der Bridge ohne
Online-Dienst (#126). Es gibt ihn nur für eine
Adresse, die `resultAddresses` gerade anbietet; jede andere ergibt `404`. Bridge
Control zeigt, speichert und druckt dieses Bild.

#### POST /api/v1/config

Speichert die Konfiguration aus dem Formular der Oberfläche.

- `Content-Type: application/x-www-form-urlencoded`, sonst `415`
- `Origin` muss passen, sonst `403`
- Body maximal 32 768 Byte, sonst `413`
- Optionaler `scope`, ein Abschnitt von Bridge Control (#133); andere Werte
  ergeben `400`. Jeder Bereich validiert und ersetzt nur seine eigenen Felder
  und übernimmt alles andere unverändert aus der gespeicherten Konfiguration:
  - `all` (Default): alles wie bisher;
  - `source`: `sourceHost`, `competitionTimeZone` und `sourceRecording`;
  - `outputs`: die Targets;
  - `presentation`: die Schalter der öffentlichen Darstellung;
  - `event`: Titel, Ort und Datum der Veranstaltung.
- Bei `all` und `source` ist `sourceHost` erforderlich. `""` speichert den Zustand
  „Remote-Quelle noch nicht konfiguriert“. Nichtleere Hosts werden weiterhin
  validiert; fehlende oder ungültige Felder ergeben `400` mit
  `{"error": "..."}`
- Optionales `competitionTimeZone` (nur bei `all` und `source`): IANA-Name der
  Wettkampf-Zeitzone; `""` setzt den Standard `Europe/Berlin`. Eine unbekannte
  Kennung ergibt `400`, und nichts wird gespeichert. Fehlt das Feld, bleibt der
  gespeicherte Wert erhalten. Die Zone gilt ab dem nächsten Uhrtelegramm.
- `sourceRecording` (nur bei `all` und `source`, #26): `on` schaltet die
  [Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) ein. Fehlt das
  Feld, ist sie aus, denn ein Formular sendet ein Häkchen nur, wenn es gesetzt
  ist. Einschalten verbindet die Quelle neu, damit die Aufzeichnung mit dem
  Anfang des Stroms beginnt; Ausschalten beendet sie sofort.
- Optionales `revision` (nicht bei `all`, #229): der Fingerabdruck des
  Abschnitts, wie die Seite ihn gezeigt hat. Ist der gespeicherte Abschnitt
  inzwischen ein anderer, antwortet die Bridge `409` mit `{"error": "..."}` und
  speichert nichts. Ohne das Feld wird nichts verglichen.
- Erfolg: `200` mit derselben Struktur wie `GET /api/v1/config`

Die Konfiguration wird vollständig neu geschrieben. Werte ohne Formularfeld
bleiben dabei erhalten.

#### POST /api/v1/startlist?name=&lt;datei&gt;

Importiert einen WinLaufen-Startlistenexport und **ersetzt den bisherigen
Bestand vollständig**.

- Die Datei ist der **rohe Request-Body**; der Dateiname steht im
  Query-Parameter `name`
- `Content-Type: application/octet-stream`, sonst `415`
- `Origin` muss passen, sonst `403`
- Fehlender `name`: `400`
- Body größer als **16 MiB**: `413`
- Unlesbare oder unplausible Datei: `400` mit verständlicher Meldung ohne
  Java-Stacktrace
- Erfolg: `200` mit `generation`, `source`, `sourceLabel`, `entryCount`,
  `classCount` und `encoding` (`UTF-8`, `Windows-1252` oder `XLSX`; nur in dieser
  Antwort, nicht gespeichert)

Der `name` bestimmt ausschließlich das Format und die Beschriftung; es wird
niemals ein vom Client gelieferter Pfad verwendet und nichts unter dem
Originalnamen gespeichert.

Unterstützt sind **CSV**, **TXT** und **XLSX**. Das alte binäre `.xls` wird
abgelehnt. XLSX: Zellen bleiben Text; eine ganzzahlige Zahlzelle verliert nur
einen Bruchteil aus lauter Nullen (`1.0` wird `1`), denn so schreibt WinLaufen
Startnummer und Jahrgang (#172). CSV und TXT: Eine UTF-8-BOM wird entfernt, dann wird UTF-8 strikt
gelesen, sonst Windows-1252, ebenfalls strikt. Enthält die Datei ein Byte, das
Windows-1252 nicht belegt (`0x81`, `0x8D`, `0x8F`, `0x90`, `0x9D`), lautet die
Antwort `400` mit Byte und Zeile; weitere Kodierungen werden nicht erraten.
Maximal **10 000** Teilnehmer — dieselbe Grenze wie auf dem Transportweg, damit
ein angenommener Import immer auch veröffentlichbar ist (bis 0.5.4: 20 000,
gesenkt mit #189; WinLaufen nimmt höchstens 2 000 je Wettkampf an).

Eine Staffel (#74) wird aus den nummerierten Spaltengruppen `Vorname n`,
`Name n`, `Verein n`, `Laufzeit n`, `Schießen n` gelesen, höchstens 10 Gruppen;
`Name 11` ist wie jede andere unbekannte Spalte ein Ablehnungsgrund. `Laufzeit n`
und `Schießen n` werden nicht übernommen; im Startlisten-Export sind sie leer.
Eine Spalte `Vorname` ohne Nummer neben den Staffel-Spalten lehnt der Import ab:
Der beobachtete Export hat sie nicht, und welcher Teil des Mannschaftsnamens sie
wäre, ist nicht belegt. Ein Wert hat wie alle Startlistenwerte höchstens 1 024
Zeichen. Was daraus in der Read API wird:
[Staffeln](API.md#staffeln).

Eine Startzeit braucht Stunden, Minuten und Sekunden (`H:MM:SS` oder
`HH:MM:SS`), optional mit Bruchteil nach Punkt oder Komma; Stunden höchstens 23.
Ein Bruchteil aus lauter Nullen entfällt (#175). Steht statt der Zeit nur `n`,
`a` oder `d`, bleibt die Startzeit leer (#175). Ohne Sekunden lehnt der Import
ab (#174): Nach Mitternacht kürzt WinLaufen die Startzeiten im Export, `1:00`
ist dort 00:01:00 und nicht 01:00, und 00:00:00 bleibt leer
([Startlisten-Export](WINLAUFEN_PROTOCOL.md#startlisten-export)). Die Meldung
verweist auf die Wettkampfdatei, die die vollständige Zeit trägt.

**Ein fehlgeschlagener Import ändert nichts.** Erst eine vollständig geprüfte
Liste ersetzt den Bestand, und nur dann steigt die `generation` — auch bei einem
inhaltlich identischen Import.

#### POST /api/v1/startlist/release

Gibt Heats einer Startliste mit Heats frei (#199). Gespeichert wird die Wahl des
Bedieners; durch Ergebnisse oder erfasste Startzeiten freigegebene Heats bleiben
davon unberührt.

- `Content-Type: application/x-www-form-urlencoded`, `Origin` wie oben
- `heats`: die freigegebenen Heats, ab 0, durch Komma getrennt; leer gibt keinen
  von Hand frei. Ein Heat außerhalb der Startliste oder eine Startliste ohne
  Heats ergibt `400`
- Optional `importedAt` und `manual` (#229): Importzeitpunkt der Startliste und
  Wahl des Bedieners, wie die Seite sie gezeigt hat. Ist inzwischen eine andere
  Startliste importiert oder die Wahl anderswo geändert, antwortet die Bridge
  `409` und speichert nichts. Eine Freigabe durch Ergebnisse dazwischen ist kein
  Konflikt; die Generation zählt bei jeder Freigabe hoch und taugt deshalb nicht
  als Merkmal
- Erfolg: `200` mit der Startliste wie in `GET /api/v1/status`, mit neuer
  Generation

#### POST /api/v1/password

Ändert das Passwort des angemeldeten Benutzers (#98). Angemeldet wird wie bei
jedem schreibenden Aufruf mit HTTP Basic; das bisherige Passwort wird zusätzlich
im Formular geprüft, ein offener Browser allein genügt also nicht.

- `Content-Type: application/x-www-form-urlencoded`, sonst `415`
- `Origin` muss passen, sonst `403`
- Felder `oldPassword`, `newPassword`, `newPasswordRepeat`
- Bisheriges Passwort falsch: `403`; Wiederholung weicht ab oder Länge außerhalb
  der Grenzen: `400` mit verständlicher Meldung
- Ohne Kontendatei: `503` wie bei jedem schreibenden Aufruf
- Erfolg: `200` mit `user` und `notes`, etwa dem Hinweis auf ein kurzes Passwort

Es gelten dieselben Regeln wie bei `--reset-admin-password`: die Grenzen
`auth.password_min_length` und `auth.password_max_length` aus `bridge.properties`,
ein Hinweis unter 12 Zeichen, Wirkung ohne Neustart. Geändert wird nur das eigene
Passwort; andere Konten bleiben, wie sie sind. Ein vergessenes Passwort lässt
sich nur am Rechner der Bridge zurücksetzen, im Browser gibt es kein Zurücksetzen
ohne Anmeldung. Nach der Änderung fragt der Browser beim nächsten Speichern nach
dem neuen Passwort.

#### POST /api/v1/competition/new

Beginnt einen neuen Wettkampf (#166). WinLaufen meldet einen Wechsel nicht;
nur diese Bedienaussage sagt, dass Ergebnisse und Startliste des bisherigen
Wettkampfs vorbei sind. Ein Import allein bleibt ein Update.

- Die Startliste des neuen Wettkampfs ist optional. Mit Datei gelten die
  Regeln des Imports: roher Body, Dateiname im Query-Parameter `name`,
  höchstens 16 MiB, CSV, TXT oder XLSX. Ohne Datei bleibt der Body leer; ein
  Body ohne `name` ergibt `400`.
- `Content-Type: application/octet-stream`, sonst `415`
- `Origin` muss passen, sonst `403`
- Unlesbare Datei: `400` mit der Meldung des Imports; nichts wird geändert
- Startliste nicht speicherbar: `500`; nichts wird geändert
- Erfolg: `200` mit `generation`, `source`, `sourceLabel`, `entryCount`,
  `classCount` und `encoding` der neuen Startliste; ohne Datei
  `generation: 0` und `encoding: null`

Ablauf in der Bridge: Die Datei wird geprüft, bevor sich etwas ändert. Dann
schließt die Bridge alle Ausgänge, speichert die neue Startliste oder löscht
die bisherige, löscht Wettkampfstand, aktuellen Einlauf, Einlaufhinweise und
Nachricht und verbindet jedes Ziel in einem neuen `streamId` neu. Uhr,
Verbindung zu WinLaufen, Zeitzone, Darstellung und Ziele bleiben. Schlägt das
Speichern fehl, verbinden die Ziele im bisherigen Strom neu.

#### POST /api/v1/update/request

Fordert unter Windows die Aktualisierung an (#13, Weg B). Bridge Control ruft das
nach der Bestätigung im Dialog auf und öffnet danach die vom Installer
eingerichtete Adresse `winlaufen-web-upgrade:`. Das dort registrierte Kommando
liest `update.requestPending` aus `GET /api/v1/status`: Liegt eine Anforderung
vor, fragt es nicht noch einmal nach, sonst fragt es wie aus dem Startmenü.
Installiert wird immer das neueste Release, mit der Windows-Abfrage und der
Rückfrage des Setups, solange WinLaufen Daten liefert. Die Bridge führt nichts
aus.

- nur unter Windows, sonst `404`; unter Linux nennt der Dialog den Befehl
- nur über Loopback, also am Rechner selbst, sonst `403`
- `Content-Type: application/x-www-form-urlencoded`, sonst `415`
- `Origin` muss passen, sonst `403`
- ohne Inhalt; ein mitgeschickter wird nicht ausgewertet
- Erfolg: `200` mit demselben Objekt wie `update` im Status, `requestPending`
  ist `true`

Die Anforderung gilt 60 Sekunden und verfällt nur durch die Zeit; Lesen ändert
nichts.

#### Statuscodes von Bridge Control

| Code | Bedeutung |
|---|---|
| `200` | Erfolg |
| `400` | fehlerhafte Eingabe, JSON mit `error` |
| `401` | Anmeldung fehlt oder ist falsch |
| `403` | `Origin` passt nicht zum `Host`, bisheriges Passwort falsch oder Aufruf nicht vom Rechner selbst |
| `404` | unbekannter Pfad |
| `405` | Methode nicht erlaubt |
| `413` | Body größer als erlaubt |
| `415` | falscher `Content-Type` |
| `500` | interner Fehler, JSON mit `error` |
| `503` | keine gültige Kontendatei |

## Architekturentscheidung in Kurzform

- Zwei Runtimes und ein kleines Contract-Modul sind erforderlich.
- Die Bridge ist alleiniger Besitzer von Source, Veranstalter-Konfiguration,
  Canonical State und Output-Fan-out.
- Der Live Server besitzt ausschließlich die veröffentlichte Kopie und die
  öffentliche Browseroberfläche.
- Bridge → Live Server ist ein ausgehender, authentifizierter WebSocket pro
  Target; über Internet WSS.
- Jeder v0.1-Transfer ist ein vollständiger autoritativer Snapshot mit
  `streamId/sourceRevision` und ACK.
- LOCAL ist ein reguläres Output Target und keine zweite Architektur.
- Der Web Viewer spricht ausschließlich mit dem Live Server.
