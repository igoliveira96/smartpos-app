## Context

`settings.gradle.kts` includes only `:app`. `MainActivity` owns four ViewModels and coordinates authentication, unit selection, product draft and sales pages. `data` contains Retrofit DTOs, repository interfaces and implementations together; feature ViewModels directly consume these interfaces and DTOs. Hilt bindings and endpoints live in `app/di`. Resources include translated strings in `values`, `values-pt`, `values-en` and `values-es`, plus drawable icons. Existing unit and instrumented tests live under `:app`.

## Goals / Non-Goals

**Goals:** enforce a directed module graph; keep domain contracts independent of Android, Retrofit and Hilt; assign each screen and test a clear owner; preserve runtime behavior and localization; allow small, testable extraction commits.

**Non-Goals:** redesign navigation, introduce Navigation 3 solely for modularization, change APIs or storage, add dynamic feature delivery, rewrite networking, or create a module for every class.

## Decisions

### Target graph and ownership

```text
:app ────────────────> :feature:auth, :feature:home, :feature:commerce, :feature:sales
  │                    │
  ├──> :core:data       ├──> :core:model
  └──> :core:ui         └──> :core:ui
:core:data ──────────> :core:model
:core:ui ────────────> :core:model (only if needed for shared display models)
```

- `:core:model` is a Kotlin/JVM module for business models and repository contracts. It has no Android, Compose, Retrofit or Hilt dependency. Map transport DTOs to stable models at the data boundary. Existing DTO-shaped interfaces are migrated incrementally; do not move a feature until its public contract no longer exposes transport types.
- `:core:data` is an Android library for Retrofit APIs/DTOs, token refresh, encrypted session storage, repositories and their Hilt bindings. Keep endpoint configuration and `BuildConfig.API_BASE_URL` wiring at the app composition root or pass it into data via a qualifier so the data library does not depend on `:app`.
- `:core:ui` is an Android library for theme, shared UI components, `UiText`, locale formatting and shared resources. Feature-specific text/drawables belong to their feature. Keep resource names and `R` references explicit after moving resources.
- Each `:feature:*` module owns its screens, ViewModel, feature resources and focused tests. Features depend on core contracts/UI, never on `:app`, `:core:data` implementation or another feature. If a flow needs another feature, expose a callback or typed result to `:app` instead of adding a feature-to-feature dependency.
- `:app` retains `MainActivity`, `SmartPosApplication`, manifest/application ID and flow orchestration. Hilt aggregates bindings from libraries; only `:app` is installable. Avoid blanket `api` dependencies; use `implementation` unless a public type truly requires exposure.

### Migration order

1. Record baseline build, tests, lint, manifest, locale and important login → unit → product → sale → receipt flows. Confirm existing session files and API payload shape.
2. Add module convention only if repeated build configuration justifies it. Create `:core:model` and `:core:ui`, move stable contracts/theme/helpers, and update imports with compiling checkpoints.
3. Extract `:core:data`; replace app-generated `BuildConfig` references with injected configuration and keep Hilt bindings discoverable.
4. Extract features in dependency order: authentication, Home, commerce, sales. Leave top-level navigation/coordination in `:app`; introduce callback contracts for shared transitions.
5. Move tests next to their owners. Keep end-to-end tests in `:app`. Remove duplicate classes/resources and enforce allowed edges with a Gradle dependency report or lightweight structure check.

### Compatibility and validation

Keep `com.igorgoulart.smartpos` as the application ID, SDK levels, `Session` serialization keys, encrypted preference identity, Retrofit paths and JSON names. Avoid runtime data migration by preserving persisted formats. Compare baseline and final tests, `:app:assembleDebug`, `:app:lintDebug`, and connected journey tests. Test all supported locales after resource moves, especially receipt strings and formatters. Verify release R8/Hilt packaging if release builds are in scope.

## Risks / Trade-offs

- DTOs currently cross repository interfaces, so `:core:model` extraction needs deliberate mapping; a direct file move would carry Retrofit/data shapes into the contract layer.
- Resource `R` ownership changes can break compilation or localization fallback; migrate resources with the associated feature and check all four catalogs.
- Hilt multi-module aggregation and generated code may require plugin/KSP configuration per Android library; verify at each checkpoint.
- New modules add Gradle configuration overhead. Keep the proposed set small and measure build times before adding finer splits.

## Open Questions

- Should `:core:model` expose Java `BigDecimal` amounts as today or introduce a dedicated money value type? Default: preserve `BigDecimal` during extraction and consider a separate change later.
