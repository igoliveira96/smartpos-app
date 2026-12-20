## 1. Resources and presentation

- [x] 1.1 Extract app-owned text into complete Portuguese, English and Spanish catalogs, including plurals and accessibility labels.
- [x] 1.2 Add deferred UiText feedback and migrate authentication, MFA, Home, commerce and sales presentation.
- [x] 1.3 Declare supported Android application locales and preserve keypad action identifiers.

## 2. Formatting and receipts

- [x] 2.1 Localize date, number and BRL currency display using the active resources locale.
- [x] 2.2 Translate receipts and print failure messages without changing backend data or currency.

## 3. Verification and documentation

- [x] 3.1 Add catalog parity/placeholder coverage, locale resolution, formatting and translated-screen tests.
- [x] 3.2 Run unit tests, debug build, Android lint and relevant instrumentation.
- [x] 3.3 Document language behavior and validation, validate the OpenSpec change and complete its checklist.

Validation: `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:connectedDebugAndroidTest` passed on 2026-12-16. Results: 90 unit tests, 29 instrumented tests (12 new language tests), debug build successful, lint 0 errors. Locale screens were exercised within 360 × 640 dp constraints. `openspec validate add-english-spanish-localization --strict --no-interactive` passed.
