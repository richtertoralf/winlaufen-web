# Sprecher-Web — Bedienerhandbuch

**Live-Ergebnisse aus WinLaufen**

Diese Anleitung richtet sich an Vereine und Veranstalter. Sie führt von der
Einrichtung bis zum Betrieb an einem Wettkampftag; die Installation ist verlinkt. Sie
brauchen dafür keine Programmierkenntnisse und müssen keine Architektur- oder
Entwicklerdokumente lesen.

Für Installation, Updates und technische Störungen verwenden Sie
[INSTALLATION.md](INSTALLATION.md). Alle Zielgruppen finden ihren Einstieg in der
[Dokumentationsübersicht](INDEX.md).

---

## Inhalt

1. [Was ist Sprecher-Web?](#1-was-ist-sprecher-web)
2. [Was Sie brauchen](#2-was-sie-brauchen)
3. [Welche Installation passt zu Ihnen?](#3-welche-installation-passt-zu-ihnen)
4. [Windows: All-in-One installieren](#4-windows-all-in-one-installieren)
5. [Linux: All-in-One oder Bridge only installieren](#5-linux-all-in-one-oder-bridge-only-installieren)
6. [WinLaufen verbinden](#6-winlaufen-verbinden)
7. [Bridge Control bedienen](#7-bridge-control-bedienen)
8. [Live-Ergebnisse im Browser](#8-live-ergebnisse-im-browser)
9. [Die angezeigte Wettkampfzeit](#9-die-angezeigte-wettkampfzeit)
10. [Statusanzeigen verstehen](#10-statusanzeigen-verstehen)
11. [Was bei Ausfällen passiert](#11-was-bei-ausfällen-passiert)
12. [Zusätzlicher Live-Server im Internet](#12-zusätzlicher-live-server-im-internet)
13. [Ablauf an einem Wettkampftag](#13-ablauf-an-einem-wettkampftag)
14. [Wenn etwas nicht funktioniert](#14-wenn-etwas-nicht-funktioniert)
15. [Was Sie beachten müssen](#15-was-sie-beachten-müssen)

---

## 1. Was ist Sprecher-Web?

WinLaufen kann seine Live-Ergebnisse über die eingebaute Funktion
**Sprecher-PC** an ein zweites Programm weitergeben. Genau dort setzt
Sprecher-Web an: Es liest diese Daten mit und zeigt sie zusätzlich in jedem
Browser an — auf Notebooks, Tablets und Smartphones.

```text
WinLaufen  ──►  Sprecher-Web  ──►  Browser der Zuschauer
```

Wichtig zum Verständnis:

* Sprecher-Web ist **keine** Web-Version von WinLaufen. WinLaufen bleibt Ihre
  Wettkampfsoftware und läuft unverändert weiter.
* Sprecher-Web liest **nur mit**. Es schreibt nichts nach WinLaufen zurück und
  kann Ihre Wettkampfdaten nicht verändern.
* Im Browser erscheint genau das, was WinLaufen über die Sprecher-PC-Funktion
  herausgibt — nicht mehr und nicht weniger.

Der Name lehnt sich an den WinLaufen-Begriff „Sprecher-PC" an. **Sprecher-PC**
meint immer die WinLaufen-Funktion, **Sprecher-Web** immer dieses Programm.

Sie bedienen zwei Oberflächen:

| Oberfläche | Wofür | Wer |
|---|---|---|
| **Bridge Control** | Einrichtung und Statuskontrolle | nur Sie als Veranstalter |
| **Live-Ergebnisse** | die Ergebnisanzeige | alle Zuschauer |

---

## 2. Was Sie brauchen

### Für den Normalfall (Windows)

* Windows 11
* WinLaufen (geprüft mit mehreren Versionen, zuletzt WinLaufen 21.0)
* ein Netzwerk (LAN oder WLAN), in dem die Zuschauergeräte den Windows-PC
  erreichen

### Für einen Linux-Rechner

WinLaufen bleibt auf dem Windows-PC. Für Sprecher-Web auf einem separaten
Linux-PC benötigen Sie eines der [unterstützten Systeme](INSTALLATION.md#unterstützte-plattformen).
Fertige Pakete gibt es für Windows x64 und Linux amd64; die benötigte
Java-Umgebung ist enthalten. Für Raspberry Pi gibt es noch kein fertiges Paket.


---

## 3. Welche Installation passt zu Ihnen?

Der Normalfall ist **All-in-One auf einem eigenen Rechner** im Netzwerk von
WinLaufen: Der Zeitnahme-PC bleibt unberührt, und der Sprecher arbeitet
unabhängig davon. Zum Ausprobieren geht All-in-One auch auf dem WinLaufen-PC.
Die [Variantenübersicht](../README.md#welche-variante-brauche-ich) hilft bei der
Auswahl; die [Rollen (Installationsprofile)](INSTALLATION.md#4-rollen-installationsprofile)
beschreibt die Installation für technisch versierte Anwender.

## 4. Windows: All-in-One installieren

Mit dem Setup-Assistenten, Schritt für Schritt in der
[Kurzanleitung](KURZANLEITUNG.md#1-installieren):

1. `winlaufen-web-<version>-windows-x64-setup.exe` von der
   [Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases/latest)
   starten und die Windows-Abfrage bestätigen.
2. Rolle **All-in-One** wählen.

   <img src="images/setup-rolle.png" alt="Setup-Assistent: Seite Rolle dieses Rechners mit All-in-One, Bridge only und Presentation Node" width="450">

3. Auf der Seite **Anmeldung an Bridge Control** Benutzer und Passwort
   notieren; sie erscheinen nur dieses eine Mal. Weiter geht es erst nach dem
   Häkchen.

   <img src="images/setup-anmeldung.png" alt="Setup-Assistent: Seite Anmeldung an Bridge Control mit Benutzer admin, Passwort unkenntlich gemacht" width="450">

4. Am Ende Bridge Control im Browser öffnen lassen.

Sprecher-Web startet danach automatisch mit Windows. Im Startmenü unter
**Sprecher-Web** stehen „Bridge Control öffnen“, „Ergebnisanzeige öffnen“,
„aktualisieren“ und „Passwort ändern“. Ohne Setup-Assistent, mit dem ZIP-Paket:
[Windows-Installationsanleitung](INSTALLATION.md#12-windows-11).

Für eine neuere Version: Startmenü → **Sprecher-Web – aktualisieren**, oder
siehe [Upgrade](INSTALLATION.md#3-upgrade).

## 5. Linux: All-in-One oder Bridge only installieren

Folgen Sie der [Linux-Installationsanleitung](INSTALLATION.md#11-linux).
Wählen Sie **all-in-one**, wenn dieser Rechner auch die Ergebnisseite
bereitstellen soll, oder **bridge-only**, wenn bereits ein separater
Live-Server vorgesehen ist. Danach geht es hier mit Kapitel 6 weiter.

## 6. WinLaufen verbinden

Sprecher-Web kann die Sprecher-PC-Schnittstelle **nicht selbst einschalten**.
Sie müssen sie in WinLaufen freigeben.

**Einmalig: Uhrquelle wählen.** WinLaufen überträgt die Uhrzeit nur „ggf.“
(Handbuch Kap. 3.7.6, S. 43). Welche Uhr gilt, steht unter
**Optionen → Setup → Abwicklung** (Handbuch S. 55 und 74):

- **„PC-Zeit einblenden“:** WinLaufen sendet jede Sekunde die Uhrzeit. Im
  Abwicklungsfenster steht rechts oben ein dunkelblaues Uhrfeld.
- **„Uhrzeit vom Zeitmessgerät einblenden“** (hellblaues Uhrfeld): Ohne ein
  Zeitmessgerät, das eine Uhrzeit liefert, sendet WinLaufen keine Uhrzeit, nur
  die Ergebnisse. Liefert ein Gerät die Uhrzeit, sendet WinLaufen sie verkürzt
  (zum Beispiel `14:46:0`); Sprecher-Web zeigt sie nicht als Wettkampfzeit.

Für eine laufende Wettkampfzeit in Sprecher-Web „PC-Zeit einblenden“ wählen,
und zwar vor dem Wettkampf, aber nur, wenn kein
Zeitmessgerät die Uhrzeit liefert: Die Einstellung ändert auch die Uhr, die der
Zeitnehmer in der Abwicklung sieht (Handbuch S. 74). Mit Zeitmessgerät vorher
mit dem Zeitnehmer abstimmen. Wurde WinLaufen mit der Zeitmessgeräte-Uhr
gestartet oder ist ein Zeitmessgerät eingetragen, kam nach dem Umschalten auf
„PC-Zeit einblenden“ im Test keine Uhrzeit. Stellen Sie die Uhrquelle deshalb
am Vortag ein; WinLaufen übernimmt sie mit dem nächsten Start. Prüfen Sie am
Wettkampftag in der Ergebnisanzeige, ob die Wettkampfzeit läuft.

Ohne Uhrzeit zeigt Bridge Control **Verbunden** statt **Daten aktuell**; die
Ergebnisse kommen trotzdem an, nur die Wettkampfzeit bleibt leer (`--:--:--`).

Danach bei jedem Wettkampf:

1. WinLaufen starten
2. Wettkampf öffnen
3. **Abwicklung → Sprecher-PC… → Verbinden**
   <img src="images/winlaufen-menue-sprecher-pc.png" alt="WinLaufen: Menü Abwicklung, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="500">

4. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK**
   bestätigen. WinLaufen stellt die Schnittstelle jetzt auf TCP 4444 bereit.
5. Für die Zeitnahme wie gewohnt das **Abwicklungsfenster** öffnen:
   **Abwicklung → Zeitenprotokolle** (Strg+Z); von dort sendet WinLaufen die
   Ergebnisse. Mit „PC-Zeit einblenden“ sendet WinLaufen die Uhrzeit ab dem
   Verbinden, in jeder Ansicht.
6. Sprecher-Web verbindet sich nach wenigen Sekunden von selbst dorthin
7. Bridge Control wechselt auf **Verbunden**, mit laufender Wettkampfzeit auf
   **Daten aktuell**
8. die Ergebnisse erscheinen im Browser mit der nächsten Zeitnahme

Solange Schritt 3 fehlt, zeigt Bridge Control **Keine Verbindung**. Das ist ein
normaler Betriebszustand und kein Installationsfehler.

**Ein vorhandener Sprecher-PC kann verbunden bleiben.** WinLaufen beliefert
mehrere Empfänger gleichzeitig mit denselben Daten; Sprecher-Web nutzt dieselbe
Schnittstelle wie der originale Sprecher-PC. Bricht ein anderer Empfänger ab,
bekommt Sprecher-Web trotzdem alle Daten. Zum Beenden: **Abwicklung →
Sprecher-PC… → Trennen**; die Meldung „Verbindung zum Sprecher-PC wurde
getrennt.“ bestätigen.

Läuft Sprecher-Web auf einem anderen Rechner als WinLaufen, tragen Sie in
Bridge Control die Adresse des WinLaufen-PCs ein ([Kapitel 7](#abschnitt-winlaufen)).
Das ist die Adresse des WinLaufen-PCs, nicht die der Ergebnisanzeige.

Nachlesen im [Handbuch von WinLaufen](referenz/Handbuch%20WinLaufen%2021.0.pdf) (Version 21.0):
Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“, Seite 42–44, und Kapitel 4.3.4, Seite 60.

*Bildschirmfoto: WinLaufen, © Hersteller ([www.winlaufen.de](http://www.winlaufen.de)); Testdatei mit erfundenen Namen.*

---

## 7. Bridge Control bedienen

Bridge Control öffnen Sie im Browser:

```text
http://localhost:44442/              auf dem Rechner selbst
http://<IP-des-Rechners>:44442/      aus dem Netzwerk
```

> Ansehen können Sie Bridge Control ohne Anmeldung. **Zum Speichern fragt der
> Browser einmal nach Benutzer und Passwort.** Benutzer ist `admin`; das
> Passwort hat der Installer am Ende der Installation einmal angezeigt.
> Vergessen? Unter Linux `sudo winlaufen-web --reset-admin-password`, unter
> Windows Startmenü „Sprecher-Web – Passwort ändern“ oder siehe
> [Installation](INSTALLATION.md#bridge-control-anmeldung). Ein bekanntes
> Passwort ändern Sie unten auf der Seite unter **Passwort ändern**. Die
> Anmeldedaten gehen über `http` unverschlüsselt; machen Sie den Port 44442 nur
> dort erreichbar, wo Sie das zulassen.

### Abschnitt „WinLaufen"

Die Frage lautet: **Wo läuft WinLaufen?**

* **Auf diesem Computer** — der Normalfall, wenn Sie All-in-One auf dem
  WinLaufen-PC installiert haben. Es ist nichts weiter einzutragen.
* **Auf einem anderen Computer** — dann erscheint ein Feld für die Adresse.
  Tragen Sie dort die IPv4-Adresse oder den Rechnernamen ein, zum Beispiel
  `192.168.1.20` oder `WINLAUFEN-PC`. **Ohne** `http://` und **ohne** Port.

Darunter sehen Sie den aktuellen Verbindungszustand und in einer Zeile, warum:
etwa „Verbindung abgelehnt – ist in WinLaufen die Sprecher-PC-Verbindung
aktiviert?“ oder „Rechner nicht gefunden“, dazu wann zuletzt Daten kamen und
wie oft neu verbunden wurde. Verwirft die Bridge Daten, die sie nicht versteht,
steht das als eigener Hinweis darunter; der Zustand bleibt unverändert.
Ist er „Keine Verbindung“ oder fehlt die Wettkampfzeit,
nennt ein Hinweis die Schritte: Wettkampfdatei öffnen, **Abwicklung →
Sprecher-PC… → Verbinden**, Abwicklungsfenster öffnen, falls keine Uhrzeit
kommt „PC-Zeit einblenden“ wählen, einige Sekunden warten.

Unter der Versionsangabe am Fuß der Seite stehen die Befehle zum Aktualisieren
und für ein vergessenes Passwort, passend zum Rechner der Bridge.

Darunter steht die verwendete Wettkampf-Zeitzone. In Deutschland ist hier nichts
zu tun. Nur bei einem Wettkampf in einer anderen Zeitzone tragen Sie sie unter
**Wettkampf-Zeitzone ändern** ein, etwa `America/New_York`, und speichern. Sie
gilt ab der nächsten Wettkampfzeit, ohne Neustart; leer bedeutet
`Europe/Berlin`.

Erreicht die Seite die Bridge selbst nicht mehr, etwa weil die Bridge beendet
oder das Netz zum Bridge-Rechner unterbrochen ist, erscheint nach wenigen
Sekunden oben der Hinweis **„Keine Verbindung zur Bridge seit HH:MM:SS“**. Die
Uhrzeit ist die des letzten erfolgreichen Abrufs. Alle Zustände stehen dann auf
„Unbekannt – Bridge nicht erreichbar“, nicht auf dem zuletzt gesehenen Wert.
Sobald die Bridge wieder antwortet, verschwindet der Hinweis von selbst. Ein
einzelner kurzer Aussetzer löst ihn nicht aus.

### Abschnitt „Live-Ergebnisse im Browser"

Zeigt die Adressen, unter denen die Ergebnisanzeige erreichbar ist, und ob sie
gerade Daten bekommt. Hier gibt es nichts einzustellen.

### Abschnitt „Weitere Übertragung"

Nur nötig, wenn Sie zusätzlich einen weiteren Live-Server beliefern wollen —
etwa den gemieteten Server aus Kapitel 12. Im Normalfall tragen Sie dort
ausschließlich die **IP-Adresse** des Live-Servers ein, zum Beispiel:

```text
xxx.xxx.xxx.xxx
```

Alles Weitere setzt Sprecher-Web selbst, auch einen eigenen Schlüssel der
Bridge für dieses Ziel. Danach steht am Ziel **Wartet auf Freigabe am Live
Server** und eine **Kennung**, zum Beispiel `2E58-2088`. Der Betreiber des
Live-Servers gibt die Bridge dort einmal frei: `sudo winlaufen-web --approve
2E58-2088`, nachdem er die Kennung verglichen hat
([Bridge freigeben](INSTALLATION.md#bridge-am-live-server-freigeben)). Kurz
darauf steht am Ziel **Verbunden**. Bei All-in-One auf einem Rechner erledigt
das der Installer.

Unter **Erweiterte Einstellungen** liegen technische Felder (ID, Typ, Endpoint,
Channel, Verbindungsschlüssel). Die brauchen Sie im Normalfall nicht
anzufassen.

### Abschnitt „Öffentliche Darstellung"

Hier legen Sie fest, welche Spalten die Zuschauer sehen: Verein, Verband,
Nation, Schießen sowie WinLaufen-Nachrichten. Änderungen wirken sofort auf
allen verbundenen Browsern.

Zum Schluss **Speichern**.

Für die Vorbereitung darf **Auf einem anderen Computer** mit leerer Adresse
bereits mit **Speichern** übernommen werden. Dieser Zustand bleibt nach Neuladen
und Neustart erhalten und zeigt **WinLaufen noch nicht konfiguriert**. Die Bridge
startet dabei keine WinLaufen-Verbindung. Importierte Startlisten und konfigurierte
Live-Server funktionieren unabhängig davon; die Startliste wird auch an später
hinzugefügte Server übertragen. Ergänzen Sie die WinLaufen-Adresse später und
speichern Sie erneut.

Mit **Übertragungsziele speichern** speichern Sie nur die Live-Server-Targets.
Quelle und öffentliche Darstellung werden dabei nicht geändert. Targets zeigen
**Nicht gespeichert**, solange sie nur im Formular stehen oder geändert wurden.
**Gespeichert · Noch kein Status** bedeutet, dass das Target gespeichert ist,
aber noch kein Laufzeitstatus vorliegt.

### Abschnitt „Startliste"

So importieren Sie eine Startliste:

1. **In WinLaufen exportieren.** Unterstützt werden **CSV**, **TXT** und
   **XLSX**; am sichersten ist **XLSX**. Eine CSV-Datei, wie WinLaufen sie
   schreibt (Windows-1252), genügt für deutsche und westeuropäische Namen wie
   Søren oder Lefèvre. Tschechische, polnische und andere mitteleuropäische
   Namen übergeben Sie als XLSX oder als UTF-8-Datei; eine CSV in einer anderen
   Kodierung lehnt der Import mit der betroffenen Zeile ab, statt Buchstaben zu
   verfälschen. Das alte binäre Format `.xls` wird abgelehnt — exportieren Sie
   in diesem Fall neu als CSV oder XLSX. Der Startlisten-Export einer Staffel
   wird ebenso angenommen: Jede Mannschaft ist ein Eintrag, die Teilnehmerzahl
   in der Bestätigung zählt also Mannschaften.
2. **Bridge Control öffnen** unter `http://<bridge-ip>:44442/` und zum
   Abschnitt *Startliste* blättern.
3. **Datei auswählen.**
4. **Startliste importieren** anklicken.
5. **Status prüfen.** Bei Erfolg erscheint eine Bestätigung mit Teilnehmerzahl,
   Klassenzahl, Generation und der gelesenen Kodierung (UTF-8, Windows-1252
   oder XLSX); darüber steht der neue Bestand.

Nach dem Import steht dort zum Beispiel:

```text
Datei:       Startliste.xlsx
Quelle:      IMPORT_XLSX
Generation:  3
Teilnehmer:  147
Klassen:     16
```

Solange nichts importiert wurde, steht dort **Keine Startliste importiert**.

Drei Dinge sind wichtig:

- **Jeder Import ersetzt die bisherige Startliste vollständig.** Es wird
  nichts ergänzt und nichts zusammengeführt. Wer in der neuen Datei fehlt,
  ist danach nicht mehr vorhanden. Das ist beabsichtigt: dieselbe Startnummer
  kann im Prolog und im Lauf zu verschiedenen Personen gehören.
- **Die Generation zählt nur Ihre Importe.** Sie erhöht sich bei jedem
  erfolgreichen Import um genau eins, auch wenn Sie dieselbe Datei erneut
  importieren. Sie sagt nichts darüber aus, ob ein neuer Wettkampf begonnen
  hat.
- **Ein abgelehnter Import ändert nichts.** Meldet Sprecher-Web einen Fehler,
  gilt weiterhin die zuletzt erfolgreich importierte Startliste.

Die Startliste bleibt gespeichert. Nach einem Neustart der Bridge oder des
Rechners ist sie mit derselben Generation wieder da; der Neustart selbst zählt
nicht als Import.

Die importierte Startliste erscheint automatisch in den Live-Ergebnissen im
Browser — siehe [Live-Ergebnisse im Browser](#8-live-ergebnisse-im-browser).
Ein Neustart von Bridge oder Live Server ändert daran nichts; die Startliste
wird von selbst wieder übertragen, ohne erneuten Import.

---

## 8. Live-Ergebnisse im Browser

```text
http://localhost:44440/              auf dem Rechner selbst
http://<IP-des-Rechners>:44440/      aus dem Netzwerk
```

Die IPv4-Adresse Ihres Rechners finden Sie unter Windows bei **Einstellungen →
Netzwerk und Internet → Eigenschaften** des verbundenen Netzwerks, unter Linux
mit `hostname -I`. Bridge Control zeigt sie im Abschnitt „Live-Ergebnisse im
Browser" nur, wenn Sie Bridge Control selbst über diese Adresse aufrufen; über
das Startmenü (`localhost`) steht dort nur die Adresse auf diesem Computer.
Die Adresse `http://<IPv4-Adresse>:44440/` geben Sie an die Zuschauer weiter —
als Aushang, als Link oder als QR-Code am Zielbereich.

Die Seite hat drei Ansichten: **Startliste**, **LIVE** und **Ergebnisse**.
LIVE folgt automatisch der Klasse, aus der WinLaufen zuletzt ein Ergebnis
gemeldet hat; unter Ergebnisse wählen Sie eine Klasse selbst aus.

### Ansicht „Startliste"

Hier steht die Startliste, die Sie in Bridge Control importiert haben. Weil
eine Veranstaltung leicht 2 000 Teilnehmer in mehreren Dutzend Klassen hat,
zeigt die Ansicht **eine Klasse auf einmal**:

```text
Startliste                              Klasse [ Schüler U12 m    ▾ ]

   [ ← ]        Klasse 1 von 46        [ → ]

Startzeit   StNr   Name                Verein
10:00:00       1   Albert ALBRECHT     ATSV Geb. Gelobtland
10:00:15       2   Anna BAUER          Blau Weiß Zwenkau
```

Blättern Sie mit **←** und **→** oder wählen Sie eine Klasse direkt aus der
Liste. An der ersten und letzten Klasse ist die jeweilige Pfeiltaste
abgeschaltet — es wird nicht im Kreis geblättert.

Klassen und Teilnehmer stehen **genau in der Reihenfolge Ihrer Startliste**.
Es wird nichts umsortiert, weder alphabetisch noch nach Startnummer: Sie und
WinLaufen haben die Reihenfolge festgelegt.

Welche Spalten erscheinen, hängt von zwei Dingen ab: von Ihren Einstellungen
unter *Öffentliche Darstellung* (Verein, Verband, Nation) und davon, ob die
Startliste die Angabe überhaupt enthält. Eine Spalte, zu der es keine Daten
gibt, wird nicht angezeigt.

Solange keine Startliste importiert ist, steht dort **Keine Startliste
verfügbar**.

Nach einem neuen Import erscheint die neue Startliste von selbst — Sie müssen
den Browser nicht neu laden und keinen Dienst neu starten.

### Biathlon: Wann erscheinen Schießergebnisse?

Schießergebnisse erscheinen in der Spalte **Schießen** mit dem Zieleinlauf.
WinLaufen überträgt Daten an Sprecher-Web nur, wenn ein neuer Zwischenstand
entsteht, also bei einem Ziel- oder Rundendurchlauf. Für den Eintrag ins
Schießfehlerprotokoll beschreibt das WinLaufen-Handbuch keine Übertragung, und
im Test wurde auch keine beobachtet. Während der laufenden
Schießeinlage zeigt Sprecher-Web deshalb keine Schießergebnisse. Von der
Schießanlage übernimmt WinLaufen laut Handbuch die Schießfehleranzahl je Runde;
Einzelschüsse werden dort nicht genannt. Ob ein Rundendurchlauf bereits die
Schießfehler mitbringt, ist noch nicht geprüft. Belege aus dem WinLaufen-Handbuch:
[Datenfluss der Schießergebnisse](WINLAUFEN_PROTOCOL.md#datenfluss-der-schießergebnisse-laut-handbuch).

---

## 9. Die angezeigte Wettkampfzeit

Oben rechts steht eine Zeit mit der Beschriftung „Wettkampfzeit (WinLaufen)“.
Das ist die **Wettkampfzeit aus WinLaufen**.

Sie ist **nicht**:

* die Uhr Ihres Browsers,
* die Systemzeit des WinLaufen-PCs, der Bridge oder des Live-Servers,
* eine von Sprecher-Web erzeugte laufende Uhr.

Sprecher-Web reicht den Wert, den WinLaufen liefert, unverändert durch und
erzeugt niemals eine eigene Uhr.

**Kommen keine neuen Zeitwerte aus WinLaufen mehr an, bleibt die Zeit stehen
und zeigt nach wenigen Sekunden `--:--:--`.** Sie wird nicht künstlich
weitergezählt. Das ist ausdrücklich so gewollt. Ob WinLaufen eine Uhrzeit
sendet, hängt an der Uhrquelle (Kapitel 6, „PC-Zeit einblenden“); die
Verbindung besteht auch ohne Uhrzeit.

> ### Für Sprecher die wichtigste Anzeige überhaupt
>
> Läuft die Wettkampfzeit sichtbar weiter, dann kommen in genau diesem Moment
> aktuelle Daten von WinLaufen bis zu Ihrer Anzeige durch — über die gesamte
> Kette hinweg.
>
> Zeigt sie `--:--:--`, liefert WinLaufen gerade keine Uhrzeit. Ob die
> Verbindung besteht, sagt die Statusanzeige: **Verbunden** heißt, die
> Ergebnisse kommen weiter an.

---

## 10. Statusanzeigen verstehen

Auf der Ergebnisseite stehen oben rechts eine Statusanzeige und die
Wettkampfzeit. Es gibt zwei voneinander unabhängige Ebenen. Bridge Control
zeigt für die WinLaufen-Quelle dieselben Wörter. Der technische Wert, etwa
`CONNECTED`, erscheint, wenn Sie mit der Maus auf das Wort zeigen.

Der aktuelle Einlauf ist in den Tabellen blau hinterlegt. Die Schaltfläche
**Dunkel** bzw. **Hell** oben rechts wechselt die Darstellung, etwa für einen
abgedunkelten Raum. Der Browser merkt sich die Wahl; andere Geräte sind davon
nicht betroffen.

### Roter Hinweis „Keine Verbindung zum Live-Server"

> Keine Verbindung zum Live-Server. Die angezeigten Daten sind nicht aktuell.
> Es wird automatisch neu verbunden.

**Bedeutung:** Dieser Browser erreicht den Live-Server gerade nicht — Netzwerk,
WLAN oder der Server selbst. Die letzten Ergebnisse bleiben lesbar, werden aber
abgeblendet dargestellt, damit niemand sie für aktuell hält.

**Was Sie tun:** nichts. Die Seite verbindet sich selbständig wieder, sobald der
Server erreichbar ist. Ein manueller Reload ist **nicht** nötig.

### Störungstabelle

Erscheint **kein** roter Hinweis, ist der Live-Server erreichbar. Die
Statusanzeige beschreibt dann die Verbindung von Sprecher-Web zu **WinLaufen**.
Die Tabelle geht von dem aus, was Sie sehen:

| Anzeige | Bedeutung | Wahrscheinliche Ursache | Was tun |
|---|---|---|---|
| **Daten aktuell** (`CONNECTED`) | Verbunden, und WinLaufen liefert laufend die Wettkampfzeit. | – | Nichts. Normalbetrieb. |
| **Verbunden**, Wettkampfzeit `--:--:--` (`CONNECTED`) | Verbunden, aber WinLaufen liefert keine Wettkampfzeit. Ergebnisse kommen trotzdem an. | Unter **Optionen → Setup → Abwicklung** ist nicht „PC-Zeit einblenden“ gewählt, oder die Uhrquelle wurde während der Verbindung umgestellt. | In WinLaufen „PC-Zeit einblenden“ wählen. Ohne Uhrzeit läuft alles weiter, nur ohne Wettkampfzeit. |
| **Keine aktuellen Daten** (`STALE`) | Nur mit einer Bridge bis 0.5.0: seit über 4 Sekunden keine Wettkampfzeit aus WinLaufen. | ältere Bridge | Bridge aktualisieren. |
| **Keine Verbindung** (`DISCONNECTED`) | Sprecher-Web erreicht WinLaufen nicht. | In WinLaufen ist **Abwicklung → Sprecher-PC… → Verbinden** nicht aktiv; die eingetragene Adresse des WinLaufen-PCs stimmt nicht; eine Firewall am WinLaufen-PC sperrt TCP 4444; das Netz zum WinLaufen-PC ist unterbrochen (erkannt nach etwa 15 Sekunden); die Bridge läuft nicht. | In Bridge Control den Grund unter dem Zustand lesen, etwa „Verbindung abgelehnt“ oder „Rechner nicht gefunden“. Danach in WinLaufen **Verbinden** wählen oder die Adresse korrigieren. |
| **WinLaufen noch nicht konfiguriert** (nur Bridge Control) | Es ist keine WinLaufen-Adresse eingetragen; Sprecher-Web versucht keine Verbindung. | „Auf einem anderen Computer“ gewählt, Adresse leer. | Adresse des WinLaufen-PCs eintragen und speichern. |
| **Roter Hinweis** „Keine Verbindung zum Live-Server“ (nur Ergebnisseite) | Dieser Browser erreicht den Live-Server nicht. | WLAN oder Netz des Geräts; der Live-Server-Rechner startet neu. | Nichts; die Seite verbindet selbst neu. Dauert es an, das Netz dieses Geräts prüfen. |

Bei „Keine Verbindung“ bleiben die letzten Ergebnisse sichtbar stehen; die Wettkampfzeit zeigt
`--:--:--`.

**Die beiden Ebenen nicht verwechseln:** Der rote Hinweis betrifft *Ihren
Browser*. Die Statusanzeige betrifft *WinLaufen*. Beides kann unabhängig
voneinander in Ordnung oder gestört sein.

---

## 11. Was bei Ausfällen passiert

Sprecher-Web ist darauf ausgelegt, dass niemand veraltete Daten für aktuell
hält und dass Sie nichts von Hand nachstarten müssen. Was eine einzelne Anzeige
bedeutet und was zu tun ist, steht in der [Störungstabelle](#störungstabelle).

| Was ausfällt | Was Sie sehen | Was passiert |
|---|---|---|
| **Live-Server hält an oder startet neu** | roter Hinweis, Daten abgeblendet, Wettkampfzeit steht | Der Browser verbindet automatisch neu und zeigt danach die aktuelle Wettkampfzeit. Kein Reload nötig. |
| **Der ganze Server-Rechner startet neu** | nach wenigen Sekunden roter Hinweis | Sobald der Rechner zurück ist, verbindet der Browser von selbst. Kein Reload nötig. |
| **WinLaufen wird getrennt** | kein roter Hinweis, Status „Keine Verbindung“, Wettkampfzeit `--:--:--` | Ergebnisse bleiben sichtbar. Nach **Verbinden** in WinLaufen läuft alles von selbst weiter. |
| **Sprecher-Web-Bridge hält an oder startet neu** | Status „Keine Verbindung“, Wettkampfzeit steht, Ergebnisse bleiben sichtbar | Nach dem Neustart läuft die Wettkampfzeit wieder. Die bisherigen Ergebnisse bleiben stehen, bis WinLaufen den nächsten Ergebnisstand liefert. |
| **Der Browser wird geschlossen** | — | Nichts. Andere Browser und WinLaufen laufen unverändert weiter. |

Der Neustart der Bridge verdient eine Erklärung: Nach einem Neustart der Bridge kennt
Sprecher-Web zuerst nur die Wettkampfzeit wieder, noch nicht die Ergebnisliste
— WinLaufen sendet Ergebnisse nur, wenn sich etwas ändert. Die zuletzt
bekannten Ergebnisse bleiben deshalb bewusst stehen, bis der nächste
Zieleinlauf sie ersetzt.

---

## 12. Zusätzlicher Live-Server im Internet

Ein temporärer Internetserver kann die Ergebnisse auch Zuschauern außerhalb
des Veranstaltungsnetzes zugänglich machen. Das erfordert Netzwerkkenntnisse.
Die vollständige Einrichtung steht ausschließlich in der
[Cloud-Kurzanleitung](QUICKSTART_CLOUD.md).

Dabei sind auch importierte Teilnehmerdaten öffentlich lesbar. Was ein solcher
Server ausliefert, steht in den [Einsatzgrenzen](INSTALLATION.md#einsatzgrenzen);
ob das für Ihre Veranstaltung passt, entscheiden Sie als Betreiber.


---

## 13. Ablauf an einem Wettkampftag

### Am Vortag

- [ ] Sprecher-Web installiert und Bridge Control erreichbar
- [ ] WinLaufen probeweise verbunden, Ergebnisse im Browser sichtbar
- [ ] Öffentliche Darstellung eingestellt (welche Spalten sollen erscheinen)
- [ ] Zuschaueradresse `http://<IP>:44440/` notiert; bei Bedarf daraus selbst einen QR-Code erstellt (Sprecher-Web erzeugt keinen)
- [ ] WLAN geprüft: Erreichen Tablets und Smartphones den Rechner?
- [ ] In WinLaufen **Optionen → Setup → Abwicklung** „PC-Zeit einblenden“ gewählt

### Am Wettkampftag

- [ ] Rechner starten — Sprecher-Web startet automatisch mit
- [ ] WinLaufen starten, Wettkampf öffnen
- [ ] **Abwicklung → Sprecher-PC… → Verbinden**
- [ ] Bridge Control zeigt **Daten aktuell** (mit „PC-Zeit einblenden“) oder **Verbunden**
- [ ] Ergebnisseite öffnen und prüfen: **Läuft die Wettkampfzeit?**

### Während der Veranstaltung

Die laufende Wettkampfzeit ist Ihre Kontrollanzeige. Steht sie still, prüfen
Sie WinLaufen. Alles Weitere erledigt Sprecher-Web selbst — auch nach
Netzwerkstörungen.

### Nach der Veranstaltung

- [ ] Falls ein gemieteter Server im Internet lief: abschalten oder löschen
- [ ] Sprecher-Web kann auf dem Rechner installiert bleiben

---

## 14. Wenn etwas nicht funktioniert

Zustände der WinLaufen-Verbindung und den roten Hinweis erklärt die
[Störungstabelle](#störungstabelle); hier stehen die übrigen Beobachtungen.

| Beobachtung | Wahrscheinliche Ursache |
|---|---|
| Installer bricht mit `PSSecurityException` ab | [Skriptausführung prüfen](INSTALLATION.md#installer-starten). |
| Installer meldet fehlende Administratorrechte | PowerShell nicht über „Als Administrator ausführen" gestartet. |
| Ein Übertragungsziel meldet „Am Live Server schreibt bereits eine andere Bridge in diesen Kanal“ | Ein Live Server nimmt nur eine Bridge zugleich an. Die andere Bridge trennen oder deren Ziel abschalten; diese Bridge verbindet sich dann innerhalb von etwa 10 Sekunden selbst. Ist die andere Verbindung ohne Abmeldung weggefallen (Netz weg), gibt der Live Server sie nach etwa 10 bis 20 Sekunden frei. |
| Ein Übertragungsziel zeigt „Wartet auf Freigabe am Live Server“ | Die Bridge ist dort noch nicht freigegeben. Auf dem Live-Server-Rechner `sudo winlaufen-web --approve <Kennung>`; die Kennung steht am Ziel ([Bridge freigeben](INSTALLATION.md#bridge-am-live-server-freigeben)). |
| Bridge Control zeigt „Keine Verbindung zur Bridge seit …“ | Die Bridge läuft nicht oder ihr Rechner ist nicht erreichbar. Dienst bzw. geplante Aufgabe „WinLaufen Web Bridge“ prüfen; die Seite verbindet selbst wieder. |
| Bridge Control zeigt dauerhaft „Keine Verbindung“ | Siehe [Störungstabelle](#störungstabelle); der Grund steht in Bridge Control unter dem Zustand. |
| Ergebnisseite lokal erreichbar, aus dem WLAN nicht | Netzwerkprofil oder Firewall prüfen; nur ein vertrauenswürdiges Netz als „Privat“ einstufen. [Netzwerkhilfe](INSTALLATION.md#fehlerdiagnose). |
| Zeit läuft, aber keine Ergebnisse | WinLaufen hat noch keinen Ergebnisstand gesendet. Erscheint mit dem ersten Zieleinlauf. |
| Wettkampfzeit steht still, Status „Daten aktuell“ | Sollte nicht auftreten. Ergebnisseite einmal neu laden und den Zustand melden. |
| Seite zeigt roten Verbindungshinweis | Siehe [Störungstabelle](#störungstabelle). |
| Nach einem Upgrade verhält sich eine offene Seite seltsam | Diese eine Seite einmal neu laden; sie führt noch das alte Skript aus. |
| Adresse mit Port eingetragen und Speichern schlägt fehl | Im Adressfeld gehört nur die IP-Adresse, ohne `http://` und ohne `:44441`. |

---

## 15. Was Sie beachten müssen

Wo Sie Sprecher-Web betreiben und welche Daten Sie damit veröffentlichen,
entscheiden Sie als Betreiber. Drei Punkte sind dafür wichtig:

* **Bridge Control (TCP 44442) verlangt zum Speichern eine Anmeldung.**
  Ansehen kann die Einrichtung jeder, der den Port erreicht, und die
  Anmeldedaten gehen über `http` unverschlüsselt. Machen Sie den Port nur dort
  erreichbar, wo Sie das zulassen — nicht über eine Portweiterleitung ins
  Internet.
* **Web-Ansicht und Schnittstelle sind ohne Anmeldung lesbar**, einschließlich
  der vollständigen importierten Startliste.
* **Schreiben dürfen nur freigegebene Bridges.** Ohne `wss://` ist die
  Übertragung unverschlüsselt; wer mitliest, kann den Schlüssel der Bridge
  übernehmen.

Die Einzelheiten stehen in der
[Installationsreferenz](INSTALLATION.md#einsatzgrenzen).

---

## Andere Systeme anbinden

Die dokumentierte Schnittstelle steht zusätzlich zur Browseranzeige bereit.
Für deren Nutzung wenden sich Entwickler und Integratoren an [API.md](API.md).

Für Veranstaltungen in Deutschland müssen Sie keine Zeitzone einstellen:
`Europe/Berlin` und die Anzeige „Standard für WinLaufen“ sind der Normalfall.
Für Veranstaltungen im Ausland beschreibt die
[Installationsreferenz](INSTALLATION.md#wettkampf-zeitzone) die Einstellung.

## Protokollanzeige in Bridge Control

Im WinLaufen-Verbindungsstatus zeigt Bridge Control „Protokoll: Erkennung läuft“,
bis ein eindeutiges Telegramm eingetroffen ist. Danach steht dort „Protokoll:
Aktuell“ oder „Protokoll: Legacy“. Bei Legacy erscheint zusätzlich:
„Legacy-Protokoll erkannt – Update auf WinLaufen 18+ empfohlen.“
Die unterstützten Wettkampfdaten werden weiterhin verarbeitet. Die Anzeige
bezeichnet das Protokollformat, keine zuverlässig erkannte Versionsnummer.
Nach einem Verbindungsneuaufbau beginnt die Erkennung erneut.
Diese Diagnose bleibt in Bridge Control; die Live-Ergebnisseite und externe
Verbraucher erhalten sie nicht.

## Weiterführende Dokumentation

| Dokument | Inhalt |
|---|---|
| [API.md](API.md) | Schnittstellen für andere Systeme, für Entwickler |
| [QUICKSTART_CLOUD.md](QUICKSTART_CLOUD.md) | Server im Internet Schritt für Schritt |
| [INSTALLATION.md](INSTALLATION.md) | technische Installationsreferenz, Pfade, Dienste, Deinstallation |
| [DEVELOPMENT.md](DEVELOPMENT.md) | Build und Entwicklungsbetrieb |
| [../README.md](../README.md) | Produkteinstieg, Varianten, Schnellinstallation, Lizenz |
