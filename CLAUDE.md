# CLAUDE.md

Diese Datei gibt Claude Code (claude.ai/code) Hinweise für die Arbeit mit dem Code in diesem Repository.

androidHockey ist die native Android-App (Kotlin, Jetpack Compose, minSdk 28, compileSdk 37.1, targetSdk 36) zum Web-Backend «hockeyapp» (`../../Web/hockeyapp`, produktiv unter `https://hockeyapp.rolfwalker.ch`). Sie ist der Nachbau der iOS-App `../../iOS/ioshockey` mit denselben Funktionen: Home, Spiele (Liste/Kalender), Tabelle, Statistik (Skorer, Playoffs, Saison, Duelle), Game Center, Teams, Wissen, Geräte, dazu Widgets, Benachrichtigungen und Live-Stand. Kein README.

## Befehle

Gradle-Projekt ohne Android Studio (Kommandozeile reicht). Java 21 (Temurin), Android-SDK unter `~/Library/Android/sdk` (`local.properties`).

```bash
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
  - Ein exakter Wecker (`USE_EXACT_ALARM`) 35 Min. vor Anpfiff startet `LiveService` (Foreground-Service `specialUse`). Dieser fragt alle 15 s ab und hält die Live-Benachrichtigung aktuell (Android 16+: «Live Update» mit ProgressStyle über 3 Drittel und Tor-Markern). Er beendet sich selbst, wenn nichts mehr läuft.
  - `PollWorker` (WorkManager, 15 Min.) dient als Sicherheitsnetz, `BootReceiver` plant nach Neustart/Update neu. «Live verfolgen» im Game Center verfolgt einzelne Spiele manuell.
- `widget/`: Glance-Widgets, je ein Receiver pro iOS-Widget (Spiel, Nächstes Spiel, Live, Letztes Spiel, Tabelle, Spielplan, Übersicht). Daten aus `/api/widget/team/{id}/{type}` (WidgetVM). Teamwahl pro Widget in `WidgetConfigActivity`, Aktualisierung durch Tracker, Live-Dienst und Worker.

## Konventionen

- Version: `versionName` wie iOS (aktuell 1.1), `versionCode` im Datumsformat `yyyymmddNN` (aktuell 2026120101).
- Signierung: `hockey-release.jks` + `keystore.properties` liegen lokal im Projekt und sind in `.gitignore`. Den Schlüssel sichern: Ohne ihn lassen sich installierte Apps nicht mehr aktualisieren.
- Verteilung: APK direkt (Sideload). Es braucht keine Geräte-Registrierung und kein Play-Store-Konto.
- UI-Sprache Deutsch (Schweizer Schreibweise, kein «ß»), Datum `dd.mm.yyyy`, Zeit `hh:mm`. Code-Kommentare und Commit-Messages Englisch.
