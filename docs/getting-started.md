# Getting Started with Hestia

## Installation

### From Source
```bash
git clone https://github.com/Mrothyr/Hestia.git
git clone https://github.com/Mrothyr/Forma.git
cd Hestia
./gradlew :app:assembleDebug
```
The APK is generated at `~/.gradle-builds/Hestia/app/outputs/apk/debug/app-debug.apk`.

### From Release
Download the latest APK from the [Releases](https://github.com/Mrothyr/Hestia/releases) page and install it.

## First Launch

1. **Permissions** — Hestia asks for Contacts and Phone permissions. Both are required for core functionality.
2. **Contacts load** — your existing contacts from all accounts (Google, SIM, device) appear immediately.
3. **Onboarding** — a brief introduction to the app's features.

## Core Concepts

### Contacts Tab
The main view showing all your contacts in an alphabetical scrollable list.

- **Search** — tap the search icon or pull down to filter by name or number.
- **Alphabet sidebar** — touch and drag the right-side letter index to jump quickly.
- **Swipe actions** — swipe left or right on a contact for quick actions (configurable in Settings → Swipe Actions).
- **Multi-select** — long-press a contact to enter selection mode, then tap others to select.
- **View modes** — switch between list, photo list, and grid view via the toolbar.

### Favorites Tab
A grid of your most-used contacts with drag-to-reorder.

- **Add favorites** — tap the + button, search for a contact, pick a number.
- **Top Favorite** — the first favorite gets a special hero badge.
- **Quick actions** — tap to call, long-press for options.

### Contact Details
Tap any contact to see their full profile:

- **Call / Message / Video** — action buttons at the top.
- **Social apps** — installed messenger buttons (WhatsApp, Telegram, Signal, etc.).
- **Personalization** — custom ringtone, QR code, visibility toggle.
- **Privacy** — block/unblock, hide from other apps.
- **Notes** — add personal notes and reminders.
- **Tags** — assign tags for filtering.

### Contact Edit
Create or edit contacts with fields for:
- Name (first, middle, last, nickname)
- Phone numbers (multiple, with type labels)
- Email addresses
- Postal addresses
- Organizations (company, title, department)
- Important dates (birthday, anniversary, custom)
- Websites and relations
- Community profiles (forums, with screen names)
- Notes

## Tags & Filtering

Tags are labels you can assign to contacts for organization and filtering.

- **Automatic tags** — Hestia auto-generates tags from messenger links, cities, countries, and organizations.
- **Custom tags** — create your own in Settings → Manage Tags.
- **Filter chips** — when enabled, filter chips appear above the contact list for one-tap filtering.
- **Filter modes** — OR (any tag matches), AND (all tags must match), Exclusive (only that tag).
- **Auth-protected filters** — optionally require biometric authentication to view or change filter settings.

## Backup & Restore

### Manual Backup
Settings → Backup & Restore:
- **Export Contacts** — saves all contacts as a `.vcf` file.
- **Export Encrypted** — same, but AES-256-GCM encrypted (`.vcf.enc`). Set a password first.
- **Import** — restore from `.vcf` or `.vcf.enc` files.

### Automatic Backup
- Enable in Settings → Backup & Restore → Automatic Backups.
- Choose a local folder and retention count.
- Hestia creates a timestamped backup whenever contacts change.
- Optional encryption for automatic backups.

### App Settings Backup
- Export/import all app preferences (theme, layout, filters) as a JSON file.

## Trash

When enabled (Settings → Trash), deleted contacts are kept for 30 days before permanent removal.

- View trash: Settings → Trash → View Trash
- Restore: tap the restore icon on any trashed contact
- Delete permanently: tap the delete icon, or use "Empty Trash" to clear all

## Contact Management

Settings → Manage Contacts provides tools for:

- **Duplicate detection** — finds contacts sharing names or numbers.
- **Merge** — combine duplicate contacts, preserving all data.
- **Transfer** — move contacts between SIM, device, and cloud accounts.
- **Standardize numbers** — normalize phone number formatting.

## Personalization

Hestia offers extensive UI customization:

| Setting | Location |
|---------|----------|
| Theme mode (light/dark/system) | Settings → Interface |
| Material You colors | Settings → Interface |
| AMOLED dark mode | Settings → Interface |
| Avatar shape (11 options) | Settings → Avatars & Cards |
| Avatar style (colorful/gradient/plain) | Settings → Avatars & Cards |
| Card roundness | Settings → Interface |
| Transition animations | Settings → Interface |
| Typography (font, size) | Settings → Interface |
| Blur effects | Settings → Interface |
| Swipe actions | Settings → Swipe Actions |

## Keyboard Shortcuts

For devices with physical keyboards or during development:

| Shortcut | Action |
|----------|--------|
| Long-press home icon | App shortcuts (Settings, New Contact) |

## Language

Hestia supports English and German. On Android 13+, you can set the app language independently of the system language in Android Settings → Apps → Hestia → Language.
