# Sprecher-Web — Dokumentationsübersicht

Jedes Thema hat einen primären Ort. Jedes Anwenderdokument richtet sich an eine
Lesergruppe und verweist für alles Weitere auf die jeweilige Referenz.

## Anwender

| Dokument | Leser | Primärer Inhalt |
|---|---|---|
| [README](../README.md) | Interessierte, auch Besucher der Herstellerseite von WinLaufen und WinSpringen | Produktvorstellung für WinLaufen und WinSpringen: Nutzen, Zielgruppen, Voraussetzungen, typische Einsätze, Erprobungsstand, Download, Lizenz |
| [Kurzanleitung](KURZANLEITUNG.md) | Zeitnehmer und Vereinshelfer ohne IT-Fachkenntnisse | Installation unter Windows auf dem PC mit WinLaufen oder WinSpringen oder einem eigenen Rechner, Inbetriebnahme bei jedem Wettkampf, Aktualisierung, Passwort, Deinstallation |
| [Bedienerhandbuch](BEDIENERHANDBUCH.md) | Stadionsprecher, Zeitnehmer, Veranstalter | Wettkampfbetrieb nach Aufgaben: Ergebnisanzeige, Verbindung zu WinLaufen oder WinSpringen, Startliste, Anzeige und Bereitstellung, Ablauf am Wettkampftag, Hilfe bei Störungen, Pflege |

Zuschauer bekommen nur die Adresse der Ergebnisanzeige; für sie gibt es kein
eigenes Dokument.

## IT-Verantwortliche und technisch versierte Anwender

| Dokument | Primärer Inhalt |
|---|---|
| [Installation und Administration](INSTALLATION.md) | technische Referenz: Releasepakete unter Windows und Linux, Upgrade, Rollen, Plattformen, Pfade, Dienste, Netzwerk, Firewall, Zeitzone, Weitere Übertragung und Freigabe, Fehlerdiagnose, Deinstallation und verbindliche Einsatzgrenzen |
| [Cloud-Kurzanleitung](QUICKSTART_CLOUD.md) | zusätzlicher temporärer Internetserver; verweist für allgemeine Betriebsdetails auf die Installation |

## Entwickler und Integratoren

| Dokument | Primärer Inhalt |
|---|---|
| [API](API.md) | Read API für eigene Anwendungen: verfügbare Daten, Abruf über REST und Ereignisstrom, Felder, Zeitmodell und Grenzen |
| [Entwicklung](DEVELOPMENT.md) | Voraussetzungen, Quellcode-Build, Entwicklungsinstallation, Git-Update, Entwicklungsbetrieb, Tests und technische Namen |
| [Architektur: Ist-Stand](ARCHITECTURE.md) | Umsetzung und Modulgrenzen; zusammen mit den Architekturentscheidungen lesen |
| [Architekturentscheidungen](MODULAR_ARCHITECTURE.md) | verbindliche Architektur, interne Zustands- und Transportkonzepte, interne Schnittstellen (Web Viewer, Browser-WebSocket, Bridge-Ingest, Bridge Control) sowie Begründungen |
| [WinLaufen-Protokoll](WINLAUFEN_PROTOCOL.md) | Quellprotokoll von WinLaufen und WinSpringen, reale Telegrammbelege und Datenfluss laut [WinLaufen-Handbuch](referenz/Handbuch%20WinLaufen%2021.0.pdf) |
| [Produktspezifikation](PRODUCT_SPEC.md) | fachlicher Umfang, Anforderungen, technische Rahmenbedingungen, Oberflächenregeln und [Sprache der WinLaufen-Fachbegriffe](PRODUCT_SPEC.md#18-sprache-und-winlaufen-fachbegriffe) |
| [Abnahmetests](SMOKE_TESTS.md) | manuelle Tests, historische Testprotokolle und reale Nachweise |
| [Technischer Projektstatus](STATUS.md) | Versionshistorie, offene Punkte und Grenzen des Abnahmestands |
| [Release](RELEASE.md) | Paketerzeugung und Veröffentlichung für Maintainer |
| [Installerentwicklung](../installer/README.md) | Aufbau und Tests der Installerskripte |

Beim Ergänzen der Dokumentation ausführliche Inhalte an diesem primären Ort
pflegen und von anderen Seiten verlinken. Nutzeranleitungen enthalten keine
Entwicklerinstallation; technische Integrationsdetails stehen in API.md.
