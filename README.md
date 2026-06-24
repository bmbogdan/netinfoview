<div align="center">

<img src="docs/assets/icon.webp" width="96" alt="NetInfoView icon" />

# NetInfoView

A clean, modern Android app that shows your network connection at a glance and gives you the essential diagnostic tools to troubleshoot it — Ping, Traceroute, and DNS — all in one place.

Built with **Jetpack Compose** and **Material 3**, edge-to-edge, light/dark themes.

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
&nbsp;Kotlin&nbsp;·&nbsp;Jetpack Compose&nbsp;·&nbsp;Material 3

</div>

## Screenshots

| Network info | Ping | Traceroute |
|:---:|:---:|:---:|
| ![Info](docs/screenshots/01-info.png) | ![Ping](docs/screenshots/02-ping.png) | ![Traceroute](docs/screenshots/03-trace.png) |

| DNS diagnostics | About |
|:---:|:---:|
| ![DNS](docs/screenshots/04-dns.png) | ![About](docs/screenshots/05-about.png) |

## Features

- **Live network info** — connection status, active transports (Wi‑Fi / Cellular / Ethernet / VPN), metered vs. unmetered, captive‑portal detection, and approximate up/down bandwidth.
- **Wi‑Fi security** — SSID, security type, and encryption (requires Location permission on Android 10+).
- **IP addresses** — all local addresses with IPv4 / IPv6 filtering and one‑tap copy.
- **Quick Ping** — ping any host or IP with transmit/receive counts, packet loss, and min/avg/max latency.
- **Traceroute** — hop‑by‑hop route to a destination with per‑hop RTT.
- **DNS diagnostics** — view current DNS servers and run lookups against the system resolver or a custom server (e.g. `1.1.1.1`), with query timing.
- **Share** — export a summary of your network state to any app.

## Tech stack

| Area | Choice |
|------|--------|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Min / Target SDK | 24 / 36 |
| Build | Gradle (Kotlin DSL), AGP 8.12, Kotlin 2.0.21 |
| Networking | `ConnectivityManager`, coroutines, system `ping`/`traceroute`, raw DNS over UDP |

Application ID: `eu.mihaibadea.netinfoview`

## Project structure

```
app/src/main/java/eu/mihaibadea/netinfoview/
├── MainActivity.kt          # Entry point, edge-to-edge + theme
├── network/
│   ├── NetworkMonitor.kt     # ConnectivityManager observation
│   ├── PingRunner.kt         # Ping via system binary
│   ├── TracerouteRunner.kt   # Hop-by-hop traceroute
│   └── DNSDiagnostics.kt     # System & custom DNS lookups
└── ui/
    ├── NetworkInfoScreen.kt  # Main Compose screen
    └── theme/                # M3 tokens: Color, Type, Spacing, Shape, Theme
```

## Building

Gradle requires **JDK 17** (newer JDKs are rejected by the Android Gradle Plugin):

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"

# Debug APK
./gradlew assembleDebug

# Install on a connected device/emulator
./gradlew installDebug
```

## Permissions

| Permission | Why |
|------------|-----|
| `INTERNET` | Ping, traceroute, and DNS queries |
| `ACCESS_NETWORK_STATE` | Read connection status and transports |
| `ACCESS_WIFI_STATE` | Read Wi‑Fi details |
| `ACCESS_FINE_LOCATION` | Required to read Wi‑Fi SSID / security on Android 10+ |

## Releasing

A signed Play Store bundle is produced with the `play-release-bundle` workflow:

```bash
./gradlew bundleRelease \
  -PRELEASE_STORE_FILE="$HOME/AI-Projects/keystore/keystore.jks" \
  -PRELEASE_STORE_PASSWORD='…' \
  -PRELEASE_KEY_ALIAS='…' \
  -PRELEASE_KEY_PASSWORD='…'
```

The artifact lands at `app/build/outputs/bundle/release/app-release.aab`. Remember to bump `versionCode` in `app/build.gradle.kts` before each upload.

## License

Released under the [MIT License](LICENSE). © 2026 Mihai Badea.
