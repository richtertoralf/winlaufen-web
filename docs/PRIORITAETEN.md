# Prioritäten und Roadmap – winlaufen-web

**Stand: 29.11.2026.** Auf Anweisung des Betreibers aktualisiert. Die Stufen gehen auf die vorläufige Betreiberpriorisierung vom 15.11.2026 zurück. Die Reihenfolge innerhalb der Stufen folgt den Abhängigkeiten aus der Durchsicht der offenen Issues vom 29.11.2026. Maßgeblich für Anforderungen und tatsächliche Umsetzung sind die verlinkten Issues und PRs. Ein offenes Issue ist nicht automatisch ein neuer Programmierauftrag. Bei früheren Festlegungen und Feldtests die im Issue dokumentierten Entscheidungen berücksichtigen.

## Offene Entscheidung

| Issue | Frage | Hängt davon ab |
|---|---|---|
| [#14](https://github.com/richtertoralf/winlaufen-web/issues/14) | Wie entstehen die Zugangsdaten einer Bridge im Internetbetrieb automatisch? Die Festlegung vom 16.10.2026 (ein zufälliger Schlüssel je Wettkampf in der Konfiguration) und die vom 13.11.2026 (keine manuelle Erzeugung oder Übertragung von Secrets) lassen die Vertrauensgrundlage offen. | #14, Verbindungsschlüssel je Instanz in #15, Internetteil von #34 |

## P1 – nächste Arbeiten

In dieser Reihenfolge:

| Issue | Ziel | Hinweis |
|---|---|---|
| [#31](https://github.com/richtertoralf/winlaufen-web/issues/31) | Secret aus der Prozessliste entfernen | klein, unabhängig von #14 |
| [#28](https://github.com/richtertoralf/winlaufen-web/issues/28) | Ausfälle in Bridge Control anzeigen | aus P2 vorgezogen: klein, unabhängig, verhindert eine Fehlanzeige am Wettkampftag |
| [#34](https://github.com/richtertoralf/winlaufen-web/issues/34) | Standard-Secret kennzeichnen, im Internetbetrieb ablehnen | zuerst die Kennzeichnung im LAN/VPN; die Ablehnung im Internetbetrieb erst mit #14 |
| [#14](https://github.com/richtertoralf/winlaufen-web/issues/14) | TLS/WSS und Authentifizierung je Betriebsart | erst nach der offenen Entscheidung oben |
| [#15](https://github.com/richtertoralf/winlaufen-web/issues/15) | Wettkampfkanäle isolieren | baut auf #14 auf |
| [#16](https://github.com/richtertoralf/winlaufen-web/issues/16) | Datenschutz und Veröffentlichung | Die Begrenzung muss auch `classes[].rounds` und `finishHistory` erfassen |

## P2 – danach

| Issue | Ziel | Hinweis |
|---|---|---|
| [#22](https://github.com/richtertoralf/winlaufen-web/issues/22) | Quellenalter diagnostizieren | zusammen mit #32 |
| [#32](https://github.com/richtertoralf/winlaufen-web/issues/32) | `--status` mit den konfigurierten Ports | Wertprüfung nur an einer Stelle, siehe #12 |
| [#12](https://github.com/richtertoralf/winlaufen-web/issues/12) | Prüfbefehl `--check` | Ziel der gemeinsamen Regel „Verwaltung“ |
| [#17](https://github.com/richtertoralf/winlaufen-web/issues/17) | Zuschauerzugang | setzt #14 und #16 voraus |
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Windows-Installer | |

## P3 – später und Wartung

| Issue | Ziel | Hinweis |
|---|---|---|
| [#27](https://github.com/richtertoralf/winlaufen-web/issues/27) | UI-Standard | als ein Paket mit #24 und #36; der Zustandstext entsteht einmal, hier |
| [#24](https://github.com/richtertoralf/winlaufen-web/issues/24) | Web View: Wettkampfzeit beschriften, aktuellen Einlauf hervorheben | mit #27 |
| [#36](https://github.com/richtertoralf/winlaufen-web/issues/36) | Fachbegriffe aus dem WinLaufen-Handbuch | mit #27 |
| [#23](https://github.com/richtertoralf/winlaufen-web/issues/23) | Wettkampf-Zeitzone in Bridge Control | nur das Feld im Abschnitt „WinLaufen“ |
| [#33](https://github.com/richtertoralf/winlaufen-web/issues/33) | Purge auf eigene Dateien begrenzen | |
| [#25](https://github.com/richtertoralf/winlaufen-web/issues/25) | Begriff „Rolle“ und Störungstabelle | nur Dokumentation und Installertexte |
| [#38](https://github.com/richtertoralf/winlaufen-web/issues/38) | Kodierung beim Startlisten-Import | mit gfx-engine abgestimmt |

## Belege, kein Programmierauftrag

| Issue | Ziel | Stand |
|---|---|---|
| [#37](https://github.com/richtertoralf/winlaufen-web/issues/37) | Staffel und Verfolgung im Protokoll belegen | Staffel und mehrere Zeitnahmen belegt; Verfolgung bei der Referenzumgebung angefragt |
| [#35](https://github.com/richtertoralf/winlaufen-web/issues/35) | Altersklassen und Wertungskategorien abgrenzen | belegt; offen nur der Querverweis im Wettkampfsimulator |

## Zurückgestellt

| Issue | Ziel | Grund |
|---|---|---|
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung in der Bridge | nur bei belegtem Bedarf; Originalmitschnitte kommen aus der Referenzumgebung |

## Abgeschlossen seit dem 15.11.2026

| Issue | Ziel | PR |
|---|---|---|
| [#42](https://github.com/richtertoralf/winlaufen-web/issues/42) | Regel „Prüfen“ | [#43](https://github.com/richtertoralf/winlaufen-web/pull/43) |
| [#44](https://github.com/richtertoralf/winlaufen-web/issues/44) | Runde je Klassentabelle und je Einlaufhinweis | [#45](https://github.com/richtertoralf/winlaufen-web/pull/45) |
| [#48](https://github.com/richtertoralf/winlaufen-web/issues/48) | Regeln „Zusammenarbeit“ und „Projektseiten“, Anfragen an die Referenzumgebung | [#49](https://github.com/richtertoralf/winlaufen-web/pull/49), [#50](https://github.com/richtertoralf/winlaufen-web/pull/50) |
| [#52](https://github.com/richtertoralf/winlaufen-web/issues/52) | Tabellen je Klasse und Runde | [#53](https://github.com/richtertoralf/winlaufen-web/pull/53) |

## Weitere offene Issues

[Alle offenen Issues](https://github.com/richtertoralf/winlaufen-web/issues?q=is%3Aissue%20is%3Aopen). Zurückgestellte Arbeiten oder Teilumsetzungen vor Beauftragung gesondert prüfen.

## Pflege

Bei neuen Entscheidungen diese Prioritätenliste aktualisieren, nach Merge und Feldabnahme Status nachführen. Vollständige Anforderungen nicht duplizieren. Die Liste ist keine automatische Implementierungsfreigabe. **So einfach wie möglich, so robust wie nötig – zusätzliche Komplexität muss ihren Nutzen begründen.**
