# Prioritäten und Roadmap – winlaufen-web

**Stand: 03.12.2026.** Auf Anweisung des Betreibers aktualisiert. Die Stufen gehen auf die vorläufige Betreiberpriorisierung vom 15.11.2026 zurück. Die Reihenfolge innerhalb der Stufen folgt den Abhängigkeiten aus der Durchsicht der offenen Issues vom 29.11.2026. Maßgeblich für Anforderungen und tatsächliche Umsetzung sind die verlinkten Issues und PRs. Ein offenes Issue ist nicht automatisch ein neuer Programmierauftrag. Bei früheren Festlegungen und Feldtests die im Issue dokumentierten Entscheidungen berücksichtigen.

## Entschieden

| Issue | Entscheidung |
|---|---|
| [#14](https://github.com/richtertoralf/winlaufen-web/issues/14) | Vertrauensgrundlage der Kopplung (29.11.2026): Variante A, einmalige Freigabe je Bridge am Live Server ([Kommentar](https://github.com/richtertoralf/winlaufen-web/issues/14#issuecomment-7247350919)). |
| [#14](https://github.com/richtertoralf/winlaufen-web/issues/14) | Kein Unterschied zwischen LAN/VPN und Internet; wo ein Dienst steht und den Datenschutz verantwortet der Betreiber (29.11.2026, [Kommentar](https://github.com/richtertoralf/winlaufen-web/issues/14#issuecomment-7247464494)). Die Freigabe gilt für jede Kopplung; bei All-in-One koppelt der Installer. Der feste Kopplungswert entfällt. `ws` oder `wss` wählt der Betreiber über die Adresse. |
| [#74](https://github.com/richtertoralf/winlaufen-web/issues/74) | Staffel-Startliste (29.11.2026): eigenes Feld `teamName`, Mitglieder als `members`; der Mannschaftsname steht nicht in `lastName`. |
| [#15](https://github.com/richtertoralf/winlaufen-web/issues/15) | Getrennte Wettkämpfe (29.11.2026): Befehle `--add-instance`/`--remove-instance`, ein Schreiber je Instanz, Name der Instanz = Channel-ID ([Vorschlag](https://github.com/richtertoralf/winlaufen-web/issues/15#issuecomment-7249481170)). |
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Grafischer Windows-Installer (29.11.2026): Inno Setup als Hülle um den vorhandenen PowerShell-Installer ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7261219912)). Die Aktualisierung aus dem Startmenü wird ebenfalls gebaut ([Kommentar](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7262230131)). |
| [#93](https://github.com/richtertoralf/winlaufen-web/issues/93) | Ereignisgesteuerter Bezug für externe Consumer (29.11.2026): SSE-Endpunkt `GET /api/v1/events` als Auslöser, der Zustand bleibt bei REST ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/93#issuecomment-7262978861)). Kommt mit 0.5.1, nach dem Release 0.5.0. |
| Release 0.5.1 | Umfang (30.11.2026): Ereignisstrom ([#93](https://github.com/richtertoralf/winlaufen-web/issues/93)), Windows-Kommando und Startmenü ([#99](https://github.com/richtertoralf/winlaufen-web/pull/99)), Hinweise zum ersten Start ([#100](https://github.com/richtertoralf/winlaufen-web/pull/100)), Passwort im Browser ändern ([#98](https://github.com/richtertoralf/winlaufen-web/issues/98)), Ordnerrechte unter Windows ([#101](https://github.com/richtertoralf/winlaufen-web/issues/101)), dazu seit dem 30.11.2026 kein verlorener Einlauf ([#104](https://github.com/richtertoralf/winlaufen-web/issues/104), Teil A) und Datenblock überspringen statt neu zu verbinden ([#108](https://github.com/richtertoralf/winlaufen-web/issues/108)). Seit dem 02.12.2026 auch die Verbindung unabhängig von der Uhr ([#115](https://github.com/richtertoralf/winlaufen-web/issues/115)) und die Kurzform-Uhr ([#118](https://github.com/richtertoralf/winlaufen-web/issues/118)). Seit dem 30.11.2026 auch die Anwenderdokumentation ([#106](https://github.com/richtertoralf/winlaufen-web/issues/106)). Vor dem Tag ein Windows-Lauf mit der fertigen Setup-EXE. |
| [#104](https://github.com/richtertoralf/winlaufen-web/issues/104) | Kein Einlauf geht verloren (30.11.2026): Zusätzlich zum Zeiger von WinLaufen ein gekennzeichneter Einlaufhinweis (`origin: "table_new"`) für jede neue Startnummer gegenüber der vorigen Tabelle derselben Klasse und Runde ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/104)). Kommt mit 0.5.1. |
| [#108](https://github.com/richtertoralf/winlaufen-web/issues/108) | Datenblock (`TC_BLOCKDATA`) im Strom überspringen statt neu zu verbinden (30.11.2026 für 0.5.1 entschieden). |
| [#115](https://github.com/richtertoralf/winlaufen-web/issues/115) | Verbindung zu WinLaufen unabhängig von der Uhr (02.12.2026): fehlende Uhr ist keine Störung, „Verbunden“ getrennt von „Daten aktuell“, keine erfundene Wettkampfzeit; kommt mit 0.5.1 ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/115)). |
| [#106](https://github.com/richtertoralf/winlaufen-web/issues/106) | Anwenderdoku aus Sicht der Vereine (30.11.2026 für 0.5.1); zielgruppengerechte Überarbeitung als Releasevoraussetzung (02.12.2026): README als Produktvorstellung, Kurzanleitung mit zwei Fällen, Bedienerhandbuch nach Aufgaben ([#130](https://github.com/richtertoralf/winlaufen-web/pull/130)); das Issue schließt nach der Abnahme. |
| [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) | Produktgrundsatz „Minimale Komplexität für den Veranstalter“ (02.12.2026); gilt für die weitere Entwicklung, kein Auftrag für 0.5.1. |
| Release 0.5.2 | Umfang (02.12.2026): Ergebnisadressen mit QR-Code ([#126](https://github.com/richtertoralf/winlaufen-web/issues/126)), Statusleiste und Aktualisierung aus Bridge Control ([#13](https://github.com/richtertoralf/winlaufen-web/issues/13)), Firewall der Ergebnisanzeige ([#134](https://github.com/richtertoralf/winlaufen-web/issues/134)), seit dem 03.12.2026 auch das Kommando `winlaufen-web` in der PowerShell ([#147](https://github.com/richtertoralf/winlaufen-web/pull/147)); gesammelt in `release/0.5.2`, Tag nach dem Abnahmelauf unter Windows (geführt am 03.12.2026, [Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)). |
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Aktualisierung aus Bridge Control (02.12.2026): unter Windows Weg B, das vorhandene Kommando im Konto des Benutzers mit Windows-Abfrage ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7359054684)); unter Linux der Befehl mit einem Satz davor und „Kopieren“, ohne Auslösung aus der Weboberfläche ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7361222075)). |
| [#134](https://github.com/richtertoralf/winlaufen-web/issues/134) | Firewall unter Windows (02.12.2026): Variante 1, die Ergebnisanzeige (TCP 44440, 44441) auch im Profil „Öffentlich“, nur für das lokale Subnetz; Bridge Control bleibt bei „Privat“ und „Domäne“ ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/134#issuecomment-7361145652)). |
| [#16](https://github.com/richtertoralf/winlaufen-web/issues/16), [#17](https://github.com/richtertoralf/winlaufen-web/issues/17) | Geschlossen, nicht umgesetzt (29.11.2026): Datenschutz liegt beim Betreiber; Read API und Web-Ansicht bleiben ohne Anmeldung. |

## P1 – nächste Arbeiten

In dieser Reihenfolge. Die ersten fünf Zeilen sind der Vorrang nach 0.5.1, den der Produktverantwortliche am 02.12.2026 festgelegt hat ([#129](https://github.com/richtertoralf/winlaufen-web/issues/129#issuecomment-7355534081)). Ergebnisadresse, QR-Code und Erreichbarkeit gehören als ein Anwenderablauf zusammen in [#126](https://github.com/richtertoralf/winlaufen-web/issues/126).

**Release 0.5.2** (Auftrag vom 02.12.2026): [#126](https://github.com/richtertoralf/winlaufen-web/issues/126#issuecomment-7357711641) und [#13](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7357712181) gemeinsam; die Ergebnisadressen für Sprecher und Zuschauer zuerst, danach aus #13 Version, Hinweis auf eine neuere Version und Dialog in Bridge Control. Smartphone-Ansicht und Installationsdauer aus #129 gehören nicht dazu.

| Issue | Ziel | Hinweis |
|---|---|---|
| [#126](https://github.com/richtertoralf/winlaufen-web/issues/126) | Die tatsächlich für andere Geräte nutzbare Ergebnisadresse automatisch anzeigen, auch beim lokalen Aufruf von Bridge Control | 0.5.2; umgesetzt im PR zu #126; unter Windows geprüft am 03.12.2026: nach der Neuinstallation steht die Adresse für andere Geräte oben, ohne Zutun ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)) |
| [#126](https://github.com/richtertoralf/winlaufen-web/issues/126) | QR-Code für diese Ergebnisadresse, lokal erzeugt, zum Anzeigen, Speichern und Ausdrucken | 0.5.2; umgesetzt im PR zu #126; unter Windows am 03.12.2026 lud ein Smartphone die Ergebnisanzeige, der QR-Dialog zeigt einen Code ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)); nicht geprüft sind das Scannen des QR-Codes mit einem Gerät sowie Kopieren, Speichern und Drucken |
| [#126](https://github.com/richtertoralf/winlaufen-web/issues/126) | Netzwerk- und Firewallprobleme verständlich erkennen, besonders bei erst am Wettkampfmorgen aufgebauten Netzen | 0.5.2; ohne pauschale Aufhebung bestehender Sicherheitsmechanismen; Hinweise zu fehlendem Netzwerk und nicht verbundener Ergebnisanzeige im PR zu #126; unter Windows gibt das Setup die Ergebnisanzeige auch im Profil „Öffentlich“ frei, nur für das lokale Subnetz, Bridge Control nicht (Entscheidung vom 02.12.2026, [#134](https://github.com/richtertoralf/winlaufen-web/issues/134#issuecomment-7361145652)); unter Windows geprüft am 03.12.2026: im Profil „Öffentlich“ erreichen Smartphone und zweiter PC die Ergebnisanzeige, Bridge Control nicht ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)); ohne Netzwerk unter Windows nicht geprüft, durch Tests abgedeckt |
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Aktualisierung aus Bridge Control: Statusleiste mit installierter Version, Hinweis auf eine neuere Version, Dialog | 0.5.2; Statusleiste, Versionsprüfung und Dialog ([#136](https://github.com/richtertoralf/winlaufen-web/pull/136)); unter Windows Weg B (Entscheidung vom 02.12.2026, mit Windows-Abfrage): Adresse `winlaufen-web-upgrade:` und Kommando `--from-browser` ([#142](https://github.com/richtertoralf/winlaufen-web/pull/142)), Auftrag aus Bridge Control ([#140](https://github.com/richtertoralf/winlaufen-web/pull/140)); unter Windows geprüft am 03.12.2026: Klickweg mit einer Testfassung bis zum Release 0.5.1, Einstellung und Passwort erhalten, Aktualisierung von 0.5.1 auf 0.5.2, Auftrag über die Netzwerkadresse abgewiesen (`403`) ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)); ganz durchlaufen, mit Erkennung des Ergebnisses auf der Seite, erst mit dem nächsten Release; unter Linux der Befehl mit einem Satz davor und „Kopieren“, ohne Auslösung aus der Weboberfläche (Entscheidung vom 02.12.2026, [#13](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7361222075)) |
| [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) | Ergebnisanzeige auf Smartphones aus Sicht der Zuschauer prüfen und bei Bedarf verbessern | Zuschauer bedienen sie ohne jede Anleitung |
| [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) | Tatsächliche Installationsdauer messen und gezielt verkürzen | Ziel etwa 60 Sekunden im lokalen Standardbetrieb |
| [#15](https://github.com/richtertoralf/winlaufen-web/issues/15) | Getrennte Wettkämpfe: ein Live-Server-Prozess je Wettkampf | umgesetzt: ein Schreiber je Instanz ([#76](https://github.com/richtertoralf/winlaufen-web/pull/76)), Instanzen mit `--add-instance`/`--remove-instance` ([#79](https://github.com/richtertoralf/winlaufen-web/pull/79)); offen: Abnahme auf einem Linux-Server mit systemd und Reverse Proxy |

## P2 – danach

| Issue | Ziel | Hinweis |
|---|---|---|
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Windows-Installer | Technik entschieden: Inno Setup; Setup-EXE mit Rollenwahl, Versionsanzeige, Wettkampfwarnung und Deinstallation über „Apps“ umgesetzt (#92) und unter Windows mit Oberfläche geprüft; Kommando `winlaufen-web` (`--upgrade`, `--reset-admin-password`) und Startmenü-Einträge ([#99](https://github.com/richtertoralf/winlaufen-web/pull/99)), Hinweise zum ersten Start ([#100](https://github.com/richtertoralf/winlaufen-web/pull/100)), Anzeigename und letzte Setup-Seite ([#112](https://github.com/richtertoralf/winlaufen-web/pull/112)); Kommando auch in der PowerShell ohne Änderung der Ausführungsrichtlinie, mit der Setup-EXE unter Windows geprüft ([#147](https://github.com/richtertoralf/winlaufen-web/pull/147)); Windows-Lauf vor 0.5.1 am 02.12.2026 ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-051-mit-winlaufen-210-02122026)) |

## P3 – später und Wartung

Derzeit keine offenen Punkte.

## Belege, kein Programmierauftrag

| Issue | Ziel | Stand |
|---|---|---|
| – | derzeit keine | |

## Zurückgestellt

| Issue | Ziel | Grund |
|---|---|---|
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung in der Bridge | bleibt Aufgabe: Aufzeichnung beim Feldtest, um unerklärliche Telegramme nachträglich nachzuvollziehen ([Kommentar](https://github.com/richtertoralf/winlaufen-web/issues/26#issuecomment-7262198449), 29.11.2026); noch ohne Stufe |

## Abgeschlossen seit dem 15.11.2026

| Issue | Ziel | PR |
|---|---|---|
| [#115](https://github.com/richtertoralf/winlaufen-web/issues/115) | Verbindung zu WinLaufen unabhängig von der Uhr, mit Keepalive; unter Windows mit WinLaufen 21.0 und unter Linux mit echter Netzunterbrechung geprüft; erscheint mit 0.5.1 | [#117](https://github.com/richtertoralf/winlaufen-web/pull/117) |
| [#118](https://github.com/richtertoralf/winlaufen-web/issues/118) | Uhrtelegramm in Kurzform verschluckt keinen Ergebnisblock, am Originalmitschnitt geprüft; erscheint mit 0.5.1 | [#119](https://github.com/richtertoralf/winlaufen-web/pull/119), [#124](https://github.com/richtertoralf/winlaufen-web/pull/124) |
| [#104](https://github.com/richtertoralf/winlaufen-web/issues/104) | Kein Einlauf geht verloren: Einlaufhinweise mit Herkunft `origin`, am Mitschnitt `biathlon-individual` geprüft; erscheint mit 0.5.1 | [#107](https://github.com/richtertoralf/winlaufen-web/pull/107), [#114](https://github.com/richtertoralf/winlaufen-web/pull/114) |
| [#108](https://github.com/richtertoralf/winlaufen-web/issues/108) | Datenblock im Strom überspringen statt neu zu verbinden; erscheint mit 0.5.1 | [#110](https://github.com/richtertoralf/winlaufen-web/pull/110) |
| [#98](https://github.com/richtertoralf/winlaufen-web/issues/98) | Passwort im Browser ändern (angemeldet), unter Windows geprüft; erscheint mit 0.5.1 | [#102](https://github.com/richtertoralf/winlaufen-web/pull/102) |
| [#101](https://github.com/richtertoralf/winlaufen-web/issues/101) | Konfigurationsordner unter Windows nur für SYSTEM und Administratoren; erscheint mit 0.5.1 | [#105](https://github.com/richtertoralf/winlaufen-web/pull/105) |
| [#56](https://github.com/richtertoralf/winlaufen-web/issues/56) | Anmeldung an Bridge Control, unter Linux und Windows geprüft, mit Anmeldedialog im Browser | [#64](https://github.com/richtertoralf/winlaufen-web/pull/64) |
| [#35](https://github.com/richtertoralf/winlaufen-web/issues/35) | Altersklassen und Wertungskategorien am Original belegt, Querverweis im Wettkampfsimulator | [#51](https://github.com/richtertoralf/winlaufen-web/pull/51) |
| [#93](https://github.com/richtertoralf/winlaufen-web/issues/93) | Ereignisstrom `GET /api/v1/events` für externe Consumer, mit den Lesern von gfx-engine und LPE geprüft; erscheint mit 0.5.1 | [#96](https://github.com/richtertoralf/winlaufen-web/pull/96) |
| [#31](https://github.com/richtertoralf/winlaufen-web/issues/31) | Secret aus der Prozessliste entfernen, unter Linux und Windows geprüft | [#59](https://github.com/richtertoralf/winlaufen-web/pull/59) |
| [#14](https://github.com/richtertoralf/winlaufen-web/issues/14) | Freigabe der Bridge am Live Server, `ws`/`wss`, HTTPS über Reverse Proxy; unter Linux und Windows geprüft, Bridge auf einem zweiten Windows-Rechner ungeprüft | [#62](https://github.com/richtertoralf/winlaufen-web/pull/62), [#63](https://github.com/richtertoralf/winlaufen-web/pull/63) |
| [#34](https://github.com/richtertoralf/winlaufen-web/issues/34) | Festen Kopplungswert durch die Freigabe ersetzen, unter Linux und Windows geprüft | [#62](https://github.com/richtertoralf/winlaufen-web/pull/62) |
| [#22](https://github.com/richtertoralf/winlaufen-web/issues/22) | Quellenalter diagnostizieren | [#65](https://github.com/richtertoralf/winlaufen-web/pull/65) |
| [#32](https://github.com/richtertoralf/winlaufen-web/issues/32) | `--status` mit den konfigurierten Ports | [#65](https://github.com/richtertoralf/winlaufen-web/pull/65) |
| [#12](https://github.com/richtertoralf/winlaufen-web/issues/12) | Prüfbefehl `--check` | [#66](https://github.com/richtertoralf/winlaufen-web/pull/66) |
| [#27](https://github.com/richtertoralf/winlaufen-web/issues/27) | UI-Standard | [#67](https://github.com/richtertoralf/winlaufen-web/pull/67) |
| [#24](https://github.com/richtertoralf/winlaufen-web/issues/24) | Web View: Wettkampfzeit beschriften, aktuellen Einlauf hervorheben | [#67](https://github.com/richtertoralf/winlaufen-web/pull/67) |
| [#23](https://github.com/richtertoralf/winlaufen-web/issues/23) | Wettkampf-Zeitzone in Bridge Control | [#69](https://github.com/richtertoralf/winlaufen-web/pull/69) |
| [#33](https://github.com/richtertoralf/winlaufen-web/issues/33) | Purge auf eigene Dateien begrenzen | [#70](https://github.com/richtertoralf/winlaufen-web/pull/70) |
| [#38](https://github.com/richtertoralf/winlaufen-web/issues/38) | Kodierung beim Startlisten-Import | [#71](https://github.com/richtertoralf/winlaufen-web/pull/71) |
| [#25](https://github.com/richtertoralf/winlaufen-web/issues/25) | Begriff „Rolle“ und Störungstabelle | [#72](https://github.com/richtertoralf/winlaufen-web/pull/72) |
| [#36](https://github.com/richtertoralf/winlaufen-web/issues/36) | Fachbegriffe aus dem WinLaufen-Handbuch | [#68](https://github.com/richtertoralf/winlaufen-web/pull/68), [#73](https://github.com/richtertoralf/winlaufen-web/pull/73) |
| [#77](https://github.com/richtertoralf/winlaufen-web/issues/77) | `--purge` allein wie `--uninstall --purge` | [#78](https://github.com/richtertoralf/winlaufen-web/pull/78) |
| [#74](https://github.com/richtertoralf/winlaufen-web/issues/74) | Staffel-Startliste: `teamName` und `members` | [#75](https://github.com/richtertoralf/winlaufen-web/pull/75) |
| [#37](https://github.com/richtertoralf/winlaufen-web/issues/37) | Staffel, mehrere Zeitnahmen und Verfolgung im Protokoll belegen | [#80](https://github.com/richtertoralf/winlaufen-web/pull/80) |
| [#42](https://github.com/richtertoralf/winlaufen-web/issues/42) | Regel „Prüfen“ | [#43](https://github.com/richtertoralf/winlaufen-web/pull/43) |
| [#44](https://github.com/richtertoralf/winlaufen-web/issues/44) | Runde je Klassentabelle und je Einlaufhinweis | [#45](https://github.com/richtertoralf/winlaufen-web/pull/45) |
| [#48](https://github.com/richtertoralf/winlaufen-web/issues/48) | Arbeitsregeln, Anfragen an die Referenzumgebung | [#49](https://github.com/richtertoralf/winlaufen-web/pull/49), [#50](https://github.com/richtertoralf/winlaufen-web/pull/50) |
| [#52](https://github.com/richtertoralf/winlaufen-web/issues/52) | Tabellen je Klasse und Runde | [#53](https://github.com/richtertoralf/winlaufen-web/pull/53) |
| [#28](https://github.com/richtertoralf/winlaufen-web/issues/28) | Ausfälle in Bridge Control anzeigen | erledigt mit dem PR zu #28 |
| [#16](https://github.com/richtertoralf/winlaufen-web/issues/16) | Datenschutz und Veröffentlichung | geschlossen, nicht umgesetzt |
| [#17](https://github.com/richtertoralf/winlaufen-web/issues/17) | Zuschauerzugang | geschlossen, nicht umgesetzt |

## Weitere offene Issues

[Alle offenen Issues](https://github.com/richtertoralf/winlaufen-web/issues?q=is%3Aissue%20is%3Aopen). Zurückgestellte Arbeiten oder Teilumsetzungen vor Beauftragung gesondert prüfen.

## Pflege

Bei neuen Entscheidungen diese Prioritätenliste aktualisieren, nach Merge und Feldabnahme Status nachführen. Vollständige Anforderungen nicht duplizieren. Die Liste ist keine automatische Implementierungsfreigabe. **So einfach wie möglich, so robust wie nötig – zusätzliche Komplexität muss ihren Nutzen begründen.**
