# Sprecher-Web — Manuelle Abnahmetests

Zielgruppe: Entwickler und Integratoren sowie Maintainer.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

Diese Szenarien lassen sich nicht sinnvoll automatisieren, weil sie echte
Windows-Rechner, mehrere Maschinen und eine reale WinLaufen-Installation
benötigen. Sie sind vor dem ersten produktiven Einsatz durchzuführen.

Was bereits automatisiert geprüft ist, steht in
[INSTALLATION.md](INSTALLATION.md) und wird durch
`installer/tests/run-installer-tests.sh` sowie `./mvnw test` abgedeckt.

Ein Szenario mit WinLaufen oder WinSpringen setzt voraus, dass die
Sprecher-PC-Schnittstelle dort unter **Abwicklung → Sprecher-PC… → Verbinden**
aktiviert wurde; beide Programme haben dasselbe Menü. Vorher ist „Keine
Verbindung“ (`DISCONNECTED`) der erwartete Zustand und kein Fehler. WinSpringen
sendet keine Uhr; „Verbunden“ ohne Wettkampfzeit ist dort richtig.

Erwartete HTTP-/WebSocket-Endpunkte: [Endpunktübersicht](MODULAR_ARCHITECTURE.md#endpunktübersicht).
WinLaufen wird read-only über TCP 4444 angesprochen.

TCP 44440/44441 müssen für die vorgesehenen Viewer im LAN/WLAN erreichbar
sein, TCP 44442 für die vorgesehenen Administrationsgeräte. TCP 4444 ist nur
die ausgehende Bridge-Verbindung zum WinLaufen-PC.

Für alle Installationsszenarien gilt: Nur Fehler der lokalen Installation
(Dienst/Task, eigener Listener, lokaler HTTP-Endpunkt oder benötigte Datei)
müssen den Installer scheitern lassen. Eine nicht verbundene WinLaufen-Quelle
oder ein nicht erreichbares Output Target wird im Abschlussbericht diagnostiziert
und darf weder Exit-Code 0 noch die Erfolgsmeldung verhindern. Beim lokalen
All-in-One-Target ist `DISCONNECTED` eine deutlich sichtbare Warnung, aber kein
Installationsfehler.

---

## A — Windows All-in-One

```text
WinLaufen + Bridge + Live Server
auf demselben Windows-11-PC
```

1. `.\installer\windows\Install-WinLaufenWeb.ps1` als Administrator, Profil
   `All-in-One` (Standardauswahl bestätigen).
2. Prüfen, dass der Installer **keine** Netzwerkadresse abfragt.
3. Prüfen, dass die drei Regeln `WinLaufenWeb-HTTP-44440`,
   `WinLaufenWeb-WebSocket-44441` und `WinLaufenWeb-BridgeControl-44442` nur für
   Private-/Domain-Netze existieren. Keine Public-Regel darf angelegt sein.
4. WinLaufen starten.
5. `http://localhost:44442/` öffnen: Source-Health wechselt auf „Daten aktuell“ (`CONNECTED`),
   die WinLaufen-Uhr läuft, das Target `local` steht auf `CONNECTED` mit
   fortschreitender ACK-Revision.
6. `http://localhost:44440/` öffnen: LIVE zeigt die aktuelle Klasse, die
   Current-Finish-Zeile ist blau hervorgehoben. Die Schaltfläche **Dunkel**
   wechselt Bridge Control und Web View ohne Neuladen in den dunklen Modus; die
   Wahl bleibt nach dem Neuladen erhalten, Zustandswörter, Tabellen und
   Formulare bleiben in beiden Modi lesbar.
7. Web View und Bridge Control zusätzlich von einem vorgesehenen LAN-Gerät über
   die Host-IP aufrufen.
8. **Ohne jede weitere Konfiguration** muss dieser Zustand erreicht werden.
9. PC neu starten. Nach dem Boot und **ohne Anmeldung an einer Konsole** müssen
   beide Aufgaben wieder laufen:
   `Get-ScheduledTaskInfo -TaskName 'WinLaufen Web Bridge'`.
10. Live-Ergebnisse erneut öffnen: Daten laufen wieder.

### Protokoll: realer Windows-E2E-Nachweis vom 30.08.2026

Dies ist ein realer **Developer-/Source-E2E-Test**, **keine** abschließende
Endanwender-Fresh-Install-Abnahme.

Umgebung:

```text
Windows 11 x64
WinLaufen
Sprecher-Web 0.2.0-SNAPSHOT
Profil AllInOne
System-Java 25 (Developer-/Source-Test, keine gebündelte Runtime)
```

Real bestätigt:

| # | Nachweis |
|---|---|
| 1 | Installer läuft erfolgreich durch |
| 2 | geplante Aufgabe `WinLaufen Web Bridge` läuft |
| 3 | geplante Aufgabe `WinLaufen Web Live Server` läuft |
| 4 | TCP 44440 lauscht |
| 5 | TCP 44441 lauscht |
| 6 | TCP 44442 lauscht |
| 7 | HTTP auf 44440 liefert 200 |
| 8 | HTTP auf 44442 liefert 200 |
| 9 | das lokale interne Target ist verbunden |
| 10 | WinLaufen ohne aktivierte Sprecher-PC-Verbindung wird nur als Warnung behandelt, nicht als Installationsfehler |
| 11 | nach **Abwicklung → Sprecher-PC… → Verbinden** verbindet sich die Bridge |
| 12 | reale Ergebnisdaten aus WinLaufen erscheinen in den Live-Ergebnissen |
| 13 | Zugriff von einem zweiten Linux-Rechner im LAN erfolgreich |
| 14 | TCP 44440 und 44442 waren vom zweiten Rechner erreichbar |
| 15 | Live-Ergebnisse waren im Browser über die LAN-IP sichtbar |

Die in jenem Netz verwendete Adresse `http://192.168.95.198:44440/` ist ein
Beispiel aus dieser Umgebung und kein Vorgabewert.

Damit ist der Windows-AllInOne-Pfad von WinLaufen bis in den Browser eines
anderen Geräts im LAN praktisch bestätigt.

### Protokoll: Public-IPv4-Presentation-Node und Ausfallverhalten, 01.09.2026

Realer Test des Meilensteins `a3ba398` auf Branch `feat/public-ip-selfhost`.
Ebenfalls ein Developer-/Source-Test, keine Endanwender-Fresh-Install-Abnahme.

Umgebung:

```text
<winlaufen-pc>            Windows 11, WinLaufen mit Sprecher-PC-Schnittstelle
<bridge-host>             Linux, Profil All-in-One, im selben LAN
<presentation-node>       Ubuntu 24.04 Cloud-VM, oeffentliche IPv4, Profil [3]
<browser>                 Zuschauergeraet ausserhalb des Veranstaltungsnetzes
```

Die tatsächlich verwendeten Adressen sind bewusst nicht protokolliert: Die
gemietete öffentliche IPv4 gehört nach der Rückgabe einem anderen Server und
wäre als dauerhafte Angabe in der Projektdokumentation irreführend.

Real bestätigt:

| # | Nachweis |
|---|---|
| 1 | Windows-All-in-One-Installation und -Upgrade aus dem Source Checkout |
| 2 | Verbinden und Trennen der Sprecher-PC-Schnittstelle wird korrekt erkannt |
| 3 | Presentation Node mit öffentlicher IPv4 installiert; Web View und Ingest erreichbar |
| 4 | SELFHOST-Target in Bridge Control allein über die IP-Adresse angelegt |
| 5 | Live Server stop/start: Browser meldet den Ausfall und verbindet ohne Reload neu |
| 6 | kompletter Reboot des Presentation Node: gleiches Verhalten, Erkennung über das ausbleibende Lebenszeichen |
| 7 | Browser-Verbindung und WinLaufen-Quellenlage werden getrennt angezeigt |
| 8 | Wettkampfzeit bleibt bei jedem Ausfall stehen und wird nie lokal weitergezählt |
| 9 | nach dem Reconnect erscheint exakt der neu von WinLaufen gelieferte Zeitwert |
| 10 | Bridge stop/start: Quelle wird `DISCONNECTED`, der letzte Ergebnisstand bleibt sichtbar |
| 11 | nach dem Bridge-Neustart bleiben die bisherigen Ergebnisse sichtbar, bis WinLaufen einen neuen Klassensnapshot liefert |

Offen aus diesem Testlauf, siehe [technischer Projektstatus](STATUS.md#bekannte-technische-punkte-für-den-nächsten-arbeitsblock): belegter TCP-Port 4444 im `WinLaufenClient`-Test,
Umlautdarstellung des Installers unter Windows PowerShell 5.1 und die Frage, ob
ein Upgrade bei aktiver Sprecher-PC-Verbindung zuverlässig funktioniert.

### Protokoll: Installation aus dem Releasepaket v0.4.0

Anders als die beiden Protokolle oben ist dies **keine** Developer-/Source-
Installation, sondern die Installation der veröffentlichten Binary
Distributions. Weder `git clone` noch `./mvnw clean package` waren beteiligt.
Beide Archive wurden direkt vom GitHub Release geladen und ihre SHA256-Summe
gegen das veröffentlichte `SHA256SUMS` geprüft.

**Linux amd64 — Fresh Installation**

```text
Ubuntu 24.04.4 LTS, 10.77.0.132
winlaufen-web-0.4.0-linux-amd64.tar.gz
Profil all-in-one
```

Ausgangszustand: Eine frühere Installation war mit
`sudo ./installer/linux/uninstall.sh --purge` entfernt, ebenso `/opt/winlaufen-web`,
`/etc/winlaufen-web`, `/var/lib/winlaufen-web`, beide systemd-Units und das
Dienstkonto `winlaufen`. Zusätzlich entfernt waren OpenJDK 25, Maven, der
Source-Checkout `~/winlaufen-web` und `~/.m2`. Git blieb auf der VM installiert,
wurde für diese Installation aber nicht verwendet. Die Ports 44440–44442 waren
frei.

| # | Nachweis |
|---|---|
| 1 | SHA256 stimmt mit dem veröffentlichten `SHA256SUMS` überein |
| 2 | `tar -xzf`, dann `sudo ./installer/linux/install.sh --profile all-in-one` läuft erfolgreich durch |
| 3 | kein System-Java, kein Maven, kein Source-Checkout nötig |
| 4 | der Installer verwendet `/opt/winlaufen-web/runtime/bin/java`, also die gebündelte Runtime |
| 5 | Bridge-Dienst läuft |
| 6 | Bridge Control auf TCP 44442 erreichbar |
| 7 | Live Server läuft, Web View auf TCP 44440 |
| 8 | Live-WebSocket auf TCP 44441 |
| 9 | Output Target `local` ist `CONNECTED` |
| 10 | nach Eintragen von `192.168.95.198:4444` in Bridge Control: WinLaufen verbunden |
| 11 | im Web Viewer auf `http://10.77.0.132:44440/` erscheinen reale Live-Daten |
| 12 | die Startliste mit 46 Klassen wird korrekt angezeigt |

**Windows x64 — Clean Installation von Sprecher-Web**

```text
Windows 11, realer WinLaufen-PC
winlaufen-web-0.4.0-windows-x64.zip
Profil AllInOne
```

Ausgangszustand: Entfernt war ausschließlich Sprecher-Web selbst —
`C:\Program Files\WinLaufen Web`, `C:\ProgramData\WinLaufen Web`, die geplanten
Aufgaben `WinLaufen Web Bridge` und `WinLaufen Web Live Server`, die
`WinLaufenWeb-*`-Firewallregeln und die Listener auf 44440, 44441 und 44442.

Dies ist damit **keine** Fresh Installation eines neu aufgesetzten Windows:
Das originale WinLaufen lief auf demselben PC unverändert weiter und stellte
TCP 4444 mit eigenem Java-Prozess bereit, und **System-Java wurde bewusst nicht
entfernt**, weil andere Anwendungen auf diesem Rechner es benötigen. Genau
daraus folgt der eigentliche Nachweis: Die Sprecher-Web-Dienste verwendeten
trotz vorhandenem System-Java die mitgelieferte Runtime.

| # | Nachweis |
|---|---|
| 1 | SHA256 stimmt mit dem veröffentlichten `SHA256SUMS` überein |
| 2 | im entpackten ZIP vorhanden: `lib/winlaufen-web-bridge.jar`, `lib/winlaufen-web-live-server.jar`, `runtime/bin/java.exe`, `installer/windows/Install-WinLaufenWeb.ps1` |
| 3 | PowerShell als Administrator, `Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass` |
| 4 | `.\installer\windows\Install-WinLaufenWeb.ps1 -Profile AllInOne` läuft erfolgreich durch |
| 5 | geplante Aufgabe `WinLaufen Web Bridge` läuft |
| 6 | geplante Aufgabe `WinLaufen Web Live Server` läuft |
| 7 | die Prozesse verwenden `C:\Program Files\WinLaufen Web\runtime\bin\javaw.exe`, **nicht** das System-Java |
| 8 | TCP 44440, 44441 und 44442 lauschen; TCP 4444 gehört unverändert dem originalen WinLaufen |
| 9 | Bridge Control auf `http://localhost:44442/` erreichbar |
| 10 | Web Viewer auf `http://localhost:44440/` erreichbar |
| 11 | die Bridge ist mit dem lokalen WinLaufen auf `127.0.0.1:4444` `CONNECTED` |
| 12 | die Startliste mit 46 Klassen wird korrekt angezeigt |

Offen aus diesem Testlauf: die Installation aus dem Releasepaket auf einem
völlig neu aufgesetzten Windows-PC ohne jedes vorhandene Java. Ebenfalls in
diesem Lauf erneut aufgetreten und inzwischen behoben ist die falsche
Umlautdarstellung des Windows-Installers,
[Issue #5](https://github.com/richtertoralf/winlaufen-web/issues/5); der Fix
liegt in `main` und ist im veröffentlichten `v0.4.0`-ZIP **noch nicht**
enthalten.

### Protokoll: Upgrade und Neuinstallation auf `main`, 29.11.2026

```text
Windows 11 Pro x64 (Build 26300), Windows PowerShell 5.1
Paket aus main 9f8c577 (build-dist.ps1 -WithRuntime), Profil All-in-One
Ausgangslage: laufende Installation mit JARs vom 10.09.2026, System-Java,
früherer Standardschlüssel aktiv
```

| Schritt | Ergebnis |
|---|---|
| Upgrade über die laufende Installation | Exit 0. Wechsel auf die gebündelte Runtime; Startliste erhalten |
| Secret in Aufgabe und Prozess (#31) | vorher in beiden, nachher in keinem |
| `icacls live-server.properties`, `bridge-control-users` | nur `Administratoren:(F)`, `SYSTEM:(F)`, ohne Vererbung |
| Standardschlüssel (#34) | aus `live-server.properties` und `bridge.properties` entfernt; die lokale Bridge ist neu gekoppelt und ohne weiteren Schritt verbunden |
| Erstes Konto für Bridge Control (#56) | Passwort einmal angezeigt; `POST` ohne Anmeldung und mit falschem Passwort 401, mit richtigem angenommen; `GET` ohne Anmeldung 200 |
| `Uninstall-WinLaufenWeb.ps1 -Purge` | Aufgaben, eigene Firewallregeln, Programm- und Datenordner entfernt |
| Neuinstallation | Exit 0; lokale Bridge selbst gekoppelt; kein Secret in Aufgabe oder Prozess |
| Zweite Bridge auf demselben Rechner (#14) | wartet mit eigener Kennung; nach `--approve` verbunden (die lokale Bridge war dafür angehalten, ein Schreiber je Live Server); nach `--revoke` wartet sie wieder, die Web View bleibt erreichbar |

**Grenzen:**
- Ungeprüft sind eine Bridge auf einem zweiten Rechner, `--reset-admin-password` unter Windows und der Anmeldedialog im Browser.
- `bridge.properties` (mit dem Schlüssel des Ziels), `live-server-bridges` und `live-server-pending` erben die Rechte des Ordners, lokale Benutzer dürfen sie also lesen.
- `-Purge` entfernt den ganzen Datenordner, nicht nur die eigenen Dateien wie unter Linux (#33).

### Windows-Reinstall, Legacy-Migration und Fehlerfall (manuell offen)

Diese Prüfung muss auf einem echten Windows-11-System mit Windows PowerShell
und Scheduled Tasks erfolgen; die Linux-CI führt den Windows-Installer nicht
aus.

1. Von einer funktionierenden All-in-One-Installation aus die Konfiguration
   einmal über Bridge Control speichern. Prüfen, dass die Datei CRLF-Zeilenenden
   und das von `java.util.Properties.store()` erzeugte Escaping wie
   `ws\://127.0.0.1\:8081/bridge/v1/channels/local` besitzt.
2. Mit einer Sicherungskopie testen, dass beim Reinstall nur dieser exakte alte
   lokale Default auf 44441 migriert wird. Ein anderer Host, ein anderer Port
   und ein bereits auf 44441 stehender Endpunkt müssen unverändert bleiben.
3. Den Reinstall mit LF- und mit CRLF-Zeilenenden wiederholen. Eine
   Migrationsmeldung darf nur bei einer tatsächlichen Änderung erscheinen.
4. Aus der laufenden, funktionierenden Installation einen reversiblen Fehler
   einmal vor dem Stop der Tasks provozieren: die bisherigen Tasks müssen
   unverändert weiterlaufen.
5. Einen kontrollierten, reversiblen Fehler nach dem Stop provozieren. Prüfen,
   dass der Installer den Neustart der zuvor laufenden Tasks versucht und keine
   Erfolgsmeldung ausgibt.
6. Prüfen, dass Firewallregeln erst nach erfolgreicher Runtime-Validierung
   synchronisiert werden und ein Profilwechsel All-in-One → Bridge only
   weiterhin funktioniert.

---

## B — Linux All-in-One

```text
WinLaufen-PC
      |
      v
Linux Bridge + Live Server
```

1. `sudo ./installer/linux/install.sh --profile all-in-one`.
2. Ohne laufenden WinLaufen-PC muss der Installer Exit-Code 0 liefern und im
   Abschlussbericht die erfolgreiche lokale Installation getrennt von
   `WinLaufen-Quelle: DISCONNECTED` melden.
3. `systemctl status winlaufen-bridge winlaufen-live-server`: beide `active`.
   Falls das lokale Target noch nicht `CONNECTED` ist, muss der Installer dies
   deutlich warnend, aber nicht als Installationsfehler melden.
4. Bridge Control öffnen. Source-Health steht zunächst auf `DISCONNECTED`,
   weil WinLaufen nicht lokal läuft — das ist der erwartete Zustand.
5. **Nur** den WinLaufen-Host in Bridge Control auf die Adresse des
   WinLaufen-PCs ändern und speichern.
6. Source-Health wechselt auf `CONNECTED`, ohne Neustart eines Dienstes.
7. Live-Ergebnisse auf `http://<linux-host>:44440/` prüfen, auch von einem zweiten
   Gerät im LAN.
8. Bridge Control auf `http://<linux-host>:44442/` von einem vorgesehenen
   Administrationsgerät im LAN prüfen.
9. Rechner neu starten, Schritte 3, 7 und 8 wiederholen.

---

## C — Linux Bridge only

```text
WinLaufen
   |
   v
Linux Bridge
   |
   v
separater Presentation Node
```

1. Auf Rechner 1: `sudo ./installer/linux/install.sh --profile bridge-only`.
   Der Installer darf **nicht** nach einem Ziel fragen und die Installation
   nicht als fehlerhaft melden, obwohl WinLaufen und ein vorhandenes Target
   noch nicht verbunden sind. Beide Zustände müssen nur diagnostisch erscheinen.
2. Prüfen: `systemctl status winlaufen-live-server` meldet „not found" — auf
   diesem Rechner läuft bewusst kein Live Server.
3. Auf Rechner 2: `sudo ./installer/linux/install.sh --profile presentation-node`.
   Der Installer darf **nicht** nach einer Bridge-Adresse fragen und zeigt am
   Ende die lokalen IP-Adressen sowie den Hinweis „wartet auf eine Bridge" oder
   eine gleichwertige Aussage.
4. In Bridge Control auf Rechner 1:
   * WinLaufen-Host auf den WinLaufen-PC setzen,
   * über **Weiteren Live-Server verbinden** die IP-Adresse von Rechner 2
     eintragen. Daraus müssen
     der [Ingest-Endpunkt](MODULAR_ARCHITECTURE.md#bridge-ingest)
     auf Rechner 2 mit Channel `local` und
     eine deterministische ID entstehen; die Bridge erzeugt dafür einen
     eigenen Schlüssel.
5. Target zeigt `AWAITING_APPROVAL` („Wartet auf Freigabe am Live Server“) mit
   einer Kennung. Auf Rechner 2 zeigt `sudo winlaufen-web --status` dieselbe
   Kennung als wartend; `sudo winlaufen-web --approve <Kennung>` gibt sie frei.
   Danach wechselt das Target auf `CONNECTED`, ACK-Revision steigt.
6. Live-Ergebnisse auf `http://<rechner-2>:44440/` zeigen die Daten.

### Protokoll: Ablauf nach QUICKSTART_CLOUD, 30.11.2026

Zwei frische VMs mit Ubuntu 24.04: der Presentation Node in der einen, die
Bridge only in der anderen. Die Bridge erreichte den Server nur über die
Portweiterleitung eines dritten Rechners (TCP 44440 und 44441), wie ein
entfernter Server. Beide installiert aus einem Paket mit gebündelter Runtime,
gebaut aus `main` `df23122` (`build-dist.sh --with-runtime`), nicht aus einem
Release. Daten lieferte eine Ersatz-Quelle mit den Referenzmitschnitten
„mehrere Zeitnahmen“ auf `127.0.0.1:4444` der Bridge.

| Schritt | Ergebnis |
|---|---|
| Installation als normaler Benutzer mit `sudo ./installer/linux/install.sh`, Auswahl [3] bzw. [2] | ohne weitere Fragen; Presentation Node: Web View und Live WebSocket lauschen, „Bridge-Ingest wartet auf eine Bridge“; Bridge only: WinLaufen-Quelle `DISCONNECTED` nur als Warnung, erstes Passwort einmal angezeigt |
| Ziel mit der Adresse des weiterleitenden Rechners speichern | „Wartet auf Freigabe am Live Server“, Kennung, eigener Schlüssel, Hinweis auf unverschlüsselte Übertragung |
| `sudo winlaufen-web --status` auf dem Server | „wartet <Kennung> (<Rechnername der Bridge>)“ |
| `sudo winlaufen-web --approve <Kennung>` | Ziel nach 7 s `CONNECTED`, ACK-Revision steigt |
| Web View, `/api/v1/state`, `/api/v1/events` über die Weiterleitung | HTTP 200; zwei Klassen mit ihren Runden, Einlaufhinweise, Wettkampfzeit; `hello`- und `state`-Ereignisse |
| `sudo winlaufen-web --revoke <Kennung>` | Ziel nach 2 s wieder `AWAITING_APPROVAL` mit Hinweis auf die erneute Freigabe; der Stand des Servers bleibt lesbar |

**Grenzen:** Das Ziel wurde mit derselben Anfrage gespeichert, die Bridge
Control beim Speichern schickt (`POST /api/v1/config`, Felder wie aus der
Adresse abgeleitet), nicht per Klick im Browser. Keine Firewall aktiv,
kein Internet und kein NAT beim Anbieter.

---

## D — Windows Bridge only

```text
WinLaufen / Windows
       |
       v
Windows Bridge
       |
       v
Linux Presentation Node
```

1. Auf dem Windows-PC:
   `.\installer\windows\Install-WinLaufenWeb.ps1 -Profile BridgeOnly`.
2. Prüfen, dass nur die Aufgabe `WinLaufen Web Bridge` existiert und **keine**
   Aufgabe `WinLaufen Web Live Server`.
3. Auf dem Linux-Rechner: Presentation Node installieren (wie in C).
4. In Bridge Control auf dem Windows-PC das Linux-Ziel als Output Target
   eintragen.
5. Web View auf dem Linux-Rechner prüfen.
6. Windows-PC neu starten: die Bridge-Aufgabe muss ohne Anmeldung wieder
   laufen und das Target erneut verbinden.

---

## F — Windows Presentation Node

```text
Bridge (anderer Rechner)
       |
       v
Windows Presentation Node (nur Live Server)
```

1. `.\installer\windows\Install-WinLaufenWeb.ps1 -Profile PresentationNode`.
2. Prüfen, dass nur die Aufgabe `WinLaufen Web Live Server` existiert, nur
   TCP 44440 und 44441 lauschen und nur deren Firewallregeln bestehen.
3. Auf der Bridge das Ziel `ws://<Windows-Rechner>:44441/bridge/v1/channels/local`
   eintragen. Die Bridge wartet und nennt ihre Kennung.
4. Auf dem Windows-Rechner mit dem `java -jar … --approve <Kennung>`-Aufruf aus
   dem Abschlussbericht freigeben. Danach ist die Bridge verbunden, und die Web View
   zeigt ihre Daten.
5. Rollenwechsel zu All-in-One und zurück: Die nicht mehr passende Aufgabe und
   Firewallregel verschwinden, Konfiguration und Konten bleiben.

### Protokoll: Rollenwechsel und Freigabe, 29.11.2026

Windows 11 Pro x64, Paket aus `main` `9f8c577` mit dem Installer aus #83.

| Schritt | Ergebnis |
|---|---|
| All-in-One → Presentation Node | Exit 0. Aufgabe „WinLaufen Web Bridge“ und Regel für 44442 entfernt, nur 44440/44441 lauschen; Web View HTTP 200. Der Abschluss nennt Ziel-Adresse und Freigabeaufruf |
| Bridge mit Ziel auf diesen Live Server (auf demselben Rechner) | wartet mit Kennung; nach `--approve` verbunden; `--revoke` entzieht |
| Presentation Node → All-in-One | Exit 0. Bridge-Aufgabe und Regel neu, `bridge.properties` und Konten unverändert übernommen, lokale Bridge verbunden |
| Deinstallation mit `-Purge`, danach Neuinstallation als Presentation Node | Exit 0. Nur Aufgabe „WinLaufen Web Live Server“, Regeln für 44440/44441, nur `winlaufen-web-live-server.jar` unter `lib\`; keine `bridge.properties`, keine Konten; `live-server.properties` nur für SYSTEM und Administratoren; Web View HTTP 200; `--list`: keine Bridges |
| danach → All-in-One | Exit 0. Bridge neu eingerichtet, lokale Bridge selbst freigegeben und verbunden; Anmeldedaten einmal angezeigt |

**Grenzen:**
- Ungeprüft ist eine Bridge auf einem zweiten Rechner.
- Beim Wechsel zu Presentation Node bleibt das Bridge-Programm unter `lib\` liegen; es wird nicht gestartet.

---

## G — Windows Setup-EXE

1. Setup-EXE starten, UAC bestätigen, Rolle wählen. Bei vorhandener Installation
   zeigt die Rollenseite installierte und neue Version und wählt die bisherige
   Rolle vor.
2. Der Bericht am Ende entspricht dem des PowerShell-Installers, einschließlich
   der einmaligen Anmeldung an Bridge Control.
3. Unter „Apps“ steht „WinLaufen Web“ mit der Version.
4. Mit verbundener WinLaufen-Quelle erneut starten: Warnung vor dem Fortfahren,
   **Nein** bricht ohne Änderung ab.
5. Deinstallation über „Apps“, einmal ohne und einmal mit Entfernen der Daten.

Ohne Oberfläche: `/VERYSILENT /SUPPRESSMSGBOXES /PROFILE=<Rolle>`; Deinstallation
mit `unins000.exe /VERYSILENT /SUPPRESSMSGBOXES [/PURGE=yes]`.

### Protokoll: ohne Oberfläche, 29.11.2026

Windows 11 Pro x64, Setup-EXE aus `main` `9e620d7` mit dem Skript aus #13, Inno Setup 6.7.3.

| Schritt | Ergebnis |
|---|---|
| Upgrade einer Installation aus dem ZIP-Paket, ohne `/PROFILE` | Exit 0. Rolle All-in-One übernommen, Eintrag unter „Apps“ mit Version, lokale Bridge verbunden |
| Deinstallation ohne Daten | Aufgaben, Programmordner, Setup-Ordner und Eintrag entfernt; Datenordner bleibt |
| Port 44441 belegt, Setup mit `/PROFILE=AllInOne` | Exit 7: PowerShell-Installer scheitert am Port-Preflight; kein Eintrag unter „Apps“, keine Aufgaben |
| Neuinstallation ohne `/PROFILE` bei erhaltener Konfiguration | Exit 0, All-in-One, Konfiguration übernommen |
| `/PROFILE=PresentationNode`, danach Update ohne `/PROFILE` | Exit 0; die Rolle Presentation Node bleibt beim Update erhalten |
| `/PROFILE=BridgeOnly` | Exit 0; nur die Bridge-Aufgabe |
| Deinstallation mit `/PURGE=yes` | zusätzlich Datenordner entfernt |
| Erstinstallation ohne `/PROFILE` | Exit 0, All-in-One, lokale Bridge selbst freigegeben und verbunden, Web View HTTP 200 |

### Protokoll: mit Oberfläche und verbundenem WinLaufen, 29.11.2026

Dieselbe Setup-EXE. WinLaufen 18 auf demselben Rechner, Sprecher-PC verbunden mit
einer Kopie einer Wettkampfdatei mit fiktiven Namen; nur Uhrtelegramme.

| Schritt | Ergebnis |
|---|---|
| Quelle verbunden, Setup ohne Oberfläche | Exit 7, „Abgebrochen, weil WinLaufen gerade Daten liefert“; keine Änderung, Quelle liefert weiter |
| Quelle verbunden, Setup mit Oberfläche | Warnung mit vollständigem Text; nach **Ja** Upgrade in 17 s, danach Quelle wieder `CONNECTED` |
| Deinstallation mit Oberfläche, Rückfrage zu den Daten mit **Nein** | Eintrag unter „Apps“, Programm- und Setup-Ordner entfernt, Datenordner erhalten |
| Neuinstallation mit Oberfläche | Ergebnisseite mit dem vollständigen Bericht des PowerShell-Installers, Umlaute korrekt; Konten erhalten, deshalb keine neue Anmeldung; lokale Bridge verbunden |

| Neuinstallation ohne Daten, mit Oberfläche | Eigene Seite „Anmeldung an Bridge Control“ mit Benutzer und Passwort; **Weiter** erst nach dem Häkchen „notiert“; danach Ergebnisseite |

Die eigene Seite für das Konto entstand aus diesem Lauf: Im Bericht allein
würde das Passwort beim Durchklicken leicht übersehen.

### Protokoll: Kommando `winlaufen-web` und Startmenü, 29.11.2026

Setup-EXE aus dem Branch zu #13 (Kommando und Startmenü), als Version 0.4.9 gebaut.

| Schritt | Ergebnis |
|---|---|
| PowerShell-Installer direkt, Erstinstallation | Das neue Konto steht als eingerahmter letzter Block „BITTE NOTIEREN“ |
| Setup-EXE über die ZIP-Installation | Kommando im PATH (einmal), Startmenü-Einträge angelegt |
| `winlaufen-web --version` | `WinLaufen Web 0.4.9`, Exit 0 |
| `winlaufen-web --upgrade <Setup-EXE> --yes` | Setup ohne Oberfläche, Bericht im Terminal, keine Berichtsdatei übrig, Exit 0 |
| `winlaufen-web --upgrade` ohne Paket | „Das Release 0.4.5 enthält keine Setup-Datei“, Exit 1 |
| `winlaufen-web --reset-admin-password` ohne Administratorrechte bzw. ohne Terminal | Hinweis, Exit 1, nichts geändert |
| Startmenü „Passwort ändern“ | UAC, verdeckte Eingabe; zwei unterschiedliche Eingaben brechen ab, gleiche setzen das Passwort |
| Deinstallation | PATH-Eintrag und Startmenü-Ordner entfernt |
| Update mit Oberfläche | Häkchen „Bridge Control im Browser öffnen“ öffnet den Browser; Startmenü mit vier Einträgen „WinLaufen Web – …“ |

Aus diesem Lauf stammen die Hinweise auf „Verbinden“ im Abschlussbericht und auf
der letzten Seite sowie der neue Versuch nach einem Tippfehler.

### Protokoll: Windows-Lauf vor 0.5.1, 30.11.2026

Windows 11 Pro x64. Setup-EXE aus `main` `cca9064` mit #101, gebaut als 0.5.0.1;
Release-Assets von v0.5.0 aus GitHub.

| Schritt | Ergebnis |
|---|---|
| `winlaufen-web --upgrade --yes`, installierte Version als 0.4.9 ausgegeben | lädt `winlaufen-web-0.5.0-windows-x64-setup.exe` und `SHA256SUMS` aus dem Release, „Prüfsumme in Ordnung“, installiert ohne Oberfläche; Bericht im Terminal, keine Berichtsdatei übrig; danach Version 0.5.0 · Build `2523b14` |
| Rechte vorher (0.5.0) | Ordner erbt von `ProgramData`: Benutzer lesen und schreiben; `bridge.properties` und `live-server-bridges` für Benutzer lesbar |
| Setup-EXE von `main` + #101 | Exit 0. Ordner geschützt, nur SYSTEM und Administratoren; alle Dateien erben das; ohne Administratorrechte `bridge.properties` nicht lesbar (Zugriff verweigert); Bridge und Web View laufen |
| Bridge Control im Browser (Edge ohne Fenster, Bildschirmfoto) | bei „Keine Verbindung“ die Schritte „So verbinden Sie WinLaufen“; Abschnitt „Passwort ändern“; unter der Version „Aktualisieren“ und „Passwort vergessen?“ mit den Windows-Wegen |
| Schreiben ohne Anmeldung oder mit falschem Passwort | `401` mit `WWW-Authenticate: Basic realm="Bridge Control"` |
| Passwort ändern mit einem Testkonto | bisheriges falsch `403`; Wiederholung abweichend `400`; zu kurz `400`; richtig `200`; danach altes Passwort `401`, neues angenommen; 8 Zeichen mit Hinweis auf kurze Passwörter. Die Kontendatei des Betreibers war gesichert und ist unverändert zurückgespielt |
| `--reset-admin-password` unter Windows | über das Startmenü (Protokoll oben) |
| Anmeldedialog in Edge (Desktop, per Maus und Tastatur bedient) | Klick auf „Speichern“ öffnet „Melden Sie sich an, um auf diese Website zuzugreifen“ mit Benutzername und Kennwort; nach „Abbrechen“ meldet Bridge Control „Speichern fehlgeschlagen: Anmeldung erforderlich“, nichts gespeichert |

**Grenzen:** Den Text der Meldungen bei `400` und `403` hat dieser Lauf nicht erfasst.

### Protokoll: Abnahme 0.5.1 mit WinLaufen 21.0, 02.12.2026

Windows 11 Pro x64. Setup-EXE aus `main` `bbf3d1e`, gebaut als 0.5.0.3 (Upgrade)
und als 0.5.1 (Neuinstallation); WinLaufen 21.0 mit einer Testdatei mit
erfundenen Namen. Den Setup-Assistenten hat ein Skript durchgeklickt; WinLaufen
hat ein zweiter Bediener bedient; Sprecher-Web wurde nur über Status-API und
Read API gelesen. Zeiten in UTC.

| Schritt | Ergebnis |
|---|---|
| Upgrade 0.5.0.1 → 0.5.0.3 im Assistenten | Titel „Setup – Sprecher-Web“; Rollenseite nennt vorhandene und neue Version; Exit 0 |
| Deinstallation `unins000.exe /VERYSILENT /PURGE=yes` | Apps-Eintrag und `C:\ProgramData\WinLaufen Web` entfernt |
| Neuinstallation 0.5.1 im Assistenten, Ablauf der Kurzanleitung | „Erstinstallation, Version 0.5.1“; Seite „Anmeldung an Bridge Control“: **Weiter** gesperrt bis zum Häkchen; danach Seite „Ergebnis“ mit dem Bericht, dann letzte Seite ohne Überlappung; Exit 0. Startmenü „Sprecher-Web – aktualisieren / Bridge Control öffnen / Ergebnisanzeige öffnen / Passwort ändern“; beide geplanten Aufgaben laufen; Quelle 127.0.0.1 voreingestellt |
| Download der Setup-EXE von v0.5.0 in Edge | Dateiwarnung „… wird häufig nicht heruntergeladen. Stellen Sie sicher, dass Sie … vertrauen, bevor Sie sie öffnen.“; im Download-Fenster **Downloads**, auf der Downloadseite beim Eintrag **Beibehalten** (neben „Löschen“): speichert ohne Rückfrage, Datei nicht signiert. Start der Datei: keine SmartScreen-Meldung, direkt die Benutzerkontensteuerung |
| A: Uhrquelle Zeitmessgerät ohne Gerät, Verbinden 15:52:30 | sofort `CONNECTED`, Wettkampfzeit leer; kein Neuaufbau in 60 s vor dem ersten Ergebnis, bei drei Zeiten und in 90 s Pause; jede Zeit ein Block |
| B: Umschalten auf PC-Zeit in der Verbindung, 15:55:34 | Wettkampfzeit läuft ab 15:55:35 in derselben Verbindung; zwei Zeiten angekommen |
| C: zurück auf Zeitmessgerät, 15:56:08 | etwa 3 s später Wettkampfzeit leer, weiter `CONNECTED`, kein Neuaufbau; Zeit angekommen |
| D: Trennen 15:56:47 und Verbinden 15:56:59 in WinLaufen | sofort `DISCONNECTED` („Verbindung abgelehnt …“), 2,5 s nach dem Verbinden wieder `CONNECTED`; Zeit angekommen |
| E: WinLaufen beendet 15:57:23, neu gestartet und verbunden 16:04:07 | `DISCONNECTED`, 4 s nach dem Verbinden `CONNECTED`; Zeit angekommen |
| Über alle Fälle | `rejectedLastMinute` 0; alle Zeiten als Einlauf in der Read API; Read API `connection.status` folgt dem Zustand |
| Kurzanleitung Abschnitte 4 und 5 nach dem Text | Bridge Control öffnet im Standardbrowser; nach der Erstinstallation ist „Auf diesem Computer“ gewählt. „Speichern“ öffnet den Anmeldedialog mit „Benutzername“, „Kennwort“ und „Anmelden“; das Anmelden per Klick ist an diesem Tag nicht abgeschlossen (am 30.11. gesehen), Speichern mit `admin` über HTTP: `200`. 5.1 und 5.2 stimmen. 5.3: Über das Startmenü zeigt Bridge Control nur `http://localhost:44440/`; die Adresse für andere Geräte ist die IPv4-Adresse des Rechners (Text angepasst) |
| Entferntes Ziel (Live Server im lokalen Netz, Rolle Presentation Node) über `POST /api/v1/config` mit Anmeldung | gespeichert, Kennung angezeigt, Hinweis auf unverschlüsseltes `ws://`. Nach `--approve` am Live Server in 11 s verbunden; dort `CONNECTED`, Wettkampfzeit und `sourceRevision` wie am lokalen Live Server; eine neu eingegebene Zeit kam am entfernten Live Server an. Nach `--revoke` in 4 s getrennt, danach wieder „wartet“ |

**Grenzen:** Eine echte Netzunterbrechung zwischen Bridge und WinLaufen ist auf
einem Rechner nicht prüfbar. Nach dem Neustart in E fehlte in WinLaufen selbst
eine Zeit, die unmittelbar vor dem Beenden eingegeben war; Sprecher-Web zeigte
WinLaufens Stand. Die Ursache ist offen; in der Referenzumgebung zeigte WinLaufen 21.0 nach Beenden und Neustart die zuletzt eingegebenen Zeiten dreimal nicht mehr, auch nach Speichern.
Bridge Control ohne Uhr („Verbunden“) ist nicht fotografiert.

### Protokoll: Abnahme 0.5.2 mit WinLaufen 21.0, 03.12.2026

Windows 11 Pro x64, `release/0.5.2` `d6ff279`, Setup-EXE gebaut als 0.5.2. Für
den Klickweg der Aktualisierung zusätzlich eine Testfassung desselben Stands, die
sich als 0.5.0 ausgibt (Setup-Version 0.5.0, `bridge-version.properties` auf
0.5.0 gesetzt). So bietet Bridge Control das Release 0.5.1 als neue Version an.
WinLaufen 21.0 mit einer Testdatei mit erfundenen Namen und der Uhrquelle
„PC-Zeit einblenden“ hat ein zweiter Bediener bedient. Netz: Router mit WLAN, der
PC per Kabel, ein Smartphone und ein zweiter PC im WLAN. Zeiten in UTC.

| Schritt | Ergebnis |
|---|---|
| Deinstallation eines Stands mit allen fünf Firewallregeln und der Adresse `winlaufen-web-upgrade:`, `/PURGE=yes` | nach 7 s keine Regel der Gruppe „WinLaufen Web“, Adresse, Programm- und Konfigurationsordner entfernt |
| Link `winlaufen-web-upgrade:` in Edge ohne registrierte Adresse (wie nach einer ZIP-Installation) | keine Rückfrage, keine Meldung, nichts geschieht |
| Fall „Schnittstelle schon verbunden“: Neuinstallation im Assistenten, Rolle All-in-One unverändert, WinLaufen verbunden | Exit 0. Ohne jede Einstellung sofort `CONNECTED`. Firewall: drei Regeln Privat/Domäne (Gegenstelle alle), 44440 und 44441 zusätzlich Öffentlich mit `LocalSubnet`. Adresse registriert mit festem Befehl `… --upgrade --from-browser`. Oben in Bridge Control die Adresse für andere Geräte und `localhost` |
| Zwei Zeitnahmen, Enter 00:18:59,5 und 00:20:18,6 | beide als Einlauf in der Read API, 00:19:00 und 00:20:19 |
| Netzwerkprofil auf „Öffentlich“, 00:20:37 bis 00:24:11 | Smartphone und zweiter PC laden die Ergebnisanzeige, Live-Verbindung auf 44441 steht. Bridge Control (44442) ist von beiden nicht erreichbar. Zeitnahme Enter 00:22:34,8: um 00:22:35 im Live Server und auf dem Smartphone |
| Fall „Schnittstelle noch nicht aktiviert“: Neuinstallation (`/SILENT`), WinLaufen läuft, Sprecher-PC nicht verbunden | Exit 0; `DISCONNECTED` mit „Verbindung abgelehnt – ist in WinLaufen die Sprecher-PC-Verbindung aktiviert?“. Verbinden in WinLaufen 00:34:56: 00:34:59 `CONNECTED` ohne Eingriff in Sprecher-Web, Wettkampfzeit läuft |
| Zwei Zeitnahmen danach, Enter 00:35:11,6 und 00:35:44,1 | kein Ergebnisblock. WinLaufen zeigte nach seinem Neustart vor diesem Fall einen leeren Zwischenstand; auch der Original-Sprecher-PC bekam nichts. Sprecher-Web zeigte WinLaufens Stand |
| Testfassung 0.5.0 über 0.5.2 (`/SILENT`), WinLaufen verbunden | Rückfrage des Setups mit dem neuen Text, „Ja“, Exit 0; Statusleiste „Neue Version verfügbar: 0.5.1“ |
| Klickweg in Edge (InPrivate), ab 00:43 | „Nation anzeigen“ umgestellt und gespeichert, mit Anmeldedialog. **Jetzt aktualisieren**: Dialog „Installiert: 0.5.0 · Neu: 0.5.1“ mit Warnung „WinLaufen liefert gerade Daten …“. **Aktualisierung starten**: Edge fragt „Diese Website versucht, Sprecher-Web zu öffnen.“; **Öffnen** startet das Kommando im Konto des Benutzers ohne eigene Rückfrage (Auftrag erkannt), dann Benutzerkontensteuerung und die Rückfrage des Setups von 0.5.1, beantwortet mit „Ja“. Um 00:46 ist 0.5.1 installiert, die Bridge `CONNECTED` |
| Nach der Aktualisierung | „Nation anzeigen“ weiter eingeschaltet; das Passwort aus der Installation gilt (`401` mit falschem, `400` mit richtigem Passwort bei absichtlich ungültiger Anfrage). Die Seite blieb beim Hinweis „Folgen Sie jetzt den Fragen am Rechner“: 0.5.1 meldet im Status noch kein `update`, daran erkennt die Seite das Ergebnis |
| Aktualisierung 0.5.1 → 0.5.2 (`/SILENT`), WinLaufen verbunden, ab 01:05 | Exit 0, `CONNECTED`; fünf Firewallregeln wie oben, Adresse registriert, „Nation anzeigen“ weiter eingeschaltet. Die beiden Regeln für „Öffentlich“ standen schon vorher: Das Setup von 0.5.1 entfernt nur seine eigenen drei Regeln |
| `POST /api/v1/update/request` mit richtigem Passwort | über die Netzwerkadresse des Rechners (keine Loopback-Verbindung) `403`; über `127.0.0.1` `200` mit `requestPending: true` |
| Bildschirmfotos | `docs/images/bridge-control-ergebnisadressen.png` und `bridge-control-qr-code.png`; Netzwerkadresse und QR-Code unkenntlich gemacht |
| Nachtrag nach dem Lauf, mit 0.5.2: QR-Code | mit einem Gerät gescannt: funktioniert. Im QR-Dialog funktionieren „Als Bild speichern“, „Drucken“ und „Adresse kopieren“; der QR-Code ließ sich auch kopieren. Der Quelltext von Bridge Control ist seit `d6ff279` unverändert |

**Grenzen:**
- Ganz durchlaufen kann der Klickweg erst mit dem nächsten Release, denn erst dann meldet auch das Ziel `update`. Bis dahin sieht man das Ergebnis im Fenster am Rechner und in Bridge Control nach dem Neuladen.
- Nicht geprüft:
  - der Abbruch durch „Nein“ im Klickweg (Code 7 und „Abgebrochen, weil WinLaufen gerade Daten liefert“ am 02.12. direkt mit dem Setup gesehen);
  - die Anfrage von einem anderen Gerät; geprüft ist sie vom selben Rechner über seine Netzwerkadresse;
  - der Betrieb ohne Internet und ohne Netzwerkverbindung;
  - eine `https://`-Adresse eines Live Servers im Internet;
  - die Startliste, denn es war keine importiert.
- Der Adaptername neben der Netzwerkadresse ist der Treibername („Intel(R) Ethernet Connection …“), nicht „Ethernet“.

### Protokoll: Abnahme 0.5.3 mit WinLaufen 21.0, 05.12.2026

Windows 11 Pro x64. Ausgangsstand ist die veröffentlichte Setup-EXE `v0.5.2`; die
Prüfsumme stimmt mit `SHA256SUMS` überein. Aktualisiert wurde auf das
veröffentlichte Release `v0.5.3` (`2deb681`), über den Klickweg aus Bridge
Control. WinLaufen 21.0 lief mit Testdateien mit erfundenen Namen, Uhrquelle
„PC-Zeit einblenden“, Biathlon-Einzelstart; ein zweiter Bediener hat es bedient.
Startlisten aus den fiktiven Testdateien `J0b.csv` und `J0b.wtk`. Zeiten in
MEZ.

| Schritt | Ergebnis |
|---|---|
| Ausgangsstand: „Neuer Wettkampf“ mit der Export-Startliste (14 Einträge), dann Setup `v0.5.2` (`/SILENT`) über die vorhandene Installation, WinLaufen verbunden | Rückfrage des Setups „WinLaufen liefert gerade Daten …“, „Ja“, Erfolg. `CONNECTED`, Startliste gen 1 mit 14 Einträgen erhalten. Die Read API liefert wie bei 0.5.2 noch kein `sources` |
| Statusleiste nach einem Neustart der Bridge (die Versionsprüfung lief zuvor vor der Veröffentlichung, sie wiederholt sich nach 6 Stunden) | „Sprecher-Web · Version 0.5.2 · Neue Version verfügbar: 0.5.3 · **Jetzt aktualisieren**“, Status `AVAILABLE` |
| Klickweg in Edge (InPrivate), ab 22:21 | Dialog „Installiert: 0.5.2 · Neu: 0.5.3“ mit der Warnung „WinLaufen liefert gerade Daten …“. **Aktualisierung starten**: Anmeldedialog von Edge, danach „Diese Website versucht, Sprecher-Web zu öffnen.“ **Öffnen** (22:22:48): Das Kommando meldet „Aktualisierung in Bridge Control bestätigt“, lädt `winlaufen-web-0.5.3-windows-x64-setup.exe`, „Prüfsumme in Ordnung“. Dann Benutzerkontensteuerung und Rückfrage des Setups, beide bestätigt. Um 22:25 „Aktualisierung abgeschlossen: Sprecher-Web 0.5.3“ |
| Ergebnis auf der Seite | Die Seite erkennt die neue Version, lädt neu und zeigt „Sprecher-Web · Version 0.5.3 · aktuell“; Status `CURRENT` |
| Nach der Aktualisierung | Konfiguration unverändert (vorher und nachher verglichen); das Passwort gilt (`401` mit falschem); Startliste gen 1 mit 14 Einträgen erhalten, die Read API nennt jetzt `sources`; fünf Firewallregeln unverändert; `CONNECTED` |
| Wettkampf A, Klassen [Männer, Frauen], drei Zeitnahmen ab 22:30:09 | Einlaufhinweise 1–3 |
| Wechsel zu B, Klassen [Junioren, Männer], geöffnet 22:31:06, drei Zeitnahmen ab 22:31:13 (#160) | Mit dem ersten Block aus B beginnt der Verlauf leer: nur Hinweis 4, danach 5 und 6. `lastSequence` zählt weiter, `streamId` bleibt. Bis zur ersten Zeitnahme bleibt der Stand von A sichtbar |
| Wechsel zu C mit derselben Klassenliste wie B, drei Zeitnahmen ab 22:32:17 | Verlauf bleibt, Hinweise 4–9: WinLaufen sendet für diesen Wechsel kein Signal (bekannte Grenze) |
| „Neuer Wettkampf“ ohne Startliste, 22:34 (#166) | neuer `streamId`, kein Wettkampf, Verlauf leer (`lastSequence` 0), keine Startliste |
| „Neuer Wettkampf“ mit der Export-Startliste | neuer `streamId`, Startliste gen 1 mit 14 Einträgen, `sources` nur der Export |
| Import der Wettkampfdatei `J0b.wtk` (#158) | gen 2, 14 Einträge. Für die Jagdstart-Startzeiten ist `computed` gesetzt (StNr 2: `11:00:13`, `className`, `startTime`, `course`). Ausschreibungsdaten mit 7 Listenköpfen |
| Danach ein Export, in dem StNr 3 fehlt und StNr 2 keine Startzeit hat | gen 3, 13 Einträge. Prüfhilfe: 2 Änderungen, 1 leer gewordene Startzeit („StNr 2 startTime 11:00:13 → leer“, „StNr 3 entfallen“). Die Ausschreibungsdaten der Wettkampfdatei bleiben; `sources` nennt Export und Wettkampfdatei |
| Eine Datei ohne GZIP als `.wtk` | `400` „Keine WinLaufen-Wettkampfdatei (.wtk)“ |

**Grenzen:**
- Nicht geprüft:
  - der Abbruch durch „Nein“ im Klickweg (am 02.12.2026 direkt mit dem Setup gesehen);
  - Bridge und Live Server auf getrennten Rechnern;
  - Linux.
- Die Startlisten kamen über die Schnittstelle von Bridge Control (`POST`, angemeldet), nicht über die Dateiauswahl im Browser.
- Die Statusleiste zeigt eine neue Version spätestens 6 Stunden nach der Veröffentlichung, nach einem Neustart der Bridge sofort.

### Protokoll: Abnahme 0.5.4 mit WinLaufen 21.0, 06.12.2026

Windows 11 Pro x64. Ausgangsstand ist die installierte Version `0.5.3`. Die
Setup-EXE `winlaufen-web-0.5.4-windows-x64-setup.exe` wurde lokal aus dem
Release-Branch `release/0.5.4` (`6df1dde`) gebaut, mit denselben Schritten wie im
Job `windows-package` (SHA-256 `2FD4D7FE215EC0C063091D9205219B9BD691600F33C9F2A468107662E028A2A4`).
Der Release-Workflow läuft erst beim Tag. WinLaufen 21.0 lief mit Testdateien mit
erfundenen Namen, Biathlon-Verfolgung; ein zweiter Bediener hat es bedient.
Startlisten aus den fiktiven Testdateien unter `bridge/src/test/resources/`.
Zeiten in MEZ.

| Schritt | Ergebnis |
|---|---|
| Ausgangsstand: Wettkampfdatei als Startliste (gen 4, 20 Einträge), WinLaufen verbunden | Statusleiste „Version 0.5.3 · aktuell“ |
| `winlaufen-web --upgrade <Setup-EXE> --yes`, WinLaufen verbunden | Benutzerkontensteuerung bestätigt. Das Setup bricht ab: „Abgebrochen, weil WinLaufen gerade Daten liefert. Bitte nach dem Wettkampf erneut starten.“ Installiert bleibt `0.5.3` |
| Dasselbe nach „Sprecher-PC → Trennen“ in WinLaufen, ab etwa 12:14 | Erfolg. Die Bridge meldet `installed` `0.5.4`, Status `CURRENT`. Startliste gen 4 mit denselben 20 Einträgen, `sources` unverändert. Danach WinLaufen wieder verbunden |
| Serie, beim Speichern Wettkampf 2 von 3 offen: `S3w2.wtk`, danach der Export `S3w2.csv` (#173) | je 27 Einträge, Startnummer, Klasse, Name und Startzeit gleich |
| Erfasste Startzeiten (Wellenstart, Gundersen): `G1zeit`, `G1status`, `G1doppelt`, `G1hundertstel`, je `.wtk` und `.csv` (#175) | je 18 Einträge, gleich. Eine erfasste Startzeit steht nicht in `computed`. Bei nur einem Status bleibt die Startzeit leer (`G1status`: 3 Startzeiten leer). Hundertstel bleiben (`12:00:25.37`) |
| XLSX-Export `winlaufen21-einzelstart.xlsx`, danach derselbe Export als CSV (#172) | je 168 Einträge in 36 Klassen, gleich; Startnummer und Jahrgang ohne `.0` |
| Export nach Mitternacht mit verkürzten Startzeiten (`1:00`) (#174) | `400` „Zeile 2: Startzeit ohne Stunden oder Sekunden: 1:00. Erwartet wird HH:MM:SS. Nach Mitternacht kürzt WinLaufen die Startzeiten im Export; importieren Sie dann die Wettkampfdatei (.wtk)“. Die Startliste bleibt unverändert. Mit `00:01:00` importiert |
| Export „aus Startliste für Livetiming“ mit der Spalte `Kategorie` (#176) | `400` „Unbekannte Spalte: Kategorie. Exportieren Sie die Startliste in WinLaufen mit „aus Startliste/Startboxenliste“ oder importieren Sie die Wettkampfdatei (.wtk)“ |
| Live-Block (#177): Wettkampfdatei einer Biathlon-Verfolgung, deren Klasse „Jugend II weiblich – AK 18/19 “ in WinLaufen mit einem Leerzeichen endet, als Startliste importiert. Ab 12:18 drei Schießergebnisse, dann vier Einläufe dieser Klasse und zwei aus „Männer“ | Alle sechs Einläufe und die Schießergebnisse 1, 0, 2 kommen an. `state.competition.classes[].name`, `state.finishHistory.hints[].className` und `startlist.entries[].className` lauten gleich „Jugend II weiblich – AK 18/19“, ohne Leerzeichen; jeder Klassenname der Einlaufhinweise steht so auch in der Startliste. Im Ereignisstrom (99 Ereignisse) kein Klassenname mit Leerzeichen am Ende |

**Grenzen:**
- Den Klickweg aus Bridge Control gibt es erst nach der Veröffentlichung, denn er lädt das Setup aus dem neuesten GitHub Release. Aktualisiert wurde deshalb mit dem Verwaltungskommando und der lokal gebauten Setup-EXE. Die Datei `VERSION` im Paket zeigt ohne Tag `v0.5.3-8-g6df1dde`; der Windows-Installer wertet sie nicht aus.
- Die Tests wurden für dieses Paket unter Windows nicht ausgeführt (`-DskipTests`), weil ein Test TCP 4444 belegt und WinLaufen verbunden war. Auf demselben Stand liefen sie unter Linux.
- Die Startlisten kamen über die Schnittstelle von Bridge Control (`POST`, angemeldet), nicht über die Dateiauswahl im Browser.
- Nicht geprüft: Bridge und Live Server auf getrennten Rechnern; Linux.

### Protokoll: Abnahme 0.5.5 mit WinLaufen 21.0, 07.12.2026

Windows 11 Pro x64. Ausgangsstand ist die installierte Version `0.5.4`. Die
Setup-EXE `winlaufen-web-0.5.5-windows-x64-setup.exe` wurde lokal aus dem
Release-Branch `release/0.5.5` (`523bc92`) gebaut, mit denselben Schritten wie im
Job `windows-package` (SHA-256 `A901A74F50C146F3CB640E63ADD3DA9F33CDBD25056D320BB1BC3DD437A882EE`).
WinLaufen 21.0 lief mit Testdateien mit erfundenen Namen; ein zweiter Bediener
hat es bedient. Zeiten in MEZ.

| Schritt | Ergebnis |
|---|---|
| `winlaufen-web --upgrade <Setup-EXE> --yes`, WinLaufen getrennt | Benutzerkontensteuerung bestätigt, 21:03:06–21:03:34. `--version` meldet `0.5.5`, Bridge und Live Server laufen. Startliste (gen 41, 16 Einträge) und Darstellung unverändert |
| Techniksprint `TS1.wtk`: Heat 1 mit erfassten Startzeiten und zwei Zielzeiten, ein Einlauf in Heat 2 | LIVE zeigt Heat 1, dann Heat 2. Je Einlauf ein Hinweis |
| Korrektur in Heat 1 (StNr 2, 13:01:42.0 → 13:01:40.0), während Heat 2 läuft (#206) | Die Tabelle von Heat 1 hat die neue Rangfolge (StNr 2 0:01:09.8, StNr 1 0:01:10.0). LIVE bleibt bei Heat 2, `currentFinish` unverändert, kein neuer Einlaufhinweis |
| `TS1.wtk` gespeichert und importiert (#189, #199) | Freigabe `results` [Heat 1, 2], `recorded` [Heat 1]. Veröffentlicht: Heat 1 mit erfassten Startzeiten (`13:00:00.4`), Heat 2 geplant (`14:00:00`), Heat 3 und 4 leer |
| WinLaufen wechselt auf den Standardwettkampf `STD1.wtk`, drei Zielzeiten | LIVE „Herren 31 · Runde 1“ (#207), drei Einlaufhinweise. Die Freigabe der Techniksprint-Startliste bleibt unverändert, solange sie nicht ersetzt ist |
| `STD1.wtk` importiert | 16 Einträge ohne Heats, Freigabe entfällt. Bridge Control zeigt keinen Schritt „Heats freigeben“; die Schritte rücken auf |
| Speichern je Abschnitt (#133): nur Darstellung mit geänderter Nation, dazu ein fremdes Feld `sourceHost` | Nur die Darstellung ändert sich; Quelle und Ziele bleiben. Danach zurückgesetzt |

**Grenzen:**
- Zwei Aufrufe vor dem erfolgreichen endeten nach etwa zwei Minuten mit Code 2, weil die Benutzerkontensteuerung nicht bestätigt wurde. Installiert blieb `0.5.4`.
- WinLaufen war um 21:03:04 beendet, vor dem Start des Setups. Das Setup beendet nur eigene Prozesse aus `C:\Program Files\WinLaufen Web` und läuft mit `CloseApplications=no`.
- Den Klickweg aus Bridge Control gibt es erst nach der Veröffentlichung. Aktualisiert wurde mit dem Verwaltungskommando.
- Die Startlisten und das Speichern je Abschnitt liefen über die Schnittstelle von Bridge Control (`POST`, angemeldet), nicht über den Browser. Die Seiten selbst sind ohne Browserfenster aufgenommen.
- Nicht geprüft: getrennte Rechner; Linux.

### Protokoll: Abnahme 0.5.6, 09.12.2026

Windows 11 Pro x64. Ausgangsstand ist die installierte Version `0.5.5`. Die
Setup-EXE `winlaufen-web-0.5.6-windows-x64-setup.exe` wurde lokal aus dem
Release-Branch `release/0.5.6` (`deb8790`) gebaut, mit denselben Schritten wie im
Job `windows-package`, vorher `mvnw clean package` mit Tests grün (SHA-256
`9BF27116135FE028100B6C3972EA1712EC488CED64485BD1682F1AA6CE160B06`). Quelle war die
WinSpringen-Demo mit erfundenen Springern; ein zweiter Bediener hat sie bedient.
Zeiten in MEZ.

| Schritt | Ergebnis |
|---|---|
| Mit 0.5.5 die fiktive Datei `A_Einzelstart.wtk` importiert (#219) | Nation zeigt den FIS-Code (`9900102`, `9900103`, …), wie gemeldet |
| `winlaufen-web --upgrade <Setup-EXE> --yes` | Benutzerkontensteuerung bestätigt, 14:01:10–14:01:40. `--version` meldet `0.5.6`, Bridge und Live Server laufen |
| Startliste nach dem Update, ohne neuen Import | Nation zeigt weiter den FIS-Code, wie im Versionshinweis beschrieben |
| `A_Einzelstart.wtk` neu importiert | Nation `IRL`, `NOR`, `AUT`, `GER`; Verband, Verein und Jahrgang unverändert richtig |
| WinSpringen, Probedurchgang mit zwei Sprüngen (#232) | Zwei Pakete Runde 0, Zeiger `-1`, ohne Zeilen: beide übernommen (Revision 3 und 4), Tabelle ohne Zeilen, kein Einlaufhinweis, `currentFinish` leer, keine Ablehnung (`rejectedLastMinute` 0) |
| Danach 1. Durchgang mit zwei Sprüngen | LIVE „Schüler S15 m“ mit beiden Springern, je Sprung ein Einlaufhinweis |
| Ergebnisanzeige in Edge (headless) mit 1366, 820 und 390 px Breite (#133) | Startliste so breit wie ihr Inhalt, ohne waagerechtes Scrollen. Suchfeld bei vier Klassen sichtbar; „grün“ findet zwei Treffer über Klassen hinweg, „7“ einen. LIVE ohne waagerechtes Scrollen |

**Grenzen:**
- Der erste Aufruf endete nach etwa zwei Minuten mit Code 2, weil die Benutzerkontensteuerung nicht bestätigt wurde. Installiert blieb `0.5.5`.
- Der Fuß der lokal gebauten Ergebnisanzeige nennt `Build a677583` statt `deb8790`, weil das Paket in einem zusätzlichen Git-Worktree gebaut wurde. Version und Inhalt sind die des Release-Branches. Der Release-Job baut aus einem normalen Checkout.
- Den Klickweg „Aktualisieren“ aus Bridge Control gibt es erst nach der Veröffentlichung. Aktualisiert wurde mit dem Verwaltungskommando.
- Die Startliste kam über die Schnittstelle von Bridge Control (`POST`, angemeldet). Die Seiten sind ohne sichtbares Browserfenster aufgenommen.
- Nicht geprüft: WinLaufen im DSV-Sprint nach „n“, das zweite Quellbeispiel für #232. Ebenfalls nicht geprüft: getrennte Rechner und Linux.

### Protokoll: Abnahme 0.5.7, 10.12.2026

Windows 11 Pro x64. Ausgangsstand ist die installierte Version `0.5.6`. Die
Setup-EXE `winlaufen-web-0.5.7-windows-x64-setup.exe` wurde lokal aus dem
Release-Branch `release/0.5.7` (`c092540`) gebaut, mit denselben Schritten wie im
Job `windows-package`, vorher `mvnw package` mit Tests grün: 780 Tests, 0 Fehler
(SHA-256 `11B15C24CEE8C69EEE8409A9122E994106A08E0242A68D2F222E42C271AD509A`).
Quelle war das originale WinLaufen im DSV-Sprint mit FF, mit erfundenen
Teilnehmern; ein zweiter Bediener hat es bedient. Der Original-Sprecher-PC war zum
Vergleich gleichzeitig verbunden. Klassen: Herren 21 (StNr 1–2), Damen 21 (3–4),
Herren 31 (5–10), Damen 31 (11–16). Zeiten in MEZ, Paketeingang.

| Schritt | Ergebnis |
|---|---|
| `winlaufen-web --upgrade <Setup-EXE> --yes` | Benutzerkontensteuerung bestätigt, Rückgabecode 0. Bridge Control meldet `installed` `0.5.7`. Startliste mit 16 Einträgen in vier Klassen erhalten |
| Prolog in allen vier Klassen, acht Pakete, 01:08:04–01:08:37 | alle übernommen, je Paket ein Einlaufhinweis |
| „n“ für StNr 2 in Herren 21 nach Einträgen in Damen 31, 01:08:52: Paket Herren 21 mit den Zeilen 12, 13, 11 von Damen 31 | verworfen, Warnung „Ergebnistabelle verworfen: Klasse 0 (Herren 21) … (#222)“. Herren 21 bleibt bei StNr 1, kein Einlaufhinweis, LIVE bleibt bei Damen 31. Der Original-Sprecher-PC zeigt die Zeilen von Damen 31 unter Herren 21 |
| Ziel StNr 7 in Herren 31, 01:09:00 | übernommen, Herren 31 mit 7, 5, 6, Einlaufhinweis StNr 7 |
| „d“ für StNr 6 in Herren 31 direkt danach, 01:09:07: Paket Herren 31 mit 7, 5, 6 | übernommen, wie erwartet nicht verworfen |
| Korrektur StNr 5 in Herren 31, 01:09:18 | übernommen, Herren 31 mit 7, 5 |
| „d“ für StNr 12 in Damen 31, 01:09:26: Paket Damen 31 mit den Zeilen 7, 5 von Herren 31 | verworfen, Warnung „… Klasse 3 (Damen 31) … (#222)“. Damen 31 bleibt bei 12, 13, 11, kein Einlaufhinweis, LIVE bleibt bei Herren 31. Der Original-Sprecher-PC zeigt die Zeilen von Herren 31 unter Damen 31 |
| Ziel StNr 15 in Damen 31, 01:09:34 | übernommen, Damen 31 mit 15, 13, 11, Einlaufhinweis StNr 15, LIVE Damen 31 |

Die installierte Bridge wurde über Bridge Control und die Read API beobachtet.
Die Warnungen stammen aus einem Replay desselben Mitschnitts durch Protokollleser
und Zustandsspeicher des Release-Branches: 14 Pakete, genau die beiden falschen
verworfen, alle anderen mit demselben Ergebnis wie an der installierten Bridge.

**Grenzen:**
- Das „d“ für StNr 6 sendet die unveränderte Tabelle von Herren 31 erneut. Weil jeder Block auf eine Zeile zeigt ([API](API.md#einlaufhinweise-finishhistory)), entsteht daraus wie in 0.5.6 ein weiterer Einlaufhinweis für StNr 7; 0.5.7 ändert daran nichts.
- Der Fuß der lokal gebauten Ergebnisanzeige nennt `Build 33627ea` statt `c092540`, weil das Paket in einem zusätzlichen Git-Worktree gebaut wurde. Version und Inhalt sind die des Release-Branches.
- Aktualisiert wurde mit dem Verwaltungskommando; den Klickweg „Aktualisieren“ aus Bridge Control gibt es erst nach der Veröffentlichung.
- Nicht geprüft: WinSpringen an der installierten Bridge (nur im Mitschnitt-Test des Builds), getrennte Rechner und Linux.

### Protokoll: Abnahme 0.6.0, 10. und 11.12.2026

Windows, Rolle All-in-One. Ausgangsstand war die installierte Version `0.5.7`.
Installiert wurde die Setup-EXE, lokal gebaut aus dem Release-Branch
`release/0.6.0` (`c399c1e`); das Upgrade von 0.5.7 auf 0.6.0 lief ohne Befund.
Quellen waren das originale WinLaufen 21.0 und die Demo von WinSpringen/NK, jeweils
mit erfundenen Teilnehmern. Die Bedienung lief nach einem Testprogramm über die
Wettkampfformen beider Programme. Jeder Lauf wurde mitgeschnitten. Am Ende
jedes gültigen Laufs stimmte der Stand der Read API mit dem Abspielen des
Mitschnitts überein.

| Block | Inhalt | Ergebnis |
|---|---|---|
| A | Frühere Fehlerfälle: #108, #115, #118, #160, #175, #177, #189, #191, #206, #207, #219, #222, #225, #228, #232 | bestanden |
| B Langlauf | Einzelstart, Massenstart, Verfolgung, Staffel, Sprint und Techniksprint mit Heats, Serie mit Wettkampf 1 und 2, KO-Sprint, Lauf über Mitternacht | bestanden |
| B Biathlon | Einzel, Sprint, Staffel mit 240 Einlaufhinweisen, Schießen-Spalte mit HoRa | bestanden |
| B WinSpringen/NK | Sprungwettkampf mit Probedurchgang und Abbruch, Wind und Luke, NK Gundersen, Kinder FLA | bestanden |
| Betrieb | WinLaufen und WinSpringen: „Neuer Wettkampf“ bei bestehender Verbindung, Neustart fünfmal bzw. zweimal, Reimport mit Umnummerierung | bestanden |
| C | 1999 Teilnehmer in 34 Klassen: Import, `/startlist` mit 600 KB in 7 ms, 20 von 20 Einlaufhinweisen (höchstens 0,33 s), Suche über alle Klassen im Browser | bestanden |
| D | Dauerlauf 2 h 49 min, 16 Biathlon-Staffeln mit 3840 Zeiten, jede mit Einlaufhinweis (Median 0,05–0,06 s, höchstens 0,18 s), durchgehend verbunden, nichts abgelehnt. Bridge 541–544 Handles und 58–59 Threads, Live Server 626 Handles und 74 Threads, beide gleichbleibend | bestanden |

Einlaufhinweise kamen über alle gültigen Läufe im Median nach 0,05–0,16 s,
höchstens nach 0,33 s. 13 falsche Pakete aus einer Fehlbedienung (zu wenige
Zeitnahmen eingestellt) hat die Bridge nach #222 verworfen.

Dabei gefunden und vor dem Release behoben: #249 (Bridge Control zeigte nach dem
Verbinden den Grund des letzten Fehlversuchs, bis Daten kamen) und #250 (der
NK-Laufwettkampf erschien in LIVE als „Runde/Durchgang 2“).

**Nachprüfung auf `af05b87`:** Installiert wurde die Setup-EXE, lokal gebaut aus `af05b87`; die JARs sind per Prüfsumme gleich dem Build. Zeiten in MEZ.
- #249: Nach „Verbindung abgelehnt“ zeigte Bridge Control um 15:52:44 „Verbunden“ ohne Grund, vor dem ersten Uhrtelegramm um 15:52:46. Zwei Zielzeiten ergaben zwei Einlaufhinweise.
- #250: NK-Laufwettkampf (Gundersen, drei Läufer, im Paket Runde 1): LIVE zeigt „Schüler S14 m“ ohne Abschnitt.

**Grenzen:**
- Der Fuß der lokal gebauten Ergebnisanzeige nennt `Build e3f15e1` statt `af05b87`, weil das Paket in einem zusätzlichen Git-Worktree gebaut wurde. Version und Inhalt sind die des Release-Branches.
- Nicht geprüft:
  - Teamspringen;
  - Korrektur und „n“ im NK-Laufwettkampf;
  - Reimport bei WinSpringen, weil die Demo nicht speichert;
  - eine Unterbrechung des Netzes von 60 s zwischen Bridge und Live Server;
  - getrennte Rechner und Linux.
- Eine Wettkampfdatei mit gleicher Wettkampfart und Klassenliste wie die vorige gilt nicht als Wechsel. Das gilt auch für mehrere Springen eines Tages in WinSpringen. Das ist die Regel aus #160, die Serie mit Wettkampf 1 und 2 wurde richtig erkannt.
- Beobachtungen an WinLaufen stehen in #227:
  - Eine gelöschte Zielzeit erzeugt kein Paket. Sprecher-Web zeigt sie wie jeder Abnehmer bis zum nächsten Paket der Klasse weiter.
  - Bei einem Lauf über Mitternacht kam die Tabelle einer anderen Klasse; die Bridge hat sie nach #222 verworfen.

### Protokoll: Abnahme 0.6.2, 13.12.2026

Windows 11, Rolle All-in-One. Über die installierte 0.6.1 (`b41a0f7`) lief die
Setup-EXE 0.6.2 still (`/SILENT /PROFILE=AllInOne`), lokal gebaut aus
`release/0.6.2` (`5d4646f`; `verify-release-tag.sh v0.6.2` bestätigt,
`mvnw clean package` 817 Tests, 0 Fehler). Der Fuß zeigt
`Version 0.6.2 · Build 5d4646f`. Geändert ist seit 0.6.1 nur die
Ergebnisanzeige (#133); Installer und Bridge sind unverändert.

| Prüfung | Inhalt | Ergebnis |
|---|---|---|
| Upgrade 0.6.1 → 0.6.2 | Setup ohne Fehler; Quelle, Übertragungsziel, Darstellung und ihre Revisionen in Bridge Control erhalten; Bridge mit dem Live Server verbunden | bestanden |
| Ausgelieferte Anzeige | 18 px ab 768 px, flachere Kopfzeile, Umschalter; Text ohne Wettkampfzeit „nicht geliefert“ | bestanden |
| Bedienelemente ausblenden (Edge) | Symbol blendet aus, Neuladen behält die Wahl, Esc stellt her; ohne WinLaufen-Verbindung bleibt die volle Kopfzeile mit roter Leiste stehen | bestanden |
| Bildschirmgrößen | Messreihe mit Aufzeichnungen erfundener Wettkämpfe: Tablet, HD 1280 und 1366, FHD mit 125 und 100 % Skalierung, 4K mit 150 und 100 %, Zoom 100–200 %; LIVE, Startliste, Ergebnisse mit Heats, Skispringen, Telefon ([#267](https://github.com/richtertoralf/winlaufen-web/pull/267)) | bestanden |

**Grenzen:** Ohne WinLaufen-Lauf; die Startliste der Testinstallation war leer.
Die Bildschirmgrößen sind im Browser nachgebildet, nicht an echten Geräten.
Nicht geprüft: WinSpringen live, getrennte Rechner und Linux.

### Protokoll: Abnahme 0.6.1, 12.12.2026

Windows 11, Rolle All-in-One. Zuerst wurde die veröffentlichte Setup-EXE 0.6.0
installiert (Prüfsumme laut `SHA256SUMS`), darüber die Setup-EXE 0.6.1, lokal
gebaut aus `release/0.6.1` (`b41a0f7`; 817 Tests, 0 Fehler). Der Fuß zeigt
`Version 0.6.1 · Build b41a0f7`. Quelle war das originale WinLaufen 21.0 mit
erfundenen Teilnehmern; der Lauf wurde mitgeschnitten. #254, #258 und #259
waren vorher schon einzeln unter Windows geprüft, deshalb ist der Umfang klein.

| Prüfung | Inhalt | Ergebnis |
|---|---|---|
| Upgrade 0.6.0 → 0.6.1 | Einstellungen (Revisionen aller Abschnitte), Schlüssel des Übertragungsziels, Konto und Startliste unverändert | bestanden |
| DSV-Sprint mit Heats (#203) | 22 Personen, Herren 31 in drei Gruppen, Prolog und Heat 1–3, in Heat 2 eine Korrektur von Heat 1: 90 Pakete, 89 Einlaufhinweise (der erste Korrekturblock zeigt auf eine unveränderte Zeile). `H1`–`H3` wie im Referenzmitschnitt `dsv-groups`, auch die Neubildung der Gruppen von Heat 2 nach der Korrektur. Ergebnisse in Edge: Heat-Auswahl, Gruppen je Heat | bestanden |
| Klassenliste ändert sich (#254) | Nachmeldung in die neue Klasse Herren 36 im laufenden Wettkampf: alle 89 Einlaufhinweise bleiben | bestanden |
| Rohdaten aufzeichnen (#26) | Nach dem Upgrade aus. Einschalten erzeugt eine Aufzeichnung, Ausschalten beendet sie sofort | bestanden |
| Startzeit beim Reimport (#246) | DSV-Sprint ab 9:00:00: erst Wettkampfdatei (22 Personen), dann Startlisten-Export mit `9:00:00`: 0 Änderungen | bestanden |

**Grenzen:**
- Wie dokumentiert ([API](API.md#get-apiv1state)) verwirft die Nachmeldung in eine neue Klasse die Tabellen der übrigen Klassen. Die Ergebnisse von Herren 31 und Damen 31 waren danach leer, bis WinLaufen sie wieder sendet. Gegenüber 0.6.0 bleiben jetzt die Einlaufhinweise erhalten.
- Die Heats in Edge wurden nach dem Lauf mit dem Fixture `dsv-groups` geprüft, weil die Nachmeldung die Tabellen schon verworfen hatte.
- Nicht geprüft: WinSpringen, getrennte Rechner und Linux.

---

## E — Fan-out

```text
Bridge
   |
   +----> Presentation Node LAN
   |
   +----> zweiter Presentation Node
```

1. Zwei Presentation Nodes installieren.
2. Beide auf einer Bridge als Output Targets eintragen.
3. Beide Targets müssen `CONNECTED` melden und dieselbe ACK-Revision erreichen.
4. Beide Web Views zeigen denselben Wettkampfstand.

---

## Reconnect, Neustart und Full Resync

Diese Prüfungen ergänzen die Szenarien C, D und E.

### Ausfall eines Targets isoliert

1. Presentation Node A stoppen (`sudo systemctl stop winlaufen-live-server`).
2. In Bridge Control muss **nur** Target A nach `RETRY_WAIT` wechseln.
3. Source-Health bleibt `CONNECTED`, Target B bleibt `CONNECTED` und seine
   ACK-Revision steigt weiter.
4. Web View auf Node B zeigt weiterhin aktuelle Daten.

### Retry-Verhalten

Der Retryzähler von Target A darf nur etwa alle 10 Sekunden steigen, nicht im
Takt der WinLaufen-Uhr. Die Kurve ist: sofort, nach 2 s, nach 5 s, danach alle
10 s.

### Full Resync nach Neustart

1. Während Node A gestoppt ist, in Bridge Control die Presentation Config
   ändern (zum Beispiel „Nation anzeigen" umschalten).
2. Node A wieder starten.
3. Node A muss ohne Delta-Historie den **aktuellen Vollsnapshot** erhalten:
   gleicher Wettkampfstand wie Node B **und** die zwischenzeitlich geänderte
   Presentation Config.
4. Beide Targets zeigen anschließend dieselbe ACK-Revision.

### Ausfall der Quelle

1. WinLaufen beenden.
2. Source-Health wechselt auf `DISCONNECTED`, sobald die Verbindung endet
   (bei einem still abgerissenen Netz nach etwa 15 Sekunden). `STALE` setzt
   eine Bridge ab 0.5.1 nicht mehr. Bleibt bei bestehender Verbindung nur die
   Uhr aus, verschwindet nach 4 Sekunden die Wettkampfzeit, die Quelle bleibt
   `CONNECTED` ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#13-verbindungszustand)).
3. Der zuletzt bekannte Wettkampfstand bleibt in der Web View sichtbar, der
   Status wird aber als nicht verbunden angezeigt.
4. WinLaufen wieder starten: die Bridge verbindet sich selbständig neu.

### Stummes Target

1. Ein Ziel so blockieren, dass die TCP-Verbindung besteht, aber keine ACKs mehr
   kommen (zum Beispiel den Live-Server-Prozess anhalten:
   `sudo systemctl kill -s STOP winlaufen-live-server`).
2. Nach etwa 15 Sekunden muss das Target in Bridge Control auf `STALE` wechseln
   und darf nicht weiter als gesund erscheinen.
3. Fortsetzen (`sudo systemctl kill -s CONT winlaufen-live-server`): das Target
   kehrt nach `CONNECTED` zurück.

---

## Sicherheitshinweis für alle Szenarien

Jede Bridge hat einen eigenen Schlüssel und schreibt erst nach der einmaligen
Freigabe am Live Server ([Bridge am Live Server freigeben](INSTALLATION.md#bridge-am-live-server-freigeben)).
Bridge Control (TCP 44442) läuft über `http` und gehört nicht in ein nicht
vertrauenswürdiges Netz.
