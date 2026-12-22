# AGENTS.md

Read this file first. Then read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before you change code.

## What this project is

Backtalk is a private, local-first Android self-chat and notes app.
It is written in Kotlin with Jetpack Compose (Material 3).
Data stays on the device. There is no backend and no analytics.

## Required reading

1. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) - layers, folders, data model, test commands.
2. [PHILOSOPHY.md](PHILOSOPHY.md) - product rules that changes must not break.
3. [README.md](README.md) - features, tech stack, build steps.

## Project rules

- Follow the architecture: UI -> ViewModel -> UseCase -> Repository -> Room. UI must not touch the database directly.
- Keep messages immutable after 1 hour (`Constants.MESSAGE_EDIT_DELETE_WINDOW`).
- Do not add network, accounts, cloud sync, or analytics.
- Keep the single timeline model. Do not add folders or workspaces.
- Use Koin for dependencies. Register new classes in `di/Module.kt`.
- ViewModel pattern: one `StateFlow` state, sealed UI events handled in `onEvent`.
- Put all UI text in `res/values/strings.xml`. Add Turkish text to `res/values-tr/strings.xml`.
- If you change the Room schema: bump the version, add a `MIGRATION_x_y`, register it in `di/Module.kt`, and update `MigrationTest.kt`.
- Add new dependencies in `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- Match the existing code style and comments. Keep changes small and focused.

## Build and test

```bash
./gradlew testDebugUnitTest        # unit tests
./gradlew connectedAndroidTest     # Room migration test (needs a device or emulator)
```

Flavors: `github` and `fdroid` (for example `compileGithubDebugKotlin`, `assembleFdroidDebug`).
Requires JDK 17 with a compiler (`javac`). If the build stops on a toolchain error, check the JDK first.

## Language

- Code, comments, commit messages, and docs are in English.
- The app ships with English, Arabic, Spanish, Simplified Chinese, and Turkish strings.
