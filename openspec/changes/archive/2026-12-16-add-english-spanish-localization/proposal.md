## Why

SmartPOS currently displays Portuguese text regardless of the device language. Operators who use English or Spanish need translated screens, feedback, accessibility labels and receipts.

## What Changes

- Extract app-owned text into Android resources with complete Portuguese, English and Spanish catalogs.
- Follow the Android application/device locale, including Android 13 app language settings, with Portuguese fallback.
- Resolve retained state messages at display time and localize counts, dates and number formatting while retaining BRL currency.
- Cover existing login, MFA, Home, units, products, sales, payment instructions and printed receipts.
- Introduce OpenSpec project configuration, requirements, design and implementation checklist.

## Capabilities

### New Capabilities

- `app-localization`: language selection, translated app text, localized feedback, counts, formatting and receipts.

### Modified Capabilities

None; this is the first OpenSpec change in this repository.

## Impact

Compose screens, ViewModel feedback, receipt generation, resource catalogs, manifest locale configuration, tests and README. Backend identifiers, user-entered/catalog data, API schemas and transaction currency are preserved. No new runtime dependencies.
