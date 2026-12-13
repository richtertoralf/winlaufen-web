# Sprecher-Web — Bedienerhandbuch

**Live-Ergebnisse aus WinLaufen und WinSpringen im Wettkampfbetrieb**

Dieses Handbuch ist nach Aufgaben gegliedert. Stadionsprecher, Zeitnehmer und
Veranstalter lesen jeweils ihren Teil; der Ablauf am Wettkampftag und die Hilfe
bei Störungen gelten für alle. Die einmalige Installation beschreibt die
[Kurzanleitung](KURZANLEITUNG.md), technische Einzelheiten die
[Installationsanleitung](INSTALLATION.md).

Zuschauer brauchen keine Anleitung. Sie bekommen nur die Adresse der
Ergebnisanzeige und öffnen sie im Browser ihres Smartphones, Tablets oder
Notebooks, ohne App und ohne Anmeldung.

---

## Inhalt

1. [Was ist Sprecher-Web?](#was-ist-sprecher-web)
2. [Für Stadionsprecher: die Ergebnisanzeige](#für-stadionsprecher-die-ergebnisanzeige)
3. [Für Zeitnehmer: Verbindung zu WinLaufen oder WinSpringen](#für-zeitnehmer-verbindung-zu-winlaufen-oder-winspringen)
4. [Für Veranstalter: Startliste, Anzeige und Bereitstellung](#für-veranstalter-startliste-anzeige-und-bereitstellung)
5. [Ablauf am Wettkampftag](#ablauf-am-wettkampftag)
6. [Hilfe bei Störungen](#hilfe-bei-störungen)
7. [Pflege der Anwendung](#pflege-der-anwendung)

---

## Was ist Sprecher-Web?

WinLaufen und WinSpringen/NK können ihre Live-Ergebnisse über die eingebaute
Funktion **Sprecher-PC** an ein zweites Programm weitergeben. Genau dort setzt
Sprecher-Web an: Es liest diese Daten mit und zeigt sie zusätzlich in jedem
Browser an — auf Notebooks, Tablets und Smartphones.

```text
WinLaufen oder WinSpringen  ──►  Sprecher-Web  ──►  Browser der Zuschauer
```

Wichtig zum Verständnis:

* Sprecher-Web ist **keine** Web-Version von WinLaufen oder WinSpringen. Ihr
  Wettkampfprogramm bleibt, wie es ist, und läuft unverändert weiter.
* Sprecher-Web liest **nur mit**. Es schreibt nichts zurück und kann Ihre
  Wettkampfdaten nicht verändern.
* Im Browser erscheint genau das, was das Programm über die Sprecher-PC-Funktion
  herausgibt — nicht mehr und nicht weniger. Sprecher-Web berechnet keine
  eigene Wertung.

Der Name lehnt sich an den Begriff „Sprecher-PC" an. **Sprecher-PC** meint
immer die Funktion in WinLaufen und WinSpringen, **Sprecher-Web** immer dieses
Programm.

Bridge Control und die Meldungen von Sprecher-Web sprechen von „WinLaufen“.
WinSpringen wird genauso verbunden und bedient; wo es sich unterscheidet, sagt
dieses Handbuch es ausdrücklich:

| | WinLaufen | WinSpringen/NK |
|---|---|---|
| Verbinden | **Abwicklung → Sprecher-PC… → Verbinden** | gleich |
| Ergebnisse kommen | mit jeder Zeitnahme | mit jedem bestätigten Sprung; im NK-Laufwettkampf mit jeder Zielzeit |
| Startliste importieren | Wettkampfdatei oder Startlisten-Export | noch nicht möglich |
| Wettkampfzeit | wenn WinLaufen die Uhrzeit sendet | keine; Bridge Control zeigt **Verbunden** |

Sprecher-Web hat zwei Seiten:

| Seite | Wofür | Wer |
|---|---|---|
| **Ergebnisanzeige** | Startliste, Live-Einläufe und Ergebnisse | alle, auch die Zuschauer |
| **Bridge Control** | Einrichtung und Kontrolle der Verbindung | Zeitnehmer und Veranstalter |

---

## Für Stadionsprecher: die Ergebnisanzeige

Öffnen Sie im Browser die Adresse, die Sie vom Veranstalter bekommen haben,
zum Beispiel `http://192.168.1.30:44440/`, oder scannen Sie den QR-Code des
Aushangs. Am Rechner mit Sprecher-Web geht es auch über das Startmenü:
**Sprecher-Web – Ergebnisanzeige öffnen**.

<img src="images/ergebnisanzeige.png" alt="Ergebnisanzeige: LIVE-Tabelle einer Biathlon-Klasse mit Schießen, Gesamtzeit und Rückstand" width="600">

### Die drei Ansichten

Die Seite hat drei Ansichten: **Startliste**, **LIVE** und **Ergebnisse**.
LIVE folgt automatisch der Klasse, aus der WinLaufen oder WinSpringen zuletzt
ein Ergebnis gemeldet hat; unter Ergebnisse wählen Sie eine Klasse selbst aus. Liefert
WinLaufen mehrere Durchgänge, etwa die Heats eines Techniksprints, die Läufer
einer Staffel oder Zwischenzeiten, wählen Sie unter Ergebnisse daneben auch den
Durchgang; LIVE zeigt immer den zuletzt gemeldeten. Beim DSV-Sprint wählen
Sie dort „Prolog“ oder einen Heat; ein Heat zeigt die Gruppen mit dem Platz
jeder Person, wie WinLaufen sie gerade berechnet hat. Die Finalläufe eines
KO-Sprints liefert WinLaufen nicht über die Schnittstelle, ebenso wenig die
Aufstellung einer Gruppe vor ihrem Start. Beim Skispringen aus
WinSpringen heißen sie „Durchgang 1“ und „Durchgang 2“; Name und Total
bleiben auf dem Telefon sichtbar, die Weiten so lange wie möglich, Verein, km/h, Wind und Luke stehen dort in
den Teilnehmerdetails. Der aktuelle
Einlauf ist in den Tabellen blau hinterlegt; LIVE scrollt bei jedem neuen
Einlauf zu dieser Zeile. Hat der Veranstalter die Wettkampfdatei importiert
oder Titel, Ort und Datum in Bridge Control eingetragen, stehen über den Reitern Datum, Ort und Titel der Veranstaltung; die Zeile
bleibt beim Scrollen sichtbar. Der Führende steht hellgold hinterlegt oben und bleibt
beim Scrollen unter den Spaltenköpfen sichtbar.

<img src="images/ergebnisanzeige-skispringen.png" alt="Ergebnisanzeige mit WinSpringen: LIVE-Tabelle einer Klasse im 2. Durchgang mit beiden Weiten, Total, km/h, Wind und Luke" width="600">

Auf jedem Bildschirm passt die Tabelle in die Breite. Sie müssen weder
seitlich wischen noch das Smartphone drehen. Rang, Name, Zeit und Rückstand
stehen immer da. Wird es eng, rücken andere Angaben in eine zweite, kleinere
Zeile, etwa der Verein unter den Namen, der Rückstand unter die Zeit und bei
einer Staffel der Läufer unter die Staffel. Was auch dort keinen Platz hat,
steht in den **Teilnehmerdetails**: Tippen Sie eine Zeile mit dem kleinen
Pfeil ▸ an, dann klappt der Rest auf. Aufgeklappte Details bleiben offen, auch
wenn neue Ergebnisse eintreffen und der Teilnehmer im Rang wandert.

Das Symbol **Mond** bzw. **Sonne** oben rechts wechselt zwischen heller und
dunkler Darstellung, etwa für einen abgedunkelten Raum. Der Browser merkt sich die Wahl; andere Geräte sind davon
nicht betroffen.

### Vom Sprecher-PC zu Sprecher-Web

Wer den Sprecher-PC aus WinLaufen oder WinSpringen kennt, findet seine
gewohnten Handgriffe so wieder (Sprecher-PC laut
[WinLaufen-Handbuch](referenz/Handbuch%20WinLaufen%2021.0.pdf), Kap. 3.7.6):

| Im Sprecher-PC | Wozu | In Sprecher-Web |
|---|---|---|
| Anzeige → Schriftgröße (14 bis 60 px) | Lesbar aus dem eigenen Abstand | Browser-Zoom: **Strg** und **+** bzw. **−**, **Strg** und **0** zurück. Die Tabelle passt sich an und kürzt keine Namen. Die Einstellung gilt nur für dieses Gerät. |
| Obere Tabelle: aktueller Zwischenstand | Den letzten Einlauf verfolgen | Reiter **LIVE** |
| Untere Tabelle mit den Pfeiltasten für Klasse und Runde | Eine Klasse gezielt ansehen | Reiter **Ergebnisse** mit Klasse und Durchgang |
| Anzeige → Tabellen anzeigen: nur obere oder nur untere | Mehr Platz für eine Tabelle | Jeder Reiter nutzt ohnehin das ganze Fenster. Beides zugleich: die Seite in einem zweiten Fenster öffnen. |
| Anzeige → Spalten ausblenden (Verband, Verein, Schießen) | Mehr Platz für die wichtigen Spalten | Der Veranstalter blendet Spalten in Bridge Control aus ([Öffentliche Darstellung](#öffentliche-darstellung)). Bei wenig Platz rücken Spalten von selbst in die [Teilnehmerdetails](#die-drei-ansichten). |
| Als Großanzeige: nur obere Tabelle, große Schrift | Bildschirm für Zuschauer | LIVE oder eine Ergebnisliste wählen, Bedienelemente ausblenden (Symbol mit den vier Ecken oben rechts), dazu **F11** für Vollbild und Zoom |
| Anzeige → Autom. Durchlauf | Klassen nacheinander zeigen | nicht vorhanden |
| Server → Nachrichten vom Server anzeigen oder blockieren | Text aus WinLaufen (Abwicklung → Sprecher-PC Nachricht, Strg+N) | erscheint als kurzer Hinweis oben auf der Seite, wenn der Veranstalter WinLaufen-Nachrichten in der [Öffentlichen Darstellung](#öffentliche-darstellung) freigibt; standardmäßig aus |
| Server → Pulkeinlauf-Delay | Kurz nacheinander gemeldete Durchläufe lesbar halten | nicht nötig: LIVE zeigt jeden Einlauf sofort, der letzte bleibt hervorgehoben |

**Welcher Zoom passt?** Die Schrift ist ab Tablet-Breite für etwa 50 cm
Abstand bemessen. Als Anhalt für Windows-Rechner mit üblicher Skalierung:

| Abstand zum Bildschirm | Zoom |
|---|---|
| bis 50 cm (Notebook, Tablet) | 100 % |
| 60 bis 70 cm (Notebook auf dem Tisch) | 125 % |
| 70 bis 100 cm (Monitor) | 150 % |
| 1 bis 1,5 m (großer Sprecher-Monitor) | 200 % und mehr |

Der Browser merkt sich den Zoom für diese Adresse. Wer schlecht sieht oder
ohne Brille liest, wählt eine Stufe mehr.

**Bedienelemente ausblenden:** Das Symbol mit den vier Ecken oben rechts
blendet Titel, Reiter, Fußzeile, Suche und Blätterpfeile aus. Veranstaltung,
Klasse, Runde und Tabelle bleiben stehen, Wettkampfzeit und Verbindungssymbol
rücken klein in die obere rechte Ecke. Auf einem Notebook passen so zwei bis
drei Zeilen mehr ins Fenster, mit Zoom bis zu vier. Bei einer Störung erscheint
die rote Leiste wie gewohnt. Dasselbe Symbol oder **Esc** holt die
Bedienelemente zurück; das Gerät merkt sich die Wahl.

Für einen **Bildschirm für Zuschauer**, etwa im Verpflegungsbereich statt
ausgehängter Listen, genügt ein Rechner mit Browser im Veranstaltungsnetz oder
ein Live-Server im Internet: LIVE oder die gewünschte Ergebnisliste wählen,
Bedienelemente ausblenden, **F11** für Vollbild und so weit zoomen, dass die
Schrift aus dem weitesten Abstand lesbar ist.

<img src="images/ergebnisanzeige-reduziert.png" alt="Ergebnisanzeige mit ausgeblendeten Bedienelementen auf einem Großbildschirm: Veranstaltung, LIVE-Zeile und die Tabelle eines Skispringens über die ganze Breite, oben rechts nur das Symbol zum Einblenden und das Verbindungssymbol" width="800">

*Bedienelemente ausgeblendet, auf einem 65-Zoll-Fernseher mit 4K: Windows-Skalierung
300 % und Zoom 150 %, lesbar bis etwa 3 m.*

### Ansicht „Startliste"

Hier steht die Startliste, die der Veranstalter importiert hat. Weil eine
Veranstaltung leicht 2 000 Teilnehmer in mehreren Dutzend Klassen hat, zeigt
die Ansicht **eine Klasse auf einmal**:

```text
Startliste   [ ← ]  Klasse [ Schüler U12 m ▾ ]  [ → ]  Klasse 1 von 46   Suchen [ StNr, Name oder Verein ]

Startzeit   StNr   Name, Vorname       Verein
10:00:00       1   ALBRECHT Albert     ATSV Geb. Gelobtland
10:00:15       2   BAUER Anna          Blau Weiß Zwenkau
```

Blättern Sie mit **←** und **→** oder wählen Sie eine Klasse direkt aus der
Liste. An der ersten und letzten Klasse ist die jeweilige Pfeiltaste
abgeschaltet — es wird nicht im Kreis geblättert.

Wer nicht weiß, in welcher Klasse jemand startet, tippt Startnummer, Name oder
Verein in das Feld **Suchen**. Die Ansicht zeigt dann die Treffer aus allen
Klassen, jeweils mit ihrer Klasse; Groß- und Kleinschreibung und Akzente spielen
keine Rolle. Ein leeres Feld, eine gewählte Klasse oder ein Pfeil führen zurück
zur Klassenansicht. Das Feld erscheint nur, wenn die Startliste mehr als eine
Klasse hat.

Klassen und Teilnehmer stehen **genau in der Reihenfolge der Startliste**. Es
wird nichts umsortiert, weder alphabetisch noch nach Startnummer. Eine Spalte,
zu der es keine Daten gibt oder die der Veranstalter ausgeblendet hat,
erscheint nicht. Solange keine Startliste importiert ist, steht dort **Keine
Startliste verfügbar**. Eine neu importierte Startliste erscheint von selbst,
ohne die Seite neu zu laden.

### Biathlon: Wann erscheinen Schießergebnisse?

Schießergebnisse erscheinen in der Spalte **Schießen** mit dem Zieleinlauf.
WinLaufen überträgt Daten an Sprecher-Web nur, wenn ein neuer Zwischenstand
entsteht, also bei einem Ziel- oder Rundendurchlauf. Während der laufenden
Schießeinlage zeigt Sprecher-Web deshalb keine Schießergebnisse. Von der
Schießanlage übernimmt WinLaufen die Schießfehleranzahl je Runde, keine
Einzelschüsse. Ob ein Rundendurchlauf bereits die Schießfehler mitbringt, ist
noch nicht geprüft.

### Die Wettkampfzeit

Oben rechts steht eine Zeit, sofern WinLaufen eine liefert; WinSpringen liefert
keine, dort bleibt das Feld leer. Auf breiteren Bildschirmen steht sie mit der Beschriftung
„Wettkampfzeit (WinLaufen)“; auf dem Smartphone nennt sie die Tafel hinter dem
Statussymbol. Das ist die **Wettkampfzeit aus WinLaufen**, nicht die Uhr Ihres Geräts oder
eines anderen Rechners. Sprecher-Web zeigt den Wert, den WinLaufen liefert, und
erzeugt niemals eine eigene Uhr.

**Kommen keine neuen Zeitwerte aus WinLaufen mehr an, bleibt die Zeit stehen
und verschwindet nach wenigen Sekunden;** Bridge Control zeigt dann `--:--:--`.
Sie wird nicht künstlich weitergezählt. Ob WinLaufen eine Uhrzeit sendet, stellt der Zeitnehmer in
WinLaufen ein; die Ergebnisse kommen auch ohne Uhrzeit.

> ### Für Sprecher die wichtigste Anzeige überhaupt
>
> Läuft die Wettkampfzeit sichtbar weiter, dann kommen in genau diesem Moment
> aktuelle Daten von WinLaufen bis zu Ihrer Anzeige durch — über die gesamte
> Kette hinweg.
>
> Fehlt sie, liefert WinLaufen gerade keine Uhrzeit. Ob die
> Verbindung besteht, sagt das Statussymbol: Ein grüner Punkt heißt, die
> Ergebnisse kommen weiter an.

### Die Statusanzeige

Neben der Wettkampfzeit steht ein kleines Symbol. Es zeigt, ob Sprecher-Web mit
WinLaufen verbunden ist, und nimmt den Ergebnissen keinen Platz weg. Tippen Sie
es an, öffnet sich eine kleine Tafel mit dem Zustand in Worten, der Herkunft der
Wettkampfzeit und der Verbindung Ihres Geräts.

| Symbol | Wort in der Tafel | Was das für Sie heißt |
|---|---|---|
| grüner Punkt | **Daten aktuell** | Alles in Ordnung; die Wettkampfzeit läuft. |
| grüner Punkt, keine Wettkampfzeit | **Verbunden** | Die Ergebnisse kommen an, nur ohne Wettkampfzeit. |
| rotes Kreuz, rote Leiste „WinLaufen: Keine Verbindung“ | **Keine Verbindung** | Es kommen keine neuen Ergebnisse. Die letzten bleiben stehen. Sagen Sie dem Zeitnehmer Bescheid. |

Erscheint unter der Kopfzeile die **rote Leiste** „Keine Verbindung ·
Ergebnisse nicht aktuell, es wird neu verbunden“, erreicht Ihr Gerät die Ergebnisanzeige
gerade nicht, etwa wegen des WLANs. Die letzten Ergebnisse bleiben abgeblendet
lesbar, damit niemand sie für aktuell hält. Sie müssen nichts tun: Die Seite
verbindet sich von selbst wieder, ohne Neuladen.

---

## Für Zeitnehmer: Verbindung zu WinLaufen oder WinSpringen

<a id="winlaufen-freigeben"></a>

### Im Wettkampfprogramm freigeben

Sprecher-Web kann die Sprecher-PC-Schnittstelle **nicht selbst einschalten**.
Sie geben sie im Wettkampfprogramm frei, bei jedem Wettkampf. In WinLaufen und
WinSpringen ist der Weg derselbe:

1. Das Programm starten und den Wettkampf öffnen.
2. **Abwicklung → Sprecher-PC… → Verbinden** wählen.

   <img src="images/winlaufen-menue-sprecher-pc.png" alt="WinLaufen: Menü Abwicklung, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="500">
   <img src="images/winspringen-menue-sprecher-pc.png" alt="WinSpringen/NK: Menü Abwicklung mit Weiten- und Notenprotokoll, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="500">

3. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK**
   bestätigen.
4. Wie gewohnt in der Abwicklung arbeiten; von dort sendet das Programm die
   Ergebnisse:
   - **WinLaufen:** Abwicklungsfenster mit **Abwicklung → Zeitenprotokolle**
     (Strg+Z). Jede Zeitnahme sendet den Stand der Klasse.
   - **WinSpringen, Sprungwettkampf:** Jeder Sprung, den Sie im Weiten- und
     Notenprotokoll mit der Eingabetaste bestätigen, sendet den Stand des
     Durchgangs.
   - **WinSpringen, Laufwettkampf der Nordischen Kombination:** Jede Zielzeit
     sendet den Stand, wie bei WinLaufen.

Nicht gesendet werden Startlisten, auch die eines zweiten Durchgangs, und der
Aufruf einer Ergebnisliste. Das Löschen einer Zeit sendet ebenfalls nichts;
Sprecher-Web zeigt sie bis zum nächsten Stand der Klasse weiter, wie jeder
andere Empfänger.

Sprecher-Web verbindet sich nach wenigen Sekunden von selbst. Bridge Control
wechselt auf **Verbunden**, mit laufender Wettkampfzeit auf **Daten aktuell**.
WinSpringen sendet keine Uhrzeit; dort bleibt es bei **Verbunden**. Die
Ergebnisse erscheinen mit der nächsten Zeitnahme oder dem nächsten bestätigten
Sprung. Solange Schritt 2 fehlt, zeigt Bridge Control **Keine Verbindung**; das
ist ein normaler Zustand und kein Fehler.

**Ein vorhandener Sprecher-PC kann verbunden bleiben.** Das Programm beliefert
mehrere Empfänger gleichzeitig mit denselben Daten; Sprecher-Web nutzt dieselbe
Schnittstelle wie der originale Sprecher-PC. Bricht ein anderer Empfänger ab,
bekommt Sprecher-Web trotzdem alle Daten. Zum Beenden: **Abwicklung →
Sprecher-PC… → Trennen**; die Meldung „Verbindung zum Sprecher-PC wurde
getrennt.“ bestätigen.

Läuft Sprecher-Web auf einem anderen Rechner als das Wettkampfprogramm, steht
in Bridge Control die Adresse dieses Rechners
([Wo läuft WinLaufen?](#wo-läuft-winlaufen)).

Nachlesen im [Handbuch von WinLaufen](referenz/Handbuch%20WinLaufen%2021.0.pdf) (Version 21.0):
Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“, Seite 42–44, und Kapitel 4.3.4, Seite 60.

*Bildschirmfotos: WinLaufen und WinSpringen/NK (Demoversion), © Hersteller ([www.winlaufen.de](http://www.winlaufen.de)); Testdateien mit erfundenen Namen.*

### Uhrquelle in WinLaufen

Dieser Abschnitt gilt nur für WinLaufen. WinSpringen sendet keine Uhrzeit, und
dort ist nichts einzustellen.

WinLaufen überträgt die Uhrzeit nur „ggf.“ (Handbuch Kap. 3.7.6, S. 43). Welche
Uhr gilt, steht unter **Optionen → Setup → Abwicklung** (Handbuch S. 55 und 74):

- **„PC-Zeit einblenden“:** WinLaufen sendet jede Sekunde die Uhrzeit. Im
  Abwicklungsfenster steht rechts oben ein dunkelblaues Uhrfeld.
- **„Uhrzeit vom Zeitmessgerät einblenden“** (hellblaues Uhrfeld): Ohne ein
  Zeitmessgerät, das eine Uhrzeit liefert, sendet WinLaufen keine Uhrzeit, nur
  die Ergebnisse. Liefert ein Gerät die Uhrzeit, sendet WinLaufen sie in einer
  verkürzten Form; Sprecher-Web zeigt sie nicht als Wettkampfzeit.

Für eine laufende Wettkampfzeit in Sprecher-Web „PC-Zeit einblenden“ wählen,
aber nur, wenn kein Zeitmessgerät die Uhrzeit liefert: Die Einstellung ändert
auch die Uhr, die Sie in der Abwicklung sehen (Handbuch S. 74). Mit
Zeitmessgerät entscheiden Sie, ob Sie umstellen; ohne Uhrzeit fehlt in
Sprecher-Web nur die Wettkampfzeit. Wurde WinLaufen mit der
Zeitmessgeräte-Uhr gestartet oder ist ein Zeitmessgerät eingetragen, kam nach
dem Umschalten auf „PC-Zeit einblenden“ im Test keine Uhrzeit. Stellen Sie die
Uhrquelle deshalb bei der Wettkampfvorbereitung ein; WinLaufen übernimmt sie
mit dem nächsten Start. Prüfen Sie vor Wettkampfbeginn in der
Ergebnisanzeige, ob die Wettkampfzeit läuft.

Ohne Uhrzeit zeigt Bridge Control **Verbunden** statt **Daten aktuell**; die
Ergebnisse kommen trotzdem an, nur die Wettkampfzeit bleibt leer (`--:--:--`).

### Der Zustand in Bridge Control

Bridge Control öffnen Sie am Rechner mit Sprecher-Web über das Startmenü:
**Sprecher-Web – Bridge Control öffnen**, von einem anderen Gerät wie unter
[Bridge Control öffnen](#bridge-control-öffnen-und-anmelden) beschrieben.
Ansehen geht ohne Anmeldung. Den Zustand der Verbindung zeigt die Kopfzeile,
die beim Blättern stehen bleibt; ausführlich steht er im Abschnitt
**WinLaufen**:

| Zustand | Bedeutung |
|---|---|
| **Daten aktuell** | Verbunden, und WinLaufen liefert laufend die Wettkampfzeit. |
| **Verbunden** | Verbunden; das Programm liefert keine Uhrzeit, bei WinSpringen immer. Die Ergebnisse kommen trotzdem. |
| **Keine Verbindung** | Sprecher-Web erreicht das Programm nicht, zum Beispiel weil dort **Verbinden** nicht gewählt ist. |
| **WinLaufen noch nicht konfiguriert** | „Auf einem anderen Computer“ ist gewählt, aber keine Adresse eingetragen. |

Darunter steht in einer Zeile, warum, etwa „Verbindung abgelehnt – ist in
WinLaufen die Sprecher-PC-Verbindung aktiviert?“ oder „Rechner nicht gefunden“,
dazu wann zuletzt Daten kamen und wie oft neu verbunden wurde. Kommen Daten,
die Sprecher-Web nicht versteht, steht darunter „Ungültige Daten in der letzten
Minute“ mit ihrer Anzahl; der Zustand bleibt unverändert. Ist der Zustand
„Keine Verbindung“ oder fehlt die Wettkampfzeit, nennt ein Hinweis die Schritte
in WinLaufen.

Die Zeile „Protokoll: Aktuell“ ist der Normalfall. Steht dort „Legacy“,
empfiehlt Bridge Control ein Update von WinLaufen; die Ergebnisse kommen
trotzdem an ([Einzelheiten](INSTALLATION.md#protokollanzeige-in-bridge-control)).

Erreicht die Seite Sprecher-Web selbst nicht mehr, etwa weil der Rechner
ausgeschaltet oder das Netz dorthin unterbrochen ist, erscheint nach wenigen
Sekunden oben der Hinweis **„Keine Verbindung zur Bridge seit HH:MM:SS“**. Die
Uhrzeit ist die des letzten erfolgreichen Abrufs. Alle Zustände stehen dann auf
„Unbekannt – Bridge nicht erreichbar“, nicht auf dem zuletzt gesehenen Wert.
Sobald Sprecher-Web wieder antwortet, verschwindet der Hinweis von selbst.

---

## Für Veranstalter: Startliste, Anzeige und Bereitstellung

### Bridge Control öffnen und anmelden

**Windows:** Bridge Control ist für die Bedienung am Rechner mit Sprecher-Web
gedacht: Startmenü → **Sprecher-Web – Bridge Control öffnen**, oder im Browser
`http://localhost:44442/`. Mehr braucht es im Normalfall nicht. Von einem
anderen Gerät im Netzwerk geht es auch: dieselbe Adresse wie oben in Bridge
Control unter „Für andere Geräte im Netzwerk“, aber mit `:44442` statt
`:44440`, zum Beispiel `http://192.168.1.30:44442/`. Die Firewall-Regeln des
Setups lassen das in den Netzwerkprofilen „Privat“ und „Domäne“ zu, nicht in
„Öffentlich“ ([Windows-Firewall](INSTALLATION.md#73-windows-defender-firewall)).

**Linux, auch ohne Bildschirm:** Bedient wird im Browser eines anderen
Rechners, mit `http://<Adresse des Linux-Rechners>:44442/`, sofern Netzwerk und
Firewall TCP 44442 zulassen. Die Adresse nennen die Abschlussmeldung des
Installers und `winlaufen-web --status`. Mit SSH-Zugang zum Linux-Rechner geht
es auch über einen Tunnel: [Bridge Control über SSH](INSTALLATION.md#74-bridge-control-über-einen-ssh-tunnel).

Bridge Control gehört nicht ins öffentliche Internet: Es läuft über `http`, und
ansehen kann es jeder, der den Port erreicht. Die Ergebnisanzeige ist davon
unabhängig.

Bridge Control darf auf mehreren Rechnern zugleich offen sein, auch mit
demselben Konto. Fällt ein Rechner aus, öffnen Sie Bridge Control an einem
anderen und machen sofort weiter; abmelden oder freigeben müssen Sie nichts.
Was an einer Stelle gespeichert wird, erscheint auf allen offenen Seiten nach
etwa einer Sekunde. Haben Sie im selben Abschnitt gerade etwas eingegeben und
noch nicht gespeichert, bleibt Ihre Eingabe stehen, und der Abschnitt meldet
„Inzwischen an anderer Stelle gespeichert“. Dann haben Sie die Wahl:
„Gespeicherten Stand zeigen“ übernimmt den neueren Stand, „Speichern“ ersetzt
ihn durch Ihre Eingabe.

Die Seite folgt dem Ablauf. Nummeriert steht, was Sie für einen Wettkampf in
dieser Reihenfolge tun, und bei jedem Schritt ein Satz, warum:

1. **WinLaufen verbinden**: Ohne diese Verbindung kommen keine Ergebnisse an.
   Steht dort „Daten aktuell“, ist alles bereit.
2. **Neuer Wettkampf …**: nur, wenn vorher ein anderer Wettkampf lief.
3. **Startliste oder Wettkampfdatei importieren**: damit Sprecher und
   Zuschauer vor dem Start sehen, wer wann startet. Die Wettkampfdatei bringt
   auch Titel, Ort und Datum mit.
4. **Startzeiten der Heats freigeben**: nur bei Wettkämpfen mit Heats; ohne
   Heats entfällt der Schritt, und die Nummern rücken auf.
5. **Veranstaltung prüfen**: zeigt, was jetzt über der Ergebnisanzeige steht.
6. **Darstellung prüfen**: welche Spalten die Zuschauer sehen.
7. **Live-Ergebnisse weitergeben**: Adresse oder QR-Code.

Unter **Bei Bedarf** stehen die **weitere Übertragung** und die **Wartung** mit
Passwort und Hinweisen zum Aktualisieren. Auf einem breiten Bildschirm steht
alles nebeneinander, ohne Scrollen; schmal untereinander in dieser
Reihenfolge. Jeder Abschnitt hat sein eigenes **Speichern** und speichert nur
diesen Abschnitt. Haben Sie etwas geändert, steht dort **Nicht gespeichert**,
bis Sie speichern.

Ansehen können Sie Bridge Control ohne Anmeldung. **Zum Speichern fragt der
Browser einmal nach Benutzer und Passwort:** Benutzer `admin` und das Passwort,
das bei der Installation angezeigt wurde. Vergessen oder ändern:
[Pflege der Anwendung](#passwort).

### Wo läuft WinLaufen?

Im Abschnitt **WinLaufen** lautet die Frage: **Wo läuft WinLaufen?**

* **Auf diesem Computer** — Sprecher-Web ist auf dem WinLaufen-PC installiert.
  Es ist nichts weiter einzutragen.
* **Auf einem anderen Computer** — dann erscheint ein Feld für die Adresse.
  Tragen Sie dort die IPv4-Adresse oder den Rechnernamen ein, zum Beispiel
  `192.168.1.20` oder `WINLAUFEN-PC`. **Ohne** `http://` und **ohne** Port.
  Danach **Speichern**.

Für die Vorbereitung darf **Auf einem anderen Computer** mit leerer Adresse
gespeichert werden. Bridge Control zeigt dann **WinLaufen noch nicht
konfiguriert**, und Sprecher-Web versucht keine Verbindung. Startliste und
Anzeige lassen sich trotzdem einrichten. Die Adresse ergänzen Sie, sobald der
WinLaufen-PC im Netzwerk am Wettkampfort ist.

### Startliste importieren

Eine Startliste ist freiwillig; LIVE und Ergebnisse kommen auch ohne sie. Sie
lässt sich bisher nur aus WinLaufen importieren. Für WinSpringen gibt es noch
keinen Import; die Ansicht **Startliste** bleibt dann leer.

Für WinLaufen haben Sie zwei Wege:

- **Die Wettkampfdatei** von WinLaufen (`.wtk`, die Datei, die Sie in
  WinLaufen öffnen und speichern). Sprecher-Web liest daraus die Teilnehmer mit
  Startnummer, berechnet Klasse, Startzeit und Strecke wie WinLaufen, auch die
  Startzeiten eines Jagdstarts, und übernimmt die Ausschreibungsdaten
  (Titel, Ort, Datum, Kampfgericht und mehr). Titel, Ort und Datum zeigt die
  Ergebnisanzeige dann oben über den Reitern, so wie Sie sie in WinLaufen unter
  „Ausschreibungsdaten editieren“ für die Ergebnisliste (sonst die Startliste)
  eingetragen haben; in Bridge Control können Sie sie überschreiben
  ([Öffentliche Darstellung](#öffentliche-darstellung)). Speichern Sie die Datei in WinLaufen, bevor Sie sie importieren.
- **Den Startlisten-Export** aus WinLaufen, als **XLSX**, **CSV** oder **TXT**:
  **Optionen → Exportieren**, im Dialog „Teilnehmer exportieren“ die Auswahl
  **aus Startliste/Startboxenliste**. Den Export „aus Startliste für
  Livetiming“ lehnt Sprecher-Web ab; der Export „aus Meldeliste“ hat keine
  Startzeiten.

So importieren Sie:

1. **Die Wettkampfdatei in WinLaufen speichern** oder **die Startliste
   exportieren**, als **XLSX**, **CSV** oder **TXT**. Am
   sichersten ist **XLSX**. Eine CSV-Datei aus WinLaufen genügt für deutsche und
   westeuropäische Namen wie Søren oder Lefèvre. Für tschechische, polnische und
   andere mitteleuropäische Namen nehmen Sie XLSX. Erscheinen Namen nach dem
   Import falsch, exportieren Sie als XLSX und importieren Sie neu. Das alte
   Format `.xls` wird abgelehnt — exportieren Sie dann neu als XLSX. Der Startlisten-Export einer
   Staffel wird ebenso angenommen; jede Mannschaft zählt als ein Teilnehmer.
   Beim Jagdstart zeigen Sie vor dem Export in WinLaufen einmal die Startliste
   an (**Listen → Startliste**); sonst fehlen im Export die Startzeiten.
   Starten Teilnehmer nach Mitternacht, importieren Sie die Wettkampfdatei: Der
   Export kürzt Startzeiten nach Mitternacht, und Sprecher-Web lehnt ihn dann ab.
   Beim Techniksprint, bei Alpinen Fahrformen und beim Target Sprint
   übernimmt Sprecher-Web die Startzeiten aller Heats, aus dem Export wie aus
   der Wettkampfdatei. Weil WinLaufen auch ungenutzte Heats mit Startzeiten
   füllt, erscheinen die Teilnehmer sofort, die Startzeiten aber erst, wenn Sie
   die Heats freigeben (siehe unten).
2. In Bridge Control ist das Schritt **Startliste oder Wettkampfdatei importieren**.
3. **Datei auswählen** und **Startliste importieren** anklicken.
4. Bei Erfolg erscheint „Startliste erfolgreich importiert“ mit Teilnehmerzahl,
   Klassenzahl und Generation. Darüber steht der neue Bestand in einer Zeile:
   Datei, Quelle, Teilnehmer und Klassen. Solange nichts importiert wurde,
   steht dort **Keine Startliste importiert**.

Vier Dinge sind wichtig:

- **Jeder Import ersetzt die bisherige Startliste vollständig**, ob Export oder
  Wettkampfdatei. Es wird nichts ergänzt und nichts zusammengeführt. Wer in der
  neuen Datei fehlt, ist danach nicht mehr vorhanden. Das ist beabsichtigt:
  Ab-, Nach- und Ummeldungen und Korrekturen in WinLaufen kommen so genau an.
  Nur die **Ausschreibungsdaten** der zuletzt importierten Wettkampfdatei
  bleiben erhalten, wenn Sie danach einen Export importieren.
- **Prüfen Sie nach dem Import die Änderungen.** Bridge Control zeigt unter
  **Änderungen gegenüber der vorigen Startliste**, wer neu ist, wer entfallen
  ist und welche Angaben sich geändert haben. Werden Startzeiten leer, die vorher
  gesetzt waren, warnt Bridge Control. Das passiert beim Jagdstart, wenn der
  Export vor dem Anzeigen der Startliste gemacht wurde: Startliste in WinLaufen
  anzeigen und neu exportieren, oder die Wettkampfdatei importieren.
- **Die Generation zählt nur Ihre Importe.** Sie erhöht sich bei jedem
  erfolgreichen Import um genau eins, auch wenn Sie dieselbe Datei erneut
  importieren. Sie sagt nichts darüber aus, ob ein neuer Wettkampf begonnen
  hat.
- **Ein abgelehnter Import ändert nichts.** Meldet Sprecher-Web einen Fehler,
  gilt weiterhin die zuletzt erfolgreich importierte Startliste.

**Heats freigeben** (Techniksprint, Alpine Fahrformen, Target Sprint): Im
Schritt **Startzeiten der Heats freigeben** haken Sie die Heats an, die stattfinden, und
klicken **Freigabe speichern**. Erst dann sehen Zuschauer, Sprecher und
angeschlossene Grafiken deren Startzeiten. Ein Heat mit Ergebnissen oder mit in
WinLaufen erfassten Startzeiten ist von selbst freigegeben. Die Freigabe bleibt
beim Import eines neuen Exports. Eine neue Wettkampfdatei und **Neuer
Wettkampf** setzen sie zurück; Heats mit Ergebnissen gibt Sprecher-Web danach
wieder frei, Ihre Häkchen setzen Sie neu. Haben Sie in WinLaufen
Startzeiten geändert, importieren Sie neu.

Teilnehmer, für die WinLaufen keine Klasse findet (etwa ohne Geschlecht oder
mit einem Jahrgang außerhalb aller Klassen), übernimmt Sprecher-Web aus der
Wettkampfdatei nicht; die Meldung nach dem Import nennt ihre Zahl. Ordnen Sie
sie in WinLaufen einer Klasse zu und importieren Sie neu.

Die Startliste bleibt gespeichert, auch nach einem Neustart des Rechners, bis
Sie eine neue importieren. Sie erscheint automatisch in der Ergebnisanzeige,
ohne erneuten Import.

### Öffentliche Darstellung

Im Abschnitt **Öffentliche Darstellung** legen Sie fest, welche Spalten die
Zuschauer sehen: Verein, Verband, Nation, Schießen sowie
WinLaufen-Nachrichten. Nach **Speichern** wirken Änderungen sofort in allen
Browsern.

Im Schritt **Veranstaltung prüfen** stehen **Titel**,
**Ort** und **Datum**, die die Ergebnisanzeige über den Reitern zeigt. Er hat
sein eigenes **Speichern**:

- Haben Sie eine Wettkampfdatei importiert, stehen ihre Werte grau in den
  Feldern und darunter mit dem Dateinamen. Lassen Sie ein Feld leer, gilt der
  Wert aus der Datei.
- Ein Eintrag hier geht vor, etwa wenn der Titel in WinLaufen fehlt oder für
  die Zuschauer anders lauten soll. Ohne Wettkampfdatei tragen Sie die Werte
  einfach selbst ein.
- Darüber steht, was jetzt über der Ergebnisanzeige steht. Die Werte der
  Wettkampfdatei gelten sofort nach dem Import, ohne weiteren Knopf.
- **Eigene Einträge entfernen** erscheint, wenn Sie etwas eingetragen haben und
  eine Wettkampfdatei importiert ist. Es leert die Felder; nach **Speichern**
  gelten wieder die Werte aus der Datei.
- Eine neu importierte Wettkampfdatei und **Neuer Wettkampf** löschen Ihre
  Einträge; danach gelten die Werte der Datei. So steht kein Titel des vorigen
  Wettkampfs über dem nächsten. Korrigieren Sie Titel, Ort oder Datum deshalb
  am besten in WinLaufen unter „Ausschreibungsdaten editieren“. Ein
  Startlisten-Export (XLSX, CSV, TXT) enthält keine Veranstaltung und lässt
  Ihre Einträge stehen.

### Ergebnisse bereitstellen

Im letzten Schritt von Bridge Control, **Live-Ergebnisse weitergeben**, stehen
die Adressen zum Weitergeben. Dieselbe Adresse gilt für Sprecher, Trainer, Sportler
und Zuschauer:

- **Für andere Geräte im Netzwerk**, zum Beispiel `http://192.168.1.30:44440/`:
  Diese Adresse geben Sie weiter. Hat der Rechner mehrere Netzwerkverbindungen,
  steht der Name der Verbindung dabei, etwa „WLAN“ oder „Ethernet“.
- **Im Internet**, wenn zusätzlich ein Server im Internet beliefert wird.
- **Nur auf diesem Computer**: `http://localhost:44440/`.

<img src="images/bridge-control-ergebnisadressen.png" alt="Bridge Control: Live-Ergebnisse weitergeben mit der Adresse für andere Geräte im Netzwerk (unkenntlich gemacht), den Schaltflächen Kopieren und QR-Code und darunter http://localhost:44440/" width="443">

Je Adresse für andere Geräte gibt es zwei Schaltflächen:

- **Kopieren** übernimmt die Adresse, etwa für eine Nachricht an die Trainer.
- **QR-Code** zeigt sie als QR-Code. Dort können Sie ihn **als Bild speichern**
  oder **drucken**; der Ausdruck zeigt den QR-Code mit der Adresse darunter, als
  Aushang am Zielbereich. Der QR-Code entsteht auf Ihrem Rechner, ohne Internet.

Die Adresse kann sich mit dem Netzwerk ändern. Drucken Sie den Aushang deshalb
nach dem Aufbau am Wettkampfort und prüfen Sie mit einem Smartphone im WLAN, ob
die Seite erreichbar ist.

Erkennt Sprecher-Web ein Problem, steht es direkt unter den Adressen:

- **Keine Netzwerkverbindung:** Die Ergebnisse sind nur auf diesem Computer
  sichtbar. Verbinden Sie den Rechner mit dem Netzwerk.
- **Ergebnisanzeige nicht verbunden:** Die Adressen zeigen gerade keine
  aktuellen Ergebnisse.

Nicht erkennen kann Sprecher-Web ein WLAN, das die Geräte voneinander trennt,
wie es manche Gäste-WLANs tun. Dann erreichen Smartphones die Ergebnisse nicht,
obwohl die Adresse stimmt. Nehmen Sie in diesem Fall ein anderes WLAN.

**Zusätzlich im Internet:** Ein für den Wettkampftag gemieteter Server kann die
Ergebnisse auch Zuschauern außerhalb des Veranstaltungsnetzes zeigen. Das
erfordert Netzwerkkenntnisse; die Einrichtung steht in der
[Cloud-Kurzanleitung](QUICKSTART_CLOUD.md). In Bridge Control gehört dazu der
Abschnitt **Weitere Übertragung**; im Normalfall bleibt er leer.

**Wettkampf im Ausland:** In Deutschland ist für die Zeitzone nichts zu tun.
Findet der Wettkampf in einer anderen Zeitzone statt, tragen Sie sie in Bridge
Control unter **Wettkampf-Zeitzone ändern** ein, etwa `America/New_York`
([Einzelheiten](INSTALLATION.md#wettkampf-zeitzone)).

### Was öffentlich lesbar ist

Wo Sie Sprecher-Web betreiben und welche Daten Sie damit veröffentlichen,
entscheiden Sie als Veranstalter. Dafür ist wichtig:

* **Die Ergebnisanzeige ist für alle im Netzwerk ohne Anmeldung lesbar**, auch
  die vollständige importierte Startliste mit Namen, Jahrgang und Verein,
  aus einer Wettkampfdatei auch die Ausschreibungsdaten mit den Namen aus
  Kampfgericht und Jury. Das
  gilt in jedem Netzwerk, mit dem der Rechner verbunden ist, auch in einem
  fremden WLAN; während des Wettkampfs gehört der Rechner deshalb nur ins Netz
  der Veranstaltung.
  Ausgeblendete Spalten sind nur in der Anzeige verborgen; abrufbar bleiben
  die Daten trotzdem. Importieren Sie deshalb nur Daten, die veröffentlicht
  werden dürfen.
* **Bridge Control kann jeder im Netzwerk ansehen; speichern nur, wer das
  Passwort kennt.** Das Passwort geht unverschlüsselt durch das Netzwerk.
  Machen Sie Bridge Control deshalb nicht aus dem Internet erreichbar.
* **Mit einem Server im Internet** sind auch dort alle Teilnehmerdaten
  öffentlich, und die Übertragung dorthin ist im einfachen Betrieb
  unverschlüsselt. Was das bedeutet, steht in der
  [Cloud-Kurzanleitung](QUICKSTART_CLOUD.md#was-sie-wissen-sollten).

Die technischen Einzelheiten stehen in den
[Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen).

---

## Ablauf am Wettkampftag

Sprecher-Web ist einmal installiert ([Kurzanleitung](KURZANLEITUNG.md), Teil 1).
Bei jedem Wettkampf sind es dann nur noch wenige Handgriffe.

### Wettkampfvorbereitung

- [ ] Wettkampf im Programm einrichten, Teilnehmer erfassen und Startlisten vorbereiten
- [ ] Nur WinLaufen, wenn Sie eine Startliste zeigen wollen: Wettkampfdatei
      speichern oder die Startliste exportieren („aus Startliste/Startboxenliste“),
      am besten als XLSX
- [ ] Nur WinLaufen, wenn Sie eine Wettkampfzeit wollen: Uhrquelle festlegen,
      „PC-Zeit einblenden“ nur, wenn kein Zeitmessgerät die Uhrzeit liefert
      ([Uhrquelle](#uhrquelle-in-winlaufen))
- [ ] Passwort für Bridge Control bereithalten

### Rechtzeitig vor Wettkampfbeginn

- [ ] Rechner und Netzwerk aufbauen und einschalten; Sprecher-Web startet von selbst
- [ ] WinLaufen oder WinSpringen starten, Wettkampf öffnen, **Abwicklung → Sprecher-PC… → Verbinden**
- [ ] Läuft Sprecher-Web auf einem eigenen Rechner: Adresse des Zeitnahme-PCs
      prüfen und bei Bedarf in Bridge Control eintragen
- [ ] Bridge Control zeigt **Verbunden** oder **Daten aktuell**
- [ ] Lief vorher ein anderer Wettkampf: **Neuer Wettkampf …** in Bridge Control
      ([Mehrere Wettkämpfe](#mehrere-wettkämpfe-nacheinander))
- [ ] Nur WinLaufen: Startliste importieren, falls sie neu ist
- [ ] Öffentliche Darstellung prüfen
- [ ] In Bridge Control die Adresse für andere Geräte als QR-Code drucken und aushängen
- [ ] Funktion prüfen: Ergebnisanzeige auf einem Smartphone im WLAN öffnen;
      bei WinLaufen mit „PC-Zeit einblenden“ läuft die Wettkampfzeit

### Während des Wettkampfs

Die Ergebnisse erscheinen mit jeder Zeitnahme in WinLaufen und jedem
bestätigten Sprung in WinSpringen. Bei WinLaufen ist die laufende
Wettkampfzeit die Kontrollanzeige; steht sie still, prüfen Sie WinLaufen. Ohne
Wettkampfzeit zeigt der grüne Punkt der Statusanzeige, dass die Verbindung
steht. Anzeigeeinstellungen können Sie jederzeit ändern; sie wirken sofort.
Nach Störungen im Netzwerk verbindet sich Sprecher-Web von selbst wieder.

### Mehrere Wettkämpfe nacheinander

Öffnen Sie im Programm einen anderen Wettkampf, meldet das Programm das nicht.
Sprecher-Web erkennt den Wechsel deshalb nicht selbst: Klassen, Wettkampfart
und Auswertungsart ändern sich auch im laufenden Wettkampf, etwa bei einer
Nachmeldung. Die Ergebnisse kommen mit den Zeitnahmen oder Sprüngen des neuen
Wettkampfs; bis dahin zeigt die Ergebnisanzeige noch den vorigen, wie der
Sprecher-PC.

Typische Fälle für **Neuer Wettkampf …**:

- **WinLaufen:** der nächste Wettkampf des Tages, also eine andere
  Wettkampfdatei. Prolog und Heats eines Sprints sind ein Wettkampf.
- **WinSpringen:** das nächste Springen des Tages, auch mit denselben Klassen.
- **Nordische Kombination:** nach dem Sprung der Laufwettkampf. Sprung und Lauf
  sind in WinSpringen eigene Wettkämpfe mit eigenen Startnummern;
  Sprecher-Web verbindet sie nicht.

Ohne **Neuer Wettkampf …** geschieht Folgendes:

- **Andere Klassen als im vorigen Wettkampf:** Die erste Zeitnahme oder der
  erste Sprung ersetzt alle bisherigen Ergebnisse.
- **Dieselben Klassen**, etwa zwei Springen derselben Klassen: Jede Klasse wird
  erst mit ihrem ersten neuen Ergebnis ersetzt; bis dahin zeigt sie noch den
  vorigen Wettkampf. Der Sprecher-PC zeigt dasselbe.
- Die Startliste des vorigen Wettkampfs bleibt stehen. Bei WinLaufen
  importieren Sie die neue ([Startliste importieren](#startliste-importieren)).

Einen neuen Wettkampf beginnt Sprecher-Web nur mit **Neuer Wettkampf …** in
Bridge Control. So trennen Sie die Wettkämpfe sauber:

1. Im Programm den neuen Wettkampf öffnen.
2. In Bridge Control **Neuer Wettkampf …** anklicken und anmelden, falls der
   Browser fragt. Die Rückfrage erscheint im selben Abschnitt; **Abbrechen**
   schließt sie, ohne etwas zu ändern.
3. Optional, nur bei WinLaufen: die Startliste des neuen Wettkampfs auswählen.
4. **Neuen Wettkampf beginnen** anklicken.

Ergebnisse, aktueller Einlauf, WinLaufen-Nachricht und Startliste des
bisherigen Wettkampfs verschwinden dann auf allen Live-Servern, auch auf einem
Server im Internet. Einstellungen, Passwort und Verbindungen bleiben. Die
Ergebnisse erscheinen wieder mit der ersten Zeitnahme. Ist eine ausgewählte
Datei keine gültige Startliste, ändert sich nichts.

### Nach dem Wettkampf

- [ ] Im Programm **Abwicklung → Sprecher-PC… → Trennen**
- [ ] Falls ein gemieteter Server im Internet lief: beim Anbieter löschen.
      Abschalten allein beendet die Kosten je nach Anbieter nicht
      ([Cloud-Kurzanleitung](QUICKSTART_CLOUD.md))
- [ ] Rechner herunterfahren und Technik abbauen

Sprecher-Web bleibt installiert und startet beim nächsten Wettkampf mit dem
Rechner. Einstellungen und Startliste bleiben gespeichert.

---

## Hilfe bei Störungen

Zwei Anzeigen sind zu unterscheiden: Der **rote Hinweis** auf der
Ergebnisanzeige betrifft nur das Gerät, auf dem er erscheint. Die
**Statusanzeige** betrifft die Verbindung zu WinLaufen. Beides kann unabhängig
voneinander in Ordnung oder gestört sein.

### Störungstabelle

| Anzeige | Bedeutung | Wahrscheinliche Ursache | Was tun |
|---|---|---|---|
| **Daten aktuell** | Verbunden, und WinLaufen liefert laufend die Wettkampfzeit. | – | Nichts. Normalbetrieb. |
| **Verbunden**, Wettkampfzeit `--:--:--` (Ergebnisanzeige: keine Zeit) | Verbunden, aber das Programm liefert keine Wettkampfzeit. Ergebnisse kommen trotzdem an. | WinSpringen sendet nie eine Uhrzeit. In WinLaufen ist nicht „PC-Zeit einblenden“ gewählt, oder die Uhrquelle wurde während der Verbindung umgestellt. | Nichts nötig. Zur Wettkampfzeit siehe [Uhrquelle](#uhrquelle-in-winlaufen). |
| **Keine aktuellen Daten** | Nur mit einer Version bis 0.5.0: seit über 4 Sekunden keine Wettkampfzeit aus WinLaufen. | ältere Version von Sprecher-Web | Sprecher-Web [aktualisieren](#aktualisieren). |
| **Keine Verbindung** | Sprecher-Web erreicht WinLaufen nicht. | In WinLaufen ist **Abwicklung → Sprecher-PC… → Verbinden** nicht aktiv; die eingetragene Adresse des WinLaufen-PCs stimmt nicht; eine Firewall am WinLaufen-PC sperrt die Verbindung; das Netz zum WinLaufen-PC ist unterbrochen (erkannt nach etwa 15 Sekunden); Sprecher-Web läuft nicht. | In Bridge Control den Grund unter dem Zustand lesen, etwa „Verbindung abgelehnt“ oder „Rechner nicht gefunden“. Danach in WinLaufen **Verbinden** wählen oder die Adresse korrigieren. |
| **WinLaufen noch nicht konfiguriert** (nur Bridge Control) | Es ist keine WinLaufen-Adresse eingetragen; Sprecher-Web versucht keine Verbindung. | „Auf einem anderen Computer“ gewählt, Adresse leer. | Adresse des WinLaufen-PCs eintragen und speichern. |
| **Rote Leiste** „Keine Verbindung · Ergebnisse nicht aktuell“ (nur Ergebnisanzeige) | Dieses Gerät erreicht die Ergebnisanzeige nicht. | WLAN oder Netz des Geräts; der Rechner mit Sprecher-Web startet neu. | Nichts; die Seite verbindet selbst neu. Dauert es an, das Netz dieses Geräts prüfen. |

Bei „Keine Verbindung“ bleiben die letzten Ergebnisse sichtbar stehen; Bridge
Control zeigt als Wettkampfzeit `--:--:--`, die Ergebnisanzeige keine Zeit. In der Ergebnisanzeige stehen die Wörter dieser
Tabelle in der Tafel hinter dem Statussymbol, bei einer Störung zusätzlich in
der roten Leiste.

### Was bei Ausfällen passiert

Sprecher-Web ist darauf ausgelegt, dass niemand veraltete Daten für aktuell
hält und dass Sie nichts von Hand nachstarten müssen.

| Was ausfällt | Was Sie sehen | Was passiert |
|---|---|---|
| **Die Ergebnisanzeige (Live-Server) hält an oder startet neu** | rote Leiste, Daten abgeblendet, Wettkampfzeit steht | Der Browser verbindet automatisch neu und zeigt danach die aktuelle Wettkampfzeit. Kein Neuladen nötig. |
| **Der Rechner mit Sprecher-Web startet neu**, oder Sprecher-Web wird aktualisiert | nach wenigen Sekunden rote Leiste; danach fehlen die bisherigen Ergebnisse | Sobald der Rechner zurück ist, verbindet der Browser von selbst. Kein Neuladen nötig. Die Ergebnisse speichert Sprecher-Web nicht dauerhaft: Eine Klasse erscheint wieder, sobald WinLaufen ihren nächsten Ergebnisstand liefert, etwa mit der nächsten Zeitnahme in dieser Klasse. Startliste und Einstellungen bleiben erhalten. |
| **WinLaufen wird getrennt** | rotes Kreuz und Leiste „WinLaufen: Keine Verbindung“, keine Wettkampfzeit mehr | Ergebnisse bleiben sichtbar. Nach **Verbinden** in WinLaufen läuft alles von selbst weiter. |
| **Die Verbindung zu WinLaufen (Bridge) hält an oder startet neu** | rotes Kreuz und Leiste „WinLaufen: Keine Verbindung“, Wettkampfzeit steht, Ergebnisse bleiben sichtbar | Danach läuft die Wettkampfzeit wieder, sofern WinLaufen sie liefert. Die bisherigen Ergebnisse bleiben stehen, bis WinLaufen den nächsten Ergebnisstand liefert, denn WinLaufen sendet Ergebnisse nur, wenn sich etwas ändert. |
| **Der Browser wird geschlossen** | — | Nichts. Andere Browser und WinLaufen laufen unverändert weiter. |

### Weitere Beobachtungen

| Beobachtung | Wahrscheinliche Ursache und was tun |
|---|---|
| Bridge Control zeigt „Keine Verbindung zur Bridge seit …“ | Sprecher-Web läuft nicht oder sein Rechner ist nicht erreichbar. Rechner und Netzwerk prüfen; die Seite verbindet selbst wieder. Technische Prüfung: [Betriebszustand prüfen](INSTALLATION.md#betriebszustand-prüfen). |
| Ergebnisanzeige am Rechner selbst erreichbar, aus dem WLAN nicht | Gleiches Netzwerk? Steht in Bridge Control unter den Adressen ein Hinweis, folgen Sie ihm. Trennt das WLAN die Geräte voneinander, ein anderes WLAN nehmen. [Netzwerkhilfe](INSTALLATION.md#fehlerdiagnose). |
| Verbunden, aber keine Ergebnisse | Das Programm hat noch keinen Ergebnisstand gesendet. Erscheint mit dem ersten Zieleinlauf oder dem ersten bestätigten Sprung. |
| Ergebnisse des vorigen Wettkampfs stehen noch da | **Neuer Wettkampf …** in Bridge Control ([Mehrere Wettkämpfe](#mehrere-wettkämpfe-nacheinander)). |
| Wettkampfzeit steht still, Status „Daten aktuell“ | Sollte nicht auftreten. Ergebnisanzeige einmal neu laden und den Zustand melden. |
| Speichern fragt nach einem Passwort, das fehlt | Siehe [Passwort](#passwort). |
| Adresse eingetragen, Speichern schlägt fehl | Im Adressfeld steht nur die IPv4-Adresse oder der Rechnername, ohne `http://` und ohne Port. |
| Nach einem Update verhält sich eine offene Seite seltsam | Diese eine Seite einmal neu laden; sie führt noch das alte Skript aus. |
| Meldungen zu einem weiteren Live-Server unter **Weitere Übertragung** | Siehe [Cloud-Kurzanleitung](QUICKSTART_CLOUD.md#wenn-etwas-nicht-funktioniert) und [Weitere Übertragung](INSTALLATION.md#weitere-übertragung-in-bridge-control). |

### Rohdaten für die Fehlersuche aufzeichnen

Zeigt Sprecher-Web etwas, das Sie sich nicht erklären können, hilft eine
Aufzeichnung dessen, was WinLaufen gesendet hat. Damit lässt sich der Fall
nachträglich prüfen.

1. In Bridge Control unter **WinLaufen verbinden** den Punkt **Rohdaten
   aufzeichnen** aufklappen.
2. **Daten von WinLaufen unverändert aufzeichnen** ankreuzen und **Speichern**.
   Die Verbindung zu WinLaufen wird dabei kurz neu aufgebaut; die angezeigten
   Ergebnisse bleiben stehen.
3. Darunter steht, welche Datei gerade entsteht und in welchem Ordner.

Je Verbindung zu WinLaufen entsteht eine Datei mit einer zweiten, gleichnamigen
Datei für die Zeiten. Alle zusammen bleiben unter 1 GiB; dafür löscht
Sprecher-Web die ältesten. Ausschalten beendet die Aufzeichnung sofort.

Die Dateien enthalten die Teilnehmerdaten aus WinLaufen. Geben Sie sie nur
weiter, wenn das erlaubt ist, und löschen Sie sie, wenn sie nicht mehr gebraucht
werden. Wo der Ordner liegt, steht in
[Verzeichnisse](INSTALLATION.md#5-verzeichnisse). Öffnen können ihn nur
Administratoren: unter Windows im Explorer mit **Fortsetzen**, unter Linux mit
`sudo`.

---

## Pflege der Anwendung

### Aktualisieren

Unter Windows: Startmenü → **Sprecher-Web – aktualisieren**. Nach einer
Rückfrage lädt es die neue Version und startet den Setup-Assistenten.
Einstellungen, Passwort und Startliste bleiben erhalten. Aktualisieren Sie nicht
während eines Wettkampfs: Die Live-Anzeige ist dabei etwa eine Minute
unterbrochen. Vorher in WinLaufen oder WinSpringen **Abwicklung → Sprecher-PC…
→ Trennen**, danach wieder **Verbinden**. Offene Seiten danach einmal neu laden.

Unter Linux, und wenn zusätzlich ein Server im Internet läuft:
[Upgrade](INSTALLATION.md#3-upgrade).

Die installierte Version steht in der Statusleiste am unteren Rand von Bridge
Control und am Fuß der Ergebnisanzeige. Gibt es eine neuere Version, steht in der
Statusleiste **Neue Version verfügbar** mit der Nummer und **Jetzt
aktualisieren**. Der Dialog dazu nennt, was die Aktualisierung bedeutet, und den
Weg auf diesem Rechner; liefert WinLaufen gerade Daten, rät er, nach dem
Wettkampf zu aktualisieren. Unter Windows wählen Sie dort **Aktualisierung
starten** und melden sich an, wenn der Browser danach fragt. Dann fragt er:
„Diese Website versucht, Sprecher-Web zu öffnen.“ Wählen Sie **Öffnen**. Danach fragt Windows nach der Berechtigung, und ein Fenster zeigt
Fortschritt und Ergebnis. Die Statusleiste zeigt „Aktualisierung läuft …“, und
mit der neuen Version lädt Bridge Control sich selbst neu. Unter Linux nennt der
Dialog den Befehl zum Kopieren. Ohne Internet steht dort „Ohne Internet keine Prüfung
auf neue Versionen“; der Wettkampfbetrieb läuft davon unberührt. Unter der
Statusleiste nennt Bridge Control auch den Weg zum Aktualisieren und für ein
vergessenes Passwort, passend zum Rechner.

### Passwort

- **Vergessen oder neu setzen:** unter Windows Startmenü → **Sprecher-Web –
  Passwort ändern**; unter Linux siehe
  [Bridge Control: Anmeldung](INSTALLATION.md#bridge-control-anmeldung).
- **Bekanntes Passwort ändern:** in Bridge Control unten unter **Passwort
  ändern**, mit dem bisherigen und zweimal dem neuen Passwort.

### Deinstallieren

Unter Windows: **Einstellungen → Apps → Installierte Apps → Sprecher-Web →
Deinstallieren**. Die Frage, ob auch Einstellungen und Startliste entfernt
werden sollen, beantworten Sie mit **Nein**, wenn Sie Sprecher-Web später wieder
nutzen wollen. Unter Linux: [Deinstallation](INSTALLATION.md#9-deinstallation).

### Weiterführende Dokumentation

| Dokument | Inhalt |
|---|---|
| [Kurzanleitung](KURZANLEITUNG.md) | Installation und Inbetriebnahme Schritt für Schritt |
| [Cloud-Kurzanleitung](QUICKSTART_CLOUD.md) | Server im Internet Schritt für Schritt |
| [Installationsanleitung](INSTALLATION.md) | technische Referenz: Linux, Netzwerk und Firewall, Dienste, Konfiguration, Diagnose |
| [Schnittstelle (API)](API.md) | für Entwickler, die andere Systeme anbinden |
