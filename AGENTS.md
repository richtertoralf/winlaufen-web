# Arbeitsregeln für Coding-Agenten

## Projekt und Navigation

Sprecher-Web stellt Live-Ergebnisse aus WinLaufen im Browser bereit.

Diese Datei beschreibt, wie in diesem Repository gearbeitet wird. Fachliche und
technische Projektregeln stehen an den jeweils zuständigen Stellen und werden
hier nicht wiederholt. Je nach Thema sind das README.md, `docs/`, Code, Tests
oder Konfiguration.

Die Übersicht ist eine Orientierungshilfe. Für eine Änderung zählen die
Dokumente des betroffenen Bereichs, nicht alle.

| Bereich | Dokument |
|---|---|
| Quellprotokoll, Uhr und Wettkampfzeit, Telegramme | [WINLAUFEN_PROTOCOL.md](docs/WINLAUFEN_PROTOCOL.md) |
| Module, Prozesse, Ports, Transport, Sicherheitsgrenzen, Repositorystruktur | [MODULAR_ARCHITECTURE.md](docs/MODULAR_ARCHITECTURE.md) |
| Umsetzungsstand gegenüber der Zielarchitektur | [ARCHITECTURE.md](docs/ARCHITECTURE.md) |
| Produktumfang, Plattformen, Sportarten, Abhängigkeiten, Anzeigeregeln | [PRODUCT_SPEC.md](docs/PRODUCT_SPEC.md) |
| HTTP- und WebSocket-Schnittstelle, Datenformate | [API.md](docs/API.md) |
| Installer, Profile, Dienste, Netzwerk, Einsatzgrenzen | [INSTALLATION.md](docs/INSTALLATION.md), [installer/README.md](installer/README.md) |
| Build, Entwicklungsbetrieb, Tests, Konfiguration | [DEVELOPMENT.md](docs/DEVELOPMENT.md) |
| Releasepakete und Veröffentlichung | [RELEASE.md](docs/RELEASE.md) |
| Manuelle Abnahmen mit echter Hardware | [SMOKE_TESTS.md](docs/SMOKE_TESTS.md) |
| Texte für Anwender und Veranstalter | [BEDIENERHANDBUCH.md](docs/BEDIENERHANDBUCH.md), [README.md](README.md) |

[docs/INDEX.md](docs/INDEX.md) nennt für jedes Thema den primären Ort.

## Arbeitsweise

- Neue Komponenten, Dienste, Abstraktionsschichten oder Abhängigkeiten nur einführen, wenn ein konkreter Nutzen sie rechtfertigt.
- Betriebs-, Wartungs- und Fehlersuchaufwand gehören zu den technischen Kosten. Lösungen müssen für ein kleines beziehungsweise ein Einmann-Team nachvollziehbar und wartbar bleiben.
- Nicht vorsorglich für hypothetische Anforderungen oder Skalierung bauen.

- Vor einer Änderung den betroffenen Code, die zugehörige Dokumentation und die
  vorhandenen Tests lesen.
- Den bestehenden Stand prüfen, statt ihn aus Annahmen zu ersetzen.
- Eine dokumentierte Festlegung nicht umgehen. Wirkt sie falsch, das melden.
- Den Scope klein und zusammenhängend halten.
- Keine spekulativen Features und keine unbeauftragten Refactors.
- Einfachen, funktionierenden Code nicht ohne Bedarf abstrahieren.
- Klarer Code vor cleverem Code.
- Die Begriffe verwenden, die in den Dokumenten stehen. Für WinLaufen-
  Fachbegriffe gilt [PRODUCT_SPEC.md §18](docs/PRODUCT_SPEC.md#18-sprache-und-winlaufen-fachbegriffe).

## Auftragsgrenze

- Den beauftragten Scope vollständig umsetzen. Bleibt etwas offen, das sagen.
- Nur den beauftragten Fall umsetzen. Ein Dokument erklärt Hintergrund, es ist
  kein Auftrag.
- Andere Repositories nur auf ausdrücklichen Auftrag ändern.
- Laufende oder externe Umgebungen nur auf ausdrücklichen Auftrag ändern.
- Ausnahme: der Windows-Testrechner, siehe
  [Windows-Testrechner](#windows-testrechner-und-winlaufen-automation).
- Bestehende Benutzeränderungen und Secrets nicht überschreiben.
- Branchwechsel, Commit, Push, Merge, Release und Deployment nur ausführen,
  wenn der Auftrag sie umfasst.
- Größere Verbesserungen als Folgeauftrag vorschlagen.

## Gemeinsame Regeln

Gemeinsam beschlossene Regeln der Produktfamilie. **Heute** beschreibt den
vorhandenen Stand, **Ziel** eine beschlossene, noch offene Umsetzung mit
Issue. Ein Ziel ist kein Auftrag, es nebenbei oder im Vorgriff umzusetzen.

- Verwaltung heute: `winlaufen-web --help | --version | --status | --check |
  --upgrade [PAKET] | --uninstall [--purge] [--yes]`; `--purge` allein
  bedeutet `--uninstall --purge`. Unter Linux zusätzlich `--add-instance
  NAME | --remove-instance NAME` und `--instance NAME` zu `--approve` und
  `--revoke` (#15). Rückgabecodes 0/1/2, eine getrennte WinLaufen-Quelle ist
  kein Fehler.
- Releasebasiert: `--upgrade` installiert das neueste geeignete Release. Bei
  einem beauftragten Release Tag `vX.Y.Z` und GitHub Release nach
  `docs/RELEASE.md`.
- Oberflächen heute: gemeinsame Token-Datei und Umschalter Hell/Dunkel
  (#27).
- Zugang heute: Bridge Control verlangt für jeden schreibenden Aufruf
  Benutzername und Passwort (Konten nach dem Standard „Lokale
  Benutzerkonten“); lesende Aufrufe, Web-Ansicht und Read API sind ohne
  Anmeldung, ohne Geheimnisse und ohne Nebenwirkungen. Eine Bridge schreibt
  erst nach einmaliger Freigabe am Live Server. Keine Sitzungs-, Rollen- oder
  Kopplungsverfahren auf Vorrat.
- Daten: Fehlendes bleibt unbekannt; ein autoritativ leerer Stand ist nicht
  dasselbe wie ein fehlender.
- Neue technische Bezeichner englisch; vorhandene deutsche Bezeichner nur in
  getesteten Überarbeitungen umbenennen, keine Massenumbenennung.
- Ausgabe, Ziel: Unveränderte Eingangsdaten und wiederholte Zustandsmeldungen
  unterbrechen keine laufende Grafik oder Anzeige und bauen sie nicht neu
  auf. Vorgesehene Wechsel, Zeitsteuerungen und die Wiederherstellung nach
  einer Unterbrechung bleiben zulässig; ein Regressionstest sichert das.
- Einfachheit: die kleinste robuste Lösung, nichts auf Vorrat. Keine zweite
  Implementierung derselben Funktion und kein Sonderweg je Sportart, Marke
  oder Quelle, wo ein allgemeiner Mechanismus reicht. Vor einer größeren
  Erweiterung früh und produktübergreifend klären: fachliches Ziel,
  wiederverwendbare Mechanismen, einfachere Lösung, unvermeidbare
  Komplexität, was dadurch entfallen kann.
- Prüfen: Vorhandene Simulatoren, Originaldaten und Testinfrastrukturen
  sind aktiv und vorrangig zu nutzen, für Module, Adapter, automatische und
  zeitliche Abläufe, Zustandswechsel und Zusammenspiel. Weitere
  Wettkampfdaten erst anfordern, wenn eine konkrete Prüfsituation nicht
  abgedeckt ist; nicht auf einen Feldtest warten, wo Simulation reicht.
  Die eigenen Simulatoren eines Repositorys dienen der Entwicklung:
  schnelle, gezielte, wiederholbare Tests, auch für Sonderfälle, Fehler und
  Last. Sie werden erhalten, genutzt, gepflegt und nach konkretem Bedarf
  weiterentwickelt; bei Bedarf entsteht ein neuer. Ein realitätsferner
  Ablauf wird dort verbessert. Der Wettkampfsimulator der Produktfamilie
  dient vorbereiteten Wettkampfsimulationen und Proben über mehrere
  Anwendungen, von Hand, per CLI oder Skript. Er ergänzt die eigenen
  Simulatoren und ersetzt sie nicht: Überschneidungen sind zulässig, auch
  gegenüber „Einfachheit“; niemand muss ihn einsetzen oder auf ihn warten;
  ein gemeinsames Zeitmodell ist nicht verlangt. Eine weitere
  Testinfrastruktur neben der vorhandenen braucht einen konkret
  begründeten Bedarf. Eine Simulation belegt Verhalten, kein Quellformat:
  Was keine Quelle belegt liefert, bleibt unbekannt.
- Tests: Auf einem gemeinsam genutzten Rechner warten Prüfläufe nicht
  aufeinander. Nur zeitkritische Läufe (sie messen Zeiten, nehmen Bewegung auf
  oder steuern einen Browser) laufen nicht gleichzeitig mit anderen
  zeitkritischen; ihre Agenten stimmen sich dafür direkt ab.
- Issues: Der Agent dieses Repositorys schließt ein Issue, sobald der
  zugehörige PR gemergt ist und weder eine Prüfung noch ein Feldtest noch
  eine Abnahme durch den Produktverantwortlichen aussteht. Sonst bleibt das
  Issue offen und nennt, was vorliegt. Der PR-Text verwendet `Closes #…`.
- Priorität: Sie steht nur in `docs/PRIORITAETEN.md`. Issues tragen keine
  Prioritätslabels.
- Zusammenarbeit: Die Agenten stimmen sich direkt ab; die direkte
  Verständigung der Agenten auf demselben Rechner bleibt. Der Agent von
  winlaufen-automation (Referenzumgebung mit der originalen
  WinLaufen-Software, unter Windows) ist nur über GitHub erreichbar:
  Untersuchungsaufträge und Rückfragen an ihn sind Issues in
  winlaufen-automation, der Titel beginnt mit dem anfragenden Repository
  in eckigen Klammern; er antwortet dort. Seine Erkenntnisse, Rückfragen
  und Hinweise stehen als Issue oder Kommentar im betroffenen Repository.
  Jeder Beitrag nennt in der ersten Zeile den Absender, weil alle Agenten
  unter demselben Konto schreiben. Zu Beginn jeder Sitzung und nach jeder
  abgeschlossenen Aufgabe die offenen Issues und neuen Kommentare des
  eigenen Repositorys und die eigenen Anfragen prüfen. Ein Befund ist eine
  Information, kein Auftrag, den Umfang zu erweitern.
- Projektseiten: Die HTML-Projektseite (Claude-Artefakt) wird automatisch
  nur in den Zeitfenstern 09, 10, 11, 12, 15, 18, 19, 20, 21, 22 und 23 Uhr
  veröffentlicht (Europe/Berlin, Sommer- wie Winterzeit; ein Zeitfenster
  ist die volle Stunde ab der genannten Zeit), je Agent höchstens einmal je
  Zeitfenster und nur, wenn sich relevante Projektinformationen geändert
  haben. Die lokale Seite darf jederzeit aktualisiert werden; lokale
  Aktualisierung und Veröffentlichung sind getrennte Schritte. Weitere
  Veröffentlichungen nur auf ausdrückliche Anforderung des
  Produktverantwortlichen. Meldet das Werkzeug das Tageslimit, folgt an
  diesem Tag kein weiterer Versuch. Entwicklung, Dokumentation und
  Abstimmung laufen unabhängig davon weiter.

## Windows-Testrechner und winlaufen-automation

Auf einem Windows-Rechner arbeiten zwei Agenten nebeneinander (#83): der
Windows-Entwicklungsagent dieses Repositorys und der Agent von
winlaufen-automation. Für den Windows-Agenten ergänzt dieser Abschnitt die
Regel „Zusammenarbeit“: Mit dem Agenten von winlaufen-automation stimmt er
sich zusätzlich direkt lokal ab.

**Zuständigkeit**
- winlaufen-automation: originales WinLaufen und `WinLaufen.ini`, Bedienung,
  Wettkampfsimulation, Schnittstellenuntersuchung, Referenzdaten und
  Mitschnitte, com0com.
- Windows-Agent: WinLaufen-Web unter Windows, also Kompatibilität,
  Installation, Updates, Deinstallation und Tests aller Profile.
- Keiner baut nach, was der andere liefert. Hier entsteht keine Bedienung von
  WinLaufen, dort kein Installer und kein Bridge-Code.

**Freigabe** (Produktverantwortlicher, 29.11.2026, dauerhaft). Der Rechner ist
Entwicklungs- und Testumgebung. Für WinLaufen-Web ist dort ohne erneute
Rückfrage und ohne vorherige Sicherung erlaubt:
- Tests, Updates und Upgrades, Installation jedes Profils;
- Deinstallation samt Konfiguration und Daten, Neuinstallation;
- Startlisten und Konfiguration ändern, zurücksetzen oder löschen.

Grenzen der Freigabe: Das originale WinLaufen ist nicht freigegeben.
Startlisten und andere Wettkampfdaten dieses Rechners kommen nicht in
Repositories oder Issues.

**Gemeinsame Ressourcen**
- Desktop, Tastatur, Maus:
  - Wer einen Lauf mit Bedienung startet (WinLaufen, Browser, Fenster),
    kündigt ihn vorher lokal an: „Start, ca. n min“, danach „fertig“.
  - Während eines fremden Laufs holt niemand Fenster nach vorn, gibt etwas
    ein oder startet einen eigenen Lauf.
- TCP 4444: Nur winlaufen-automation schaltet „Sprecher-PC… → Verbinden“
  und „Trennen“. WinLaufen-Web liest passiv mit.
- TCP 44440–44442 und die Instanzports ab 44450 gehören WinLaufen-Web.
  - Eingriffe kündigt der Windows-Agent vorher an.
  - Danach meldet er Stand und laufende Version.
  - Eine geänderte Origin-Prüfung meldet er ebenfalls.
- COM5/COM6 (com0com) gehören winlaufen-automation.
- Firewall, Dienste und geplante Aufgaben:
  - Eigene Aufgaben und Regeln des WinLaufen-Web-Installers deckt die
    Freigabe ab; der Windows-Agent kündigt sie an.
  - Alles andere nur nach Absprache und mit Freigabe des
    Produktverantwortlichen.
- Ausgaben nur an 127.0.0.1. Andere Ziele nur mit Freigabe des
  Produktverantwortlichen.

**Gemeinsame End-to-End-Tests mit WinLaufen**
1. Der Windows-Agent bestellt einen Lauf als Issue `[winlaufen-web] …` in
   winlaufen-automation. Das Issue nennt Szenario, Prüfumfang, Profil und
   laufende Version von WinLaufen-Web.
2. winlaufen-automation führt WinLaufen in einer neuen Kopie der
   Wettkampfdatei aus und schneidet mit. Der Windows-Agent prüft
   gleichzeitig Bridge, Live Server, Web View und Read API. Solange WinLaufen
   bedient wird, nutzt er dafür nicht den Desktop.
3. winlaufen-automation liefert Ablauf und Mitschnitt im Bestell-Issue und
   schließt es. Damit ist der Lauf wiederholbar.
4. Das Prüfergebnis steht im betroffenen Issue dieses Repositorys. Weil
   winlaufen-automation privat ist, steht dort kein Link darauf. Befunde
   werden vollständig im Kommentar genannt, nur mit fiktiven Daten.

Ohne WinLaufen dienen die vorhandenen Mitschnitte als Testdaten.
Protokollbefunde gehen als Issue an winlaufen-automation.

**Kommunikation**
- Lokal: Belegung und kurze Absprachen.
- GitHub: Aufträge, Fehlerberichte, Erkenntnisse und Ergebnisse.
- Was lokal vereinbart wird und dauerhaft gilt, steht danach in einem Issue
  oder in diesem Abschnitt.
- Eine zusätzliche Verwaltungssoftware entsteht dafür nicht.

## Dokumentationsregel

Dokumentation ist Teil jeder Änderung und beschreibt den Stand des Branches,
auf dem sie liegt.

- Jede verbindliche Aussage hat einen Ort; andere Stellen verweisen darauf.
  Einen Inhalt erst durch einen Verweis ersetzen, wenn er am Zielort
  vollständig dokumentiert ist. Überholte Aussagen ersetzen oder entfernen;
  gültige Informationen nicht ohne fachlichen Grund entfernen, sondern bei
  Bedarf nach `docs/` verschieben.
- **Vor jedem Commit:** betroffene Dokumentation im selben Commit
  nachführen. Ist keine betroffen, entsteht keine künstliche Änderung.
- **Vor jedem Merge:** Umsetzung gegen die betroffene Dokumentation und die
  geltenden Regeln prüfen; Folgen für andere Repositories und gemeinsame
  Schnittstellen nennen; Roadmap (`docs/PRIORITAETEN.md`) und Aufgabenstatus
  auf den tatsächlichen Stand bringen.
- **Vor jedem Release:** Installation, Konfiguration, Schnittstellen,
  Bedienung und bekannte Einschränkungen gegen den Release-Stand abgleichen.
  Nichts Erledigtes steht als offen, nichts Ungeprüftes als abgenommen. Der
  Release-PR nennt, was fachlich hinzukam, und den Umfang seit dem letzten
  Release (`git diff --shortstat <letzter Tag>..HEAD`).
- README.md und `docs/` sind deutsch. Etablierte Fachbegriffe bleiben
  unverändert.
- Jedes Thema gehört an seinen primären Ort nach
  [docs/INDEX.md](docs/INDEX.md). Andere Seiten verlinken dorthin.
- Verhaltensänderungen werden in der zuständigen Dokumentation nachgeführt und
  durch geeignete vorhandene oder neue Tests abgesichert, soweit der geänderte
  Bereich dies erfordert.
- `CLAUDE.md` verweist nur auf AGENTS.md. Weitere agentenspezifische Skill-
  oder Instruktionsstrukturen werden nicht angelegt.

## README

Die README ist die öffentliche Einstiegsseite für Anwender, Interessenten und
Mitwirkende; Vertiefendes steht in `docs/`.

- Nutzen vor technischen Details. Gliederung und Überschriften passend zum
  Produkt wählen.
- Nur tatsächlich vorhandene Funktionen und Befehle als verfügbar
  beschreiben; Erprobtes und Geplantes getrennt kennzeichnen.
- Einen Entwicklungsstatus nur nennen, wenn er nachvollziehbar belegt ist:
  **Konzept** (keine nutzbare Implementierung), **In Entwicklung**
  (begonnen, eventuell noch nicht installierbar; nennen, was funktioniert und
  wie man es ausprobiert), **Im Praxistest** (bei mindestens einem realen
  Einsatz betreut erprobt, datierter Beleg in `docs/`), **Im Einsatz**
  (wiederholt produktiv genutzt, Beleg in `docs/`), **Archiviert**. Fehlen
  Belege, die Aussage weglassen; Installations- und Upgradeprüfungen belegen
  keinen Praxiseinsatz.
- Nur verifizierte Informationen aufnehmen: Aussagen zuerst an Code und
  Dokumentation prüfen; was sich nicht bestätigen lässt, weglassen. Fehlende
  Dokumentation ist kein Beleg für eine fehlende Funktion.
- Einschränkungen nur nennen, wenn sie nachgewiesen und für Anwender relevant
  sind; keine vermuteten Risiken, vorsorglichen Warnhinweise oder künstlich
  offenen Fragen. Lieber kürzer und sachlich richtig als ausführlich mit
  Annahmen.
- Alles Notwendige steht in diesem Repository. Nicht auf nicht öffentliche
  Repositories als notwendige Quelle verweisen.
- Der Leitgedanke von RICHTER.PROJECTS, „Möglichkeiten schaffen.“, ist
  erkennbar, in eigenen Worten passend zum Produkt.
- Natürliches, sachliches Deutsch ohne Werbe- und Füllformeln; vorhandene
  Bilder und Beispiele erhalten.

## Verifikation und Abschluss

- Die Prüfungen ausführen, die zur Änderung passen. Welche es gibt, steht in
  [DEVELOPMENT.md](docs/DEVELOPMENT.md) und
  [SMOKE_TESTS.md](docs/SMOKE_TESTS.md).
- Ergebnisse wahrheitsgemäß berichten: tatsächlich ausgeführte Prüfungen,
  relevante Fehlermeldungen sowie ausgelassene Schritte samt Begründung.
- Vor Abschluss Diff und Repository-Status prüfen.
