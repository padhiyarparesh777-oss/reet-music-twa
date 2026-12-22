# Reet Music — TWA (Android APK)

A tiny Trusted Web Activity shell that installs **Reet Music** as an Android app.
All the music features live in the PWA hosted at:

**https://padhiyarparesh777-oss.github.io/**

- Package: `com.reetmusic.app`
- Version: `1.1.0` (`versionCode 2`)
- Min Android: 7.0 (API 24) · compileSdk 36 · targetSdk 34
- Build: AGP 8.9.3 · Gradle 8.11.1 · JDK 17
- Launcher: `com.google.androidbrowserhelper.trusted.LauncherActivity` (Android Browser Helper 2.8.0)
- Display: sticky immersive (edge-to-edge water scene), portrait
- Fallback: Custom Tab on the default browser if a TWA-capable browser is unavailable
- Offline: the PWA service worker (`reet-v1.1.0`) caches the shell, so after the first launch the app opens offline; imported songs/photos live in on-device storage (IndexedDB).

## Digital Asset Links

`https://padhiyarparesh777-oss.github.io/.well-known/assetlinks.json` lists this
package with the release signing certificate's SHA-256 fingerprint. Without a
matching entry Chrome would show the page in a Custom Tab instead of a
full-screen Trusted Web Activity.

## Download

- Release page: **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases/tag/v1.1.0**
- Direct APK: **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases/download/v1.1.0/ReetMusic-v1.1.0.apk**
- SHA-256 of the APK: `73c3efdc408ef1934e5652aaf6e473ac2095d8fdd2359f19a8a268fa4a0150b6`

## Building

The APK is built and signed on GitHub Actions (`.github/workflows/build-apk.yml`).
No signing material is stored in this repository. The workflow reads:

| Secret | Meaning |
| --- | --- |
| `REET_KEYSTORE_BASE64` | base64 of the release keystore (`.jks`, PKCS12) |
| `REET_KEYSTORE_PASSWORD` | keystore password |
| `REET_KEY_ALIAS` | key alias (`reetmusic`) |
| `REET_KEY_PASSWORD` | key password (same as keystore password here) |

Each run publishes `ReetMusic-v1.1.0.apk` to the **Releases** page and uploads it
as a workflow artifact.

## Local build (optional)

With an Android SDK and JDK 17 installed:

```bash
REET_KEYSTORE_FILE=/secure/reet-music-release.jks \
REET_KEYSTORE_PASSWORD='…' REET_KEY_ALIAS=reetmusic REET_KEY_PASSWORD='…' \
gradle assembleRelease
```

If the env vars are missing, Gradle produces an unsigned release APK instead.
