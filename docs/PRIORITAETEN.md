# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.6.0](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.6.0) · **Nächste Version:** 0.6.1, [Release-PR #261](https://github.com/richtertoralf/winlaufen-web/pull/261) mit:

- #246: Eine Startzeit ohne führende Null gilt beim Reimport nicht mehr als geändert.
- #254: Sprecher-Web erkennt einen Wettkampfwechsel nicht mehr selbst. Eine geänderte Klassenliste, Wettkampf- oder Auswertungsart leert die Einlaufhinweise nicht mehr, das tut nur „Neuer Wettkampf“.
- #203, Teil DSV-Sprint (#258): Die Ergebnisse zeigen bei DSV-Sprint und DSV-Sprint mit FF jeden Heat je Gruppe, nach dem Einlauf aus `H1`–`H3`.
- #26 (#259, #260): Die Bridge zeichnet die Daten von WinLaufen auf Wunsch unverändert auf, für den nächsten Feldtest; lesen können die Aufzeichnungen nur das Konto der Bridge und Administratoren. Dazu ein Programm, das eine Aufzeichnung wiedergibt.

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#133](https://github.com/richtertoralf/winlaufen-web/issues/133) | Lesbarkeit am Sprecher-Arbeitsplatz, verglichen mit dem originalen Sprecher-PC | Umgesetzt (#267): 18 px ab Tablet-Breite, flachere Kopfzeile in niedrigen Fenstern, Bedienelemente ein- und ausblendbar, Browser-Zoom im Bedienerhandbuch | 0.6.2 |
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Teilweise umgesetzt: DSV-Heats je Gruppe in den Ergebnissen (#258). Offen: KO-Finals, zurückgestellt, denn sie kämen nur aus der Wettkampfdatei mit Verzug; die Startaufstellung einer Gruppe vor dem Start liefert kein Datenweg (Hersteller, #227 Priorität 1a) ([Befund](https://github.com/richtertoralf/winlaufen-web/issues/203#issuecomment-7637643829)) | – |
| [#243](https://github.com/richtertoralf/winlaufen-web/issues/243) | WinSpringen: Startliste aus Wettkampfdatei oder Export importieren | Blockiert (Testdateien oder Testzugang, #227 Priorität 1b) | – |

## Blocker und Entscheidungen des Betreibers

- **Release 0.6.1:** Release-PR #261, unter Windows abgenommen ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-061-12122026)). Offen sind Freigabe und Tag durch den Betreiber.
- **Nachmeldung in eine neue Klasse (#262):** Sie verwirft die Tabellen der übrigen Klassen. Ob und wann das geändert wird, entscheidet der Betreiber.
- **Hersteller (#227):** Fragen und Fehlermeldungen an den Hersteller von WinLaufen und WinSpringen werden dort verfolgt; sie blockieren die Entwicklung nicht. Maßgeblich ist die Priorisierung des Betreibers vom 11.12.2026 in #227: Priorität 1 bis 4 und akzeptierte Grenzen, etwa ein Lauf über Mitternacht und höchstens 2000 Teilnehmer.
  - Priorität 1: #203 (1a, Finalrunden kommen nicht über die Schnittstelle) und #243 (1b, Testdateien oder Testzugang). Beide sind die wichtigsten funktionalen Anschlussarbeiten und gehen mit den vorhandenen Daten weiter.
  - Priorität 2c: eine Kennung des Wettkampfs im Strom; Sprecher-Web wartet nicht darauf (#254).
  - Priorität 4: die Tabelle einer anderen Klasse (#222, Umgehung seit 0.5.7).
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
