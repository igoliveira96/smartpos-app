## 1. Assistant contract and module

- [ ] 1.1 Add the assistant request, response and data-source contract to `:core:model`.
- [ ] 1.2 Implement `AssistantApi` and `AssistantRepository` in `:core:data`, register Hilt bindings and reuse the authenticated Retrofit and API error handling.
- [ ] 1.3 Create `:feature:assistant`, wire Gradle/app dependencies and extend the module boundary check.

## 2. Chat state and interaction

- [ ] 2.1 Implement `AssistantViewModel` with account/unit binding, retained transcript and composer, validation and one pending request per context.
- [ ] 2.2 Map success, invalid input, session/access failures, timeouts and network/server errors to the chat UI; discard late responses and prevent automatic replay.
- [ ] 2.3 Build the Compose conversation screen with unit header, welcome, stock suggestions, message list, loading, error feedback and keyboard-aware composer.
- [ ] 2.4 Localize app text and accessibility labels in default Portuguese, explicit Portuguese, English and Spanish resources. Add Compose previews for empty, populated, pending and error states.

## 3. Home integration

- [ ] 3.1 Add the accessible sparkle FAB above the sale catalog checkout controls and propagate the selected-unit assistant action through `HomeScreen`.
- [ ] 3.2 Connect the assistant destination and back navigation in `MainActivity`; preserve the sale draft and clear assistant state on session or unit changes.
- [ ] 3.3 Refresh the catalog upon returning from chat and verify existing stock reconciliation and checkout behavior.

## 4. Verification

- [ ] 4.1 Add repository and ViewModel tests for the exact API path and body, success, authorization, input limits, single submission, uncertain errors and context invalidation.
- [ ] 4.2 Add instrumented journeys for FAB discovery, navigation, suggestions, message/answer rendering, loading, errors, locale changes, rotation and preserved sale draft.
- [ ] 4.3 Run strict OpenSpec validation, module boundary checks, Gradle unit tests, debug assembly, lint and relevant Android instrumentation tests.
- [ ] 4.4 Verify a low-stock question and an explicitly requested stock increase against the configured development backend, then confirm stock refresh in Home.
