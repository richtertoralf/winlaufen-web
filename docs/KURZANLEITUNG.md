# Sprecher-Web – Kurzanleitung

Vom Download bis zum ersten Ergebnis im Browser. Normalfall: Sprecher-Web
(Rolle All-in-One) auf einem Windows-11-Rechner im Netzwerk des WinLaufen-PCs.
Alles Weitere steht im [Bedienerhandbuch](BEDIENERHANDBUCH.md).

Zeitbedarf: etwa 15 Minuten. Sie brauchen Administratorrechte auf dem Rechner
für Sprecher-Web.

## 1. Installieren

1. Öffnen Sie die [Releases-Seite](https://github.com/richtertoralf/winlaufen-web/releases/latest).
2. Laden Sie unter **Assets** die Datei herunter, deren Name auf
   `-windows-x64-setup.exe` endet. Edge meldet dabei: „… wird häufig nicht
   heruntergeladen. Stellen Sie sicher, dass Sie … vertrauen, bevor Sie sie
   öffnen.“ Klicken Sie im Download-Fenster von Edge auf **Downloads** und auf
   der Downloadseite beim Eintrag auf **Beibehalten**.
3. Starten Sie die Datei per Doppelklick.
4. Bestätigen Sie die Windows-Abfrage mit **Ja**.
5. Wählen Sie die Rolle **All-in-One** und klicken Sie auf **Weiter** und **Installieren**.

   <img src="images/setup-rolle.png" alt="Setup-Assistent: Seite Rolle dieses Rechners mit All-in-One, Bridge only und Presentation Node" width="450">

6. **Notieren Sie Benutzer und Passwort** von der Seite „Anmeldung an Bridge
   Control“. Sie erscheinen nur dieses eine Mal.

   <img src="images/setup-anmeldung.png" alt="Setup-Assistent: Seite Anmeldung an Bridge Control mit Benutzer admin, Passwort unkenntlich gemacht" width="450">

7. Setzen Sie das Häkchen „Ich habe Benutzer und Passwort notiert.“ und klicken Sie auf **Weiter**.
   Die Seite „Ergebnis“ zeigt den Bericht der Einrichtung; klicken Sie noch einmal auf **Weiter**.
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

1. WinLaufen starten und den Wettkampf öffnen.
2. **Abwicklung → Sprecher-PC… → Verbinden** wählen.

   <img src="images/winlaufen-menue-sprecher-pc.png" alt="WinLaufen: Menü Abwicklung, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="600">

3. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK** bestätigen.

   <img src="images/winlaufen-meldung-verbinden.png" alt="WinLaufen: Meldung Verbindung für Sprecher-PC wird bereitgestellt" width="300">

4. Für die Zeitnahme wie gewohnt das Abwicklungsfenster öffnen:
   **Abwicklung → Zeitenprotokolle** (Strg+Z). Von dort sendet WinLaufen die
   Ergebnisse.

   <img src="images/winlaufen-zeitenprotokolle.png" alt="WinLaufen: Abwicklungsfenster mit Zwischenstand und den Protokollen Start, Ziel und Schießen" width="600">

**Freiwillig, für die laufende Wettkampfzeit:** In WinLaufen unter
**Optionen → Setup → Abwicklung** „PC-Zeit einblenden“ wählen, und zwar vor dem
Wettkampf, aber nur, wenn kein Zeitmessgerät die Uhrzeit liefert. Die
Einstellung ändert auch die Uhr, die der Zeitnehmer in der Abwicklung sieht;
mit Zeitmessgerät vorher mit dem Zeitnehmer abstimmen. Ohne diese Einstellung
kommen die Ergebnisse trotzdem; nur die Wettkampfzeit bleibt leer. Einzelheiten:
[Bedienerhandbuch, Kapitel 6](BEDIENERHANDBUCH.md#6-winlaufen-verbinden).

Ein bereits verbundener Sprecher-PC kann verbunden bleiben; WinLaufen beliefert
mehrere Empfänger gleichzeitig. Nachlesen im [WinLaufen-Handbuch](referenz/Handbuch%20WinLaufen%2021.0.pdf) (Version 21.0,
Dezember 2026): Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“, Seite 42–44,
und Kapitel 4.3.4, Seite 60.

*Bildschirmfotos: WinLaufen 20.0, Menü und Meldungen in 21.0 unverändert, © Hersteller ([www.winlaufen.de](http://www.winlaufen.de)); Testdatei mit erfundenen Namen.*

## 4. In Bridge Control verbinden

Bridge Control ist die Einrichtungsseite für Veranstalter. Sie öffnet sich nach
der Installation; sonst Startmenü → **Sprecher-Web – Bridge Control öffnen**.

**Sprecher-Web läuft auf dem WinLaufen-PC:** Unter **Wo läuft WinLaufen?** ist
**Auf diesem Computer** schon gewählt. Hier ist nichts einzutragen.

**Sprecher-Web läuft auf einem anderen Rechner:**

1. Unter **Wo läuft WinLaufen?** **Auf einem anderen Computer** wählen und die
   Adresse aus Schritt 2 eintragen, ohne `http://` und ohne Port.
2. Auf **Speichern** klicken.
3. Der Browser fragt nach Benutzer und Passwort: `admin` und das notierte Passwort.

In beiden Fällen wechselt der Zustand nach wenigen Sekunden auf **Verbunden**.
Mit „PC-Zeit einblenden“ steht dort **Daten aktuell**, und oben rechts läuft die
Wettkampfzeit.

   <img src="images/bridge-control-verbunden.png" alt="Bridge Control: Wo läuft WinLaufen, Zustand Daten aktuell, Live-Ergebnisse verbunden" width="600">


## 5. Ergebnisse ansehen

1. Startmenü → **Sprecher-Web – Ergebnisanzeige öffnen**.
2. Ergebnisse erscheinen mit der nächsten Zeitnahme in WinLaufen. Mit
   „PC-Zeit einblenden“ läuft oben die Wettkampfzeit.

   <img src="images/ergebnisanzeige.png" alt="Ergebnisanzeige: LIVE-Tabelle einer Biathlon-Klasse mit Schießen, Gesamtzeit und Rückstand" width="600">

3. Für andere Geräte im Netzwerk: die IPv4-Adresse dieses Rechners mit `:44440`
   weitergeben, zum Beispiel `http://192.168.1.30:44440/`. Die IPv4-Adresse
   finden Sie wie in Schritt 2, hier am Rechner mit Sprecher-Web.

Startliste importieren, Anzeige anpassen und Ablauf am Wettkampftag:
[Bedienerhandbuch](BEDIENERHANDBUCH.md).

## Wenn es nicht klappt

| Anzeige | Prüfen |
|---|---|
| Bridge Control: **Keine Verbindung** | In WinLaufen **Abwicklung → Sprecher-PC… → Verbinden** gewählt? Adresse des WinLaufen-PCs richtig? |
| **Verbunden**, Wettkampfzeit `--:--:--` | Kein Fehler: Die Ergebnisse kommen an. Für die Wettkampfzeit in WinLaufen unter **Optionen → Setup → Abwicklung** „PC-Zeit einblenden“ wählen. |
| Andere Geräte erreichen die Ergebnisse nicht | Gleiches Netzwerk? Windows-Netzwerk als **Privat** eingestellt? |
| Speichern verlangt ein Passwort, das fehlt | Startmenü → **Sprecher-Web – Passwort ändern** |

Weitere Hilfe: [Wenn etwas nicht funktioniert](BEDIENERHANDBUCH.md#14-wenn-etwas-nicht-funktioniert).
