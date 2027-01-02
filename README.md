![ALARA — Family Garage](docs/screenshots/feature-graphic.png)

# Alara — Family Garage for Škoda Connect

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.1%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5_%7C_Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)

**Alara** is an independent, open-source Android companion app built around the official **Škoda Connect Public API**. It brings an entire household's Škoda EV, PHEV, and ICE vehicles into a single multi-car garage with smart charging, local trip & carbon analytics, home screen widgets, and serverless multi-cloud sync & sharing.

> **Disclaimer:** Alara is an independent open-source project and is **not** affiliated with, endorsed by, or sponsored by Škoda Auto a.s. All screenshots below use mock demo data.

---

## Screenshots

### RS Dark Theme

| Vehicle Dashboard | Smart Charging & Off-Peak | Fleet Overview |
| :---: | :---: | :---: |
| ![Vehicle Dashboard RS Dark](docs/screenshots/06-vehicle-dashboard-dark.png) | ![Smart Charging RS Dark](docs/screenshots/02-smart-charging-dark.png) | ![Fleet Overview RS Dark](docs/screenshots/07-fleet-overview-dark.png) |

| Driving Data & Activity | Family Garage | Smart Alerts & Multi-Cloud Sync |
| :---: | :---: | :---: |
| ![Driving Data RS Dark](docs/screenshots/03-ev-impact-metrics-dark.png) | ![Family Garage RS Dark](docs/screenshots/04-family-garage-dark.png) | ![Cloud Sync RS Dark](docs/screenshots/05-cloud-sync-sharing-dark.png) |

<details>
<summary><strong>Light Theme Screenshots</strong></summary>

| Vehicle Dashboard | Smart Charging & Off-Peak | Fleet Overview |
| :---: | :---: | :---: |
| ![Vehicle Dashboard Light](docs/screenshots/01-vehicle-dashboard.png) | ![Smart Charging Light](docs/screenshots/02-smart-charging.png) | ![Fleet Overview Light](docs/screenshots/07-fleet-overview.png) |

| Driving Data & EV Impact | Family Garage | Smart Alerts & Multi-Cloud Sync |
| :---: | :---: | :---: |
| ![EV Impact Light](docs/screenshots/03-ev-impact-metrics.png) | ![Family Garage Light](docs/screenshots/04-family-garage.png) | ![Cloud Sync Light](docs/screenshots/05-cloud-sync-sharing.png) |

</details>

---

## Key Features

### Multi-Car Family Garage & Controls
- **Unified multi-account garage:** Manage multiple Škoda vehicles across accounts with horizontal swipe switching and animated car transitions.
- **Remote controls & custom Quick Actions:** Climate control, auxiliary heating/ventilation, start/stop charging, AC current limit, and long-press reorderable quick actions.
- **Smart Climate Schedules:** Automated recurring departure pre-heating and cooling schedules per vehicle.
- **Proactive Smart Alerts:** Timely notifications for unlocked cars left parked, completed charging sessions, low battery (< 15%), and expiring API keys.
- **Home screen widgets:** 4×2 interactive widget and 2×2 compact widget that independently cycle across your cars.
- **Live weather & parking map:** OSMDroid map with Saved Places geofences and Open-Meteo outside temperature.

### Smart Charging, Fleet & Energy Analytics
- **Unified Charge Limit & Off-Peak Scheduling:** Named presets (`Daily 80%`, `Trip 100%`, `Storage 60%`) and Off-peak charging windows with optional *Home / Saved places only* geofencing — uses native API controls on newer EVs/PHEVs and Alara-managed background Start/Stop on older EVs (e.g. CitigoE iV).
- **Fleet Overview:** Household-wide health & security summary, 30-day distance, energy/fuel & service totals, CO₂ saved, and side-by-side EV vs. petrol cost per 100 km.
- **Local Trip & Efficiency Tracking:** Rebuilds trips, weekly kWh/100 km (or L/100 km) trends, and 35-day activity heatmaps from local odometer snapshots with plateau compaction.
- **Dual-Tariff Pricing & EV / ICE Impact:** Peak/off-peak electricity rates (with all-day weekends), multi-currency travel conversion (ECB rates), CO₂ & tailpipe pollutant avoidance (NOx, PM2.5), battery carbon payback, and an **Eco-Score** with streaks & tiered badges.
- **Service & Maintenance Logbook:** Per-car service history, notes, and multi-currency cost tracking, automatically synced across devices.

### Serverless Multi-Cloud Sync & Selective Sharing
- **Zero central backend:** Sync directly to your own **Google Drive** (OAuth 2.0 PKCE, narrow `drive.file` scope), **Microsoft OneDrive** (OAuth 2.0 PKCE + Graph API), **WebDAV** (Nextcloud/OwnCloud/NAS), or a local file.
- **End-to-end encryption:** Optional AES-256-GCM full-file password protection and passphrase-encrypted API key backups.
- **Selective car sharing & owner-enforced View-only mode:** Share specific cars from Garage as dedicated `Alara/alara-share-<name>.json` files (**View-only** omits API keys and hides all remote controls; **Full control** encrypts only the selected keys). Link shared cars from multiple people across different clouds without mixing them into your primary backup.
- **API quota protection & adaptive polling:** Reuses fresh cloud snapshots (< 2 min) across family phones, polls every 15 min in the background, and automatically speeds up to 5 min (charging/unlocked) and 2 min (approaching a virtual charge limit).

---

## Architecture & Modules

Alara follows a modular Kotlin + Jetpack Compose architecture with Material 3 theming (MB Light/Dark & RS Light/Dark) and a custom 24×24 automotive vector icon set:

```text
app/                 # Navigation, WorkManager sync, Cloud Sync backends, Widgets, Help & Metrics UI
core/
  common/            # Shared formatters & utilities
  model/             # Domain models, snapshot compaction, trip & efficiency analytics
  network/           # Retrofit + OkHttp Škoda Public API client & rate-limit tracking
  storage/           # DataStore, EncryptedSharedPreferences (Keystore), local JSON stores
  data/              # VehicleRepository, caching, Open-Meteo weather client
  ui/                # Design system, themes, custom AppIcons, reusable Compose components
feature/
  onboarding/        # API key onboarding flow
  garage/            # Garage screen, account management, debug Developer card
  vehicle/           # Vehicle dashboard, charging, climate, service & schedules
tools/
  mock-api/          # Local mock Škoda Public API server for development
  fake-cloud/        # Local fake Google Drive & OneDrive server for E2E sync testing
```

---

## Building & Local Setup

### Prerequisites
- Android Studio (Ladybug / Meerkat+) or JDK 17 + Android SDK (compileSdk 37, minSdk 27)

### Optional OAuth Configuration (`local.properties`)
The app builds and runs out of the box without cloud OAuth keys. To enable native Google Drive or OneDrive sign-in in your own build, add to `local.properties` (gitignored):

```properties
GOOGLE_DRIVE_CLIENT_ID=<your-android-oauth-client-id>.apps.googleusercontent.com
ONEDRIVE_CLIENT_ID=<your-entra-public-client-id>
```

### Build & Run Tests
```bash
# Run JVM unit tests (snapshot compaction & cloud sync isolation)
./gradlew :core:model:test :app:testDebugUnitTest

# Build & install debug APK
./gradlew :app:installDebug

# Build minified release bundle (.aab)
./gradlew :app:bundleRelease
```

### Local Mock API & Fake Cloud Harness
- `tools/mock-api/` provides a local mock Škoda Public API server (`http://10.0.2.2:8080/` from the Android Emulator) with demo VINs (`TMBDEMO0000000001`–`0003`).
- `tools/fake-cloud/` provides a local Google Drive v3 / Microsoft Graph v1.0 emulator for testing multi-cloud sharing end-to-end in debug builds.

---

## Install & Try Alara

- **Google Play (Closed Testing):**
  1. Join the open testers group: [alara-testers@googlegroups.com](https://groups.google.com/g/alara-testers)
  2. Opt in and install from Google Play: [Join Closed Testing](https://play.google.com/apps/testing/cc.cybercake.alara)
- **Direct APK (Android 8.1+ / API 27+):**
  Download the latest signed APK from [GitHub Releases](https://github.com/DanzakFromEurope/alara/releases/latest) (includes a daily update check in Settings).

---

## Developer & Demo Mode

Want to preview Alara without a Škoda Connect API key or cloud account?
- Open **Settings** and tap the **Alara Version** card **7 times** to unlock **Developer settings**.
- Tap **Load demo garage** to populate 3 offline demo vehicles with interactive local controls (Climate, Charging, Charge Limit), 30-day trip & efficiency history, Fleet Overview, and tire replacement reminders.
- Tap **Exit demo mode** anytime to cleanly remove all demo data (demo vehicles are always excluded from Cloud Sync).

---

## Privacy & License

- **Privacy Policy:** [docs/privacy.html](docs/privacy.html) — zero analytics, zero ads, zero developer servers.
- **License:** Licensed under the [Apache License 2.0](LICENSE).
- **Development:** Built with Kotlin, Jetpack Compose, and AI-assisted development workflows — architecture, product design, API integration, testing, and Google Play publishing managed end-to-end.
