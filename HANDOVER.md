# androidHockey – Übergabe

Stand: 05.12.2026 09:35

## Ziel
Native Android-App (Kotlin, Compose) zum Web-Backend «hockeyapp», Nachbau der iOS-App.
Repo: https://github.com/rolfwalker71-commits/AndroidHockey (öffentlich). Befehle und Architektur stehen in `CLAUDE.md`.

## Erledigter Stand (Version 1.1 / Build 2026120502)
- Veröffentlichung: GitHub-Release `v1.1-2026120502` (APK, icon.png). Installierte Apps aktualisieren sich über Mehr → App-Update.
- **Tor-Ton** (`notify/GoalSound.kt`, Karte «Tor-Ton» in den Benachrichtigungen): Toralarm (Standard), Sirene,
  Fanfare, Standardton, Ton vom Handy, Stumm. Gegentore im Kanal `goals` mit Standardton.
  **Geprüft** im Emulator: Karte (Darkmode), Auswahl, Vorschau startet die Wiedergabe, Kanalwechsel,
  Testbenachrichtigung läuft über den gewählten Kanal; Töne sind in der Release-APK enthalten.
  **Nicht geprüft:** Klang auf einem echten Gerät, «Ton vom Handy», Tor in einem echten Live-Spiel.
- **Widget «Automatisch»** (`widget/AutoPhase.kt`, 2 × 2 und breit): Live → Resultat → nächstes Spiel → letzte Resultate.
  **Geprüft** im Emulator mit simuliertem Live-Spiel und verstellter Uhr.
  **Nicht geprüft:** echtes Live-Spiel, Phasenwechsel über Stunden auf einem echten Gerät.
- **Darkmode und grössere Widgets** (seit Build 2026120501): im Emulator geprüft.

## Offene Punkte
- Matchuhr: Die API liefert `period`/`clock`, aber `docs/SIHF.md` im Backend nennt kein eigenes Uhrfeld von SIHF.
  **Nie an einem laufenden Spiel geprüft.**
- Es gibt keine Tests und kein Lint.

## Nächste Schritte
1. Während eines Live-Spiels Drittel und Minute in Widget und Game Center mit der echten Matchuhr vergleichen.
2. Tor-Ton und Widget «Automatisch» auf dem Handy beobachten.

## Entscheidungen
- Die Tor-Töne sind selbst synthetisiert (`scripts/make-goal-sounds.py`), damit keine fremden Rechte betroffen sind.
- Je Tonwahl ein eigener Benachrichtigungskanal, weil Android den Ton eines Kanals nicht ändern lässt.
- Keine selbst weiterlaufende Matchuhr in der App: lieber nichts anzeigen als eine erfundene Zeit.
