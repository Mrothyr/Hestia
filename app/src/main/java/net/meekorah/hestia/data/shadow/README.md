# Shadow Contacts — Invisible Account im System-ContactsProvider

## Überblick

Shadow Contacts ist ein unsichtbarer Kontaktspeicher im Android-System-ContactsProvider.
Apps des Meekorah-Ökosystems (Hestia, Kallisto, Hermes etc.) können dort temporäre,
gelöschte oder spezielle Kontakte ablegen, ohne dass diese in normalen Kontaktlisten erscheinen.

## Architektur

```
┌──────────────────────────────────────────────────┐
│              Android ContactsProvider             │
│                                                   │
│  ┌─────────────┐  ┌──────────┐  ┌─────────────┐ │
│  │ Google-Acc.  │  │ Shadow   │  │ WhatsApp    │ │
│  │ (sichtbar)  │  │ Account  │  │ (sichtbar)  │ │
│  │             │  │ (hidden) │  │             │ │
│  └─────────────┘  └──────────┘  └─────────────┘ │
└──────────────────────────────────────────────────┘
        ▲                ▲               ▲
        │                │               │
   Kontakte-App     Meekorah-Apps    WhatsApp
```

**Account-Type:** `net.meekorah.shadow`
**Account-Name:** `Shadow Store`

### Unsichtbarkeit

- `UNGROUPED_VISIBLE = 0` → ungegruppte Kontakte unsichtbar
- `GROUP_VISIBLE = 0` → Shadow-Gruppen unsichtbar
- `SHOULD_SYNC = 0` → kein Sync
- `TYPE_KEEP_SEPARATE` → keine Auto-Aggregation mit echten Kontakten

## Dateistruktur

| Datei | Zweck |
|-------|-------|
| `ShadowAuthenticatorService.kt` | Stub-Authenticator (Android-Pflicht für Custom Accounts) |
| `ShadowSyncService.kt` | Stub-SyncAdapter (Android-Pflicht, No-Op) |
| `ShadowAccountManager.kt` | Account-Erstellung, Sichtbarkeits-Config, Constants |
| `ShadowContact.kt` | Data class: rawContactId, tags, metadata, contact |
| `ShadowContactsManager.kt` | CRUD-API für Shadow-Kontakte |
| `ContactPrefsManager.kt` | Per-Kontakt-Präferenzen (Views, bevorzugte Nummern/E-Mail/SIM) als leichtgewichtige Shadow Raw Contacts |
| `TrashMigrationHelper.kt` | Einmalige Migration legacy Room DB → Shadow (self-contained, liest DB direkt) |

## API-Referenz

### ShadowContactsManager

```kotlin
// Kontakt in Shadow ablegen
addToShadow(contact: Contact, tag: String, metadata: Map<String, String>): Long?

// Shadow-Kontakt löschen (mit Safety-Check)
removeFromShadow(rawContactId: Long): Boolean

// Alle Shadow-Kontakte abfragen, optional nach Tag filtern
queryShadowContacts(tag: String? = null): List<ShadowContact>

// Nach original_id suchen
getShadowContactByOriginalId(originalId: String, tag: String?): ShadowContact?

// Tags verwalten
addTag(rawContactId: Long, tag: String): Boolean
removeTag(rawContactId: Long, tag: String): Boolean

// Custom Metadata (Key-Value via MIME Type)
setMetadata(rawContactId: Long, key: String, value: String)
getMetadata(rawContactId: Long): Map<String, String>

// Gruppe finden oder erstellen
findOrCreateGroup(tag: String): Long?
```

### ShadowAccountManager

```kotlin
ensureAccountExists()   // Idempotent: Account anlegen falls nötig
accountExists(): Boolean
```

## Tag-Konvention

Format: `{appname}.{purpose}`

| Tag | App | Zweck |
|-----|-----|-------|
| `hestia.trash` | Hestia | Gelöschte Kontakte (Papierkorb) |
| `hestia.prefs` | Hestia | Per-Kontakt-Präferenzen (Aufrufzähler, bevorzugte Nummer/E-Mail/SIM) |
| `kallisto.incoming` | Kallisto | Eingehende Anrufer ohne Kontakt |
| `hermes.outgoing` | Hermes | Ausgehende Nachrichten-Empfänger |

## Metadata (Custom MIME Type)

MIME: `vnd.net.meekorah.shadow/metadata`

| Spalte | Inhalt |
|--------|--------|
| DATA1 | Key |
| DATA2 | Value |
| DATA3 | Detail (optional) |

Reservierte Keys:
- `original_id` — Original-Kontakt-ID vor dem Löschen
- `trashed_at` — Zeitstempel des Löschvorgangs
- `source_app` — App, die den Shadow-Kontakt erstellt hat
- `created_at` — Erstellungszeitpunkt des Shadow-Kontakts
- `contact_json` — Vollständiges Contact-Objekt als JSON (für verlustfreie Wiederherstellung)

## Multi-App-Zugriff

### Voraussetzungen

1. Gleicher Signing-Key (für `signature`-Permissions)
2. `uses-permission android:name="android.permission.READ_CONTACTS"`
3. `uses-permission android:name="android.permission.WRITE_CONTACTS"`
4. Eigener `ShadowAuthenticatorService` registriert (Redundanz für Account-Überlebensfähigkeit)

### Zugriffsmuster

```kotlin
// RawContacts abfragen
contentResolver.query(
    ContactsContract.RawContacts.CONTENT_URI,
    projection,
    "${RawContacts.ACCOUNT_TYPE} = ?",
    arrayOf("net.meekorah.shadow"),
    null
)

// Eigene Tags/Gruppen erstellen
val values = ContentValues().apply {
    put(Groups.TITLE, "kallisto.incoming")
    put(Groups.ACCOUNT_NAME, "Shadow Store")
    put(Groups.ACCOUNT_TYPE, "net.meekorah.shadow")
    put(Groups.GROUP_VISIBLE, 0)
}
contentResolver.insert(Groups.CONTENT_URI, values)
```

### Zukunft: Shared Library

Geplant: `net.meekorah.shadow-sdk` mit:
- Authenticator + SyncAdapter (redundant in jeder App)
- `ShadowContactsClient` — High-Level API
- Account überlebt Einzel-Deinstallationen sicher

## Verifikation

```bash
# Shadow-Account vorhanden?
adb shell dumpsys account | grep "net.meekorah.shadow"

# Shadow-Kontakte auflisten
adb shell content query --uri content://com.android.contacts/raw_contacts \
  --where "account_type='net.meekorah.shadow'"

# Shadow-Gruppen anzeigen
adb shell content query --uri content://com.android.contacts/groups \
  --where "account_type='net.meekorah.shadow'"

# Metadata-Rows lesen
adb shell content query --uri content://com.android.contacts/data \
  --where "mimetype='vnd.net.meekorah.shadow/metadata'"
```

## Sicherheitshinweis

Der Shadow-Account liegt im **System-ContactsProvider**. Jede App mit `READ_CONTACTS`-Permission
kann ihn prinzipiell lesen. Die deklarierten `signature`-Permissions schützen zukünftige eigene
APIs, nicht den ContactsProvider selbst. Schutz basiert auf:

1. **Unsichtbarkeit** — Standard-Apps zeigen Shadow-Kontakte nicht
2. **Praktische Obskurität** — Account-Type muss bekannt sein
3. **Keine sensiblen Daten** — nur Kontaktdaten, die ohnehin im ContactsProvider lagen
