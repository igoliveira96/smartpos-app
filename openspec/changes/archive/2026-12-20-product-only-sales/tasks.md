## 1. Product-only draft and checkout

- [x] 1.1 Remove manual monetary draft state and keypad actions; derive the draft total only from products.
- [x] 1.2 Replace the calculator screen with a scrollable product draft, catalog selection, editing and clear confirmation.
- [x] 1.3 Enforce product and monetary limits at checkout and preserve the existing sale creation and payment contract.

## 2. Localization and validation

- [x] 2.1 Remove obsolete calculator resources and update the remaining draft copy in Portuguese, English and Spanish.
- [x] 2.2 Update documentation and regression tests for empty drafts, product totals, selection, recreation and checkout.
- [x] 2.3 Run OpenSpec validation, module boundary checks, unit tests, debug assembly, lint and relevant instrumented journeys.

## Validation

Strict OpenSpec validation and the module boundary check passed. Debug APK assembly, app lint, 31 unit tests in core/ui, commerce and sales, and 15 instrumented tests in ProductsSaleJourneyTest, SalesFlowJourneyTest and LocalizationTest passed on the Pixel 10 emulator (Android 16).

## Home integration

- [x] Integrate the redesigned Home catalog, preserve its search and stock reconciliation, and apply the product-only checkout rule to both sale entry paths.
- [x] Repeat validation against the updated main. Strict OpenSpec validation, module boundaries, 39 unit tests, debug assembly, lint and all 27 app instrumentation tests passed.
