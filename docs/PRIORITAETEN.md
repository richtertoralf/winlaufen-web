# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.6.2](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.6.2) ([Release-PR #269](https://github.com/richtertoralf/winlaufen-web/pull/269)), mit #133: Lesegröße 18 px, flachere Kopfzeile in niedrigen Fenstern, Bedienelemente ausblendbar, Umstieg vom Sprecher-PC im Bedienerhandbuch ([STATUS](STATUS.md#versionsstand)) · **Nächste Version:** noch nicht festgelegt.

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Teilweise umgesetzt: DSV-Heats je Gruppe in den Ergebnissen (#258). Offen: KO-Finals, zurückgestellt, denn sie kämen nur aus der Wettkampfdatei mit Verzug; die Startaufstellung einer Gruppe vor dem Start liefert kein Datenweg (Hersteller, #227 H02 und H03) ([Befund](https://github.com/richtertoralf/winlaufen-web/issues/203#issuecomment-7637643829)) | – |
| [#243](https://github.com/richtertoralf/winlaufen-web/issues/243) | WinSpringen: Startliste aus Wettkampfdatei oder Export importieren | Blockiert (Testdateien oder Testzugang, #227 H04) | – |

## Blocker und Entscheidungen des Betreibers

- **Hersteller (#227):** Fragen und Fehlermeldungen an den Hersteller von WinLaufen und WinSpringen werden dort verfolgt; sie blockieren die Entwicklung nicht. Maßgeblich ist die Reihenfolge des Testpakets, das am 16.12.2026 an die Herstellerin ging (H01 bis H12 in #227), dazu die akzeptierten Grenzen, etwa ein Lauf über Mitternacht und höchstens 2000 Teilnehmer.
  - H01: die Tabelle einer anderen Klasse nach `n` oder `d` (#222, Umgehung seit 0.5.7).
  - H02 und H03: Heat-Startlisten im DSV-Sprint und KO-Finalläufe (#203). H04: Testdateien für WinSpringen/NK (#243). #203 und #243 sind die wichtigsten funktionalen Anschlussarbeiten und gehen mit den vorhandenen Daten weiter.
  - H08: eine Kennung des Wettkampfs im Strom; Sprecher-Web wartet nicht darauf (#254).
- **Favoriten in der Ergebnisanzeige (#133):** zurückgestellt (Entscheidung vom 09.12.). Sie lohnen sich erst, wenn Sprecher-Web erkennt, dass derselbe Wettkampf weiterläuft; die Daten liefern dafür kein Merkmal.

## Ideen ohne Issue

- Wettkampfdatei automatisch erneut importieren, wenn WinLaufen sie speichert (Bewertung in #204).
- Signierte Setup-Datei; Download ohne Browserwarnung.
- Rollenwahl im Setup nicht als erste Frage.
- Adresse des WinLaufen-PCs auf einem separaten Rechner einfacher eintragen.
- Installationsdauer messen, ohne Priorität.
- Linux-Releasepaket für ARM64 (Raspberry Pi).
- Abnahmen: frischer Windows-PC ohne Java; Neustart, Neuinstallation, Profilwechsel.
- Richter-Projects-Pairing.
