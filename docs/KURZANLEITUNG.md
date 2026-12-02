# Sprecher-Web – Kurzanleitung

Vom Download bis zum ersten Ergebnis im Browser. Normalfall: Sprecher-Web
(Rolle All-in-One) auf einem Windows-11-Rechner im Netzwerk des WinLaufen-PCs.
Alles Weitere steht im [Bedienerhandbuch](BEDIENERHANDBUCH.md).

Zeitbedarf: etwa 15 Minuten. Sie brauchen Administratorrechte auf dem Rechner
für Sprecher-Web.

## 1. Installieren

1. Öffnen Sie die [Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases/latest).
2. Laden Sie unter **Assets** `winlaufen-web-<version>-windows-x64-setup.exe` herunter.
3. Starten Sie die Datei per Doppelklick.
4. Bestätigen Sie die Windows-Abfrage mit **Ja**.
5. Wählen Sie die Rolle **All-in-One** und klicken Sie auf **Weiter** und **Installieren**.
6. **Notieren Sie Benutzer und Passwort** von der Seite „Anmeldung an Bridge
   Control“. Sie erscheinen nur dieses eine Mal.
7. Setzen Sie das Häkchen „Ich habe Benutzer und Passwort notiert.“ und klicken Sie auf **Weiter**.
8. Lassen Sie **Bridge Control im Browser öffnen** angehakt und klicken Sie auf **Fertigstellen**.

Sprecher-Web läuft jetzt im Hintergrund und startet künftig mit Windows.
Linux: [Installation unter Linux](INSTALLATION.md#11-linux).

## 2. Adresse des WinLaufen-PCs ermitteln

Nur nötig, wenn Sprecher-Web **nicht** auf dem WinLaufen-PC läuft.

1. Am WinLaufen-PC: **Einstellungen → Netzwerk und Internet → Eigenschaften**
   des verbundenen Netzwerks.
2. Notieren Sie die **IPv4-Adresse**, zum Beispiel `192.168.1.20`.

Das ist die Adresse des WinLaufen-PCs, nicht die Adresse der Ergebnisanzeige.

## 3. In WinLaufen die Sprecher-PC-Schnittstelle freigeben

Am WinLaufen-PC:

**Einmalig: Uhrquelle wählen.** WinLaufen überträgt die Uhrzeit nur „ggf.“
(Handbuch Kap. 3.7.6, S. 43). Welche Uhr gilt, steht unter
**Optionen → Setup → Abwicklung** (Handbuch S. 55 und 74):

- **„PC-Zeit einblenden“:** WinLaufen sendet jede Sekunde die Uhrzeit. Im
  Abwicklungsfenster steht rechts oben ein dunkelblaues Uhrfeld.
- **„Uhrzeit vom Zeitmessgerät einblenden“** (hellblaues Uhrfeld): Ohne ein
  Zeitmessgerät, das eine Uhrzeit liefert, sendet WinLaufen keine Uhrzeit, nur
  die Ergebnisse. Ob ein Zeitmessgerät mit Uhrzeit die Uhr überträgt, ist noch
  nicht geprüft.

Für eine laufende Wettkampfzeit in Sprecher-Web „PC-Zeit einblenden“ wählen,
am besten vor **Abwicklung → Sprecher-PC… → Verbinden**. Ist ein Zeitmessgerät
eingetragen, kam nach einem Umschalten während der Verbindung im Test keine
Uhrzeit. Prüfen Sie deshalb in der Ergebnisanzeige, ob die Wettkampfzeit läuft.

1. WinLaufen starten und den Wettkampf öffnen.
2. **Abwicklung → Sprecher-PC… → Verbinden** wählen.

   <img src="images/winlaufen-menue-sprecher-pc.png" alt="WinLaufen: Menü Abwicklung, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="600">

3. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK** bestätigen.

   <img src="images/winlaufen-meldung-verbinden.png" alt="WinLaufen: Meldung Verbindung für Sprecher-PC wird bereitgestellt" width="300">

4. Für die Zeitnahme wie gewohnt das Abwicklungsfenster öffnen:
   **Abwicklung → Zeitenprotokolle** (Strg+Z). Für die Verbindung zu Sprecher-Web
   ist das nicht nötig; mit „PC-Zeit einblenden“ kommt die Uhrzeit in jeder Ansicht.

   <img src="images/winlaufen-zeitenprotokolle.png" alt="WinLaufen: Abwicklungsfenster mit Zwischenstand und den Protokollen Start, Ziel und Schießen" width="600">

Ein bereits verbundener Sprecher-PC kann verbunden bleiben; WinLaufen beliefert
mehrere Empfänger gleichzeitig. Nachlesen im [WinLaufen-Handbuch](referenz/Handbuch%20WinLaufen%2021.0.pdf) (Version 21.0,
Dezember 2026): Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“, Seite 42–44,
und Kapitel 4.3.4, Seite 60.

*Bildschirmfotos: WinLaufen 20.0, © Hersteller ([www.winlaufen.de](http://www.winlaufen.de)); Testdatei mit erfundenen Namen.*

## 4. In Bridge Control verbinden

Bridge Control ist die Einrichtungsseite für Veranstalter. Sie öffnet sich nach
der Installation; sonst Startmenü → **Sprecher-Web – Bridge Control öffnen**.

1. Unter **Wo läuft WinLaufen?** wählen:
   - **Auf diesem Computer**, wenn Sprecher-Web auf dem WinLaufen-PC läuft, oder
   - **Auf einem anderen Computer**, dann die Adresse aus Schritt 2 eintragen,
     ohne `http://` und ohne Port.
2. Auf **Speichern** klicken.
3. Der Browser fragt nach Benutzer und Passwort: `admin` und das notierte Passwort.
4. Nach wenigen Sekunden wechselt der Zustand auf **Daten aktuell**, und oben
   rechts läuft die Wettkampfzeit.

   <img src="images/bridge-control-verbunden.png" alt="Bridge Control: Wo läuft WinLaufen, Zustand Daten aktuell, Live-Ergebnisse verbunden" width="600">


## 5. Ergebnisse ansehen

1. Startmenü → **Sprecher-Web – Ergebnisanzeige öffnen**.
2. Prüfen, ob die Wettkampfzeit läuft. Ergebnisse erscheinen mit der nächsten
   Zeitnahme in WinLaufen.

   <img src="images/ergebnisanzeige.png" alt="Ergebnisanzeige: LIVE-Tabelle einer Biathlon-Klasse mit Schießen, Gesamtzeit und Rückstand" width="600">

3. Für andere Geräte im Netzwerk: die Adresse aus Bridge Control, Abschnitt
   **Live-Ergebnisse im Browser**, weitergeben, zum Beispiel `http://192.168.1.30:44440/`.

Startliste importieren, Anzeige anpassen und Ablauf am Wettkampftag:
[Bedienerhandbuch](BEDIENERHANDBUCH.md).

## Wenn es nicht klappt

| Anzeige | Prüfen |
|---|---|
| Bridge Control: **Keine Verbindung** | In WinLaufen **Abwicklung → Sprecher-PC… → Verbinden** gewählt? Adresse des WinLaufen-PCs richtig? |
| **Keine aktuellen Daten**, keine Uhrzeit | In WinLaufen unter **Optionen → Setup → Abwicklung** „PC-Zeit einblenden“ gewählt? |
| Andere Geräte erreichen die Ergebnisse nicht | Gleiches Netzwerk? Windows-Netzwerk als **Privat** eingestellt? |
| Speichern verlangt ein Passwort, das fehlt | Startmenü → **Sprecher-Web – Passwort ändern** |

Weitere Hilfe: [Wenn etwas nicht funktioniert](BEDIENERHANDBUCH.md#14-wenn-etwas-nicht-funktioniert).
