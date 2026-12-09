# Prioritäten und Roadmap – winlaufen-web

**Veröffentlicht:** [v0.5.6](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.5.6) · **Nächste Version:** 0.5.7 – Tabelle einer anderen Klasse verwerfen; danach 0.6.0 – WinSpringen in Startliste, LIVE und Ergebnissen

## Release 0.5.7

| Issue | Aufgabe | Status |
|---|---|---|
| [#222](https://github.com/richtertoralf/winlaufen-web/issues/222) | Tabelle einer anderen Klasse nach „n“ oder „d“ verwerfen, bei WinLaufen und WinSpringen (Umgehung bis zur Behebung beim Hersteller) | Bereit zur Abnahme |
| Release-PR | Release 0.5.7 auf `v0.5.6`, nur mit #222 | Abnahmelauf unter Windows offen |

## Release 0.6.0

| Issue | Aufgabe | Status |
|---|---|---|
| [#225](https://github.com/richtertoralf/winlaufen-web/issues/225) | WinSpringen in Startliste, LIVE und Ergebnissen darstellen | Geplant |
| [#229](https://github.com/richtertoralf/winlaufen-web/issues/229) | Bridge Control von mehreren Browsern zugleich bedienen, der Stand der Bridge ist maßgeblich | Gemergt (#236) |

## Danach, in dieser Reihenfolge

| Issue | Aufgabe | Status | Ziel |
|---|---|---|---|
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung des WinLaufen-Stroms für den Feldtest | Geplant | vor dem Feldtest |
| [#204](https://github.com/richtertoralf/winlaufen-web/issues/204) | WinLaufen-Datenwege vergleichen: Startlisten und Status | Geplant | – |
| [#203](https://github.com/richtertoralf/winlaufen-web/issues/203) | DSV- und KO-Sprint: Finalrunden übernehmen und darstellen | Blockiert | – |

## Blocker und Entscheidungen des Betreibers

- **Release 0.5.7:** Entschieden am 09.12.: die Umgehung für #222 als 0.5.7 auf `v0.5.6`, #229 bleibt bei 0.6.0. Nach dem Abnahmelauf unter Windows folgen Freigabe und Tag durch den Betreiber.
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
