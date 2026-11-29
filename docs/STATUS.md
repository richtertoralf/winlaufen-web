# Sprecher-Web — Technischer Projektstatus

Zielgruppe: Entwickler, Maintainer und Administratoren.
Stand: 31.10.2026. [Dokumentationsübersicht](INDEX.md).

## Versionsstand

**Version `0.4.5`.** Dieses Release vereinheitlicht unter Linux Upgrade und
Statusabfrage nach ADR-002 der übergreifenden Produktionsarchitektur. Ein
Upgrade startet nur zuvor laufende Dienste neu, gestoppte bleiben gestoppt, und
der Autostart bleibt unverändert. Startet die neue Version nicht, stellt der
Installer Programmstand und Dienstzustände wieder her; Konfiguration, Startliste und Daten bleiben dabei unberührt.
`winlaufen-web --status` zeigt lesend Dienste, Erreichbarkeit, Adressen und die
WinLaufen-Verbindung; `--version` nennt zusätzlich Herkunft und Zeitpunkt der
Installation. Ein Paket mit dem bereits installierten Stand ändert nichts
([INSTALLATION.md](INSTALLATION.md#34-upgrade-aus-einem-neuen-releasepaket)).
Anwendung und Bridge-Contract sind gegenüber 0.4.4 unverändert.

`0.4.4` brachte zuvor unter Linux das Verwaltungskommando
`winlaufen-web` mit: `--version` zeigt installierte und laufende Version,
`--upgrade` lädt das neueste Release, prüft die Prüfsumme und aktualisiert mit
dem bestehenden Profil, `--uninstall` entfernt die Installation
([INSTALLATION.md](INSTALLATION.md#34-upgrade-aus-einem-neuen-releasepaket)).
Anwendung und Bridge-Contract sind gegenüber 0.4.3 unverändert.

`0.4.3` behob zuvor den Verlust schnell aufeinander
folgender Zieleinlaufhinweise
([Issue #8](https://github.com/richtertoralf/winlaufen-web/issues/8)). Die
Bridge bewahrt die originalen Hinweise jetzt begrenzt in `finishHistory` auf,
auch wenn mehrere Ergebnisstände zu einem Snapshot zusammengefasst werden.
Startlisten tragen zusätzlich ihre Herkunft `originStreamId`. Beides sind
additive Felder der Read API ([API.md](API.md#originale-einlaufhinweise-und-startlistenherkunft-issue-8)).
Bei getrennten Rechnern gilt beim Upgrade wieder verbindlich: zuerst Live
Server, danach Bridge.

`0.4.2` erweiterte zuvor die WinLaufen-Kompatibilität der
Bridge. Neben dem aktuellen Sprecher-PC-Protokoll werden ältere
Legacy-Protokollvarianten unterstützt. Legacy-Daten werden ausschließlich am
Eingang der Bridge normalisiert und anschließend über dieselbe kanonische
Datenpipeline verarbeitet.

Bridge Control erkennt lokal, ob ein aktuelles oder ein Legacy-Protokoll
verwendet wird. Bei Legacy erscheint eine Update-Empfehlung. Diese Diagnose
bleibt vollständig in Bridge Control und wird weder an den Live Server noch an
externe Verbraucher übertragen.

Die Legacy-Unterstützung wurde am 13.09.2026 bei einem realen Wettkampf in
Oederan mit Uhr- und Ergebnisdaten im End-to-End-Betrieb erfolgreich getestet.

`0.4.1` führte zuvor die generische Read API des Live Servers sowie die
Zeitmesspunkte für WinLaufen-Uhrtelegramme ein. Dazu kamen Korrekturen für den
Windows-Betrieb und den Installer.

`0.4.0` brachte zuvor den Startlistenweg — Import in Bridge Control, persistenter
Bestand in der Bridge, Übertragung zum Live Server und klassenweise Anzeige im
Web Viewer — sowie die ersten fertigen Releasepakete für Linux amd64 und
Windows x64.

Die Grenzen aus [Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen) gelten für
`0.4.5`: Bridge Control hat keine Anmeldung, und der Bridge-Ingest verwendet
ein bekanntes Default-Secret. Auf `main` seit `0.4.5` ersetzt die Freigabe der
Bridge am Live Server dieses Secret (#14, #34), und Änderungen in Bridge Control
verlangen eine Anmeldung (#56).

## Abnahmestand

Die realen Installations- und Wettkampftests mit ihren jeweiligen Grenzen stehen
in [SMOKE_TESTS.md](SMOKE_TESTS.md). Ein Test einer älteren Version ist keine
vollständige Abnahme der aktuellen Version.

## Geplant, noch nicht vorhanden

- **Nativer Windows-Installer** (`.exe`, gegebenenfalls `.msi`) und später
  optional eine Installation über `winget`. Beides existiert **noch nicht**.
  Unter Windows gibt es heute ausschließlich das Release-ZIP mit dem
  enthaltenen PowerShell-Installer.

### Noch offen

- Linux-Releasepaket für ARM64 (Raspberry Pi); veröffentlicht wird derzeit nur
  AMD64
- Installation aus dem Releasepaket auf einem völlig neu aufgesetzten
  Windows-PC ohne vorhandenes Java; geprüft ist bisher der reale WinLaufen-PC,
  auf dem System-Java aus anderen Gründen installiert bleiben musste
- vollständige Reboot-, Reinstall- und Profilwechsel-Abnahmen
- Richter-Projects-Pairing
- bekannte P2-/P3-Punkte aus den Reviews

### Bekannte technische Punkte für den nächsten Arbeitsblock

| Punkt | Auswirkung heute |
|---|---|
| Der `WinLaufenClient`-Test belegt lokal TCP 4444. | `./mvnw clean package` kann auf einem Rechner scheitern, auf dem WinLaufen mit aktiver Sprecher-PC-Verbindung läuft. Vor dem Bauen dort **Trennen** wählen. |
| Windows PowerShell 5.1 stellte Umlaute in den Installerausgaben von **`v0.4.0`** falsch dar. | **Behoben in 0.4.1** ([Issue #5](https://github.com/richtertoralf/winlaufen-web/issues/5)). Das veröffentlichte `v0.4.0`-ZIP zeigt es weiterhin; nur die Anzeige war betroffen, Installation und Konfiguration waren korrekt. |
| Ob Installation und Upgrade auch bei laufender und verbundener Sprecher-PC-Schnittstelle zuverlässig funktionieren, ist noch nicht geprüft. | Bis dahin gilt verbindlich: vorher **Trennen**, danach **Verbinden**. |
