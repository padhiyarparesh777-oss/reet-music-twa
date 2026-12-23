# Reet Music — Android APK

A self-contained Android WebView shell that bundles the full **Reet Music** PWA inside the APK (`assets/www`), cloned at build time from:

**https://padhiyarparesh777-oss.github.io/**

- Package: `com.reetmusic.app`
- Version: `1.3.0` (`versionCode 4`)
- Min Android: 7.0 (API 24) · compileSdk 36 · targetSdk 34
- Build: AGP 8.9.3 · Gradle 8.11.1 · JDK 17 (zero external Android dependencies)
- Host: `com.reetmusic.app.MainActivity` serving bundled assets from `https://appassets.androidplatform.net/index.html`
- Display: portrait, dark system bars (`#04080e`), native splash screen and retry/offline fallback overlay
- Offline: loads completely offline on first launch (including the demo library); imported songs, photos and playlists live in on-device storage (IndexedDB).
- Phone songs: auto-imports the device library via `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (Android 7–12) and streams audio + album art through `https://appassets.androidplatform.net/__native/...` with HTTP Range support — files are never copied.
- Reet AI: on-device sections plus optional online search (Apple Music previews, Wikipedia, free AI answer) when the user asks; can be turned off in Settings.

## Releases

- Releases page: **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases**
- v1.3.0 (latest, automatic phone song import + streaming, online Reet AI, same fast frosted UI): **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases/tag/v1.3.0**
- v1.2.0 was the self-contained WebView APK with bundled PWA + performance fixes; v1.3.0 installs as an update over it (same signing key and package).

## Building

The APK is built and signed on GitHub Actions (`.github/workflows/build-apk.yml`).
No signing material is stored in this repository. The workflow clones `padhiyarparesh777-oss/padhiyarparesh777-oss.github.io` into `app/src/main/assets/www/` (gitignored) and reads:

| Secret | Meaning |
| --- | --- |
| `REET_KEYSTORE_BASE64` | base64 of the release keystore (`.jks`, PKCS12) |
| `REET_KEYSTORE_PASSWORD` | keystore password |
| `REET_KEY_ALIAS` | key alias (`reetmusic`) |
| `REET_KEY_PASSWORD` | key password (same as keystore password here) |

Each run publishes `ReetMusic-v1.3.0.apk` to the **Releases** page and uploads the APK, `signing-cert.txt` and `apk-sha256.txt` as workflow artifacts.

## Local build (optional)

First copy the PWA files into `app/src/main/assets/www/` (excluding `.git`, `.nojekyll`, and `.well-known`), then with an Android SDK and JDK 17 installed:

```bash
REET_KEYSTORE_FILE=/secure/reet-music-release.jks \
REET_KEYSTORE_PASSWORD='…' REET_KEY_ALIAS=reetmusic REET_KEY_PASSWORD='…' \
gradle assembleRelease
```

If the env vars are missing, Gradle produces an unsigned release APK instead.
