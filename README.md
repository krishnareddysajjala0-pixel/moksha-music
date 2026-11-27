# Moksha Music (Android + Cloudflare R2)

A modern Android music streaming app built with **Kotlin**, **Jetpack Compose**, and **Jetpack Media3 (ExoPlayer)**, designed to stream albums from **Cloudflare R2** with automatic local LRU audio caching.

## Features
- **Cloudflare R2 Streaming:** Fetches `catalog.json` and streams `.m4a` / `.mp3` tracks over HTTPS with range-request seeking.
- **Background Playback:** `MediaSessionService` keeps music playing when the screen is off and provides lock-screen / notification media controls.
- **Smart Storage & Caching:**
  - **Media3 `SimpleCache`** with `LeastRecentlyUsedCacheEvictor` (512 MB cap) caches streamed audio on-device so replays don't re-download data.
  - **Coil** disk cache for album artwork.
  - **Settings / Storage Dialog** to inspect cache size and clear cached audio.
- **Demo Fallback:** If `R2_BASE_URL` isn't configured yet, the app shows sample tracks so you can preview the UI immediately.

## Cloudflare R2 Setup
1. Create a bucket in **Cloudflare R2** (e.g., `moksha-music`).
2. Enable **Public Access** (via `r2.dev` subdomain or a custom domain like `cdn.yourdomain.com`).
3. Upload your album folders and a `catalog.json` (see [`catalog.example.json`](catalog.example.json)):
   ```text
   albums/
     album-01/
       cover.jpg
       01-first-light.m4a
       02-evening-breeze.m4a
   catalog.json
   ```
4. Update `R2_BASE_URL` in [`app/build.gradle.kts`](app/build.gradle.kts):
   ```kotlin
   buildConfigField("String", "R2_BASE_URL", "\"https://pub-xxxx.r2.dev\"")
   ```
5. Build & run in Android Studio (or `./gradlew assembleDebug`).
