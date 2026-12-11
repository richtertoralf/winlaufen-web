# Sprecher-Web

[![Version](https://img.shields.io/badge/version-0.6.0-blue)](pom.xml)
[![Lizenz](https://img.shields.io/badge/Lizenz-AGPL--3.0-blue)](LICENSE)

**Live-Ergebnisse aus WinLaufen auf Notebook, Tablet und Smartphone –
kostenlos und ohne App.**

Sprecher-Web ist eine kostenlose, unabhängige Ergänzung zur
Wettkampfsoftware [WinLaufen](http://www.winlaufen.de). Es liest mit, was
WinLaufen über seine Sprecher-PC-Schnittstelle ohnehin bereitstellt, und zeigt
Wettkampfzeit, Zieleinläufe und Ergebnisse im Browser. Zeitnahme und
Ergebnisberechnung bleiben in WinLaufen.

**Status:** Im Praxistest – bei einem realen Wettkampf in Oederan am
13.09.2026 im End-to-End-Betrieb mit Uhr- und Ergebnisdaten erprobt
([Projektstatus](docs/STATUS.md)). Die Biathlon-Darstellung ist bisher nur mit
Demo-Daten aus WinLaufen geprüft.

<img src="WinLaufenSprecherWEB.png" alt="Beispiel mit einem Testwettkampf: WinLaufen, Sprecher-PC, Live-Ergebnisse im Browser und die Einrichtung von Sprecher-Web" width="100%">

## Wem hilft es?

- **Stadionsprecher:** laufende Wettkampfzeit, aktuelle Zieleinläufe und
  Ergebnistabellen auf dem eigenen Notebook oder Tablet, unabhängig vom
  Zeitnahme-PC.
- **Zuschauer, Trainer und Sportler:** Ergebnisse und Startlisten nach Klassen
  im Browser des Smartphones. Sie brauchen nur die Adresse oder den QR-Code des
  Aushangs, keine App und keine Anmeldung. Bei Biathlon erscheint die Spalte „Schießen“ mit dem Zieleinlauf,
  so wie WinLaufen sie überträgt.
- **Zeitnehmer:** WinLaufen bleibt, wie es ist. Sprecher-Web liest nur mit und
  wird in WinLaufen mit einem Menüpunkt freigegeben. Ein vorhandener
  Sprecher-PC kann gleichzeitig verbunden bleiben.
- **Veranstalter:** Startliste aus WinLaufen importieren, als Export oder
  direkt aus der Wettkampfdatei mit Startzeiten und Ausschreibungsdaten, festlegen, welche
  Angaben die Zuschauer sehen (Verein, Verband, Nation, Schießen,
  WinLaufen-Nachrichten), die Ergebnisadresse als Link oder ausgedruckten
  QR-Code weitergeben und die Verbindung im Blick behalten. Vor Ort ist kein
  Internet nötig; die Ergebnisse können zusätzlich über einen Server im
  Internet erscheinen.
- **Livestreamer und TV-Produzenten:** Wettkampfzeit, Ergebnisse,
  Zieleinläufe und Startliste aus WinLaufen stehen über eine Datenschnittstelle
  bereit, im lokalen Netzwerk ebenso wie über einen Server im Internet. Eigene
  Grafik- und Overlay-Systeme machen daraus automatisch Einblendungen für den
  Stream. Sprecher-Web liefert die Daten, die Gestaltung übernimmt das
  Produktionssystem. Einstieg: [Daten für eigene Grafiken](docs/API.md#überblick).

## Was braucht der Verein?

- **WinLaufen** auf dem Zeitnahme-PC, wie bisher; geprüft mit mehreren
  Versionen, zuletzt WinLaufen 21.0.
- **Einen Rechner für Sprecher-Web** mit Windows 11 oder Linux: für den
  Einstieg den WinLaufen-PC selbst, für den regelmäßigen Wettkampfbetrieb einen
  eigenen Rechner im selben Netzwerk.
- **Ein Netzwerk** (LAN oder WLAN), über das Sprecher und Zuschauer die
  Ergebnisadresse erreichen.

## Typische Einsätze

- **Einstieg auf dem WinLaufen-PC:** Sprecher-Web läuft neben WinLaufen auf
  demselben Rechner; in Sprecher-Web ist nichts einzutragen.
- **Eigener Rechner im selben Netzwerk**, die Empfehlung für den regelmäßigen
  Wettkampfbetrieb: Der WinLaufen-PC bleibt unberührt, der Sprecher arbeitet
  unabhängig von der Zeitnahme, beliebig viele Geräte lesen mit.
- **Zusätzlich im Internet:** Ein für den Wettkampftag gemieteter Server zeigt
  die Ergebnisse auch außerhalb des Veranstaltungsnetzes. Das ist etwas für
  technisch versierte Anwender ([Cloud-Kurzanleitung](docs/QUICKSTART_CLOUD.md)).

## So kommen Sie zum ersten Ergebnis

1. **Einmal installieren:** unter Windows mit dem Setup-Assistenten.
2. **In WinLaufen freigeben:** Wettkampf öffnen, **Abwicklung → Sprecher-PC… →
   Verbinden**.
3. **Ergebnisse ansehen:** Läuft Sprecher-Web auf einem eigenen Rechner,
   tragen Sie dort einmal die Adresse des WinLaufen-PCs ein. Die Ergebnisse
   erscheinen mit der nächsten Zeitnahme im Browser.

Bei jedem weiteren Wettkampf sind es nur noch wenige Handgriffe. Schritt für
Schritt mit Bildern, auch zu Aktualisierung, Passwort und Deinstallation:
**[Kurzanleitung](docs/KURZANLEITUNG.md)**.

## Download

- **Windows 11:** [Setup-Assistent herunterladen](https://github.com/richtertoralf/winlaufen-web/releases/download/v0.6.0/winlaufen-web-0.6.0-windows-x64-setup.exe),
  Installation nach der [Kurzanleitung](docs/KURZANLEITUNG.md).
- **Linux** (64-Bit-PC mit Intel- oder AMD-Prozessor):
  [Paket herunterladen](https://github.com/richtertoralf/winlaufen-web/releases/download/v0.6.0/winlaufen-web-0.6.0-linux-amd64.tar.gz),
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
  installieren, mit WinLaufen verbinden, Ergebnisse aufrufen.
- **[Bedienerhandbuch](docs/BEDIENERHANDBUCH.md)** für Stadionsprecher,
  Zeitnehmer und Veranstalter: Ergebnisanzeige, Verbindung, Startliste, Ablauf
  am Wettkampftag, Hilfe bei Störungen.
- **[Installationsanleitung](docs/INSTALLATION.md)** für IT-Verantwortliche:
  Linux, Netzwerk und Firewall, Server im Internet, Konfiguration, Diagnose.

Für Entwickler und Integratoren: [Schnittstelle (API)](docs/API.md),
[Entwicklung](docs/DEVELOPMENT.md) und die
[Dokumentationsübersicht](docs/INDEX.md).

## WinSpringen

Skispringen aus WinSpringen/NK zeigt Sprecher-Web in LIVE und Ergebnissen, mit
Weiten, Total und der Auswahl des Durchgangs, so wie WinSpringen es liefert.
Erprobt ist das mit der Demoversion des Herstellers. Eine Startliste aus
WinSpringen gibt es noch nicht. Den Langlauf der Nordischen Kombination zeigt
Sprecher-Web als eigenen Wettkampf.

## Projektstatus und Lizenz

**Version 0.6.0 — Entwicklungsversion für kontrollierte Vereins- und
Veranstaltungsnetze.** Testen Sie Ihren Aufbau vor dem ersten Einsatz.

Sprecher-Web ist Open Source unter der [GNU AGPL-3.0](LICENSE) und kostenlos
nutzbar. Es wird von [RICHTER.PROJECTS](https://github.com/richtertoralf)
entwickelt und steht in keiner Verbindung zum Hersteller von WinLaufen
([www.winlaufen.de](http://www.winlaufen.de)).

## Mitmachen

- **Fehler und Wünsche:** als [Issue auf GitHub](https://github.com/richtertoralf/winlaufen-web/issues)
  melden, gern mit WinLaufen-Version und einer kurzen Beschreibung des Aufbaus.
- **Erfahrungen vom Wettkampf:** Rückmeldungen aus dem Einsatz helfen, die
  Bedienung und die Anleitungen zu verbessern.
- **Code und Dokumentation:** Der Einstieg steht unter
  [Entwicklung](docs/DEVELOPMENT.md).

## RICHTER.PROJECTS

**Möglichkeiten schaffen.** Sprecher-Web gehört zu RICHTER.PROJECTS: Die
Ergebnisse, die WinLaufen ohnehin erzeugt, werden für alle im
Veranstaltungsnetz nutzbar. Das Projekt ist bei einem realen Wettkampf
erprobt, für Biathlon bisher mit Demo-Daten, und offen für Vereine,
Veranstalter und Entwickler, die es mit uns weiterentwickeln möchten.
