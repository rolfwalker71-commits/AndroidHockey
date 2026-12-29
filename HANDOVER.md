# androidHockey – Übergabe

Stand: 06.12.2026 17:19

## Ziel
Native Android-App (Kotlin, Compose) zum Web-Backend «hockeyapp», Nachbau der iOS-App.
Repo: https://github.com/rolfwalker71-commits/AndroidHockey (öffentlich). Befehle und Architektur stehen in `CLAUDE.md`.

## Erledigter Stand (Version 1.1 / Build 2026120604)
- Veröffentlichung: GitHub-Release `v1.1-2026120604` (APK, icon.png). Installierte Apps aktualisieren sich über Mehr → App-Update.
- **Tor-Ton** (`notify/GoalSound.kt`, Karte «Tor-Ton» in den Benachrichtigungen): Toralarm (Standard), Sirene,
  Fanfare, Standardton, Ton vom Handy, Stumm. Gegentore im Kanal `goals` mit Standardton.
  **Geprüft** im Emulator: Karte (Darkmode), Auswahl, Vorschau startet die Wiedergabe, Kanalwechsel,
  Testbenachrichtigung läuft über den gewählten Kanal; Töne sind in der Release-APK enthalten.
  **Nicht geprüft:** Klang auf einem echten Gerät, «Ton vom Handy», Tor in einem echten Live-Spiel.
- **Widget «Automatisch»** (`widget/AutoPhase.kt`, 2 × 2 und breit): Live → Resultat → nächstes Spiel → letzte Resultate.
  **Geprüft** im Emulator mit simuliertem Live-Spiel und verstellter Uhr.
  **Nicht geprüft:** echtes Live-Spiel, Phasenwechsel über Stunden auf einem echten Gerät.
- **Live-Karte** (`LiveCard` in `widget/Widgets.kt`): grosse Logos, Stand in der Mitte, darunter Ereignis und Drittelresultate;
  gilt für alle Spiel-Widgets mit laufendem Spiel. **Geprüft** im Emulator (klein und breit, echtes Live-Spiel HCAP–FRI vom 06.12.2026).
  Das «Automatisch»-Widget schaltet ab Anpfiffzeit auf Live (`Auto.runningByClock`), **nicht geprüft** über einen echten Anpfiff.
- **Live-Karte ohne Grössenabhängigkeit** (Samsung: Widget fiel nach Minuten auf ein kleineres Layout zurück): `LiveCard` nutzt kein
  `LocalSize` mehr, die Logos füllen den verbleibenden Platz per Gewicht (`FlexLogo`), Texte haben feste Grösse. Vermutete Ursache: Glance
  liefert ein Layout pro gemeldeter Grösse und der Launcher wählt später eine kleinere Variante. **Ursache nicht auf dem Samsung bestätigt.**
  Logos etwas kleiner als in Build 2026120602. Im Emulator geprüft.
- **Live-Karte einheitlich** (Build 2026120604, nach Vorlage von Rolf): in jeder Grösse Logo links, Stand mit Schüssen in der Mitte, Logo rechts, Kürzel leicht angehoben, darunter Ereignisbanner. **Nur kompiliert, im Emulator nicht gesehen**, Grössen auf dem Samsung ungeprüft; ob das Zurückfallen auf ein kleineres Layout behoben ist, ist unbestätigt.
- **Live-Karte grösser** (Samsung-Rückmeldung): kleines Widget mit Logos wie «Nächstes Spiel» und grossem Resultat darunter,
  breites Widget mit Logos bis 110 dp und Resultat in der Mitte. Ereignistexte lesbar auf Deutsch (`goalLine` in `widget/Widgets.kt`,
  z. B. «1. Drittel beendet» statt `period_end`). Im Emulator geprüft; **Grössen auf dem Samsung nicht gesehen**.
- **Tabelle:** Logos grösser (44 dp, im Emulator geprüft), Buchstaben in den Formpunkten zentriert (geprüft).
- **Logo-Hintergrund im Darkmode** (Pixel: einzelne Logos behielten im Widget nach dem Wechsel einen weissen Hintergrund): Jedes Logo trägt
  die Kartenfarbe (hell/dunkel) jetzt selbst, zusätzlich werden die Widgets beim Hell/Dunkel-Wechsel neu gesendet, solange der App-Prozess läuft.
  Die Logo-Dateien sind transparent, die genaue Ursache im Launcher ist **nicht bestätigt**. **Weder kompiliert noch auf einem Gerät geprüft.**
- **Darkmode und grössere Widgets** (seit Build 2026120501): im Emulator geprüft.

## Offene Punkte
- Matchuhr: Die API liefert `period`/`clock`, aber `docs/SIHF.md` im Backend nennt kein eigenes Uhrfeld von SIHF.
  Geprüft am laufenden Spiel HCAP–FRI (06.12.2026): Die API lieferte das Drittel («1. Drittel»), aber **keine Spielminute**.
- Es gibt keine Tests und kein Lint.

## Nächste Schritte
1. Entscheiden, ob die Spielminute weiter gesucht wird (SIHF liefert sie offenbar nicht) oder weggelassen bleibt.
2. Tor-Ton und Widget «Automatisch» auf dem Handy beobachten.

## Entscheidungen
- Die Tor-Töne sind selbst synthetisiert (`scripts/make-goal-sounds.py`), damit keine fremden Rechte betroffen sind.
- Je Tonwahl ein eigener Benachrichtigungskanal, weil Android den Ton eines Kanals nicht ändern lässt.
- Keine selbst weiterlaufende Matchuhr in der App: lieber nichts anzeigen als eine erfundene Zeit.
