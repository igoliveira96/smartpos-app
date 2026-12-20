## Context

The app has only an app-name resource. Compose screens and retained ViewModels contain Portuguese literals; receipt and date/currency helpers also assume pt-BR. Existing authentication, MFA transient secrets and API payloads must retain their behavior.

## Goals / Non-Goals

**Goals:** complete app-owned Portuguese, English and Spanish resources; locale-sensitive rendering and receipts; test language changes and fallback.

**Non-Goals:** translating backend/user data or documentation screenshots, currency conversion, changing API formats, adding a custom language picker for older Android versions.

## Decisions

- Use `values`, `values-pt`, `values-en` and `values-es`. Portuguese is the complete default fallback. Keep its explicit pt catalog identical to the default so a preferred Portuguese locale wins over secondary English device preferences. Declare pt-BR, en and es in Android localeConfig for Android 13+ system app-language settings. Earlier versions follow device preferences. This avoids a second preference store or extra dependency.
- Use `stringResource` and `pluralStringResource` in Compose. Keep feedback as immutable `UiText` resource references in ViewModels and resolve with current resources at rendering time. Injecting Context into ViewModels or storing resolved strings would retain obsolete language after Activity recreation.
- Filter packaged locales to pt, en and es. Otherwise a library's French resources can cause Android to select unsupported French for the whole app and fall back to Portuguese for app-owned strings, even when the user's next preference is English. Verify ordered locale lists on Android.
- Keep exceptions and backend identifiers internal. Map the MFA security notice to a typed data event and then a localized UI message.
- Pass locale/resources explicitly to non-Compose receipt rendering. Format dates/numbers for the active resources locale; explicitly retain BRL. Decimal input continues accepting comma and dot; API amounts remain exact decimals.
- Keep keypad action identifiers independent from translated labels and accessibility descriptions. Translate counts with plurals rather than string concatenation. Catalog names, payment method names, unit names and operator-entered content remain unchanged.

## Risks / Trade-offs

- Longer translations can overflow → use existing scrollable layouts, flexible heights and localized screen checks at 360 × 640.
- Missing or mismatched placeholders → catalog parity/format tests plus Android lint.
- Existing UI tests assume Portuguese → pin legacy tests to Portuguese and add separate locale tests with configuration contexts.
- Instrumentation can alter a real terminal session → use isolated test dependencies and do not change system-wide language.

## Migration Plan

Ship resource extraction, catalogs, localeConfig and tests together. Existing Portuguese installs retain their language. Reverting this change restores the previous display behavior without storage/API migration.

## Open Questions

None. Language follows Android settings; the business currency remains BRL.
