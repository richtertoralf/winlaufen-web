# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.5.7](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.5.7) · **Nächste Version:** 0.6.0 – WinSpringen in LIVE und Ergebnissen

## Release 0.6.0

| Issue | Aufgabe | Status |
|---|---|---|
| [#225](https://github.com/richtertoralf/winlaufen-web/issues/225) | WinSpringen in LIVE und Ergebnissen darstellen; Startliste in #243 | Gemergt (#245) |
| [#229](https://github.com/richtertoralf/winlaufen-web/issues/229) | Bridge Control von mehreren Browsern zugleich bedienen, der Stand der Bridge ist maßgeblich | Gemergt (#236) |
| [#240](https://github.com/richtertoralf/winlaufen-web/issues/240) | Zeitabhängige WebSocket-Tests stabilisieren, damit der Release-Workflow nicht zufällig scheitert | Erledigt (#242) |
| [#249](https://github.com/richtertoralf/winlaufen-web/issues/249) | Bridge Control: Grund eines Fehlversuchs beim Verbinden löschen | Erledigt (#252) |
| [#250](https://github.com/richtertoralf/winlaufen-web/issues/250) | NK-Laufwettkampf in LIVE ohne Runden- oder Durchgangsnummer | Erledigt (#251) |
| [Release-PR #247](https://github.com/richtertoralf/winlaufen-web/pull/247) | Release 0.6.0 mit #225, #229, #240, #237 (Nachtrag zu #232), #249 und #250 | Unter Windows abgenommen |

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung des WinLaufen-Stroms für den Feldtest | Geplant | vor dem nächsten Feldtest |
| [#204](https://github.com/richtertoralf/winlaufen-web/issues/204) | WinLaufen-Datenwege vergleichen: vorhandene Befunde übernehmen, Lücken prüfen, abschließend bewerten | Geplant | – |
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Blockiert (Hersteller) | – |
| [#243](https://github.com/richtertoralf/winlaufen-web/issues/243) | WinSpringen: Startliste aus Wettkampfdatei oder Export importieren | Blockiert (Testdateien) | – |

## Blocker und Entscheidungen des Betreibers

- **Release 0.6.0:** Unter Windows abgenommen ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-060-10-und-11122026)). Es folgen Tag und Veröffentlichung.
- **Hersteller (#227):** Fragen und Fehlermeldungen an den Hersteller von WinLaufen und WinSpringen werden dort verfolgt; sie blockieren die Entwicklung nicht. Daran hängen #203 (Finalrunden kommen nicht über die Schnittstelle) und #243 (Testdateien). Die Korrektur der Tabelle einer anderen Klasse (#222, Umgehung seit 0.5.7) wird ebenfalls dort verfolgt.
- **Favoriten in der Ergebnisanzeige (#133):** zurückgestellt (Entscheidung vom 09.12.). Sie lohnen sich erst, wenn Sprecher-Web erkennt, dass derselbe Wettkampf weiterläuft; die Daten liefern dafür kein Merkmal.

## Ideen ohne Issue

- Signierte Setup-Datei; Download ohne Browserwarnung.
- Rollenwahl im Setup nicht als erste Frage.
- Adresse des WinLaufen-PCs auf einem separaten Rechner einfacher eintragen.
- Installationsdauer messen, ohne Priorität.
- Linux-Releasepaket für ARM64 (Raspberry Pi).
- Abnahmen: frischer Windows-PC ohne Java; Neustart, Neuinstallation, Profilwechsel.
- Richter-Projects-Pairing.
