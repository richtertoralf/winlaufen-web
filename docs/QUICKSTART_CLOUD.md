# Kurzanleitung: Live-Ergebnisse über einen Cloud-Server

Zielgruppe: IT-interessierte Vereinshelfer mit Grundkenntnissen in SSH und
Serveradministration. Eine Cloud- oder Linux-Schulung ersetzt diese Anleitung
nicht. [Dokumentationsübersicht](INDEX.md).

Diese Anleitung beschreibt einen bewusst einfachen Fall: Ein Verein mietet für
einige Stunden einen kleinen Server im Internet und zeigt darüber die
Live-Ergebnisse. Zuschauer brauchen dann kein WLAN vor Ort, sondern rufen die
Ergebnisse von überall auf.

Eine eigene Domain ist dafür **nicht** nötig. Es genügt die öffentliche
IPv4-Adresse des gemieteten Servers.

Vorher lesen: [Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen). Die
Übertragung ist in diesem einfachen Betrieb unverschlüsselt.

Diese Anleitung ergänzt die [Kurzanleitung](KURZANLEITUNG.md) mit der
Installation im Vereinsnetz und das [Bedienerhandbuch](BEDIENERHANDBUCH.md) mit
der Bedienung von Bridge Control.

## Was wo läuft

```text
WinLaufen-PC  ->  Bridge im Vereinsnetz  ->  Cloud-Server  ->  Zuschauer
                  (Ihr Notebook)             (gemietet)        (Browser)
```

Für WinSpringen gilt dasselbe; dann steht der WinSpringen-PC am Anfang.

Der Cloud-Server bekommt die Rolle (Installationsprofil) **Presentation Node**. Ihre Bridge im
Vereinsnetz bleibt, wie sie ist, und schickt die Ergebnisse von sich aus dorthin.

## Schritt für Schritt

**1. Cloud-Server auswählen und erstellen**

- **Betriebssystem:** ein aktuelles Debian oder Ubuntu LTS auf Intel/AMD
  (amd64, x86-64), passend zum Releasepaket, mit öffentlicher IPv4-Adresse.
- **Anbieter und Standort:** am besten ein Anbieter mit Rechenzentrum in der
  Region des Veranstalters, für Deutschland etwa Hetzner Cloud in Falkenstein
  oder Nürnberg. Sprecher-Web setzt keinen bestimmten Anbieter voraus.
- **Größe:** Die Werte sind ein Ausgangspunkt, keine Kapazitätszusage.
  Realistische Lasttests stehen noch aus, vor allem für größere
  Veranstaltungen. Neben dem monatlichen Datenvolumen zählt die momentane
  Bandbreite, siehe [Datenverkehr](#datenverkehr).

| Veranstaltung | Ausgangspunkt |
|---|---|
| kleinere Vereinswettkämpfe | 2 vCPU, 4 GB RAM, 20–40 GB SSD, etwa 20 TB Datenvolumen im Monat inklusive, zum Beispiel Hetzner CX23 oder vergleichbar |
| einige Hundert gleichzeitige Zuschauer | 4 vCPU, 8 GB RAM |
| ab etwa 1.000 gleichzeitigen Zuschauern | einzeln prüfen, siehe [Größere Veranstaltungen](#größere-veranstaltungen) |

Notieren Sie die IP-Adresse, zum Beispiel `203.0.113.7`.

**2. Auf dem Cloud-Server anmelden und das Releasepaket holen**

Anmelden per SSH, zum Beispiel `ssh root@203.0.113.7`; unter Windows genügt
dafür das normale Terminal. Sind Sie als `root` angemeldet, lassen Sie in den
folgenden Befehlen `sudo` weg.

Das Releasepaket ist eine fertig gebaute Version mit eigener Java-Umgebung.
Eine zusätzliche Java-Installation ist nicht erforderlich. Die Befehle holen
Version 0.6.1; für eine neuere Version ändern Sie nur die erste Zeile. Die
aktuelle Version steht auf der
[Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases).

```sh
VERSION=0.6.1
curl -LO https://github.com/richtertoralf/winlaufen-web/releases/download/v$VERSION/winlaufen-web-$VERSION-linux-amd64.tar.gz
tar -xzf winlaufen-web-$VERSION-linux-amd64.tar.gz
cd winlaufen-web-$VERSION-linux-amd64
```

**3. Installieren**

```sh
sudo ./installer/linux/install.sh
```

Bei der Frage nach der Rolle des Rechners **[3] Presentation Node**
wählen. Es wird nach keiner Adresse gefragt.

**4. Firewall prüfen**

In der Firewall Ihres Cloud-Anbieters und einer gegebenenfalls aktiven lokalen
Firewall eingehend freigeben. Der Linux-Installer ändert keine Firewallregeln:

| Port | Wofür | Von wo |
|---|---|---|
| TCP 22 | SSH zur Administration | nur von den vorgesehenen Admin-Geräten |
| TCP 44440 | Live-Ergebnisse im Browser | alle Zuschauer |
| TCP 44441 | WebSocket: Live-Ergebnisse im Browser und Verbindung Ihrer Bridge zum Server | alle Zuschauer und Ihre Bridge |

UDP ist nicht nötig. **TCP 44442 wird nicht freigegeben.** Das ist Bridge Control; es läuft auf
Ihrem eigenen Rechner im Vereinsnetz, nicht auf dem Cloud-Server.

**5. Bridge im Vereinsnetz mit dem Cloud-Server verbinden**

Bridge Control im Browser öffnen: `http://<ihre-bridge-ip>:44442/`

Dann:

1. **Weiteren Live-Server verbinden** anklicken,
2. die IP-Adresse des Cloud-Servers eintragen, zum Beispiel `203.0.113.7`,
3. **Speichern**.

Alles Weitere wird automatisch gesetzt, auch ein eigener Schlüssel Ihrer Bridge
für dieses Ziel. Am neuen Ziel steht dann **Wartet auf Freigabe am Live Server**
und eine Kennung, zum Beispiel `2E58-2088`.

**6. Bridge auf dem Cloud-Server freigeben**

Auf dem Cloud-Server:

```sh
sudo winlaufen-web --status
```

Unter „Bridges am Live Server“ steht Ihre Bridge als **wartet** mit derselben
Kennung, dahinter in Klammern der Rechnername der Bridge. Stimmt die Kennung mit
Bridge Control überein:

```sh
sudo winlaufen-web --approve 2E58-2088
```

Nach höchstens etwa zehn Sekunden steht am Ziel **Verbunden**. Darunter
erscheint der Hinweis, dass unverschlüsselt übertragen wird. Die Freigabe gilt,
bis Sie sie mit `sudo winlaufen-web --revoke <Kennung>` entziehen. Danach steht
das Ziel nach wenigen Sekunden wieder auf **Wartet auf Freigabe am Live
Server**; was schon übertragen ist, bleibt auf dem Server lesbar.

**7. Live-Ergebnisse öffnen und weitergeben**

```text
http://203.0.113.7:44440/
```

Diese Adresse können Sie an Zuschauer weitergeben, zum Beispiel als Link oder
QR-Code am Zielbereich.

**8. Nach der Veranstaltung**

Den gemieteten Server **löschen**, wenn er nicht mehr gebraucht wird. Das beendet
die Kosten und den offenen Zugang zugleich. Abschalten allein genügt nicht: Bei
Hetzner zum Beispiel wird ein Server berechnet, solange er besteht, ob
eingeschaltet oder nicht
([Abrechnungs-FAQ](https://docs.hetzner.com/cloud/billing/faq/)).

## Datenverkehr

Die Ergebnisanzeige im Browser hält eine WebSocket-Verbindung und fragt nicht
regelmäßig ab. Derzeit schickt der Server bei jeder neuen Veröffentlichung den
vollständigen bekannten Ergebnisstand an jeden verbundenen Browser, auch bei
jeder neuen Wettkampfzeit, also typisch etwa einmal pro Sekunde
([Browser-WebSocket](MODULAR_ARCHITECTURE.md#browser-websocket-livev1)). Die Startliste geht getrennt
beim Verbinden und nach jedem Import.

Eine Beispielrechnung, **nicht gemessen**, mit angenommen 50 kB je Nachricht
und einer Nachricht pro Sekunde und Zuschauer. Wie groß eine Nachricht
tatsächlich ist, hängt vom Wettkampfstand ab. Für 300 Teilnahmen in 10 Klassen
mit 256 Einlaufhinweisen wurden etwa 136 000 Zeichen bei einer Zeitnahme je
Läufer und etwa 197 000 bei drei gemessen
([API](API.md#größe-und-last)). Dann liegen Bandbreite und
Datenmenge knapp drei- bis viermal so hoch wie in der Tabelle.

| Gleichzeitige Zuschauer | Bandbreite | Datenmenge in 6 Stunden |
|---|---|---|
| 100 | etwa 40 Mbit/s | etwa 108 GB |
| 1.000 | etwa 400 Mbit/s | etwa 1,08 TB |

Die momentane Bandbreite ist dabei ebenso wichtig wie das Volumen. Hetzner nennt
typisch etwa 300–500 Mbit/s je Cloud-Server, ohne Garantie
([technische FAQ](https://docs.hetzner.com/cloud/technical-details/faq/)).

## Größere Veranstaltungen

Ab etwa 1.000 gleichzeitigen Zuschauern die Kapazität einzeln prüfen. Eine
Möglichkeit sind zwei Live-Server an verschiedenen Standorten hinter einem Load
Balancer: Die Bridge kann mehrere Live-Server direkt beliefern
([Weitere Übertragung](INSTALLATION.md#weitere-übertragung-in-bridge-control)).
Redundanz, Weiterleitung der WebSocket-Verbindungen und das Verhalten bei einem
Ausfall sind für diesen Aufbau nicht geprüft; eine Anleitung dafür gibt es
nicht.

## Was Sie wissen sollten

Auch die vollständige importierte Startliste ist über diesen Server öffentlich
lesbar. Ausgeblendete Spalten der Browseranzeige sind keine Zugriffsbeschränkung.
Veröffentlichen Sie hier nur dafür vorgesehene Teilnehmerdaten.


Schreiben darf nur Ihre freigegebene Bridge. Die Verbindung zwischen Ihrer
Bridge und dem Cloud-Server ist in diesem einfachen Betrieb aber
**unverschlüsselt**: Auf dem Weg können die übertragenen Daten und der Schlüssel
Ihrer Bridge mitgelesen werden, und wer ihn mitliest, kann damit Daten
einspeisen. Verschlüsselt wird mit einer Domain und `wss://` über einen
Reverse Proxy mit Zertifikat:
[HTTPS über einen Reverse Proxy](INSTALLATION.md#https-über-einen-reverse-proxy).
Ob der einfache Betrieb reicht, entscheiden Sie als Betreiber.

## Wenn etwas nicht funktioniert

| Beobachtung | Woran es meist liegt |
|---|---|
| Web View nicht erreichbar | TCP 44440 in der Firewall des Anbieters nicht freigegeben |
| Ziel bleibt „Nicht erreichbar" | TCP 44441 in der Firewall des Anbieters nicht freigegeben |
| Ziel bleibt „Wartet auf Freigabe am Live Server" | Auf dem Cloud-Server `sudo winlaufen-web --approve <Kennung>` ausführen (Schritt 6) |
| Ziel lässt sich nicht speichern | Adresse mit `http://` oder Port eingetragen — nur die IP-Adresse eintragen |
| Seite bleibt leer | Die Bridge hat noch keine Verbindung zu WinLaufen oder WinSpringen; siehe [Bedienerhandbuch, WinLaufen freigeben](BEDIENERHANDBUCH.md#winlaufen-freigeben) |

Weitere Hilfe: [BEDIENERHANDBUCH.md](BEDIENERHANDBUCH.md),
[INSTALLATION.md](INSTALLATION.md) und [DEVELOPMENT.md](DEVELOPMENT.md).
