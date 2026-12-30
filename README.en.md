<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <img src="assets/logo-light.png" width="104" alt="OctoProbe logo">
  </picture>
</p>

<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/wordmark-dark.svg">
    <img src="assets/wordmark-light.svg" width="260" alt="OctoProbe">
  </picture>
</h1>

<p align="center"><a href="README.md">简体中文</a> ｜ English</p>

A small Android tool for probing the reachability of GitHub-related endpoints: it concurrently visits 30 hosts and breaks each request down into DNS / TCP / TLS / HTTP timings, so you can see which stage is slow.
It doubles as my sandbox for experimenting with **Material 3 Expressive** components and motion (spring press feedback, shape morphing, morph switch, collapsible top bar, radial-exit splash, etc.).

> Not an official GitHub product; not affiliated with GitHub, Inc.

## Features

- **30 sites in 7 categories**: web / API / static assets / files / images / packages / services
- **Staged timing**: DNS → TCP → TLS → HTTP; total latency above 1500 ms is marked as "slow"
- **Configurable probing**: concurrency (default 8; 2/4/8/12), per-site timeout (default 6 s; 3/6/10), interval (default 15 s; 5/15/30/60 s or 5 min) and an auto-check toggle
- **Overview**: hero card with progress ring and counts for ok / slow / error / down; filter by status
- **Per site**: status badge, four-segment timing strip, latency sparkline; tap to expand staged timings, resolved IP and error message
- **Collapsible top bar**: collapses on scroll; on Android 12+ the content is blurred in-place with two chained small-radius `BlurEffect` passes under the bar (0.5 dp hairline at the bottom edge); older versions fall back to a translucent tint
- **Theme**: selectable seed color, light / dark / system, Material You dynamic color toggle
- **Settings**: auto-check, show stage strip, haptic feedback, interval, concurrency, timeout, seed color, theme
- **Fonts**: Google Sans Flex for body, Google Sans Flex Rounded for titles; CJK glyphs fall back to the system font

## Build

Requirements: JDK 17, Android SDK (compileSdk / targetSdk 37, minSdk 26).

```bash
./gradlew assembleDebug     # debug build
./gradlew assembleRelease   # non-debuggable build (smaller, AOT-compiled on install, smoother cold start)
```

- The `release` variant is not debuggable and is not minified; it is signed with the local debug keystore, so it is for personal installation only — **not** for store distribution.
- `android.enableResourceOptimizations=false` in `gradle.properties` is required: with AGP 9.5.1 the resource optimization step produces an empty APK (no `AndroidManifest.xml`) for non-debuggable variants. AGP prints a deprecation warning for this flag; it can be ignored.
- The debug and release APKs share the same resources (fonts, graphics, resource table); the differences are `android:debuggable` and the `ui-tooling` debug dependency.

## License

- Code: [Apache License 2.0](LICENSE)
- Fonts: Google Sans Flex / Google Sans Flex Rounded, SIL Open Font License 1.1 (used unmodified)
  - `licenses/OFL-GoogleSansFlex.txt`, Copyright 2022 The Google Sans Flex Project Authors
  - Source: <https://github.com/googlefonts/googlesans-flex> (official Google Fonts repository)
- Dependencies: Jetpack Compose, AndroidX, Kotlin, kotlinx.coroutines (Apache-2.0)
- Overscroll bounce: `ui/BounceOverscroll.kt` rewritten after [Mochi Compose](https://github.com/feice11/mochi-compose)'s overscroll implementation (Apache-2.0), whose design derives from [Cresto](https://github.com/Nevodev/Cresto) (Apache-2.0)

## Privacy

The app only performs local network probes (DNS resolution, TCP/TLS connect, HTTP requests). It **collects and reports nothing** — no accounts, no analytics, no ads.