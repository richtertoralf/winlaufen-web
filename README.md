# Sprecher-Web

[![Version](https://img.shields.io/badge/version-0.6.2-blue)](pom.xml)
[![Lizenz](https://img.shields.io/badge/Lizenz-AGPL--3.0-blue)](LICENSE)

**Live-Ergebnisse aus WinLaufen und WinSpringen auf Notebook, Tablet und
Smartphone – kostenlos und ohne App.**

Sprecher-Web ist eine kostenlose, unabhängige Ergänzung zu den
Wettkampfprogrammen [WinLaufen](http://www.winlaufen.de) und WinSpringen/NK. Es
liest mit, was diese Programme über ihre Sprecher-PC-Schnittstelle ohnehin
bereitstellen, und zeigt Zieleinläufe, Sprünge und Ergebnisse im Browser.
Zeitnahme, Wertung und Ergebnislisten bleiben im gewohnten Programm; Sprecher-Web
berechnet nichts selbst.

**Download:** [Windows 11 – Setup-Assistent 0.6.2](https://github.com/richtertoralf/winlaufen-web/releases/download/v0.6.2/winlaufen-web-0.6.2-windows-x64-setup.exe)
· Einrichtung Schritt für Schritt: **[Kurzanleitung](docs/KURZANLEITUNG.md)**
· [Linux und weitere Pakete](#download)

**Status:**
>Teststand WinSpringen/NK: Die Übernahme und Anzeige der Live-Ergebnisse wurde erfolgreich mit der Demoversion von WinSpringen getestet. Da die verfügbare Demoversion das Speichern von Wettkampfdateien und den Export von Startlisten nicht ermöglicht, konnte deren Import in Sprecher-Web bisher nicht umgesetzt und geprüft werden. Dafür benötigen wir geeignete Testdateien aus der Vollversion oder einen entsprechenden Testzugang. Teamspringen und Teamwettkämpfe der Nordischen Kombination stehen ebenfalls noch zur Prüfung aus.


<img src="docs/images/sprecher-web-geraete.png" alt="Die Ergebnisanzeige von Sprecher-Web 0.6.2: auf einem Großbildschirm Skispringen aus WinSpringen mit ausgeblendeten Bedienelementen, auf dem Notebook Skilanglauf (Verfolgung) und auf dem Tablet Biathlon aus WinLaufen" width="100%">

*Sprecher-Web 0.6.2 mit Browser-Zoom für den jeweiligen Leseabstand:
Großbildschirm für Zuschauer (65 Zoll, 4K, Bedienelemente ausgeblendet,
lesbar bis etwa 3 m) mit Skispringen aus WinSpringen, Notebook (15,6 Zoll,
Zoom 150 %) mit Skilanglauf und Tablet (Zoom 125 %) mit Biathlon aus
WinLaufen. Testwettkämpfe mit erfundenen Namen.*

## Wem hilft es?

- **Stadionsprecher:** aktuelle Zieleinläufe, Sprünge und Ergebnistabellen auf
  dem eigenen Notebook oder Tablet, unabhängig vom Zeitnahme-PC; bei WinLaufen
  auch die laufende Wettkampfzeit.
- **Zuschauer, Trainer und Sportler:** Ergebnisse und Startlisten nach Klassen
  im Browser des Smartphones. Sie brauchen nur die Adresse oder den QR-Code des
  Aushangs, keine App und keine Anmeldung.
- **Zeitnehmer:** WinLaufen und WinSpringen bleiben, wie sie sind. Sprecher-Web
  liest nur mit und wird im Programm mit einem Menüpunkt freigegeben. Ein
  vorhandener Sprecher-PC kann gleichzeitig verbunden bleiben.
- **Vereine und Veranstalter:** Vor Ort ist kein Internet nötig; alles läuft im
  Netz der Veranstaltung. Startliste aus WinLaufen importieren, festlegen, welche
  Angaben die Zuschauer sehen, die Ergebnisadresse als Link oder ausgedruckten
  QR-Code weitergeben. Auf Wunsch erscheinen die Ergebnisse zusätzlich über
  einen Server im Internet.
- **Livestream und Grafik:** Ergebnisse, Zieleinläufe, Startliste und, wenn die
  Quelle sie liefert, die Wettkampfzeit stehen über eine Datenschnittstelle
  bereit. Eigene Grafik- und Overlay-Systeme machen daraus Einblendungen.
  Einstieg: [Daten für eigene Grafiken](docs/API.md#überblick).

## Was zeigt Sprecher-Web?

Die Ergebnisanzeige hat drei Ansichten: **Startliste**, **LIVE** mit dem
jüngsten Einlauf oder Sprung und **Ergebnisse** je Klasse. Angezeigt wird, was
das Programm über die Sprecher-PC-Schnittstelle liefert. Die Schriftgröße stellt
jeder mit dem Zoom seines Browsers ein; für einen Bildschirm für Zuschauer
lassen sich die Bedienelemente mit einem Klick ausblenden
([Bedienerhandbuch](docs/BEDIENERHANDBUCH.md#vom-sprecher-pc-zu-sprecher-web)).

| | WinLaufen | WinSpringen/NK |
|---|---|---|
| Wettkämpfe | Laufwettkämpfe, Langlauf (Einzel-, Massen- und Jagdstart, Staffel, Sprint, Techniksprint mit Heats) und Biathlon mit der Spalte „Schießen“ | Sprungwettkampf mit Durchgängen, Weiten, Total, km/h, Wind und Luke; der Langlauf der Nordischen Kombination als eigener Wettkampf |
| Durchgänge und Heats | Auswahl von Heat, Staffelläufer oder Zeitnahme; beim DSV-Sprint Prolog und Heats je Gruppe | Auswahl des Durchgangs |
| Startliste | Import der Wettkampfdatei oder des Startlisten-Exports | noch nicht |
| Wettkampfzeit | wenn WinLaufen die Uhrzeit sendet (Einstellung „PC-Zeit einblenden“) | WinSpringen sendet keine |

Grenzen der Datenquelle: Die Finalläufe des KO-Sprints und die Aufstellung
einer DSV-Sprint-Gruppe vor ihrem Start kommen nicht über die Schnittstelle.
Teamspringen und der Teamwettkampf der Nordischen Kombination sind noch nicht
geprüft. Was das Programm nicht liefert, etwa Haltungsnoten oder Punkte je
Sprung, zeigt Sprecher-Web nicht.

## Was braucht der Verein?

- **WinLaufen oder WinSpringen/NK** auf dem Zeitnahme-PC, wie bisher, mit der
  Sprecher-PC-Schnittstelle; geprüft mit mehreren Versionen von WinLaufen,
  zuletzt 21.0, und der aktuellen Demoversion von WinSpringen.
- **Einen Rechner für Sprecher-Web** mit Windows 11 oder Linux: für den
  Einstieg den Zeitnahme-PC selbst, für den regelmäßigen Wettkampfbetrieb einen
  eigenen Rechner im selben Netzwerk.
- **Ein Netzwerk** (LAN oder WLAN), über das Sprecher und Zuschauer die
  Ergebnisadresse erreichen.

## So kommen Sie zum ersten Ergebnis

1. **Einmal installieren:** unter Windows mit dem Setup-Assistenten.
2. **Im Wettkampfprogramm freigeben:** in WinLaufen oder WinSpringen den
   Wettkampf öffnen und **Abwicklung → Sprecher-PC… → Verbinden** wählen.
3. **Ergebnisse ansehen:** Läuft Sprecher-Web auf einem eigenen Rechner,
   tragen Sie dort einmal die Adresse des Zeitnahme-PCs ein. Die Ergebnisse
   erscheinen mit der nächsten Zeitnahme im Browser.

Bei jedem weiteren Wettkampf sind es nur noch wenige Handgriffe. Schritt für
Schritt mit Bildern, auch zu Aktualisierung, Passwort und Deinstallation:
**[Kurzanleitung](docs/KURZANLEITUNG.md)**. Den Wettkampftag beschreibt das
**[Bedienerhandbuch](docs/BEDIENERHANDBUCH.md)**.

## Typische Einsätze

- **Einstieg auf dem Zeitnahme-PC:** Sprecher-Web läuft neben WinLaufen oder
  WinSpringen auf demselben Rechner; in Sprecher-Web ist nichts einzutragen.
- **Eigener Rechner im selben Netzwerk**, die Empfehlung für den regelmäßigen
  Wettkampfbetrieb: Der Zeitnahme-PC bleibt unberührt, der Sprecher arbeitet
  unabhängig von der Zeitnahme.
- **Zusätzlich im Internet:** Ein für den Wettkampftag gemieteter Server zeigt
  die Ergebnisse auch außerhalb des Veranstaltungsnetzes. Das ist etwas für
  technisch versierte Anwender ([Cloud-Kurzanleitung](docs/QUICKSTART_CLOUD.md)).

## Download

- **Windows 11:** [Setup-Assistent herunterladen](https://github.com/richtertoralf/winlaufen-web/releases/download/v0.6.2/winlaufen-web-0.6.2-windows-x64-setup.exe),
  Installation nach der [Kurzanleitung](docs/KURZANLEITUNG.md).
- **Linux** (64-Bit-PC mit Intel- oder AMD-Prozessor):
  [Paket herunterladen](https://github.com/richtertoralf/winlaufen-web/releases/download/v0.6.2/winlaufen-web-0.6.2-linux-amd64.tar.gz),
  Installation nach der [Installationsanleitung](docs/INSTALLATION.md#11-linux).

Die nötige Java-Umgebung ist enthalten. Alle Versionen und Prüfsummen stehen auf
der [Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases).
Dateien, Repository und Installationsordner heißen technisch `winlaufen-web`
bzw. „WinLaufen Web“; sichtbar heißt das Programm Sprecher-Web.

## Datenschutz und Sicherheit

Sprecher-Web ist für Vereins- und Veranstaltungsnetze gedacht. Die
Ergebnisanzeige ist für alle im Netzwerk ohne Anmeldung lesbar, auch die
importierte Startliste mit Namen und Vereinen. Einstellungen ändert nur, wer das
Passwort kennt. Was öffentlich wird, entscheidet der Veranstalter; worauf er
achten muss, steht im
[Bedienerhandbuch](docs/BEDIENERHANDBUCH.md#was-öffentlich-lesbar-ist).

Unter Windows gibt das Setup die Ergebnisanzeige für Geräte im selben Netzwerk
frei, auch wenn Windows das Netzwerk als öffentlich einstuft. Bridge Control
bleibt dort für andere Geräte gesperrt
([Einzelheiten](docs/INSTALLATION.md#73-windows-defender-firewall)).

Um eine neuere Version anzuzeigen, fragt Sprecher-Web bei GitHub nach dem
neuesten Release dieses Projekts, beim ersten Öffnen von Bridge Control und
danach alle sechs Stunden. Dabei geht nur die übliche Anfrage an GitHub hinaus,
keine Wettkampf- oder Teilnehmerdaten. Ohne Internet unterbleibt die Anzeige.

## Anleitungen

- **[Kurzanleitung](docs/KURZANLEITUNG.md)** für Zeitnehmer und Vereinshelfer:
  installieren, mit WinLaufen oder WinSpringen verbinden, Ergebnisse aufrufen.
- **[Bedienerhandbuch](docs/BEDIENERHANDBUCH.md)** für Stadionsprecher,
  Zeitnehmer und Veranstalter: Ergebnisanzeige, Verbindung, Startliste, Ablauf
  am Wettkampftag, Hilfe bei Störungen.
- **[Installationsanleitung](docs/INSTALLATION.md)** für IT-Verantwortliche:
  Linux, Netzwerk und Firewall, Server im Internet, Konfiguration, Diagnose.

Für Entwickler und Integratoren: [Schnittstelle (API)](docs/API.md),
[Entwicklung](docs/DEVELOPMENT.md) und die
[Dokumentationsübersicht](docs/INDEX.md).

## Projektstatus und Lizenz

**Version 0.6.2 — Entwicklungsversion für kontrollierte Vereins- und
Veranstaltungsnetze.** Testen Sie Ihren Aufbau vor dem ersten Einsatz.

Sprecher-Web ist Open Source unter der [GNU AGPL-3.0](LICENSE) und kostenlos
nutzbar. Es wird von [RICHTER.PROJECTS](https://github.com/richtertoralf)
entwickelt und steht in keiner Verbindung zum Hersteller von WinLaufen und
WinSpringen ([www.winlaufen.de](http://www.winlaufen.de)).

## Mitmachen

- **Fehler und Wünsche:** als [Issue auf GitHub](https://github.com/richtertoralf/winlaufen-web/issues)
  melden, gern mit Programm und Version (WinLaufen oder WinSpringen) und einer
  kurzen Beschreibung des Aufbaus.
- **Erfahrungen vom Wettkampf:** Rückmeldungen aus dem Einsatz helfen, die
  Bedienung und die Anleitungen zu verbessern.
- **Code und Dokumentation:** Der Einstieg steht unter
  [Entwicklung](docs/DEVELOPMENT.md).

## RICHTER.PROJECTS

**Möglichkeiten schaffen.** Sprecher-Web gehört zu RICHTER.PROJECTS: Die
Ergebnisse, die WinLaufen und WinSpringen ohnehin erzeugen, werden für alle im
Veranstaltungsnetz nutzbar. Das Projekt ist mit WinLaufen bei einem realen
Wettkampf erprobt, für Biathlon und Skispringen bisher mit Testdaten, und offen
für Vereine, Veranstalter und Entwickler, die es mit uns weiterentwickeln
möchten.
