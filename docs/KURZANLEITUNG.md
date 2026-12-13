# Sprecher-Web – Kurzanleitung

Für Zeitnehmer und Vereinshelfer: So installieren Sie Sprecher-Web unter
Windows 11, verbinden es mit WinLaufen oder WinSpringen und rufen die
Ergebnisse im Browser auf. Besondere IT-Kenntnisse brauchen Sie dafür nicht.
Wie Sprecher, Zeitnehmer und Veranstalter im Wettkampf damit arbeiten, steht im
[Bedienerhandbuch](BEDIENERHANDBUCH.md).

**Zeitnahme-PC** heißt hier der Rechner, auf dem WinLaufen oder WinSpringen
läuft. Beide Programme werden auf dieselbe Weise verbunden.

## Welcher Fall passt zu Ihnen?

| | Fall A: auf dem Zeitnahme-PC | Fall B: auf einem eigenen Rechner |
|---|---|---|
| Wofür | einfachster Einstieg | Empfehlung für den regelmäßigen Wettkampfbetrieb |
| Was Sie brauchen | nur den Zeitnahme-PC | den Zeitnahme-PC und einen zweiten Windows-Rechner im selben Netzwerk |
| Vorteil | In Sprecher-Web ist nichts einzutragen. | Der Zeitnahme-PC bleibt unberührt; der Sprecher arbeitet unabhängig von der Zeitnahme. |

Schritte, die nur für Fall B gelten, sind mit **Nur Fall B** gekennzeichnet.

Sie installieren Sprecher-Web **einmal** (Teil 1). Bei jedem Wettkampf
nehmen Sie es danach mit wenigen Handgriffen in Betrieb (Teil 2).

| Nötig für die erste Anzeige | Freiwillig, nach Bedarf |
|---|---|
| Sprecher-Web installieren (einmal) | Startliste importieren (nur WinLaufen) |
| Im Wettkampfprogramm **Sprecher-PC… → Verbinden** | Wettkampfzeit (nur WinLaufen, siehe unten) |
| Nur Fall B: Adresse des Zeitnahme-PCs eintragen | Titel, Ort und Datum der Veranstaltung |
| Ergebnisanzeige öffnen, Adresse weitergeben | Spalten für die Zuschauer, Server im Internet |

LIVE und Ergebnisse funktionieren ohne Startliste und ohne Wettkampfzeit.

## Teil 1: Einmal installieren

Zeitbedarf für Installation und erste Probe: etwa 15 Minuten. Sie brauchen
Administratorrechte auf dem Rechner, in Fall A auf dem Zeitnahme-PC, in Fall B
auf dem eigenen Rechner.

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
Gehen Sie zur Probe einmal Teil 2 durch.

Linux und andere Installationsarten: [Installationsanleitung](INSTALLATION.md#1-installation-aus-dem-releasepaket).

## Teil 2: Bei jedem Wettkampf in Betrieb nehmen

### 1. Rechner einschalten

Schalten Sie die Rechner ein und verbinden Sie sie mit dem Netzwerk am
Wettkampfort. Sprecher-Web startet von selbst.

### 2. Adresse des Zeitnahme-PCs ermitteln (Nur Fall B)

1. Am Zeitnahme-PC: **Einstellungen → Netzwerk und Internet → Eigenschaften**
   des verbundenen Netzwerks.
2. Notieren Sie die **IPv4-Adresse**, zum Beispiel `192.168.1.20`.

Das ist die Adresse des Zeitnahme-PCs, nicht die Adresse der Ergebnisanzeige.
Sie kann sich mit dem Netzwerk ändern. Prüfen Sie sie deshalb nach jedem
Aufbau.

### 3. Im Wettkampfprogramm die Sprecher-PC-Schnittstelle freigeben

Am Zeitnahme-PC, in WinLaufen und WinSpringen gleich:

1. Das Programm starten und den Wettkampf öffnen.
2. **Abwicklung → Sprecher-PC… → Verbinden** wählen.

   <img src="images/winlaufen-menue-sprecher-pc.png" alt="WinLaufen: Menü Abwicklung, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="600">

   In WinSpringen sieht das Menü so aus:

   <img src="images/winspringen-menue-sprecher-pc.png" alt="WinSpringen/NK: Menü Abwicklung mit Weiten- und Notenprotokoll, Untermenü Sprecher-PC mit Verbinden, Trennen und Nachricht" width="600">

3. Die Meldung „Verbindung für Sprecher-PC wird bereitgestellt.“ mit **OK** bestätigen.

   <img src="images/winlaufen-meldung-verbinden.png" alt="WinLaufen: Meldung Verbindung für Sprecher-PC wird bereitgestellt" width="300">

4. Wie gewohnt in der Abwicklung arbeiten. Von dort sendet das Programm die
   Ergebnisse:
   - **WinLaufen:** **Abwicklung → Zeitenprotokolle** (Strg+Z); jede Zeitnahme
     sendet den Stand der Klasse.
   - **WinSpringen:** Jeder Sprung, den Sie im Weiten- und Notenprotokoll mit
     der Eingabetaste bestätigen, sendet den Stand des Durchgangs. Beim
     Laufwettkampf der Nordischen Kombination sendet jede Zielzeit, wie bei
     WinLaufen.

   <img src="images/winlaufen-zeitenprotokolle.png" alt="WinLaufen: Abwicklungsfenster mit Zwischenstand und den Protokollen Start, Ziel und Schießen" width="600">

Ein bereits verbundener Sprecher-PC kann verbunden bleiben; das Programm
beliefert mehrere Empfänger gleichzeitig. Nachlesen im [WinLaufen-Handbuch](referenz/Handbuch%20WinLaufen%2021.0.pdf) (Version 21.0,
Dezember 2026): Kapitel 3.7.6 „Wie funktioniert der Sprecher-PC?“, Seite 42–44,
und Kapitel 4.3.4, Seite 60.

*Bildschirmfotos: WinLaufen 20.0, Menü und Meldungen in 21.0 unverändert; WinSpringen/NK, Demoversion vom Dezember 2026; © Hersteller ([www.winlaufen.de](http://www.winlaufen.de)); Testdateien mit erfundenen Namen.*

### 4. In Bridge Control die Verbindung prüfen

Bridge Control ist die Einrichtungsseite von Sprecher-Web. Öffnen Sie sie am
Rechner mit Sprecher-Web: Startmenü → **Sprecher-Web – Bridge Control öffnen**.

Die Seite führt in nummerierten Schritten durch den Wettkampftag. Hier zählt
Schritt **1 WinLaufen verbinden**. Bridge Control spricht überall von
„WinLaufen“; für WinSpringen gilt alles genauso.

**Fall A:** Unter **Wo läuft WinLaufen?** ist **Auf diesem Computer** schon
gewählt. Hier ist nichts einzutragen.

**Nur Fall B:** Beim ersten Mal und wenn sich die Adresse aus Schritt 2
geändert hat:

1. Unter **Wo läuft WinLaufen?** **Auf einem anderen Computer** wählen und die
   Adresse aus Schritt 2 eintragen, ohne `http://` und ohne Port.
2. In diesem Schritt auf **Speichern** klicken.
3. Der Browser fragt nach Benutzer und Passwort: `admin` und das notierte Passwort.

In beiden Fällen wechselt der Zustand nach wenigen Sekunden auf **Verbunden**.
Liefert WinLaufen die Uhrzeit, steht dort **Daten aktuell**, und oben rechts
läuft die Wettkampfzeit. WinSpringen sendet keine Uhrzeit; dort bleibt es bei
**Verbunden**, und das ist in Ordnung.

   <img src="images/bridge-control-verbunden.png" alt="Bridge Control, Schritt 1 WinLaufen verbinden: Wo läuft WinLaufen, Zustand Verbunden, darunter die Hinweise zum Verbinden in WinLaufen und die aufklappbaren Abschnitte Wettkampf-Zeitzone und Rohdaten aufzeichnen" width="443">

### 5. Neuen Wettkampf ansagen (nur wenn vorher ein anderer lief)

Sprecher-Web erkennt nicht selbst, dass Sie im Programm einen anderen Wettkampf
geöffnet haben, etwa das nächste Springen oder nach dem Sprung den Lauf der
Nordischen Kombination. Damit die Zuschauer keine Ergebnisse des vorigen
Wettkampfs sehen:

1. Erst im Programm den neuen Wettkampf öffnen.
2. In Bridge Control im Schritt **Neuer Wettkampf** auf **Neuer Wettkampf …**
   und dann auf **Neuen Wettkampf beginnen** klicken.

Beim ersten Wettkampf nach der Installation entfällt dieser Schritt. Mehr dazu:
[Mehrere Wettkämpfe nacheinander](BEDIENERHANDBUCH.md#mehrere-wettkämpfe-nacheinander).

### 6. Ergebnisse ansehen und weitergeben

1. Am Rechner mit Sprecher-Web: Startmenü → **Sprecher-Web – Ergebnisanzeige öffnen**.
2. Ergebnisse erscheinen mit der nächsten Zeitnahme oder dem nächsten
   bestätigten Sprung.

   <img src="images/ergebnisanzeige.png" alt="Ergebnisanzeige: LIVE-Tabelle einer Biathlon-Klasse mit Schießen, Gesamtzeit und Rückstand" width="600">

3. Für andere Geräte im Netzwerk: In Bridge Control steht im letzten Schritt
   **Live-Ergebnisse weitergeben** die Adresse **Für andere Geräte im Netzwerk**,
   zum Beispiel `http://192.168.1.30:44440/`. Mit **QR-Code** zeigen, speichern
   oder drucken Sie sie als Aushang; mit **Kopieren** übernehmen Sie sie, etwa
   für eine Nachricht.

   <img src="images/bridge-control-ergebnisadressen.png" alt="Bridge Control: Live-Ergebnisse weitergeben mit der Adresse für andere Geräte im Netzwerk (unkenntlich gemacht), den Schaltflächen Kopieren und QR-Code und darunter http://localhost:44440/" width="443">

Startliste importieren, Anzeige anpassen und den ganzen Wettkampftag
beschreibt das [Bedienerhandbuch](BEDIENERHANDBUCH.md).

## Wettkampfzeit (freiwillig, nur WinLaufen)

Die Ergebnisse kommen auch ohne Wettkampfzeit an. WinSpringen sendet keine
Uhrzeit; dort bleibt die Wettkampfzeit immer leer. Für eine laufende
Wettkampfzeit in Sprecher-Web wählen Sie in WinLaufen unter
**Optionen → Setup → Abwicklung** „PC-Zeit einblenden“, aber nur, wenn kein
Zeitmessgerät die Uhrzeit liefert. Die Einstellung ändert auch die Uhr, die der
Zeitnehmer in der Abwicklung sieht. Liefert ein Zeitmessgerät die Uhrzeit,
entscheidet der Zeitnehmer; ohne „PC-Zeit einblenden“ bleibt in Sprecher-Web
nur die Wettkampfzeit leer. Stellen Sie die Uhrquelle bei der
Wettkampfvorbereitung ein. Einzelheiten:
[Bedienerhandbuch, Wettkampfzeit](BEDIENERHANDBUCH.md#uhrquelle-in-winlaufen).

## Aktualisieren, Passwort, Deinstallieren

- **Aktualisieren:** Gibt es eine neue Version, steht das in Bridge Control
  unten in der Statusleiste. **Jetzt aktualisieren** → **Aktualisierung
  starten**. Fragt der Browser „Diese Website versucht, Sprecher-Web zu
  öffnen.“, **Öffnen** wählen und die Windows-Abfrage bestätigen; ein Fenster zeigt den
  Fortschritt. Ebenso geht es über Startmenü → **Sprecher-Web –
  aktualisieren**.
  Einstellungen, Passwort und Startliste bleiben erhalten. Nicht während eines
  Wettkampfs: Die Live-Anzeige ist dabei etwa eine Minute unterbrochen. Vorher
  in WinLaufen oder WinSpringen **Abwicklung → Sprecher-PC… → Trennen**,
  danach wieder **Verbinden**.
- **Passwort vergessen oder ändern:** Startmenü → **Sprecher-Web – Passwort
  ändern**. Kennen Sie das bisherige Passwort, geht es auch in Bridge Control
  unter **Passwort ändern**.
- **Deinstallieren:** **Einstellungen → Apps → Installierte Apps →
  Sprecher-Web → Deinstallieren**. Die Frage, ob auch Einstellungen und
  Startliste entfernt werden sollen, beantworten Sie mit **Nein**, wenn Sie
  Sprecher-Web später wieder nutzen wollen.

Mehr dazu, auch für Linux: [Installationsanleitung](INSTALLATION.md).

## Wenn es nicht klappt

| Anzeige | Prüfen |
|---|---|
| Bridge Control: **Keine Verbindung** | Im Programm **Abwicklung → Sprecher-PC… → Verbinden** gewählt? In Fall B: Adresse des Zeitnahme-PCs richtig? |
| **Verbunden**, Wettkampfzeit `--:--:--` | Kein Fehler: Die Ergebnisse kommen an. Bei WinSpringen immer so; zu WinLaufen siehe oben. |
| Ergebnisse des vorigen Wettkampfs stehen noch da | Schritt 5: **Neuer Wettkampf** in Bridge Control. |
| Andere Geräte erreichen die Ergebnisse nicht | Gleiches Netzwerk? Steht in Bridge Control unter den Adressen ein Hinweis, folgen Sie ihm. |
| Speichern verlangt ein Passwort, das fehlt | Startmenü → **Sprecher-Web – Passwort ändern** |

Weitere Hilfe: [Hilfe bei Störungen](BEDIENERHANDBUCH.md#hilfe-bei-störungen).
