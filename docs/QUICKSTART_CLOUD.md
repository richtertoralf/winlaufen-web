# Kurzanleitung: Live-Ergebnisse über einen Cloud-Server

Zielgruppe: Administratoren und technisch versierte Anwender mit Erfahrung
in SSH und Firewallkonfiguration. [Dokumentationsübersicht](INDEX.md).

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

Der Cloud-Server bekommt die Rolle (Installationsprofil) **Presentation Node**. Ihre Bridge im
Vereinsnetz bleibt, wie sie ist, und schickt die Ergebnisse von sich aus dorthin.

## Schritt für Schritt

**1. Cloud-Server erstellen**

Beim Anbieter Ihrer Wahl eine kleine VM mit **Ubuntu 24.04** und öffentlicher
IPv4-Adresse anlegen. Wählen Sie eine amd64-/x86-64-VM passend zum Releasepaket und prüfen Sie
Ihren Aufbau vor der Veranstaltung; eine allgemeine Kapazitätszusage gibt es nicht. Notieren Sie die IP-Adresse,
zum Beispiel `203.0.113.7`.

**2. Auf dem Cloud-Server anmelden und das Releasepaket holen**

Das Releasepaket ist eine fertig gebaute Version mit eigener Java-Umgebung.
Eine zusätzliche Java-Installation ist nicht erforderlich. Den Dateinamen der
gewünschten Version finden Sie auf der
[Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases).

```sh
curl -LO https://github.com/richtertoralf/winlaufen-web/releases/download/v<version>/winlaufen-web-<version>-linux-amd64.tar.gz
tar -xzf winlaufen-web-<version>-linux-amd64.tar.gz
cd winlaufen-web-<version>-linux-amd64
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

| Port | Wofür |
|---|---|
| TCP 44440 | Live-Ergebnisse im Browser |
| TCP 44441 | Verbindung Ihrer Bridge zum Server |
| TCP 22 | nur, soweit Sie SSH zur Administration brauchen |

**TCP 44442 wird nicht freigegeben.** Das ist Bridge Control; es läuft auf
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

Den gemieteten Server **abschalten oder löschen**, wenn er nur für diesen Tag
gebraucht wurde. Das beendet die Kosten und den offenen Zugang zugleich.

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
| Seite bleibt leer | Die Bridge hat noch keine Verbindung zu WinLaufen; siehe [Bedienerhandbuch, WinLaufen freigeben](BEDIENERHANDBUCH.md#winlaufen-freigeben) |

Weitere Hilfe: [BEDIENERHANDBUCH.md](BEDIENERHANDBUCH.md),
[INSTALLATION.md](INSTALLATION.md) und [DEVELOPMENT.md](DEVELOPMENT.md).
