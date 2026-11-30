# WinLaufen Web – Kurzanleitung

Vom Download bis zum ersten Ergebnis im Browser. Normalfall: WinLaufen Web
(Rolle All-in-One) auf einem Windows-11-Rechner im Netzwerk des WinLaufen-PCs.
Alles Weitere steht im [Bedienerhandbuch](BEDIENERHANDBUCH.md).

Zeitbedarf: etwa 15 Minuten. Sie brauchen Administratorrechte auf dem Rechner
für WinLaufen Web.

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

WinLaufen Web läuft jetzt im Hintergrund und startet künftig mit Windows.
Linux: [Installation unter Linux](INSTALLATION.md#11-linux).

## 2. Adresse des WinLaufen-PCs ermitteln

Nur nötig, wenn WinLaufen Web **nicht** auf dem WinLaufen-PC läuft.

1. Am WinLaufen-PC: **Einstellungen → Netzwerk und Internet → Eigenschaften**
   des verbundenen Netzwerks.
2. Notieren Sie die **IPv4-Adresse**, zum Beispiel `192.168.1.20`.

Das ist die Adresse des WinLaufen-PCs, nicht die Adresse der Ergebnisanzeige.

## 3. In WinLaufen die Sprecher-PC-Schnittstelle freigeben

Am WinLaufen-PC:

1. WinLaufen starten und den Wettkampf öffnen.
2. **Abwicklung → Sprecher-PC… → Verbinden** wählen.
3. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK** bestätigen.
4. Das Abwicklungsfenster öffnen, etwa **Abwicklung → Zeitenprotokolle**.
   Erst dann sendet WinLaufen die Uhrzeit.

Ein bereits verbundener Sprecher-PC kann verbunden bleiben. Grundlage ist das
WinLaufen-Handbuch, Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“.

## 4. In Bridge Control verbinden

Bridge Control ist die Einrichtungsseite für Veranstalter. Sie öffnet sich nach
der Installation; sonst Startmenü → **WinLaufen Web – Bridge Control öffnen**.

1. Unter **Wo läuft WinLaufen?** wählen:
   - **Auf diesem Computer**, wenn WinLaufen Web auf dem WinLaufen-PC läuft, oder
   - **Auf einem anderen Computer**, dann die Adresse aus Schritt 2 eintragen,
     ohne `http://` und ohne Port.
2. Auf **Speichern** klicken.
3. Der Browser fragt nach Benutzer und Passwort: `admin` und das notierte Passwort.
4. Nach wenigen Sekunden wechselt der Zustand auf **Daten aktuell**, und oben
   rechts läuft die Wettkampfzeit.

## 5. Ergebnisse ansehen

1. Startmenü → **WinLaufen Web – Ergebnisanzeige öffnen**.
2. Prüfen, ob die Wettkampfzeit läuft. Ergebnisse erscheinen mit der nächsten
   Zeitnahme in WinLaufen.
3. Für andere Geräte im Netzwerk: die Adresse aus Bridge Control, Abschnitt
   **Live-Ergebnisse im Browser**, weitergeben, zum Beispiel `http://192.168.1.30:44440/`.

Startliste importieren, Anzeige anpassen und Ablauf am Wettkampftag:
[Bedienerhandbuch](BEDIENERHANDBUCH.md).

## Wenn es nicht klappt

| Anzeige | Prüfen |
|---|---|
| Bridge Control: **Keine Verbindung** | In WinLaufen **Abwicklung → Sprecher-PC… → Verbinden** gewählt? Adresse des WinLaufen-PCs richtig? |
| **Keine aktuellen Daten**, keine Uhrzeit | Abwicklungsfenster in WinLaufen geöffnet? |
| Andere Geräte erreichen die Ergebnisse nicht | Gleiches Netzwerk? Windows-Netzwerk als **Privat** eingestellt? |
| Speichern verlangt ein Passwort, das fehlt | Startmenü → **WinLaufen Web – Passwort ändern** |

Weitere Hilfe: [Wenn etwas nicht funktioniert](BEDIENERHANDBUCH.md#14-wenn-etwas-nicht-funktioniert).
