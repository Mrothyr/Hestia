# Hestia — Agent & Developer Guide

## Project Overview

Hestia is a standalone Android contacts app extracted from [Kallisto](https://github.com/Mrothyr/Kallisto). It manages contacts, favorites, groups/tags, backup/restore, and integrates with the Android system ContactsProvider.

**Package:** `net.meekorah.hestia`
**Min SDK:** 31 (Android 12) · **Compile/Target SDK:** 37
**Version:** 1.0.0
**License:** Proprietary — All rights reserved.

## Architecture

```
app/src/main/java/net/meekorah/hestia/
├── data/
│   ├── backup/          # VCard export/import, AES-256-GCM encryption
│   └── shadow/          # Shadow account system (invisible ContactsProvider storage)
├── domain/
│   ├── interface/       # Repository interfaces
│   ├── label/           # Label/tag management logic
│   ├── model/           # Data classes (Contact, PhoneNumberEntry, etc.)
│   ├── profile/         # Own-profile / Me-card logic
│   └── repository/      # ContactsRepository (system ContactsProvider access)
├── presentation/
│   ├── components/      # Reusable Compose components (ContactListView, HestiaAvatar, etc.)
│   ├── navigation/      # Compose Destinations navigation setup
│   ├── screens/
│   │   ├── contacts/    # Contact list, detail, edit screens + ViewModel
│   │   ├── favorites/   # Favorites grid/list
│   │   ├── main/        # Main scaffold with tabs
│   │   ├── search/      # Search screen
│   │   └── settings/    # All settings screens + ViewModels
│   └── theme/           # Theme configuration
├── util/                # PreferenceManager, ContactUtils, formatters
└── HestiaApp.kt         # Application class, Koin DI setup
```

## Key Systems

### Shadow Account (`data/shadow/`)
An invisible account (`net.meekorah.shadow`) in the Android ContactsProvider used for trash, companion contacts, and cross-app data sharing. See `data/shadow/README.md` for full documentation.

Key concepts:
- **Claims:** Multi-app ownership via `claimed_by` metadata rows. `claimContact()` / `releaseContact()` / `cleanupUnclaimed()`.
- **Tags:** Group-based categorization (e.g. `hestia.trash`). Convention: `{app}.{purpose}`.
- **Companion contacts:** Shadow copies of system contacts with Hestia-specific enrichments.
- **Per-contact preferences (`hestia.prefs`):** `ContactPrefsManager` stores view counts, last-viewed timestamps, preferred phone/email/SIM, and last-used number as lightweight Shadow raw contacts tagged `hestia.prefs`, aggregated with the real contact.

### Backup System (`data/backup/`)
- `ContactBackupManager` — VCard 3.0 export/import with optional AES-256-GCM encryption.
- `QrCodeUtils.parseVCard()` / `parseAllVCards()` — standalone vCard 2.1/3.0/4.0 parser with line folding, quoted-printable, full field mapping.
- Supports automatic backups with configurable retention count.
- Companion contact data embedded as Base64-encoded JSON in `X-HESTIA-COMPANION-DATA`.
- Backward-compatible: reads legacy magic bytes from Kallisto (`KALLISTO-VCF`) and Rivo (`RIVO-VCF`).

### Forma Design System
[Forma](https://github.com/Mrothyr/Forma) is included as a composite build. All UI components use `Forma*` equivalents (`FormaText`, `FormaListItem`, `FormaAvatar`, etc.) instead of raw Material 3.

## Build

```bash
# Default: Forma at ../forma/
./gradlew :app:assembleDebug

# Custom Forma path
./gradlew :app:assembleDebug -PformaDir=C:/path/to/Forma

# Unit tests
./gradlew testDebugUnitTest

# Build dir is redirected to ~/.gradle-builds/Hestia/ (not in-tree)
```

**Note:** The signing config reads `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` from environment variables. Falls back to debug keystore.

## Localization

- Default locale: English (`values/strings.xml`)
- German translation: `values-de/strings.xml`
- `generateLocaleConfig = true` — Android 13+ per-app language selection
- `android:supportsRtl="true"` — RTL layout support enabled
- All UI strings use `stringResource(R.string.*)` or `pluralStringResource(R.plurals.*)`
- See `docs/localization-principles.md` for i18n conventions

## Testing

```bash
./gradlew testDebugUnitTest -PformaDir=C:/path/to/Forma
```

Tests are in `app/src/test/`. `testOptions { unitTests.returnDefaultValues = true }` is set so Android stub classes return defaults instead of throwing.

Test suites:
- `ConnectorRegistryTest` — connector registration and lookup
- `CompanionMergeTest` — merge logic for companion contacts
- `ShadowContactTest` — ShadowContact data class behavior
- `VCardFormatTest` — VCard export format verification
- `T9UtilsTest` — T9/keypad search matching

## Conventions

### Code Style
- Kotlin, Jetpack Compose throughout
- No hardcoded user-visible strings — use string resources
- Use numbered placeholders (`%1$s`, `%2$d`) — never positional-only
- Use `<plurals>` for count-dependent text — not `_one`/`_count` string pairs
- `start`/`end` not `left`/`right` in layouts (RTL support)
- Internal sentinels are centralized in `Contact.Companion` (`SENTINEL_UNNAMED`, `SENTINEL_UNKNOWN`, `isSentinelOrBlank()`, `isValidContactName()`); UI layer replaces them via `stringResource()`

### Rules
- Do not create or modify files in the Forma repo from this project. Forma changes happen in the Forma repo.
- Always run `compileDebugKotlin` after code changes before reporting success.
- Never commit `.env`, keystore files, or `settings.local.json`.
- Shadow account internals (`addTag`, `removeTag`, `setMetadata`, `getMetadata`) are `internal` visibility — do not expose them.

### Git
- Commit messages: conventional commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`)
- Main branch: `main`

### Dependencies
- DI: Koin (`koinInject`, `koinViewModel`)
- Navigation: Compose Destinations (`@Destination<RootGraph>`)
- Serialization: `kotlinx.serialization` (JSON for settings backup, contact snapshots)
- Image loading: Coil
