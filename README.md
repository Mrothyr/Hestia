# Hestia

Standalone contacts app for Android, extracted from [Kallisto](https://github.com/Mrothyr/Kallisto).

## Features

- Full contact management (create, edit, delete, merge)
- Favorites and priority contacts
- Private contacts (hidden from system)
- Trash with restore
- Contact search with filters
- VCard backup/restore (AES-GCM encrypted)
- Account-based contact visibility
- Alphabetical scroll index

## Tech Stack

- Kotlin + Jetpack Compose + Material 3 Expressive
- [Forma](https://github.com/Mrothyr/Forma) design system (composite build)
- Room database (private contacts, trash)
- Koin dependency injection
- Compose Destinations navigation
- Min SDK 31 · Compile SDK 37

## Build

```bash
# Forma repo must be at ../forma/
git clone https://github.com/Mrothyr/Forma.git ../forma
./gradlew :app:assembleDebug
```

## License

Proprietary — All rights reserved.
