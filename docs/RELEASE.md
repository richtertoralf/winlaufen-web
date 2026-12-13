# Sprecher-Web — Release-Prozess

Zielgruppe: Entwickler und Integratoren sowie Maintainer.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

Aktuelle Version: `0.6.2`.

Ein Release wird ausschließlich aus einem Git-Tag im Format `vX.Y.Z` gebaut.
Die Version im Root-POM und die Parent-Versionen aller dort aufgeführten Module
müssen dabei exakt `X.Y.Z` lauten; eine `-SNAPSHOT`-Version wird abgelehnt.

## Versionsquellen

Es gibt zwei getrennte Versionsangaben, die nicht vermischt werden dürfen:

- Die **Maven-Projektversion** im Root-POM, identisch als Parent-Version in
  allen Modulen, ist die einzige Quelle der Produktversion.
- Die **Version-Badge** oben in `README.md` zeigt dieselbe Version für Besucher
  der Repository-Hauptseite. Sie ist bewusst statisch und kein von GitHub
  abgeleiteter `latest`-Wert, damit sie immer genau den Stand dieses Repositorys
  nennt, und verlinkt auf `pom.xml`. Sie wird deshalb bei jedem Release
  mitgeführt (siehe Vorbereitung). `installer/tests/run-installer-tests.sh`
  vergleicht Badge, Download-Links im README und die Angabe „Aktuelle
  Version" in diesem Dokument mit der Root-POM-Version.
- Die **Build-ID** ist die Git-Commit-ID des gebauten Standes, bewusst kein
  Release-Tag. Sie kommt vom `git-commit-id-maven-plugin`, das die Angabe mit
  JGit direkt aus `.git` liest; ein Git-Programm auf dem Pfad ist dafür nicht
  nötig, der Weg ist unter Linux und Windows identisch. Die Konfiguration im
  Root-POM schließt jeden Tag vom Treffer aus, sodass immer die abgekürzte
  Commit-ID entsteht, bei nicht committierten Änderungen mit dem Zusatz
  `-dirty`.

Beide Werte setzt der Build per Maven Resource Filtering in `viewer.html` bzw.
`index.html` ein; die Fußzeile beider Oberflächen lautet damit
`Sprecher-Web · Version X.Y.Z · Build <commit>`. Von Hand hinterlegt ist keiner
der beiden Werte, und die UI-Vertragstests prüfen beide in der ausgelieferten
Fußzeile.

Ohne Git-Metadaten — etwa beim Build aus einem entpackten Source-Archiv —
schlägt der Build **nicht** fehl. Das Plugin liefert dann keine Angabe, und es
bleibt der im Root-POM hinterlegte Rückfallwert `unbekannt` stehen.

`dist/VERSION` ist von alledem unberührt und bleibt unverändert: Es enthält
weiterhin `git describe --always --dirty` als Kennzeichnung des Build-Standes
der Distribution und ist **keine** Produktversion. Für die Oberfläche ist diese
Angabe bewusst nicht geeignet, weil `git describe` auf einem getaggten Commit
den Tag statt der Commit-ID liefert.

## Vorbereitung

1. Die Version im gesamten Maven-Reaktor mit der gepinnten Version des Maven
   Versions Plugin aktualisieren:

   ```sh
   ./mvnw org.codehaus.mojo:versions-maven-plugin:2.21.0:set \
     -DnewVersion=X.Y.Z -DprocessAllModules=true -DgenerateBackupPoms=false
   ```

2. Die Version-Badge oben in `README.md` auf `X.Y.Z` setzen und die
   Versionsangaben in `README.md` (Projektstatus und Lizenz, Download-Links
   für Windows und Linux), `docs/STATUS.md`, die Zeile `VERSION=` in
   `docs/QUICKSTART_CLOUD.md` sowie in diesem Dokument nachziehen:

   ```text
   ![Version](https://img.shields.io/badge/version-X.Y.Z-blue)
   ```

3. Den vollständigen Versionsvertrag und Build prüfen:

   ```sh
   ./installer/common/verify-release-tag.sh vX.Y.Z
   ./mvnw clean package
   ```

4. Den vollständigen Stand reviewen und committen.
5. Den freigegebenen Commit mit `vX.Y.Z` taggen.
6. Den Tag zu GitHub übertragen. Der Push des Tags erzeugt das öffentliche
   GitHub Release samt Distributionen; es gibt keinen separaten Freigabeschritt.

Der Workflow `.github/workflows/release.yml` checkt exakt den vom Tag
referenzierten Commit aus. Danach laufen mit JDK 25 und dem Maven Wrapper der
vollständige Build, alle Maven-Tests, die Installer-Tests und der Fan-out-Smoke-
Test. Ein Fehler in einem dieser Schritte verhindert die Veröffentlichung.

Linux amd64 und Windows x64 werden auf den jeweiligen GitHub-Runnern separat
gebaut. Beide Distributionen verwenden die vorhandenen `build-dist`-Skripte
und enthalten eine plattformspezifische `jlink`-Runtime. Erst wenn beide Pakete
erfolgreich vorliegen, erzeugt der Workflow `SHA256SUMS` und das GitHub Release.

## Lokale Distribution erzeugen

Nach dem [Quellcode-Build](DEVELOPMENT.md#aus-dem-quellcode-bauen) kann eine
Distribution mit gebündelter Java-Runtime erstellt werden:

```sh
./installer/common/build-dist.sh --with-runtime
```

```powershell
.\installer\common\build-dist.ps1 -WithRuntime
```

Die Skripte bauen mit dem Maven Wrapper und schreiben standardmäßig nach
`dist/`. `--skip-build` bzw. `-SkipBuild` verwendet bereits gebaute Artefakte.
Die Runtime entsteht mit `jlink` für das System, auf dem gebaut wird;
ein Cross-Build wird nicht vorgenommen. Ohne die Runtime-Option benötigt
der Zielrechner System-Java ≥ 25. Veröffentlichte Pakete enthalten die Runtime.

## Erzeugte Artefakte

Erwartete Assets für `v1.2.3`:

| Asset | Was es ist |
| ----- | ----------- |
| `winlaufen-web-1.2.3-linux-amd64.tar.gz` | Binary Distribution für Linux amd64 |
| `winlaufen-web-1.2.3-windows-x64.zip` | Binary Distribution für Windows x64 |
| `winlaufen-web-1.2.3-windows-x64-setup.exe` | Setup-Assistent für Windows x64 (Inno Setup), enthält dieselbe Distribution |
| `SHA256SUMS` | Prüfsummen aller Assets |

Beide Archive sind **Binary Distributions**, keine plattformnativen
Installationsprogramme. Ein Archiv enthält ein einziges Wurzelverzeichnis mit
`lib/` (die Anwendungs-JARs), `runtime/` (die plattformspezifische
`jlink`-Runtime), `installer/` (dieselben Installer- und Deinstallationsskripte
wie im Repository) und `VERSION`. Installiert wird daraus mit
`installer/linux/install.sh` bzw. `installer\windows\Install-WinLaufenWeb.ps1`;
Git, Maven und ein JDK werden dafür nicht benötigt.

Die Setup-EXE baut der Job `windows-package` mit Inno Setup aus
`installer\windows\WinLaufenWeb-Setup.iss` und derselben Distribution wie das
ZIP (`ISCC.exe /DAppVersion=<version> /DDistDir=<distribution>`). Sie ist nur
eine Hülle: Sie fragt die Rolle ab, ruft `Install-WinLaufenWeb.ps1` auf und
trägt sich unter „Apps“ ein; die Deinstallation ruft
`Uninstall-WinLaufenWeb.ps1`. Fehlt Inno Setup auf dem Runner, installiert der
Job es über Chocolatey.

Ausdrücklich **nicht** erzeugt werden ein `.msi`, ein Linux-Paket (`.deb`,
`.rpm`) oder ein `winget`-Manifest. Auch ein ARM64-Paket für den
Raspberry Pi wird derzeit nicht gebaut; dort gilt der Weg über den Quellcode.

Die beiden Installationswege für Anwender und Entwickler sind in
[INSTALLATION.md](INSTALLATION.md) beschrieben.

### Abnahmestand der Pakete von `v0.4.0`

Beide Archive wurden nach der Veröffentlichung real installiert; das Protokoll
steht in [SMOKE_TESTS.md](SMOKE_TESTS.md#protokoll-installation-aus-dem-releasepaket-v040).

| Paket | Abnahme |
| ----- | ------- |
| Linux amd64 | Fresh Installation auf Ubuntu 24.04.4 LTS ohne System-Java, ohne Maven und ohne Source-Checkout; gebündelte Runtime verwendet; reale WinLaufen-Verbindung, Web Viewer und Startliste geprüft |
| Windows x64 | Clean Installation von Sprecher-Web auf einem Windows-11-PC in einer PowerShell als Administrator; gebündelte Runtime trotz vorhandenem System-Java verwendet; originales WinLaufen lief parallel weiter |

Bekannt und in `v0.4.0` enthalten: Der Windows-Installer stellte in Windows
PowerShell 5.1 deutsche Umlaute falsch dar
([Issue #5](https://github.com/richtertoralf/winlaufen-web/issues/5)). Nur die
Konsolenausgabe war betroffen. **Behoben in 0.4.1**; `v0.4.0` bleibt unverändert
und zeigt es weiterhin.

## Upgrade-Reihenfolge bei getrennten Rechnern

Bridge und Live Server können auf verschiedenen Rechnern stehen (Profile
**Bridge only** und **Presentation Node**). Dann laufen sie beim Upgrade
zwangsläufig kurz in verschiedenen Versionen, und das ist nicht in jeder
Richtung unkritisch.

Der Bridge→Live-Server-Contract prüft beim Lesen streng: Ein unbekanntes Feld
wird abgelehnt, nicht ignoriert. Additive Erweiterungen sind deshalb **vorwärts**
kompatibel und nicht rückwärts.

Gemessen zwischen dem Contract des Tags `v0.4.0` und dem Stand mit Zeitmodell:

| Kombination | Ergebnis |
| ----------- | -------- |
| Bridge `0.4.0` → neuerer Live Server | **funktioniert.** Der Snapshot wird vollständig gelesen, die Zeitmessung fehlt einfach (`clockSample` ist `null`). |
| neuere Bridge → Live Server `0.4.0` | **funktioniert nicht.** `UnrecognizedPropertyException: Unrecognized field "clockSample"`; der Live Server schließt die Verbindung, die Bridge verbindet neu, es wird nichts veröffentlicht. |

**Verbindliche Reihenfolge: zuerst den Live Server aktualisieren, danach die
Bridge.** Bei einer All-in-One-Installation ersetzt der Installer beide
gemeinsam; dort stellt sich die Frage nicht.

Die vorwärtskompatible Richtung ist im Repository festgehalten
(`MixedVersionTest` im Contract-Modul) und prüft einen Snapshot in genau dem
Format, das `v0.4.0` schreibt. Die andere Richtung lässt sich nur gegen den alten
Contract zeigen und wurde einmalig gegen einen Build des Tags `v0.4.0` gemessen.

Mit `0.4.3` gilt dieselbe Reihenfolge erneut, weil der Snapshot das Feld
`finishHistory` trägt. Einmalig gegen den Contract des Tags `v0.4.2` gemessen:
Ein Snapshot einer Bridge `0.4.3` wird mit
`UnrecognizedPropertyException: Unrecognized field "finishHistory"` abgelehnt.
Ein Snapshot ohne dieses Feld liest der neue Live Server mit
`finishHistory: null`.

Version `0.5.0` mit `roundOrHeat` je Klassentabelle und je Einlaufhinweis
verlangt dieselbe Reihenfolge. Einmalig gegen den Contract des Tags `v0.4.5`
gemessen (28.11.2026): Ein Snapshot der neuen Bridge wird mit
`UnrecognizedPropertyException: Unrecognized field "roundOrHeat"` abgelehnt.
Ein Snapshot ohne diese Felder liest der neue Live Server mit
`roundOrHeat: null`.

Dasselbe gilt für `rounds` je Klasse. Erneut gegen `v0.4.5` gemessen
(29.11.2026): Ein Snapshot der neuen Bridge wird abgelehnt
(`UnrecognizedPropertyException`). Einen Snapshot der Bridge `v0.4.5` liest der
neue Live Server mit `rounds: null`.

Dasselbe gilt für `teamName` und `members` je Startlisteneintrag (#74). Gegen
`v0.4.5` gemessen (29.11.2026): Eine Startliste der neuen Bridge mit Einträgen
wird mit `UnrecognizedPropertyException: Unrecognized field "teamName"`
abgelehnt; die Meldung „keine Startliste“ (Generation 0, ohne Einträge) liest
der alte Live Server weiter. Eine Startliste der Bridge `v0.4.5` liest der neue
Live Server mit `teamName: null` und `members: null`.

**Version `0.5.2`** ändert den Vertrag zwischen Bridge und Live Server nicht:
`contract/` und `live-server/` sind seit `v0.5.1` unverändert, die Bridge
ändert nur Bridge Control. Eine Bridge 0.5.2 arbeitet deshalb mit einem Live
Server 0.5.1 und umgekehrt; von 0.5.1 aus ist die Reihenfolge bei getrennten
Rechnern frei. Von 0.5.0 aus gilt weiter: zuerst der Live Server (unten).
Unter Windows ändert die Aktualisierung die Firewallregeln bestehender
Installationen: Die Ergebnisanzeige wird zusätzlich im Profil „Öffentlich“ für
das lokale Subnetz freigegeben (#134,
[Windows Defender Firewall](INSTALLATION.md#73-windows-defender-firewall)); das
gehört mit Begründung in die Versionshinweise. Unter 0.5.1 scheitert
`winlaufen-web --upgrade` in der PowerShell mit der Standard-Ausführungsrichtlinie
von Windows (behoben in 0.5.2); von 0.5.1 aus aktualisiert man über das
Startmenü, in der Eingabeaufforderung oder mit der Setup-EXE. Auch das gehört in
die Versionshinweise.

**Version `0.5.3`, Neuer Wettkampf (#166).** Version 0.5.3 ergänzt im Snapshot das Feld
`competitionCleared`. Die Bridge sendet es nur nach „Neuer Wettkampf“ in Bridge
Control, bis zum ersten Ergebnisblock; ohne diese Bedienung ist der Vertrag
unverändert, und die Reihenfolge bleibt frei. Gegen den Contract des Tags
`v0.5.2` gemessen (05.12.2026): Ein Snapshot ohne das Feld wird gelesen, einer
mit dem Feld mit `UnrecognizedPropertyException: Unrecognized field
"competitionCleared"` abgelehnt. Ein Live Server 0.5.2 zeigt dann bis zum ersten
Ergebnisblock des neuen Wettkampfs weiter den bisherigen und die Bridge als
getrennt. **Wer „Neuer Wettkampf“ bei getrennten Rechnern nutzt, aktualisiert
deshalb zuerst den Live Server**; das gehört in die Versionshinweise.

**Version `0.5.3`, Startliste aus der Wettkampfdatei (#158).** Ist eine
Wettkampfdatei (`.wtk`) beteiligt, trägt die Startliste die Felder `sources`,
`competitionInfo` und je Eintrag `computed`. Eine Startliste nur aus einem
Export sendet die Bridge im bisherigen Format. Gegen den Contract des Tags
`v0.5.2` gemessen (05.12.2026, Startlisten der Bridge 0.5.3 aus den
Prüfdateien `J0b.wtk` und `J0b.csv`):

| Startliste der Bridge 0.5.3 | Live Server 0.5.2 |
| ----- | ----- |
| nur aus einem Export | gelesen |
| aus einer Wettkampfdatei | abgelehnt: `UnrecognizedPropertyException: Unrecognized field "computed"` |
| aus einem Export nach einer Wettkampfdatei; deren Ausschreibungsdaten gelten weiter | abgelehnt: `UnrecognizedPropertyException: Unrecognized field "sources"` |
| aus einem Export nach „Neuer Wettkampf“ | gelesen |

Eine abgelehnte Startliste beendet beim Live Server 0.5.2 die Verbindung. Die
Bridge verbindet neu und sendet dieselbe Startliste wieder; bis der Live Server
aktualisiert ist, veröffentlicht er von dieser Bridge nichts, auch keine
Ergebnisse. **Wer bei getrennten Rechnern eine Wettkampfdatei importiert,
aktualisiert deshalb zuerst den Live Server**; das gehört in die
Versionshinweise.

**Version `0.6.2` ändert den Vertrag zwischen Bridge und Live Server nicht.**
Geändert ist nur die Ergebnisanzeige, die der Live Server ausliefert (#133);
die Bridge ist inhaltlich gleich 0.6.1. Die Reihenfolge beim Aktualisieren ist
frei, die neue Anzeige erscheint mit dem Live Server 0.6.2. Von älteren
Versionen gilt die Regel für 0.6.1.

**Version `0.6.1` ändert den Vertrag zwischen Bridge und Live Server nicht.**
Wer von 0.5.5 bis 0.6.0 kommt, kann Bridge und Live Server in beliebiger
Reihenfolge aktualisieren. Die Heats des DSV-Sprints (#203) zeigt der Live
Server; die Regel zum Wettkampfwechsel (#254), die Startzeiten beim Reimport
(#246) und die Rohdatenaufzeichnung (#26) liegen in der Bridge. Jede Änderung
wirkt erst, wenn der jeweilige Teil aktualisiert ist. Von älteren Versionen gilt
die Regel für 0.5.5.

**Version `0.6.0` ändert den Vertrag zwischen Bridge und Live Server nicht.**
Wer von 0.5.5, 0.5.6 oder 0.5.7 kommt, kann Bridge und Live Server in
beliebiger Reihenfolge aktualisieren. Die Darstellung von WinSpringen (#225)
liegt im Live Server, die Regel für unverändert erneut gesendete Zeilen in der
Bridge; beides wirkt erst, wenn der jeweilige Teil aktualisiert ist. Von
älteren Versionen gilt die Regel für 0.5.5.

**Version `0.5.7` ändert den Vertrag zwischen Bridge und Live Server nicht.**
Wer von 0.5.5 oder 0.5.6 kommt, kann Bridge und Live Server in beliebiger
Reihenfolge aktualisieren; die Änderung (#222) liegt allein in der Bridge. Von
älteren Versionen gilt die Regel für 0.5.5.

**Version `0.5.6` ändert den Vertrag zwischen Bridge und Live Server nicht.**
Wer von 0.5.5 kommt, kann Bridge und Live Server in beliebiger Reihenfolge
aktualisieren. Eine leere Ergebnistabelle, die die Bridge 0.5.6 übernimmt (#232),
kennt der Vertrag schon als Klasse ohne Zeilen. Von älteren Versionen gilt die
Regel für 0.5.5. Eine vor dem Update importierte Wettkampfdatei mit FIS-Codes
zeigt den FIS-Code weiter als Nation, bis sie neu importiert wird, denn die
Bridge speichert die gelesenen Einträge (#219). Das gehört in die
Versionshinweise.

**Version `0.5.5` ändert den Vertrag zwischen Bridge und Live Server: zuerst
den Live Server aktualisieren, danach die Bridge.** Zwei additive Felder kommen
dazu, `presentation.event` (#193, unten) und `heatStartTimes` (#189, weiter
unten). Ein Live Server bis 0.5.4 lehnt beide ab. Dazu kommen zwei
Verhaltensänderungen bei Startlisten mit Heats (#199): Startzeiten erscheinen
erst nach der Freigabe, auch die von Heat 1, und eine Wettkampfdatei setzt die
Freigaben zurück. Die Grenze einer Startliste sinkt auf 10 000 Einträge. Alles
das gehört in die Versionshinweise.

**Version `0.5.5` (#193): Die Live-Ergebnisse stehen
still, wenn die Bridge vor dem Live Server aktualisiert wird.** Die Darstellung
reist mit jedem Snapshot und trägt `presentation.event`, sobald eine
Veranstaltung gesetzt ist:

- wenn der Bediener in Bridge Control Titel, Ort oder Datum einträgt,
- schon, wenn eine Wettkampfdatei mit diesen Angaben importiert ist, auch eine
  vor dem Upgrade gespeicherte.

Ein Live Server bis 0.5.4 kennt das Feld nicht und lehnt dann jeden Snapshot
ab, nicht nur den Import. Gemessen mit Live Server `v0.5.4` und dem Stand von
#193: Ohne Veranstaltung laufen die Ergebnisse weiter. Nach dem Import einer
Wettkampfdatei mit Ausschreibungsdaten bleiben Uhr und Ergebnisse stehen, die
Ergebnisanzeige meldet die Verbindung zur Bridge als getrennt, und Bridge
Control zeigt beim Ausgabeziel nur „Verbindung sofort wieder geschlossen“.
Beide Seiten protokollieren den Grund nicht. Das bleibt so, bis der Live Server
aktualisiert ist. **Bei getrennten Rechnern deshalb zwingend zuerst den Live
Server aktualisieren, wie bei 0.5.3**; das gehört deutlich in die
Versionshinweise.

**Version `0.5.4`** ändert den Vertrag zwischen Bridge und Live Server nicht:
`contract/` und `live-server/` sind seit `v0.5.3` unverändert. Korrigiert sind
nur Werte, die die Bridge aus WinLaufen liest (#172 bis #177). Von 0.5.3 aus
ist die Reihenfolge bei getrennten Rechnern frei. Eine gespeicherte Startliste
lädt die Bridge 0.5.4 über dieselben Regeln wie einen Import. Eine unter 0.5.3
gespeicherte Startliste mit verkürzten Startzeiten, wie WinLaufen sie nach
Mitternacht exportiert (`1:00`), gilt deshalb als unbrauchbar: Die Bridge
startet ohne Startliste. Eine unter 0.5.3 aus XLSX, aus der Wettkampfdatei
einer Serie oder mit im Startprotokoll erfassten Startzeiten importierte
Startliste behält ihre damaligen Werte bis zum nächsten Import. **Nach dem
Update die Startliste deshalb neu importieren**, nach Mitternacht aus der
Wettkampfdatei; das gehört in die Versionshinweise.

**Startzeiten je Heat (#189).** Beim Techniksprint trägt jeder Eintrag der
Startliste das Feld `heatStartTimes`. Ohne Heats sendet die Bridge die
Startliste im bisherigen Format. Gegen den Contract des Tags `v0.5.4` gemessen
(06.12.2026): Eine Startliste ohne Heats wird gelesen, aus einem Export wie aus
einer Wettkampfdatei. Eine mit Heats wird mit `UnrecognizedPropertyException:
Unrecognized field "heatStartTimes"` abgelehnt, aus beiden Quellen. Wie bei
#158 beendet das die Verbindung, und der Live Server veröffentlicht von dieser
Bridge nichts mehr, auch keine Ergebnisse. **Wer bei getrennten Rechnern einen
Techniksprint importiert, aktualisiert deshalb zuerst den Live Server**; das
gehört in die Versionshinweise. Eine Startliste, die die Bridge vor dem Update
gespeichert hat, hat keine Heats; nach dem Update den Techniksprint deshalb
neu importieren. **Verhaltensänderung (#199):** Bei einer Startliste mit Heats
veröffentlicht die Bridge Startzeiten nur für freigegebene Heats, auch für
Heat 1. Bis 0.5.4 erschien beim Import der Wettkampfdatei eines Techniksprints
die Startzeit von Heat 1 sofort; ab 0.5.5 erscheinen die Teilnehmer sofort und
die Startzeiten nach der Freigabe in Bridge Control, durch Ergebnisse oder
durch erfasste Startzeiten. Eine Wettkampfdatei und „Neuer Wettkampf“ setzen
die Freigaben zurück, ein Startlisten-Export nicht; Heats mit Ergebnissen gibt
die Bridge danach selbst wieder frei. Das gehört in die Versionshinweise. Mit #189 sinkt außerdem die Grenze einer Startliste von
20 000 auf 10 000 Einträge, für Import und Vertrag. Eine Bridge bis 0.5.4 darf
größere Listen senden, die ein neuer Live Server ablehnt; praktisch ohne
Belang, denn WinLaufen nimmt höchstens 2 000 Teilnehmer je Wettkampf an.

**Herkunft der Einlaufhinweise (#104).** Version `0.5.1` trägt an jedem
Einlaufhinweis das Feld `origin`, und die Hinweise eines Blocks teilen dieselbe
`sourceRevision`. Gegen den Contract des Tags `v0.5.0` gemessen (30.11.2026):
Ein Snapshot der neuen Bridge wird mit `UnrecognizedPropertyException:
Unrecognized field "origin"` abgelehnt; ohne das Feld scheitert er an zwei
Hinweisen mit gleicher Revision (`Invalid finish history pointer`). Einen
Snapshot der Bridge `v0.5.0` liest der neue Live Server mit `origin: null`.
**Bei getrennten Rechnern deshalb zwingend zuerst den Live Server auf 0.5.1
aktualisieren, dann die Bridge**; das gehört in die Versionshinweise. Dasselbe
gilt für Consumer der Read API, die `finishHistory` lesen: Sie müssen gleiche
`sourceRevision` innerhalb eines Blocks zulassen und vor der Bridge 0.5.1
aktualisiert sein.

**Freigabe der Bridge (#14, #34).** Version `0.5.0` nimmt den früheren
Standardschlüssel nicht mehr an. Bei getrennten Rechnern gilt deshalb:

| Kombination | Ergebnis |
| ----------- | -------- |
| Bridge `0.4.5` mit Standardschlüssel → neuer Live Server | **verbindet nicht**; der Live Server lehnt den Standardschlüssel ab |
| neue Bridge → Live Server `0.4.5` | **verbindet nicht**; die Bridge sendet ihren eigenen Schlüssel, den der alte Live Server nicht kennt |
| beide neu | die Bridge wartet, bis ihre Kennung am Live Server einmal freigegeben ist (`sudo winlaufen-web --approve <Kennung>`) |
| eigener, auf beiden Seiten gleich gesetzter Schlüssel | verbindet in jeder Kombination weiter |

Reihenfolge bei getrennten Rechnern: Live Server aktualisieren, Bridge
aktualisieren, dann die Kennung aus Bridge Control am Live Server freigeben. Bis
zur Freigabe überträgt die Bridge nichts; das gehört in die Versionshinweise,
zusammen mit dem Befehl. Bei All-in-One gibt der Installer die lokale Bridge
selbst frei.

Die `schemaVersion` bleibt dabei bewusst `1`. Eine Erhöhung würde die
funktionierende Richtung ebenfalls zerstören, weil die Envelope-Prüfung auf
Gleichheit vergleicht: Ein neuer Live Server würde dann jede `0.4.0`-Bridge
ablehnen — genau die Paarung, auf der die Upgrade-Reihenfolge beruht.

Build- oder Distributionsergebnisse werden nicht im Repository versioniert.
