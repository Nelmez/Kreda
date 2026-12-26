# Kreda

A fast, good-looking Android client for the Polish school diary used through eduVULCAN.
Independent app — not affiliated with VULCAN sp. z o.o.

## Features
- **Start**: the lesson happening now (with a progress bar), average, today's plan, new grades, upcoming tests and homework
- **Plan**: week switcher, swipe between days, substitutions and cancellations highlighted
- **Oceny**: per-subject averages, grade distribution, period switch, grade details (weight, category, comment, proposed/final)
- **Wiadomości**: inbox with search, unread badges, HTML messages, attachments (only if the account has eduVULCAN Premium; the server refuses otherwise)
- **Więcej**: attendance (percentage ring, absences, sending usprawiedliwienia), tests, homework, notes, settings
- **Frekwencja per przedmiot** with how many lessons you can still miss before dropping below 50%
- **Kalkulator ocen**: try out grades, or see what you need for a target average
- **Writing and replying to messages**
- **Notifications** for new grades, messages and timetable changes (Ustawienia → Powiadomienia; checked about every 30 min)
- **"Czy mogę to opuścić?"**: tap a lesson in Plan to see what missing it does to your frekwencja, or pick several lessons and check them together
- **Home screen widgets**: current/next lesson, the day's plan, latest grades, upcoming tests and homework, frekwencja
- **Plan for Storm**: other apps you approve (Storm) can read the cached plan through `content://app.kreda.timetable/lessons`,
  guarded by the runtime permission `app.kreda.permission.READ_TIMETABLE`
- Offline cache (encrypted), light/dark/Material You, several students per account, demo mode

## Install and updates
Download the APK from the [latest release](https://github.com/Nelmez/Kreda/releases/latest) and open it on the phone.
After that the app checks that release on every start (and from Ustawienia → Sprawdź aktualizacje), downloads the
new APK and opens Android's installer. Android asks you to confirm every update, and the first time to allow
installs from Kreda.

## Sign-in
"Zaloguj przez eduVULCAN" opens the real eduvulcan.pl login page in a WebView. Once you're signed in, the app
reads the short-lived tokens from `eduvulcan.pl/api/ap` and registers this phone with the diary's mobile API
(`register/jwt`, `CertificateType: RSA_PEM`). It does that with an RSA-2048 key created in Android Keystore. The app
never sees your password. Every API request is signed with that key: SHA256withRSA over `vCanonicalUrl` (the path
only, no query) + `Digest` + `vDate`, with keyId = MD5 of the public key PEM.
There's also a manual fallback: paste the contents of `/api/ap`.

## Build
```sh
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest    # protocol tests + screenshots in app/build/screenshots
```
Needs JDK 17+ and the Android SDK (API 36).

## Releasing
Bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, push, then:
```sh
./release.sh "What changed"
```
Release builds are signed with `~/.android/debug.keystore` on the build machine. Keep a backup of that file: an APK
signed with any other key will not install over an existing copy.

## Caveat
The mobile API is private and reverse-engineered, so Vulcan can change it at any time. Sending absence excuses
and messages has only been tried in demo mode.
