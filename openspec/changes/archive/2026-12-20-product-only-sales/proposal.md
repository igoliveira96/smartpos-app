## Why

SmartPOS offers a calculator for arbitrary sale amounts even though the sales API requires catalog product items. Operators can enter a value that prevents checkout.

## What Changes

- Remove the sale calculator, manual amount entry and related draft state.
- Present selected catalog products, quantities, unit prices and calculated totals in the new-sale draft.
- Require at least one selected product for checkout and retain stock checks, monetary limits and server-calculated sale totals.
- Update translations, documentation and regression tests.

## Capabilities

### New Capabilities

- `product-only-sales`: Sale drafts and checkout require catalog products with quantities.

### Modified Capabilities

- `app-localization`: Replace the calculator-specific accessibility scenario with localized product draft actions.

## Impact

Commerce UI and ViewModel, shared draft model, sales review, Android resources and sale journey tests. The sales API continues to receive product identifiers, quantities and the supported discount.
