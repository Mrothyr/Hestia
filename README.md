# Hestia

A modern, privacy-first contacts app for Android built with Jetpack Compose and Material 3 Expressive.

Extracted from [Kallisto](https://github.com/Mrothyr/Kallisto) as a standalone contact manager.

## Features

### Contact Management
- Create, edit, delete, and merge contacts
- Full-text search with configurable matching modes (starts-with / exact)
- Alphabetical scroll index with haptic feedback
- Multiple view modes: list, photo list, grid
- Swipe actions (call, message, copy number, delete, share, block)
- Contact notes and reminders
- QR code generation and sharing

### Organization
- Favorites with drag-to-reorder grid and list views
- Tag-based filtering with AND/OR/exclusive modes
- Account-based contact visibility
- Duplicate detection and merge
- Cross-account contact transfer (SIM, device, Google, etc.)
- Contact management card with storage overview

### Privacy & Security
- Trash with 30-day retention and restore
- Contact filter with biometric authentication
- Shadow account for invisible contact storage
- Hide contacts from other apps
- Block numbers with configurable behavior (decline / silent ring)
- Blocklist import/export (CSV)

### Backup & Restore
- VCard 3.0 export/import
- AES-256-GCM encrypted backups (`.vcf.enc`)
- Automatic backups with configurable retention
- Companion contact data preservation
- App settings backup/restore (JSON)
- Backward-compatible with Kallisto and Rivo backup formats

### Personalization
- Material You dynamic theming with 13 palette variants
- AMOLED dark mode
- 11 avatar shapes (circle, squircle, heart, gem, sunny, etc.)
- Colorful and gradient avatar styles with smart contrast
- Configurable card roundness and transition animations
- Typography customization (font family, size)
- Frosted glass blur effects (Android 12+)
- Predictive back gesture animations
- Own profile / Me card

### Localization
- English (default) and German
- Per-app language selection (Android 13+)
- RTL layout support

## Tech Stack

| Component | Technology |
|-----------|------------|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 Expressive |
| Design System | [Forma](https://github.com/Mrothyr/Forma) (composite build) |
| DI | Koin |
| Navigation | Compose Destinations |
| Serialization | kotlinx.serialization |
| Image Loading | Coil |
| QR Code | ZXing |
| Min SDK | 31 (Android 12) |
| Target SDK | 37 |

## Build

```bash
# Clone Forma alongside Hestia
git clone https://github.com/Mrothyr/Forma.git ../forma

# Debug build
./gradlew :app:assembleDebug

# Custom Forma path
./gradlew :app:assembleDebug -PformaDir=/path/to/Forma

# Run tests
./gradlew testDebugUnitTest
```

Build output is redirected to `~/.gradle-builds/Hestia/` to keep the source tree clean.

## Project Structure

```
app/src/main/java/net/meekorah/hestia/
├── data/           # Backup, shadow account, data layer
├── domain/         # Models, interfaces, business logic
├── presentation/   # Compose UI (screens, components, theme)
└── util/           # Preferences, utilities
```

See [AGENTS.md](AGENTS.md) for detailed architecture documentation.

## Documentation

| Document | Purpose |
|----------|---------|
| [AGENTS.md](AGENTS.md) | Architecture, build, conventions, system docs |
| [CLAUDE.md](CLAUDE.md) | AI assistant workflow guidance |
| [Shadow Account](app/src/main/java/net/meekorah/hestia/data/shadow/README.md) | Shadow ContactsProvider system |
| [Localization Principles](docs/localization-principles.md) | i18n conventions for all projects |
| [Forma Localization Plan](docs/forma-localization-plan.md) | Forma i18n migration analysis |
| [Telephony Features](TELEPHONY_FEATURES.md) | Features moved to telephony app |

## Privacy

Hestia is designed with privacy as a core principle:

- **Minimal network use** — only fetches web community favicons via DuckDuckGo; no analytics, no APIs
- **No tracking or telemetry** — zero analytics, zero data collection
- **No cloud sync** — all data stays on device (or in accounts you configure)
- **Local-only backups** — encrypted backups are stored where you choose
- **Open source** — every line of code is auditable

See [PRIVACY.md](docs/PRIVACY.md) for the full privacy statement.

## License

Proprietary — All rights reserved.

© 2025-2026 Hestia Project
