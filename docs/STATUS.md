# Sprecher-Web — Technischer Projektstatus

Zielgruppe: Entwickler, Maintainer und Administratoren.
Stand: 13.12.2026. [Dokumentationsübersicht](INDEX.md).

## Versionsstand

**Version `0.6.2`.** Dieses Release macht die Ergebnisanzeige am
Sprecherplatz und auf einem Bildschirm für Zuschauer besser lesbar (#133),
verglichen mit dem originalen Sprecher-PC:

- **Lesegröße:** Die Tabellen haben ab Tablet-Breite 18 statt 16 px Schrift,
  bemessen nach DGUV Information 215-410 und ASR A6 für etwa 50 cm Sehabstand.
  Für größere Abstände vergrößert der Browser-Zoom jede Tabelle gleichmäßig
  ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#10-web-view)).
- **Niedrige Fenster:** Bis 800 px Fensterhöhe sind Kopfzeile, Reiter und
  Klassenzeile flacher; ein HD-Notebook zeigt mit 18 px so viele Zeilen wie
  zuvor mit 16 px.
- **Bedienelemente ausblenden:** Ein Symbol oben rechts blendet Titel, Reiter,
  Fußzeile und Bedienelemente aus; Veranstaltung, Klasse, Runde und Tabelle
  bleiben, eine Störung bleibt sichtbar. Dasselbe Symbol oder Esc stellt die
  normale Ansicht her. In LIVE passen so zwei bis vier Zeilen mehr ins Fenster.
- **Umstieg vom Sprecher-PC:** Das Bedienerhandbuch ordnet jeder Option des
  Sprecher-PC ihren Weg in Sprecher-Web zu und nennt den Zoom je Sehabstand
  ([Bedienerhandbuch](BEDIENERHANDBUCH.md#vom-sprecher-pc-zu-sprecher-web)).
- Ohne Wettkampfzeit sagt die Tafel des Statussymbols „nicht geliefert“, gleich
  für WinLaufen und WinSpringen.

Dazu ist die Dokumentation für WinLaufen und WinSpringen nachgeführt (#263).
Unter Windows ist 0.6.2 vor dem Tag als Upgrade über 0.6.1 geprüft
([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-062-13122026)).
Der Vertrag zwischen Bridge und Live Server ist unverändert; geändert ist nur
der Live Server, die Reihenfolge beim Aktualisieren ist frei
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

<details><summary>Version 0.6.1</summary>

**Version `0.6.1`.** Dieses Release zeigt die Heats eines DSV-Sprints und
zeichnet auf Wunsch auf, was WinLaufen sendet:

- **Heats im DSV-Sprint** (#203): Bei „DSV-Sprint“ und „DSV-Sprint mit FF“
  bieten die Ergebnisse neben der Klasse „Prolog“ und jeden Heat mit Ergebnis
  an. Ein Heat zeigt je Gruppe die Personen nach ihrem Platz aus `H1`–`H3` der
  jüngsten Tabelle. Berechnet wird nichts, LIVE und Read API bleiben
  unverändert ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#ergebnisse)). Die Finalläufe
  des KO-Sprints und die Startaufstellung einer Gruppe vor dem Start liefert
  kein Datenweg; sie bleiben in #203 offen.
- **Wettkampfwechsel** (#254): Sprecher-Web erkennt einen anderen Wettkampf
  nicht mehr selbst. Eine geänderte Klassenliste, Wettkampf- oder
  Auswertungsart leert die Einlaufhinweise nicht mehr; das tut nur „Neuer
  Wettkampf“. WinLaufen ändert diese Angaben auch im laufenden Wettkampf, etwa
  bei einer Nachmeldung, und der Strom nennt den Wettkampf nicht. Die Tabellen
  der übrigen Klassen entfallen wie bisher bei jeder Strukturänderung
  ([Bedienerhandbuch](BEDIENERHANDBUCH.md#mehrere-wettkämpfe-nacheinander)).
- **Rohdatenaufzeichnung** (#26): „Rohdaten aufzeichnen“ in Bridge Control
  unter „WinLaufen verbinden“ legt je Verbindung die unveränderten Bytes von
  WinLaufen und ihre Empfangszeiten ab, standardmäßig aus. Alle Aufzeichnungen
  zusammen bleiben unter 1 GiB. Sie enthalten Teilnehmerdaten; lesen können sie
  nur das Konto der Bridge und Administratoren
  ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#rohdatenaufzeichnung)). Für Entwickler
  spielt `devtools/WinLaufenReplay.java` eine Aufzeichnung als Ersatz für
  WinLaufen wieder ab ([DEVELOPMENT.md](DEVELOPMENT.md#aufzeichnungen-wiedergeben)).
- **Startzeit beim Reimport** (#246): Eine Startzeit ohne führende Null, wie
  `9:00:00` aus dem Startlisten-Export, gilt nach dem Wechsel der Importquelle
  nicht mehr als geändert gegenüber `09:00:00` aus der Wettkampfdatei.

Unter Windows ist 0.6.1 vor dem Tag als Upgrade über 0.6.0 mit dem originalen
WinLaufen 21.0 geprüft
([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-061-12122026)). Eine
Nachmeldung in eine neue Klasse verwirft die Tabellen der übrigen Klassen. Das
bleibt so: Im Skisport ändert sich die Startliste ab dem ersten Start nicht
mehr.

Der Vertrag zwischen Bridge und Live Server ist unverändert; von 0.5.5 aus ist
die Reihenfolge beim Aktualisieren frei
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

</details>

<details><summary>Version 0.6.0</summary>

**Version `0.6.0`.** Dieses Release zeigt Skispringen aus WinSpringen und lässt
Bridge Control von mehreren Browsern zugleich bedienen:

- **WinSpringen** (#225): LIVE und Ergebnisse zeigen den Sprungwettkampf so, wie
  WinSpringen ihn liefert. Der Abschnitt heißt „Durchgang“, `Total` bleibt wie
  eine Zeit immer sichtbar. Auf schmalen Bildschirmen wandern `km/h`, `Wind`
  und `Luke` mit Verein und Vbd zuerst in die Details, die Weiten als letzte
  ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#jede-bildschirmgröße)). Belegt ist das mit Mitschnitten
  der Herstellerdemo. Eine Startliste aus WinSpringen gibt es noch nicht (#243).
  Der Langlauf der Nordischen Kombination ist ein eigener Wettkampf.
- **Unverändert erneut gesendete Zeile** (#225): Zeigt ein Block auf eine Zeile,
  die in der vorigen Tabelle derselben Klasse und Runde unverändert stand und
  für deren Startnummer schon ein Einlaufhinweis gehalten wird, entsteht kein
  neuer Hinweis; der aktuelle Einlauf folgt dem Zeiger trotzdem. So sendet
  WinLaufen nach „d“ und WinSpringen beim erneuten Bestätigen einer Zeile
  ([API.md](API.md#einlaufhinweise-finishhistory)).
- **Bridge Control von mehreren Browsern** (#229): Jede offene Seite folgt dem
  gespeicherten Stand der Bridge. Hat jemand anderes inzwischen gespeichert,
  meldet der Abschnitt das, statt ihn unbemerkt zu überschreiben; erst ein
  zweites Speichern ersetzt den neueren Stand bewusst.
- **Leere Ergebnistabelle** (#237): Den Zeiger −1 nimmt die Bridge nur noch bei
  einer Tabelle ohne Zeilen an. Eine Tabelle mit Zeilen und Zeiger −1 lehnt sie
  wie vor 0.5.6 ab.
- **Verbindungsgrund in Bridge Control** (#249): Nach dem Verbinden zeigt Bridge
  Control den Grund des letzten Fehlversuchs nicht mehr. Bisher stand er dort,
  bis WinLaufen die ersten Daten sendete.
- **NK-Laufwettkampf in LIVE** (#250): LIVE nennt beim NK-Laufwettkampf keinen
  Abschnitt mehr. WinSpringen liefert dort die Runde des letzten
  Sprungdurchgangs mit, deshalb stand bisher „Runde/Durchgang 2“
  ([PRODUCT_SPEC.md](PRODUCT_SPEC.md#ergebnisse)).
- **Live Server** (#240): Java-WebSocket 1.6.0 konnte einen Frame in der
  Warteschlange einer Verbindung liegen lassen. Der Live Server fordert alle
  2 s für jede Verbindung mit wartender Ausgabe einen Schreibvorgang an, so
  kommen ein ACK oder ein Close-Frame spätestens nach etwa 2 s an
  ([MODULAR_ARCHITECTURE.md](MODULAR_ARCHITECTURE.md#konkrete-ausfallszenarien)).

Unter Windows ist 0.6.0 vor dem Tag mit dem originalen WinLaufen 21.0 und der
Demo von WinSpringen/NK über die Wettkampfformen beider Programme geprüft, auch
mit 1999 Teilnehmern und in einem Dauerlauf von 2 h 49 min
([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-060-10-und-11122026)).

Der Vertrag zwischen Bridge und Live Server ist unverändert; von 0.5.5 aus ist
die Reihenfolge beim Aktualisieren frei
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

</details>

<details><summary>Version 0.5.7</summary>

**Version `0.5.7`.** Dieses Release behebt eine Fehlanzeige nach „n“ oder „d“:

- **Tabelle einer anderen Klasse** (#222): Nach „n“ oder „d“ senden WinLaufen
  und WinSpringen die Tabelle der zuletzt bearbeiteten Klasse unter der Klasse
  der betroffenen Person. Beobachtet ist das im DSV-Sprint mit FF und im
  Skispringen. Bisher zeigte Sprecher-Web diese fremden Zeilen unter der Klasse,
  wie der Original-Sprecher-PC. LIVE sprang dorthin, und für jede fremde Zeile
  entstand ein Einlaufhinweis. Die Bridge verwirft eine solche Tabelle jetzt und
  protokolliert sie als Warnung. Die erste Tabelle einer Klasse wird nie
  verworfen
  ([WINLAUFEN_PROTOCOL.md](WINLAUFEN_PROTOCOL.md#snapshot-semantik)).

Der Vertrag zwischen Bridge und Live Server ist unverändert; von 0.5.5 und 0.5.6
aus ist die Reihenfolge beim Aktualisieren frei
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

</details>

<details><summary>Version 0.5.6</summary>

**Version `0.5.6`.** Dieses Release macht die Ergebnisanzeige klarer und
übernimmt Wettkampfdateien, leere Tabellen und den Verbindungsaufbau richtig:

- **Ergebnisanzeige** (#133): Jede Tabelle ist so breit wie ihr Inhalt, ohne
  feste Höchstbreite. Passt eine Tabelle nicht, rücken die Spalten zuerst
  zusammen, erst dann wandern Werte in die Details. Die Startliste hat ab zwei
  Klassen ein Suchfeld für Startnummer, Name und Verein über alle Klassen und
  nennt wie LIVE und Ergebnisse den Nachnamen zuerst. Die zweite Zeile ist auf
  dem Telefon größer und im aktuellen Einlauf lesbar. Ohne Wettkampfzeit von
  WinLaufen erscheint keine Uhr, und die Störungstexte nennen keine
  technischen Bauteile.
- **Wettkampfdatei** (#219): Die Nation kommt aus ihrem eigenen Feld, nicht
  mehr aus dem FIS-Code.
- **Leere Ergebnistabelle** (#232): WinLaufen im DSV-Sprint nach „n“ und
  WinSpringen im Probedurchgang senden eine Tabelle ohne Zeilen. Die Bridge
  übernimmt sie als leer, ohne Einlaufhinweis, statt sie abzulehnen.
- **Verbindung zur Sprecher-PC-Schnittstelle** (#228): Die Bridge wartet bis zu
  10 s auf den Stream-Kopf, statt nach 0,5 s neu zu verbinden. Bei WinSpringen
  fehlten dadurch anderen Empfängern einzelne Pakete.

Der Vertrag zwischen Bridge und Live Server ist unverändert; von 0.5.5 aus ist
die Reihenfolge beim Aktualisieren frei
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

</details>

<details><summary>Version 0.5.5</summary>

**Version `0.5.5`.** Dieses Release bringt Startlisten mit Heats, eine
Ergebnisanzeige für jede Bildschirmgröße und eine Bridge Control, die als
Ablauf durch den Wettkampf führt:

- **Techniksprint, Alpine Fahrformen, Target Sprint** (#189): Die Startzeiten
  aller Heats kommen aus Export und Wettkampfdatei; die Read API trägt sie je
  Eintrag als `heatStartTimes`.
- **Freigabe der Heats** (#199): Veröffentlicht werden nur Startzeiten
  freigegebener Heats, auch von Heat 1. Frei gibt der Bediener in Bridge
  Control, ein Ergebnis des Heats oder eine erfasste Startzeit. Eine
  Wettkampfdatei und „Neuer Wettkampf“ setzen die Freigaben zurück.
- **Heats und Runden in der Ergebnisanzeige** (#200, teilweise; #207): Auswahl
  des Heats in der Startliste und der Runde in den Ergebnissen. Die Bezeichnung
  folgt der Wettkampfart aus WinLaufen: „Heat“ bei Heats, „Runde n“ im
  Standardwettkampf.
- **Ergebnisanzeige auf jeder Bildschirmgröße** (#188, #192): ohne
  Informationsverlust und ohne seitliches Scrollen; LIVE folgt dem Einlauf,
  Kopfzeile und Führender bleiben stehen.
- **Veranstaltung** (#193): Titel, Ort und Datum aus der Wettkampfdatei stehen
  über den Reitern; in Bridge Control überschreibbar.
- **Bridge Control** (#133): sieben nummerierte Schritte aus Sicht des
  Bedieners, je mit einem Satz, warum; Speichern je Abschnitt mit „Nicht
  gespeichert“; auf einem Full-HD-Bildschirm ohne Scrollen.
- **Linux-Paket** (#209): Die systemd-Units zeigen auf die Anleitung; die
  Hinweise zum früheren Standardschlüssel sind aktuell.

Bei getrennten Rechnern zuerst den Live Server aktualisieren
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

</details>

<details><summary>Version 0.5.4</summary>

**Version `0.5.4`.** Dieses Release behebt Fehler beim Import der Startliste und
beim Klassennamen, gefunden bei der Prüfung vieler Wettkampfformen mit
WinLaufen 21.0:

- **Wettkampfdatei aus einer Serie** (#173): Die Bridge liest den Wettkampf, der
  beim Speichern in WinLaufen offen war, nicht mehr den letzten der Serie.
- **Erfasste Startzeiten** (#175): Im Startprotokoll erfasste Startzeiten, etwa
  bei Gundersen oder Wellenstart, haben in der Wettkampfdatei Vorrang vor den
  geplanten. Ein Bruchteil aus lauter Nullen entfällt (`12:00:45` statt
  `12:00:45.0`), echte Zehntel und Hundertstel bleiben. Steht im Export statt
  einer Startzeit nur `n`, `a` oder `d`, bleibt die Startzeit leer, statt dass
  der Import die Liste ablehnt.
- **Starts nach Mitternacht** (#174): Startzeiten nimmt der Import nur mit
  Stunden, Minuten und Sekunden an. Die verkürzten Zeiten, die WinLaufen nach
  Mitternacht exportiert (`1:00` für 00:01:00), lehnt er mit Hinweis auf die
  Wettkampfdatei ab, statt sie still als Morgenzeit zu lesen.
- **XLSX-Export** (#172): Startnummer und Jahrgang kommen ohne `.0`, wie bei
  CSV und TXT.
- **Klassenname** (#177): Leerzeichen am Rand entfallen schon beim Lesen des
  Ergebnisblocks; Live-Stand, Einlaufhinweise, Ereignisstrom und Startliste
  tragen denselben Text.
- **Exportvariante** (#176): Meldung und Bedienerhandbuch nennen den passenden
  Export „aus Startliste/Startboxenliste“; „für Livetiming“ wird abgelehnt.

Der Vertrag zwischen Bridge und Live Server ist gegenüber 0.5.3 unverändert; die
Reihenfolge beim Upgrade getrennter Rechner ist frei. Eine unter 0.5.3
gespeicherte Startliste mit verkürzten Startzeiten lädt die Bridge nicht mehr;
nach dem Update die Startliste neu importieren
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).
Unter Windows ist 0.5.4 am 06.12.2026 vor dem Tag abgenommen, mit WinLaufen 21.0:
Aktualisierung von 0.5.3 mit dem Verwaltungskommando, die Belegfälle zu allen
sechs Korrekturen und ein Live-Ergebnisblock ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-054-mit-winlaufen-210-06122026)).
Der Klickweg aus Bridge Control von 0.5.3 auf 0.5.4 braucht das veröffentlichte
Release und ist noch nicht geprüft.

`0.5.3` las zuvor die Wettkampfdatei von WinLaufen und trennte Wettkämpfe, die
nacheinander mit derselben Installation laufen:

- **Startliste und Ausschreibungsdaten aus der Wettkampfdatei** (#158): Bridge
  Control nimmt neben dem Startlisten-Export (CSV, TXT, XLSX) die
  WinLaufen-Wettkampfdatei (`.wtk`) an, im Schritt „Startliste oder Wettkampfdatei importieren“ und im Dialog
  „Neuer Wettkampf“. Klasse, Startzeit und Strecke berechnet die Bridge nach den
  an WinLaufen belegten Regeln, auch die Startzeit eines Jagdstarts; was nicht
  belegt ist, bleibt leer. Berechnete Werte stehen in `computed`. Die
  Ausschreibungsdaten gehen vollständig in die Read API (`competitionInfo`),
  Logos nur als Dateiname. Jeder Import ersetzt die Startliste vollständig; nur
  die Ausschreibungsdaten der letzten Wettkampfdatei bleiben beim Import eines
  Exports erhalten. Nach jedem Import zeigt Bridge Control, was gegenüber der
  vorigen Startliste neu, entfallen oder geändert ist, und warnt, wenn
  Startzeiten leer werden.
- **Neuer Wettkampf in Bridge Control** (#166): Nach der Anmeldung löscht
  „Neuer Wettkampf …“ Wettkampfstand, Einlaufhinweise, Nachricht und Startliste
  auf allen Live Servern; im selben Dialog lässt sich die Startliste des neuen
  Wettkampfs mitgeben. Die Bridge verbindet jedes Ziel mit einer neuen
  `streamId`, und bis zum ersten Ergebnisblock trägt der Snapshot
  `competitionCleared: true`.
- **Einlaufhinweise beim erkannten Wettkampfwechsel** (#160): Ändern sich
  Wettkampfart, Auswertungsart oder Klassenliste, beginnen auch die
  Einlaufhinweise leer; `lastSequence` zählt weiter, `streamId` bleibt. Einen
  Wechsel bei gleicher Klassenliste erkennt Sprecher-Web nicht, weil WinLaufen
  dafür kein Signal sendet; dafür gibt es „Neuer Wettkampf“. Diese Regel gilt
  bis 0.6.0. Danach leert nur noch „Neuer Wettkampf“ die Einlaufhinweise, weil
  sich Klassenliste, Wettkampfart und Auswertungsart auch im laufenden
  Wettkampf ändern (#254).
- **Fokusring neutral** (#168): Bridge Control und Live-Ergebnisse verwenden
  `ui-tokens.css` 1.1. Der Tastaturfokus ist neutral wie die Schrift statt
  bernsteinfarben wie eine Warnung.
- **Hinweis beim Upgrade** (#149): Setup-Assistent, Kommando und Installer unter
  Windows und Linux nennen, was erhalten bleibt: Einstellungen, Zugangsdaten und
  die importierte Startliste.
- **Dokumentation:** API.md als kurze Referenz für externe Entwickler (#157),
  Sprecher-Web als Datenquelle für Livestreams und TV-Grafiken (#151),
  Cloud-Kurzanleitung (#150), mehrere Wettkämpfe nacheinander im
  Bedienerhandbuch (#164).

Ohne „Neuer Wettkampf“ und ohne Wettkampfdatei ist der Vertrag zwischen Bridge
und Live Server gegenüber 0.5.2 unverändert. Wer bei getrennten Rechnern eines
davon nutzt, aktualisiert zuerst den Live Server
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)). Von
einer installierten 0.5.2 aus ist 0.5.3 die erste neuere Version, auf die
Bridge Control aktualisieren kann (#13). Unter Windows ist 0.5.3 am 05.12.2026 so abgenommen, mit WinLaufen 21.0 ([Protokoll](SMOKE_TESTS.md#protokoll-abnahme-053-mit-winlaufen-210-05122026)).

`0.5.2` brachte zuvor die Ergebnisse ohne Umwege zu Sprechern und Zuschauern
und zeigte neue Versionen in Bridge Control an:

- **Ergebnisadressen ganz oben in Bridge Control** (#126): Die Bridge ermittelt
  die Adressen für andere Geräte im Netzwerk, für jeden weiteren Live Server und
  für diesen Rechner. Je Adresse gibt es Kopieren und einen QR-Code zum Speichern
  und Drucken, erzeugt von der Bridge selbst ohne Online-Dienst
  (`GET /api/v1/qr`). Hinweise erscheinen bei fehlendem Netzwerk und nicht
  verbundener Ergebnisanzeige.
- **Windows-Firewall** (#134): Das Setup gibt die Ergebnisanzeige (TCP 44440 und
  44441) auch im Profil „Öffentlich“ frei, beschränkt auf das lokale Subnetz;
  Bridge Control (TCP 44442) bleibt bei „Privat“ und „Domäne“. Im Netz eines
  einfachen Routers erreichen Smartphones die Ergebnisse damit ohne Umstellung in
  Windows.
- **Statusleiste mit Version** (#13): Unten in Bridge Control stehen die
  installierte Version und, wenn es eine gibt, „Neue Version verfügbar: X.Y.Z“
  mit „Jetzt aktualisieren“. Die Bridge fragt dafür das neueste Release bei
  GitHub ab; ohne Internet steht dort „Ohne Internet keine Prüfung auf neue
  Versionen“.
- **Aktualisierung aus Bridge Control unter Windows** (#13): „Aktualisierung
  starten“ öffnet am Rechner das vorhandene Kommando über die Adresse
  `winlaufen-web-upgrade:`. Der Browser fragt „Diese Website versucht,
  Sprecher-Web zu öffnen.“, Windows fragt nach der Berechtigung, das Setup zeigt
  den Fortschritt. Die Rückfrage, solange WinLaufen Daten liefert, nennt auch die
  leere Ergebnisliste bis zur nächsten Zeitnahme. Unter Linux nennt der Dialog
  `sudo winlaufen-web --upgrade` zum Kopieren.
- **Kommando in der PowerShell** (#13): `winlaufen-web` läuft unter Windows
  auch in der PowerShell mit der Standard-Ausführungsrichtlinie. In 0.5.1 lag
  das Skript des Kommandos im Suchpfad, und die PowerShell lehnte es ab.

Der Vertrag zwischen Bridge und Live Server ist gegenüber 0.5.1 unverändert;
von 0.5.1 aus ist die Reihenfolge beim Upgrade getrennter Rechner frei, von
0.5.0 aus gilt weiter: zuerst der Live Server
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)). Die
Aktualisierung per Klick läuft erst von 0.5.2 auf 0.5.3 ganz durch: 0.5.1
hat die Statusleiste noch nicht, und erst von einer installierten 0.5.2 aus gibt
es eine neuere Version, auf die sie aktualisieren kann.

`0.5.1` machte zuvor die Einrichtung für Vereine einfacher und verlor keinen
Einlauf mehr:

- **Kein Einlauf geht verloren:** Kommen zwei Zeiten in einem Block oder fehlt
  ein Block, erscheint jede neue Startnummer trotzdem als Einlaufhinweis,
  gekennzeichnet mit `origin: "table_new"`; der Hinweis aus dem Zeiger von
  WinLaufen trägt `origin: "pointer"` (#104). Ein Datenblock im Strom
  (`TC_BLOCKDATA`) wird übersprungen, statt die Verbindung neu aufzubauen
  (#108). Beides ist am Referenzmitschnitt `biathlon-individual` abgesichert.
  Ein Uhrtelegramm in Kurzform, wie es WinLaufen mit der Uhrzeit eines
  Zeitmessgeräts sendet (`Uhr14:46:0`), verschluckt keinen folgenden
  Ergebnisblock mehr (#118).
- **Verbindung unabhängig von der Uhr:** Die Uhr ist optional (Handbuch
  Kap. 3.7.6). Fehlende Uhrtelegramme lösen keinen Neuaufbau mehr aus;
  Abbrüche erkennt die Bridge an der Verbindung, auch über TCP-Keepalive.
  Bridge Control und Web View zeigen „Daten aktuell“ mit Wettkampfzeit,
  „Verbunden“ ohne sie und „Keine Verbindung“ (#115).
- **Ereignisstrom:** `GET /api/v1/events` meldet externen Lesern wie
  gfx-engine und LPE jede neue Veröffentlichung; der Zustand bleibt bei REST
  (#93).
- **Windows:** Setup-EXE, Startmenü und Meldungen zeigen den Anzeigenamen
  „Sprecher-Web“; im Startmenü stehen „Bridge Control öffnen“,
  „Ergebnisanzeige öffnen“, „aktualisieren“ und „Passwort ändern“, dazu das
  Kommando `winlaufen-web` (#13). Das erste Passwort für Bridge Control
  erscheint auf einer eigenen Seite des Setup-Assistenten. Der
  Konfigurationsordner ist nur für SYSTEM und Administratoren zugänglich
  (#101).
- **Bedienung:** Das Passwort für Bridge Control lässt sich angemeldet im
  Browser ändern (#98). Bridge Control nennt bei „Keine Verbindung“ die Schritte
  in WinLaufen (#100). Unter Linux hat die Kontendatei `0600` und gehört dem
  Dienstkonto.
- **Anwenderdokumentation** nach Lesergruppen (#106): README als
  Produktvorstellung, Kurzanleitung für Zeitnehmer und Vereinshelfer (auf dem
  WinLaufen-PC oder einem eigenen Rechner, einmalige Installation getrennt von
  der Inbetriebnahme bei jedem Wettkampf), Bedienerhandbuch nach Aufgaben mit
  dem Wettkampftag in vier Phasen. Linux-Installer und Kommando zeigen
  „Sprecher-Web“.

Bei getrennten Rechnern gilt beim Upgrade: zuerst Live Server, dann Bridge.
Ein Live Server 0.5.0 lehnt die Daten einer Bridge 0.5.1 ab. Leser der Read
API, die `finishHistory` auswerten, müssen gleiche `sourceRevision` innerhalb
eines Blocks zulassen und vor der Bridge aktualisiert sein
([RELEASE.md](RELEASE.md#upgrade-reihenfolge-bei-getrennten-rechnern)).

`0.5.0` brachte zuvor vor allem den geschützten Zugang und die Trennung von
Wettkämpfen:

- **Zugang:** Eine Bridge schreibt erst nach einmaliger Freigabe am Live Server;
  der frühere, öffentlich bekannte Standardschlüssel wird nicht mehr angenommen
  (#14, #34). Bei All-in-One gibt der Installer die lokale Bridge selbst frei.
  Änderungen in Bridge Control verlangen eine Anmeldung mit lokalem Konto
  (#56). HTTPS/WSS läuft über einen vorhandenen Reverse Proxy (#14). Kein
  Secret steht mehr in einer Prozesskommandozeile (#31).
- **Getrennte Wettkämpfe:** Ein Live Server nimmt nur eine schreibende Bridge
  an; unter Linux legt `winlaufen-web --add-instance` weitere Live-Server-
  Instanzen je Wettkampf an (#15).
- **Lese-API:** je Klasse die Tabelle jeder Runde (`classes[].rounds`) und die
  Runde je Tabelle und Einlaufhinweis (`roundOrHeat`); Staffel-Startlisten mit
  `teamName` und `members` (#74).
- **Diagnose und Bedienung:** Grund einer Störung der WinLaufen-Quelle und Alter
  der letzten Daten in Bridge Control und `--status` (#22, #32);
  `winlaufen-web --check` (#12); Wettkampf-Zeitzone in Bridge Control (#23);
  gemeinsamer UI-Standard mit Hell/Dunkel (#27, #24); `--purge` entfernt nur
  eigene Dateien (#33) und wirkt auch allein (#77).
- **Windows:** Presentation Node ist auch unter Windows installierbar (#83).
  Neben dem ZIP gibt es eine Setup-EXE (Inno Setup) als Hülle um den
  PowerShell-Installer (#13). Hinweise nennen das Kommando der eigenen
  Plattform (#87).

Beim Upgrade auf 0.5.0 gilt bei getrennten Rechnern zusätzlich: danach die
Kennung der Bridge am Live Server freigeben.

`0.4.5` vereinheitlichte zuvor unter Linux Upgrade und
Statusabfrage nach ADR-002 der übergreifenden Produktionsarchitektur. Ein
Upgrade startet nur zuvor laufende Dienste neu, gestoppte bleiben gestoppt, und
der Autostart bleibt unverändert. Startet die neue Version nicht, stellt der
Installer Programmstand und Dienstzustände wieder her; Konfiguration, Startliste und Daten bleiben dabei unberührt.
`winlaufen-web --status` zeigt lesend Dienste, Erreichbarkeit, Adressen und die
WinLaufen-Verbindung; `--version` nennt zusätzlich Herkunft und Zeitpunkt der
Installation. Ein Paket mit dem bereits installierten Stand ändert nichts
([INSTALLATION.md](INSTALLATION.md#34-upgrade-aus-einem-neuen-releasepaket)).
Anwendung und Bridge-Contract sind gegenüber 0.4.4 unverändert.

`0.4.4` brachte zuvor unter Linux das Verwaltungskommando
`winlaufen-web` mit: `--version` zeigt installierte und laufende Version,
`--upgrade` lädt das neueste Release, prüft die Prüfsumme und aktualisiert mit
dem bestehenden Profil, `--uninstall` entfernt die Installation
([INSTALLATION.md](INSTALLATION.md#34-upgrade-aus-einem-neuen-releasepaket)).
Anwendung und Bridge-Contract sind gegenüber 0.4.3 unverändert.

`0.4.3` behob zuvor den Verlust schnell aufeinander
folgender Zieleinlaufhinweise
([Issue #8](https://github.com/richtertoralf/winlaufen-web/issues/8)). Die
Bridge bewahrt die originalen Hinweise jetzt begrenzt in `finishHistory` auf,
auch wenn mehrere Ergebnisstände zu einem Snapshot zusammengefasst werden.
Startlisten tragen zusätzlich ihre Herkunft `originStreamId`. Beides sind
additive Felder der Read API ([API.md](API.md#einlaufhinweise-finishhistory)).
Bei getrennten Rechnern gilt beim Upgrade wieder verbindlich: zuerst Live
Server, danach Bridge.

`0.4.2` erweiterte zuvor die WinLaufen-Kompatibilität der
Bridge. Neben dem aktuellen Sprecher-PC-Protokoll werden ältere
Legacy-Protokollvarianten unterstützt. Legacy-Daten werden ausschließlich am
Eingang der Bridge normalisiert und anschließend über dieselbe kanonische
Datenpipeline verarbeitet.

Bridge Control erkennt lokal, ob ein aktuelles oder ein Legacy-Protokoll
verwendet wird. Bei Legacy erscheint eine Update-Empfehlung. Diese Diagnose
bleibt vollständig in Bridge Control und wird weder an den Live Server noch an
externe Verbraucher übertragen.

Die Legacy-Unterstützung wurde am 13.09.2026 bei einem realen Wettkampf in
Oederan mit Uhr- und Ergebnisdaten im End-to-End-Betrieb erfolgreich getestet.

`0.4.1` führte zuvor die generische Read API des Live Servers sowie die
Zeitmesspunkte für WinLaufen-Uhrtelegramme ein. Dazu kamen Korrekturen für den
Windows-Betrieb und den Installer.

`0.4.0` brachte zuvor den Startlistenweg — Import in Bridge Control, persistenter
Bestand in der Bridge, Übertragung zum Live Server und klassenweise Anzeige im
Web Viewer — sowie die ersten fertigen Releasepakete für Linux amd64 und
Windows x64.

Die Grenzen aus [Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen) gelten für
`0.5.4`. In `0.4.5` hatte Bridge Control noch keine Anmeldung, und der
Bridge-Ingest verwendete ein bekanntes Default-Secret; beides ist mit `0.5.0`
abgelöst (#56, #14, #34).

</details>

## Abnahmestand

Die realen Installations- und Wettkampftests mit ihren jeweiligen Grenzen stehen
in [SMOKE_TESTS.md](SMOKE_TESTS.md). Ein Test einer älteren Version ist keine
vollständige Abnahme der aktuellen Version.

## Geplant, noch nicht vorhanden

Ein `.msi` und eine Installation über `winget` sind nicht vorgesehen.

Offene Aufgaben und Ideen stehen in [PRIORITAETEN.md](PRIORITAETEN.md). Das
Releasepaket für Linux gibt es derzeit nur für AMD64. Unter Windows ist die
Installation bisher nur auf dem realen WinLaufen-PC geprüft, auf dem ohnehin ein
System-Java installiert ist.

### Bekannte technische Punkte für den nächsten Arbeitsblock

| Punkt | Auswirkung heute |
|---|---|
| Der `WinLaufenClient`-Test belegt lokal TCP 4444. | `./mvnw clean package` kann auf einem Rechner scheitern, auf dem WinLaufen mit aktiver Sprecher-PC-Verbindung läuft. Vor dem Bauen dort **Trennen** wählen. |
| Windows PowerShell 5.1 stellte Umlaute in den Installerausgaben von **`v0.4.0`** falsch dar. | **Behoben in 0.4.1** ([Issue #5](https://github.com/richtertoralf/winlaufen-web/issues/5)). Das veröffentlichte `v0.4.0`-ZIP zeigt es weiterhin; nur die Anzeige war betroffen, Installation und Konfiguration waren korrekt. |
| Installation und Upgrade bei laufender und verbundener Sprecher-PC-Schnittstelle sind unter Windows mit WinLaufen 21.0 abgenommen, auch die Aktualisierung von 0.5.1 auf 0.5.2 ([Protokoll 0.5.2](SMOKE_TESTS.md#protokoll-abnahme-052-mit-winlaufen-210-03122026)) und der Klickweg aus Bridge Control von 0.5.2 auf 0.5.3 ([Protokoll 0.5.3](SMOKE_TESTS.md#protokoll-abnahme-053-mit-winlaufen-210-05122026)), von 0.5.3 auf 0.5.4 das Verwaltungskommando ([Protokoll 0.5.4](SMOKE_TESTS.md#protokoll-abnahme-054-mit-winlaufen-210-06122026)). Unter Linux ist das nicht geprüft. | Aktualisiert wird weiter außerhalb des Wettkampfs, denn die Ergebnisanzeige ist dabei unterbrochen: vorher **Trennen**, danach **Verbinden**. |
