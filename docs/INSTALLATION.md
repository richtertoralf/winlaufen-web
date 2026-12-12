# Sprecher-Web — Installation und Administration

Diese Anleitung ist die technische Referenz für IT-Verantwortliche und
technisch versierte Anwender; hier stehen die verbindlichen Betriebsdetails.
Die Installation unter Windows mit dem Setup-Assistenten beschreibt die
[Kurzanleitung](KURZANLEITUNG.md) Schritt für Schritt, den Wettkampfbetrieb das
[Bedienerhandbuch](BEDIENERHANDBUCH.md). [Dokumentationsübersicht](INDEX.md).

Sichtbar heißt das Programm Sprecher-Web. Kommando, Dienste und
Installationsordner heißen technisch `winlaufen-web` bzw. „WinLaufen Web“
([technische Namen](DEVELOPMENT.md)).

Sprecher-Web zeigt Ergebnisse aus WinLaufen und aus WinSpringen. WinSpringen
wird genauso angebunden, über die Sprecher-PC-Schnittstelle und ohne eigene
Einrichtungsschritte
([PRODUCT_SPEC.md](PRODUCT_SPEC.md#1-zweck)). Wo diese Anleitung WinLaufen als
Quelle nennt, gilt sie für WinSpringen ebenso.

- [Releasepakete installieren](#1-installation-aus-dem-releasepaket)
- [Upgrade](#3-upgrade)
- [Rollen und Plattformen](#4-rollen-installationsprofile)
- [Verzeichnisse](#5-verzeichnisse)
- [Konfiguration und Wettkampf-Zeitzone](#konfiguration)
- [Dienste](#6-dienste)
- [Netzwerk und Firewall](#7-ports-netzwerkvertrag-und-firewall)
- [Prüfung und Fehlerdiagnose](#8-prüfung-nach-der-installation)
- [Deinstallation](#9-deinstallation)
- [Ergebnisadressen in Bridge Control](#ergebnisadressen-in-bridge-control)
- [Weitere Übertragung in Bridge Control](#weitere-übertragung-in-bridge-control)
- [Bridge am Live Server freigeben](#bridge-am-live-server-freigeben)
- [Bridge Control: Anmeldung](#bridge-control-anmeldung)
- [HTTPS über einen Reverse Proxy](#https-über-einen-reverse-proxy)
- [Mehrere Wettkämpfe auf einem Server](#mehrere-wettkämpfe-auf-einem-server)
- [Einsatzgrenzen](#einsatzgrenzen)

Installation und Einrichtung sind getrennt: Der Installer fragt nur nach der
Rolle des Rechners (Installationsprofil). Adressen tragen Sie später in Bridge
Control ein.
Eine nicht erreichbare WinLaufen-Quelle oder ein entferntes Ziel verhindert
die Installation nicht; lokale Dienst- und Startfehler tun dies dagegen schon.

## 1. Installation aus dem Releasepaket

Laden Sie auf der [Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases)
unter **Assets** das Paket für Ihr System herunter, nicht die Anhänge
**Source code**. Die passende Java-Umgebung ist enthalten; eine zusätzliche
Java-Installation ist nicht erforderlich. `<version>` steht in den Dateinamen
für die gewählte Versionsnummer.

Laden Sie für eine Prüfsummenkontrolle zusätzlich `SHA256SUMS` aus demselben
Release herunter. Der berechnete SHA256-Wert muss mit dem Eintrag für genau
Ihre Paketdatei übereinstimmen.

Vor Installation oder Upgrade einer Rolle mit Bridge (**All-in-One** oder
**Bridge only**) eine aktive Sprecher-PC-Verbindung in WinLaufen oder
WinSpringen mit **Abwicklung → Sprecher-PC… → Trennen** lösen; beide Programme
haben dafür dasselbe Menü. Das Programm selbst bleibt geöffnet.
Nach erfolgreicher Installation wieder **Verbinden** wählen. Unter Windows ist
das Upgrade auch bei aktiver Verbindung mit WinLaufen 21.0 abgenommen, unter
Linux nicht geprüft
([STATUS](STATUS.md#bekannte-technische-punkte-für-den-nächsten-arbeitsblock)).
Die Ergebnisanzeige ist währenddessen ohnehin unterbrochen. Für einen
**Presentation Node** entfällt dieser Schritt.

### 1.1 Linux

Voraussetzung ist ein Linux-Rechner mit systemd und Administratorrechten über
`sudo`; unterstützte Systeme stehen unter [Plattformen](#unterstützte-plattformen).
Das fertige Paket `winlaufen-web-<version>-linux-amd64.tar.gz` ist für
64-Bit-PCs mit Intel- oder AMD-Prozessor bestimmt. Für Raspberry Pi/ARM gibt es
noch kein fertiges Paket. Eine Installation dort erfordert den
[Entwicklerweg](DEVELOPMENT.md#installation-aus-dem-quellcode).

1. Öffnen Sie im Browser die Downloadliste und lassen Sie die heruntergeladene
   Datei im Dateimanager anzeigen.
2. Entpacken Sie das Archiv mit der Archivverwaltung.
3. Öffnen Sie den entpackten Ordner, in dem `installer`, `lib` und `runtime`
   liegen, und dort über das Kontextmenü ein Terminal (oft „Im Terminal öffnen“).
4. Führen Sie für den üblichen Betrieb aus:

```sh
sudo ./installer/linux/install.sh --profile all-in-one
```

Bei der Passwortabfrage erscheinen keine Zeichen. Weitere Profilwerte sind
`bridge-only` und `presentation-node`; ohne `--profile` fragt der Installer
interaktiv. Wählen Sie genau die Rolle dieses Rechners.

Für Administratoren, alternativ im Downloadordner mit den tatsächlichen
Dateinamen anstelle von `<version>`:

```sh
sha256sum -c --ignore-missing SHA256SUMS
tar -xzf winlaufen-web-<version>-linux-amd64.tar.gz
cd winlaufen-web-<version>-linux-amd64
sudo ./installer/linux/install.sh --profile all-in-one
```

Kontrollieren Sie, dass die Prüfung ausdrücklich Ihr Paket als `OK` meldet.
Der Installer verändert keine Firewall; bei Zugriff von anderen Rechnern
beachten Sie [Netzwerk und Firewall](#7-ports-netzwerkvertrag-und-firewall).

Danach verwaltet das Kommando `winlaufen-web` die Installation
(`winlaufen-web -h`):

```text
Verwaltung einer installierten Sprecher-Web-Installation unter Linux.

  winlaufen-web --version                  installierte und laufende Version, Herkunft
  winlaufen-web --status                   Dienste, Erreichbarkeit, WinLaufen-Quelle, Adressen
  sudo winlaufen-web --check [DATEI]       Konfiguration prüfen, ohne etwas zu ändern
  sudo winlaufen-web --upgrade             neuestes Release herunterladen und installieren
  sudo winlaufen-web --upgrade <paket>     aus heruntergeladenem winlaufen-web-*-linux-amd64.tar.gz
  sudo winlaufen-web --uninstall           Dienste und Programmdateien entfernen
  sudo winlaufen-web --uninstall --purge   zusätzlich Konfiguration und Startliste entfernen
                                           (--purge allein bedeutet dasselbe)
  sudo winlaufen-web --approve KENNUNG     wartende Bridge am Live Server freigeben
  sudo winlaufen-web --revoke KENNUNG      Freigabe einer Bridge entziehen
  sudo winlaufen-web --add-instance NAME   weiteren Live Server für einen Wettkampf
                                           einrichten (Rolle Presentation Node)
  sudo winlaufen-web --remove-instance NAME
                                           diese Instanz samt ihren Dateien entfernen
  sudo winlaufen-web --reset-admin-password [BENUTZER]
                                           Passwort für Bridge Control setzen
```

Die vollständige Ausgabe mit Optionen und Rückgabecodes zeigt `winlaufen-web -h`.

### 1.2 Windows 11

Sie brauchen Windows 11 auf einem x64-PC und ein Administratorkonto. Es gibt
zwei gleichwertige Wege, beide mit demselben Installer und derselben
mitgelieferten Java-Laufzeit:

* **Setup-Assistent** `winlaufen-web-<version>-windows-x64-setup.exe`, ohne
  PowerShell-Eingaben; ab Version 0.5.0.
* **ZIP-Paket** `winlaufen-web-<version>-windows-x64.zip` mit dem
  PowerShell-Skript.

Eine Installation über `winget` oder ein `.msi` gibt es nicht.

#### Mit dem Setup-Assistenten

1. Starten Sie die heruntergeladene Setup-Datei per Doppelklick und bestätigen
   Sie die Windows-Abfrage (Benutzerkontensteuerung). Beim Download meldet
   Edge, die Datei werde „häufig nicht heruntergeladen“; klicken Sie im
   Download-Fenster auf **Downloads** und auf der Downloadseite beim Eintrag auf
   **Beibehalten**. Beim Start erscheint danach direkt die
   Benutzerkontensteuerung.
2. Wählen Sie die Rolle dieses Rechners. Vorgewählt ist All-in-One; bei einer
   vorhandenen Installation die bisherige Rolle. Die Seite nennt dann auch die
   installierte und die neue Version.
3. Liefert WinLaufen gerade Daten an Sprecher-Web, warnt der Assistent vor dem
   Fortfahren: Während der Einrichtung (etwa eine Minute) sind die
   Live-Ergebnisse von Sprecher-Web nicht erreichbar; WinLaufen und die
   Zeitnahme laufen ungestört weiter, in WinLaufen muss nichts bestätigt werden.
   Die Ergebnisliste erscheint danach erst wieder mit der nächsten Zeitnahme,
   weil WinLaufen beim Verbinden keinen Stand sendet.
   Ohne ausdrückliches **Ja** bricht er ab.
4. Der Assistent ruft den PowerShell-Installer auf. Legt dieser ein neues Konto
   für Bridge Control an, zeigt eine eigene Seite Benutzer und Passwort; weiter
   geht es erst nach dem Häkchen „Ich habe Benutzer und Passwort notiert“. Das
   Passwort erscheint nur dieses eine Mal. Danach folgt der vollständige
   Bericht. Scheitert die Einrichtung, zeigt der Assistent das Ende des
   Berichts und trägt sich nicht unter „Apps“ ein.

Ein Update ist derselbe Ablauf mit der Setup-Datei der neuen Version;
Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten.
Die laufenden Live-Ergebnisse speichert Sprecher-Web nicht dauerhaft, siehe
[3.6](#36-was-das-upgrade-erhält-und-was-es-ersetzt). Eine
Installation aus dem ZIP-Paket erkennt der Assistent und übernimmt sie, ohne
deren Version zu kennen.

#### Aktualisieren und verwalten (Startmenü und Terminal, ab 0.5.1)

Sprecher-Web läuft als Hintergrunddienst und startet mit Windows; bedient wird
es im Browser. Der Setup-Assistent legt im Startmenü unter **Sprecher-Web**
passend zur Rolle diese Einträge an (die Suche nach „WinLaufen“ findet sie) und
nimmt das Kommando `winlaufen-web` in den Suchpfad auf:

* **Sprecher-Web – Bridge Control öffnen** (`http://127.0.0.1:44442/`) und
  **Sprecher-Web – Ergebnisanzeige öffnen** (`http://127.0.0.1:44440/`). Am
  Ende der Installation bietet der Assistent an, Bridge Control zu öffnen.
* **Sprecher-Web – aktualisieren** vergleicht die installierte Version mit dem
  neuesten Release. Nach einer Rückfrage lädt es die Setup-Datei, prüft sie
  gegen `SHA256SUMS` und startet den Setup-Assistenten. Dort gelten Rollenwahl
  und Wettkampfwarnung wie oben.
* **Sprecher-Web – Passwort ändern**: siehe
  [Bridge Control: Anmeldung](#bridge-control-anmeldung). Nach einem Tippfehler
  fragt das Fenster, ob es noch einmal versuchen soll.

Im Terminal (ein neues Fenster nach der Installation), in der Eingabeaufforderung
wie in der PowerShell, ohne die Ausführungsrichtlinie für Skripte zu ändern:

```text
winlaufen-web --help
winlaufen-web --version
winlaufen-web --upgrade [SETUP-EXE] [--yes]       neuestes Release oder diese Setup-Datei
winlaufen-web --reset-admin-password [BENUTZER]   als Administrator
```

`--upgrade` führt die Setup-Datei ohne Oberfläche aus und zeigt den Bericht des
Installers im Terminal, auch einen neuen Passwortblock. Liefert WinLaufen
gerade Daten, bricht es ab. Rückgabecodes: 0 Erfolg oder nichts zu tun,
1 Fehler, 2 ungültiger Aufruf. Nach einer Installation aus dem ZIP-Paket gibt es
Startmenü und Kommando nicht; aktualisiert wird dann mit dem neuen Paket.

Für die Aktualisierung aus Bridge Control registriert die Setup-Datei in Rollen
mit Bridge die Adresse `winlaufen-web-upgrade:`
(`HKLM\Software\Classes\winlaufen-web-upgrade`). Sie ruft fest
`winlaufen-web --upgrade --from-browser` auf, ohne einen Wert aus dem Link. Der
Browser nennt in seiner Rückfrage „Sprecher-Web“. Mit `--from-browser` fragt das
Kommando nur nach, wenn Bridge Control keinen frischen Auftrag meldet
(`update.requestPending`, [Bridge Control API](MODULAR_ARCHITECTURE.md#get-apiv1status)). Es führt das Setup mit
Fortschrittsanzeige ohne die Seiten des Assistenten aus; die Rückfrage, solange
WinLaufen Daten liefert, bleibt. Das Fenster nennt am Ende das Ergebnis. Die
Deinstallation und eine Rolle ohne Bridge entfernen die Adresse.

Für automatisierte Installationen versteht die Setup-Datei die üblichen
Parameter von Inno Setup (`/VERYSILENT /SUPPRESSMSGBOXES`) und zusätzlich
`/PROFILE=AllInOne|BridgeOnly|PresentationNode`; `/REPORT=<Datei>` schreibt
den Bericht des Installers in eine Datei (sie kann ein Passwort enthalten). Ohne
Oberfläche und ohne `/REPORT` wird die Anmeldung an Bridge Control nicht
angezeigt; neu setzen lässt sie sich wie in
[Bridge Control: Anmeldung](#bridge-control-anmeldung) beschrieben.

#### Mit dem ZIP-Paket: Download finden und entpacken

1. Öffnen Sie nach dem Herunterladen die Downloadliste Ihres Browsers mit
   **Strg+J**. Wählen Sie bei der ZIP-Datei **In Ordner anzeigen** oder das
   Ordnersymbol. So finden Sie die Datei auch bei einem abweichenden Downloadpfad.
2. Klicken Sie im Explorer mit der rechten Maustaste auf die ZIP-Datei.
   Wählen Sie **Alle extrahieren…** und anschließend **Extrahieren**.
3. Öffnen Sie den entpackten Ordner. Wenn darin nur ein weiterer Ordner mit dem
   Paketnamen liegt, öffnen Sie auch diesen. Richtig sind Sie, wenn Sie
   **installer**, **lib** und **runtime** sehen. Arbeiten Sie nicht im ZIP selbst.
4. Klicken Sie in die Adressleiste des Explorers. Mit **Strg+C** kopieren Sie den
   vollständigen Pfad dieses Ordners.

#### Installer starten

1. Suchen Sie im Windows-Startmenü nach **Windows PowerShell** und wählen Sie
   **Als Administrator ausführen**. Bestätigen Sie die Windows-Abfrage und
   geben Sie gegebenenfalls die Zugangsdaten des Administratorkontos ein.
2. Die neue PowerShell mit Administratorrechten öffnet sich nicht automatisch
   im Paketordner. Geben Sie `Set-Location -LiteralPath '` ein, fügen Sie den
   kopierten Pfad mit **Strg+V** ein und ergänzen Sie ein abschließendes `'`.
   Drücken Sie **Enter**. Die vollständige Zeile sieht so aus, wobei Sie den
   Platzhalter vollständig durch Ihren Pfad ersetzen:

```powershell
Set-Location -LiteralPath 'HIER DEN KOPIERTEN ORDNERPFAD EINFÜGEN'
```

Die Anführungszeichen sorgen dafür, dass Leerzeichen im Pfad funktionieren.
Falls Ihr Ordnername selbst ein einfaches Anführungszeichen enthält, schreiben
Sie dieses innerhalb des Pfads zweimal (`O''Brien`).

3. Erlauben Sie die Skriptausführung für dieses Fenster:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
```

Bestätigen Sie eine Nachfrage mit **J**. Die Freigabe endet beim Schließen
des Fensters; es wird keine dauerhafte systemweite Richtlinie geändert.

4. Starten Sie den Installer mit der gewählten Rolle, für den Normalfall:

```powershell
.\installer\windows\Install-WinLaufenWeb.ps1 -Profile AllInOne
```

Für eine reine Bridge verwenden Sie stattdessen `-Profile BridgeOnly`, für einen
reinen Live Server (Presentation Node) `-Profile PresentationNode`.
Ohne `-Profile` fragt der Installer nach der Rolle.

5. Warten Sie auf die Erfolgsmeldung. Eine Warnung zur noch nicht verbundenen
   WinLaufen-Quelle bedeutet, dass die lokale Installation gelungen ist, aber
   die Einrichtung noch fehlt. Bei einem Abbruch beachten Sie die Fehlermeldung
   und [Fehlerdiagnose](#fehlerdiagnose).
6. Verbinden Sie WinLaufen wieder und fahren Sie mit
   [WinLaufen freigeben](BEDIENERHANDBUCH.md#winlaufen-freigeben) fort.

**Optionale Prüfsummenkontrolle vor dem Entpacken:** Öffnen Sie im Ordner der
ZIP-Datei über die Explorer-Adressleiste mit `powershell` und **Enter** ein
normales PowerShell-Fenster. Ersetzen Sie `<version>` durch die Nummer Ihrer Datei:

```powershell
Get-FileHash .\winlaufen-web-<version>-windows-x64.zip -Algorithm SHA256
```

Vergleichen Sie den Wert mit `SHA256SUMS` aus demselben Release.

**Historischer Hinweis zu v0.4.0:** Dieses Paket stellte Umlaute unter Windows
PowerShell 5.1 falsch dar. Ab 0.4.1 ist die Ausgabe korrigiert. Bestehende
Konfigurationskommentare werden beim Upgrade beibehalten.

## 2. Entwicklungsstände

Installation aus dem Quellcode und deren Voraussetzungen stehen ausschließlich
in [DEVELOPMENT.md](DEVELOPMENT.md#installation-aus-dem-quellcode).
Die folgenden Betriebsdetails gelten auch für solche Installationen.

## 3. Upgrade

### 3.0 Erstinstallation und Upgrade

Der Installer erkennt eine bestehende Installation automatisch. Bei einer
Erstinstallation richtet er Programmdateien, Konfiguration und Dienste ein;
bei einem Upgrade aktualisiert er die Programmdateien und Dienste und erhält
Einstellungen, Zugangsdaten und die importierte Startliste. Die laufenden
Live-Ergebnisse sind nicht dauerhaft gespeichert, siehe
[3.6](#36-was-das-upgrade-erhält-und-was-es-ersetzt). Die
WinLaufen-Installation wird nicht verändert.

### 3.1 Wie der Installer den Fall erkennt

Beide Installer prüfen **drei unabhängige Spuren**. Trifft eine davon zu, gilt
der Lauf als Upgrade:

1. ein installiertes Programmartefakt (`winlaufen-web-bridge.jar` oder
   `winlaufen-web-live-server.jar` im Programmverzeichnis),
2. eine vorhandene Konfigurationsdatei (`bridge.properties` bzw.
   `live-server.env` / `live-server.properties`),
3. eine registrierte `systemd`-Unit bzw. geplante Aufgabe.

Ein leeres Verzeichnis allein zählt bewusst **nicht**: Es entsteht auch durch
eine abgebrochene Deinstallation und wäre kein Beleg für eine Installation.

### 3.2 Was der Installer anzeigt

Vor der ersten Änderung nennt er den erkannten Modus:

```text
============================================================
Sprecher-Web – Upgrade
============================================================

Bestehende Sprecher-Web-Installation gefunden.

  Rolle:         all-in-one
  Java:          /opt/winlaufen-web/runtime/bin/java
  Programm:      /opt/winlaufen-web
  Konfiguration: /etc/winlaufen-web

Programmdateien werden aktualisiert.
Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten.
Die vorhandene WinLaufen-Installation wird nicht verändert.
```

Während des Laufs ist jeder Schritt gekennzeichnet:

```text
  AKTUALISIERT: Bridge-Programm
  AKTUALISIERT: Live-Server-Programm
  BEIBEHALTEN: bestehende bridge.properties (/etc/winlaufen-web/bridge.properties)
  BEIBEHALTEN: importierte Startliste (/etc/winlaufen-web/startlist.properties)
  AKTUALISIERT: systemd-Unit winlaufen-bridge.service
```

Am Ende steht eine Zusammenfassung mit `AKTUALISIERT`, `BEIBEHALTEN` und
`UNVERÄNDERT` — Letzteres nennt ausdrücklich WinLaufen — gefolgt vom
Betriebsbereitschaftsbericht. Bei einer Erstinstallation lautet der Block
`NEU ANGELEGT`; das Wort „beibehalten" kommt dort nicht vor, weil es nichts zu
behalten gab.

Das ist auf Linux und Windows dieselbe Bedienlogik, auch wenn die technische
Umsetzung sich unterscheidet.

### 3.3 Der eigentliche Ablauf

Es gibt keinen separaten Upgrade-Pfad: **derselbe Installer** führt auch das
Upgrade durch. Der Weg bleibt dabei derselbe wie bei der Installation — eine
aus einem Releasepaket installierte Anlage wird mit dem nächsten Releasepaket
aktualisiert, eine Entwicklerinstallation über den Git-Stand.

Die Rolle muss der bereits installierten entsprechen; ein anderer Wert ist ein
bewusster Profilwechsel. Läuft auf diesem Rechner WinLaufen mit aktiver
Sprecher-PC-Verbindung, diese vorher **trennen** und danach wieder
**verbinden**.

### 3.4 Upgrade aus einem neuen Releasepaket

Laden Sie das neue Paket herunter und folgen Sie erneut der
[Linux-Anleitung](#11-linux) oder [Windows-Anleitung](#12-windows-11).
Verwenden Sie dieselbe Rolle wie bisher. So ist auch der Wechsel in den
richtigen entpackten Ordner beschrieben.

Das alte entpackte Paket kann nach erfolgreichem Upgrade entfernt werden.
Bewahren Sie das neue Paket unter Windows für eine spätere Deinstallation auf.

**Linux mit dem Kommando `winlaufen-web`:** Installationen ab Version 0.4.4
bringen ein Verwaltungskommando mit. Es übernimmt die
Rolle der bestehenden Installation selbst:

```sh
sudo winlaufen-web --upgrade                                   # neuestes Release laden
sudo winlaufen-web --upgrade winlaufen-web-<version>-linux-amd64.tar.gz   # ohne Internet
```

Ohne Paketangabe ermittelt das Kommando das neueste Release auf GitHub, lädt
das Linux-Paket und `SHA256SUMS`, prüft die Prüfsumme und startet den Installer
des neuen Pakets. Ist die installierte Version bereits aktuell oder neuer,
ändert es nichts. Mit einer Paketdatei funktioniert das Upgrade auch ohne
Internet, etwa am Veranstaltungsort; liegt `SHA256SUMS` daneben, wird auch
dort geprüft. Enthält das Paket bereits den installierten Stand, installiert
das Kommando nichts und startet nichts neu; ein älteres Paket wird als
Downgrade angekündigt. Vor dem Upgrade fragt das Kommando nach; `--yes`
überspringt die Rückfrage. Die Prüfsumme erkennt beschädigte Downloads, sie
belegt nicht die Herkunft des Pakets. Ältere Installationen erhalten das
Kommando mit dem ersten Upgrade auf eine Version, die es enthält.
Für Updates eines Entwicklungsstands siehe
[Entwicklerinstallation aktualisieren](DEVELOPMENT.md#entwicklerinstallation-aktualisieren).

### 3.5 Getrennte Rechner: erst Live Server, dann Bridge

Stehen Bridge und Live Server auf **verschiedenen** Rechnern — Rollen
**Bridge only** und **Presentation Node** —, laufen sie beim Upgrade kurz in
verschiedenen Versionen. Eine ältere Bridge kann an einen neueren Live Server
liefern, umgekehrt nicht. Das gilt für den Übergang von 0.4.0 auf die Versionen
mit Zeitmesspunkten und ebenso für den Übergang auf 0.4.3: Ein Live Server
0.4.2 oder älter lehnt die Daten einer Bridge ab 0.4.3 ab und zeigt nichts an.
0.4.3, 0.4.4 und 0.4.5 verwenden denselben Bridge-Contract und sind in
beiden Richtungen kombinierbar. 0.5.0 erweitert ihn erneut (Runden je Klasse,
Mannschaften in der Startliste) und verlangt zusätzlich die einmalige Freigabe
der Bridge am Live Server, siehe [Upgrade-Reihenfolge](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern).
0.5.1 erweitert ihn wieder (Herkunft der Einlaufhinweise); ein Live Server 0.5.0
lehnt die Daten einer Bridge 0.5.1 ab. 0.5.2 ändert ihn nicht: Bridge und Live
Server 0.5.1 und 0.5.2 sind in beiden Richtungen kombinierbar, von 0.5.1 aus ist
die Reihenfolge frei. 0.5.3 erweitert ihn nach „Neuer Wettkampf“ in Bridge
Control und mit einer importierten Wettkampfdatei: Bis zum ersten Ergebnisblock
des neuen Wettkampfs beziehungsweise bis zum nächsten „Neuer Wettkampf“ lehnt
ein Live Server 0.5.2 die Daten der Bridge ab. Eine Startliste nur aus einem
Export liest er weiter.
Daraus folgt keine allgemeine Kompatibilitätszusage für beliebige künftige
Versionen.

**Deshalb zuerst den Live Server aktualisieren, danach die Bridge.** In der
Zwischenzeit läuft alles weiter; es fehlen höchstens Angaben, die die ältere
Bridge noch nicht liefert.

Bei **All-in-One** ersetzt derselbe Installerlauf beide Prozesse gemeinsam; dort
stellt sich die Frage nicht.

Hintergrund und Nachweis: [RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern).

### 3.6 Was das Upgrade erhält und was es ersetzt

Für beide Installationswege identisch. Die Pfade in der Tabelle sind die von
Linux; unter Windows gilt dasselbe Verhalten für `C:\Program Files\WinLaufen Web\`
und `C:\ProgramData\WinLaufen Web\` sowie für die geplanten Aufgaben anstelle der
systemd-Units.

| Gegenstand | Verhalten |
|---|---|
| `bridge.properties` | individuelle Einstellungen bleiben erhalten; Ausnahme: Migration früherer Installer-Netzwerkdefaults (siehe unten) |
| `live-server.env` / `live-server.properties` | individuelle Einstellungen bleiben erhalten; Ausnahme: Migration früherer Installer-Netzwerkdefaults |
| `startlist.properties` | bleibt unverändert — die importierte Startliste überlebt das Upgrade, ein erneuter Import ist nicht nötig |
| `/var/lib/winlaufen-web/` | bleibt unverändert |
| JARs unter `/opt/winlaufen-web/lib/` | werden ersetzt |
| gebündelte Runtime unter `/opt/winlaufen-web/runtime/` | wird ersetzt, wenn die Distribution eine mitbringt |
| systemd-Units | werden ersetzt, nicht dupliziert |
| laufende Dienste der Rolle | werden neu gestartet und geprüft |
| gestoppte Dienste der Rolle | bleiben gestoppt (Linux) |
| Autostart bestehender Dienste | bleibt unverändert (Linux); aktiviert werden nur neu hinzugekommene Dienste |
| Dienst einer nicht gewählten Rolle | wird deaktiviert und entfernt, statt verwaist zurückzubleiben |

**Rückweg unter Linux.** Vor dem Austausch prüft der Installer eine
mitgebrachte Java-Runtime und sichert Programmdateien, Runtime, Kommando,
`VERSION`, `INSTALLATION` und Units unter `/opt/winlaufen-web/.rollback`.
Schlägt danach der Austausch, ein Dienststart oder die Prüfung der Dienste
fehl, stellt er diesen Stand und die vorherigen Dienstzustände wieder her,
startet die vorher laufenden Dienste und prüft sie. Ein Erfolg wird als
`Rollback erfolgreich` gemeldet, ein Fehlschlag als `ROLLBACK FEHLGESCHLAGEN`;
dann bleibt die Sicherung stehen, und ein weiteres Upgrade startet erst, wenn
sie nach Prüfung von Hand entfernt ist. Konfiguration, Startliste und
`/var/lib/winlaufen-web/` gehören nicht zur Sicherung und werden dabei nicht
angefasst. Nach einem erfolgreichen Upgrade wird die Sicherung entfernt.

Zusätzlich migriert der Installer einmalig die **exakten** früheren
Installer-Netzwerkdefaults auf den festen Portblock 44440–44442: Control-Port
8090, Control-Bind `127.0.0.1`, der lokale Ingest-Endpunkt auf Port 8081 sowie
die Live-Server-Ports 8080/8081. Individuell gepflegte Werte, andere Hosts und
andere Ports bleiben unverändert; eine Meldung erscheint nur bei einer
tatsächlichen Änderung. Diese Portnummern sind **historisch** und keine
aktuellen Standardwerte.

Der Wettkampfstand selbst wird nicht übernommen — er ist bewusst nur im
Speicher. Nach dem Neustart der Dienste füllt WinLaufen ihn wieder, sobald es
den nächsten Klassensnapshot liefert.

Ein Wechsel des Installationsweges — etwa von einer Entwicklerinstallation auf
das Releasepaket — ist möglich: Beide schreiben in dieselben Pfade und
ersetzen Programmdateien und Units. Konfiguration und Startliste bleiben dabei
ebenfalls erhalten.

### 3.7 Hinweis auf neue Versionen in Bridge Control

Die Statusleiste am unteren Rand von Bridge Control zeigt die installierte
Version und, wenn es eine gibt, „Neue Version verfügbar: X.Y.Z“ mit „Jetzt
aktualisieren“ (#13). Dafür fragt die Bridge
`https://api.github.com/repos/richtertoralf/winlaufen-web/releases/latest` ab,
also nur veröffentlichte Releases ohne Vorabversionen: beim ersten Abruf von
Bridge Control, danach alle sechs Stunden, nach einem Fehlschlag nach 30 Minuten,
mit kurzer Zeitgrenze und nie bei jedem Statusabruf. Ohne Internet steht dort
„Ohne Internet keine Prüfung auf neue Versionen“, nie „aktuell“; der Betrieb
bleibt unberührt. Die Abfrage kommt mit `java.base` aus, also mit der
reduzierten Laufzeit der Pakete.

Die Bridge lädt und installiert nichts. Unter Linux nennt der Dialog
`sudo winlaufen-web --upgrade` mit einem Satz davor und zum Kopieren. Von einem
anderen Gerät im Netzwerk aus nennt er nur, dass am Rechner mit Sprecher-Web
aktualisiert wird. Liefert WinLaufen gerade Daten, rät er, nach dem Wettkampf zu
aktualisieren.

Unter Windows startet der Dialog am Rechner selbst das vorhandene Kommando
(Weg B):

1. Nach **Aktualisierung starten** legt Bridge Control einen Auftrag an
   ([`POST /api/v1/update/request`](MODULAR_ARCHITECTURE.md#post-apiv1updaterequest)). Er
   verlangt eine Anmeldung, kommt nur über Loopback, trägt keinen Inhalt und gilt
   60 Sekunden.
2. Danach öffnet die Seite die vom Installer eingerichtete Adresse
   `winlaufen-web-upgrade:`. Der Browser fragt: „Diese Website versucht,
   Sprecher-Web zu öffnen.“
3. Das [Kommando](#aktualisieren-und-verwalten-startmenü-und-terminal-ab-051)
   läuft im Konto des angemeldeten Benutzers. Liegt ein Auftrag vor, fragt es
   nicht noch einmal nach. Es startet das Setup mit
   Windows-Abfrage und Fortschrittsanzeige; liefert WinLaufen gerade Daten,
   fragt das Setup selbst nach.

Die Adresse trägt keine Werte. Öffnet eine fremde Seite sie, findet das Kommando
keinen Auftrag und fragt wie aus dem Startmenü. Während der Aktualisierung zeigt
die Statusleiste „Aktualisierung läuft …“. Mit der neuen Version lädt die Seite
sich neu; sonst meldet sie „Nicht aktualisiert, Hinweis im Fenster am Rechner“.
Der Startmenü-Eintrag „Sprecher-Web – aktualisieren“ bleibt als zweiter Weg.

## 4. Rollen (Installationsprofile)

Der Installer fragt genau eine Sache ab: die Rolle des Rechners, das
Installationsprofil (Option `--profile` bzw. `-Profile`).

| Rolle | Installiert | Typischer Einsatz |
|---|---|---|
| **All-in-One** | Bridge + Live Server | Standard; ein Rechner im lokalen Netz |
| **Bridge only** | nur Bridge | eigener Rechner nur für die WinLaufen-Anbindung |
| **Presentation Node** | nur Live Server / Web View | eigener Webserver im LAN oder WAN |

Diese drei Namen sind verbindlich und werden in Oberflächen, Skripten und
Dokumentation einheitlich verwendet. Parallelbegriffe wie „Web only",
„Renderer Mode" oder „Remote Mode" für dieselbe Rolle werden nicht eingeführt.

### All-in-One — empfohlener Standard

```text
WinLaufen-PC
      |
      | TCP 4444
      v
All-in-One-Rechner
 Bridge + Live Server
      |
      | LAN/WLAN
      v
Tablet / Handy / Notebook
```

All-in-One ist für einen einzelnen Rechner im lokalen Netz gedacht, etwa den
WinLaufen-PC, einen Sprecher-PC, einen separaten LAN-PC oder einen Raspberry Pi.
Der Browser darf auf beliebigen vorgesehenen LAN-/WLAN-Geräten laufen.

Der Installer legt eine Konfiguration an, die WinLaufen zunächst lokal erwartet
(`127.0.0.1:4444`) und den lokalen Live Server als reguläres Output Target
einträgt. Läuft WinLaufen auf demselben Rechner, ist das ein Zero-Config-Fall.
Andernfalls wird nach der Installation nur der WinLaufen-Host in Bridge Control
angepasst.

### Bridge only

```text
WinLaufen
   |
   v
Bridge
   |
   +----> Presentation Node A
   |
   +----> Presentation Node B
```

Wird vollständig installiert, auch wenn noch kein Ziel bekannt ist. Der
Ausgangszustand ist:

```text
WinLaufen-Host:  127.0.0.1:4444
Output Targets:  leer
```

Eine Bridge ohne Output Target ist **kein Installationsfehler**, sondern ein
gültiger Zwischenzustand. Vor dem produktiven Einsatz in Bridge Control:

1. WinLaufen-Adresse anpassen, falls WinLaufen auf einem anderen Rechner läuft,
2. mindestens ein Output Target eintragen.

### Presentation Node

```text
Bridge
    |
    v
Presentation Node
    |
    v
Web View
```

Benötigt während der Installation keine Bridge-Adresse. Nach der Installation
wird dieser Node auf der zuständigen Bridge als Output Target eingetragen und
die Bridge hier einmal freigegeben ([Bridge freigeben](#bridge-am-live-server-freigeben)).

Mehrere Wettkämpfe gleichzeitig bekommen auf einem Presentation Node je eine
eigene Instanz ([Mehrere Wettkämpfe auf einem Server](#mehrere-wettkämpfe-auf-einem-server)).

Der Node darf im LAN stehen oder eine für einige Stunden gemietete Cloud-VM mit
öffentlicher IPv4-Adresse sein. Für den Cloud-Fall gibt es eine eigene
Kurzanleitung: [QUICKSTART_CLOUD.md](QUICKSTART_CLOUD.md). Dort werden nur
TCP 44440 und TCP 44441 freigegeben; TCP 44442 gehört nicht dazu. Was dabei
öffentlich lesbar ist, steht in [Einsatzgrenzen](#einsatzgrenzen).

Der Installer zeigt am Ende die aktuell erkannten lokalen IP-Adressen als
Hinweis an. Diese Adressen werden **nicht** dauerhaft als Konfiguration
gespeichert.

### Unterstützte Plattformen

| Plattform | All-in-One | Bridge only | Presentation Node |
|---|---|---|---|
| Debian (aktuell) | ja | ja | ja |
| Ubuntu 24.04 LTS | ja | ja | ja |
| Ubuntu 26.04 LTS | ja | ja | ja |
| Raspberry Pi OS (aktuell) | ja | ja | ja |
| Windows 11 | ja | ja | ja |

Presentation Node unter Windows ist seit #83 möglich und unter Windows 11
geprüft (Rollenwechsel und Freigabe einer Bridge, siehe
[SMOKE_TESTS.md](SMOKE_TESTS.md)). Mehrere Instanzen je Wettkampf
([Mehrere Wettkämpfe auf einem Server](#mehrere-wettkämpfe-auf-einem-server))
gibt es nur unter Linux.

Die Tabelle nennt die unterstützten Plattformen, nicht die veröffentlichten
Releasepakete: Als fertiges Paket erscheinen derzeit Linux amd64 und
Windows x64. Für Raspberry Pi OS auf ARM ist der [Entwicklerweg](DEVELOPMENT.md#installation-aus-dem-quellcode) erforderlich.

## 5. Verzeichnisse

### Linux

```text
/opt/winlaufen-web/lib/          Programmartefakte (JARs)
/opt/winlaufen-web/runtime/      gebündelte Java-Runtime, falls die Quelle eine mitbringt
/opt/winlaufen-web/installer/    Kommando winlaufen-web und Uninstaller
/opt/winlaufen-web/VERSION       installierte Version (eine Zeile)
/opt/winlaufen-web/INSTALLATION  Herkunft und Zeitpunkt der Installation
/opt/winlaufen-web/.rollback/    Sicherung während eines Upgrades (danach entfernt)
/usr/local/bin/winlaufen-web     Verweis auf das Kommando
/etc/winlaufen-web/              Konfiguration und persistente Veranstalterdaten
    bridge.properties            Veranstalter-Konfiguration der Bridge
                                 (competition.timezone nur für das Ausland)
    startlist.properties         importierte Startliste (nur bei Rollen mit Bridge)
    live-server.env              technische Live-Server-Parameter
/var/lib/winlaufen-web/          Arbeitsverzeichnis des Dienstkontos
    recordings/                  Rohdatenaufzeichnung der Bridge, nur wenn eingeschaltet (#26)
```

### Windows

```text
C:\Program Files\WinLaufen Web\lib\        Programmartefakte
C:\Program Files\WinLaufen Web\runtime\    gebündelte Java-Runtime, falls die Quelle eine mitbringt
C:\ProgramData\WinLaufen Web\
    bridge.properties                      Veranstalter-Konfiguration (Rollen mit Bridge)
    bridge-control-users                   Konten von Bridge Control (Rollen mit Bridge)
    startlist.properties                   importierte Startliste (nach Import)
    live-server.properties                 technische Live-Server-Parameter (Rollen mit Live Server)
    live-server-bridges                    freigegebene Bridges (Rollen mit Live Server)
    live-server-pending                    wartende Bridges, vom Live Server geschrieben
    recordings\                            Rohdatenaufzeichnung der Bridge, nur wenn eingeschaltet (#26)
```

Das Verzeichnis `recordings` legt die Bridge erst an, wenn die
[Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) eingeschaltet ist.
Unter Linux nennt der Dienst es der Bridge mit der Systemproperty
`winlaufen.bridge.recordings`; ohne sie liegt es neben `bridge.properties`,
so unter Windows und im Entwicklungsbetrieb. Die Dateien enthalten die
Teilnehmerdaten aus WinLaufen; alle zusammen bleiben unter 1 GiB.

`startlist.properties` entsteht erst beim ersten erfolgreichen
Startlistenimport in Bridge Control. Der Installer legt diese Datei
nicht an und fasst sie nicht an; sie überlebt jedes Upgrade.

Der Live Server hält weder den Wettkampfstand noch die Startliste auf Platte.
Nach seinem Neustart liefert die Bridge beides beim Reconnect erneut.

## Konfiguration

### 1. Überblick

Sprecher-Web hat zwei Programme mit je einer Konfiguration:

| Programm | Datei | Inhalt | Ändert |
|---|---|---|---|
| Bridge | `bridge.properties` | WinLaufen-Adresse, Output Targets, öffentliche Darstellung, Wettkampf-Zeitzone, Adresse von Bridge Control | Veranstalter in Bridge Control; einzelne Werte nur in der Datei |
| Live Server | Linux `live-server.env`, Windows `live-server.properties` | Ports, Bindadressen, Channel und Ingest-Secret | Administrator in der Datei |

Welche Programme laufen, legt die Rolle fest, siehe
[Rollen](#4-rollen-installationsprofile). Die Rolle wird nicht in einer
Datei gespeichert; sie ergibt sich aus den installierten Diensten. Die
importierte Startliste (`startlist.properties`) ist Veranstaltungsdatum, keine
Einstellung; sie entsteht beim Import in Bridge Control.

### 2. Speicherorte

Die Dateien liegen unter `/etc/winlaufen-web/` (Linux) bzw.
`C:\ProgramData\WinLaufen Web\` (Windows), siehe [Verzeichnisse](#5-verzeichnisse).
Der Bridge wird der Pfad über die Systemproperty `winlaufen.bridge.config`
mitgegeben. Ein manueller Start ohne diese Property verwendet
`~/.winlaufen-web/config.properties`.

| Rolle | `bridge.properties` | Live-Server-Datei |
|---|---|---|
| All-in-One | ja, mit Target `local` | ja |
| Bridge only | ja, ohne Target | nein |
| Presentation Node | nein | ja |

### 3. Einstellungen

**`bridge.properties`** – Bridge Control schreibt die Datei beim Speichern
vollständig neu (siehe 6). Ältere Schlüssel früherer Versionen (`winlaufen.host`,
`public.*`, `output.mode`, `http.port`, `websocket.port`) werden beim Start
weiterhin gelesen und übernommen.

| Schlüssel | Bedeutung | Zulässige Werte | Standard | Änderbar in Bridge Control |
|---|---|---|---|---|
| `source.host` | Adresse des WinLaufen-PCs; Port fest 4444 | Hostname oder IP-Adresse; leer = noch nicht konfiguriert | `127.0.0.1` (Installer) | ja |
| `bridge.control.bind` | Adresse von Bridge Control | IP-Adresse | `0.0.0.0` | nein |
| `bridge.control.port` | Port von Bridge Control | 1–65535; ein ungültiger Wert fällt auf den Standard zurück und erscheint als Hinweis in Bridge Control | `44442` | nein |
| `competition.timezone` | Wettkampf-Zeitzone, siehe unten | IANA-Zonenname, z. B. `Europe/Prague` | leer = `Europe/Berlin` | ja |
| `source.recording` | [Rohdatenaufzeichnung](PRODUCT_SPEC.md#rohdatenaufzeichnung) der Daten von WinLaufen (#26) | `true`, `false` | fehlt = aus | ja |
| `outputs.count` | Anzahl der Output Targets | ganze Zahl ≥ 0 | 1 (All-in-One), 0 (Bridge only) | ja |
| `outputs.<n>.id` | Name des Targets | `A–Z a–z 0–9 . _ -`, 1–64 Zeichen | `local` | ja |
| `outputs.<n>.type` | Art des Ziels | `LOCAL`, `SELFHOST`, `RICHTER_PROJECTS` | `LOCAL` | ja |
| `outputs.<n>.enabled` | Target aktiv | `true`, `false` | `true` | ja |
| `outputs.<n>.endpoint` | WebSocket-Adresse des Live Servers | `ws://` oder `wss://` nach Wahl des Betreibers; `RICHTER_PROJECTS` nur `wss://`. Bei `ws://` außerhalb dieses Rechners ein dauerhafter Hinweis | `ws://127.0.0.1:44441/bridge/v1/channels/local` | ja |
| `outputs.<n>.channelId` | Channel auf dem Live Server | `A–Z a–z 0–9 . _ -`, 1–128 Zeichen | `local` | ja |
| `outputs.<n>.secret` | Schlüssel dieser Bridge für das Ziel; der Live Server nimmt ihn nach einer [Freigabe](#bridge-am-live-server-freigeben) an | 8–512 Zeichen | entsteht automatisch, beim Anlegen des Ziels bzw. bei All-in-One durch den Installer | ja (leeres Feld behält den Wert) |
| `auth.password_min_length`, `auth.password_max_length` | Längengrenzen für neue Passwörter von Bridge Control ([Anmeldung](#bridge-control-anmeldung)) | 1 ≤ Minimum ≤ Maximum ≤ 1024 | 5, 1024 | nein; bleiben beim Speichern erhalten |
| `presentation.showClub` | Verein anzeigen | `true`, `false` | `true` | ja |
| `presentation.showAssociation` | Verband anzeigen | `true`, `false` | `true` | ja |
| `presentation.showNation` | Nation anzeigen | `true`, `false` | `false` | ja |
| `presentation.showShooting` | Schießergebnisse anzeigen | `true`, `false` | `true` | ja |
| `presentation.showMessages` | WinLaufen-Nachrichten öffentlich anzeigen | `true`, `false` | `false` | ja |
| `config.version`, `source.type` | Dateiformat, Quellsystem | `2`, `WINLAUFEN` | – | wird geschrieben |

**Live Server** – Linux `live-server.env` (Variablen), Windows
`live-server.properties` (Properties). Beide Dateien enthalten dieselben Werte:

| Linux | Windows | Bedeutung | Zulässige Werte | Standard |
|---|---|---|---|---|
| `WINLAUFEN_LIVE_HTTP_BIND` | `winlaufen.live.http.bind` | Adresse für Web View und Read API | IP-Adresse | `0.0.0.0` |
| `WINLAUFEN_LIVE_HTTP_PORT` | `winlaufen.live.http.port` | Port für Web View und Read API | 1–65535 | `44440` |
| `WINLAUFEN_LIVE_WS_BIND` | `winlaufen.live.websocket.bind` | Adresse für Browser-WebSocket und Bridge-Ingest | IP-Adresse | `0.0.0.0` |
| `WINLAUFEN_LIVE_WS_PORT` | `winlaufen.live.websocket.port` | Port für Browser-WebSocket und Bridge-Ingest | 1–65535 | `44441` |
| `WINLAUFEN_LIVE_CHANNEL` | `winlaufen.live.channel` | Channel, den die Bridge beliefert | `A–Z a–z 0–9 . _ -`, 1–128 Zeichen | `local` |
| `WINLAUFEN_LIVE_SECRET` | `winlaufen.live.secret` | optional: ein eigener fester Schlüssel, den eine Bridge ohne Freigabe verwenden darf (bestehende Installationen) | mindestens 8 Zeichen; der frühere Standardschlüssel wird nicht angenommen | leer |
| – (in der Unit) | `winlaufen.live.approvals` | Datei der freigegebenen Bridges | Pfad | Linux `/etc/winlaufen-web/live-server-bridges`, Windows `C:\ProgramData\WinLaufen Web\live-server-bridges` |
| – (in der Unit) | `winlaufen.live.pending` | Datei der wartenden Bridges, vom Live Server geschrieben | Pfad | Linux `/var/lib/winlaufen-web/live-server-pending`, Windows `C:\ProgramData\WinLaufen Web\live-server-pending` |

Rechte: `live-server.env` gehört `root` und der Gruppe des Dienstkontos
(`0640`). `live-server.properties` erhält vom Installer eigene Rechte nur für
`SYSTEM` und die Administratoren, ohne geerbten Lesezugriff lokaler Benutzer.

Die Ports sind Teil des festen [Netzwerkvertrags](#71-netzwerkvertrag). Wer sie
ändert, muss Firewall, Target-Adressen und Lesezeichen anpassen;
`winlaufen-web --status` fragt die Ports aus den Dateien ab (siehe 9).

### Wettkampf-Zeitzone

**Für Veranstaltungen in Deutschland ist hier nichts zu tun.** Sprecher-Web
verwendet standardmäßig `Europe/Berlin`; die Zeitzone des Rechners spielt keine
Rolle, auch nicht auf einem Server, der auf UTC steht.

Die Angabe betrifft ausschließlich die Zeitmessungen der Read API: Sie legt fest,
in welcher Zone die WinLaufen-Wettkampfzeit gelesen wird, wenn die Differenz zur
Systemzeit bestimmt wird. Für Uhr, Ergebnisse, Startliste und Web Viewer ist sie
ohne Bedeutung. Bridge Control zeigt die verwendete Zone im Schritt „WinLaufen
verbinden“ an.

**Nur für eine Veranstaltung in einer anderen Zeitzone** wird sie in Bridge
Control im Schritt „WinLaufen verbinden“ unter **Wettkampf-Zeitzone ändern** eingetragen,
etwa `America/New_York`. Leer bedeutet `Europe/Berlin`. Eine unbekannte Kennung
lehnt Bridge Control beim Speichern ab. Die Änderung gilt ab der nächsten
Wettkampfzeit, ohne Neustart.

Wer die Datei bearbeitet, trägt denselben Wert in `bridge.properties` ein und
startet die Bridge danach neu:

Linux:

```sh
sudo nano /etc/winlaufen-web/bridge.properties
```

Windows:

```powershell
notepad "C:\ProgramData\WinLaufen Web\bridge.properties"
```

Eintrag:

```properties
competition.timezone=America/New_York
```

Weitere Beispiele: `Europe/Prague`, `Australia/Sydney`.

Steht in der Datei ein **unbrauchbarer** Wert — etwa `America/New_Yrok` —,
startet die Bridge trotzdem, verwendet wieder `Europe/Berlin` und zeigt in
Bridge Control eine Warnung mit dem falschen Wert. Nach dem Speichern einer
gültigen Zone in Bridge Control verschwindet sie. Es wird **nicht**
auf die Zeitzone des Rechners zurückgefallen.

Sprecher-Web funktioniert auch ohne Internet oder eingerichteten Zeitserver.
Die Bedeutung für externe Anwendungen beschreibt der [Zeitblock der Read API](API.md#zeitblock-time).

### 4. Prioritäten

- Bridge: Wert in `bridge.properties` vor dem eingebauten Standard.
- Wettkampf-Zeitzone: `competition.timezone` in der Datei vor der älteren
  Systemproperty `-Dwinlaufen.competition.timezone`, danach `Europe/Berlin`.
- Live Server: Systemproperty `winlaufen.live.*` vor der Datei, die
  `winlaufen.live.config` nennt; für das Secret danach die Umgebungsvariable
  `WINLAUFEN_LIVE_SECRET`; zuletzt der Standard aus der Tabelle.
  - Linux: Die systemd-Unit setzt alle Werte außer dem Secret als
    Systemproperties aus `live-server.env`. Das Secret erreicht den Prozess nur
    über seine Umgebung (`EnvironmentFile`).
  - Windows: Die geplante Aufgabe nennt nur den Pfad von
    `live-server.properties`; der Live Server liest alle Werte selbst daraus.
  - Das Secret steht damit in keiner Prozesskommandozeile und keiner Aktion
    einer geplanten Aufgabe; beide kann jedes lokale Konto lesen.

### 5. Einrichtung und Änderung

| Was | Weg |
|---|---|
| WinLaufen-Adresse, Output Targets, öffentliche Darstellung | Bridge Control, Bedienung im [Bedienerhandbuch](BEDIENERHANDBUCH.md#für-veranstalter-startliste-anzeige-und-bereitstellung) und unter [Weitere Übertragung](#weitere-übertragung-in-bridge-control) |
| Wettkampf-Zeitzone | Bridge Control, Schritt „WinLaufen verbinden“, siehe [Wettkampf-Zeitzone](#wettkampf-zeitzone) |
| Adresse/Port von Bridge Control | `bridge.properties` bearbeiten, Bridge neu starten |
| Live-Server-Werte, eigenes Ingest-Secret | Live-Server-Datei bearbeiten, wirksam machen wie in 6; danach dasselbe Secret im Target der Bridge eintragen |
| Rolle | Installer mit anderem `--profile` erneut ausführen; Dienste der nicht mehr gewählten Rolle werden entfernt, ihre Dateien bleiben |

Unter Linux mit `sudo` bearbeiten. Die Bridge-Datei gehört dem Dienstkonto
`winlaufen`, weil Bridge Control sie zurückschreibt. Eine Handänderung an
`bridge.properties` bei laufender Bridge kann ein späteres Speichern in Bridge
Control überschreiben; deshalb die Bridge vorher stoppen oder direkt danach neu
starten.

### 6. Wirksamkeit

| Änderung | Wirksam |
|---|---|
| Speichern in Bridge Control (Quelle, Targets, Darstellung) | sofort; betroffen ist nur der geänderte Teil, andere Targets behalten ihre Verbindung |
| `bridge.properties` von Hand | nach Neustart der Bridge (`sudo systemctl restart winlaufen-bridge` bzw. geplante Aufgabe neu starten) |
| `live-server.env` (Linux) | nach `sudo systemctl restart winlaufen-live-server` |
| `live-server.properties` (Windows) | nach Neustart der geplanten Aufgabe „WinLaufen Web Live Server“ |
| Startlistenimport | sofort |

Beim Speichern in Bridge Control schreibt die Bridge `bridge.properties`
vollständig neu: Werte ohne Formularfeld wie `competition.timezone` bleiben
erhalten, **Kommentare und unbekannte Schlüssel gehen verloren**.

### 7. Geheimnisse und Berechtigungen

- Geheim sind `outputs.<n>.secret` und, wenn gesetzt, ein eigenes
  Live-Server-Secret. Bridge Control und die Control-API zeigen nur, ob ein
  Schlüssel gesetzt ist, und seine Kennung. Die Freigabedatei des Live Servers
  enthält nur Hashes und Kennungen, keinen verwendbaren Schlüssel.
- Linux: `/etc/winlaufen-web` ist `0770 root:winlaufen`; `bridge.properties`
  gehört `winlaufen:winlaufen` (`0640` nach der Installation, `0600` nach dem
  ersten Speichern in Bridge Control); `live-server.env` und
  `live-server-bridges` sind `0640 root:winlaufen`, geschrieben nur von root.
  Die Rohdatenaufzeichnungen enthalten Teilnehmerdaten; die Bridge legt
  `recordings` mit `0700` und die Dateien darin mit `0600` für `winlaufen` an.
- Windows: `C:\ProgramData\WinLaufen Web` erbt nicht von `ProgramData` und
  gewährt nur SYSTEM und den Administratoren Zugriff. Alle Dateien darin erben
  das, auch die später von Bridge und Live Server geschriebenen
  (`bridge.properties`, Freigaben, Startliste, Zustand, Protokolle,
  Rohdatenaufzeichnungen). Ein Upgrade setzt diese Rechte bei bestehenden
  Installationen nach.
  `live-server.properties` und `bridge-control-users` haben zusätzlich eigene
  Rechte mit denselben Konten.
- Kein Secret steht in einer Prozesskommandozeile oder einer Aktion einer
  geplanten Aufgabe (#31).
- Bridge Control verlangt für jede Änderung eine Anmeldung
  ([Bridge Control: Anmeldung](#bridge-control-anmeldung)). Die Kontendatei
  `bridge-control-users` liegt neben `bridge.properties`: Linux `0600
  winlaufen:winlaufen`, weil Bridge Control Passwörter selbst ändert (#98) und
  der Standard „Lokale Benutzerkonten“ dann diese Rechte verlangt; Installer,
  Upgrade und `--reset-admin-password` setzen sie, `--check` weist auf
  Abweichungen hin. Windows mit Rechten nur für SYSTEM und Administratoren. Sie
  enthält nur gesalzene Hashes.

### 8. Installation, Aktualisierung, Entfernen

| Vorgang | Wirkung auf die Konfiguration |
|---|---|
| Erstinstallation | legt die Dateien der gewählten Rolle mit Standardwerten an |
| Upgrade (Installer erneut mit derselben Rolle) | vorhandene Dateien bleiben; nur exakt die früheren Installer-Standardports und -adressen werden auf den heutigen Portblock umgestellt, siehe [Was das Upgrade erhält](#36-was-das-upgrade-erhält-und-was-es-ersetzt) |
| Erster Start einer älteren Bridge-Datei | die Bridge übernimmt alte Werte und meldet das in Bridge Control; geschrieben wird erst beim nächsten Speichern |
| Deinstallation | Dateien und Startliste bleiben, siehe [Deinstallation](#9-deinstallation) |
| `--purge` / `-Purge` | löscht Konfiguration samt Startliste und Rohdatenaufzeichnungen (Linux zusätzlich die Dateien in `/var/lib/winlaufen-web` und das Dienstkonto); unter Linux nur die eigenen Dateien, siehe [Deinstallation](#9-deinstallation) |

### 9. Prüfung und Fehlerdiagnose

- Linux: `winlaufen-web --status`, siehe [Betriebszustand prüfen](#betriebszustand-prüfen).
  Er fragt die Dienste auf den Ports aus `bridge.properties` und
  `live-server.env` ab. Eine fehlende Konfigurationsdatei oder ein ungültiger
  Port ergibt Exitcode 2, mit Datei und Schlüssel. Zur WinLaufen-Quelle nennt
  er den Grund einer Störung und das Alter der letzten Daten. Windows hat noch
  kein Statuskommando.
- Bridge Control zeigt WinLaufen-Adresse, Zustand der Quelle mit Grund, Alter
  der letzten Daten, Wiederverbindungen und verworfenen Daten der letzten
  Minute, dazu Targets mit Zustand und Zeit der letzten Bestätigung, verwendete
  Zeitzone und Hinweise zur Übernahme älterer Dateien.
- Startfehler durch ungültige Werte (etwa ein zu kurzes Secret oder eine
  ungültige Channel-ID) stehen im Journal: `journalctl -u winlaufen-bridge -u
  winlaufen-live-server`.
- Linux: `sudo winlaufen-web --check [DATEI]` prüft die Konfiguration, ohne
  etwas zu ändern, siehe [Konfiguration prüfen](#konfiguration-prüfen).

## 6. Dienste

### 6.1 Linux — systemd

Betrieb über `systemd`. Je nach Rolle:

| Rolle | Units |
|---|---|
| All-in-One | `winlaufen-bridge.service`, `winlaufen-live-server.service` |
| Bridge only | `winlaufen-bridge.service` |
| Presentation Node | `winlaufen-live-server.service`; dazu die Vorlage `winlaufen-live-server@.service` für [weitere Instanzen](#mehrere-wettkämpfe-auf-einem-server) |

Die Dienste starten automatisch beim Boot (`WantedBy=multi-user.target`),
laufen unter dem eigenen Systembenutzer `winlaufen` ohne Login-Shell und ohne
Root-Rechte, und protokollieren in das Journal. Ein regulärer Stopp, bei dem
Java mit Status 143 endet, gilt dank `SuccessExitStatus=143` nicht als Fehler.
Abstürze mit anderem Exitcode startet systemd nach 5 Sekunden neu.

```sh
systemctl status winlaufen-bridge
systemctl restart winlaufen-live-server
journalctl -u winlaufen-bridge -f
```

Die Bridge schreibt Änderungen aus Bridge Control in
`/etc/winlaufen-web/bridge.properties` zurück; diese Datei gehört daher dem
Dienstkonto. Der Pfad wird der Bridge über die Systemproperty
`winlaufen.bridge.config` mitgegeben.

### 6.2 Windows — geplante Aufgaben

Bridge und Live Server laufen als **geplante Aufgaben (Scheduled Tasks)** mit
dem Trigger „Beim Systemstart" unter dem Konto `LocalSystem`:

| Aufgabe | Rolle |
|---|---|
| `WinLaufen Web Bridge` | All-in-One, Bridge only |
| `WinLaufen Web Live Server` | All-in-One, Presentation Node |

Diese Methode ist bewusst gewählt:

* vollständig in Windows enthalten, kein zusätzlicher Service-Wrapper mit
  eigener Lizenz- und Distributionsfrage,
* startet ohne angemeldeten Benutzer und ohne offenes Konsolenfenster
  (`javaw.exe`),
* über `Start-ScheduledTask` / `Stop-ScheduledTask` bzw. die Aufgabenplanung
  bedienbar,
* idempotent: eine erneute Installation ersetzt die Aufgabe, statt sie zu
  duplizieren.

```powershell
Get-ScheduledTask     -TaskName 'WinLaufen Web Bridge'
Get-ScheduledTaskInfo -TaskName 'WinLaufen Web Bridge'
Stop-ScheduledTask    -TaskName 'WinLaufen Web Bridge'
Start-ScheduledTask   -TaskName 'WinLaufen Web Bridge'
```

## 7. Ports, Netzwerkvertrag und Firewall

### 7.1 Netzwerkvertrag

| Quelle | Ziel | Protokoll/Port | Zweck |
|---|---|---|---|
| Bridge | WinLaufen-PC | TCP 4444 | WinLaufen Sprecher-PC-Protokoll |
| Viewer | Live Server | TCP 44440 | Web View / Public HTTP / API |
| Browser | Live Server | TCP 44441 | Live-Aktualisierung im Browser |
| Bridge | Live Server | TCP 44441 | Datenübertragung der Bridge |
| Admin | Bridge | TCP 44442 | Bridge Control |
| Reverse Proxy | Instanz des Live Servers | 127.0.0.1, TCP 44450/44451, 44460/44461 … | [weitere Wettkämpfe](#mehrere-wettkämpfe-auf-einem-server), nur lokal |

Welche Endpunkte auf welchem Port liegen — HTTP wie WebSocket —, steht
vollständig in der [Endpunktübersicht](MODULAR_ARCHITECTURE.md#endpunktübersicht).

Typische URLs:

- Live-Ergebnisse: `http://<live-server-ip>:44440/`, lokal `http://localhost:44440/`
- Bridge Control: `http://<bridge-ip>:44442/`, lokal `http://localhost:44442/`

Notebooks, Tablets und Smartphones im selben Netz rufen die Live-Ergebnisse über
die LAN-Adresse des Rechners auf, also `http://<live-server-ip>:44440/`.

44440/44441 müssen für Viewer im gewünschten LAN/WLAN erreichbar sein,
44442 für die vorgesehenen Administrationsgeräte. TCP 4444 ist die ausgehende
Verbindung der Bridge zum WinLaufen-PC. Der gemeinsame Port 44441 bleibt über
Pfade, Browser-Originprüfung und Ingest-Authentifizierung getrennt.

Vor dem Start prüft der Installer ausschließlich die Listenerports der gewählten
Rolle. Ein Konflikt nennt Port, Zweck und soweit ermittelbar Prozess/PID sowie
den systemd-Dienst; sind mehrere Ports belegt, werden **alle** in einem Lauf
gemeldet. Es wird kein Ersatzport gewählt. TCP 4444 wird nicht geprüft, weil die
Bridge sich dorthin ausgehend verbindet. Ports, die bereits der bestehenden
Sprecher-Web-Installation gehören, sind kein Konflikt — sie werden übernommen.

Ein Lauf mit `--staging-root` installiert in ein Testverzeichnis und startet
nichts; dort wird die Portprüfung des Rechners übersprungen, weil kein Dienst
entsteht, der einen Port binden könnte. Der Installer sagt das in seiner Ausgabe.
Für eine produktive Installation bleibt die Prüfung unverändert. `--check-ports`
erzwingt sie auch im Testmodus.

Auf Port 44441 schreiben nur freigegebene Bridges
([Bridge freigeben](#bridge-am-live-server-freigeben)). Ohne `wss://` ist die
Übertragung unverschlüsselt, siehe [Einsatzgrenzen](#einsatzgrenzen).

TCP 44442 ist der Administrationsport der Bridge. Ansehen kann Bridge Control
jeder, der den Port erreicht; jede Änderung verlangt eine Anmeldung
([Bridge Control: Anmeldung](#bridge-control-anmeldung)). Die Anmeldedaten gehen
über `http` unverschlüsselt; der Port sollte deshalb nur dort erreichbar sein,
wo der Betreiber das zulässt, nicht über eine Portweiterleitung ins Internet.
Die Control-API gibt Target-Schlüssel nicht aus.

### 7.2 Firewall unter Linux

Der Installer aktiviert weder UFW noch firewalld und ändert keine UFW-,
nftables- oder firewalld-Regeln. Er erkennt bekannte aktive lokale Firewalls
soweit möglich und gibt nur Hinweise aus. Je nach Rolle müssen lokale oder
externe Firewalls folgende Verbindungen für die vorgesehenen LAN-Clients
zulassen:

| Rolle | Eingehend | Ausgehend |
|---|---|---|
| All-in-One | TCP 44440, 44441, 44442 | TCP 4444 zum WinLaufen-PC |
| Bridge only | TCP 44442 | TCP 4444 zum WinLaufen-PC |
| Presentation Node | TCP 44440, 44441 | keine WinLaufen-Verbindung |

Ein lokal laufender Listener beweist nicht, dass eine lokale, externe,
Router-, VLAN- oder Cloud-Firewall die Verbindung aus dem LAN zulässt.

Läuft ein Presentation Node auf einer Cloud-VM, werden dieselben zwei Ports in
der Firewall des Anbieters freigegeben: TCP 44440 für die Web View und TCP 44441
für den Bridge-Ingest. **TCP 44442 wird dort nicht freigegeben**; Bridge Control
läuft auf der Bridge, nicht auf dem Node.

### 7.3 Windows Defender Firewall

**Netzwerkprofile.** Windows ordnet jedes verbundene Netz einem Profil zu:
„Privat“, „Öffentlich“, in Firmennetzen „Domäne“. Je Profil gelten andere
Firewallregeln. Ein neu verbundenes Netz gilt zunächst als öffentlich. Ob
Windows es später umstellt, hängt vom Netz ab: Am 02.12.2026 stellte Windows 11
das Netz eines Routers nach etwa einer Minute von selbst auf „Privat“ um
(beobachtet an einem Router, #134).

**Was der Installer einrichtet.** Nur die eingehenden TCP-Regeln, die zur Rolle
gehören:

| Port | Zweck | Profile | Zugelassene Gegenstelle |
|---|---|---|---|
| 44440 | Ergebnisanzeige (Web View) | Privat, Domäne | alle |
| 44440 | Ergebnisanzeige (Web View) | Öffentlich | nur lokales Subnetz |
| 44441 | Live-Verbindung der Ergebnisanzeige, Eingang der Bridge | Privat, Domäne | alle |
| 44441 | Live-Verbindung der Ergebnisanzeige, Eingang der Bridge | Öffentlich | nur lokales Subnetz |
| 44442 | Bridge Control | Privat, Domäne | alle |

Bridge only erhält nur TCP 44442, Presentation Node TCP 44440 und 44441,
All-in-One alle drei Ports. Bei einem Rollenwechsel entfernt der Installer die
Regeln und die Aufgabe, die nicht mehr zur Rolle gehören. Der Uninstaller
entfernt ausschließlich die von diesem Projekt selbst benannten Regeln.

**Warum auch „Öffentlich“.** Die Ergebnisanzeige soll im Netz des Veranstalters
erreichbar sein, ohne dass jemand Windows umstellt. Sie ist nur lesend und
ohnehin für alle im Netzwerk gedacht.

**Was geschützt bleibt.** Bridge Control ist im Profil „Öffentlich“ von anderen
Geräten nicht erreichbar. Die Freigabe der Ergebnisanzeige gilt dort nur für
Geräte im selben Subnetz; in einem fremden öffentlichen WLAN sind die
Ergebnisse für diese Geräte lesbar. Der Eingang der Bridge auf TCP 44441 nimmt
weiter nur Bridges an, die am Live Server freigegeben sind.

**Wer es enger will**, schaltet die beiden Regeln für „Öffentlich“ als
Administrator ab:

```powershell
Disable-NetFirewallRule -Name 'WinLaufenWeb-HTTP-44440-Public', 'WinLaufenWeb-WebSocket-44441-Public'
```

Der Installer legt seine Regeln bei jeder Einrichtung neu an. Nach einer
Aktualisierung sind die beiden Regeln deshalb wieder aktiv und müssen erneut
abgeschaltet werden.

### 7.4 Bridge Control über einen SSH-Tunnel

Unter Linux, vor allem ohne Bildschirm, wird Bridge Control im Browser eines
Administrationsrechners bedient: `http://<bridge-ip>:44442/`. Bridge Control
bindet im Standard auf `0.0.0.0` (`bridge.control.bind`), und der Installer
ändert keine Firewallregeln ([7.2](#72-firewall-unter-linux)). Ob TCP 44442
erreichbar ist, entscheiden deshalb Netzwerk und Firewall.

Ist der Linux-Rechner per SSH erreichbar, geht es auch über einen Tunnel; TCP
44442 muss dann im Netz nicht erreichbar sein. Am Administrationsrechner:

```bash
ssh -L 44442:127.0.0.1:44442 benutzer@bridge-ip
```

Solange die Verbindung steht, öffnet `http://localhost:44442/` im Browser des
Administrationsrechners Bridge Control. Ansehen und Speichern mit Anmeldung
funktionieren wie direkt. Ist Port 44442 am Administrationsrechner belegt,
einen anderen lokalen Port wählen, etwa `-L 54442:127.0.0.1:44442` und
`http://localhost:54442/`.

Bridge Control nicht ins öffentliche Internet freigeben, siehe
[Einsatzgrenzen](#bridge-control-auf-tcp-44442). Die Ergebnisanzeige ist davon
unabhängig.

## 8. Prüfung nach der Installation

Nach dem Start validiert der Installer die installierten Dienste, ihre
Stabilität, die eigenen Listener und die lokalen HTTP-Endpunkte. Erst wenn diese
lokale Installationsintegrität gegeben ist, folgt ein separater
Betriebsbereitschaftsbericht. `DISCONNECTED` oder `RETRY_WAIT` bei WinLaufen und
Output Targets sind dort Hinweise und führen nicht zu Exit-Code ungleich 0.
Unter Windows synchronisiert er davor noch die Firewallregeln.

Eigene Prüfung unter Linux:

```sh
systemctl status winlaufen-bridge winlaufen-live-server --no-pager
sudo ss -ltnp | grep -E ':(44440|44441|44442)\b'
```

Bei `bridge-only` ist nur 44442 zu erwarten, bei `presentation-node` nur 44440
und 44441.

Eigene Prüfung unter Windows in einer PowerShell:

```powershell
Get-ScheduledTask -TaskName 'WinLaufen Web*' | Select-Object TaskName, State
```

Beide Aufgaben (bei Bridge only nur die Bridge) sollten `Running` melden.

HTTP-Endpunkte prüfen; je Zeile wird eine Antwort ohne Fehler erwartet.
Bei Bridge only entfällt 44440, bei Presentation Node entfällt 44442:

```sh
curl -fsS http://localhost:44440/api/v1/state >/dev/null && echo "Live Server OK"
curl -fsS http://localhost:44442/api/v1/status >/dev/null && echo "Bridge Control OK"
```

Unter Windows ist `curl.exe` Bestandteil von Windows 11; dort dieselben Zeilen
mit `curl.exe` statt `curl` und ohne `>/dev/null && echo …` ausführen.

### Installierte Version prüfen

Die Fußzeile von Bridge Control (`http://localhost:44442/`) und der
Live-Ergebnisse (`http://localhost:44440/`) nennt die installierte Version,
etwa `Sprecher-Web · Version 0.6.1 · Build <commit>`. Nach einem Upgrade die
Seite neu laden. Unter Linux geht es auch im Terminal:

```sh
winlaufen-web --version
```

Das Kommando nennt die installierte Version, die Rolle, Herkunft und Zeitpunkt
der Installation sowie die Version der laufenden Dienste. Ein lokal gebauter
Stand trägt den Zusatz `(Entwicklungsstand)`, etwa
`v0.4.4-3-g6b8385e (Entwicklungsstand)`; ein Releasepaket zeigt nur `vX.Y.Z`.
Herkunft und Zeitpunkt kennt das Kommando ab Version 0.4.5;
für ältere Installationen steht dort `unbekannt`, bis zum nächsten Upgrade.
Ohne das Kommando (bis einschließlich 0.4.3):

```sh
curl -fsS http://localhost:44440/ | grep -o 'Version [0-9][0-9.]*'
```

Danach:

| Rolle | Nächster Schritt |
|---|---|
| All-in-One | Nichts, wenn WinLaufen lokal läuft. Sonst WinLaufen-Adresse in Bridge Control ändern. |
| Bridge only | WinLaufen-Adresse prüfen und mindestens ein Output Target eintragen. |
| Presentation Node | Diesen Node auf der gewünschten Bridge als Output Target eintragen: Bridge Control → Weiteren Live-Server verbinden → IP-Adresse eintragen. |

Der vollständige Bedienablauf — WinLaufen verbinden, Bridge Control einrichten,
Browseradressen, Statusanzeigen, Verhalten bei Ausfällen — steht im
[Bedienerhandbuch](BEDIENERHANDBUCH.md). Kurz zusammengefasst:

1. In WinLaufen oder WinSpringen **Abwicklung → Sprecher-PC… → Verbinden**
   wählen. Erst dann stellt das Programm die Schnittstelle bereit, bei WinLaufen
   auf TCP 4444; die Bridge verbindet
   sich von selbst dorthin. Solange das fehlt, meldet Bridge Control **Keine
   Verbindung** — ein erwarteter Betriebszustand, kein Installationsfehler.
2. Bridge Control unter `http://<bridge-ip>:44442/` öffnen und, falls WinLaufen
   auf einem anderen Rechner läuft, dessen Adresse eintragen.
3. Live-Ergebnisse unter `http://<live-server-ip>:44440/` prüfen.

Für einen zusätzlichen Live-Server im Internet siehe
[QUICKSTART_CLOUD.md](QUICKSTART_CLOUD.md).

### Betriebszustand prüfen

Unter Linux fasst ein Kommando den Zustand zusammen; es ändert nichts und
braucht kein `sudo`. Installationen bis einschließlich 0.4.4 erhalten es mit dem
nächsten Upgrade:

```sh
winlaufen-web --status
```

Es zeigt Version, Herkunft und Rolle, je Dienst Laufzustand, Autostart,
lokale HTTP-Erreichbarkeit und laufende Version, bei Rollen mit Bridge die
WinLaufen-Quelle, die Startliste und die Output Targets sowie die URLs für
Bridge Control, Web View und Output Target an den LAN- und WireGuard-Adressen
des Rechners. Ein nur lokal gebundener Dienst erscheint dort nicht.

| Exitcode | Bedeutung |
|---|---|
| 0 | kein technischer Fehler, auch bei bewusst gestopptem Dienst oder getrennter WinLaufen-Quelle |
| 1 | technischer Fehler: Dienst fehlgeschlagen oder in einer Neustartschleife, aktiver Dienst antwortet nicht per HTTP, Bridge-Status nicht lesbar |
| 2 | ungültiger Aufruf, fehlende Konfigurationsdatei oder ungültiger Port (nur erkennbar, wenn `/etc/winlaufen-web` lesbar ist, also mit `sudo`) |

### Konfiguration prüfen

```sh
sudo winlaufen-web --check                                # alle Dateien der installierten Rolle
sudo winlaufen-web --check /etc/winlaufen-web/bridge.properties
```

`--check` liest `bridge.properties` und `live-server.env` mit dem Code der
Dienste, ändert nichts und startet nichts. Es prüft Werte und Ports, die
Kontendatei von Bridge Control und die Freigabedatei des Live Servers und weist
auf Dateien hin, die für alle lokalen Konten zugänglich sind, sowie auf eine
Kontendatei, die nicht `0600` hat oder nicht dem Dienstkonto `winlaufen` gehört. Geheimwerte gibt es
nie aus. Nicht installierte Komponenten sind kein Fehler. Eine geänderte Datei
lässt sich vor dem Neustart des Dienstes prüfen.

| Exitcode | Bedeutung |
|---|---|
| 0 | Konfiguration gültig; Hinweise ändern daran nichts |
| 1 | technischer Fehler, etwa eine nicht lesbare Datei |
| 2 | ungültige Konfiguration oder ungültiger Aufruf, mit Datei und Schlüssel |

Unter Windows gibt es `--check` nicht.

### Protokollanzeige in Bridge Control

Im WinLaufen-Verbindungsstatus zeigt Bridge Control „Protokoll: Erkennung läuft“,
bis ein eindeutiges Telegramm eingetroffen ist. Danach steht dort „Protokoll:
Aktuell“ oder „Protokoll: Legacy“. Bei Legacy erscheint zusätzlich:
„Legacy-Protokoll erkannt – Update auf WinLaufen 18+ empfohlen.“
Die unterstützten Wettkampfdaten werden weiterhin verarbeitet. Die Anzeige
bezeichnet das Protokollformat, keine zuverlässig erkannte Versionsnummer.
Nach einem Verbindungsneuaufbau beginnt die Erkennung erneut.
Diese Diagnose bleibt in Bridge Control; die Live-Ergebnisseite und externe
Verbraucher erhalten sie nicht.

### Fehlerdiagnose

| Beobachtung | Prüfung und nächster Schritt |
|---|---|
| PowerShell findet den Installer nicht | Im Explorer den entpackten Ordner mit `installer`, `lib`, `runtime` öffnen und den Pfad wie in Abschnitt 1.2 erneut übernehmen. |
| `PSSecurityException` | Skriptausführung im selben Fenster wie in Abschnitt 1.2 freigeben. Erzwingt eine Organisationsrichtlinie die Sperre, muss die zuständige Administration helfen. |
| Fehlende Administratorrechte | Windows PowerShell ausdrücklich über „Als Administrator ausführen“ starten. |
| Ein Port ist belegt | Genannten Prozess/Dienst prüfen; keinen fremden Dienst ungeprüft beenden. Sprecher-Web wechselt nicht selbst auf andere Ports. |
| Dienste starten nicht | Unter Linux `journalctl -u winlaufen-bridge -u winlaufen-live-server` prüfen; unter Windows Aufgabenstatus aus Abschnitt 6.2 und Installerfehlermeldung prüfen. |
| Lokal erreichbar, aus dem WLAN nicht | Adressen, Routing und Firewall prüfen. Unter Windows ist die Ergebnisanzeige in jedem Netzwerkprofil aus dem lokalen Subnetz erreichbar, aus anderen Subnetzen nur bei Privat/Domäne ([Windows Defender Firewall](#73-windows-defender-firewall)). |
| Installation erfolgreich, Quelle oder Ziel nicht verbunden | Adresse in Bridge Control, WinLaufen-Sprecher-PC-Funktion und Netzwerkfreigaben prüfen; Bedienablauf im Handbuch. |

## 9. Deinstallation

Öffnen Sie das entpackte Releasepaket wie in Abschnitt 1 beschrieben. Unter
Windows benötigen Sie wieder eine PowerShell mit Administratorrechten und
die Freigabe der Skriptausführung. Wählen Sie jeweils **einen** der Befehle:
Ohne Löschoption bleiben Ihre Einstellungen und die Startliste erhalten,
mit `--purge` bzw. `-Purge` werden sie ebenfalls gelöscht.

Linux:

```sh
sudo ./installer/linux/uninstall.sh            # Dienste und Programmdateien
sudo ./installer/linux/uninstall.sh --purge    # zusätzlich Konfiguration
```

Ohne `--purge` bleiben `/etc/winlaufen-web` und `/var/lib/winlaufen-web`
erhalten, damit eine gepflegte WinLaufen-Adresse, die Target-Liste und die
importierte Startliste eine Neuinstallation überleben. `--purge` entfernt auch
`startlist.properties`; danach ist ein erneuter Import nötig. Ebenso entfernt
es die Rohdatenaufzeichnungen der Bridge unter `/var/lib/winlaufen-web/recordings`.

`--purge` löscht nur Dateien, die Sprecher-Web selbst anlegt: Konfiguration,
Freigabe- und Kontendatei, Startliste, die Liste wartender Bridges, gesicherte
defekte Kontendateien, Zwischendateien und die Rohdatenaufzeichnungen
(`winlaufen-*.bin`, `winlaufen-*.times`). Ein Verzeichnis fällt erst, wenn es
danach leer ist. Fremde Dateien, Unterverzeichnisse und symbolische Links bleiben
erhalten; die Ausgabe nennt sie mit „BEIBEHALTEN“. Ist eines der Verzeichnisse
selbst ein symbolischer Link, wird darin nichts gelöscht.

Mit dem Kommando `winlaufen-web` geht es ohne das entpackte Paket:

```sh
sudo winlaufen-web --uninstall            # Dienste und Programmdateien
sudo winlaufen-web --uninstall --purge    # zusätzlich Konfiguration
```

`sudo winlaufen-web --purge` allein bedeutet dasselbe wie `--uninstall --purge`.
Das Kommando wird dabei mit entfernt. Wer Konfiguration und Startliste später
doch noch löschen will, braucht dafür das Releasepaket.

Windows:

```powershell
.\installer\windows\Uninstall-WinLaufenWeb.ps1
.\installer\windows\Uninstall-WinLaufenWeb.ps1 -Purge
```

Wurde mit dem Setup-Assistenten installiert, geht es auch über **Einstellungen
→ Apps → Installierte Apps → Sprecher-Web → Deinstallieren**. Die
Deinstallation ruft dasselbe Skript auf und fragt, ob Konfiguration,
Startliste und Veranstaltungsdaten ebenfalls entfernt werden sollen
(Voreinstellung: nein). Ohne Oberfläche: `unins000.exe /VERYSILENT` im Ordner
`C:\Program Files\WinLaufen Web Setup`, mit `/PURGE=yes` samt Daten. Die
Setup-Dateien liegen bewusst getrennt von den Programmdateien.

Die Deinstallationsskripte liegen in beiden Installationswegen an derselben
Stelle: im entpackten Releasepaket unter `installer/` und im Checkout ebenso.

## 10. Was der Installer bewusst nicht tut

* Er fragt **keine** WinLaufen-IP, Target-IP, Hostnamen, URL, Domain oder
  WSS-Adresse ab.
* Er blockiert die Installation **nicht**, wenn der spätere WinLaufen-PC, die
  LAN-IP, der Presentation Node oder ein WAN-Ziel noch unbekannt sind.
* Er behandelt eine nicht erreichbare Quelle, ein nicht verbundenes Output
  Target oder einen noch nicht verbundenen lokalen All-in-One-Datenpfad nicht
  als lokalen Installationsfehler. Diese Zustände erscheinen im
  Betriebsbereitschaftsbericht als Hinweis oder Warnung.
* Er speichert erkannte lokale IP-Adressen **nicht** als dauerhafte
  Konfiguration.
* Er überträgt **keinen** Schlüssel zwischen Rechnern. Bei All-in-One gibt er
  die lokale Bridge am lokalen Live Server selbst frei; eine Bridge auf einem
  anderen Rechner gibt der Betreiber des Live Servers einmal frei
  ([Bridge freigeben](#bridge-am-live-server-freigeben)).

## 11. Installationsstatus

Der aktuelle Abnahmestand steht im [technischen Projektstatus](STATUS.md);
die manuellen Abnahmetests und ihre protokollierten Nachweise in
[SMOKE_TESTS.md](SMOKE_TESTS.md).

## Ergebnisadressen in Bridge Control

Im letzten Schritt von Bridge Control, „Live-Ergebnisse weitergeben“, stehen die Adressen, die
der Veranstalter an Sprecher und Zuschauer weitergibt (#126). Die Bridge ermittelt
sie selbst, unabhängig davon, wie Bridge Control geöffnet wurde:

1. **Für andere Geräte im Netzwerk:** `http://<IPv4>:44440/` für jede IPv4-Adresse
   eines aktiven Netzwerkadapters dieses Rechners, ohne Loopback und Link-Local.
   Erkennbar virtuelle Adapter fallen weg: unter Linux jeder Adapter ohne Gerät
   dahinter (wie bei `winlaufen-web --status`), unter Windows Adapter, deren Name
   etwa Hyper-V, VMware, VirtualBox, Docker oder WSL nennt. Bleibt so keine Adresse
   übrig, gelten alle übrigen. Bei mehreren Adaptern steht ihr Name dabei.
2. **Weiterer Live Server:** aus jedem aktivierten Ziel unter „Weitere
   Übertragung“. Ein Ziel mit `wss://<Host>/…` ergibt `https://<Host>/`; ein Ziel
   mit `ws://<IP>:44441/…` ergibt `http://<IP>:44440/`; bei einem anderen Port gibt
   es keine Adresse.
3. **Nur auf diesem Computer:** `http://localhost:44440/`.

Adressen dieses Rechners gibt es nur mit der lokalen Ergebnisanzeige (All-in-One)
und nur, wenn deren Ziel den vereinbarten Port 44441 verwendet. Eine Adresse gilt
als nutzbar, solange der Live Server dahinter verbunden ist.

Je Adresse für andere Geräte lassen sich die Adresse kopieren und der QR-Code
anzeigen, als Bild speichern und drucken; für `localhost` nicht, weil sie nur auf
diesem Rechner gilt. Den QR-Code erzeugt die Bridge selbst
([`GET /api/v1/qr`](MODULAR_ARCHITECTURE.md#get-apiv1qr)), mit dem eingebetteten
QR-Code-Generator von Project Nayuki (MIT-Lizenz, Vermerk in
`META-INF/LICENSE-qrcodegen.txt` der Bridge).

Bridge Control zeigt außerdem Hinweise zur Erreichbarkeit:

- keine Adresse für andere Geräte: Die Ergebnisse sind nur auf diesem Computer
  sichtbar;
- die lokale Ergebnisanzeige ist nicht verbunden.

Bridge Control ändert keine Firewallregeln. Was der Rechner nicht erkennen kann,
etwa ein WLAN, das Geräte voneinander trennt, nennt das
[Bedienerhandbuch](BEDIENERHANDBUCH.md#ergebnisse-bereitstellen).

## Weitere Übertragung in Bridge Control

Der Abschnitt **Weitere Übertragung** in Bridge Control ist nur nötig, wenn die
Bridge zusätzlich einen weiteren Live Server beliefern soll, etwa einen
gemieteten Server im Internet ([Cloud-Kurzanleitung](QUICKSTART_CLOUD.md)). Bei
All-in-One trägt der Installer den lokalen Live Server selbst ein.

1. **Weiteren Live-Server verbinden** anklicken.
2. Im Normalfall ausschließlich die **IP-Adresse** des Live Servers eintragen,
   ohne `http://` und ohne `:44441`; mit Port schlägt das Speichern fehl.
3. **Speichern** oder **Übertragungsziele speichern**.

Alles Weitere setzt Sprecher-Web selbst, auch einen eigenen Schlüssel der
Bridge für dieses Ziel. Bei einer IP-Adresse wird unverschlüsselt übertragen;
ein Hostname wird verschlüsselt über `wss://` verbunden
([HTTPS über einen Reverse Proxy](#https-über-einen-reverse-proxy)). Danach steht
am Ziel **Wartet auf Freigabe am Live Server** und eine **Kennung**, zum
Beispiel `2E58-2088`; der Betreiber des Live Servers gibt die Bridge einmal frei
([Bridge am Live Server freigeben](#bridge-am-live-server-freigeben)). Kurz
darauf steht am Ziel **Verbunden**.

Unter **Erweiterte Einstellungen** liegen die technischen Felder (ID, Typ,
Endpoint, Channel, Verbindungsschlüssel). Im Normalfall bleiben sie unberührt.

**Übertragungsziele speichern** speichert nur die Ziele; WinLaufen-Quelle und
öffentliche Darstellung bleiben unverändert. Ein Ziel zeigt **Nicht
gespeichert**, solange es nur im Formular steht oder geändert wurde.
**Gespeichert · Noch kein Status** bedeutet: gespeichert, aber noch kein
Laufzeitstatus. Ziele und importierte Startliste arbeiten unabhängig davon, ob
eine WinLaufen-Adresse eingetragen ist; die Startliste wird auch an später
hinzugefügte Ziele übertragen.

Meldet ein Ziel „Am Live Server schreibt bereits eine andere Bridge in diesen
Kanal“: Ein Live Server nimmt nur eine Bridge zugleich an. Die andere Bridge
trennen oder deren Ziel abschalten; diese Bridge verbindet sich dann innerhalb
von etwa 10 Sekunden selbst. Ist die andere Verbindung ohne Abmeldung
weggefallen (Netz weg), gibt der Live Server sie nach etwa 10 bis 20 Sekunden
frei.

## Bridge am Live Server freigeben

Ein Live Server nimmt Daten nur von Bridges an, die einmal freigegeben wurden
(#14). Ob er im LAN oder im Internet steht, spielt dafür keine Rolle; das
entscheidet der Betreiber.

* **All-in-One:** Der Installer gibt die Bridge auf demselben Rechner selbst
  frei. Es ist nichts zu tun.
* **Bridge und Live Server auf getrennten Rechnern:** Die Bridge erzeugt für das
  Ziel einen eigenen Schlüssel, sobald es in Bridge Control angelegt ist.
  Bridge Control zeigt am Ziel „Wartet auf Freigabe am Live Server“ und die
  **Kennung**, zum Beispiel `2E58-2088`. Auf dem Live-Server-Rechner:

  ```bash
  sudo winlaufen-web --status              # zeigt wartende Bridges mit Kennung und Namen
  sudo winlaufen-web --approve 2E58-2088   # nach Vergleich mit der Kennung in Bridge Control
  ```

  Danach verbindet sich die Bridge nach höchstens etwa zehn Sekunden. Die
  Freigabe übersteht Neustarts und Upgrades beider Seiten. Eine neu
  installierte Bridge hat einen neuen Schlüssel und braucht eine neue Freigabe.
* **Entziehen:** `sudo winlaufen-web --revoke <Kennung>`. Eine bestehende
  Verbindung endet innerhalb weniger Sekunden; Web View, Read API und
  Browser-WebSocket laufen weiter.

Die Kennung wird aus dem Hash des Schlüssels gebildet und ist kein Geheimnis.
Sie lässt prüfen, dass die wartende Anfrage wirklich von dieser Bridge kommt;
den Namen einer wartenden Anfrage nennt der Absender selbst. Gespeichert wird
am Live Server nur der Hash. Wartende Anfragen verfallen nach 24 Stunden,
höchstens zehn werden gemerkt.

Unter Windows kennt das Kommando `winlaufen-web` kein `--approve`. Ein Live
Server unter Windows entsteht mit All-in-One oder Presentation Node; bei All-in-One koppelt er seine lokale Bridge
selbst. Eine Bridge von einem anderen Rechner gibt man in einer PowerShell als
Administrator frei; der Installer nennt den Aufruf bei Presentation Node am Ende:

```powershell
& "C:\Program Files\WinLaufen Web\runtime\bin\java.exe" `
  "-Dwinlaufen.live.config=C:\ProgramData\WinLaufen Web\live-server.properties" `
  -jar "C:\Program Files\WinLaufen Web\lib\winlaufen-web-live-server.jar" --approve 2E58-2088
```

`--list` zeigt freigegebene und wartende Bridges, `--revoke` entzieht eine
Freigabe.

**Upgrade einer bestehenden Installation:** Der frühere, öffentlich bekannte
Standardschlüssel wird nicht mehr angenommen (#34). Bei All-in-One ersetzt der
Installer ihn und gibt die lokale Bridge frei. Eine Bridge auf einem anderen
Rechner erzeugt beim ersten Start nach dem Upgrade einen eigenen Schlüssel und
wartet dann, bis sie einmal freigegeben ist; bis dahin überträgt sie nichts.
Ein eigener, von Hand gesetzter Schlüssel (`WINLAUFEN_LIVE_SECRET`) bleibt
gültig.

## Bridge Control: Anmeldung

Bridge Control verlangt für jede Änderung Benutzer und Passwort (#56, Standard
„Lokale Benutzerkonten“ der Produktfamilie). Ansehen bleibt ohne Anmeldung; die
Oberfläche zeigt keine Schlüssel. Der Browser fragt beim ersten Speichern einmal
nach den Anmeldedaten (HTTP Basic).

* **Erstes Konto:** Der Installer legt `admin` mit einem Zufallspasswort von
  mindestens 16 Zeichen an und zeigt es am Ende der Installation **einmal** an,
  als eingerahmten letzten Block „BITTE NOTIEREN: Anmeldung an Bridge Control“;
  der Setup-Assistent unter Windows auf einer eigenen Seite.
  Ein Upgrade behält vorhandene Konten; fehlt noch keines, legt es ebenso eines
  an und zeigt das Passwort.
* **Passwort im Browser ändern** (#98): In Bridge Control unter „Passwort
  ändern“ mit dem bisherigen und zweimal dem neuen Passwort. Das geht nur
  angemeldet und nur für das eigene Konto, mit denselben Längengrenzen wie unten;
  es wirkt ohne Neustart. Ein vergessenes Passwort lässt sich so nicht
  zurücksetzen.
* **Passwort setzen oder vergessen:**

  ```bash
  sudo winlaufen-web --reset-admin-password            # für admin
  sudo winlaufen-web --reset-admin-password sprecher   # legt ein weiteres Konto an
  ```

  Das Passwort wird verdeckt und zweimal eingegeben, nie als Argument. Ohne
  Terminal ändert der Befehl nichts. Er wirkt ohne Neustart. Eine defekte
  Kontendatei sichert er vorher als `bridge-control-users.defekt-<Zeitpunkt>`;
  gültige Konten bleiben, nicht übernommene Zeilen nennt er.

  Unter Windows nach einer Installation mit dem Setup-Assistenten: im
  Startmenü **Sprecher-Web – Passwort ändern**, oder in
  einem Terminal als Administrator:

  ```powershell
  winlaufen-web --reset-admin-password
  winlaufen-web --reset-admin-password sprecher
  ```

  Nach einer Installation aus dem ZIP-Paket in einer PowerShell als Administrator:

  ```powershell
  & "C:\Program Files\WinLaufen Web\runtime\bin\java.exe" `
    "-Dwinlaufen.bridge.config=C:\ProgramData\WinLaufen Web\bridge.properties" `
    -jar "C:\Program Files\WinLaufen Web\lib\winlaufen-web-bridge.jar" --reset-admin-password
  ```
* **Passwortlänge:** für neue Passwörter 5 bis 1024 Zeichen. Abweichend in
  `bridge.properties`: `auth.password_min_length` und `auth.password_max_length`
  (1 ≤ Minimum ≤ Maximum ≤ 1024). Ein ungültiger Wert stoppt nichts; es gelten
  die Standardwerte, und der Befehl nennt sie. Unter 12 Zeichen gibt es einen
  Hinweis, keine Sperre.
* **Ohne gültiges Konto** ist Speichern gesperrt (HTTP 503 mit dem Befehl zum
  Zurücksetzen). WinLaufen-Quelle, Übertragung zum Live Server, Web View und
  Read API laufen unverändert weiter. `winlaufen-web --status` zeigt den
  Zustand der Anmeldung.

Die Kontendatei `bridge-control-users` liegt neben `bridge.properties` und
enthält je Zeile Benutzer und gesalzenen Hash (PBKDF2-HMAC-SHA-256, 600 000
Durchläufe), nie ein Passwort.

## HTTPS über einen Reverse Proxy

Der Live Server spricht selbst kein TLS. Für `https://` und `wss://` steht ein
vorhandener Reverse Proxy mit Zertifikat davor, etwa Caddy mit automatischem
Zertifikat oder nginx (#14). Ob das nötig ist, entscheidet der Betreiber.

**Wege durch den Proxy** (ein Hostname, Port 443):

| Pfad | Ziel | Art |
|---|---|---|
| `/live/v1` | `127.0.0.1:44441` | WebSocket, Browser |
| `/bridge/` | `127.0.0.1:44441` | WebSocket, Bridge-Ingest |
| `/api/v1/events` | `127.0.0.1:44440` | HTTP, Ereignisstrom für externe Consumer, ohne Pufferung |
| alles andere | `127.0.0.1:44440` | HTTP: Web View und Read API |

Bridge Control (44442) gehört nicht hinter den Proxy.

**Wichtig:**
- Der Proxy reicht den `Host` der Anfrage unverändert weiter. Der Live Server
  vergleicht ihn beim Browser-WebSocket mit dem `Origin`; nginx setzt ihn
  ohne `proxy_set_header Host $host;` auf die interne Adresse, und Browser
  werden abgewiesen.
- WebSocket-Upgrade weiterleiten und lange Verbindungen zulassen.
- Den Ereignisstrom `/api/v1/events` weder puffern noch komprimieren, sonst
  kommen Ereignisse verspätet oder gesammelt an
  ([API](API.md#get-apiv1events)). Der Live Server sendet dafür
  `X-Accel-Buffering: no`; der eigene `location`-Block unten macht es
  ausdrücklich.
- Damit die internen Ports nicht am Proxy vorbei erreichbar sind, den Live
  Server nur lokal binden: in `/etc/winlaufen-web/live-server.env`
  `WINLAUFEN_LIVE_HTTP_BIND=127.0.0.1` und `WINLAUFEN_LIVE_WS_BIND=127.0.0.1`,
  dann `sudo systemctl restart winlaufen-live-server`. In der Firewall nur 443
  (und für das Zertifikat gegebenenfalls 80) freigeben.

**Web View:** unter `https://<hostname>/`. Über `https` verbindet die Seite
ihren WebSocket über dieselbe Adresse (`wss://<hostname>/live/v1`), nicht über
44441.

**Bridge:** in Bridge Control unter „Weiteren Live-Server verbinden“ den
Hostnamen eintragen, etwa `ergebnisse.example.org`. Daraus entsteht
`wss://ergebnisse.example.org/bridge/v1/channels/local`. Danach die Bridge am
Live Server einmal freigeben ([Bridge freigeben](#bridge-am-live-server-freigeben)).
Die Bridge prüft Zertifikat und Hostnamen und fällt nie auf `ws://` zurück; ein
Fehler steht am Ziel, zum Beispiel `PKIX path building failed` für ein nicht
vertrauenswürdiges Zertifikat oder `No subject alternative names matching` für
einen Namen, der nicht zum Zertifikat passt. Die mitgelieferte Java-Laufzeit
vertraut den üblichen öffentlichen Zertifizierungsstellen.

**nginx** (geprüft am 29.11.2026 mit nginx und einem Testzertifikat: Web View,
Read API, Browser-WebSocket und Bridge über `wss`; der Block für
`/api/v1/events` am selben Tag mit nginx 1.24 ohne TLS: Die Ereignisse kamen
ungepuffert an):

```nginx
map $http_upgrade $connection_upgrade { default upgrade; '' close; }

server {
    listen 443 ssl;
    server_name ergebnisse.example.org;
    ssl_certificate     /etc/letsencrypt/live/ergebnisse.example.org/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/ergebnisse.example.org/privkey.pem;

    location /live/v1 {
        proxy_pass http://127.0.0.1:44441;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;
        proxy_set_header Host $host;
        proxy_read_timeout 1h;
    }
    location /bridge/ {
        proxy_pass http://127.0.0.1:44441;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;
        proxy_set_header Host $host;
        proxy_read_timeout 1h;
    }
    location /api/v1/events {
        proxy_pass http://127.0.0.1:44440;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header Connection "";
        proxy_buffering off;
        gzip off;
        proxy_read_timeout 1h;
    }
    location / {
        proxy_pass http://127.0.0.1:44440;
        proxy_set_header Host $host;
    }
}
```

**Caddy** (nach der Caddy-Dokumentation; hier nicht geprüft, weil Caddy auf dem
Entwicklungsrechner fehlt). Caddy holt das Zertifikat selbst, reicht den Host
weiter und leitet WebSocket-Verbindungen ohne weitere Angabe durch:

```caddy
ergebnisse.example.org {
    @websocket path /live/v1 /bridge/*
    reverse_proxy @websocket 127.0.0.1:44441
    reverse_proxy 127.0.0.1:44440
}
```

## Mehrere Wettkämpfe auf einem Server

Laufen auf einem Server mehrere Wettkämpfe gleichzeitig, bekommt jeder einen
eigenen Live Server, eine **Instanz** (#15). Jede Instanz hat eigene Ports,
eine eigene Freigabeliste und einen eigenen veröffentlichten Stand; was eine
Bridge an eine Instanz schickt, erscheint in keiner anderen. Der bisherige Live
Server (44440/44441, Channel `local`) bleibt unverändert daneben bestehen.

Nur unter Linux in der Rolle [Presentation Node](#presentation-node). Unter
Windows und bei All-in-One gibt es einen Live Server.

**Einrichten:**

```sh
sudo winlaufen-web --add-instance oberhof-2026
```

- Der Name ist zugleich die Channel-ID: Kleinbuchstaben, Ziffern und `-`,
  höchstens 63 Zeichen, nicht mit `-` beginnend. `local` gehört dem bisherigen
  Live Server.
- Dienst: `winlaufen-live-server@oberhof-2026.service`, gestartet und mit
  Autostart. Er entsteht aus der Vorlage `winlaufen-live-server@.service`, die
  der Installer in dieser Rolle anlegt und beim Upgrade erneuert.
- Ports: das erste freie Paar aus 44450/44451, 44460/44461 und so weiter. Frei
  heißt: in keiner Konfiguration dieses Rechners eingetragen und nicht belegt.
  Die Ports stehen danach in der Konfiguration der Instanz und lassen sich dort
  ändern; danach `sudo systemctl restart winlaufen-live-server@oberhof-2026`.
- Die Instanz hört nur auf `127.0.0.1`. Erreichbar ist sie über den
  [Reverse Proxy](#https-über-einen-reverse-proxy) mit **einer eigenen
  Subdomain je Wettkampf**, etwa `oberhof-2026.example.org`, mit denselben
  Wegen wie dort beschrieben, nur mit den Ports der Instanz. Ein Pfadpräfix je
  Wettkampf statt einer Subdomain geht nicht, weil die Web-Ansicht absolute
  Pfade verwendet.

| Datei | Inhalt |
|---|---|
| `/etc/winlaufen-web/instances/<name>/live-server.env` | Bindung und Ports der Instanz |
| `/etc/winlaufen-web/instances/<name>/live-server-bridges` | Bridges, die an diese Instanz schreiben dürfen |
| `/var/lib/winlaufen-web/instances/<name>/live-server-pending` | wartende Bridges, schreibt die Instanz selbst |

**Bridge verbinden:** In Bridge Control unter „Weiteren Live-Server verbinden“
die Subdomain und als Channel den Namen der Instanz eintragen. Daraus entsteht
`wss://oberhof-2026.example.org/bridge/v1/channels/oberhof-2026`. Freigegeben
wird an der Instanz:

```sh
sudo winlaufen-web --status                                    # zeigt wartende Bridges je Instanz
sudo winlaufen-web --approve 2E58-2088 --instance oberhof-2026
sudo winlaufen-web --revoke 2E58-2088 --instance oberhof-2026
```

**Eine Bridge je Instanz:** Solange eine Bridge an eine Instanz schreibt, weist
die Instanz jede weitere ab
([Bridge-Ingest](MODULAR_ARCHITECTURE.md#bridge-ingest)).

**Neuer Wettkampf:** eine neue Instanz einrichten oder die vorhandene neu
starten. Der veröffentlichte Stand liegt nur im Speicher; nach einem Neustart
ist die Instanz leer, bis die Bridge sendet. Schreibt dieselbe Bridge weiter,
sendet sie ihren bisherigen Stand erneut; dann trennt **Neuer Wettkampf …** in
Bridge Control die Wettkämpfe
([Bedienerhandbuch](BEDIENERHANDBUCH.md#mehrere-wettkämpfe-nacheinander)).

**Prüfen:** `winlaufen-web --status` nennt je Instanz Dienst, Ports, Bindung
und Freigaben. `sudo winlaufen-web --check` prüft jede Instanz und meldet einen
Port, der auf diesem Rechner doppelt vergeben ist (Rückgabe 2).

**Upgrade:** Laufende Instanzen werden nach dem Upgrade neu gestartet,
gestoppte bleiben gestoppt. Startet eine Instanz danach nicht, meldet das
Upgrade das; zurückgerollt wird deswegen nichts.

**Entfernen:**

```sh
sudo winlaufen-web --remove-instance oberhof-2026
```

Beendet den Dienst und entfernt Konfiguration, Freigaben und Zustand der
Instanz. Fremde Dateien in ihren Verzeichnissen bleiben und werden genannt.
`--uninstall` beendet alle Instanzen; `--purge` entfernt auch ihre Dateien. Ein
Rollenwechsel weg von Presentation Node beendet die Instanzen und behält ihre
Konfiguration.

## Einsatzgrenzen

Ob ein Live Server im LAN, über VPN oder im Internet erreichbar ist,
entscheidet der Betreiber; Sprecher-Web behandelt alle gleich. Für den
Datenschutz ist der Betreiber verantwortlich. Diese Fakten braucht er dafür:

### Bridge Control auf TCP 44442

Jede Änderung — WinLaufen-Quelle, Output Targets, öffentliche Darstellung,
Startlistenimport, neuer Wettkampf — verlangt eine Anmeldung
([Bridge Control: Anmeldung](#bridge-control-anmeldung)). Ansehen kann die
Einrichtung jeder, der den Port erreicht; Target-Schlüssel gibt die Control-API
nicht aus. Die Anmeldung läuft über HTTP Basic und damit über `http`
unverschlüsselt: Wer mitliest, kann Benutzer und Passwort übernehmen. Port 44442
sollte deshalb nur dort erreichbar sein, wo der Betreiber das zulässt; nicht
über eine Portweiterleitung ins Internet. Aus der Ferne geht es über einen
[SSH-Tunnel](#74-bridge-control-über-einen-ssh-tunnel).

### Web View und Read API sind ohne Anmeldung lesbar

Die Read API auf TCP 44440 ist **read-only** — niemand kann darüber etwas
ändern. Lesen kann sie jeder, der den Port erreicht, ebenso Web View und
Browser-WebSocket. Sie liefert die importierte Startliste vollständig: Vorname,
Nachname, Jahrgang, Verein, Verband, Nation, Startnummer, Klasse, Startzeit und
Strecke, dazu alle Ergebnistabellen. Aus einer importierten Wettkampfdatei
kommen die Ausschreibungsdaten vollständig hinzu, auch die Namen aus Kampfgericht
und Jury; Logos nur als Dateiname (#158). Die Anzeigeeinstellungen in Bridge
Control blenden Spalten nur in der Web View aus; sie beschränken nicht, was die
Schnittstellen ausliefern. Was veröffentlicht werden darf, entscheidet der
Betreiber, etwa durch die Auswahl der importierten Daten oder durch die
Erreichbarkeit des Ports.

### Unverschlüsselte Übertragung

Mit `ws://` gehen Daten und der Schlüssel der Bridge unverschlüsselt über das
Netz. Wer mitliest, kann den Schlüssel übernehmen und damit Daten einspeisen.
Bridge Control und `winlaufen-web --status` weisen darauf dauerhaft hin.
Verschlüsselt wird mit `wss://` über einen vorhandenen Reverse Proxy mit
Zertifikat ([HTTPS über einen Reverse Proxy](#https-über-einen-reverse-proxy)).

### Freigegebene Bridges schreiben

Eine freigegebene Bridge kann den kompletten veröffentlichten Stand ersetzen:
Wettkampfstruktur, Uhrzeit, Ergebnisse, Nachrichten. Freigeben sollte der
Betreiber deshalb nur, nachdem er die Kennung mit Bridge Control verglichen
hat. Eine Freigabe lässt sich jederzeit entziehen.
