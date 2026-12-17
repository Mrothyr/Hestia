# Forma Localization Plan

Analysis and migration plan for adding i18n support to the Forma UI library.

## Current State

Forma has **zero** string resource files. All user-visible text is hardcoded English.

## Inventory of Hardcoded Strings

### 1. Composable Default Parameters (13 strings)

These are the most impactful — they appear in every consuming app unless explicitly overridden.

| File | Line | String | Component | Purpose |
|------|------|--------|-----------|---------|
| `FormaDialogs.kt` | 200 | `"Close"` | `FormaDialog` | Close button label |
| `FormaDialogs.kt` | 571 | `"Confirm"` | `FormaConfirmationDialog` | Confirm button label |
| `FormaDialogs.kt` | 572 | `"Cancel"` | `FormaConfirmationDialog` | Dismiss button label |
| `FormaDialogs.kt` | 1057 | `"OK"` | `FormaDatePickerDialog` | Confirm button label |
| `FormaDialogs.kt` | 1058 | `"Cancel"` | `FormaDatePickerDialog` | Dismiss button label |
| `FormaTopBar.kt` | 34 | `"Back"` | `FormaMenuTopAppBar` | Back button content description |
| `FormaTopBar.kt` | 66 | `"Back"` | `FormaTopAppBar` | Back button content description |
| `FormaScrollToTop.kt` | 45 | `"Scroll to top"` | `FormaScrollToTopButton` | FAB content description |
| `FormaNumberPicker.kt` | 18 | `"Select number"` | `FormaNumberPickerDialog` | Dialog title |
| `FormaExpressiveUI.kt` | 645 | `"Selected"` | `FormaListItem` | Accessibility (selected state) |
| `FormaExpressiveUI.kt` | 928 | `"Select option"` | `FormaSelectListItem` | Accessibility (select action) |
| `FormaExpressiveUI.kt` | 1239 | `"Selected"` | `FormaPreviewTile` | Accessibility (selected state) |
| `FormaExpressiveUI.kt` | 1734 | `"Selected"` | `FormaColorSwatchRow` | Accessibility (selected swatch) |

### 2. Avatar Shape Names (36 strings)

`FormaExpressiveAvatarShape` enum in `FormaAvatarShape.kt` (lines 79–114). Each entry has a `label: String` field used as the display name in `FormaAvatarShapeSelectorRow`.

| ID | Label | ID | Label |
|----|-------|----|-------|
| 0 | Squircle | 18 | 6-sided cookie |
| 1 | Circle | 19 | 7-sided cookie |
| 2 | Square | 20 | 9-sided cookie |
| 3 | Slanted | 21 | 12-sided cookie |
| 4 | Arch | 22 | 4-leaf clover |
| 5 | Semicircle | 23 | 8-leaf clover |
| 6 | Oval | 24 | Burst |
| 7 | Pill | 25 | Soft burst |
| 8 | Triangle | 26 | Boom |
| 9 | Arrow | 27 | Soft boom |
| 10 | Fan | 28 | Flower |
| 11 | Diamond | 29 | Puffy |
| 12 | Clamshell | 30 | Puffy diamond |
| 13 | Pentagon | 31 | Ghost-ish |
| 14 | Gem | 32 | Pixel circle |
| 15 | Sunny | 33 | Pixel triangle |
| 16 | Very sunny | 34 | Bun |
| 17 | 4-sided cookie | 35 | Heart |

### 3. Voicemail Detection (Behavioral Bug)

`FormaAvatar.kt` line 386 detects voicemail contacts by comparing the display name against hardcoded strings:
- `"Voicemail"` (English)
- `"Messagerie vocale"` (French)
- `"Poczta głosowa"` (Polish)

**Problem:** This breaks for every unlisted locale. Each new language requires a code change.

### 4. Non-Translatable (No Action Needed)

| File | String | Reason |
|------|--------|--------|
| `FormaFloatingBar.kt:96` | `"${value.roundToInt()} dp"` | Technical unit |
| `FormaExpressiveUI.kt:1409,1449` | `"R"` | Single-letter avatar preview |

## Migration Plan

### Phase 1: Infrastructure (non-breaking)

1. **Create `forma/src/main/res/values/strings.xml`** with `forma_` prefixed keys:
   ```xml
   <string name="forma_action_close">Close</string>
   <string name="forma_action_confirm">Confirm</string>
   <string name="forma_action_cancel">Cancel</string>
   <string name="forma_action_ok">OK</string>
   <string name="forma_content_desc_back">Back</string>
   <string name="forma_content_desc_scroll_to_top">Scroll to top</string>
   <string name="forma_content_desc_selected">Selected</string>
   <string name="forma_content_desc_select_option">Select option</string>
   <string name="forma_dialog_select_number">Select number</string>
   ```

2. **Create `forma/src/main/res/values-de/strings.xml`** (and other locales as needed).

3. **Create a shape label lookup function:**
   ```kotlin
   @Composable
   fun FormaExpressiveAvatarShape.localizedLabel(): String =
       stringResource(labelResId)
   
   // Add to enum: val labelResId: Int
   ```

### Phase 2: Deprecate String Parameters (source-breaking, mitigated)

For each Composable with hardcoded default:

**Before:**
```kotlin
@Composable
fun FormaConfirmationDialog(
    confirmLabel: String = "Confirm",
    dismissLabel: String = "Cancel",
    ...
)
```

**After:**
```kotlin
@Composable
fun FormaConfirmationDialog(
    confirmLabel: String = stringResource(R.string.forma_action_confirm),
    dismissLabel: String = stringResource(R.string.forma_action_cancel),
    ...
)
```

**Breaking change analysis:**
- Callers that pass their own label: **not affected** (same `String` type).
- Callers that rely on the English default: **behavior change** — they now get the localized string instead. This is the desired outcome.
- **No signature change** — same parameter type, same name. Only the default value changes.
- **This is not a compile-breaking change.** Existing code compiles without modification. It's a behavioral change: previously-English defaults now follow the device locale.

### Phase 3: Fix Voicemail Detection (API change)

**Before:**
```kotlin
@Composable
fun FormaAvatar(
    name: String,
    ...
)
// internally checks: name in listOf("Voicemail", "Messagerie vocale", ...)
```

**After:**
```kotlin
@Composable
fun FormaAvatar(
    name: String,
    isVoicemail: Boolean = false,
    ...
)
```

**Breaking change:** New parameter with default value → **not compile-breaking**. Apps that set `isVoicemail = true` get the icon; the string-based fallback can be kept temporarily with `@Deprecated` for backward compatibility, then removed.

### Phase 4: Avatar Shape Labels (enum change)

**Option A — Resource ID on enum (preferred):**
```kotlin
enum class FormaExpressiveAvatarShape(
    val id: Int,
    val label: String,        // kept for backward compat
    val labelResId: Int,       // new
    ...
)
```
Compose code uses `stringResource(shape.labelResId)`. Old `shape.label` still works but is English-only.

**Option B — Lookup map:**
Keep enum unchanged, add an external `@Composable` extension function that maps `id` → `stringResource(...)`. Avoids touching the enum at all.

**Recommendation:** Option B for minimal disruption. The enum is a stable API surface.

## Breaking Change Summary

| Change | Compile-breaking? | Behavior-changing? | Mitigation |
|--------|-------------------|-------------------|------------|
| Add `strings.xml` to Forma | No | No | Additive |
| Change default param values to `stringResource(...)` | No | Yes (English → localized) | This is the goal |
| Add `isVoicemail` param | No | No (default = false) | Old detection kept as fallback |
| Add `labelResId` to enum | No | No | Old `label` field unchanged |
| Extension function for shape labels | No | No | Additive |

**Conclusion: No compile-breaking changes required.** The migration can be done in a single Forma version bump. The only behavioral change is that default labels follow the locale instead of being English — which is the intended outcome.

## Hestia Impact

After Forma is localized:
- Hestia can **remove** its own overrides for Forma defaults (e.g. it currently passes `stringResource(R.string.action_cancel)` to `FormaConfirmationDialog` — after migration, the Forma default handles this).
- Hestia's shape name translations (e.g. `settings_interface_avatar_shape_squircle`) can delegate to Forma's localized labels or keep its own for customization.
- The `isVoicemail` flag should be set from Hestia's contact loading logic where the contact type is known.

## Priority Order

1. **Phase 1** — string resources infrastructure (prerequisite for everything else)
2. **Phase 2** — default parameter migration (highest user impact)
3. **Phase 3** — voicemail fix (bug fix, not just i18n)
4. **Phase 4** — shape labels (lowest priority, Hestia already has its own translations)
