# CLAUDE.md

See [AGENTS.md](AGENTS.md) for project architecture, build instructions, conventions, and rules. This file covers only Claude-specific workflow shortcuts.

## Build & Test Commands

```bash
# Compile check (use after every code change)
./gradlew compileDebugKotlin

# Unit tests
./gradlew testDebugUnitTest

# Full lint
./gradlew lintDebug
```

If Forma is not at the default location (`../forma/`), pass `-PformaDir=/path/to/Forma` to all Gradle commands.
