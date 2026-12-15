# Features for Telephony App

Features removed from Hestia (contact manager) because they belong in the telephony/dialer app.

## Priority Contacts (DND Bypass)

**What:** Mark contacts as "priority" so they ring through Do Not Disturb.

**Previous implementation in Hestia:**
- `SharedPreferences` key `priority_contacts_set` — Set of contact IDs and phone numbers
- `PriorityContactsScreen` — dedicated management screen with search, add/remove
- Per-contact toggle in `ContactDetailsScreen` personalization section
- Settings navigation in `SettingsScreen` and `ContactManagementScreen`

**What the telephony app needs to implement:**
- Priority contact storage (SharedPreferences or Room DB)
- `isPriorityContact(contactId, phoneNumber)` check with phone number normalization
- UI: management screen (list, add, remove, search)
- UI: per-contact toggle (in call log detail or contact detail)
- Integration with Android `NotificationManager.setNotificationPolicy()` or `ACCESS_NOTIFICATION_POLICY` permission to actually bypass DND
- Consider using `ContactsContract.Groups` instead of SharedPreferences for sync support

**Data access:** The telephony app can read Hestia's favorites via `ContactsContract.Contacts.STARRED`.

## Custom Ringtone per Group

**What:** Separate ringtone for priority contacts and/or favorites.

**What the telephony app needs to implement:**
- Settings: ringtone picker for priority contacts
- Settings: ringtone picker for favorites (optional — could use "favorites as priority" toggle)
- `RingtoneManager.ACTION_RINGTONE_PICKER` intent for selection
- On incoming call: check if caller is priority/favorite → override ringtone via `InCallService` or `ConnectionService`

**Note:** Per-contact custom ringtone (`ContactsContract.Contacts.CUSTOM_RINGTONE`) remains in Hestia as it's a contact property, not telephony behavior.

## Favorites as Priority Toggle

**What:** Treat all starred/favorite contacts as priority contacts (DND bypass).

**Implementation hint:** In `isPriorityContact()`, additionally check `ContactsContract.Contacts.STARRED` for the caller.
