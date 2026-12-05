# Prioritäten und Roadmap – winlaufen-web

**Stand: 05.12.2026.** Auf Anweisung des Betreibers aktualisiert. Die Stufen gehen auf die vorläufige Betreiberpriorisierung vom 15.11.2026 zurück. Die Reihenfolge innerhalb der Stufen folgt den Abhängigkeiten aus der Durchsicht der offenen Issues vom 29.11.2026. Maßgeblich für Anforderungen und tatsächliche Umsetzung sind die verlinkten Issues und PRs. Ein offenes Issue ist nicht automatisch ein neuer Programmierauftrag. Bei früheren Festlegungen und Feldtests die im Issue dokumentierten Entscheidungen berücksichtigen.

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
| Release 0.5.2 | Umfang (02.12.2026): Ergebnisadressen mit QR-Code ([#126](https://github.com/richtertoralf/winlaufen-web/issues/126)), Statusleiste und Aktualisierung aus Bridge Control ([#13](https://github.com/richtertoralf/winlaufen-web/issues/13)), Firewall der Ergebnisanzeige ([#134](https://github.com/richtertoralf/winlaufen-web/issues/134)), seit dem 03.12.2026 auch das Kommando `winlaufen-web` in der PowerShell ([#147](https://github.com/richtertoralf/winlaufen-web/pull/147)); Abnahmelauf unter Windows am 03.12.2026 ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)), veröffentlicht am 03.12.2026 als [v0.5.2](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.5.2). |
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Aktualisierung aus Bridge Control (02.12.2026): unter Windows Weg B, das vorhandene Kommando im Konto des Benutzers mit Windows-Abfrage ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7359054684)); unter Linux der Befehl mit einem Satz davor und „Kopieren“, ohne Auslösung aus der Weboberfläche ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7361222075)). |
| [#134](https://github.com/richtertoralf/winlaufen-web/issues/134) | Firewall unter Windows (02.12.2026): Variante 1, die Ergebnisanzeige (TCP 44440, 44441) auch im Profil „Öffentlich“, nur für das lokale Subnetz; Bridge Control bleibt bei „Privat“ und „Domäne“ ([Entscheidung](https://github.com/richtertoralf/winlaufen-web/issues/134#issuecomment-7361145652)). |
| [#160](https://github.com/richtertoralf/winlaufen-web/issues/160) | Wettkampfwechsel (04.12.2026): Erkennt die Bridge einen neuen Wettkampf an Wettkampfart, Auswertungsart oder Klassenliste, leert sie auch die Einlaufhinweise; `streamId` bleibt, `lastSequence` zählt weiter. Ob ein Wechsel bei gleicher Klassenliste eine Bedienhandlung „Neuer Wettkampf“ braucht, wird nach einer Probe mit dem originalen Sprecher-PC entschieden. |
| [#166](https://github.com/richtertoralf/winlaufen-web/issues/166) | Neuer Wettkampf (05.12.2026): Bedienhandlung „Neuer Wettkampf“ in Bridge Control mit optionalem Startlistenfeld; löscht Ergebnisse und Startliste auf allen Live Servern und beginnt einen neuen `streamId`. Ein Import allein bleibt ein Update; einen neuen Wettkampf sagt nur der Bediener an. |
| [#16](https://github.com/richtertoralf/winlaufen-web/issues/16), [#17](https://github.com/richtertoralf/winlaufen-web/issues/17) | Geschlossen, nicht umgesetzt (29.11.2026): Datenschutz liegt beim Betreiber; Read API und Web-Ansicht bleiben ohne Anmeldung. |

## P1 – nächste Arbeiten

In dieser Reihenfolge. Die beiden Zeilen zu #129 sind der Rest des Vorrangs nach 0.5.1, den der Produktverantwortliche am 02.12.2026 festgelegt hat ([#129](https://github.com/richtertoralf/winlaufen-web/issues/129#issuecomment-7355534081)); Ergebnisadresse, QR-Code und Erreichbarkeit daraus ([#126](https://github.com/richtertoralf/winlaufen-web/issues/126)) sind mit 0.5.2 erschienen und stehen unter „Abgeschlossen“.

**Release 0.5.2** (Auftrag vom 02.12.2026, veröffentlicht am 03.12.2026 als [v0.5.2](https://github.com/richtertoralf/winlaufen-web/releases/tag/v0.5.2)): [#126](https://github.com/richtertoralf/winlaufen-web/issues/126#issuecomment-7357711641) und [#13](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7357712181) gemeinsam; die Ergebnisadressen für Sprecher und Zuschauer zuerst, danach aus #13 Version, Hinweis auf eine neuere Version und Dialog in Bridge Control. Smartphone-Ansicht und Installationsdauer aus #129 gehören nicht dazu. Offen bleibt aus #13 der ganze Klickweg mit dem nächsten Release.

**Release 0.5.3** (Auftrag zur Vorbereitung vom 05.12.2026, Umfang unter „Entschieden“): Release-PR vorbereitet mit [#166](https://github.com/richtertoralf/winlaufen-web/issues/166), [#160](https://github.com/richtertoralf/winlaufen-web/issues/160) und `ui-tokens.css` 1.1 ([#168](https://github.com/richtertoralf/winlaufen-web/pull/168)); [#158](https://github.com/richtertoralf/winlaufen-web/issues/158) kommt nach dem Merge von [#169](https://github.com/richtertoralf/winlaufen-web/pull/169) dazu. Vor dem Tag ein Abnahmelauf unter Windows mit der Setup-EXE dieses Stands (Entscheidung vom 05.12.2026); gemergt wird als Squash. Tag und Veröffentlichung erst auf Auftrag. Nach dem Release lässt sich aus #13 der Klickweg von 0.5.2 auf 0.5.3 ganz prüfen.

| Issue | Ziel | Hinweis |
|---|---|---|
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Aktualisierung aus Bridge Control: Statusleiste mit installierter Version, Hinweis auf eine neuere Version, Dialog | erschienen mit 0.5.2; Statusleiste, Versionsprüfung und Dialog ([#136](https://github.com/richtertoralf/winlaufen-web/pull/136)); unter Windows Weg B (Entscheidung vom 02.12.2026, mit Windows-Abfrage): Adresse `winlaufen-web-upgrade:` und Kommando `--from-browser` ([#142](https://github.com/richtertoralf/winlaufen-web/pull/142)), Auftrag aus Bridge Control ([#140](https://github.com/richtertoralf/winlaufen-web/pull/140)); unter Windows geprüft am 03.12.2026: Klickweg mit einer Testfassung bis zum Release 0.5.1, Einstellung und Passwort erhalten, Aktualisierung von 0.5.1 auf 0.5.2, Auftrag über die Netzwerkadresse abgewiesen (`403`) ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)); ganz durchlaufen, mit Erkennung des Ergebnisses auf der Seite, erst mit dem nächsten Release (Aktualisierung von 0.5.2 auf 0.5.3); unter Linux der Befehl mit einem Satz davor und „Kopieren“, ohne Auslösung aus der Weboberfläche (Entscheidung vom 02.12.2026, [#13](https://github.com/richtertoralf/winlaufen-web/issues/13#issuecomment-7361222075)) |
| [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) | Ergebnisanzeige auf Smartphones aus Sicht der Zuschauer prüfen und bei Bedarf verbessern | Zuschauer bedienen sie ohne jede Anleitung |
| [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) | Tatsächliche Installationsdauer messen und gezielt verkürzen | Ziel etwa 60 Sekunden im lokalen Standardbetrieb |

## P2 – danach

| Issue | Ziel | Hinweis |
|---|---|---|
| [#13](https://github.com/richtertoralf/winlaufen-web/issues/13) | Windows-Installer | Technik entschieden: Inno Setup; Setup-EXE mit Rollenwahl, Versionsanzeige, Wettkampfwarnung und Deinstallation über „Apps“ umgesetzt (#92) und unter Windows mit Oberfläche geprüft; Kommando `winlaufen-web` (`--upgrade`, `--reset-admin-password`) und Startmenü-Einträge ([#99](https://github.com/richtertoralf/winlaufen-web/pull/99)), Hinweise zum ersten Start ([#100](https://github.com/richtertoralf/winlaufen-web/pull/100)), Anzeigename und letzte Setup-Seite ([#112](https://github.com/richtertoralf/winlaufen-web/pull/112)); Kommando auch in der PowerShell ohne Änderung der Ausführungsrichtlinie, mit der Setup-EXE unter Windows geprüft ([#147](https://github.com/richtertoralf/winlaufen-web/pull/147)); Windows-Lauf vor 0.5.1 am 02.12.2026 ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-051-mit-winlaufen-210-02122026)) |

| [#133](https://github.com/richtertoralf/winlaufen-web/issues/133) | Design, Softwareergonomie und Usability untersuchen und bewerten | unverbindlicher Prüf- und Konzeptauftrag nach 0.5.2; möglicher Umsetzungshorizont 0.5.3, über eine Umsetzung ist nicht entschieden |

## P3 – später und Wartung

Derzeit keine offenen Punkte.

## Belege, kein Programmierauftrag

| Issue | Ziel | Stand |
|---|---|---|
| [#15](https://github.com/richtertoralf/winlaufen-web/issues/15) | Getrennte Wettkämpfe: ein Live-Server-Prozess je Wettkampf | umgesetzt und geschlossen: ein Schreiber je Instanz ([#76](https://github.com/richtertoralf/winlaufen-web/pull/76)), Instanzen mit `--add-instance`/`--remove-instance` ([#79](https://github.com/richtertoralf/winlaufen-web/pull/79)); offen: praktische Abnahme mehrerer Instanzen auf einem Linux-Server mit systemd und Reverse Proxy |

## Zurückgestellt

| Issue | Ziel | Grund |
|---|---|---|
| [#26](https://github.com/richtertoralf/winlaufen-web/issues/26) | Rohdatenaufzeichnung in der Bridge | bleibt Aufgabe: Aufzeichnung beim Feldtest, um unerklärliche Telegramme nachträglich nachzuvollziehen ([Kommentar](https://github.com/richtertoralf/winlaufen-web/issues/26#issuecomment-7262198449), 29.11.2026); noch ohne Stufe |

## Abgeschlossen seit dem 15.11.2026

| Issue | Ziel | PR |
|---|---|---|
| [#166](https://github.com/richtertoralf/winlaufen-web/issues/166) | „Neuer Wettkampf“ in Bridge Control: Ergebnisse und Startliste auf allen Live Servern löschen, optional mit neuer Startliste; erscheint mit 0.5.3 | [#167](https://github.com/richtertoralf/winlaufen-web/pull/167) |
| [#160](https://github.com/richtertoralf/winlaufen-web/issues/160) | Einlaufhinweise beim erkannten Wettkampfwechsel leeren, mit weiterlaufender Zählung; erscheint mit 0.5.3 | [#161](https://github.com/richtertoralf/winlaufen-web/pull/161) |
| [#126](https://github.com/richtertoralf/winlaufen-web/issues/126) | Ergebnisadressen oben in Bridge Control als ein Anwenderablauf: die Adresse für andere Geräte ohne Zutun, je Adresse Kopieren und ein lokal erzeugter QR-Code zum Speichern und Drucken, Hinweise bei fehlendem Netzwerk und nicht verbundener Ergebnisanzeige. Unter Windows am 03.12.2026 geprüft, auch im Profil „Öffentlich“, QR-Code mit einem Gerät gescannt ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)); ohne Netzwerk durch Tests abgedeckt. Erschienen mit 0.5.2 | [#132](https://github.com/richtertoralf/winlaufen-web/pull/132), [#138](https://github.com/richtertoralf/winlaufen-web/pull/138) |
| [#134](https://github.com/richtertoralf/winlaufen-web/issues/134) | Standardinstallation auf dem WinLaufen-PC ohne nachträgliche Konfiguration; die Ergebnisanzeige auch im Profil „Öffentlich“, nur für das lokale Subnetz. Unter Windows am 03.12.2026 geprüft ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)). Erschienen mit 0.5.2 | [#141](https://github.com/richtertoralf/winlaufen-web/pull/141) |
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
