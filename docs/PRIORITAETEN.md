# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.5.5](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.5.5) · **Nächste Version:** 0.5.6 – Wettkampfdatei: alle Teilnehmerfelder richtig; Ergebnisanzeige klarer

## Release 0.5.6

| Issue | Aufgabe | Status |
|---|---|---|
| [#219](https://github.com/richtertoralf/winlaufen-web/issues/219) | Wettkampfdatei: FIS-Code erscheint als Nation | Bereit zur Abnahme |
| [#232](https://github.com/richtertoralf/winlaufen-web/issues/232) | Leere Ergebnistabelle als leer übernehmen | Bereit zur Abnahme |
| [#133](https://github.com/richtertoralf/winlaufen-web/issues/133) | Ergebnisanzeige: Namen in der Startliste, zweite Zeile, Störungstexte, Uhr (Befunde vom 08.12.) | Gemergt (#230) |
| [#133](https://github.com/richtertoralf/winlaufen-web/issues/133) | Ergebnisanzeige: Tabellen so breit wie ihr Inhalt, erst zusammenrücken, dann auslagern; Suche in der Startliste (Entscheidung vom 09.12.) | Gemergt (#231) |
| [#235](https://github.com/richtertoralf/winlaufen-web/pull/235) | Release-PR 0.5.6 | Abnahmelauf unter Windows offen |

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#229](https://github.com/richtertoralf/winlaufen-web/issues/229) | Bridge Control von mehreren Browsern zugleich bedienen, der Stand der Bridge ist maßgeblich | Gemergt (#236) | nach 0.5.6 |
| [#225](https://github.com/richtertoralf/winlaufen-web/issues/225) | WinSpringen in Startliste, LIVE und Ergebnissen darstellen | Geplant | 0.6.0 |
| [#222](https://github.com/richtertoralf/winlaufen-web/issues/222) | WinSpringen: falscher Klassenindex, Umgehung in PR #223 | Blockiert | 0.6.0 |
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung des WinLaufen-Stroms für den Feldtest | Geplant | vor dem Feldtest |
| [#204](https://github.com/richtertoralf/winlaufen-web/issues/204) | WinLaufen-Datenwege vergleichen: Startlisten und Status | Geplant | – |
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Blockiert | – |

## Blocker und Entscheidungen des Betreibers

- **Release 0.5.6:** Der Release-PR steht. Nach dem Abnahmelauf unter Windows (#219, #232, Ergebnisanzeige) folgen Freigabe und Tag durch den Betreiber.
- **#203:** Wartet auf die Befunde aus #204.
- **Favoriten in der Ergebnisanzeige (#133):** zurückgestellt (Entscheidung vom 09.12.). Sie lohnen sich erst, wenn Sprecher-Web erkennt, dass derselbe Wettkampf weiterläuft; die Daten liefern dafür kein Merkmal.

## Ideen ohne Issue

- Signierte Setup-Datei; Download ohne Browserwarnung.
- Rollenwahl im Setup nicht als erste Frage.
- Adresse des WinLaufen-PCs auf einem separaten Rechner einfacher eintragen.
- Installationsdauer messen, ohne Priorität.
- Linux-Releasepaket für ARM64 (Raspberry Pi).
- Abnahmen: frischer Windows-PC ohne Java; Neustart, Neuinstallation, Profilwechsel.
- Richter-Projects-Pairing.
