# WinLaufen Sprecher-PC LAN-Protokoll

Zielgruppe: Entwickler und Integratoren.
[Dokumentationsübersicht](INDEX.md) · [Schnittstellenreferenz](API.md).

## Status

Dieses Dokument trennt verifizierte Beobachtungen von unbekanntem Verhalten.

Undokumentiertes Verhalten darf nicht durch Raten implementiert werden.

Evidenz und Herkunft werden bewusst unterschieden:

- Offizielle Dokumentation: die Beschreibung des WinLaufen-Sprecher-PC-
  LAN-Protokolls. Sie ist Quelle für dokumentierte Objektbedeutungen, das
  Quelldokument selbst liegt derzeit aber nicht in diesem Repository.
- Herstellerhandbuch: das [WinLaufen-Handbuch](#winlaufen-handbuch) für die
  fachlichen Abläufe in WinLaufen, also wann Daten erfasst, angezeigt und an
  den Sprecher-PC übertragen werden. Es beschreibt kein Wire-Format.
- Aufgezeichnete Wire-Evidenz: die unveränderlichen PCAP-Fixtures unter
  `testdata/protocol/`, einschließlich serialisierter Typen, Objektreihenfolge,
  Werte und TCP-Richtung. Widersprechen sich aufgezeichnete Daten und Annahme,
  gilt die Aufzeichnung. Eine bestehende Regressionsfixture wird nie
  stillschweigend geändert, damit ein Test wieder grün wird; neu entdecktes
  Protokollverhalten kommt als zusätzliche Fixture dazu.
- Referenzmitschnitt: Mitschnitte der Referenzumgebung mit der originalen
  Software, an einer Testinstallation mit erzeugten Eingaben. Sie belegen das
  Wire-Format, keinen Feldeinsatz. Freigegebene Mitschnitte liegen unverändert
  unter `bridge/src/test/resources/protocol/`, je mit Aufbau und Prüfsumme:
  WinLaufen 20 in `relay`, `multiple-timings`, `evaluation-modes`, `pursuit`
  und `biathlon-individual`; WinLaufen 21.0 in `biathlon-no-clock`,
  `device-clock-short`, `device-clock-before-block`, `class-list-changes` und
  `dsv-groups`; dazu `wrong-class` mit WinLaufen und der WinSpringen/NK-Demo.
  Sie sichern `ReferenceRecordingTest` und weitere Tests ab und enthalten nur
  erfundene Namen. `running` daneben ist aus der PCAP-Fixture unter
  `testdata/protocol/running/` abgeleitet.
- Beobachtetes Anwendungsverhalten: die originale Sprecher-PC-Anzeige und die
  WinLaufen-Oberfläche bzw. der Workflow während einer Aufzeichnung. Solche
  Beobachtungen liefern Szenariokontext, sind aber keine zusätzlichen
  Wire-Felder.

Die folgenden Aussagen kennzeichnen dokumentiertes, aufgezeichnetes oder in der
Oberfläche beobachtetes Verhalten, wo diese Unterscheidung relevant ist. Ein
Wert aus der WinLaufen-Oberfläche darf nicht als Wire-Feld behandelt werden,
solange er nicht ebenfalls aufgezeichnet wurde.

## Transport

Verifiziert:

- TCP
- Server: WinLaufen
- Client: Sprecher-PC / Sprecher-Web Bridge
- Standardport: 4444
- Java Object Serialization
- aus Sicht der Bridge strikt read-only

In den aufgezeichneten Sitzungen wurde keine Anwendungsnutzlast vom Client zum
Server beobachtet.

Abgebrochene Verbindungen (beobachtet mit WinSpringen am 08.12.2026):

- Gibt ein Client eine Verbindung auf, bevor der Stream-Kopf da ist, bleibt sie
  beim Server im Zustand CloseWait stehen.
- Danach fehlten anderen, verbundenen Clients einzelne der nächsten Pakete.
- Die Bridge wartet deshalb bis zu 10 s auf den Stream-Kopf und gibt die
  Verbindung nicht nach 0,5 s auf.
- Mit dieser Wartezeit kamen in zwei Abläufen alle Pakete an. Vorher fehlten
  regelmäßig eines bis drei der ersten Pakete nach dem Verbinden.

## Autorität und Validierungsgrenze

WinLaufen ist die alleinige Autorität für dokumentierte Wire-Werte. WinLaufen
Web erhält deren Text, Reihenfolge und Indexbedeutung ohne fachliche
Plausibilitätsprüfungen oder Korrekturen. Das gilt für die Uhr und alle
Ergebnisfelder, einschließlich Rängen, Startnummern, Zeiten, Rückständen,
Schießwerten, Namen, Vereinen, Verbänden, Headern und Zellen. Strukturelle
Prüfungen bleiben verpflichtend: Nachrichtentypen, Java-Typen, Array-/
Tabellenform, Marker und defensive Grenzen je Objekt dürfen geprüft werden.

## Java-Serialisierung

Eine frische Verbindung beginnt mit dem Java-Serialisierungs-Streamheader:

AC ED 00 05

Java-Objektreferenz-Handles werden innerhalb einer Verbindung wiederverwendet.

Ein Parser muss den Serialisierungskontext deshalb über die gesamte
Verbindungsdauer aufrechterhalten.

Nach Disconnect/Reconnect muss der alte Decodierkontext verworfen werden.

Nicht über druckbare Strings, reguläre Ausdrücke oder feste Byte-Offsets parsen.

## Uhr

### Bisher unterstützte Sprecher-PC-Variante

WinLaufen sendet Strings der Form:

UhrHH:MM:SS

Beobachtet etwa einmal pro Sekunde.

Die Erkennung ist rein strukturell: `Uhr`, gefolgt von exakt zwei
Dezimalziffern, `:`, zwei Dezimalziffern, `:`, zwei Dezimalziffern. Für die
Felder gelten keine Wertebereichsprüfungen. `Uhr99:99:99` ist damit ein
erkanntes Telegramm und wird als `99:99:99` weitergegeben; das hält fest, was
WinLaufen gesendet hat, und behauptet nicht, dass es eine gültige Uhrzeit ist.

**Uhrzeit eines Zeitmessgeräts (#118).** Steht WinLaufen auf „Uhrzeit vom
Zeitmessgerät einblenden“ und liefert ein Gerät Uhrzeitzeilen, sendet WinLaufen
je Zeile ein Uhrtelegramm mit nur den ersten 7 Zeichen der Gerätezeile, zum
Beispiel `Uhr14:46:0`. Beobachtet am 02.12.2026 mit WinLaufen 21.0 und einem
Emulator ALGE Timy; ein echtes Gerät ist nicht geprüft. Diese Form erkennt die
Bridge nicht als Uhr. Ab 0.5.1 verwirft sie jeden Text, der mit `Uhr` beginnt
und keine erkannte Uhr ist, als einzelnes Objekt (gezählt in
`sourceDiagnostics.rejectedLastMinute`). Bis 0.5.0 las sie ihn als Anfang
eines Ergebnisblocks und verbrauchte das folgende Objekt; ein direkt folgender
Ergebnisblock ging dabei verloren. Ob die Bridge diese Form als Wettkampfzeit
zeigen soll, ist offen.

### Legacy-Variante (mit WinLaufen 14 beobachtet)

Am 13.09.2026 wurde an einem realen WinLaufen-14-PC auf TCP 4444 nach dem
Streamheader `AC ED 00 05` etwa einmal pro Sekunde ein `java.util.Vector`
mit genau einem logischen Element beobachtet: `Vector["09:33:50"]`, danach
`Vector["09:33:51"]`, `Vector["09:33:52"]` und weitere Uhrwerte.
Die interne Kapazität betrug 10; maßgeblich ist ausschließlich `Vector.size() == 1`.

Diese Variante wird nur erkannt, wenn Element 0 ein `String` ist und exakt
`^\d{2}:\d{2}:\d{2}$` entspricht. Es gibt keine Wertebereichsprüfung.
Andere Vector-Inhalte werden dadurch nicht zur Uhr. Die bisherige
String-Variante bleibt unverändert; die Erkennung benötigt keinen Versionsschalter.
Der genaue Versionswechsel ist nicht nachgewiesen. Dieses Format ist deshalb
nicht als ausschließliches Merkmal von Version 14 zu verstehen.

Quelle dieser neuen Beobachtung ist der berichtete Mitschnitt vom 13.09.2026;
die neuen Regressionstests serialisieren dessen beschriebene Objektstruktur
synthetisch, einschließlich Kapazität 10. Sie sind kein neues Original-PCAP.

Beide Varianten verwenden denselben Clock-/Heartbeat-/Liveness-Callback.
Ein gültiger Legacy-Vector schließt die Verbindung nicht und löst keinen
Reconnect aus. Ein `ObjectInputStream` bleibt für die gesamte TCP-Verbindung
erhalten, auch für aufeinanderfolgende Legacy-Telegramme.

### Wann WinLaufen Uhrtelegramme sendet

Laut Handbuch (Kap. 3.7.6; 20.0 S. 41, 21.0 S. 43, gleicher Wortlaut)
überträgt WinLaufen mit jedem Zwischenstand „ggf.“ auch die Uhrzeit. Welche
Uhrzeit die Abwicklung anzeigt, regelt Optionen → Setup, Registerkarte
Abwicklung, „Uhrzeit-Anzeige“ (20.0 S. 72, 21.0 S. 74, gleicher Wortlaut): die
Uhrzeit eines Zeitmessgeräts über die serielle Schnittstelle (hellblaues Feld
rechts oben in der Abwicklung) oder mit „PC-Zeit einblenden“ die Uhrzeit des
PCs (dunkelblaues Feld).

Beobachtet in der Referenzumgebung:

| Uhrzeit-Anzeige | Zeitmessgerät | Uhrtelegramme | Beleg |
|---|---|---|---|
| PC-Zeit einblenden | keins | jede Sekunde | alle Referenzmitschnitte; zuletzt 02.12.2026 |
| Uhrzeit vom Zeitmessgerät | keins | keine | 02.12.2026, Mitschnitt `biathlon-no-clock` |
| während der Verbindung von PC-Zeit auf Zeitmessgerät umgeschaltet | keins | enden sofort; nach dem Zurückschalten wieder nach 0,3 s | 02.12.2026 |

- **Beginn:** Mit „PC-Zeit einblenden“ kam am 02.12.2026 ab dem Verbinden
  (nach 0,6 s) jede Sekunde ein Uhrtelegramm, unabhängig von der geöffneten
  Ansicht (Vorbereitung, Listen, Abwicklung und Wechsel dazwischen). Am
  30.11.2026 war im Betrieb mit dem Sprecher-PC beobachtet worden, dass die Uhr
  erst mit dem geöffneten Abwicklungsfenster kam. Die beiden Beobachtungen
  widersprechen sich; die Bedingung ist offen.
- **Ende:** mit dem Trennen in WinLaufen und mit dem Wechsel der Uhrquelle.
- **Neue Verbindung:** WinLaufen sendet keinen aktuellen Stand, nur die Uhr bis
  zur nächsten bestätigten Zeit.
- **Nicht geprüft:** ein Zeitmessgerät, mit oder ohne eigene Uhrzeit, als
  Uhrquelle.

Belegt ist damit als Voraussetzung: Sprecher-PC verbunden und „PC-Zeit
einblenden“ gewählt. Die Hilfe in Bridge Control nennt beides, dazu das
Abwicklungsfenster, aus dem WinLaufen die Ergebnisse sendet.

**Original-Sprecher-PC als Referenz** (Sprecher-PC 2022-1 mit WinLaufen 21.0,
02.12.2026): Ohne Uhr bleibt er verbunden, zeigt weiter „Verbindung zum Server:
… aufgebaut.“ und lässt seine Uhranzeige auf dem letzten Wert stehen; kein
Hinweis, kein Neuaufbau. Einen echten Abbruch (WinLaufen trennt) erkennt er
sofort an der Verbindung, zeigt „… wurde unterbrochen.“ und versucht etwa alle
12 s neu zu verbinden; die letzte Tabelle bleibt bis zur nächsten Zeit stehen.
Die Bridge erkennt Abbrüche ebenso an der Verbindung. Anders als der
Sprecher-PC zeigt sie ohne Uhr keine stehende Zeit, sondern `--:--:--`
(Entscheidung vom 02.12.2026, unten); die Ergebnisanzeige zeigt dann gar
keine Zeit (#133).

### Gemeinsame Uhr- und Heartbeat-Semantik

Die WinLaufen-Uhr ist autoritativ. Jedes erkannte Uhrentelegramm wird
unverändert veröffentlicht, unabhängig davon, ob sein Wert gleich, kleiner oder
größer als der vorherige ist. Sprecher-Web validiert, korrigiert und
plausibilisiert den Uhrenverlauf nicht.

Gleiche Werte, rückwärtslaufende Werte, große Sprünge und `Uhr23:59:59` gefolgt
von `Uhr00:00:00` werden alle unverändert akzeptiert. Es gibt keine Regel für
Dauer, Überlauf, Mitternacht oder Fortschritt.

**Verbindung und Uhr sind getrennt (#115, Entscheidung vom 02.12.2026).** Die
Uhr ist eine optionale Datenquelle, keine Voraussetzung für eine funktionierende
Verbindung. Die Bridge unterscheidet:

| Sachverhalt | Woran die Bridge ihn erkennt | Folge |
|---|---|---|
| Verbindung | Die TCP-Verbindung steht, und der Kopf des Serialisierungsstroms ist angekommen. | `sourceHealth` `CONNECTED`, mit oder ohne Uhr |
| Abbruch | Ende des Stroms, ein Fehler beim Lesen, oder TCP-Keepalive bekommt keine Antwort (5 s Ruhe, dann 3 Proben im Abstand von 3 s, zusammen etwa 15 s; `WinLaufenClient.keepAlive`) | `DISCONNECTED`, sofortiger Neuaufbau |
| Anwendungsaktivität | letztes gültiges Objekt, Uhr oder Ergebnisblock | Diagnose („letzte Daten vor …“) |
| Ergebnisdaten | letzter Ergebnisblock | Eine Pause ohne neue Ergebnisse ist kein Fehler. |
| Wettkampfzeit | Uhrtelegramme | Mehr als vier Sekunden ohne Uhrtelegramm, auch nach vorherigen, machen `clock` und `clockSample` `null`; die Verbindung bleibt. Das nächste Telegramm bringt beides zurück. |

Fehlende Uhrtelegramme lösen also nie einen Neuaufbau aus, auch nicht, wenn
vorher welche kamen. Eine Wettkampfzeit wird nicht erzeugt, und eine nicht
gemessene Abweichung erscheint nicht als Zahl. TCP-Keepalive erkennt nur
Transportstörungen, nicht eine hängende WinLaufen-Anwendung; ohne Uhr kann die
Bridge Letzteres nicht feststellen. Die Anzeige in Bridge Control und Web View
lautet deshalb „Daten aktuell“ nur mit Wettkampfzeit, mit Verbindung ohne
Wettkampfzeit „Verbunden“ und ohne Verbindung „Keine Verbindung“
([PRODUCT_SPEC.md](PRODUCT_SPEC.md)). `STALE` setzt eine Bridge ab 0.5.1 nicht
mehr; bis 0.5.0 baute sie eine Verbindung nach vier Sekunden ohne Uhr neu auf
und meldete „Keine Verbindung“, obwohl Ergebnisse ankamen.

### Die Wettkampfzeit auf dem gesamten Weg bis zum Browser

Der angezeigte Wert ist die **Wettkampfzeit aus WinLaufen** und keine Uhrzeit
irgendeines beteiligten Rechners. Er ist insbesondere nicht die Systemzeit des
WinLaufen-PCs, der Bridge, des Live Servers oder des Browsers.

Bridge, Contract, Live Server und Browser dürfen diesen Wert ausschließlich
transportieren, speichern und anzeigen. Er wird auf keiner nachgelagerten Stufe
erzeugt, hochgezählt, fortgeschrieben oder interpoliert. Verboten sind dafür
insbesondere `Date.now()`, `new Date()`, `System.currentTimeMillis()`,
`Instant.now()`, ein `setInterval`-Zähler und jede Rechnung „letzte
Wettkampfzeit plus vergangene lokale Zeit". Zeitfunktionen für technische
Zwecke — Timeouts, Reconnect-Backoff, Heartbeat-Überwachung — bleiben davon
unberührt.

Kommt keine neue Wettkampfzeit an, bleibt im Browser der zuletzt von WinLaufen
gelieferte Wert stehen, bis die Bridge nach vier Sekunden ohne Uhrtelegramm
meldet, dass keine Wettkampfzeit verfügbar ist (`clock: null`; Bridge Control
zeigt `--:--:--`, die Ergebnisanzeige blendet die Zeit aus, #133). Kommt wieder eine an, wird genau dieser neue Wert angezeigt; es
wird nichts nachgeholt.

Liefert WinLaufen eine Uhr, ist die laufende Wettkampfzeit für den Sprecher ein
**sichtbares End-to-End-Lebenszeichen der fachlichen Kette** WinLaufen →
Bridge → Live Server → Browser. Eine stehende Wettkampfzeit ist die ehrliche
Aussage „hier kommen gerade keine frischen Daten an" — genau daran wurde der
Fehler erkannt, bei dem der Browser trotz verlorener Verbindung weiterhin
`CONNECTED` anzeigte. Ohne Uhr gibt es dieses Lebenszeichen nicht; dann zeigen
Bridge Control und Web View „Verbunden“ statt „Daten aktuell“.

Davon strikt getrennt ist das **technische Lebenszeichen** des Live Servers an
den Browser (siehe `docs/PRODUCT_SPEC.md`, Abschnitt Browser-Synchronisation).
Es beantwortet allein „trägt die Verbindung Browser ↔ Live Server?" und darf
weder die Wettkampfzeit noch `SourceHealth` noch Ergebnisdaten verändern.

## Wettkampf-/Ergebnisblock

### Bisher unterstützte Sprecher-PC-Variante

Dokumentierte bzw. beobachtete logische Reihenfolge:

0. String
   Wettkampftyp / Wettkampfabschnitt

1. Integer
   Auswertungsmodus

2. Integer
   Klassenanzahl

3. String[]
   Klassennamen. WinLaufen 21.0 sendet manche vorgegebenen Klassen mit
   Leerzeichen am Ende, etwa im Biathlon `"Jugend II weiblich – AK 18/19 "`;
   der Startlisten-Export schreibt den Namen ohne (Referenzumgebung,
   05.12.2026). Die Bridge entfernt Leerzeichen am Rand der Klassennamen einmal
   beim Lesen des Blocks (#177). Der Name ist damit im Live-Stand, in den
   Einlaufhinweisen, im Ereignisstrom und in der Startliste derselbe Text.
   Tabellenzellen bleiben unverändert.

4. int[]
   Runden oder Mannschaftsgröße

5. Integer
   WinSpringen-Position

6. Integer
   Sprecher-Klassennummer

7. Integer
   Runde / Durchgang

8. Integer
   aktuelle Runde / aktueller Einlauf. `-1` nur bei einer leeren Tabelle ohne Zeilen; mit Zeilen ist `-1` ungültig.
   Beobachtet mit WinLaufen 21.0 im DSV-Sprint nach „n“, vor dem ersten Einlauf
   der Klasse, und mit WinSpringen im Probedurchgang. Die Bridge übernimmt eine
   solche Tabelle als leer, ohne Einlaufhinweis.

9...
   Object[] Ergebniszeilen

gefolgt von:

String "tabelle"

String[] Tabellenheader

String "ende"

### Legacy-Variante: mit WinLaufen 14 real beobachtet am 13.09.2026

Der berichtete vollständige PCAP wurde mit Java `ObjectInputStream`
deserialisiert. Neben der Uhr als `Vector<String>[1]` wurde folgende
Ergebnishülle beobachtet: ein `java.util.Vector` mit **size() == 11**,
unmittelbar gefolgt vom separaten Java-Objekt `String "ende"`.

| Index | Java-Typ | Zuordnung zur vorhandenen Ergebnisstruktur | Beobachteter Wert |
|---|---|---|---|
| 0 | String | Wettkampftyp/-abschnitt | Standardwettkampf |
| 1 | Integer | evaluationMode (Auswertungsmodus) | 2 |
| 2 | Integer | Klassenanzahl | 21 |
| 3 | String[] | Klassennamen | 21 Einträge |
| 4 | int[] | roundsOrTeamSize | 21 Nullen |
| 5 | Integer | winSpringenPosition | 0 |
| 6 | Integer | classIndex (Sprecher-Klassennummer) | 10 |
| 7 | Integer | roundOrHeat | 0 |
| 8 | Integer | currentFinishIndex | 0 |
| 9 | Object[][] | Ergebniszeilen | eine Zeile mit sieben Zellen |
| 10 | String[] | Tabellenheader | sieben Header |

Die Zuordnung von [0] bis [8] folgt der identischen Reihenfolge und den
Java-Typen des bereits dokumentierten Protokolls und des vorhandenen Parsers.
Sie ist keine aus den Beispielzahlen erratene neue Fachsemantik. Insbesondere
wird `2` unverändert als Auswertungsmodus übernommen, ohne diesem Wert eine
neue Bedeutung zuzuweisen. Bestehende Strukturprüfungen, etwa Klassenanzahl,
Arraylängen und nullbasierte Indizes, gelten für beide Hüllen.

Beobachtete Zeile:

```text
Integer 1 | Integer 68 | MÜLLER Rebecca-Anna | SSV-Geyer | SVSAC | 0:14:23.5 | 0:00:00.0
```

Gelieferte Header:

```text
Rang | StNr | Name, Vorname | Verein | Vbd | Laufzeit | Rückstand
```

Der Source-Adapter überführt nur die Hülle in die vorhandene logische
Feldfolge: [1..8], einzelne Zeilen, Tabellenmarker und Header. Integer-Zellen
werden ausschließlich in den ersten beiden Spalten (Rang und Startnummer)
in ihre dezimale String-Darstellung überführt. Bereits vorhandene String-Zellen
bleiben unverändert; andere Zelltypen werden nicht allgemein mit `toString()`
akzeptiert. Der vorhandene Ergebnisparser prüft und erzeugt anschließend
denselben `ResultBlock`; kanonischer Vertrag und Snapshot-Verarbeitung ändern
sich nicht. Der Filter lässt zusätzlich genau den benötigten Typ `Object[][]` zu.

Auf dem Legacy-Wire gibt es an dieser Stelle keinen separaten `tabelle`-Marker.
Das folgende separate `ende` wird konsumiert, bevor der Block veröffentlicht
wird. Ein Socket-Lesetimeout zwischen Vector und Abschluss lässt den Block
weiter auf seinen Abschluss warten. Fehlt `ende` und folgt ein anderes Objekt,
wird der unvollständige Block verworfen und dieses Folgeobjekt normal behandelt.

Der genaue Versionswechsel ist unbekannt; dieses Format wird nicht als
exklusives Merkmal von WinLaufen 14 behauptet. Die neue Test-Fixture bildet die
berichtete deserialisierte Struktur synthetisch nach. Nicht vollständig
mitgeteilte Klassennamen sind ausdrücklich synthetische Platzhalter. Ein
Original-PCAP dieser Sitzung ist damit nicht als Repository-Fixture behauptet.

### Fachlich unbekannte Telegramme und Verbindungslebensdauer

Ein erfolgreich deserialisierter, fachlich unbekannter Vector bzw. eine
`ProtocolException` der fachlichen Strukturprüfung löst keinen TCP-Reconnect
aus und veröffentlicht keine fehlerhaften Ergebnisse. Ein isoliertes `ende`
wird ebenfalls konsumiert. Solche Objekte sind keine Uhr; für die Verbindung
gilt „Verbindung und Uhr sind getrennt“ (oben).

EOF, Socket-/Transportfehler, beschädigte Java-Serialisierung und Ablehnungen
des restriktiven Deserialisierungsfilters führen weiterhin zum Reconnect.
Pro Verbindung bleibt genau ein `ObjectInputStream` erhalten. Die Regression
prüft Ergebnis-Vector, verzögertes `ende`, unbekannten Vector und anschließende
Legacy-Uhren auf derselben Verbindung sowie Reconnect nach echtem EOF.

## Indexsemantik

Verifiziert:

Sprecher-Klassennummer:
- nullbasierter Index in das Klassenarray.

Aktueller Einlauf:
- nullbasierter Index in die aktuell übertragenen Ergebniszeilen,
- kein Rang.

## Runde, Durchgang und Rundenzahl

Aufgezeichnet: In allen drei Aufzeichnungen (Lauf, Biathlon, WinLaufen 14),
jeweils Standardwettkampf mit einer Zeitnahme je Läufer, ist `roundOrHeat`
(Feld 7) `0` und `roundsOrTeamSize` (Feld 4) für jede Klasse `0`.

Referenzmitschnitt Staffel vom 28.11.2026: WinLaufen 20, Sportart
Biathlonstaffel, eine Klasse, 20 Staffeln mit je 4 Läufern, Massenstart,
12 Zeitnahmen je Staffel (je Läufer liegend, stehend, Wechsel bzw. Ziel). Den
Rohstrom von TCP 4444 hat der Protokollleser der Bridge ohne Fehler gelesen:
241 Ergebnisblöcke, 740 Uhrtelegramme, keine Textnachricht.

- Feld 0 ist `Standardwettkampf`, auch bei der Staffel; Feld 1 ist `1`.
- Feld 4 ist für die Klasse `11`: die eingestellte Zahl der Zeitnahmen minus
  1, nicht die Läufer je Staffel. Das passt zu den Aufzeichnungen oben
  (eine Zeitnahme, `0`).
- Feld 7 ist die Position der Zeitnahme minus 1, also `0` bis `11`. Nach
  Angabe der Referenzumgebung ist der Wert nicht begrenzt: Erhält eine
  Staffel mehr Zeitnahmen als eingestellt, kommen auch `12` bis `19`.
- Jeder Block ist die Tabelle **einer** Runde: alle Staffeln, die diese
  Zeitnahme erreicht haben, nach Gesamtzeit. Die Tabelle der letzten Runde
  ist die Endwertung.
- Tabellenkopf `Rang | StNr | Staffel | Vbd | Gesamtzeit | Rückstand |
  Name, Vorname`. Nach Angabe der Referenzumgebung ist `StNr` die
  Staffelnummer und `Name, Vorname` der Läufer der gemeldeten Zeitnahme, beim
  Wechsel der abgelöste. Die Mitglieder einer Staffel als Liste und
  Abschnittszeiten werden nicht übertragen.
- Nach Angabe der Referenzumgebung entsteht ein Block nur, wenn eine
  Zeitnahme mit ENTER bestätigt wird; Start, Schießeingaben und unbestätigte
  Gerätezeiten erzeugen keinen. Der erste der 241 Blöcke stammt von einer
  Gegenprobe vor dem Rennen und gleicht inhaltlich dem ersten Rennblock.
- In diesem Lauf folgen die Runden zeitlich aufeinander.

Referenzmitschnitt mehrere Zeitnahmen vom 28.11.2026: WinLaufen 20,
Langlauf, Standardwettkampf, Auswertung nach Altersklassen. Klasse
„Herren 21“ mit 3 Zeitnahmen, Klasse „Damen 21“ mit 2, je 10 Läufer,
Einzelstart alle 30 s, beide Klassen gemischt, sodass sich die Runden
überschneiden. Drei Verbindungen, 50 Blöcke, vom Protokollleser der Bridge
ohne Fehler gelesen.

- Feld 4 ist `[2, 1]`: je Klasse die Zahl der Zeitnahmen minus 1.
- Feld 7 springt mit der Eingabe vor und zurück: Nach einem Block der
  Runde 2 (`1`) folgt beim nächsten Durchlauf der Runde 1 wieder deren
  Tabelle (`0`). Jeder Block ist die vollständige Tabelle einer Klasse und
  einer Runde.
- Der Tabellenkopf ist in jeder Runde der des Laufwettkampfs. `Laufzeit` ist
  die Zeit vom Start bis zu dieser Zeitnahme; eine Spalte für die
  Rundenzeit gibt es nicht.
- Nach Angabe der Referenzumgebung zählt WinLaufen im Einzelwettkampf durch:
  Die n-te bestätigte Zeit eines Läufers ist seine Runde n. Fehlt eine
  Zwischenzeit, landet die Zielzeit in der vorletzten Runde; die letzte Runde
  erreicht er nie.
- Sonderfälle nach Angabe der Referenzumgebung:
  - Eine korrigierte Zeit oder Startnummer erzeugt einen neuen Block.
  - Eine Aufgabe (`15a`) und eine gelöschte Startnummer erzeugen keinen. Die
    Zeile mit der Zeit „a“ bleibt ohne Kennzeichen in der Tabelle ihrer Runde.
    Eine gelöschte Zeile verschwindet erst mit dem nächsten Block derselben
    Klasse und Runde.

[WinLaufen-Handbuch](#winlaufen-handbuch), Version 20.0 (Fachablauf, kein
Wire-Format):

- Der Sprecher-PC zeigt den „Zwischenstand für den aktuellen Ziel- oder
  Rundendurchlauf“ und navigiert „durch die Zwischenstände aller Klassen und
  Runden bzw. Durchgänge“ (Kap. 3.7.6, S. 40). Ein Zwischenstand entsteht nach
  ENTER für jeden Ziel- oder Rundendurchlauf (Kap. 3.7.3, S. 39).
- Die Rundenzahl gilt je Klasse und meint die Zahl der Zeitnahmen je Läufer;
  im normalen Wettkampf ist sie 1 (Kap. 4.2.6, S. 58; Kap. 3.7.3, S. 39).
- Staffel: Die Rundenzahl entspricht in der Regel der Zahl der Läufer je
  Staffel; die Position im Zielzeitenprotokoll ist die Rundennummer
  (Kap. 2.8, S. 23–25).
- Jagdstart: „Beim Jagdstart zeigt der Zwischenstand immer den Rückstand auf
  den Bestplatzierten des 1. Rennens an.“ (Kap. 2.7, S. 22)

Folgerungen: Feld 4 ist je Klasse die Zahl der Zeitnahmen minus 1 (Handbuch:
Rundenzahl), Feld 7 die nullbasierte Position der Zeitnahme. Beides ist für
Staffel, Standardwettkampf und [Verfolgung](#verfolgung) beobachtet. Die
Tabelle mit Feld 7 gleich Feld 4 ist die Tabelle der letzten eingestellten
Zeitnahme. Ob ein Block ein Zieleinlauf ist, legt Sprecher-Web
nicht fest. In der Staffel kann Feld 7 über Feld 4 hinausgehen, und ein
Läufer ohne Zwischenzeit erreicht die letzte Runde nie.

Umgesetzt: Sprecher-Web gibt `roundOrHeat` je Klassentabelle und je
Einlaufhinweis weiter, dazu wie bisher je Wettkampf den Wert des letzten
Blocks. Je Klasse hält es die Tabelle des jüngsten Blocks (`snapshot`) und je
gelieferter Runde die jüngste Tabelle dieser Runde (`rounds`,
[API](API.md#wettkampfstand-state)). Eine spätere Eingabe in einer
früheren Runde ersetzt damit nur deren Tabelle, nicht die der letzten Runde.
Die Web-Ansicht zeigt `roundOrHeat + 1` als „Runde“, also die Position der
Zeitnahme ([PRODUCT_SPEC](PRODUCT_SPEC.md#ergebnisse)).

## Auswertungsart

Referenzmitschnitt Auswertungsarten vom 28.11.2026: WinLaufen 20, Langlauf,
Standardwettkampf, eine Zeitnahme je Läufer. 20 Läufer in 4 Altersklassen, die
zu 2 Kategorien gehören. Die Auswertungsart wurde bei bestehender Verbindung
zweimal umgestellt. 20 Blöcke, vom Protokollleser der Bridge ohne Fehler
gelesen.

| | nach Altersklassen | nach Kategorien | klassenunabhängig |
|---|---|---|---|
| Feld 1 | `1` | `2` | `0` |
| Feld 3 | die Altersklassen | die Kategorien | `["Alle Klassen"]` |
| Feld 6 | Index der Altersklasse | Index der Kategorie | `0` |

- Der Tabellenkopf ist in allen drei Arten der des Laufwettkampfs. Nach
  Angabe der Referenzumgebung steht in Feld 3 nur, was Teilnehmer hat.
- Die Umstellung allein sendet nichts. Die nächste bestätigte Zeitnahme bringt
  einen Block mit der neuen Klassenliste und der vollständigen Tabelle,
  einschließlich der vorher erfassten Läufer.
- Altersklasse und Kategorie kommen alternativ, nie gleichzeitig. Die
  Kategoriewertung hat keine Spalte für den Altersklassenrang. Ob eine
  Kategorie-Ergebnisliste mit Altersklassenrang etwas am Strom ändert, ist
  nicht untersucht.

Folge für Leser: Der Klassenname eines Ergebnisses ist der Bereich der
gewählten Auswertungsart. Nach Kategorien oder klassenunabhängig stimmt er
nicht mit `className` der Startliste überein, die Altersklassen nennt
([API](API.md#get-apiv1startlist)).

Umgesetzt: Ändern sich Wettkampfart, Auswertungsart oder Klassenliste,
verwirft Sprecher-Web die Tabellen der übrigen Klassen. Bis eine Klasse ihren
nächsten Block erhält, hat sie keinen `snapshot`. Die Einlaufhinweise bleiben,
denn keines dieser Merkmale belegt einen anderen Wettkampf (#254, siehe
nächster Abschnitt).

## Klassenliste und Wettkampfart im laufenden Wettkampf

Referenzmitschnitt vom 11.12.2026: WinLaufen 21.0, Einzelstart, Auswertung nach
Altersklassen, eine Verbindung, kein anderer Wettkampf geöffnet (Fixture
`bridge/src/test/resources/protocol/class-list-changes/`). Keine der
Änderungen sendet selbst etwas; jede kommt mit der nächsten bestätigten
Zeitnahme:

| Änderung in WinLaufen | Nächster Block |
|---|---|
| Nachmeldung in eine Altersklasse ohne Teilnehmer | Klassenliste um diese Klasse erweitert |
| letzte Person dieser Klasse in eine andere umgesetzt | Klasse fehlt wieder |
| Klasse umbenannt (Optionen → Altersklassen / Wertungskategorien) | neuer Name an derselben Stelle |
| Wettkampfart in den Einstellungen geändert | neue Wettkampfart, Klassenliste unverändert |

Dazu kommt die Umstellung der Auswertungsart (oben). Der Strom enthält kein
Merkmal für Datei oder Wettkampf. Ein Wechsel des Wettkampfs ist deshalb aus
dem Strom nicht sicher zu erkennen; Sprecher-Web leitet ihn nicht ab, der
Bediener sagt ihn mit „Neuer Wettkampf“ an (#166, #254).

## DSV-Sprint: Heats in H1–H3

Referenzmitschnitt vom 12.12.2026: WinLaufen 21.0, DSV-Sprint, Herren 31 mit
18 Personen in drei Gruppen, Damen 31 mit 4 in einer, je Prolog und Heat 1–3,
Auf- und Abstieg zwei, erfundene Teilnehmer (Fixture
`bridge/src/test/resources/protocol/dsv-groups/`). Die Gesamtläufe vom 08. und
09.12.2026 (DSV-Sprint mit FF) zeigen dasselbe mit einer Gruppe je Heat.

- **Runde:** immer 0, im Prolog wie in den Heats. Jede Eingabe eines Heats
  sendet einen Block der Klasse; der Mitschnitt hat 90 Blöcke, 22 aus dem
  Prolog, 3 × 22 aus den Heats und 2 aus einer Korrektur.
- **Spalten:** `Rang`, `StNr`, `Name, Vorname`, `Verein`, `Vbd`, `H1`, `H2`,
  `H3`, `RP`, dazu `Laufzeit` und `Rückstand`, beim DSV-Sprint mit FF
  `Gesamtzeit` statt `Laufzeit`. `Laufzeit` und `Rückstand` sind die Werte
  des Prologs, `RP` ist der Prolog-Rang. Sortiert ist die Tabelle nach dem
  letzten Heat.
- **`H1`–`H3`:** Platz und Gruppe der Person in diesem Heat, etwa `3/2`;
  `-/-` heißt kein Ergebnis. Gruppen und Auf- und Abstieg stehen so für alle
  Gruppen im Strom. Die Startzeit einer Gruppe steht nicht darin.
- **Korrektur:** Eine Korrektur in Heat 1, während Heat 2 lief, kam in zwei
  Blöcken. Im ersten stand die betroffene Startnummer in allen Heats auf
  `-/-`. Danach bildete WinLaufen die Gruppen von Heat 2 aus dem korrigierten
  Heat 1 neu und rechnete `H2` aus den vorhandenen Einläufen neu: Startnummer
  10 lief Heat 2 in Gruppe 1 und stand danach mit `1/2` in Gruppe 2,
  Startnummer 16 umgekehrt mit `6/1` in Gruppe 1. `H1`–`H3` sind also der
  aktuelle Rechenstand von WinLaufen, kein Protokoll der gelaufenen Gruppen.
- **Startaufstellung vor dem Start:** Weder Strom noch Wettkampfdatei noch
  Export liefern sie (#203).
- **KO-Sprint:** Im selben Mitschnitt sendeten Viertel-, Halb- und Finalläufe
  keinen Block, nur der Prolog.

Umgesetzt: Der Strom wird unverändert gehalten (`ReferenceRecordingTest`). Die
Web-Ansicht zeigt die Heats aus der jüngsten Tabelle je Gruppe
([PRODUCT_SPEC](PRODUCT_SPEC.md#ergebnisse)).

## Verfolgung

Referenzmitschnitt Verfolgung vom 29.11.2026: WinLaufen 20, Langlauf, Klasse
„Herren 21“, 10 Läufer, eine Zeitnahme je Läufer. WinLaufen 20 hat keine
eigene Wettkampfart Verfolgung. Rennen 1 ist ein Einzelstart, Rennen 2 die
„Kombination 2. Rennen“ einer Wettkampfserie mit Jagdstart ab 11:00:00
([Handbuch](#winlaufen-handbuch) Kap. 2.7). Mitgeschnitten ist das 2. Rennen:
9 Blöcke, vom Protokollleser der Bridge ohne Fehler gelesen (Fixture
`bridge/src/test/resources/protocol/pursuit/`).

- Feld 0 ist `Kombination 2. Rennen`, Feld 1 `1`, Feld 4 `[0]`, Feld 7 `0`.
- Tabellenkopf `Rang | StNr | Name, Vorname | Verein | Vbd | Gesamtzeit |
  Rückstand`, also `Gesamtzeit` statt `Laufzeit`.
- Nach Angabe der Referenzumgebung ist `Gesamtzeit` die Zielzeit minus der
  Startzeit des Ersten im Jagdstart: die Laufzeit im 2. Rennen plus der
  Startrückstand. `Rückstand` ist der Abstand zur besten `Gesamtzeit`. Am
  Strom passt das: Der Erste hat `0:00:00.0`, jeder weitere die Differenz
  seiner `Gesamtzeit` zu der des Ersten.
- Das Handbuch nennt für den Jagdstart den „Rückstand auf den
  Bestplatzierten des 1. Rennens“. Im Mitschnitt ist es der Rückstand auf
  den Führenden der Verfolgung: Startnummer 1, der Erste des 1. Rennens,
  steht mit `0:01:30.6` auf Rang 6.
- Eine Spalte für die Laufzeit des 2. Rennens, den Startrückstand oder die
  Zeit des 1. Rennens gibt es nicht.
- Ein Läufer, der nicht antritt (`8n`), erzeugt keinen Block und steht in
  keiner Tabelle.
- Nach Angabe der Referenzumgebung trägt der Startlisten-Export des
  2. Rennens die Startzeiten des Jagdstarts: 11:00:00 plus der Rückstand aus
  dem 1. Rennen, auf ganze Sekunden gerundet. Der Nichtstarter steht ohne
  Kennzeichen darin. Der Startlistenimport der Bridge liest diesen Export wie
  jede Einzel-Startliste (lokal nachgeprüft: 10 Einträge).

Sprecher-Web reicht Kopf und Zeilen unverändert weiter und berechnet nichts.
Die Web-Ansicht setzt `Gesamtzeit` wie `Laufzeit` rechtsbündig.

## Erneutes Verbinden

Beobachtet (Referenzmitschnitte vom 28.11.2026): Nach dem Verbinden sendet
WinLaufen nur Uhrtelegramme. Der erste Ergebnisblock kommt mit der nächsten
bestätigten Zeitnahme und enthält die vollständige Tabelle ihrer Klasse und
Runde. Einen Abgleich des Stands beim Verbinden gibt es nicht.

Umgesetzt: Die Bridge behält bei einem erneuten Verbinden ihren Stand. Nach
einem Neustart der Bridge fehlen die Tabellen, bis die jeweilige Klasse wieder
einen Block erhält.

## Snapshot-Semantik

Verifiziert:

Ergebnisübertragungen enthalten einen vollständigen aktuellen Klassensnapshot.

Sie sind nicht lediglich ein Delta-Ereignis für einen Sportler.

Ein späterer Snapshot darf Zeilen aktualisieren, die zuvor bereits übertragen
wurden.

Der neueste gültige Snapshot ist für diese Klasse autoritativ.

Zeilen und Zellen bleiben in der von WinLaufen gelieferten Reihenfolge und
Textform. Insbesondere bleiben Rang, Startnummer, alle Zeit-/Rückstandsfelder
und Schießwerte Strings; der aktuelle Einlauf bleibt der gelieferte
nullbasierte Zeilenindex. Spätere Werte ersetzen frühere ohne fachlichen
Plausibilitätsvergleich.

**Eine Bestätigung kann ohne eigenen Block bleiben.** Einmal beobachtet in der
Referenzumgebung (Mitschnitt vom 29.11.2026, `biathlon-individual`): 55
bestätigte Zeiten ergaben 54 Blöcke. Ein Block enthielt zwei neue Zeilen und
zeigte nur auf eine davon als aktuellen Einlauf, auf die zuletzt bestätigte. Die
Bedingung ist unbekannt. Ein kurzer Abstand erklärt es nicht: Eine gezielte
Probe am 30.11.2026 mit 20 Paaren im Abstand von 0,5 bis 5 s ergab für jede Zeit
einen eigenen Block. Belegt ist nur, dass die Zeit ohne eigenen Block acht
Sekunden nach einem Verbindungsabbruch bestätigt wurde: Im selben Mitschnitt kam
mitten im Strom statt eines Objekts ein Datenblock (`TC_BLOCKDATA`, 14 Byte,
darin das Uhrtelegramm), und der Mitleser verband dort neu. Ein Zusammenhang ist
vermutet, nicht geprüft. Ein Block in einer solchen Lücke fehlt für diesen
Client ganz.

**Datenblock zwischen zwei Objekten (#108).** Der Datenblock im selben
Mitschnitt bestand aus `77 0E` (`TC_BLOCKDATA`, 14 Byte) mit dem Inhalt
`74 00 0B` und `Uhr23:42:11`. Er kam direkt nach einem vollständigen
Ergebnisblock. `ObjectInputStream.readObject()` meldet ihn als
`OptionalDataException` mit `length = 14`, der Objektstrom bleibt danach
lesbar. Ab 0.5.1 überspringt die Bridge genau diese Bytes, zählt sie als
verworfenes Objekt (`sourceDiagnostics.rejectedLastMinute`) und liest weiter,
statt die Verbindung neu aufzubauen (`WinLaufenProtocolReader.readNext`). Den
Inhalt wertet sie nicht aus, das Format ist nur einmal belegt; das nächste
Uhrtelegramm kommt eine Sekunde später. Nur `OptionalDataException` mit
`eof = true` beendet die Verbindung weiter. Am Mitschnitt geprüft
(`ReferenceRecordingTest`): Die erste Verbindung liest nach den 14 Byte bis zu
ihrem Ende ohne Abbruch weiter.

Umgesetzt (#104, Entscheidung vom 30.11.2026, damit kein Einlauf verloren geht):
Die Bridge bildet je Block den Einlaufhinweis aus dem Zeiger (`origin: "pointer"`)
und zusätzlich einen Hinweis für jede Startnummer, die in der vorigen Tabelle
derselben Klasse und Runde fehlte (`origin: "table_new"`); Regeln und Grenzen in
[`finishHistory`](API.md#einlaufhinweise-finishhistory)
(`CanonicalStateStore.result`). Am Mitschnitt geprüft (`ReferenceRecordingTest`):
54 Blöcke ergeben 55 Hinweise, einen je bestätigter Zeit; der zusätzliche
Hinweis (`table_new`) gilt der Zeit ohne eigenen Block. Eine unverändert
erneut gesendete Zeile mit schon gemeldeter Startnummer ergibt seit 0.6.0
keinen Hinweis (#225, Regel in `finishHistory`).

**Tabelle einer anderen Klasse nach „n“ oder „d“
([#222](https://github.com/richtertoralf/winlaufen-web/issues/222)).** Beobachtet
am 07.12. und 09.12.2026 mit WinLaufen (DSV-Sprint mit FF) und der
WinSpringen/NK-Demo, je mit erfundenen Daten:

- **Regel aus beiden Programmen:** Nach „n“ oder „d“ sendet das Programm die
  Tabelle der zuletzt bearbeiteten Klasse unter dem Klassenindex der betroffenen
  Person. War das dieselbe Klasse, ist der Block richtig, die Tabelle unverändert.
  Sonst trägt er die Zeilen einer anderen Klasse, etwa Herren 31 unter Damen 31
  nach einer Korrektur in Herren 31 und „d“ in Damen 31.
- **Referenz:** Der Original-Sprecher-PC 2022-1 zeigt einen solchen Block unter
  der adressierten Klasse, ohne Kennzeichen. In seiner Klassenansicht bleibt er
  stehen, bis wieder ein Block dieser Klasse kommt. Kommt keiner mehr, bleibt er
  bis zum Ende. Der Fehler liegt im Serverprogramm, nicht im Leser.
- **Sprecher-Web verwirft den Block** (ab 0.5.7, `CanonicalStateStore.result`).
  Das gilt, wenn keine seiner Startnummern je in einer Tabelle der adressierten
  Klasse stand und alle in Tabellen anderer Klassen stehen. Er wird als Warnung
  protokolliert; Tabellen, LIVE und Einlaufhinweise bleiben unverändert. Ohne
  das entstünden für jede fremde Zeile ein Einlaufhinweis (`table_new`) und ein
  Sprung von LIVE zur adressierten Klasse.
- **Grenze:** Die erste Tabelle einer Klasse wird nie verworfen, weil es noch
  nichts zum Vergleichen gibt. Ein „n“ vor dem ersten Ergebnis einer Klasse nach
  Einträgen in einer anderen bliebe deshalb unerkannt. Beobachtet ist dieser
  Fall nicht; ein „n“ vor dem ersten Eintrag des Wettkampfs ergab einen leeren
  Block.
- Am Mitschnitt geprüft (`ReferenceRecordingTest`, `wrong-class`): Von 61
  Blöcken aus drei Mitschnitten fallen genau die fünf falschen weg; jeder
  Einlaufhinweis nennt eine Startnummer seiner Klasse.

## Laufwettkampf

Verifizierter Wettkampftyp:

Standardwettkampf

Beobachteter Auswertungsmodus:

1

Verifizierte Ergebnisheader:

- Rang
- StNr
- Name, Vorname
- Verein
- Vbd
- Laufzeit
- Rückstand

Beispielzeilen aus der Aufzeichnung:

1 | 111 | KREISSL Tobias | SSV Neuhausen | SVS | 2:08:55.9 | 0:00:00.0
2 | 112 | EISENLAUER Sebastian | SC Sonthofen | BSVA | 2:09:08.0 | 0:00:12.1
3 | 113 | TSCHARNKE Tim | SV Biberau | TSV | 2:09:23.7 | 0:00:27.8

Siehe:

testdata/protocol/running/session.pcapng

SHA256:

8599e0dcec5dfcfacb851b40108fae047b84ea524e77fbff320111e7af2cd7ce

## Biathlon

WinLaufen-Oberflächenkonfiguration der aufgezeichneten Demo:

Sportart:
Biathlon

Wettkampftyp:
Standardwettkampf

Auswertung:
nach Altersklassen

Beobachteter Auswertungsmodus:

1

Verifizierte Ergebnisheader:

- Rang
- StNr
- Name, Vorname
- Verein
- Vbd
- Schießen
- Gesamtzeit
- Rückstand

Beispielhafte Schießfelder:

1 0 2 0
0 1 1 2
0 3 0 0
5 5 5 5

Verifiziertes Verhalten:

- Schießwerte sind Bestandteil der Ergebniszeile,
- die alleinige Eingabe von Schießdaten führt im getesteten Workflow zu keiner
  separat sichtbaren Sprecher-PC-Ergebnisaktualisierung,
- die Schießwerte erscheinen gemeinsam mit dem Sportlerergebnis, sobald eine
  Lauf-/Zielzeit vorliegt,
- spätere Klassensnapshots dürfen geänderte Schießwerte für bereits vorhandene
  Sportler enthalten.

Siehe:

testdata/protocol/biathlon/session.pcapng

SHA256:

c43dcf63640de2b55e3f1864afb84dd210b10f740fcc622da5666fdf13397ec5

Referenzmitschnitt Sprint mit zwei Schießeinlagen vom 29.11.2026: WinLaufen 20,
Sportart Biathlon, Klasse „Männer“, 10 Läufer, Einzelstart, eine Zeitnahme.
Die Referenzumgebung hat ihn für ein privates Repository geliefert. Er ist
deshalb keine Fixture, sondern wurde lokal mit dem Protokollleser und dem
Zustandsspeicher der Bridge gelesen: 10 Blöcke, ohne Fehler.

- Feld 0 ist `Standardwettkampf`, Feld 1 `1`, Feld 4 `[0]`, Feld 7 `0`. Der
  Tabellenkopf ist der oben genannte.
- Die Zelle `Schießen` hat vier Plätze: je Einlage die Fehlerzahl und ein
  Leerzeichen, ein leerer Platz nur ein Leerzeichen. Zwei Einlagen ergeben
  `"2 1   "` (6 Zeichen), eine `"2    "` (5), keine `"    "` (4). Sprecher-Web
  gibt die Zelle mit allen Leerzeichen unverändert weiter.
- Ein Läufer kann vor seiner zweiten Einlage im Ziel sein; seine Zeile zeigt
  dann `"2    "`. Die später erfasste Einlage sendet nichts. Erst der nächste
  Zieleinlauf eines beliebigen Läufers bringt die Tabelle mit `"2 1   "`.
- Schießeingaben allein senden keinen Block; 10 Zieleinläufe ergaben
  10 Blöcke. Läufer ohne Schießergebnis stehen nach ihrer Zeit in der
  Tabelle.

### Datenfluss der Schießergebnisse laut Handbuch

```text
Schießstandcomputer ──seriell──► WinLaufen ──ENTER: neuer Zwischenstand──► Sprecher-PC-Schnittstelle ──► Sprecher-Web
```

Seitenangaben beziehen sich auf das [WinLaufen-Handbuch](#winlaufen-handbuch),
Version 20.0. Die Tabelle gibt nur wieder, was das Handbuch beschreibt.

| Stufe | Aussage des Handbuchs | Fundstelle |
|---|---|---|
| Datenübernahme vom Schießstand | Die HoRa 2000 der Fa. Kleinekathöfer ist seriell angeschlossen. WinLaufen wertet aus den übermittelten Daten Startnummer, Position (Staffelwettkampf), Runde und Schießfehleranzahl aus und trägt sie in das Schießfehlerprotokoll ein. Das Terminal P0158 überträgt Schießfehler rundenweise oder am Ende des Wettkampfs en bloc. | Kap. 4.7.11, S. 78; Kap. 1.1, S. 8; Kap. 3.8.1, S. 42 |
| Interne Verarbeitung | Das Schießfehlerprotokoll gehört zu den Zeitenprotokollen der Abwicklung. Ein Schießfehlerfeld nimmt eine Zahl von 0 bis 5 auf. ENTER im Schießfehlerprotokoll sucht vorhandene Einträge zur Startnummer. | Kap. 4.3.1, S. 53, 55–56 |
| Zwischenstandserstellung | Der Zwischenstand wird für jeden Ziel- oder Rundendurchlauf nach ENTER neu berechnet und in der oberen Bildschirmhälfte angezeigt. Liefert ein Gerät Zeiten mit Startnummern, erneuert er sich nur nach ENTER. Bei einem normalen Wettkampf ist die Rundenzahl 1; eine andere Rundenzahl nur bei zusätzlich aufgenommenen Rundenzeiten. Option: „Nach Eintreffen neuer Zeiten automatisch {ENTER} auslösen“. | Kap. 2.1.7, S. 14; Kap. 3.7.3, S. 39; Kap. 4.3.1, S. 54–55; Kap. 3.7.6, S. 40 |
| Weitergabe über die Sprecher-PC-Schnittstelle | „Sobald mit der Taste ENTER ein neuer Zwischenstand in der oberen Hälfte dieser Ansichten erstellt wird, findet gleichzeitig die Übertragung des aktuellen Zwischenstandes an alle Client-Computer statt. Weiterhin wird ggf. die Uhrzeit übertragen.“ Nach einem Runden- oder Zieldurchlauf wird der aktuelle Zwischenstand mit ENTER an den Sprecher-PC gesendet. | Kap. 3.7.6, S. 40–41; Kap. 4.7.7, S. 72 |

Folgerungen für Sprecher-Web:

- Laut Handbuch überträgt WinLaufen an den Sprecher-PC den Zwischenstand, und
  zwar wenn er nach einem Ziel- oder Rundendurchlauf mit ENTER entsteht. Für
  den Eintrag ins Schießfehlerprotokoll beschreibt das Handbuch weder einen
  Zwischenstand noch eine Übertragung. Der Biathlon-Mitschnitt zeigt dasselbe.
- Eine Anzeige von Schießergebnissen während der laufenden Schießeinlage ist
  über diese Schnittstelle deshalb nicht vorgesehen.
- Von der Schießanlage wertet WinLaufen laut Handbuch Startnummer, Position,
  Runde und Schießfehleranzahl aus. Einzelschüsse oder Scheibenzustände nennt
  das Handbuch weder beim Empfang noch bei der Weitergabe.

Nicht im Handbuch beschrieben und deshalb offen:

- wann die HoRa 2000 ihre Daten während der Schießeinlage sendet und welchen
  HoRa-Ausgang WinLaufen verwendet,
- ob ein Zwischenstand bei einem Rundendurchlauf (zusätzliche Zeitnahme) die
  bis dahin eingetragenen Schießfehler enthält; das wäre per Mitschnitt zu
  prüfen.

### WinLaufen-Handbuch

| Angabe | Wert |
|---|---|
| Ablage | [`docs/referenz/Handbuch WinLaufen.pdf`](referenz/Handbuch%20WinLaufen.pdf), unverändertes Original |
| Titel | Handbuch WinLaufen – Auswertungsprogramm für Skilanglauf- und Biathlonwettkämpfe |
| Version, Datum | Version 20.0, Dezember 2025 (PDF erstellt 04.12.2025) |
| Herstellerin | Dipl.-Ing. Susanne Bohnsack, Softwareentwicklung, Göttingen; © 2006–2025 |
| Bezugsquelle | Downloadseite `http://www.winlaufen.de/download.htm`, Datei `http://www.winlaufen.de/dateien/Handbuch%20WinLaufen.pdf` |
| Datei | 84 Seiten, 1 000 225 Bytes, Serverstand 08.12.2025, abgerufen am 02.11.2026 |
| SHA256 | `f2e446c7dbf70882617c000badee260ba799dd651a10da2dfe4ca40239d36c40` |
| Neuere Fassung | [`docs/referenz/Handbuch WinLaufen 21.0.pdf`](referenz/Handbuch%20WinLaufen%2021.0.pdf), unverändertes Original: Version 21.0, Dezember 2026, 86 Seiten, 991 911 Bytes, byte-gleich mit der Datei der Herstellerseite (Stand 01.12.2026) und mit dem Handbuch der WinLaufen-21.0-Installation; SHA256 `02c3e280f608d01f27e93b5ef2ba3ea405d550dcdf4b328c4ee94b73eba037fa`. Gegenüber 20.0 stehen die Kapitel zum Sprecher-PC zwei Seiten später (3.7.6 S. 42–44, 4.3.1 S. 55, 4.3.4 S. 60), der Text ist inhaltlich gleich. Seitenangaben in diesem Dokument beziehen sich weiter auf 20.0. |

Das Handbuch wurde dem Projekt nach Angabe des Projektverantwortlichen für
diesen Zweck zur Verfügung gestellt (Stand 02.11.2026). Die Datei bleibt
unverändert; eine neuere Handbuchversion wird als zusätzliche Datei mit eigener
Zeile in dieser Tabelle aufgenommen.

## Textnachrichten

Die offizielle Protokolldokumentation beschreibt Servernachrichten als
`java.util.Vector` mit einem Nachrichtentext-`String` und dem Marker
`"nachricht"`. Derzeit belegt keine Fixture im Repository eine solche Nachricht.

v0.1 muss diese dokumentierte Vector-Struktur bei der sicheren Deserialisierung
eng begrenzt zulassen und sie konsumieren, ohne die Protokollverbindung zu
zerstören. Die oben beschriebenen Legacy-Uhr- und Ergebnis-Vectoren werden separat erkannt.
Andere Vector-Inhalte werden fachlich abgelehnt, ohne allein deshalb die
TCP-Verbindung zu schließen. Eine weitergehende
Nachrichten-Oberfläche ist nicht erforderlich.

## WinSpringen

Das offizielle Protokoll enthält WinSpringen-spezifische Felder.

Seit 0.6.0 zeigt Sprecher-Web den Sprungwettkampf aus WinSpringen in LIVE und
Ergebnissen (#225), belegt mit Mitschnitten der Herstellerdemo
(`bridge/src/test/resources/protocol/wrong-class/winspringen-n-and-d.bin`).
Darstellung nach [PRODUCT_SPEC](PRODUCT_SPEC.md). Eine Startliste aus
WinSpringen fehlt noch (#243).

WinSpringen-Verhalten darf nicht aus Lauf- oder Biathlondaten abgeleitet werden.

Beobachtet am 07.12.2026 mit der Herstellerdemo von WinSpringen/NK mit
Sprecher-PC-Schnittstelle (Stand 03.12.2026), erfundene Daten, Sprungwettkampf
mit zwei Klassen und zwei Durchgängen:

- **Protokoll:** gleiche Java-Serialisierung und gleicher Ergebnisblock wie bei
  WinLaufen. Die Bridge liest den Strom ohne Änderung.
- **Wettkampfart:** Feld 0 ist `Sprungwettkampf`; Feld 7 ist der Durchgang, bei 0
  beginnend.
- **Tabellenkopf:** `Rang`, `StNr`, `Name, Vorname`, `Verein`, `Vbd`, `1. Weite`,
  `2. Weite`, `Total`, `km/h`, `Wind`, `Luke`; der Name steht wie bei WinLaufen
  in einer Spalte. Ein nicht gesprungener Durchgang hat die Weite `0`.
- **Uhr:** kein Uhrtelegramm.
- **Falscher Klassenindex**
  ([#222](https://github.com/richtertoralf/winlaufen-web/issues/222)): Nach „n“
  im 2. Durchgang und nach einem nachträglichen „d“ kam die Tabelle einer anderen
  Klasse unter dem Klassenindex der betroffenen Klasse, wie bei WinLaufen; Regel,
  Referenz und Umgang unter [Snapshot-Semantik](#snapshot-semantik).

## Startlisten

Eine künftige WinLaufen-Schnittstelle könnte vollständige Startlistendaten
liefern.

Für dieses Projekt liegt derzeit kein verifiziertes LAN-Wire-Format für
Startlisten vor.

Es darf keines erfunden werden. Die Startliste kommt deshalb aus einer Datei,
die der Bediener importiert: dem Startlisten-Export oder der
[Wettkampfdatei](#wettkampfdatei-wtk).

### Startlisten-Export

Belegt von der Referenzumgebung mit WinLaufen 21.0 und fiktiven Teilnehmern
(05.12.2026), *Optionen → Exportieren → aus Startliste/Startboxenliste*, als
CSV, TXT und XLSX gleich. Kopfzeile:
`Name;Vorname;Verein;Verband;StNr;Klasse;Strecke;Startzeit;Jahrgang;Geschlecht;Nation;`.

- Die Auswahl „aus Startliste für Livetiming“ hat dieselben Einträge und
  zusätzlich die Spalte `Kategorie` nach `Klasse`, bei Auswertung nach
  Altersklassen leer. Der Import lehnt sie als unbekannte Spalte ab und nennt
  in der Meldung den passenden Export (#176). „aus Meldeliste“ hat keine
  Spalte `Startzeit`.

- Startzeiten bis 23:59:59 stehen als `HH:MM:SS`.
- Im XLSX stehen `StNr` und `Jahrgang` als Zahlzellen mit Bruchteil
  (`1.0`, `2018.0`), alle anderen Felder als Text, auch `Strecke` (`2.5`). CSV
  und TXT schreiben `1` und `2018`. Der Import liest beide gleich (#172).
- Nach Mitternacht kürzt WinLaufen die Startzeit wie eine Dauer: 00:00:30 als
  `30`, 00:01:00 als `1:00`, 00:10:30 als `10:30`; 00:00:00 bleibt leer. Die
  Wettkampfdatei desselben Wettkampfs ergibt die vollständigen Zeiten. Der
  Import nimmt deshalb nur Startzeiten mit Sekunden an (#174).
- Eine im Startprotokoll erfasste Startzeit (Gundersen, Wellenstart) ersetzt im
  Export die geplante und steht mit Zehnteln, `12:00:45.0`; geplante stehen
  ohne. Ein Bruchteil aus lauter Nullen entfällt beim Import (#175).
- Hat eine Startnummer im Startprotokoll nur `n`, `a` oder `d`, steht dieser
  Buchstabe in der Spalte `Startzeit`. Der Import lässt die Startzeit dann leer,
  wie beim Import der Wettkampfdatei (#175).
- Beim Techniksprint, bei „Alpine Fahrformen“ und bei „Target Sprint“ stehen statt `Startzeit` vier Spalten `Startzeit Heat 1`
  bis `Startzeit Heat 4`, immer alle vier, auch wenn weniger Heats laufen;
  ungenutzte Heats tragen die Vorgabezeiten aus den Startoptionen. Eine im
  Startprotokoll erfasste Startzeit steht in der Spalte ihres Heats mit
  Hundertsteln (`17:40:33.40`), geplante ohne. „für Livetiming“ hat dieselben
  Spalten und dazu `Kategorie`. Der Import übernimmt die Heat-Spalten als
  `heatStartTimes`, `Startzeit Heat 1` auch als `startTime` (#189).

Einige dieser Exporte liegen unter `bridge/src/test/resources/startlist/`;
`StartListParserTest` prüft sie.

## Wettkampfdatei (WTK)

Seit #158 liest die Bridge die Wettkampfdatei von WinLaufen (`.wtk`), die der
Bediener in Bridge Control importiert. Sie ist keine LAN-Schnittstelle, sondern
die Datei, in der WinLaufen den ganzen Wettkampf speichert. Was die Read API
daraus macht, steht in der
[Schnittstellenreferenz](API.md#wettkampfdatei-und-ausschreibungsdaten).

Belegt durch Versuchsreihen in WinLaufen 21.0 mit fiktiven Kopien: Eine
Einstellung wurde geändert, die Datei gespeichert, die Startliste exportiert,
und die Datei wurde mit dem vorigen Stand verglichen. Dateien aus WinLaufen 20
haben denselben Aufbau. Die Prüfdateien liegen mit dem jeweiligen Export von
WinLaufen unter `bridge/src/test/resources/wtk/`; `WtkStartListTest` vergleicht
jede berechnete Startliste Zeile für Zeile mit dem Export.

### Format

- GZIP, darin Java-Serialisierung (`AC ED 00 05`) mit nacheinander
  geschriebenen Objekten: 27 bei einem Wettkampf, eins mehr je weiterem
  Wettkampf der Serie.
- Nur JDK-Typen: `Vector`, `Hashtable`, `String`, `Integer`, `Double`,
  `Boolean`, `BigDecimal`, `BigInteger` und Felder davon. Es gibt keine
  Feldnamen; die Bedeutung liegt allein in der Position.
- Die Bridge liest die Datei nur mit einer Erlaubnisliste genau dieser Typen und
  mit Grenzen für Größe, Tiefe und Feldlänge (`WtkReader`).

### Positionen

`cur` ist der beim Speichern geöffnete Wettkampf, von 0 an. Gezählt wird ab 0.

| Position | Inhalt |
|---|---|
| `[0][1]` | Zahl der Wettkämpfe der Serie − 1 (0 bei einem einzelnen Wettkampf) |
| `[0][2]` | `cur` (#173: in einer Serie nicht unbedingt der letzte Wettkampf) |
| `[0][4]`, `[0][5]` | Saison (für die Altersklassen), Sportart |
| `[0][10][w]` | Bezugswettkampf des Wettkampfs `w` für den Jagdstart („Wettkampf 1. Rennen“) |
| `[0][20][w]` | Genauigkeit des Wettkampfs `w`: 0 Sekunden - Sekunden, 1 Zehntel - Zehntel, 2 Hundertstel - Zehntel, 3 Hundertstel - Hundertstel; 4 und 5 (Tausendstel) nicht belegt |
| `[0][11]`, `[0][12]`, `[0][24]`, `[0][25]`, `[0][22]`, `[0][29]` | Logopfade: Kopf- und Fußzeile Block 1, Kopf- und Fußzeile Block 2, Ergebnisliste, Quittungen. Die Häkchen „Logo nur auf 1. Seite“ stehen nicht in der Datei |
| `[0][21]` | XML-Header: zwölf benannte Felder, zwölf weitere (eine Datei von 2015 hat nur die zwölf) |
| `[0][23][0]` | Quittungsdatum |
| `[0][35]` | FIS-Live, 24 Werte in der Reihenfolge des Dialogs |
| `[3][w]` | Wettkampfart, etwa `Kombination 2. Rennen` oder `Techniksprint` |
| `[4][w][k]` | Listenkopf der Liste `k` (Meldeliste, Startliste, Ergebnisliste, drei Wertungen, Schießfehlerauswertung): `[0]` Veranstalter, Verband; `[1]` Titel, Ort, Datum, zweite Datumszeile; `[2][0]` Listenbezeichnung. Nicht ausgefüllte Angaben fehlen ganz |
| `[4][w][2][3]`…`[13]` | nur Ergebnisliste: Kampfgericht (Bezeichnungen `[3]`, Werte `[4]`), Technische Daten (`[5]`, `[6]`), „Für die Richtigkeit“ (`[9][0]`), Wettkampfdaten (`[10]`, `[11]`), Sonstige Daten (`[12]`, `[13]`) |
| `[5][w][0]`, `[6][w][0]` | Start- und Zielprotokoll, je Zeile in Erfassungsreihenfolge: `[0]` Startnummer (`""` für eine aus der Wertung genommene Zeile), `[1]` Uhrzeit wie erfasst (`HH:MM:SS.s`, bei „Hundertstel“ `HH:MM:SS.ss`) oder `n`, `a`, `d`; beim Techniksprint `[3]` Heat (`1` bis `4`), eine Zeile je Startnummer und Heat |
| `[10][w][0]` | Startbereich „Alle Klassen“ |
| `[11][w]` | Klassen, je Zeile: `[0]` Nr., Kategorie-Nr., Alter von, Alter bis; `[1]` Anzahl, von, bis; `[2]` Strafart, Strafsekunden; `[4]` Geschlecht, Name; `[5]` Startmodus, Abstand, erste Startzeit; `[11]` Strecke; `[21]` erste Startzeiten von Heat 2, 3 und 4 (in jeder Datei, mit den Werkseinstellungen `10:30:00`, `11:00:00`, `11:30:00` wie `10:00:00` in `[5]`; gilt nur bei Wettkampfarten mit Heats); `[22]` Faktor Jagdstart |
| `[12][w]` | Wertungskategorien, gleicher Aufbau |
| `[13]` | Staffeln: `[0]` Name, `[1]` Verband, `[3]` Klasse, `[5]` Startnummer, `[10]` Mannschafts-Nr. |
| `[14][w]` | Auslosung: `klassenweise`, `klassenunabhängig`, `klassenübergreifend` (nach Kategorien) |
| `[24]` | Teilnehmer: `[0]` Name, `[1]` Vorname, `[2]` Verband, `[3]` Verein, `[4]` Geschlecht, `[5]` Jahrgang, `[7]` Id, `[8]` FIS-Code, `[13]` Nation |
| `[25][w]` | je Teilnehmer-Id die Ergebnisdaten; `[12][0]` Fehler je Schießen |
| `[26+w][0]` | je Teilnehmer-Id: `[0]` Mannschafts-Nr. (`0` für Einzelstarter), `[1]` Startnummer bzw. Position in der Staffel |

### Klasse, Startzeit und Strecke

Die Datei enthält weder die im Export gezeigte Klasse noch Startzeit oder
Strecke eines Teilnehmers. WinLaufen leitet sie beim Anzeigen ab; die Bridge
nach denselben, an WinLaufen belegten Regeln:

- **Klasse:** die erste Klassenzeile mit passendem Geschlecht, deren
  Altersbereich das Alter in der Saison enthält. Was der Export zeigt, hängt von
  der Auslosung ab: `klassenweise` die Klasse, `klassenunabhängig`
  „Alle Klassen“ mit dem Bereich „Alle Klassen“, nach Kategorien der Name der
  Kategorie der Klasse. Passt keine Zeile, zeigt WinLaufen keine Klasse; die
  Bridge übernimmt den Teilnehmer dann nicht.
- **Erfasste Startzeit (#175):** Steht eine Startnummer im Startprotokoll des
  Wettkampfs, etwa beim Gundersen-, Wellen- oder Nachstart, zeigt WinLaufen
  diese Zeit statt der geplanten, als Text wie erfasst. Eine Zeile ohne
  Startnummer zählt nicht. Bei mehreren Zeiten zu einer Startnummer gilt die
  erste Zeile, nicht die frühere Uhrzeit. `n`, `a` oder `d` nach einer Zeit
  ändern nichts. Hat eine Startnummer nur `n`, `a` oder `d`, schreibt
  WinLaufen den Buchstaben in die Spalte der Startzeit; die Bridge lässt die
  Startzeit dann leer.
- **Startzeit:** sonst erste Startzeit des Bereichs + k × Abstand. k ist beim
  Einzelstart Startnummer − von, beim Doppelstart die Hälfte davon, bei n-er
  Gruppen ein n-tel davon, jeweils abgerundet, beim Massenstart 0. „Bis“
  begrenzt nicht. Pausen setzt WinLaufen beim fortlaufenden Setzen bereits als
  Bereichswerte.
- **Heats (#189):** Nur bei den Wettkampfarten `Techniksprint`,
  `Alpine Fahrformen` und `Target Sprint` hat jeder Eintrag eine Startzeit je
  Heat. Heat 1 beginnt mit der ersten
  Startzeit aus `[5]`, Heat 2 bis 4 mit den Werten aus `[21]`; Startmodus und
  Abstand gelten für jeden Heat gleich, die Startzeitregel ebenso. Eine im
  Startprotokoll erfasste Zeit ersetzt die geplante nur in dem Heat aus ihrer
  Spalte `[3]`; die Regeln für erfasste Startzeiten gelten je Heat. Die
  Startzeit des Eintrags ist die von Heat 1. Geplante Zeiten sind gegen die
  Exporte geprüft, mit 16 Teilnehmern in vier Heats (`TS1`, `TS3`), bei
  „Alpine Fahrformen“ und „Target Sprint“ (Massenstart) mit einer weiteren
  Versuchsreihe (gleiche Positionen, Zielprotokoll mit Heat-Spalte `[3]`).
  Die Heats der Finalrunden eines DSV-Sprints (`[27]`) und die Finalzeiten
  eines KO-Sprints (`[18]`) stehen nicht im Export und gehören nicht dazu. Erfasste
  Zeiten in Heat 1 und 2 stammen aus einer weiteren Versuchsreihe mit
  WinLaufen 21.0; `WtkStartListTest` bildet sie nach. `[21]` steht auch in
  jeder anderen Datei, dort ohne Bedeutung für die Startliste. Die Werte
  ungenutzter Heats sind Werkseinstellungen: Ein neuer Wettkampf legt in jeder
  Klassenzeile 10:00, 10:30, 11:00 und 11:30 an; „Startzeiten berechnen“
  ändert nur Heat 1. Eine Zahl der Heats steht nirgends. `[0][13]` ist die
  Auswahl „Gesamtzeit aus“ der Ergebnisliste (Heats ab 0, Vorgabe `[0]`), eine
  Listeneinstellung.
- **Strecke:** steht am Bereich.
- **Staffeln:** ein Eintrag je Mannschaft mit Klasse aus der Mannschaft und
  derselben Startzeitregel mit der Startnummer der Mannschaft; Mitglieder in der
  Reihenfolge ihrer Position.

### Jagdstart

WinLaufen speichert die Jagdstartzeiten nicht. Es rechnet sie beim Auslosen und
beim ersten Anzeigen der Startliste neu, aus den Daten der Datei:

- Laufzeit im Bezugswettkampf = Zielzeit − Startzeit. Gilt die erfasste
  Startzeit aus dem Startprotokoll, sonst die geplante nach der Startzeitregel.
- Beim Biathlon mit Strafminuten kommen Fehler × Strafsekunden der Klasse dazu.
  Beim Sprint ist die Strafzeit 0; die Strafrunden stecken in der Laufzeit.
- Bei der Genauigkeit „Sekunden“ werden die Bruchteile der Laufzeit
  abgeschnitten.
- Rückstand = Laufzeit − Laufzeit des Besten im selben Bereich, mal Faktor
  Jagdstart (WinLaufen nimmt höchstens 1), kaufmännisch auf ganze Sekunden
  gerundet, ohne Zwischenrundung (12,5 × 0,75 = 9,375 → 9; 120,45 → 120).
- Startzeit = erste Startzeit des Bereichs + Rückstand. Die Startnummer steht
  in der Datei (beim Auslosen gesetzt), auch wenn sie nach einer
  Ergebniskorrektur nicht mehr dem Rang entspricht.
- Wer im Zielprotokoll `n`, `a` oder `d` hat, bekommt keine Startzeit. Neues
  Auslosen nimmt ihn heraus.

Nicht belegt und deshalb ohne Startzeit: die Genauigkeitsstufen mit
Tausendsteln, „Hundertstel - Zehntel“ zusammen mit einem Faktor unter 1,
andere Strafarten, eine Startnummer mit zwei Zeiten im Protokoll, ein
Jagdstart in einem Bereich nach Kategorien oder „Alle Klassen“.

Folge für den Export: Nach dem Öffnen der Datei oder dem Umschalten der
Wettkampfnummer sind die Jagdstartzeiten in beiden Startlisten-Exporten leer,
bis die Startliste einmal angezeigt wurde. Nach einer Änderung des Faktors
bleiben sie veraltet bis zum nächsten Auslosen. Die Datei trägt in beiden Fällen
den aktuellen Stand.

### Ausschreibungsdaten

„Ausschreibungsdaten editieren“ steht vollständig in der Datei (Positionen
oben); die Bridge reicht es unverändert weiter.

## Unbekannt / noch belegbedürftig

Beispiele:

- Darstellungen von DNS und DSQ,
- künftiger Startlistentransport,
- Ergebnisstrukturen von WinSpringen über den Sprungwettkampf hinaus, etwa
  Teamspringen und NK-Team.

Die vorhandene reale Biathlon-Aufzeichnung beginnt mitten in einem bereits
etablierten Java-Serialisierungsstream. Sie bleibt gültige aufgezeichnete
Evidenz für das dokumentierte Biathlon-Szenario, einschließlich Zeilenstruktur,
Indizes und Snapshot-Ersetzung. Referenzen, deren ursprüngliche Objekte vor dem
Aufzeichnungsbeginn liegen, lassen sich aus diesem PCAP nicht unabhängig
auflösen; diese Einschränkung ist in der zugehörigen Fixture-Analyse festgehalten
und entwertet die vorhandenen beobachteten Werte nicht.

Synthetische Java-Serialisierungstests auf Basis von `decoded.json` belegen, dass
der Parser die nachgewiesene achtspaltige Struktur akzeptiert, Leerzeichen in
Schießfeldern erhält und vorherige Snapshots ersetzt. Es sind Vertragstests und
keine Behauptung, dass das Midstream-PCAP ein vollständig unabhängig parsbarer
Aufzeichnungsstream ist.

Neues Verhalten muss anhand realer Protokollevidenz dokumentiert werden, bevor
produktive Logik davon abhängt.

## Lokale Protokolldiagnose

`ProtocolVariant` ist ausschließlich eine lokale Diagnose der Bridge:

- `UNKNOWN`: noch keine positive Evidenz auf dieser TCP-Verbindung.
- `CURRENT`: erfolgreich verarbeiteter `UhrHH:MM:SS`-String oder vollständig
  durch `readResultBlock()` validierter aktueller Ergebnisblock.
- `LEGACY`: erfolgreich verarbeiteter Vector mit genau einem `HH:MM:SS`-String
  oder strukturell passender Ergebnis-Vector mit separatem `ende`, erfolgreicher
  Normalisierung und vollständiger Validierung durch denselben Ergebnisparser.

Ein nackter Clock-String ohne `Uhr` ist kein dokumentiertes aktuelles
Uhrtelegramm. Unbekannte Objekte, übersprungene Datenblöcke (#108),
unvollständige oder ungültige Ergebnisblöcke und versionsneutrale
`nachricht`-Vectoren liefern keine positive Evidenz.
Aus dem Wire-Format lässt sich keine zuverlässige WinLaufen-Versionsnummer
ableiten; insbesondere bedeutet `LEGACY` nicht „WinLaufen 14 erkannt“.

Der Reader meldet positive Erkennung über einen `Consumer<ProtocolVariant>`.
Der `WinLaufenClient` hält sie thread-safe, getrennt vom fachlichen Zustand.
Jeder neue Verbindungsversuch einschließlich Reconnect startet mit `UNKNOWN`.
Die erste erkannte Variante bleibt für diese Verbindung bestehen. Wiederholungen
ändern sie nicht; widersprüchliche Evidenz erzeugt einmalig pro Verbindung eine
Logwarnung, ohne Daten zu verwerfen oder einen Reconnect auszulösen.

`BridgeMain` verbindet `source::protocolVariant` direkt mit Bridge Control.
Die lokale Statusschnittstelle und die Darstellung der Diagnose sind in
[MODULAR_ARCHITECTURE.md](MODULAR_ARCHITECTURE.md#get-apiv1status) und im
[Installationsanleitung](INSTALLATION.md#protokollanzeige-in-bridge-control)
beschrieben.

Die Legacy-Normalisierung bleibt am Source Boundary. `ResultBlock`,
`CanonicalStateStore`, Canonical Snapshot, Startlistenmodell, Contract,
Output-Fanout und WebSocket-Ausgaben enthalten keine Protokolldiagnose.
Live Server, dessen APIs und Oberflächen sowie FSO und andere Verbraucher
kennen ausschließlich kanonische Wettkampfdaten.
