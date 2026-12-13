# Sprecher-Web — Entwicklung

Zielgruppe: Entwickler und Integratoren. Hier stehen Voraussetzungen,
Quellcode-Build, Entwicklungsbetrieb und Tests. Für fertige Software verwenden
Anwender die [Installationsanleitung](INSTALLATION.md).
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md) ·
[Architektur](ARCHITECTURE.md) · [Release-Erzeugung](RELEASE.md).

## Aus dem Quellcode bauen

Voraussetzungen: Git und JDK 25. System-Maven ist nicht erforderlich, der
Wrapper liefert die im Repository festgelegte Maven-Version.

Repository erstmals auschecken:

```sh
git clone https://github.com/richtertoralf/winlaufen-web.git
cd winlaufen-web
```

Prüfen Sie `java -version` und `javac -version` auf JDK 25.
Unter Windows anschließend denselben Build mit dem Windows-Wrapper ausführen.

```sh
./mvnw clean package
```

```powershell
.\mvnw.cmd clean package
```

Ausführbare Artefakte:

```text
bridge/target/winlaufen-web-bridge.jar
live-server/target/winlaufen-web-live-server.jar
```

Distributionsarchive mit gebündelter, plattformspezifischer Runtime und deren
Veröffentlichung beschreibt [RELEASE.md](RELEASE.md).

Eingebetteter fremder Code: der QR-Code-Generator von Project Nayuki (MIT-Lizenz)
unverändert unter `bridge/src/main/java/io/nayuki/qrcodegen/`, bytegleich mit
Commit `9a217d443937` des Herstellers (03.11.2026); der Lizenzvermerk
in `bridge/src/main/resources/META-INF/LICENSE-qrcodegen.txt` und damit auch im
Bridge-JAR. Bridge Control erzeugt damit die QR-Codes der Ergebnisadressen
(#126).

## Installation aus dem Quellcode

Ein Checkout installiert den ausgecheckten Entwicklungsstand, nicht zwingend
eine veröffentlichte Version. Nach erfolgreichem Build den Installer aus dem
Repository ausführen; jeweils genau eine passende Rolle (Installationsprofil) wählen:

```sh
sudo ./installer/linux/install.sh --profile all-in-one
```

Unter Windows in einer PowerShell mit Administratorrechten im Repository:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\installer\windows\Install-WinLaufenWeb.ps1 -Profile AllInOne
```

Öffnen Sie den Checkout-Ordner mit `pom.xml` im Explorer und übernehmen Sie
dessen Pfad in die erhöhte PowerShell wie in der
[Windows-Anleitung](INSTALLATION.md#installer-starten). Verwenden Sie hier
den Checkout statt des dort beschriebenen Paketordners. Eine aktive
Sprecher-PC-Verbindung vor der Installation trennen und danach wieder verbinden.
Profilwerte, Dienstverwaltung und Pfade werden dort zentral beschrieben.

Die Setup-EXE entsteht aus einer Distribution mit Runtime und Inno Setup 6
(`ISCC.exe`, zum Beispiel per `winget install JRSoftware.InnoSetup`):

```powershell
.\installer\common\build-dist.ps1 -WithRuntime
ISCC.exe /DAppVersion=0.0.0-dev /DDistDir=$PWD\dist /O$PWD\dist-setup installer\windows\WinLaufenWeb-Setup.iss
```

Ein Checkout enthält keine gebündelte Runtime: Die Installer erkennen
`bridge/target/` und `live-server/target/` und verlangen System-Java ≥ 25.
Bei einer Distribution mit `runtime/` wird dagegen diese Runtime installiert
und verwendet. Eine selbst gebaute Distribution kann damit auch auf einem
Rechner ohne System-Java installiert werden. Auf Raspberry Pi ist derzeit
ein passender Build nötig, da kein ARM-Releasepaket bereitsteht.

## Entwicklerinstallation aktualisieren

Im vorhandenen Checkout zunächst eigene Änderungen prüfen und sichern:

```sh
git status
git pull --ff-only
./mvnw clean package
sudo ./installer/linux/install.sh --profile all-in-one
```

`winlaufen-web --version` nennt danach als Herkunft den lokalen Checkout mit
Branch; ein Stand ohne Release-Tag trägt den Zusatz `(Entwicklungsstand)`.
Unter Windows stattdessen `.\mvnw.cmd clean package` und danach den
Windows-Installer wie oben verwenden. Die gewählte Rolle beibehalten.
Ein Wechsel auf ein fertiges Releasepaket ist möglich: Beide Installerwege
schreiben in dieselben Installationspfade. Erhalt der Konfiguration und
Reihenfolge bei getrennten Rechnern: [Upgrade](INSTALLATION.md#3-upgrade).

## Entwicklungsbetrieb

Getrennt starten — auch im Entwicklungsbetrieb bleiben es zwei Prozesse:

```sh
java -jar live-server/target/winlaufen-web-live-server.jar
java -jar bridge/target/winlaufen-web-bridge.jar
```

All-in-One-Entwicklungsbetrieb:

```sh
./devtools/start-local.sh
./devtools/status-local.sh
./devtools/restart-local.sh
./devtools/stop-local.sh
```

Einzelne Runtime verwalten:

```sh
./devtools/component.sh start|stop|restart|status bridge
./devtools/component.sh start|stop|restart|status live-server
```

## Tests

Reproduzierbarer Zwei-Prozess-/Multi-Endpoint-Smoke — eine Bridge, zwei Live
Server, Ausfall, Neustart, Full Resync; benötigt keine WinLaufen-Installation:

```sh
./mvnw package
./devtools/smoke-fanout.sh
```

Originale Einlaufhinweise durch die gesamte Parser-/Bridge-/Live-Server-Kette
prüfen (synthetische Protokollbytes, ausschließlich Loopback):

```sh
java --class-path bridge/target/winlaufen-web-bridge.jar:live-server/target/winlaufen-web-live-server.jar devtools/FinishHistorySmoke.java
```

Unter Windows die beiden JAR-Pfade im Classpath mit `;` trennen. Optional kann
ein vorhandenes temporäres Ausgabeverzeichnis übergeben werden; dort landen
synthetische Read-API-Antworten für Consumer-Integrationstests. Geprüft werden
drei Ergebnisblöcke innerhalb einer Sekunde, angehaltener Live-Ingest,
HTTP-Verlauf, `roundOrHeat` je Klassentabelle und je Hinweis, eine Tabelle
je gelieferter Runde,
Bridge-/Browser-Reconnect, die neuen Startnummern des Blocks während der
Unterbrechung als `table_new`-Hinweise und ein originaler Korrekturhinweis.
Die begrenzte Retention wird zusätzlich durch `FinishHistoryTest` geprüft.

Installer-Prüfungen ohne root und ohne systemd:

```sh
./installer/tests/run-installer-tests.sh
./installer/tests/run-release-workflow-tests.sh
```

Live-Test gegen eine echte WinLaufen-Quelle:

```sh
./devtools/smoke-winlaufen-clock.sh <winlaufen-host> [port]
```

Die manuellen Abnahmen stehen in [SMOKE_TESTS.md](SMOKE_TESTS.md).

Die Testsuite muss über reine Unit-Tests hinaus auch Modulgrenzen und
Laufzeitverhalten festschreiben, das ein einzelner Unit-Test nicht zeigt:
Contract-Limits, Fan-out über echte WebSocket-Verbindungen, Failure-Isolation
zwischen Output Targets, Retry-Backoff, Full-Snapshot-Resync nach einem Ausfall
und den Revisionsschutz im Browser.

Die realen Protokollaufzeichnungen unter `testdata/protocol/` sind für das
Quellprotokoll maßgeblich; die Regeln dazu stehen in
[WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md#status).

## Aufzeichnungen wiedergeben

`devtools/WinLaufenReplay.java` spielt eine Aufzeichnung des Stroms von TCP
4444 als Ersatz für WinLaufen aus (#26). Das kann eine
[Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) der Bridge sein
oder eine Testaufzeichnung unter `bridge/src/test/resources/protocol/`. Jede
Verbindung bekommt den Strom ab dem ersten Byte; danach bleibt sie offen, bis
der Client sie schließt. Die Bridge kennt keinen Wiedergabemodus: Sie verbindet
sich damit wie mit WinLaufen und liefert dieselben Snapshots und dieselbe
Wettkampfzeit (`RecordingReplayTest`). Gestartet wird es als Quelltext, mit
einem JDK:

```sh
java devtools/WinLaufenReplay.java recordings/winlaufen-20261212T090000.000Z.bin
```

| Option | Wirkung |
|---|---|
| ohne | Liegt die `.times`-Datei daneben, kommen die Bytes in den aufgezeichneten Abständen, sonst gleichmäßig mit 2048 Bytes/s |
| `--speed F` | aufgezeichnete Abstände F-mal schneller |
| `--rate N` | gleichmäßig N Bytes/s statt der aufgezeichneten Abstände; `0` sendet alles auf einmal |
| `--port P` | Port, Standard `4444`; `0` wählt einen freien und nennt ihn |
| `--bind A` | Adresse, Standard `127.0.0.1`; `0.0.0.0` bedient auch andere Rechner |
| `--once` | endet nach der ersten Verbindung |

In Bridge Control steht dann unter „Wo läuft WinLaufen?“ „Auf diesem Computer“
oder die Adresse des Rechners mit der Wiedergabe. Die Quelle der Bridge bleibt
fest auf TCP 4444. Auf einem Rechner, auf dem WinLaufen läuft, gehört dieser
Port WinLaufen; dort läuft die Wiedergabe deshalb auf einem anderen Rechner mit
`--bind 0.0.0.0`.

Die Bridge nimmt eine Wiedergabe wie neue Daten von WinLaufen. Hat sie schon
einen Stand, kann eine Wiedergabe ab dem ersten Byte die Einlaufhinweise ein
zweites Mal auslösen. Für einen sauberen Ausgangsstand vorher in Bridge Control
**Neuer Wettkampf …** wählen.

Format einer Rohdatenaufzeichnung:

- `winlaufen-<UTC-Zeit>.bin`: die empfangenen Bytes einer Verbindung,
  unverändert ab `aced0005`, wie die Testaufzeichnungen;
- `winlaufen-<UTC-Zeit>.times`: die Kopfzeile `# bytes-received
  receive-time-utc`, danach je gelesenem Abschnitt eine Zeile mit der Zahl der
  bis dahin empfangenen Bytes und der Empfangszeit als ISO-8601 in UTC, etwa
  `131769 2026-12-12T09:45:00.123Z`.

Aufzeichnungen aus einem echten Wettkampf enthalten echte Teilnehmerdaten und
kommen nicht ins Repository.

## Konfiguration

Die einzige Veranstalter-Konfiguration liegt in der Bridge. Bridge Control
verwaltet Quelle, Output Targets und die öffentliche Darstellung.
Target-Secrets werden nie über die Control-API an den Browser zurückgegeben.

Installierte Konfigurationspfade und Dienstparameter stehen in
[INSTALLATION.md](INSTALLATION.md#5-verzeichnisse). Im Entwicklungsbetrieb
liegt die Bridge-Konfiguration standardmäßig unter
`${user.home}/.winlaufen-web/config.properties`.

Der Pfad wird über die Systemproperty `winlaufen.bridge.config` gesetzt; ohne
sie gilt der Ort im Benutzerprofil. Das Dateiformat ist in allen Fällen
identisch.

Der Live Server besitzt ausschließlich technische Konfiguration. Er liest sie
aus Java-Systemproperties, danach aus der Datei, die `winlaufen.live.config`
nennt (dieselben Schlüssel, eine Zeile `schlüssel=wert` je Wert). Das Secret
liest er zuletzt aus der Umgebungsvariable `WINLAUFEN_LIVE_SECRET`. Im Betrieb
steht das Secret nie in der Kommandozeile
([Installation](INSTALLATION.md#4-prioritäten)); für die Entwicklung bleibt
`-Dwinlaufen.live.secret` möglich.

```text
winlaufen.live.http.bind       default 0.0.0.0
winlaufen.live.http.port       default 44440
winlaufen.live.websocket.bind  default 0.0.0.0
winlaufen.live.websocket.port  default 44441
winlaufen.live.channel         default local
winlaufen.live.secret          default <live-secret>
```

Ein Live Server bedient genau einen Channel. Die Channelbindung des Ingest beschreibt der [Bridge-Ingest](MODULAR_ARCHITECTURE.md#bridge-ingest).

## Transportregel für Output Targets

`ws://` oder `wss://` wählt der Betreiber mit der Adresse; nach Art der
Adresse wird nichts gesperrt (Entscheidung vom 29.11.2026, #14). `wss://` wird
immer mit der regulären Zertifikats- und Hostnamenprüfung verbunden, ohne
Rückfall auf `ws://`. Jedes `ws://`-Ziel außerhalb dieses Rechners trägt einen
dauerhaften Hinweis (`EndpointPolicy.transportWarning`), sichtbar in Bridge
Control und im Bridge-Log, weil mit der Verbindung auch der Schlüssel der
Bridge unverschlüsselt übertragen wird. Wildcard- und Multicast-Adressen sind
kein Ziel. `RICHTER_PROJECTS` erfordert immer `wss://`.

Schreiben darf an einen Live Server nur eine freigegebene Bridge
([Bridge freigeben](INSTALLATION.md#bridge-am-live-server-freigeben)). Im
Entwicklungsbetrieb übernimmt `devtools/start-local.sh` das wie der Installer
bei All-in-One: Es gibt die Bridge mit ihrem Schlüssel aus
`~/.winlaufen-web/config.properties` am lokalen Live Server frei. Für Tests und
Smoke-Skripte bleibt ein ausdrücklich gesetzter Schlüssel möglich
(`-Dwinlaufen.live.secret=<wert>` am Live Server, derselbe Wert im Target).
Ebenso legt `devtools/start-local.sh` beim ersten Lauf das Konto `admin` für
Bridge Control an und zeigt das Passwort einmal an
([Anmeldung](INSTALLATION.md#bridge-control-anmeldung)); `java -jar
bridge/target/winlaufen-web-bridge.jar --reset-admin-password` setzt es neu.

## Upgrade einer v0.1-Konfiguration

Eine vormodulare Konfiguration wird beim ersten Start deterministisch
übernommen:

- `winlaufen.host` wird zu `source.host`;
- `public.show*` wird zu `presentation.show*`;
- der frühere exklusive LOCAL-Output-Modus wird zum ersten regulären Output
  Target `local`;
- `websocket.port` wird als Port des lokalen Ingest-Endpunkts übernommen.

`http.port` gehört mit der Prozessgrenze zum Live-Server-Prozess und kann nicht
in die Bridge-Konfiguration migriert werden. Weicht einer der alten Webports vom
damaligen Standard ab, gibt die Bridge beim Start einen Hinweis mit der
passenden Startzeile für den Live Server aus:

```text
Hinweis: Die früheren Webports gehören jetzt zum Live-Server-Prozess.
Starte ihn mit: -Dwinlaufen.live.http.port=9080 -Dwinlaufen.live.websocket.port=9081
```

Die damaligen Ports 8080, 8081 und 8090 sind **historisch** und keine aktuellen
Standardwerte. Der Installer migriert ausschließlich diese exakten früheren
Installer-Defaults einmalig auf den festen Portblock 44440–44442; individuelle
Werte außerhalb dieser ehemaligen Defaults bleiben unverändert.

## Technische Namen

Sichtbar heißt das Produkt **Sprecher-Web**. Der Name lehnt sich bewusst an
den etablierten WinLaufen-„Sprecher-PC" an. Die öffentliche Oberfläche trägt den
Untertitel **Live-Ergebnisse aus WinLaufen und WinSpringen** — das beschreibt die Herkunft der
angezeigten Daten. Die Browsertitel lauten **Live-Ergebnisse · Sprecher-Web**
und **Bridge Control · Sprecher-Web**.

Technische Bezeichner bleiben aus Kompatibilitätsgründen zunächst unverändert,
damit bestehende Befehle, Upgrade-Pfade und Deinstallationen weiter
funktionieren:

- Maven-Artefakte und JARs `winlaufen-web-*`
- Java-Packages `de.winlaufen.web.*`
- Installationspfade `/opt/winlaufen-web`, `/etc/winlaufen-web`,
  `C:\Program Files\WinLaufen Web`
- systemd-Units `winlaufen-bridge.service`, `winlaufen-live-server.service`
- geplante Aufgaben `WinLaufen Web Bridge`, `WinLaufen Web Live Server`
- Firewall-Regel-IDs `WinLaufenWeb-*`
