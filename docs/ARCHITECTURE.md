# Sprecher-Web — Architecture

Zielgruppe: Entwickler und Integratoren.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

Kurzer IST-Stand der in [MODULAR_ARCHITECTURE.md](MODULAR_ARCHITECTURE.md)
festgelegten Zielarchitektur. Vollständige Entscheidungen, Contract-Felder
und Sicherheitsregeln stehen ausschließlich dort — hier keine Duplikate.

## Produktname

- Sichtbar: **Sprecher-Web**, öffentliche Oberfläche mit dem Untertitel
  „Live-Ergebnisse aus WinLaufen und WinSpringen"
- Technisch (Kompatibilität): `winlaufen-web-*`, Java-Packages,
  Installationspfade bleiben unverändert
- Keine Web-Version von WinLaufen — nutzt nur dessen Sprecher-PC-Schnittstelle
- Bridge Control zeigt LOCAL vereinfacht im Schritt „Live-Ergebnisse weitergeben"
  (ID/Typ/Endpoint/Channel/Secret verborgen); intern ein normales Output
  Target

## Module und Prozesse

```text
WinLaufen --TCP/4444, read-only------------------->|
Startlisten-Dateiexport --Bridge Control---------->|
                                                   v
                                        winlaufen-web-bridge
                                          Canonical Competition State   memory-only
                                          CanonicalStartList            persistent
                                                   |
                                                   |  ausgehend WS/WSS
                                                   |    Snapshot + ACK  je Revision
                                                   |    StartList       nur bei Import
                                                   |                    oder Connect
                                                   v
                                     winlaufen-web-live-server
                                          Published Competition State   memory-only
                                          Published StartList           memory-only
                                                   |
                                                   |  HTTP + Browser-WebSocket
                                                   v
                                              Web Viewer
                                          Uhr / LIVE / Ergebnisse
                                          Startliste nach Klassen
                                                   |
                                                   |  HTTP Read API 44440
                                                   v
                                          externe Consumer
                                          FSO, GFX Engine, Monitoring
```

Der Zeitpfad läuft parallel dazu und ist eine eigene Kette von Messpunkten:

```text
WinLaufen Uhrtelegramm  UhrHH:MM:SS, Sekundenauflösung
        |
        v
Bridge  Clock Sample:   Revision, Empfangszeit, Messdifferenz,
                        Wettkampfzone + Herkunft, Referenzstatus
        |
        v
Live Server  eigene Messung desselben Samples beim Eintreffen
        |
        v
Read API  beide Messungen nebeneinander, ohne Auswahl und ohne Korrektur
```

Fünf Dinge bleiben dabei getrennt und werden nie ineinander gerechnet:
**Zeitmessung**, **Verbindung/Freshness**, **Startliste**, **Ergebnisse** und
**Präsentation**. Vollständig: [API.md](API.md).

- Root-POM: reiner Aggregator, keine Runtime-Klassen
- `winlaufen-web-contract`: kleine Bibliothek, kein Prozess
- Bridge und Live Server: getrennte JARs, kein gemeinsamer Prozess/Store,
  kein In-Process-LOCAL-Pfad

## State und Konfiguration

- WinLaufen = Source Authority
- Bridge: memory-only Canonical State, `streamId`/`sourceRevision`, einzige
  Veranstalter-Konfiguration, unabhängige Output-Worker
- Bridge zusätzlich: in Bridge Control importierte Startliste mit eigener
  `generation`, neben der Konfiguration persistiert und über einen Neustart
  hinweg gültig. Veranstalterdaten, kein Quell-State
- Bridge auf Wunsch: [Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung)
  der empfangenen Bytes je Verbindung, nur lokal und nie zurückgelesen (#26)
- Startliste als eigener Nachrichtentyp im Fan-out: nach jedem Import und
  auf jeder neuen Output-Verbindung, **nicht** mit Uhr- oder
  Ergebnisänderungen
- Live Server zusätzlich: Published StartList je Channel, memory-only,
  vollständiger Replace; nach Neustart liefert der Bridge-Reconnect sie
  wieder
- Web Viewer: Startliste klassenweise in Importreihenfolge, als eigene
  Browsernachricht neben dem Zustandssnapshot
- Live Server: pro Channel memory-only Published State mit eigener
  `publicationRevision`
- Bridge und Live Server sind zusätzlich **Messstellen**: Bei jedem erkannten
  WinLaufen-Uhrtelegramm erzeugt die Bridge ein **Clock-Sample** mit eigener
  Revision, ihrer Systemzeit beim Empfang, der Differenz zur Wettkampfzeit, der
  verwendeten Wettkampf-Zeitzone samt deren Herkunft und dem Status ihrer
  Zeitreferenz; der Live Server misst dasselbe Sample beim Eintreffen erneut und
  rechnet dabei mit der Zone aus dem Sample, nie mit seiner eigenen. Die
  gemessene Differenz ist eine Messdifferenz gegen die jeweilige Systemuhr und
  ausdrücklich kein ermittelter Uhrenfehler: WinLaufen liefert Sekundenauflösung,
  und Umschaltmoment, Sendezeitpunkt und Transportdauer sind unbekannt. Ein Sample entsteht auch bei unverändertem Uhrwert — nur so
  ist „Uhr steht fachlich still" von „es kommen keine Telegramme mehr"
  unterscheidbar. Snapshots ohne Uhrtelegramm führen das bestehende Sample
  unverändert mit
- Live Server zusätzlich: seit wann die Wettkampfzeit ihren aktuellen Wert hat,
  wann zuletzt irgendein Snapshot ankam und der Zustand der eigenen
  Bridge-Ingest-Verbindung. Alles Metadaten der Read API; nichts davon fließt je
  in die Wettkampfzeit ein
- Keine Stufe korrigiert die Wettkampfzeit, wählt einen Offset aus, kalibriert
  oder bewertet, welche Messstelle genauer ist. Ein Referenzstatus wird nur dann
  als synchronisiert gemeldet, wenn das feststellbar ist — heute nirgends, also
  durchgehend `UNVERIFIED`
- Die Wettkampf-Zeitzone ist ohne Eintrag `Europe/Berlin`, der fachliche Standard
  für WinLaufen; das Sample kennzeichnet sie dann als `APPLICATION_DEFAULT`. Die
  Zone des Rechners bestimmt sie bewusst **nicht** — sie ist ein Zufall der
  Einrichtung und würde auf einem UTC-Host jede Differenz verschieben. Für das
  Ausland wird `competition.timezone` in `bridge.properties` gesetzt.
  Zeitzonenherkunft und Uhrqualität sind getrennte Angaben
  Damit lässt sich „WinLaufen getrennt" von „Bridge getrennt" unterscheiden —
  die browserseitige `SourceHealth` wird beim Bridge-Verlust bewusst abgewertet
  und kann das allein nicht ausdrücken
- Browser: nur flüchtige öffentliche Kopie
- `BridgeConfig`: Source, 0..n Targets, Presentation Config
- Live Server kennt nur technische Bind-/Channel-/Ingest-Credential-Config

### Startliste

**CanonicalStartList** — gehört der Bridge, persistent neben ihrer
Konfiguration, vollständiger Ersatz bei jedem angenommenen Import, ob Export
oder Wettkampfdatei, eigene `generation`. Nur die Ausschreibungsdaten der letzten
Wettkampfdatei überstehen den Import eines Exports (#158, MODULAR_ARCHITECTURE.md
§5.1). Es gibt **kein Teilnehmer-ID-Konzept**: die Quelle liefert keins,
also erfindet keine Stufe eins. Kanonisch eindeutig ist `(className, bib)`;
dieselbe Startnummer in verschiedenen Klassen ist erlaubt. Die `generation`
versioniert nur diesen Bestand und ist keine Wettkampf-, Lauf- oder
Teilnehmerkennung.

**StartList Publication** — eigener Nachrichtentyp auf derselben
Ingest-Verbindung, **nicht** Bestandteil des häufigen Competition-State-
Snapshots. Voller Snapshot, kein Delta. Gesendet nach einem erfolgreichen
Import, beim ersten Verbindungsaufbau und bei jedem Reconnect; **nicht** bei
Uhr-, Ergebnis-, Health- oder Präsentationsänderungen und nicht bei einem
abgelehnten Import. Jedes aktivierte Output Target erhält seinen eigenen Sync.

**Live Server** — hält die Startliste memory-only und ersetzt sie vollständig.
Die Bridge bleibt die autoritative Quelle; nach einem Live-Server-Neustart
liefert sie den Bestand beim Reconnect von selbst erneut, ohne erneuten Import.

**Web Viewer** — eigener Startlistenbereich, klassenweise Darstellung mit
Vor-/Zurück-Navigation und direkter Klassenauswahl. Reihenfolge der Klassen und
der Teilnehmer bleibt die des Imports.

**Read API** — der Live Server stellt den veröffentlichten Zustand zusätzlich
über die [in API.md beschriebene Schnittstelle](API.md) bereit. Ein Ereignisstrom
(`/api/v1/events`, Server-Sent Events) sagt externen Consumern, wann sie neu
lesen sollen; er trägt nur Revisionen. Die Startliste
wird erst beim HTTP-Read mit dem laufenden State zusammengeführt, nie mit einem
eingefrorenen Zeitblock gespeichert.

Details: MODULAR_ARCHITECTURE.md §5 (State Ownership), §5.1 (Startliste), §6
(Contract inkl. Startlistennachricht), §9 (Konfigurationsbesitz).

## Transport und Ausfallgrenzen

Implementiert wie in MODULAR_ARCHITECTURE.md §7 (Transportentscheidung),
§8 (Output-Target-Modell) und §10 (Failure Isolation) festgelegt — Retry-
Timing, Coalescing, `STALE`-Zustand, Nachrichtenlimits, ws/wss-Policy. Keine
Abweichung vom Zieldesign bekannt.

## Netzwerkvertrag

Vollständige, verbindliche Tabelle: MODULAR_ARCHITECTURE.md §4.
Kurzreferenz:

| Port  | Dienst                                             |
| ----- | --------------------------------------------------- |
| 4444  | WinLaufen (Bridge → WinLaufen, nur ausgehend)        |
| 44440 | Live Server: Web View / Public HTTP / Read API       |
| 44441 | Live Server: Browser-WebSocket + Bridge-Ingest       |
| 44442 | Bridge Control (nur vertrauenswürdiges LAN, v0.1 ohne Auth) |

Installation prüft nur die eigenen Listener-Ports des gewählten Profils;
kein Ersatzport bei Belegung. Linux-Firewalls bleiben unverändert; Windows
erhält nur die profilabhängigen Private-/Domain-Regeln.

## Installationsprofile

Details: [INSTALLATION.md](INSTALLATION.md).

| Profil            | Prozesse             | systemd-Units (Linux)                        |
| ------------------ | --------------------- | ---------------------------------------------- |
| All-in-One         | Bridge + Live Server  | `winlaufen-bridge`, `winlaufen-live-server`    |
| Bridge only        | Bridge                 | `winlaufen-bridge`                             |
| Presentation Node  | Live Server            | `winlaufen-live-server`                        |

- All-in-One = zwei getrennte Prozesse, kein kombinierter Prozess, kein
  In-Process-Kurzschluss für LOCAL
- Bridge-Konfigurationsort: `winlaufen.bridge.config` Systemproperty falls
  gesetzt (z. B. `/etc/winlaufen-web/bridge.properties`), sonst
  `${user.home}/.winlaufen-web/config.properties`

## Genauigkeitsgrenze

Sprecher-Web ist kein hochpräzises Zeitmess-, PTP- oder
Broadcast-Timecode-System. Für die vorgesehenen On-Screen- und
Broadcast-Anwendungen wird eine zeitliche Zuordnungsgenauigkeit in der
Größenordnung von etwa 100 ms angestrebt. Rohzeitstempel werden trotzdem mit der
jeweils verfügbaren höheren Auflösung erfasst und unverändert bereitgestellt.
Zusätzliche Komplexität für deutlich höhere Präzision wird nur eingeführt, wenn
sie für den Anwendungsfall tatsächlich erforderlich ist.

Das ist eine **Architektur- und Designgrenze**, keine zugesagte Eigenschaft
einer einzelnen API-Antwort. Die WinLaufen-Uhr liefert Sekundenauflösung, und
ohne belegbare Zeitreferenz meldet die API `UNVERIFIED` — was in einem vom
Internet getrennten Vereinsnetz der Normalfall und kein Fehlerzustand ist.

## Bekannte Prototyp-Einschränkung

Bridge-Ingest ist authentifiziert: Schreiben darf nur eine am Live Server
freigegebene Bridge (#14, #34), und zwar nur eine zugleich: Eine zweite
Verbindung weist der Live Server ab, solange die erste offen ist (#15,
[Bridge-Ingest](MODULAR_ARCHITECTURE.md#bridge-ingest)). Änderungen in Bridge Control verlangen eine
Anmeldung (#56).
Details: [INSTALLATION.md, Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen).
