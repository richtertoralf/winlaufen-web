# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.6.0](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.6.0) · **Nächste Version:** noch nicht festgelegt. Auf `main` liegt schon #246: Eine Startzeit ohne führende Null gilt beim Reimport nicht mehr als geändert.

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#254](https://github.com/richtertoralf/winlaufen-web/issues/254) | Wettkampfwechsel nur an sicheren Merkmalen erkennen, nie raten; bei gleicher Klassenliste fehlt eine Kennung im Strom (#227) | In Arbeit: kein Merkmal im Strom ist sicher, die Hinweise bleiben (#255 und dieser Schritt); Erkennung blockiert, bis WinLaufen eine Kennung sendet (Hersteller) | – |
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung des WinLaufen-Stroms für den Feldtest | Geplant | vor dem nächsten Feldtest |
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Blockiert (Hersteller) | – |
| [#243](https://github.com/richtertoralf/winlaufen-web/issues/243) | WinSpringen: Startliste aus Wettkampfdatei oder Export importieren | Blockiert (Testdateien) | – |

## Blocker und Entscheidungen des Betreibers

- **Hersteller (#227):** Fragen und Fehlermeldungen an den Hersteller von WinLaufen und WinSpringen werden dort verfolgt; sie blockieren die Entwicklung nicht. Daran hängen #203 (Finalrunden kommen nicht über die Schnittstelle) und #243 (Testdateien). Die Korrektur der Tabelle einer anderen Klasse (#222, Umgehung seit 0.5.7) wird ebenfalls dort verfolgt.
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
