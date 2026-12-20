## Why

SmartPOS has one `:app` module containing the Android entry point, Compose features, business models, Retrofit APIs, repositories, secure storage and Hilt bindings. Every feature compiles against the full app, and the current package layout does not enforce ownership or dependency direction. Modularization should make feature boundaries explicit while preserving the POS flows.

## What Changes

- Establish an incremental Gradle module structure following Android's app, feature and core layering guidance.
- Move shared business contracts and models into a platform-independent core module; keep network, persistence and repository implementations in a data module.
- Extract shared UI resources/theme and the authentication, Home, commerce and sales features into Android library modules.
- Keep `:app` as the application and composition root for Activity, Application, top-level flow coordination and Hilt aggregation.
- Migrate tests and resources with their owners, and add dependency boundary checks and build validation at each extraction.

## Capabilities

### New Capabilities

- `android-modularization`: explicit module ownership, permitted dependencies and behavior-preserving migration.

### Modified Capabilities

None. The existing `app-localization` requirements remain in force across module resources.

## Impact

Gradle settings, version catalog, module build files, Kotlin packages/imports, Hilt bindings, Android resources and test locations. The app ID, backend contracts, stored session format, supported locales and operator workflows remain compatible. This change is a planning artifact; implementation follows the checklist in `tasks.md`.
