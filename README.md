# WinLaufen Web

[![Version](https://img.shields.io/badge/version-0.5.0-blue)](pom.xml)
[![Lizenz](https://img.shields.io/badge/Lizenz-AGPL--3.0-blue)](LICENSE)

**Live-Ergebnisse aus WinLaufen auf Notebook, Tablet und Smartphone –
kostenlos und ohne App.**

WinLaufen Web ist eine kostenlose, unabhängige Ergänzung zur
Wettkampfsoftware [WinLaufen](http://www.winlaufen.de). Es liest mit, was
WinLaufen über seine Sprecher-PC-Schnittstelle ohnehin bereitstellt, und zeigt
Wettkampfzeit, Zieleinläufe und Ergebnisse im Browser. Zeitnahme und
Ergebnisberechnung bleiben in WinLaufen.

Bisher hieß das Projekt „Sprecher-Web“; Repository und Kommando heißen
weiterhin `winlaufen-web`.

**Status:** Im Praxistest – bei einem realen Wettkampf in Oederan am
13.09.2026 im End-to-End-Betrieb mit Uhr- und Ergebnisdaten erprobt
([Projektstatus](docs/STATUS.md)). Die Biathlon-Darstellung ist bisher nur mit
Demo-Daten aus WinLaufen geprüft.

<img src="WinLaufenSprecherWEB.png" alt="Beispiel mit einem Testwettkampf: WinLaufen, Sprecher-PC, Live-Ergebnisse im Browser und die Einrichtung von WinLaufen Web" width="100%">

## Wem hilft es?

- **Sprecher:** laufende Wettkampfzeit, aktuelle Zieleinläufe und
  Ergebnistabellen auf dem eigenen Notebook oder Tablet, unabhängig vom
  Zeitnahme-PC.
- **Trainer, Sportler und Zuschauer:** Ergebnisse und Startlisten nach Klassen
  im Browser des Smartphones. Bei Biathlon erscheint die Spalte „Schießen“ mit
  dem Zieleinlauf, so wie WinLaufen sie überträgt
  ([Hintergrund](docs/WINLAUFEN_PROTOCOL.md#datenfluss-der-schießergebnisse-laut-handbuch)).
- **Veranstalter:** Startliste aus WinLaufen importieren (CSV, TXT, XLSX),
  Anzeige anpassen (Verein, Verband, Nation, Schießen, WinLaufen-Nachrichten),
  Verbindungsprobleme erkennen. Vor Ort ist kein Internet nötig; die Ergebnisse
  können zusätzlich über einen Server im Internet erscheinen.

## Was braucht der Verein?

- **WinLaufen** auf dem Zeitnahme-PC, wie bisher; geprüft mit mehreren
  Versionen, zuletzt WinLaufen 20.
- **Einen Rechner für WinLaufen Web** im selben Netzwerk, mit Windows 11 oder
  Linux. Zum Ausprobieren geht auch der WinLaufen-PC selbst.
- **Ein Netzwerk** (LAN oder WLAN), über das Sprecher und Zuschauer die
  Ergebnisadresse erreichen.

Wer schon einen Sprecher-PC an WinLaufen betreibt, kennt das Prinzip: WinLaufen
Web nutzt dieselbe Schnittstelle. Ein vorhandener Sprecher-PC kann gleichzeitig
verbunden bleiben.

## In drei Schritten zum ersten Ergebnis

1. **Installieren:** unter Windows den Setup-Assistenten starten
   ([Windows 11](#windows-11)), unter Linux das Paket ([Linux](#linux)).
2. **In WinLaufen freigeben:** Wettkampf öffnen, **Abwicklung → Sprecher-PC… →
   Verbinden**, dann das Abwicklungsfenster öffnen.
3. **In WinLaufen Web verbinden:** In **Bridge Control** die Adresse des
   WinLaufen-PCs eintragen und speichern. Die Ergebnisanzeige zeigt nach wenigen
   Sekunden die Wettkampfzeit.

Schritt für Schritt mit Bildern: **[Kurzanleitung](docs/KURZANLEITUNG.md)**.

## Installation

Die fertigen Pakete stehen auf der
[Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases) unter
**Assets**. Die nötige Java-Umgebung ist enthalten. Die Anhänge **Source code**
sind nicht zur Installation gedacht.

### Windows 11

1. `winlaufen-web-<version>-windows-x64-setup.exe` herunterladen und per
   Doppelklick starten (ab Version 0.5.0).
2. Die Windows-Abfrage bestätigen und die Rolle wählen, im Normalfall
   **All-in-One**.
3. Benutzer und Passwort für Bridge Control notieren (siehe Kasten).
4. Am Ende **Bridge Control im Browser öffnen** lassen.

WinLaufen Web läuft danach im Hintergrund und startet mit Windows. Im Startmenü
unter **WinLaufen Web** stehen „Bridge Control öffnen“, „Ergebnisanzeige
öffnen“, „aktualisieren“ und „Passwort ändern“ (ab Version 0.5.1).
Deinstalliert wird über **Einstellungen → Apps**.

> **Wichtig: Passwort für Bridge Control notieren.** Bei der ersten
> Installation zeigt der Setup-Assistent Benutzer und Passwort für Bridge
> Control, die Veranstalter-Oberfläche, auf einer eigenen Seite. Sie erscheinen
> nur dieses eine Mal. Ohne sie lassen sich keine Einstellungen speichern.
> **Passwort ändern oder vergessen:** Startmenü → **WinLaufen Web – Passwort
> ändern**, siehe [Bridge Control: Anmeldung](docs/INSTALLATION.md#bridge-control-anmeldung).

Ohne Setup-Assistent, mit dem ZIP-Paket und PowerShell:
[ausführliche Windows-Anleitung](docs/INSTALLATION.md#12-windows-11).

### Linux

Für einen üblichen 64-Bit-PC mit Intel- oder AMD-Prozessor und systemd
(etwa Ubuntu oder Debian). Öffnen Sie ein Terminal und führen Sie aus:

```sh
wget https://github.com/richtertoralf/winlaufen-web/releases/download/v0.5.0/winlaufen-web-0.5.0-linux-amd64.tar.gz
tar -xzf winlaufen-web-0.5.0-linux-amd64.tar.gz
cd winlaufen-web-0.5.0-linux-amd64
sudo ./installer/linux/install.sh --profile all-in-one
```

Geben Sie bei der Nachfrage Ihr Linux-Passwort ein; dabei sind keine Zeichen
sichtbar. Für die anderen Rollen ersetzen Sie `all-in-one` durch
`bridge-only` oder `presentation-node`. WinLaufen läuft weiterhin auf dem
Windows-PC; dessen Adresse tragen Sie beim ersten Start ein.
Unterstützte Systeme, Prüfsummen und die nötigen Netzwerkfreigaben stehen
in der [Installationsanleitung](docs/INSTALLATION.md#11-linux).
Für Raspberry Pi ist noch kein fertiges Releasepaket vorhanden.
Wenn Sie das brauchen, melden Sie sich gern (siehe [Mitmachen](#mitmachen)).

```sh
winlaufen-web -h
Verwaltung einer installierten WinLaufen-Web-Installation unter Linux.

  winlaufen-web --version                  installierte und laufende Version, Herkunft
  winlaufen-web --status                   Dienste, Erreichbarkeit, WinLaufen-Quelle, Adressen
  sudo winlaufen-web --check [DATEI]       Konfiguration prüfen, ohne etwas zu ändern
  sudo winlaufen-web --upgrade             neuestes Release herunterladen und installieren
  sudo winlaufen-web --upgrade <paket>     aus heruntergeladenem winlaufen-web-*-linux-amd64.tar.gz
  sudo winlaufen-web --uninstall           Dienste und Programmdateien entfernen
  sudo winlaufen-web --uninstall --purge   zusätzlich Konfiguration und Startliste entfernen
  sudo winlaufen-web --approve KENNUNG     wartende Bridge am Live Server freigeben
  sudo winlaufen-web --revoke KENNUNG      Freigabe einer Bridge entziehen
  sudo winlaufen-web --add-instance NAME   weiteren Live Server für einen Wettkampf
                                           einrichten (Rolle Presentation Node)
  sudo winlaufen-web --remove-instance NAME
                                           diese Instanz samt ihren Dateien entfernen
  sudo winlaufen-web --reset-admin-password [BENUTZER]
                                           Passwort für Bridge Control setzen

  --instance NAME      --approve und --revoke für diese Instanz statt des
                       bisherigen Live Servers
  --yes                Rückfrage vor Upgrade oder Deinstallation überspringen
  --staging-root DIR   Testmodus ohne root und ohne systemd

Upgrade und Deinstallation verwenden die vorhandenen Skripte install.sh und
uninstall.sh; die Rolle der bestehenden Installation bleibt erhalten. Laufende
Dienste werden neu gestartet, gestoppte bleiben gestoppt, der Autostart bleibt
unverändert. Schlägt der Start fehl, stellt install.sh den bisherigen Stand her.

Exitcodes: 0 kein technischer Fehler (auch bei gestopptem Dienst oder getrennter
WinLaufen-Quelle), 1 technischer Fehler, 2 ungültiger Aufruf oder Konfiguration.
```

### Aktualisieren

- **Windows:** Startmenü → **WinLaufen Web – aktualisieren** (ab 0.5.1), oder
  die Setup-Datei der neuen Version starten.
- **Linux:** `sudo winlaufen-web --upgrade`.

Einstellungen, Konten und die importierte Startliste bleiben erhalten. Stehen
Bridge und Live Server auf verschiedenen Rechnern, aktualisieren Sie **zuerst
den Live Server und danach die Bridge**
([Upgrade](docs/INSTALLATION.md#3-upgrade)).

## Welche Variante brauche ich?

- **Normalfall – All-in-One auf einem eigenen Rechner** im Netzwerk von
  WinLaufen: Der Zeitnahme-PC bleibt unberührt, der Sprecher arbeitet
  unabhängig, beliebig viele Geräte lesen mit.
  `WinLaufen-PC → Rechner mit WinLaufen Web → Browser im Netzwerk`
- **Zum Ausprobieren – All-in-One auf dem WinLaufen-PC:** funktioniert ebenso;
  für den regelmäßigen Wettkampfbetrieb empfehlen wir einen eigenen Rechner.
- **Zusätzlich im Internet (für Fortgeschrittene):** Ein gemieteter Server mit
  der Rolle **Presentation Node** zeigt die Ergebnisse auch außerhalb des
  Veranstaltungsnetzes; die Installation vor Ort bleibt, wie sie ist.
  Anleitung: [Cloud-Server](docs/QUICKSTART_CLOUD.md). Die Rolle **Bridge
  only** leitet nur weiter, ohne eigene Anzeige.

Was öffentlich lesbar ist und wie die Übertragung geschützt ist, steht in den
[Einsatzgrenzen](docs/INSTALLATION.md#einsatzgrenzen).

## Bedienung und Hilfe

- **[Kurzanleitung](docs/KURZANLEITUNG.md):** vom Download bis zum ersten
  Ergebnis.
- **[Bedienerhandbuch](docs/BEDIENERHANDBUCH.md):** Bridge Control, Startliste,
  Anzeige, Ablauf am Wettkampftag, Hilfe bei Störungen.
- **[Installation](docs/INSTALLATION.md):** alle Rollen, Netzwerk und Firewall,
  Konfigurationsdateien, Fehlerdiagnose, Deinstallation.
- **[Cloud-Server](docs/QUICKSTART_CLOUD.md):** temporärer Server im Internet,
  für technisch versierte Anwender.

Für Entwickler und Integratoren: [Schnittstelle (API)](docs/API.md),
[Entwicklung](docs/DEVELOPMENT.md) und die
[Dokumentationsübersicht](docs/INDEX.md).

## WinSpringen Web – in Entwicklung

Für die Sprung- und Nordische-Kombinations-Software WinSpringen ist ein
entsprechendes Angebot geplant. **Es ist noch nicht verfügbar**; ob es eine
gemeinsame Anwendung oder ein eigenes Programm wird, ist offen.

## Projektstatus und Lizenz

**Version 0.5.0 — Entwicklungsversion für kontrollierte Vereins- und
Veranstaltungsnetze.** Testen Sie Ihren Aufbau vor dem Wettkampftag.

<a id="known-prototype-security-limitation"></a>
Wo WinLaufen Web läuft und was es veröffentlicht, entscheidet der Betreiber.
Änderungen in der Veranstalter-Oberfläche verlangen eine Anmeldung; das erste
Passwort zeigt der Installer einmal an. An einen Live Server
schreiben nur Bridges, die dort einmal freigegeben wurden; ohne `wss://` ist die
Übertragung unverschlüsselt. Über die Ergebnisadresse sind auch importierte
Teilnehmerdaten zugänglich. Einzelheiten:
[Einsatzgrenzen](docs/INSTALLATION.md#einsatzgrenzen).

WinLaufen Web ist Open Source unter der [GNU AGPL-3.0](LICENSE) und kostenlos
nutzbar. Es wird von [RICHTER.PROJECTS](https://github.com/richtertoralf)
entwickelt und steht in keiner Verbindung zum Hersteller von WinLaufen.
WinLaufen ist ein Produkt von Susanne Bohnsack ([www.winlaufen.de](http://www.winlaufen.de)).

## Mitmachen

- **Fehler und Wünsche:** als [Issue auf GitHub](https://github.com/richtertoralf/winlaufen-web/issues)
  melden, gern mit WinLaufen-Version und Rolle.
- **Erfahrungen vom Wettkampf:** Rückmeldungen aus dem Einsatz helfen, die
  Bedienung und die Anleitungen zu verbessern.
- **Code und Dokumentation:** Der Einstieg steht unter
  [Entwicklung](docs/DEVELOPMENT.md).

## RICHTER.PROJECTS

**Möglichkeiten schaffen.** WinLaufen Web gehört zu RICHTER.PROJECTS: Die
Ergebnisse, die WinLaufen ohnehin erzeugt, werden für alle im
Veranstaltungsnetz nutzbar. Das Projekt ist bei einem realen Wettkampf
erprobt, für Biathlon bisher mit Demo-Daten, und offen für Vereine,
Veranstalter und Entwickler, die es mit uns weiterentwickeln möchten.
