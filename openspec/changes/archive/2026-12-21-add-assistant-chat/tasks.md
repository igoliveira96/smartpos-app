## 1. Assistant contract and module

- [x] 1.1 Add the assistant request, response and data-source contract to `:core:model`.
- [x] 1.2 Implement `AssistantApi` and `AssistantRepository` in `:core:data`, register Hilt bindings and reuse the authenticated Retrofit and API error handling.
- [x] 1.3 Create `:feature:assistant`, wire Gradle/app dependencies and extend the module boundary check.

## 2. Chat state and interaction

- [x] 2.1 Implement `AssistantViewModel` with account/unit binding, retained transcript and composer, validation and one pending request per context.
- [x] 2.2 Map success, invalid input, session/access failures, timeouts and network/server errors to the chat UI; discard late responses and prevent automatic replay.
- [x] 2.3 Build the Compose conversation screen with unit header, welcome, stock suggestions, message list, loading, error feedback and keyboard-aware composer.
- [x] 2.4 Localize app text and accessibility labels in default Portuguese, explicit Portuguese, English and Spanish resources. Add Compose previews for empty, populated, pending and error states.

## 3. Home integration

- [x] 3.1 Add the accessible sparkle FAB above the sale catalog checkout controls and propagate the selected-unit assistant action through `HomeScreen`.
- [x] 3.2 Connect the assistant destination and back navigation in `MainActivity`; preserve the sale draft and clear assistant state on session or unit changes.
- [x] 3.3 Refresh the catalog upon returning from chat and verify existing stock reconciliation and checkout behavior.

## 4. Verification

- [x] 4.1 Add repository and ViewModel tests for the exact API path and body, success, authorization, input limits, single submission, uncertain errors and context invalidation.
- [x] 4.2 Add instrumented journeys for FAB discovery, navigation, suggestions, message/answer rendering, loading, errors, locale changes, rotation and preserved sale draft.
- [x] 4.3 Run strict OpenSpec validation, module boundary checks, Gradle unit tests, debug assembly, lint and relevant Android instrumentation tests.
- [x] 4.4 Verify a low-stock question and an explicitly requested stock increase against the configured development backend, then confirm stock refresh in Home.

## Validation

- Strict OpenSpec validation and module boundary check passed.
- All 77 Android unit tests, debug APK assembly and app lint passed.
- 16 relevant instrumented tests passed on the Pixel 10 (Android 16), including authenticated assistant requests, loading, rotation, locale resources, access errors, catalog refresh and draft preservation.
- The configured Spring Boot/OpenAI assistant passed a real endpoint smoke test with a synthetic user, unit and product in an isolated temporary PostgreSQL schema. A low-stock query preserved the balance of 2 units; an explicit stock entry of 10 increased it to 12 units. The test schema was removed. The Android journey verified the same API contract and catalog refresh against MockWebServer.
- The debug APK was installed on the emulator.
