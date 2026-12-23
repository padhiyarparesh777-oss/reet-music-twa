# Reet Music — Android APK

A self-contained Android WebView shell that bundles the full **Reet Music** PWA inside the APK (`assets/www`), cloned at build time from:

**https://padhiyarparesh777-oss.github.io/**

- Package: `com.reetmusic.app`
- Version: `1.2.0` (`versionCode 3`)
- Min Android: 7.0 (API 24) · compileSdk 36 · targetSdk 34
- Build: AGP 8.9.3 · Gradle 8.11.1 · JDK 17 (zero external Android dependencies)
- Host: `com.reetmusic.app.MainActivity` serving bundled assets from `https://appassets.androidplatform.net/index.html`
- Display: portrait, dark system bars (`#04080e`), native splash screen and retry/offline fallback overlay
- Offline: loads completely offline on first launch (including the demo library); imported songs, photos and playlists live in on-device storage (IndexedDB).

## Releases

- Releases page: **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases**
- v1.2.0 (latest, self-contained WebView APK with bundled PWA + performance fixes): **https://github.com/padhiyarparesh777-oss/reet-music-twa/releases/tag/v1.2.0**
- v1.1.0 was a thin TWA shell that closed on launch and has been removed; v1.2.0 replaces it and installs as an update with the same signing key.

## Building

The APK is built and signed on GitHub Actions (`.github/workflows/build-apk.yml`).
No signing material is stored in this repository. The workflow clones `padhiyarparesh777-oss/padhiyarparesh777-oss.github.io` into `app/src/main/assets/www/` (gitignored) and reads:

| Secret | Meaning |
| --- | --- |
| `REET_KEYSTORE_BASE64` | base64 of the release keystore (`.jks`, PKCS12) |
| `REET_KEYSTORE_PASSWORD` | keystore password |
| `REET_KEY_ALIAS` | key alias (`reetmusic`) |
| `REET_KEY_PASSWORD` | key password (same as keystore password here) |

Each run publishes `ReetMusic-v1.2.0.apk` to the **Releases** page and uploads the APK, `signing-cert.txt` and `apk-sha256.txt` as workflow artifacts.

## Local build (optional)

First copy the PWA files into `app/src/main/assets/www/` (excluding `.git`, `.nojekyll`, and `.well-known`), then with an Android SDK and JDK 17 installed:

```bash
REET_KEYSTORE_FILE=/secure/reet-music-release.jks \
REET_KEYSTORE_PASSWORD='…' REET_KEY_ALIAS=reetmusic REET_KEY_PASSWORD='…' \
gradle assembleRelease
```

If the env vars are missing, Gradle produces an unsigned release APK instead.
