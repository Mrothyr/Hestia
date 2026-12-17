# Privacy Statement — Hestia

## Overview

Hestia is a contact management app that prioritizes user privacy. It operates entirely on-device with no data collection, tracking, or telemetry.

## Data Handling

### What Hestia accesses
- **Contacts** (`READ_CONTACTS`, `WRITE_CONTACTS`) — to display, edit, and manage your address book via the Android system ContactsProvider.
- **Phone** (`CALL_PHONE`) — to initiate calls directly from contact details.
- **Camera** (`CAMERA`) — to capture contact photos, only when you choose to take a photo for a contact avatar.
- **Storage** (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`) — for backup file import/export on Android 12 and below. On Android 13+, scoped storage is used instead.
- **Notifications** (`POST_NOTIFICATIONS`) — to show backup completion notifications.

### Network usage
Hestia's only network communication is fetching **website favicons** for web communities you configure. These are loaded via DuckDuckGo's icon service (`icons.duckduckgo.com`) using the Coil image library. Only the domain name of the community URL is sent — no contact data, no personal information. DuckDuckGo states that they do not track users.

### What Hestia does NOT do
- **No tracking or analytics.** Zero telemetry, zero crash reporting, zero usage statistics.
- **No advertising.** No ad networks, no ad identifiers.
- **No cloud sync.** Hestia does not sync contacts to any server. Cloud-synced contacts (e.g. Google) are managed by Android's own sync framework, not by Hestia.
- **No data sharing with third parties.** Contact data is never sent to external services.

## Data Storage

### System ContactsProvider
Hestia reads and writes contacts through the standard Android ContactsProvider (`content://com.android.contacts`). This is the same database used by all contact apps on the device. Hestia does not maintain a separate copy of your contacts.

### Shadow Account
Hestia creates an invisible account (`net.meekorah.shadow`) in the system ContactsProvider for:
- **Trash** — deleted contacts are kept for 30 days before permanent removal.
- **Companion contacts** — enrichment data (tags, metadata) stored alongside system contacts.

Shadow contacts are not visible to other apps under normal circumstances. The account is configured with `UNGROUPED_VISIBLE = 0` and `GROUP_VISIBLE = 0`. Access from other apps in the Meekorah ecosystem is controlled via Android `signature`-level permissions.

### Preferences
App settings (theme, layout preferences, filter configuration) are stored in Android `SharedPreferences` on-device. They can be exported/imported as a JSON file at the user's discretion.

### Backups
- **Standard backups** are VCard 3.0 (`.vcf`) files saved to a location you choose.
- **Encrypted backups** use AES-256-GCM encryption with a password you set. The password is stored in `SharedPreferences` on-device and never transmitted.
- **Automatic backups** are saved to a local folder you select, with configurable retention (number of versions kept).
- Backup files remain entirely under your control. Hestia never uploads them anywhere.

## Permissions Detail

| Permission | Purpose | When Requested |
|------------|---------|----------------|
| `READ_CONTACTS` | Display your contact list | On first launch |
| `WRITE_CONTACTS` | Create, edit, delete contacts | On first launch |
| `CALL_PHONE` | Direct call from contact details | When you tap a phone number |
| `CAMERA` | Take contact photo | When you choose camera for avatar |
| `POST_NOTIFICATIONS` | Backup completion alerts | On Android 13+ |
| `READ_EXTERNAL_STORAGE` | Import backup files (Android ≤12) | When importing |
| `WRITE_EXTERNAL_STORAGE` | Export backup files (Android ≤12) | When exporting |
| `INTERNET` | Load web community favicons via Coil | Granted automatically (normal permission) |
| `ACCESS_NETWORK_STATE` | Check connectivity for favicon loading | Granted automatically (normal permission) |

## Open Source

Hestia's source code is fully auditable. Every permission use, every data access, and every storage operation can be verified by reading the source.

## Contact

For privacy questions or concerns, refer to the project's GitHub repository.
