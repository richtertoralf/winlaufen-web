# Sprecher-Web — Produktspezifikation

Zielgruppe: Entwickler und Integratoren.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

## 1. Zweck

Sprecher-Web ist eine kleine, quelloffene Bridge für WinLaufen und WinSpringen.

Es ist **keine Web-Version der Wettkampfsoftware WinLaufen oder WinSpringen**.
Die Anwendung verbindet sich read-only mit der bestehenden
Sprecher-PC-Schnittstelle des WinLaufen- oder WinSpringen-PCs und stellt die
dort gelieferten Live-Ergebnisdaten in einer modernen, responsiven
Browseroberfläche bereit.

Der sichtbare Produktname ist **Sprecher-Web**, angelehnt an den etablierten
WinLaufen-„Sprecher-PC". Die beiden sichtbaren Oberflächen heißen
**Sprecher-Web – Bridge Control** und **Sprecher-Web – Live-Ergebnisse**.

Verbindliche sichtbare Benennung:

| Ort | Text |
|---|---|
| Produktname | Sprecher-Web |
| Untertitel der öffentlichen Live-Oberfläche | Live-Ergebnisse aus WinLaufen und WinSpringen |
| Browsertitel der öffentlichen Oberfläche | Live-Ergebnisse · Sprecher-Web |
| Browsertitel der Veranstalteroberfläche | Bridge Control · Sprecher-Web |

„Sprecher-PC" bleibt die Bezeichnung der originalen WinLaufen-Anwendung bzw.
ihrer Schnittstelle und wird nicht umbenannt. Technische Namen wie
`winlaufen-web-*` bleiben aus Kompatibilitätsgründen unverändert.

Bestätigt am 30.11.2026 (#106): **Sprecher-Web ist der einzige Anzeigename**,
in den Oberflächen, in README und Anwenderdoku und in den sichtbaren
Einträgen unter Windows (Startmenü: „Sprecher-Web – …“). Die Beschreibung lautet
„Live-Ergebnisse aus WinLaufen im Browser“. Der Name enthält bewusst nicht den
Produktnamen des Herstellers: Sprecher-Web ist eine unabhängige Ergänzung zu
WinLaufen.

Technische Namen bleiben unverändert, auch wenn sie anders lauten: das
Repository und das Kommando `winlaufen-web`, die Linux-Pfade, unter Windows
die Ordner `C:\Program Files\WinLaufen Web` und `C:\ProgramData\WinLaufen Web`
sowie die geplanten Aufgaben „WinLaufen Web Bridge“ und „WinLaufen Web Live
Server“, außerdem der Quelltyp `winlaufen-web` in den Profilen anderer
Anwendungen. Die README sagt das in einem Satz.

WinSpringen/NK heißt in der Anwenderdoku einfach „WinSpringen“. Es gibt dafür
keinen eigenen Produktnamen und keine eigenen Einrichtungsschritte: Die Quelle
wird wie WinLaufen über die Sprecher-PC-Schnittstelle verbunden. Wo diese
Spezifikation WinLaufen als Quelle nennt, gilt sie für WinSpringen ebenso.
Abweichungen nennt sie ausdrücklich: WinSpringen sendet keine Uhr
([§13](#13-verbindungszustand)), eine Startliste daraus gibt es noch nicht
(#243), und der Sprungwettkampf hat eigene Spalten ([§5](#5-unterstützte-sportarten)).

Die Open-Source-Version soll einfach genug sein, dass Sportvereine sie ohne
zusätzliche Serverinfrastruktur und ohne laufende Kosten einsetzen können.

## 2. Produktprinzip

WinLaufen bleibt das autoritative Wettkampfsystem, ebenso WinSpringen.

Sprecher-Web:

- liest Daten aus WinLaufen oder WinSpringen,
- normalisiert den empfangenen State,
- verteilt vollständige kanonische Snapshots an konfigurierte Live Server,
- veröffentlicht den Published State über HTTP und WebSocket des Live Servers,
- stellt die Daten im Browser dar,
- schreibt niemals Wettkampfdaten nach WinLaufen zurück.

Alle dokumentierten Wettkampfwerte aus WinLaufen sind autoritativ und bleiben
Strings, wo die Wire-Daten Strings liefern. Die Bridge validiert, korrigiert,
normalisiert, interpretiert, sortiert und ersetzt keine Uhrzeiten, Ränge,
Startnummern, Laufzeiten, Rückstände, Schießergebnisse, Namen, Vereine,
Verbände, Tabellenheader, Zellen oder Current-Finish-Werte anhand fachlicher
Plausibilität. Protokollstruktur, Java-Typen, Marker und technische
Ressourcensicherheit werden weiterhin geprüft.

WinLaufen behält die sportfachliche Datenhoheit (Produktverantwortlicher,
06.12.2026, [#189](https://github.com/richtertoralf/winlaufen-web/issues/189)).
Empfangene Ergebnisse und nachträgliche Änderungen gelten als maßgeblicher
Stand, sobald WinLaufen sie sendet. Sprecher-Web rechnet keine eigenen
Strafzeiten und keine Gesamtwertung, auch keine Summe über die Heats eines
Techniksprints und keine Zielzeit aus Startzeit und `Gesamtzeit`. Alle
gelieferten Startzeiten, beim Techniksprint die aller Heats, bleiben in Bridge
Control erhalten. Veröffentlicht, in der Read API wie in der öffentlichen
Startlistenansicht, werden die Startzeiten eines Heats erst, wenn er freigegeben
ist ([#199](https://github.com/richtertoralf/winlaufen-web/issues/199),
[Startlistenfreigabe](#startlistenfreigabe)).

### Datenwege

Verbindlich nach [#201](https://github.com/richtertoralf/winlaufen-web/issues/201)
und [#204](https://github.com/richtertoralf/winlaufen-web/issues/204)
(Produktverantwortlicher, 07.12.2026):

- **Priorität 1 ist die Sprecher-PC-Schnittstelle.**
  - LIVE-Daten, Ergebnisse und Korrekturen gelten mit dem Empfang.
  - Sie brauchen keine Freigabe und hängen nicht von einer Startliste ab.
  - Ein aktueller Stand ist kein offizielles Endergebnis, solange die Quelle das
    nicht liefert.
- **Startlisten sind eine optionale Ergänzung**, aus Startlisten-Export oder
  Wettkampfdatei.
  - Sie sind Momentaufnahmen und beschreiben den Sollzustand, nicht die
    tatsächlichen Starts.
  - Geplante und erfasste Startzeiten sind fachlich verschieden. Eine geplante
    Startzeit wird nie als gemessener Start ausgegeben.
- **Normale Wettkämpfe:** Der Import veröffentlicht die Startliste ohne weiteren
  Schritt.
  - Angaben des Bedieners braucht es nur bei mehrdeutigen Daten
    ([Startlistenfreigabe](#startlistenfreigabe)).
  - Nicht freigegebene Planungsdaten erreichen weder den Live Server noch die
    Read API. Sie lösen keine automatische Produktion aus.
- **Kein Weg verdrängt einen anderen.**
  - Fehlen, Änderung oder Rücknahme einer Startliste beeinträchtigt LIVE und
    Ergebnisse nicht.
  - Ergänzende Daten überschreiben den Stand der Sprecher-PC-Schnittstelle
    nicht.
  - Mehrere Wege erzeugen keine doppelten Teilnehmer, Starts oder Einläufe.
- **Für alle Wege gilt:**
  - Abnehmer brauchen keine eigene Logik je Weg.
  - Vollständige Wettkampfdateien und nicht veröffentlichte personenbezogene
    Daten gehen nicht an den Live Server.
  - Die Grundsätze gelten für Ergebnisanzeige, Read API, gfx-engine, LPE und
    externe Abnehmer.
- **RaceControl und FIS Live Results bleiben dem Veranstalter** (Produktverantwortlicher,
  16.12.2026; Untersuchung in [#204](https://github.com/richtertoralf/winlaufen-web/issues/204)).
  - Sprecher-Web setzt sie nicht voraus und belegt keines ihrer Ziele. WinLaufen
    lässt dafür nur ein Ziel einstellen; die eigenständige Nutzung durch den
    Veranstalter darf nicht beeinträchtigt werden.
  - Was nur diese Wege liefern, etwa Status je Startnummer sowie Wettkampf- und
    Wetterangaben, erbittet Sprecher-Web über die Sprecher-PC-Schnittstelle
    ([#227](https://github.com/richtertoralf/winlaufen-web/issues/227)).
  - Verbesserungen an der Sprecher-PC-Schnittstelle kommen so auch dem
    Original-Sprecher-PC zugute.

### Minimale Komplexität für den Veranstalter

Verbindlicher Produktgrundsatz, festgelegt vom Produktverantwortlichen am
02.12.2026 ([#129](https://github.com/richtertoralf/winlaufen-web/issues/129)), im Wortlaut:

> Die Veranstalter haben bereits ausreichend organisatorische und technische
> Aufgaben bei der Vorbereitung und Durchführung ihrer Wettkämpfe. Sprecher-Web
> muss sich möglichst ohne zusätzlichen Aufwand in den bestehenden
> Wettkampfablauf integrieren.
>
> Unser angestrebtes Bedienkonzept:
>
> - Download und Installation im lokalen Standardbetrieb möglichst innerhalb von 60 Sekunden.
> - Möglichst wenige Entscheidungen und Eingaben während der Installation.
> - Sinnvolle Voreinstellungen für den üblichen Vereinswettkampf.
> - Automatischer Start der Anwendung nach der Installation und beim späteren Einschalten des Rechners.
> - Möglichst einfache Verbindung zur vorhandenen WinLaufen-Installation.
> - Direkt nutzbare Ergebnisanzeige im Browser.
> - Bereitstellung der Ergebnisadresse als URL und QR-Code.
> - Stadionsprecher, Trainer, Sportler und Zuschauer benötigen weder eine Installation noch eine Anmeldung oder Bedienungsanleitung.
>
> Insbesondere die Ergebnisanzeige muss so intuitiv gestaltet sein, dass
> Zuschauer nach dem Scannen des QR-Codes ohne weitere Erklärungen den
> Wettkampf live verfolgen können.
>
> Nur besondere Betriebsvarianten wie die Einrichtung eines zusätzlichen
> Internetservers, HTTPS-Zertifikate oder spezielle Netzwerkkonfigurationen
> rechtfertigen einen höheren Einrichtungsaufwand.
>
> Dieser Grundsatz gilt für die gesamte weitere Produktentwicklung, die
> Benutzeroberflächen, die Installationsprogramme und die
> Anwenderdokumentation.
>
> **Komplexität darf innerhalb der Software existieren, aber möglichst nicht
> beim Anwender ankommen.**

Ergebnisadresse, QR-Code und Erreichbarkeit gelten als ein Anwenderablauf:

> Der Veranstalter installiert Sprecher-Web, stellt die Verbindung zu WinLaufen
> her und gibt den Zuschauern den QR-Code. Damit muss seine Aufgabe
> grundsätzlich erledigt sein.

**Prüffrage für jeden Entwicklungsvorschlag:** Verringert er den Aufwand für
den Veranstalter tatsächlich, oder erzeugt er unnötige zusätzliche Komplexität?

Das Bedienkonzept ist ein Ziel, nicht der Stand jeder Version. Den Stand vor
0.5.1 je Ziel und die offenen Hürden hält [#129](https://github.com/richtertoralf/winlaufen-web/issues/129) fest; die
Reihenfolge der Umsetzung steht in [PRIORITAETEN.md](PRIORITAETEN.md). Heute
ist zum Beispiel die Installationsdauer nicht gemessen.

### Wettkampfdaten vor Technik, auf jeder Bildschirmgröße

Zwei verbindliche Produktgrundsätze, festgelegt vom Produktverantwortlichen am
06.12.2026 ([#188](https://github.com/richtertoralf/winlaufen-web/issues/188)), im Wortlaut:

> **1. Minimale Bildschirmfläche für technische Statusanzeigen**
>
> Verbindungszustände durch kleine, verständliche Statussymbole darstellen.
> Ausführliche Informationen bei Bedarf durch Antippen zugänglich machen.
> Störungen müssen weiterhin eindeutig erkennbar sein. Die Wettkampfdaten
> haben Vorrang vor technischen Informationen.
>
> **2. Responsive Darstellung ohne Informationsverlust**
>
> Eine kleinere Bildschirmfläche darf den Zugang zu öffentlich
> bereitgestellten Wettkampfdaten nicht einschränken.
>
> Race Result (my.raceresult.com) dient als funktionaler Maßstab:
>
> - Kompakte Tabellenstruktur beibehalten.
> - Spalten abhängig vom verfügbaren Platz und ihrer fachlichen Bedeutung priorisieren.
> - Bei Bedarf wichtige Informationen mehrzeilig darstellen.
> - Ausgeblendete Informationen durch aufklappbare Teilnehmerdetails zugänglich machen.
> - Kein erzwungenes Querformat oder horizontales Scrollen.
> - Möglichst viele Teilnehmer gleichzeitig sichtbar halten.
> - Geöffnete Details bei Live-Aktualisierungen erhalten.
>
> Beide Grundsätze gelten für Startliste, LIVE und Ergebnisse bei sämtlichen
> Wettkampfformen.
>
> Wir wollen Race Result hinsichtlich Funktionalität und Bedienbarkeit
> mindestens erreichen, möglichst übertreffen, dabei unser eigenes Design
> beibehalten.

Wie die Web View sie umsetzt, beschreiben [§10](#10-web-view) und
[§13](#13-verbindungszustand) ([#188](https://github.com/richtertoralf/winlaufen-web/issues/188)). Ob Zuschauer sie ohne Anleitung bedienen,
zeigt erst ein Versuch mit echten Personen ([#208](https://github.com/richtertoralf/winlaufen-web/issues/208)).

### Einsatzrealität und Verhältnismäßigkeit

Produktgrundsatz, festgelegt vom Produktverantwortlichen am 12.12.2026, im
Wortlaut; ausgelassen ist nur, was die unten genannten Stellen schon regeln:

> Sprecher-Web ergänzt WinLaufen und WinSpringen im realen Wettkampfbetrieb.
> Die Anwendungen sind über Jahrzehnte gewachsen und ermöglichen
> Sportvereinen die eigenständige und kostengünstige Organisation
> unterschiedlichster Wettkämpfe.
>
> Typische Einsatzorte sind Vereinswettkämpfe, regionale Meisterschaften,
> Nachwuchswettkämpfe und nationale Wettbewerbe. Die Organisation erfolgt
> vielfach durch ehrenamtliche Helfer und erfahrene Zeitnehmer mit begrenzten
> personellen, technischen und finanziellen Ressourcen. Sprecher-Web soll
> diese bewährten Strukturen unterstützen, nicht ersetzen.
>
> - Möglichst alle bereits vorhandenen und zur Veröffentlichung vorgesehenen
>   Wettkampfdaten für Sprecher, Zuschauer, Veranstalter und
>   Medienproduktionen über die gemeinsamen Datenwege nutzbar machen.
> - Wiederkehrende Tätigkeiten automatisieren und den Zeitnehmer entlasten.
> - Seltene Ausnahmesituationen mit einfachen, verständlichen und
>   zuverlässigen Bedienmöglichkeiten beherrschbar machen, sofern zumutbar.
> - Bekannte Grenzen der Herstellerprogramme akzeptieren, sofern sie den
>   vorgesehenen Einsatz nicht wesentlich beeinträchtigen.
> - Keine zusätzliche Komplexität für theoretische Anforderungen ohne
>   nachgewiesenen praktischen Bedarf schaffen.
>
> Bei Erweiterungen, Fehlern und Untersuchungsaufträgen sind Häufigkeit,
> konkrete Auswirkungen, bestehende Bedienmöglichkeiten, praktischer Nutzen
> und langfristiger Wartungsaufwand gemeinsam zu betrachten. Schwerwiegende
> Fehler wie erheblicher Datenverlust, falsche Ergebnisdarstellungen und
> Sicherheitsprobleme sind unabhängig von ihrer Häufigkeit gesondert zu
> bewerten. Tests sollen typische vollständige Wettkampfabläufe und
> realistische Betriebsstörungen abdecken; seltene Sonderfälle gezielt, wenn
> Risiko, Auswirkungen oder konkreter Bedarf dies rechtfertigen.
>
> Ziel ist nicht die vollständige technische Beherrschung jeder denkbaren
> Wettkampfsituation, sondern eine zuverlässige, verständliche und wartbare
> Anwendung mit größtmöglichem Nutzen für den tatsächlichen Sportbetrieb.

Die einfache Installation und Nutzung regelt
[Minimale Komplexität für den Veranstalter](#minimale-komplexität-für-den-veranstalter),
die Datenhoheit der Herstellerprogramme der Anfang dieses Abschnitts. Welche
Grenzen akzeptiert sind, etwa ein Lauf über Mitternacht und höchstens 2000
Teilnehmer, steht in [PRIORITAETEN.md](PRIORITAETEN.md) und
[#227](https://github.com/richtertoralf/winlaufen-web/issues/227).

## 3. Unterstützte Deployment-Topologie

Die Bridge muss beide normalen Deployment-Varianten unterstützen.

### 3.1 Separater Bridge-Rechner

Bevorzugter Betriebsaufbau:

WinLaufen läuft auf dem Zeitnahme-Rechner.

Sprecher-Web läuft auf einem anderen Windows- oder Linux-Rechner im selben LAN
und verbindet sich über TCP-Port 4444 mit dem WinLaufen-Rechner.

Auf dem Zeitnahme-Rechner muss keine Software dieses Projekts installiert werden.

### 3.2 Gleicher Rechner

Für Vereine mit nur einem Rechner darf Sprecher-Web direkt auf dem
Windows-Rechner laufen, auf dem auch WinLaufen läuft.

In diesem Fall ist die Quelle normalerweise `localhost:4444`.

Beide Varianten sind gleichwertig unterstützte Konfigurationen. **All-in-One**
bedeutet Bridge und Live Server auf einem Rechner, nicht zwingend WinLaufen auf
demselben Rechner. Der All-in-One-Rechner kann daher der WinLaufen-PC, ein
Sprecher-PC, ein separater LAN-PC oder ein Raspberry Pi sein. **Bridge only**
und **Presentation Node** trennen die beiden Runtimes auf unterschiedliche
Rechner; siehe [INSTALLATION.md](INSTALLATION.md).

## 4. Unterstützte Plattformen

- Windows x64 (Windows 11)
- Linux amd64 und arm64 (Debian, Ubuntu 24.04/26.04, Raspberry Pi OS)

Releasepakete gibt es für Windows x64 und Linux amd64; auf ARM gilt der Weg
über den Quellcode ([INSTALLATION.md](INSTALLATION.md#unterstützte-plattformen)).

Der Code muss plattformneutral bleiben, wo immer das technisch möglich ist.

## 5. Unterstützte Sportarten

Verifiziert und unterstützt:

- Laufwettkämpfe aus WinLaufen, auch Staffel, Techniksprint, Alpine
  Fahrformen und Target Sprint; beim DSV-Sprint seit 0.6.1 die Heats je
  Gruppe in den Ergebnissen (#203). Die
  Finalläufe des KO-Sprints und die Startaufstellung einer Gruppe vor dem
  Start kommen nicht über die Schnittstelle.
- Biathlon aus WinLaufen
- Skispringen aus WinSpringen (Sprungwettkampf), seit 0.6.0 in LIVE und
  Ergebnissen; belegt mit Mitschnitten der Herstellerdemo (#225). Eine
  Startliste aus WinSpringen gibt es noch nicht (#243). Teamspringen und
  NK-Team sind nicht geprüft. Der Langlauf der Nordischen Kombination ist ein
  eigener Wettkampf mit eigenen Startnummern; Sprung und Lauf werden nicht
  verbunden.

Was WinSpringen nicht liefert (Haltungsnoten, Punkte je Sprung, Wind- und
Lukenpunkte, Uhr), zeigt Sprecher-Web nicht und berechnet es nicht.

## 6. Lokale Webanwendung

Die lokale Webanwendung ist ein vollwertiges Produktmerkmal.

Sie muss funktionieren:

- auf localhost,
- von anderen Geräten im selben LAN,
- ohne Internetzugang,
- mit mehreren Browser-Clients gleichzeitig.

Die modulare lokale Installation stellt dafür bereit:

- eingebetteten HTTP-Server,
- WebSocket-Live-Updates,
- vollständigen Initialsnapshot über WebSocket,
- State-Abruf über HTTP für Diagnose und Fallback,
- Bridge Control auf der Bridge,
- Web View auf dem Live Server.

Fester WinLaufen-Web-Portblock:

- HTTP: `0.0.0.0:44440`
- WebSocket: `0.0.0.0:44441`

Bridge Control verwendet standardmäßig `0.0.0.0:44442`. Ist einer der eigenen
Ports einer Runtime bereits belegt, bricht diese Runtime mit einer klaren
Fehlermeldung ab und wählt keinen Ersatzport.

| Quelle | Ziel | Protokoll/Port | Zweck |
|---|---|---|---|
| Bridge | WinLaufen-PC | TCP 4444 | WinLaufen Sprecher-PC-Protokoll |
| Viewer | Live Server | TCP 44440 | Web View / Public HTTP / API |
| Browser | Live Server | TCP 44441 | Live WebSocket |
| Bridge | Live Server | TCP 44441 | authentifizierter Bridge-Ingest |
| Admin | Bridge | TCP 44442 | Bridge Control |

TCP 4444 ist ein festes ausgehendes Bridge-Ziel und kein lokaler
WinLaufen-Web-Listener. Der Live Server besitzt weiterhin genau einen
WebSocket-Listener auf 44441; Browser und Ingest werden über Pfade und
unterschiedliche Handshake-Regeln getrennt.

### Oberfläche

Bridge Control und Web View folgen dem gemeinsamen UI-Standard der
technischen Bedienoberflächen von RICHTER.PROJECTS:

- Farben, Schrift und Radius kommen aus `ui-tokens.css` Version 1.1
  (SHA-256 `3e998edb97ebc0d7e38ebbe663a64c602c4d8eb1eacf2e4c432eb50c68d4159c`),
  unverändert in beide Module kopiert. Ein Test vergleicht die Prüfsumme; eine
  neue Version ersetzt Datei und Prüfsumme im selben Pull Request.
- Außerhalb dieser Datei steht kein Farbwert, ausgenommen der Block
  „Fachfarben“ der Web View für den aktuellen Einlauf.
- Vorgabe ist hell. Die Schaltfläche „Dunkel“/„Hell“ im Kopf wechselt ohne
  Neuladen und speichert die Wahl je Browser in `localStorage` unter
  `rp-mode`; kein Serverzustand, kein Wechsel nach Betriebssystem.
- Zustände stehen immer als Wort; Farbe ist nie der einzige Bedeutungsträger.

Beim Upgrade einer vormodularen Konfiguration bleiben WinLaufen-Host,
Presentation-Werte und der frühere LOCAL-Output erhalten; der alte
Browser-WebSocket-Port wird zum Port des lokalen Ingest-Endpunkts. Der alte
HTTP-Port gehört nun zum separaten Live-Server-Prozess und kann nicht in die
Bridge-Konfiguration migriert werden. Die Bridge meldet ihn deshalb beim Start
als Hinweis mit der passenden Live-Server-Option.

## 7. Installation und Runtime-Konfiguration

Installation und Netzwerk-/Runtime-Konfiguration sind strikt getrennt.

Der Installer fragt ausschließlich die Rolle des Rechners (Installationsprofil) ab: **All-in-One**,
**Bridge only** oder **Presentation Node**. Er fragt zu keinem Zeitpunkt nach
WinLaufen-IP-Adressen, Target-IP-Adressen, Hostnamen, URLs oder WSS-Zielen und
blockiert die Installation nicht, wenn diese Angaben noch unbekannt sind.

All-in-One ist der Standard für einen Rechner im lokalen Netz. Wenn dieser
zugleich der WinLaufen-PC ist, muss es ohne weitere Konfiguration funktionieren:
die Bridge erwartet WinLaufen unter `127.0.0.1:4444` und der lokale Live Server
ist als reguläres Output Target vorkonfiguriert. Auf einem separaten
All-in-One-Rechner wird nur der WinLaufen-Host nachträglich in Bridge Control
angepasst. Viewer dürfen über LAN/WLAN zugreifen.

Eine vorhandene Veranstalterkonfiguration wird bei einer Neuinstallation oder
einem Upgrade nicht überschrieben. Exakt frühere Installer-Netzwerkdefaults
werden auf den festen Portblock migriert.

Der Installer prüft vor dem Start ausschließlich die für die Rolle benötigten
lokalen Listenerports und validiert danach Dienste, Listener und lokale
HTTP-Erreichbarkeit. Fehler dieser lokalen Installationsintegrität sind harte
Installationsfehler. Erst danach diagnostiziert er Quelle und konfigurierte
Output Targets über den vorhandenen Runtime-Status. Ein nicht erreichbarer
WinLaufen-PC, ein getrenntes externes Target oder ein noch nicht verbundener
lokaler All-in-One-Datenpfad ist kein Installationsfehler; die Installation
bleibt erfolgreich und der Zustand wird als Hinweis oder Warnung gemeldet.
Ein Presentation Node benötigt bei der Installation keine verbundene Bridge.

Linux-Installer verändern keine Firewall. Windows-Installer erfordern eine
Administrator-PowerShell und legen nur profilabhängige eingehende TCP-Regeln für
Private-/Domain-Netze an; der Uninstaller entfernt nur diese eigenen Regeln.

## 8. Bridge Control

Bridge Control konfiguriert und zeigt den Bridge-Zustand.

Die Seite folgt dem Ablauf aus Sicht des Bedieners (#133, Entscheidung vom
07.12.2026). Fortlaufend nummeriert steht, was für einen Wettkampf in dieser
Reihenfolge zu tun ist, je mit einem Satz, warum: WinLaufen verbinden, Neuer
Wettkampf (nur beim Wechsel), Startliste oder Wettkampfdatei importieren,
Startzeiten der Heats freigeben (nur bei Heats; sonst rücken die Nummern
auf), Veranstaltung prüfen (mit dem, was gerade angezeigt wird), Darstellung
prüfen, Live-Ergebnisse weitergeben. Getrennt steht, was nur bei Bedarf
gebraucht wird: weitere Übertragung und Wartung. Ein geänderter Abschnitt
zeigt „Nicht gespeichert“, bis er gespeichert ist. Die Bereiche stehen
nebeneinander, sobald die Breite reicht; ein 16:9-Bildschirm mit Full HD zeigt
die Seite ohne Scrollen. Die Version steht einmal, in der Statusleiste. Die
Kopfzeile mit Zustand von WinLaufen und Wettkampfzeit bleibt beim Blättern
stehen. Jeder Abschnitt speichert für sich und ändert nur seine eigenen
Felder. „Neuer Wettkampf …“ ist nach dem UI-Standard eine kritische Handlung:
rot umrandet, mit der Rückfrage in derselben Kachel.

Mindestens vorhanden:

- die Adressen der Live-Ergebnisse zum Weitergeben (letzter Schritt), von der Bridge
  ermittelt, mit Kopieren, QR-Code, Speichern, Drucken und Hinweisen zur
  Erreichbarkeit (#126; Ableitung in
  [INSTALLATION.md](INSTALLATION.md#ergebnisadressen-in-bridge-control)),
- WinLaufen-Host/IP,
- am unteren Rand eine Statusleiste mit der installierten Version und dem
  Hinweis auf eine neuere (#13; Prüfung in
  [INSTALLATION.md](INSTALLATION.md#37-hinweis-auf-neue-versionen-in-bridge-control)),
- WinLaufen-Verbindungszustand,
- aktuelle WinLaufen-Uhr,
- unabhängig aktivierbare Output Targets und deren Runtime-Zustand,
- die eine Presentation Config, mit Titel, Ort und Datum der Veranstaltung
  (#193): Der Bediener darf die Werte der Wettkampfdatei überschreiben und ohne
  Wettkampfdatei selbst eintragen; ein leeres Feld übernimmt den Wert aus der
  Datei. Eine neue Wettkampfdatei und „Neuer Wettkampf“ löschen die Einträge,
  damit kein Titel des vorigen Wettkampfs über dem nächsten steht; ein
  Startlisten-Export ohne Veranstaltung lässt sie stehen,
- der Schalter für die [Rohdatenaufzeichnung](#rohdatenaufzeichnung) im
  Abschnitt „WinLaufen verbinden“ (#26).

**Mehrere Browser zugleich (#229):** Maßgeblich ist der gespeicherte Stand der
Bridge, nicht der eines Browsers. Bridge Control lässt sich ohne exklusive
Sitzung von mehreren Browsern und Rechnern zugleich bedienen, mit demselben oder
mit verschiedenen Konten; fällt ein Bedienrechner aus, geht es an einem anderen
sofort weiter, ohne Abmeldung oder Freigabe. Jede offene Seite übernimmt, was
anderswo gespeichert wurde, auch nach einer Unterbrechung der Verbindung. Eigene,
noch nicht gespeicherte Eingaben bleiben dabei stehen; der Abschnitt sagt dann,
dass inzwischen anderswo gespeichert wurde, und erst ein erneutes „Speichern“
ersetzt den neueren Stand. Abschnitte, die verschiedene Bediener ändern,
behindern einander nicht. Für die Heat-Freigabe gilt dasselbe; eine neu
importierte Startliste verwirft eine offene Auswahl mit Hinweis.

TCP-Port 4444 ist der Protokollstandard und muss in der normalen Oberfläche
nicht prominent sein.

### Rohdatenaufzeichnung

Für die Fehlersuche nach einem Wettkampf zeichnet die Bridge auf Wunsch auf,
was WinLaufen über TCP 4444 sendet (#26). Ein unerklärliches Telegramm lässt
sich so nachträglich nachvollziehen, und die Aufzeichnung dient danach als
Testquelle.

- **Schalter:** „Rohdaten aufzeichnen“ in Bridge Control, Abschnitt
  „WinLaufen verbinden“, gespeichert als `source.recording`. Standardmäßig aus;
  dann schreibt die Bridge nichts und verhält sich wie ohne diese Funktion.
- **Je Verbindung zwei Dateien:** `winlaufen-<UTC-Zeit>.bin` mit den
  unveränderten Bytes ab dem ersten (`aced0005`), im selben Format wie die
  Testaufzeichnungen, und `winlaufen-<UTC-Zeit>.times` mit einer Zeile je
  gelesenem Abschnitt: wie viele Bytes bis dahin angekommen sind und wann (UTC).
  Ablage: [INSTALLATION.md](INSTALLATION.md#5-verzeichnisse).
- **Beginn und Ende:** Eine Aufzeichnung beginnt mit ihrer Verbindung, weil ein
  Teil ohne den Anfang des Java-Serialisierungsstroms nicht lesbar ist.
  Einschalten verbindet deshalb neu mit WinLaufen; Ausschalten beendet die
  laufende Aufzeichnung sofort. Eine Verbindung ohne ein einziges Byte hinterlässt
  keine Datei.
- **Größengrenze:** Alle Aufzeichnungen zusammen bleiben unter 1 GiB. Für Platz
  löscht die Bridge die ältesten abgeschlossenen. Passt die laufende allein
  nicht mehr, endet sie dort; die Verbindung bleibt. Geteilt wird eine
  Aufzeichnung nie.
- **Störungen:** Ein Schreibfehler beendet die Aufzeichnung, nie die
  Verbindung. Bridge Control zeigt die laufende Datei, das Verzeichnis und den
  Grund, wenn eine Aufzeichnung vorzeitig endete.
- **Verworfene Anwendungsdaten** (#22) nennt das Log der Bridge bei laufender
  Aufzeichnung mit Datei und Byteposition. Weil die Deserialisierung
  vorausliest, liegt das verworfene Objekt vor dieser Position.
- **Nur lokal:** Die Dateien enthalten die Teilnehmerdaten aus WinLaufen. Sie
  bleiben auf dem Rechner der Bridge; nichts davon geht an den Live Server.
  Die Bridge liest sie nie zurück. Lesen können sie nur das Konto der Bridge
  und Administratoren
  ([Berechtigungen](INSTALLATION.md#7-geheimnisse-und-berechtigungen)).
- **Wiedergabe:** Ein eigenes Programm spielt eine Aufzeichnung als Ersatz für
  WinLaufen aus ([DEVELOPMENT.md](DEVELOPMENT.md#aufzeichnungen-wiedergeben)).
  Die Bridge kennt keinen Wiedergabemodus.

## 9. Output Targets

Jedes Target hat einen dieser Typen:

- LOCAL
- SELFHOST
- RICHTER_PROJECTS

Targets sind nicht exklusiv. Eine Bridge darf mehrere Targets bedienen,
einschließlich mehrerer Targets desselben Typs. Jedes aktivierte Target
verwendet eine eigene ausgehende WebSocket-Verbindung, einen eigenen
Retry-Zustand und eine eigene Full-Snapshot-Resynchronisation. LOCAL nutzt
denselben Adapter und denselben Vertrag wie entfernte Ziele.

## 10. Web View

Die Web View ist eine öffentliche Zuschaueransicht für Telefon, Tablet und
Desktop, kein Sprecher-PC-Arbeitsplatz. Ein kompakter Header und eine kompakte
Navigation lassen die verfügbare Fläche genau einer Wettkampfansicht.

Hauptnavigation:

- Startliste
- LIVE
- Ergebnisse

### Jede Bildschirmgröße

Nach den Grundsätzen aus [§2](#wettkampfdaten-vor-technik-auf-jeder-bildschirmgröße)
passen Startliste, LIVE und Ergebnisse auf jedem Bildschirm in die Breite, ohne
seitliches Scrollen und ohne Querformat. Kein öffentlicher Wert geht dabei
verloren. Die Anzeige misst nach, ob die Tabelle passt, und erkennt jede Spalte
an ihrem Kopf, wie WinLaufen ihn liefert; Sportart, Position und Gerät spielen
keine Rolle.

Jede Tabelle ist so breit wie ihr Inhalt, nie breiter als der Bildschirm, und
steht links unter Überschrift und Auswahl. Jede Spalte bekommt so viel Platz,
wie ihr längster Wert braucht; der Platz rechts daneben bleibt frei. Eine feste
Höchstbreite gibt es nicht, die Breite folgt den Daten (#133). Passt die
Tabelle nicht, geht die Anzeige Stufe um Stufe weiter, bis sie passt (#188):

| Stufe | Was sich ändert |
|---|---|
| 0 | Alle Spalten nebeneinander, jede Zeile einzeilig. |
| 0, eng | Wie Stufe 0, die Spalten rücken zusammen: schmalerer Abstand in den Zellen (#133). Ab hier bleibt der Abstand schmal, auch in den folgenden Stufen. |
| 1 | Verein, Vbd, Nation, Jahrgang, Strecke und Spalten mit unbekanntem Kopf wandern in die Teilnehmerdetails; jede Zeile bleibt einzeilig. |
| 2 | Paare in einer zweiten, kleineren Zeile: `Rückstand` unter der Zeit (`Gesamtzeit`, `Laufzeit` oder im Sprungwettkampf die Wertung `Total`), `StNr` unter `Rang`, bei einer Staffel der Läufer (`Name, Vorname`) unter `Staffel`. Verein, Vbd und Nation stehen dort unter dem Namen, in den Treffern der [Startlistensuche](#startliste) auch die Klasse. Der Name bricht um, nie ab. |
| 3 | `StNr` wandert in die Details. |
| 4 | `Schießen` und die Weiten (`1. Weite`, `2. Weite`) wandern in die Details. |

`Rang` bzw. `Startzeit`, der Name, die Zeit bzw. `Total` und `Rückstand` werden nie
ausgeblendet. Im Sprungwettkampf zählen `km/h`, `Wind` und `Luke` zu den
Spalten mit unbekanntem Kopf (Stufe 1). Eine Stufe passt, wenn nichts übersteht und der Name ab Stufe 2
mindestens das Neunfache der Schriftgröße bekommt. Die Stufe wird neu bestimmt,
wenn sich Breite oder Spalten ändern. Ein neues Ergebnis beginnt bei der
bisherigen Stufe und erhöht sie nur, wenn die Tabelle nicht mehr passt; so
springt sie während eines Rennens nicht.

**Lesegröße:** Die Tabellen haben ab 768 px Fensterbreite (Tablet, Notebook,
Monitor) 18 px Schrift, darunter 16 px, auf Telefonen im Hochformat (bis
520 px) 13 px. Spaltenköpfe, zweite Zeile und Details wachsen mit (#133). Die
Schrift richtet sich nur nach diesen Breiten, nicht stufenlos nach dem
Fenster: So vergrößert der Browser-Zoom (Strg und Plus, Strg und 0 zurück)
jede Tabelle gleichmäßig, und die Stufen passen sich dabei an. Eine eigene
Einstellung für die Schriftgröße gibt es nicht. Die Arbeitsstättenverordnung
verlangt eine individuell einstellbare Zeichengröße; diese Aufgabe erfüllt der
Zoom, ohne andere Betrachter zu beeinflussen. Maßstab für die Grundschrift ist
die Zeichenhöhe nach DGUV Information 215-410 und ASR A6: Großbuchstaben
erscheinen unter 22 bis 31 Bogenminuten, also mit Sehabstand/155 bis
Sehabstand/110. 18 px ergeben auf üblichen Notebooks 2,9 bis 3,3 mm, genug
für etwa 45 bis 50 cm (16 px: 2,5 bis 2,8 mm). Für einen größeren Abstand sieht das
[Bedienerhandbuch](BEDIENERHANDBUCH.md#vom-sprecher-pc-zu-sprecher-web) den
Zoom vor.

**Niedrige Fenster:** Ist das Fenster höchstens 800 px hoch (ab 521 px
Breite), werden Kopfzeile, Reiter und Klassenzeile flacher (#133): Der
Untertitel entfällt, die Beschriftung der Wettkampfzeit steht links neben der
Zeit, Reiter und Bedienelemente sind 34 px hoch. Schrift, Reiter und
Reihenfolge bleiben gleich. Ein HD-Notebook zeigt so in LIVE mit 18 px so viele
Zeilen wie zuvor mit 16 px; der Zoom macht das Fenster logisch niedriger, die
Regel greift dann früher.

**Reduzierte Darstellung:** Ein Symbol in der Kopfzeile blendet die
Bedienelemente aus und wieder ein (#133), etwa für einen Bildschirm für
Zuschauer oder mehr Zeilen am Sprecherplatz. Ausgeblendet werden Produkttitel,
Reiter, Fußzeile, der Umschalter Hell/Dunkel, die Suche und die Pfeile zum
Blättern der Startliste. Veranstaltung, Ansicht, Klasse bzw. ihre Auswahl,
Runde oder Heat und die Tabelle bleiben; die gewählte Ansicht bleibt dieselbe.
Wettkampfzeit, Statussymbol und Umschalter stehen klein oben rechts. Bei einer
Störung steht die volle Kopfzeile mit der roten Leiste wieder da. Dasselbe
Symbol oder Escape stellt die normale Ansicht her. Der Browser merkt sich die
Wahl je Gerät wie Hell/Dunkel. Schrift und Zoom ändern sich nicht; es gibt
keine eigene Großbildanzeige und keine weitere Einstellung.

**Teilnehmerdetails:** Eine Zeile mit ausgeblendeten Werten trägt einen Pfeil.
Antippen klappt diese Werte auf, jeweils mit dem Spaltenkopf aus WinLaufen.
Geöffnete Details gehören zum Teilnehmer: In LIVE und Ergebnisse erkennt die
Anzeige ihn an der StNr in seiner Klasse, ohne StNr am Namen. Sie bleiben über
Live-Aktualisierungen und Rangwechsel offen. Bildlaufposition und
Klassenauswahl bleiben ebenfalls; nur wenn eine neue Runde mit weniger Zeilen
beginnt und die Seite dadurch kürzer wird, rückt der Browser nach oben. Was die
[öffentliche Darstellungskonfiguration](#öffentliche-darstellungskonfiguration)
abschaltet, erscheint auch in den Details nicht.

Auf breiten Bildschirmen bleibt meist Stufe 0. Die Spaltenköpfe bleiben beim
Scrollen unter den Reitern stehen. In LIVE und Ergebnisse bleibt darunter auch
die erste Zeile der Tabelle stehen, wie WinLaufen sie liefert, also der
Führende. Sie ist hellgold hinterlegt und fett; ist sie zugleich der aktuelle
Einlauf, gilt dessen Blau. Die schmale Fußzeile mit der Version steht immer
dezent am unteren Bildschirmrand und rutscht nicht mit jedem Einlauf nach. Auf
schmalen Bildschirmen bis 700 px entfällt sichtbar die Überschrift über der
Tabelle, die schon der Reiter nennt; Klassenauswahl und Blättern teilen sich
eine Zeile, das Suchfeld der Startliste steht in einer eigenen darunter.

**Veranstaltung (#193):** Über den Reitern steht eine Zeile mit Datum, Ort und
Titel, der Titel fett, für Startliste, LIVE und Ergebnisse gleich. Sie bleibt
beim Scrollen unter der Kopfzeile stehen und bricht bei langem Titel um. Die
Werte kommen aus `presentation.event`
([Schnittstellenreferenz](API.md#anzeigeeinstellungen-presentation)):

- Ein Eintrag des Bedieners in Bridge Control geht vor.
- Ein leeres Feld übernimmt den Wert aus der importierten Wettkampfdatei, aus
  dem Listenkopf „Ergebnisliste“, ist der leer, aus „Startliste“.
- Ohne Eintrag und ohne Wettkampfdatei erscheint nichts; der Live-Strom von
  WinLaufen enthält keinen Veranstaltungsnamen.

### LIVE

LIVE reagiert auf WinLaufen-Ergebnissnapshots.

Wenn ein neuer Finish-/Ergebnissnapshot eintrifft:

- den übermittelten Klassenindex verwenden, bei **jedem** Snapshot und nicht nur
  beim ersten, damit LIVE einem Klassenwechsel in WinLaufen folgt,
- das vollständige aktuelle Klassenergebnis anzeigen,
- den übermittelten Current-Finish-Index verwenden, um den aktuellen Sportler zu
  kennzeichnen,
- diese Zeile blau hervorheben wie der WinLaufen-Sprecher-PC; ein kurzes
  Aufleuchten klingt aus und entfällt, wenn der Betrachter reduzierte Bewegung
  bevorzugt. Grün bleibt dem Verbindungszustand vorbehalten,
- diese Zeile in die Mitte des sichtbaren Bereichs holen, wenn ein neuer
  Einlauf eintrifft oder der Betrachter LIVE öffnet. Ergebnisse und Startliste
  bleiben, wo der Betrachter sie hingescrollt hat (#188).

Der Current-Finish-Index ist nicht der Rang des Sportlers.

LIVE zeigt immer die zuletzt gelieferte Tabelle der Klasse, also die Runde,
die WinLaufen zuletzt gemeldet hat, und nennt sie neben der Klasse
(„Runde 2“, beim Techniksprint „Heat 2“). Mit dem ersten Ergebnis
einer neuen Runde wechselt LIVE von selbst; eine Auswahl der Runde gibt es
dort nicht (#189). Korrigiert WinLaufen eine frühere Runde, ohne dass ein neuer
Läufer hinzukommt, bleibt LIVE bei der laufenden Runde; die Korrektur steht in
den Ergebnissen dieser Runde (#206).

### Ergebnisse

Die Klasse wird manuell ausgewählt.

Die ausgewählte Klasse bleibt ausgewählt, auch wenn andere Klassen neue
Ergebnisse erhalten.

Liegen für eine Klasse mehrere Tabellen vor, erscheint neben der Klasse eine
Auswahl der Runde (#189). Das gilt für jede Wettkampfform gleich, denn
WinLaufen nummeriert in demselben Feld die Heats eines Techniksprints, die
Läufer einer Staffel und die Zeitnahmen eines Standardwettkampfs:

- Angeboten werden nur Runden mit Ergebnissen. Rang, Zeit und Rückstand der
  gewählten Runde stehen unverändert, wie WinLaufen sie liefert.
- Die gewählte Runde bleibt gewählt, während neue Ergebnisse eintreffen. Ohne
  Wahl, oder wenn die gewählte Runde in einer Klasse fehlt, gilt die zuletzt
  gelieferte Tabelle.
- Die Bezeichnung richtet sich nach der Wettkampfart, die WinLaufen mitliefert:
  - Techniksprint, Alpine Fahrformen und Target Sprint: „Heat 1, 2, …“ (#200).
  - Standardwettkampf, auch Staffel und mehrere Zeitnahmen: „Runde 1, 2, …“.
    Das ist die Position der Zeitnahme, wie WinLaufen sie nennt; Läufer einer
    Staffel oder Zwischenzeit lassen sich daraus nicht ablesen (#207).
  - Sprungwettkampf aus WinSpringen: „Durchgang 1, 2, …“ (#225), auch in LIVE.
  - NK-Laufwettkampf aus WinSpringen: ein einziger Abschnitt, LIVE nennt
    keinen. WinSpringen liefert dazu die Runde des letzten Sprungdurchgangs
    mit (#250).
  - Andere Wettkampfarten: „Runde/Durchgang 1, 2, …“, bis ihre Bedeutung
    belegt ist.

**DSV-Sprint (#203):** WinLaufen meldet die Runde dort immer als 0 und liefert
die Heats in den Spalten `H1`, `H2`, … als „Platz/Gruppe“ des jeweiligen Heats
([Protokoll](WINLAUFEN_PROTOCOL.md#dsv-sprint-heats-in-h1h3)). Das gilt für
„DSV-Sprint“ und „DSV-Sprint mit FF“. Die Auswahl neben der Klasse heißt dann
„Heat“ und bietet „Prolog“ und jeden Heat an, der schon ein Ergebnis hat:

- „Prolog“ zeigt die Tabelle, wie WinLaufen sie liefert. Ohne Wahl, oder wenn
  der gewählte Heat in einer Klasse noch kein Ergebnis hat, gilt sie.
- Ein Heat zeigt je Gruppe eine Zeile „Heat 2 · Gruppe 1“ und darunter die
  Personen nach ihrem Platz: `Platz`, `StNr`, Name, Verein, Vbd und Nation.
  Wer in diesem Heat `-/-` hat, fehlt. Rang, Zeit und Rückstand gehören zum
  Prolog und stehen im Heat nicht.
- Grundlage ist immer die jüngste Tabelle. Nach einer Korrektur bildet
  WinLaufen die Gruppen späterer Heats neu. Die Anzeige folgt dem, auch wenn
  jemand dann in einer anderen Gruppe steht als der, in der er gelaufen ist.
- Berechnet wird nichts, auch keine Gruppe und kein Platz. LIVE zeigt die
  Tabelle, wie WinLaufen sie liefert. Die Finalläufe des KO-Sprints kommen
  nicht über die Schnittstelle.

### Startliste

Die Ansicht zeigt die Startliste, die der Veranstalter in Bridge Control
importiert hat.

Dargestellt wird **eine Klasse auf einmal**, weil eine Veranstaltung leicht
mehrere Tausend Teilnehmer in mehreren Dutzend Klassen hat:

- direkte Klassenauswahl,
- Blättern zur vorherigen und nächsten Klasse; an der ersten und letzten Klasse
  ist die jeweilige Richtung abgeschaltet, es wird nicht im Kreis geblättert,
- Anzeige, welche Klasse von wie vielen gezeigt wird.

**Suche (#133):** Hat die Startliste mehr als eine Klasse, steht neben der
Klassenauswahl ein Suchfeld; bei nur einer Klasse ist die Tabelle selbst die
Suche. Das Feld durchsucht alle Klassen nach Startnummer, Name und Verein, den
Verein nur, wenn die öffentliche Darstellungskonfiguration ihn zeigt. Jedes
Suchwort muss vorkommen: am Anfang der Startnummer oder irgendwo in Name oder
Verein, ohne Unterschied von Groß- und Kleinschreibung und Akzenten. Die
Treffer stehen in einer Tabelle, Klassen und Teilnehmer in ihrer Reihenfolge,
mit der Klasse als zusätzlicher Spalte hinter dem Namen. Gezeigt werden
höchstens 100 Treffer; sind es mehr, sagt die Anzeige das. Wer eine Klasse
wählt oder blättert, verlässt die Suche; ein leeres Feld zeigt wieder die
gewählte Klasse. Die Suche läuft im Browser auf der gelieferten Startliste,
ohne Anfrage an den Server.

Reihenfolge: Klassen in der Reihenfolge ihres ersten Auftretens im Import,
Teilnehmer innerhalb der Klasse in der Reihenfolge der Datei. Es wird weder
alphabetisch noch nach Startnummer oder Startzeit nachsortiert — die
Reihenfolge hat der Veranstalter beziehungsweise WinLaufen festgelegt.

Spalten: Startzeit, Startnummer und Name immer; Verein, Verband und Nation
gemäß der öffentlichen Darstellungskonfiguration; Jahrgang und Strecke, sofern
die Startliste sie enthält. Eine Spalte, zu der kein Eintrag einen Wert
liefert, erscheint nicht. Die Spalte „Name, Vorname“ nennt wie LIVE und
Ergebnisse erst den Nachnamen, dann den Vornamen, so wie WinLaufen seine
Tabellen liefert; so steht ein Teilnehmer in allen drei Ansichten gleich (#133).
Bei einer Staffel heißt die Spalte „Name“ und nennt den Mannschaftsnamen; die
Mitglieder zeigt die Ansicht nicht, sie stehen in der
[Read API](API.md#staffeln).

Veröffentlicht die Startliste Heat-Startzeiten (#189, beim Techniksprint, bei
„Alpine Fahrformen“ und „Target Sprint“), steht neben der Klassenauswahl eine
Auswahl des Heats. Die Spalte Startzeit zeigt dann die Startzeiten des
gewählten Heats. Angeboten werden nur Heats mit veröffentlichten Startzeiten
([Startlistenfreigabe](#startlistenfreigabe)). Ohne eigene Wahl zeigt die
Ansicht den Heat, den WinLaufen zuletzt gemeldet hat, sonst den ersten
angebotenen. Ist noch kein Heat freigegeben, erscheinen die Teilnehmer ohne
Startzeit und ohne Auswahl. Ohne Heats zeigt die Spalte wie bisher die
Startzeit.

#### Startlistenfreigabe

Festgelegt vom Produktverantwortlichen am 07.12.2026
([#199](https://github.com/richtertoralf/winlaufen-web/issues/199)):

- **Normale Wettkämpfe:** Die Startliste wird mit dem Import veröffentlicht,
  ohne zusätzlichen Schritt.
- **Startlisten mit Heats:** Liefert die Quelle Heat-Startzeiten, ist die
  Startliste mehrdeutig. WinLaufen füllt jeden Heat mit Startzeiten, ungenutzte
  mit seiner Werkseinstellung, und speichert keine Zahl der Heats. Teilnehmer,
  Startnummern und Klassen erscheinen sofort; Startzeiten nur für
  freigegebene Heats, auch für Heat 1.
- **Freigegeben** ist ein Heat, wenn der Bediener ihn in Bridge Control
  freigibt, wenn WinLaufen Ergebnisse für ihn liefert (bei einer Wettkampfart
  mit Heats und einer Klasse der Startliste) oder wenn die importierte Datei
  eine erfasste Startzeit in ihm enthält. Keine Schätzung aus
  Werkseinstellungen.
- Die Freigabe gilt je Heat für den ganzen Wettkampf. Sie bleibt beim Import
  eines Exports; der Import einer Wettkampfdatei, den der Bediener nur aus
  wichtigem Grund vornimmt, und „Neuer Wettkampf“ setzen sie zurück. Heats mit
  Ergebnissen gibt die Bridge danach wieder frei. Der Bediener kann sie
  zurücknehmen. Read API, öffentliche Ansicht und alle Abnehmer erhalten
  denselben freigegebenen Bestand.
- Ergebnisse und Live-Daten brauchen nie eine Freigabe.

Ist keine Startliste vorhanden, zeigt die Ansicht einen klaren Hinweis.

Die Startliste kommt als **Dateiexport** aus WinLaufen (CSV, TXT, XLSX), als
Einzel- oder als Staffel-Export (eine Zeile je Mannschaft), oder aus der
**Wettkampfdatei** (`.wtk`) mit berechneter Klasse, Startzeit und Strecke und den
vollständigen Ausschreibungsdaten. Jeder Import ersetzt die Startliste; die
Ausschreibungsdaten bleiben bis zur nächsten Wettkampfdatei (#158,
[Schnittstellenreferenz](API.md#wettkampfdatei-und-ausschreibungsdaten)). Ein
Startlisten-Wireprotokoll auf der Sprecher-PC-Schnittstelle existiert nicht und
darf nicht erfunden werden.

### Öffentliche Darstellungskonfiguration

Die Instanzkonfiguration steuert die Darstellung genau der Header `Verein`,
`Vbd`, `Nation` und `Schießen`. Verein, Verband und Schießen sind standardmäßig
sichtbar, Nation standardmäßig ausgeblendet. WinLaufen-Servernachrichten werden
intern vorgehalten und erscheinen nur dann als kompakter Hinweis, wenn
`showPublicMessages` aktiviert ist; der Default ist `false`. Diese Optionen
ändern ausschließlich die öffentliche Darstellung. Sie entfernen oder verändern
niemals Daten im normalisierten State. Die Veranstaltung (`event`) gehört dazu:
Die Bridge veröffentlicht sie mit der Darstellung, aufgelöst aus den Einträgen
des Bedieners und der Wettkampfdatei; die Ausschreibungsdaten selbst bleiben
unverändert.

## 11. Lauftabelle

Verifizierte Ergebnisspalten für Laufwettkämpfe:

- Rang
- StNr
- Name, Vorname
- Verein
- Vbd
- Laufzeit
- Rückstand

In der Verfolgung („Kombination 2. Rennen“) steht `Gesamtzeit` statt
`Laufzeit` ([WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md#verfolgung)).

## 12. Biathlontabelle

Verifizierte Ergebnisspalten für Biathlon:

- Rang
- StNr
- Name, Vorname
- Verein
- Vbd
- Schießen
- Gesamtzeit
- Rückstand

Die Web View darf deshalb nicht auf ein einziges Lauf-Tabellenschema
festgeschrieben werden.

## 13. Verbindungszustand

Die WinLaufen-Uhr ist autoritativ, aber optional: WinLaufen überträgt sie nur
„ggf.“ (Handbuch Kap. 3.7.6). Verbindung und Wettkampfzeit sind deshalb
getrennt (#115, Entscheidung vom 02.12.2026); die Regeln stehen in
[WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md#gemeinsame-uhr--und-heartbeat-semantik).
WinSpringen sendet nie eine Uhr
([Protokoll](WINLAUFEN_PROTOCOL.md#winspringen)); verbunden ohne
Wettkampfzeit ist dort der Normalfall und kein Fehler.

Zu unterscheiden sind:

- verbunden und Uhrentelegramme werden empfangen,
- verbunden ohne Uhrentelegramme,
- getrennt.

Die Regel lautet:

- TCP-Port 4444 und 5 Sekunden Verbindungstimeout,
- verbunden, sobald die TCP-Verbindung steht und der Kopf des
  Serialisierungsstroms angekommen ist, mit oder ohne Uhr,
- Syntax eines Uhrentelegramms ist das Präfix `Uhr` gefolgt von drei Feldern
  mit exakt zwei Dezimalziffern; es wird kein Wertebereich erzwungen,
  `Uhr99:99:99` bleibt also erhalten,
- jedes gültige Uhrentelegramm wird übernommen, unabhängig davon, ob sein Wert
  gleich, kleiner oder größer als der vorherige ist,
- Sprecher-Web validiert, korrigiert und plausibilisiert den Uhrenverlauf
  nicht,
- länger als 4 Sekunden kein gültiges Uhrentelegramm: keine Wettkampfzeit
  verfügbar (`clock: null`); die Verbindung bleibt,
- getrennt bei Ende des Stroms, einem Lesefehler oder ausbleibender Antwort auf
  TCP-Keepalive (etwa 15 s); dann beginnt der Reconnect,
- Reconnect sofort, dann nach 2 Sekunden, danach alle 3 Sekunden,
- nach jedem Reconnect werden Socket, `ObjectInputStream` und
  Java-Serialisierungskontext neu erzeugt.

Der letzte gültige Wettkampfstand darf während des Reconnects sichtbar bleiben,
sein Verbindungszustand muss aber als getrennt angezeigt werden.

Lokale monotone Zeit darf ausschließlich zum Messen des 4-Sekunden-Intervalls
verwendet werden. Sie darf die angezeigte WinLaufen-Uhr niemals ersetzen oder
verändern.

Die API-Health-Werte sind exakt `DISCONNECTED`, `CONNECTED` und `STALE`.
`CONNECTED` beschreibt die bestehende Verbindung zu WinLaufen, nicht den
Uhrenverlauf. `STALE` setzt eine Bridge ab 0.5.1 nicht mehr; der Wert bleibt
für ältere Bridges.

Bridge Control und Web View zeigen den Zustand der WinLaufen-Quelle mit
denselben Wörtern; der Maschinenwert steht im Tooltip:

| Wert | Anzeige | Stufe |
|---|---|---|
| `CONNECTED` mit Wettkampfzeit | Daten aktuell | normal: neutrale Schrift, grüner Punkt |
| `CONNECTED` ohne Wettkampfzeit (`clock: null`) | Verbunden | normal: neutrale Schrift, grüner Punkt; Wettkampfzeit in Bridge Control `--:--:--`, in der Web View ausgeblendet |
| `STALE` (nur ältere Bridges) | Keine aktuellen Daten | Warnung |
| `DISCONNECTED` | Keine Verbindung | Fehler |

Die Zeit im Kopf beider Oberflächen trägt die Beschriftung „Wettkampfzeit
(WinLaufen)“; in der Web View steht sie in niedrigen Fenstern links neben der
Zeit, auf Bildschirmen bis 520 px und in der reduzierten Darstellung in der
Tafel des Statussymbols. Ohne Wettkampfzeit zeigt die Web View im Kopf keine
Zeit; ein Zeichen ohne Wert sagt Zuschauern nichts. Die Tafel nennt dann
„nicht geliefert“, gleich für WinLaufen und WinSpringen, das nie eine Uhr
sendet; der Text deutet keine Störung an (#133).

**Web View** ([Grundsatz 1 in §2](#wettkampfdaten-vor-technik-auf-jeder-bildschirmgröße), #188): Den
Zustand zeigt dort ein kleines Symbol neben der Wettkampfzeit, ohne Wort. Normal
ist es ein grüner Punkt, eine Warnung ein gelbes Dreieck, ein Fehler ein rotes
Kreuz; Form und Farbe unterscheiden sich. Bildschirmleser hören das Wort aus der
Tabelle oben. Antippen öffnet eine Tafel mit dem Wort, der Herkunft der
Wettkampfzeit und der Verbindung dieses Geräts. Den Umschalter
Hell/Dunkel zeigt die Kopfzeile daneben als eigenes Symbol, Mond bzw. Sonne. Eine Störung bleibt eindeutig: Unter der Kopfzeile steht dann eine
einzeilige rote Leiste, „WinLaufen: Keine Verbindung“ bzw. „WinLaufen: Keine
aktuellen Daten“, oder, wenn dieses Gerät den Live Server nicht erreicht,
„Keine Verbindung · Ergebnisse nicht aktuell, es wird neu verbunden“; die
letzten Daten bleiben dann abgeblendet lesbar. Texte für Zuschauer nennen keine
technischen Bestandteile wie den Live Server; sie sagen, was die Störung für die
Ergebnisse bedeutet (#133). Bridge Control zeigt den Zustand weiter mit
dem Wort.

## 14. Einfachheit

Das Projekt muss klein und verständlich bleiben.

Bevorzugte Technik:

- Java
- Maven
- reines HTML
- reines CSS
- reines JavaScript
- eingebettete HTTP-/WebSocket-Funktion

Es ist keine Frontend-Build-Pipeline erforderlich.

Unnötige Infrastruktur vermeiden.

Nicht Teil von v0.1:

- Datenbank
- Redis
- Message Broker
- Docker als Laufzeitvoraussetzung
- nginx als Laufzeitvoraussetzung
- Node.js-Backend
- Spring
- Spring Boot
- Quarkus
- Micronaut
- React
- Vue
- Angular
- Electron
- Benutzerkonten
- Abrechnung
- Bezahlung
- SaaS-Administration

Kleine, fokussierte Abhängigkeiten sind nur zulässig, wenn sie Komplexität oder
Sicherheitsrisiko gegenüber einer manuellen Protokollimplementierung senken. Die
Abwägung gilt in beide Richtungen: Ein komplexes Protokoll wie RFC 6455 wird
nicht selbst nachgebaut, nur um eine einzelne kleine, fokussierte Bibliothek zu
vermeiden.

Jede neue Laufzeitabhängigkeit braucht eine konkrete Begründung. Ihre Lizenz
muss mit der Projektlizenz AGPL-3.0 (siehe [LICENSE](../LICENSE)) vereinbar
sein; die Lizenzkompatibilität ist vor der Aufnahme zu prüfen.

## 15. Konfiguration und Web-Sicherheit

Die Konfiguration wird als `java.util.Properties` gespeichert. Ort je nach
Installationsart: `/etc/winlaufen-web/bridge.properties` (Linux-Dienst),
`C:\ProgramData\WinLaufen Web\bridge.properties` (Windows-Dienst) oder
`${user.home}/.winlaufen-web/config.properties` (Entwicklungsbetrieb). Der Pfad
wird über die Systemproperty `winlaufen.bridge.config` gesetzt; das Dateiformat
ist in allen Fällen identisch.

Es wird keine Datenbank verwendet. Eine fokussierte JSON-Abhängigkeit ist auf
den versionierten Bridge-Live-Server-Vertrag beschränkt. Der WinLaufen-Zielhost
muss validiert werden. Ein ausdrücklich leerer `source.host` bezeichnet eine noch
nicht konfigurierte Remote-Quelle; dafür startet kein Verbindungsversuch. Ein
fehlender Schlüssel behält den Default `localhost`. Sein Port ist fest auf 4444.

Bridge Control und der öffentliche Webdienst aktivieren kein CORS.
Konfigurationsänderungen in Bridge Control verwenden ausschließlich `POST` mit
`application/x-www-form-urlencoded` und erfordern einen gültigen Origin.
Browser-WebSocket-Verbindungen erfordern ebenfalls einen gültigen Origin.

Bridge Control auf TCP 44442 ist ein Administrationsport. Jede Änderung
verlangt eine Anmeldung mit lokalem Konto (#56); Ansehen bleibt offen
([Anmeldung](INSTALLATION.md#bridge-control-anmeldung)). Die Control-API gibt Target-Secrets nicht aus; dies
ersetzt keine Zugriffsbeschränkung auf Netzwerkebene.

HTTP und WebSocket verwenden unterschiedliche Ports. Browser-Verbindungen und
Bridge-Ingest haben getrennte Handshake-Regeln; die verbindliche
Schnittstellenbeschreibung steht in [API.md](API.md).

`ws://` oder `wss://` wählt der Betreiber mit der Adresse; nach Art der
Adresse wird nichts gesperrt (Entscheidung vom 29.11.2026, #14). `wss://` wird
immer mit der regulären Zertifikats- und Hostnamenprüfung verbunden, ohne
Rückfall auf `ws://`. Jedes `ws://`-Ziel außerhalb dieses Rechners trägt einen
dauerhaften Hinweis (`EndpointPolicy.transportWarning`), sichtbar in Bridge
Control und im Bridge-Log, weil mit der Verbindung auch der Schlüssel der
Bridge unverschlüsselt übertragen wird. Wildcard- und Multicast-Adressen sind
kein Ziel. `RICHTER_PROJECTS` erfordert immer `wss://`.

Eingehende WebSocket-Nachrichten werden begrenzt, bevor sie im Speicher
zusammengesetzt werden: Ingest auf höchstens einen Vertragssnapshot,
Browser-Verbindungen auf eine kleine Nutzlast.

An einen Live Server schreiben nur Bridges, die dort einmal freigegeben wurden
([Bridge freigeben](INSTALLATION.md#bridge-am-live-server-freigeben)). Ob ein
Live Server im LAN oder im Internet steht und welche Daten er veröffentlicht,
entscheidet der Betreiber; die Fakten dazu stehen in
[INSTALLATION.md, Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen).

## 16. Browser-Synchronisation

Der normale Start läuft so ab:

1. HTML laden,
2. WebSocket verbinden,
3. unmittelbar nach der Verbindung einen vollständigen Snapshot erhalten,
4. Live-Updates empfangen.

Die [Read API](API.md#get-apiv1state) liefert den vollständigen Initial-/Fallback-State. Jeder
veröffentlichte State besitzt eine monoton steigende `publicationRevision`;
Live-WebSocket-Nachrichten sind vollständige autoritative Snapshots.

Derselbe Endpunkt ist zugleich die **generische Read API** für externe
Consumer und stellt auch den vollständigen Startlistenbestand bereit. Beide Antworten führen die aktuelle Wettkampfzeit, deren
Beobachtungszeitpunkt und den Verbindungsstatus der Kette WinLaufen → Bridge →
Live Server mit; sie sind read-only und fragen WinLaufen nicht pro Request ab.
Die API ist bewusst nicht auf einen einzelnen Consumer zugeschnitten und
enthält keine Begriffe eines Zielsystems — die fachliche Auswertung, etwa ein
Abgleich der Wettkampfzeit gegen eine andere Uhr, gehört dorthin und nicht
hierher. Vollständig: [API.md](API.md).

Ein allgemeiner Event-Bus oder ein zusätzliches Delta-Protokoll ist nicht
erforderlich. Wann sich ein Abruf lohnt, sagt externen Consumern der
Ereignisstrom [`/api/v1/events`](API.md#get-apiv1events) (#93). Er trägt
keinen Zustand, nur Revisionen; der Zustand bleibt bei der Read API.

Jeder WebSocket-`snapshot`, auch nach einem Reconnect, ist autoritativ und
synchronisiert die Browsertabellen vollständig. Innerhalb **einer** Verbindung
dürfen ausgelieferte Revisionen niemals sinken. Die `publicationRevision` gilt
nur für die Laufzeit eines Live-Server-Prozesses; ein neu gestarteter Live
Server beginnt wieder bei 0. Der Browser setzt seinen Revisionsschutz deshalb
bei jeder neuen Verbindung zurück — sonst verwürfe er nach einem Neustart des
Live Servers jeden neuen Snapshot als veraltet.

Der Live Server sendet Browsern zusätzlich alle 2 s ein zustandsloses
Lebenszeichen Browser-Heartbeat gemäß [Browser-WebSocket](MODULAR_ARCHITECTURE.md#browser-websocket-livev1). Es ist das einzige Signal, an dem ein
Browser einen verschwundenen Live Server erkennen kann: eine tote
TCP-Verbindung meldet sich nicht, WebSocket-Ping/Pong ist für Seitenskripte
unsichtbar, und der veröffentlichte State taugt nicht als Ersatz, weil die
Bridge bei ruhender Quelle gar nichts publiziert. Bleibt das Lebenszeichen
länger als 6 s aus, gilt die Verbindung als verloren.

Der Web Viewer zeigt `CONNECTED` nur, solange diese Verbindung trägt. Bei
Verbindungsverlust bleiben die letzten Ergebnisse lesbar, werden aber sichtbar
als nicht aktuell gekennzeichnet, und der Browser verbindet ohne Reload
selbständig neu (sofort, 2 s, 5 s, dann 10 s).

### Zwei getrennte Lebenszeichen

| | technisches Lebenszeichen | fachliches Lebenszeichen |
|---|---|---|
| Frage | Trägt die Verbindung Browser ↔ Live Server? | Ist WinLaufen verbunden, und kommt eine Wettkampfzeit? |
| Träger | Browser-Heartbeat gemäß [Browser-WebSocket](MODULAR_ARCHITECTURE.md#browser-websocket-livev1) alle 2 s | `SourceHealth` der Bridge und die WinLaufen-Wettkampfzeit im Snapshot |
| Grenzwert | 6 s ohne Nachricht | Verbindung: TCP und Keepalive; Wettkampfzeit: 4 s ohne Uhrentelegramm |
| Anzeige | roter Verbindungshinweis, Daten abgeblendet | Daten aktuell / Verbunden / Keine Verbindung |

Das technische Lebenszeichen ist zustandslos. Es darf die Wettkampfzeit nicht
verändern, `SourceHealth` nicht auf `CONNECTED` setzen, die
`publicationRevision` nicht bewegen und einen alten fachlichen Stand nicht
künstlich frisch machen. Umgekehrt gilt: ein funktionierendes technisches
Lebenszeichen ist **keine** Aussage darüber, ob WinLaufen noch liefert.

Daraus ergeben sich drei unterscheidbare Zustände:

| Lage | Verbindungshinweis | Statusanzeige | Wettkampfzeit |
|---|---|---|---|
| Kette vollständig in Ordnung | aus | `CONNECTED`, „Daten aktuell“ | folgt den WinLaufen-Werten |
| Kette in Ordnung, WinLaufen liefert keine Uhr | aus | `CONNECTED`, „Verbunden“ | keine (Bridge Control `--:--:--`) |
| Browser erreicht Live Server nicht | **an**, Daten abgeblendet | `DISCONNECTED` | bleibt beim letzten empfangenen Wert |
| Live Server erreichbar, Bridge ohne Verbindung zu WinLaufen | aus | `DISCONNECTED` | keine (Bridge Control `--:--:--`) |

Verliert der Live Server seine Bridge-Ingest-Verbindung, veröffentlicht er
seine letzte Kopie mit `SourceHealth` `DISCONNECTED` weiter — Ergebnisse und
letzte Wettkampfzeit bleiben sichtbar, die Kopie behauptet aber nicht länger,
aktuell zu sein. Die Streambindung wird dabei gelöst, damit der zurückkehrende
Bridge-Resync auch dann wieder angenommen wird, wenn er dieselbe
`sourceRevision` erneut sendet.

### Letzter bekannter Wettkampfstand

Eine neu gestartete Bridge kennt Quellenlage und Wettkampfzeit wieder, lange
bevor WinLaufen den nächsten Klassensnapshot sendet — WinLaufen sendet ihn nur
bei Änderungen, also erst beim nächsten Zieleinlauf. Der Live Server behält
deshalb seinen letzten bekannten Wettkampfstand, solange ein eintreffender
Snapshot keine `competition` mitbringt.

Die Unterscheidung ist keine Vermutung über leere Listen, sondern der bereits
im Modell vorhandene Unterschied:

| Wert | Bedeutung |
|---|---|
| `competition == null` | von WinLaufen noch nicht empfangen — der letzte bekannte Stand bleibt stehen |
| `Competition` mit Klassen ohne Zeilen | autoritativ leerer Stand — ersetzt den gespeicherten Stand wie jeder andere |

Damit gilt für einen Bridge-Neustart: `DISCONNECTED` mit stehender Zeit und
sichtbaren Ergebnissen, danach wieder `CONNECTED` mit neuer Wettkampfzeit und
weiterhin sichtbaren Ergebnissen, und erst der nächste autoritative Stand aus
WinLaufen ersetzt die Tabelle.

### Wettkampfzeit

Die angezeigte Zeit ist die **Wettkampfzeit aus WinLaufen**, kein Uhrzeitwert
eines beteiligten Rechners. Bridge, Contract, Live Server und Browser reichen
sie unverändert weiter; keine Stufe erzeugt, zählt oder interpoliert sie. Bleibt
sie aus, bleibt der letzte gelieferte Wert stehen. Der vollständige Vertrag
steht in `docs/WINLAUFEN_PROTOCOL.md`, Abschnitt „Uhr".

## 17. Installationsziel

Der Endanwender soll keine Entwicklungsumgebung installieren müssen.

Ausgelieferte Pakete sollen die benötigte Java-Runtime enthalten können; die
Distribution kann dafür eine per `jlink` reduzierte Runtime bündeln.

Die Zielerfahrung beschreibt der Produktgrundsatz
[Minimale Komplexität für den Veranstalter](#minimale-komplexität-für-den-veranstalter).

## 18. Sprache und WinLaufen-Fachbegriffe

Festgelegt vom Produktverantwortlichen am 21.11.2026 (#36).

- **WinLaufen-Fachbegriffe:** Für Begriffe, Bedienwege und Zustände von
  WinLaufen verwendet Sprecher-Web die deutschen Bezeichnungen aus WinLaufen.
  Wer zwischen WinLaufen, Sprecher-PC und Sprecher-Web wechselt, soll dieselbe
  Sache unter demselben Wort finden. Maßgeblich ist die aktuellste Fassung des
  WinLaufen-Handbuchs ([Version 21.0](referenz/Handbuch%20WinLaufen%2021.0.pdf)). Weicht die ausgelieferte Software
  vom Handbuch ab, gilt das Wort der Software, belegt in der
  Referenzumgebung mit der originalen WinLaufen-Software.
- **Nicht davon erfasst:** Technische Bezeichner (Code, API-Felder, interne
  Zustandswerte, Konfigurationsschlüssel, CLI-Optionen) bleiben englisch.
  README und `docs/` bleiben deutsch. Die Regel legt weder die Sprache
  allgemeiner Oberflächentexte noch eine spätere Mehrsprachigkeit fest, und sie
  gilt nicht für andere Anwendungen.
- **Ohne Beleg keine Vorgabe:** Nennt das Handbuch für etwas kein Wort, wird
  keines als Handbuchbegriff ausgegeben; der Punkt steht unten als
  ungeklärt.
- Spaltenköpfe und Klassennamen kommen unverändert aus WinLaufen und werden
  nicht übersetzt.

### Abgleich vom 29.11.2026

Geprüft wurden die Texte von Bridge Control und Web View gegen das Handbuch.
Daraus folgt keine Umbenennung; Abweichungen sind benannt.

| Sprecher-Web | Handbuch (Abschnitt) | Ergebnis |
|---|---|---|
| Sprecher-PC, Sprecher-PC-Schnittstelle | „Programm Sprecher-PC“ (3.7.6) | belegt |
| *Abwicklung → Sprecher-PC… → Verbinden* | „ABWICKLUNG / SPRECHER-PC VERBINDEN“ (3.7.6) | Die Software zeigt *Sprecher-PC… → Verbinden* (Referenzumgebung); es gilt die Software |
| Klasse, Runde | „Klassen und Runden bzw. Durchgänge“ (3.7.6) | belegt |
| Startliste | „Startliste“ (4.4.2) | belegt |
| Verein, Verband, Nation, Schießen | Felder in Meldeliste und Ergebnisliste | belegt |
| WinLaufen-Nachrichten | „Sprecher-PC Nachricht“, „Nachrichten vom Server“ (3.7.6) | sinngleich, kein wörtlicher Begriff |
| Ergebnisse (Reiter) | „Ergebnisliste“ (4.4.3), „Zwischenstand“ (3.7.6) | Reitername; ungeklärt, ob „Zwischenstand“ gemeint sein soll |
| LIVE (Reiter) | „Zwischenstand für den aktuellen Ziel- oder Rundendurchlauf“ (3.7.6) | kein Handbuchbegriff; ungeklärt |
| aktueller Einlauf | „der aktuelle Durchlauf erscheint unterlegt“ (Abwicklung, Zeitenprotokolle) | Handbuch sagt „Durchlauf“; ungeklärt |
| Wettkampfzeit (WinLaufen) | „ggf. die Uhrzeit übertragen“ (3.7.6), „Uhrzeit-Anzeige“ | Handbuch sagt „Uhrzeit“; Beschriftung nach #24; ungeklärt |
| Daten aktuell, Verbunden, Keine aktuellen Daten, Keine Verbindung | Nur Meldungen des Sprecher-PC: „Verbindung zum Server: … aufgebaut“, „Server: … ist nicht bereit“, „Unbekannter Servername“, „Timeout …“, „… wurde unterbrochen“ (3.7.6) | keine Handbuchvorgabe für diese Zustände; Wörter aus dem gemeinsamen UI-Standard; ungeklärt |
