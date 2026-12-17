# Localization Principles

Shared guidelines for Hestia, Forma, and related projects.
These principles apply to Android-native and future Compose Multiplatform targets.

## 1. Source of Truth

- **English is the default locale.** `values/strings.xml` (or `composeResources/values/strings.xml` for KMP) is both the development language and the fallback for untranslated strings.
- **One canonical string per concept.** Avoid duplicating the same label under different keys. If two screens show "Cancel", they share `action_cancel`.
- **Resource files are the single source.** No hardcoded user-visible text in Kotlin/Java. Exception: internal sentinel values (e.g. `"Unnamed"` in a data class `toString()`) that never reach the UI directly.

## 2. String Design

### Placeholders
- Always use **numbered placeholders**: `%1$s`, `%2$d`. Never positional-only (`%s`).
  Reason: word order differs across languages. Numbered placeholders let translators reorder freely.

### Plurals
- Use Android `<plurals>` (or KMP equivalent) for any count-dependent text.
  German needs `one`/`other`; Russian needs `one`/`few`/`many`/`other`; Arabic needs six forms.
- Do **not** work around plurals with separate `_one` / `_count` string pairs — that breaks for languages with more than two forms.

### Concatenation
- Never concatenate translated fragments at runtime (`getString(a) + " " + getString(b)`).
  Reason: grammar, word order, and spacing rules differ. Use a single string with placeholders instead.

### Context
- Add `translatorNote` or XML comments above strings where the meaning isn't obvious from the value alone. Example: `<!-- Button label: confirms destructive deletion -->`.
- Use `tools:ignore="MissingTranslation"` only for strings that are intentionally English-only (brand names, technical identifiers).

### Length
- Avoid very long strings where a shorter one conveys the same meaning. German text is typically 20-30% longer than English — UI elements must accommodate this.

## 3. File Organization

```
res/
  values/              ← English (default)
    strings.xml
  values-de/           ← German
    strings.xml
  values-fr/           ← French (future)
    strings.xml
```

- Translations mirror the default file's structure and comments.
- Untranslated strings are **omitted** from locale files (Android falls back to default automatically). Do not copy English values into locale files as placeholders — that hides missing translations from lint and Weblate.
- Keep string keys in **kebab-style grouping** with underscores: `section_subsection_detail`. Current convention: `contact_edit_first_name`, `backup_error_no_password`.

## 4. Libraries and Components (Forma)

Libraries that ship UI text must:

1. **Define defaults as string resources**, not Kotlin string literals. This lets the consuming app override them via Android's resource merging (app resources win over library resources).
2. **Never assume English.** Default parameter values like `cancelLabel: String = "Cancel"` bypass the resource system entirely. Use `cancelLabel: String = stringResource(R.string.forma_action_cancel)` or accept a resource ID.
3. **Namespace library keys** with a prefix (`forma_`) to avoid collisions with the app's own strings.
4. **Ship translations** for common UI strings (Cancel, Confirm, Close, Back, etc.) in the library's own `values-*/strings.xml`. The app can still override any of them.

### Detection vs. Flags
- Do not detect semantic meaning from display text (e.g. checking if a name equals "Voicemail" to identify voicemail contacts). Use an explicit flag or type enum. Display text is locale-dependent and will break.

## 5. Locale Configuration

### Per-App Language (Android 13+)
```kotlin
// build.gradle.kts (app module)
android {
    androidResources {
        generateLocaleConfig = true
    }
}
```
Plus `res/resources.properties`:
```properties
unqualifiedResLocale=en
```
This registers supported locales with the system so users can pick the app language in Android Settings without any in-app picker.

### RTL Support
- Declare `android:supportsRtl="true"` in `AndroidManifest.xml`.
- Use `start`/`end` instead of `left`/`right` in all layout attributes and modifiers.
- Use `Modifier.padding(start = 16.dp)` not `Modifier.padding(left = 16.dp)` in Compose.
- Test with a forced RTL locale (Developer Options → Force RTL layout direction).

## 6. Translation Workflow

### Weblate (recommended)
- Connects directly to the Git repository.
- Translators work in a web UI; translations are committed back as PRs or direct pushes.
- Supports Android XML, Compose Multiplatform XML, and plural forms.
- Free hosted tier available for open-source projects.

### Manual (small team / early stage)
- Translate directly in `values-*/strings.xml`.
- Run `./gradlew lintDebug` to catch `MissingTranslation` warnings.
- Review translations in a PR like any other code change.

### Quality Checks
- **Lint**: Android lint flags missing translations, unused strings, and placeholder mismatches.
- **Weblate checks**: Automatic checks for placeholder consistency, length, punctuation, and format strings.
- **Screenshot tests**: For critical screens, visual regression tests in each locale catch layout overflow and truncation.

## 7. What NOT to Translate

| Category | Example | Reason |
|----------|---------|--------|
| App name | `Hestia` | Brand identity |
| Brand names | `WhatsApp`, `Telegram` | Proper nouns |
| Font family names | `Roboto`, `Inter` | Technical identifiers |
| License text | Apache 2.0 notices | Legal originals |
| Technical labels | `AES-256-GCM` | Protocol names |
| Format patterns | `yyyyMMdd_HHmmss` | Code-level constants |

## 8. Compose Multiplatform Readiness

If a project moves to KMP:
- Resources move to `composeResources/values/strings.xml` with the same format.
- `stringResource(Res.string.key)` replaces `stringResource(R.string.key)`.
- Only numbered placeholders (`%1$s`) are supported — no positional-only.
- The migration is mechanical: same XML format, different import path.

Current convention (numbered placeholders everywhere) ensures zero friction at migration time.
