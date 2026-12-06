# CLAUDE.md

Diese Datei gibt Claude Code (claude.ai/code) Hinweise für die Arbeit mit dem Code in diesem Repository.

androidHockey ist die native Android-App (Kotlin, Jetpack Compose, minSdk 28, compileSdk 37.1, targetSdk 36) zum Web-Backend «hockeyapp» (`../../Web/hockeyapp`, produktiv unter `https://hockeyapp.rolfwalker.ch`). Sie ist der Nachbau der iOS-App `../../iOS/ioshockey` mit denselben Funktionen: Home, Spiele (Liste/Kalender), Tabelle, Statistik (Skorer, Playoffs, Saison, Duelle), Game Center, Teams, Wissen, Geräte, dazu Widgets, Benachrichtigungen und Live-Stand. Kein README. Aktueller Stand und offene Punkte: `HANDOVER.md`.

## Befehle

Gradle-Projekt ohne Android Studio (Kommandozeile reicht). Java 21 (Temurin), Android-SDK unter `~/Library/Android/sdk` (`local.properties`).

```bash
# Release: APK bauen, committen, taggen (v<Version>-<Build>), pushen und als GitHub-Release mit APK veröffentlichen
sh scripts/release.sh 2026120103 "Was ist neu"

# Signierte Release-APK nach ../androidHockey-<Version>-<Build>.apk (Argument setzt versionCode)
sh scripts/build-apk.sh 2026120102

# Debug gegen ein lokales Backend (Emulator erreicht den Mac unter 10.0.2.2), optional wie Release verkleinert
./gradlew assembleDebug -PapiBase=http://10.0.2.2:3100 [-Pminify]
```

- Lokales Backend zum Testen: im hockeyapp-Repo `DATABASE_URL=pglite:<ordner> APP_PIN=<test-pin> npx next dev -p 3100`. Achtung: `next dev` schreibt einen Block in dessen `CLAUDE.md`, danach `git checkout -- CLAUDE.md`.
- Emulator: AVD `hockey_pixel` (Android 16), Start mit `~/Library/Android/sdk/emulator/emulator -avd hockey_pixel`.
- Debug-Build enthält `debug/DebugReceiver` (simuliertes Live-Spiel / Live-Dienst starten, Aufruf siehe Datei) und einen Main-Thread-Wächter (Logcat-Tag `Watchdog`).
- Keine Tests, kein Lint.

## Architektur

Paket `ch.rolfwalker.hockey`, eine App ohne weitere Module.

- `core/`
  - `Models.kt` spiegelt das Backend-JSON wie `Shared/Domain.swift` auf iOS; Status-/Typwerte bleiben Strings, unbekannte Werte `null`, nie erfinden. API-Änderungen im Backend hier nachziehen.
  - `Api.kt`: OkHttp; Auth über das Cookie `hk_device`, gespeichert in `Prefs.deviceToken` (aus `Set-Cookie` bei Login/Touch übernommen), damit App, Widgets und Worker dasselbe Token nutzen. `DiskCache` = Last-known-good-Antworten (Offline-Ersatz), `Logos` = Team-Logos als Bitmaps für Widgets/Benachrichtigungen.
  - `Resource.kt`: Compose-Zustand pro Endpunkt (`{data: T}`) mit Cache-Fallback, `AutoRefresh` lädt periodisch, solange der Screen sichtbar ist.
  - `Session.kt` (`AppState`): Login per Name + PIN, Favorit, Theme, Teamliste, Deep Links `hockey://game/{id}?tab=…`.
  - `Prefs.kt`: SharedPreferences (Einstellungen, Abos, Tracker-Zustand). `Format.kt`: Port von `Format.swift` (Europe/Zurich, de-CH, Resultat-Codes, Teamfarben).
- `ui/`: `Navigation.kt` (5 Tabs wie iOS: Home, Spiele, Tabelle, Statistik, Mehr; `Screen()` = Topbar + Pull-to-Refresh), `Components.kt`, `GameViews.kt`, `screens/`.
- `notify/`: Es gibt keinen Server-Push für Android (das Backend sendet nur APNs und Web Push). Die App verfolgt die Spiele selbst:
  - `Tracker` fragt die abonnierten Teams ab, vergleicht Ereignisse mit dem gespeicherten Stand und meldet je nach Präferenz (gleiche Schlüssel wie `notification_preferences` im Backend) Spielbeginn, Tore, Drittelende, Spielende, Aufstellung.
  - Tor-Ton (`GoalSound`): eigene Tore im Kanal der gewählten Tonart (Standard Toralarm; Kanalton ist unveränderlich, darum je Wahl ein Kanal), Gegentore im Kanal `goals`. Töne selbst synthetisiert: `python3 scripts/make-goal-sounds.py` → `res/raw`.
  - Ein exakter Wecker (`USE_EXACT_ALARM`) 35 Min. vor Anpfiff startet `LiveService` (Foreground-Service `specialUse`). Dieser fragt alle 15 s ab und hält die Live-Benachrichtigung aktuell (Android 16+: «Live Update» mit ProgressStyle über 3 Drittel und Tor-Markern). Er beendet sich selbst, wenn nichts mehr läuft.
  - `PollWorker` (WorkManager, 15 Min.) dient als Sicherheitsnetz, `BootReceiver` plant nach Neustart/Update neu. «Live verfolgen» im Game Center verfolgt einzelne Spiele manuell.
- `update/Updater.kt`: «App-Update» in «Mehr» (roter Punkt am Tab, wenn etwas da ist). Fragt `releases/latest` des öffentlichen Repos `rolfwalker71-commits/AndroidHockey` ab, nimmt die `.apk` mit höherem versionCode (aus Dateiname/Tag), lädt sie und installiert sie per PackageInstaller-Session (Android verlangt eine Bestätigung, einmalig auch «Apps installieren erlauben»). Prüft beim Start höchstens alle 6 h. Für Tests im Debug-Build `-PupdateApi=<url>`.
- `widget/`: Glance-Widgets, je ein Receiver pro iOS-Widget (Spiel, Nächstes Spiel, Live, Letztes Spiel, Tabelle, Spielplan, Übersicht), dazu 4 × 2-Varianten «(breit)» mit grossen Logos für Spiel, Nächstes Spiel, Live, Letztes Spiel und Tabelle. Jede Art hat eine eigene `GlanceAppWidget`-Klasse (Glance findet platzierte Widgets über die Klasse). Höhenangaben der Launcher sind unzuverlässig: Layouts haben feste Zeilenzahlen und Spaltenbreiten statt gemessener Grössen. Ausnahme Spiel-Widgets (`GameCard`, `GameCardWide`): Logogrösse aus `LocalSize` in engen Grenzen, bei niedrigen Widgets kleinere Schrift und eine Zeile weniger. «Automatisch» (`AutoPhase.kt`) wählt die Ansicht selbst auf dem Gerät: Live (ab Anpfiffzeit nach der Uhr, weil der Server das Spiel erst 10–15 Min. später als live meldet; bis dahin 0:0 «Spielbeginn») → 6 h Resultat → ab 24 h vor Anpfiff nächstes Spiel → sonst letzte Resultate; Umschalten per Wecker ohne Aufwecken. «Spieltag» dagegen folgt dem Modus des Servers. Laufende Spiele zeigen alle Spiel-Widgets als `LiveCard` (in jeder Grösse Logo | Stand | Logo, darunter letztes Ereignis und Drittelresultate). Daten aus `/api/widget/team/{id}/{type}` (WidgetVM). Teamwahl pro Widget in `WidgetConfigActivity`, Aktualisierung durch Tracker, Live-Dienst und Worker.

## Konventionen

- Version: `versionName` wie iOS (aktuell 1.1), `versionCode` im Datumsformat `yyyymmddNN` (aktuell 2026120604).
- Signierung: `hockey-release.jks` + `keystore.properties` liegen lokal im Projekt und sind in `.gitignore`. Den Schlüssel sichern: Ohne ihn lassen sich installierte Apps nicht mehr aktualisieren.
- Verteilung: GitHub-Releases (`https://github.com/rolfwalker71-commits/AndroidHockey/releases`), APK als Asset `androidHockey-<Version>-<Build>.apk`. Neue Versionen nur mit demselben Signierschlüssel, sonst scheitert das In-App-Update. Es braucht keine Geräte-Registrierung und kein Play-Store-Konto.
- UI-Sprache Deutsch (Schweizer Schreibweise, kein «ß»), Datum `dd.mm.yyyy`, Zeit `hh:mm`. Code-Kommentare und Commit-Messages Englisch.
