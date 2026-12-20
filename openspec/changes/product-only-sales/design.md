## Context

The new-sale draft combines manual cents with selected products, while checkout refuses manual amounts. The sales request already represents items by product ID and quantity. Product selection retrieves the unit catalog and available stock.

## Goals / Non-Goals

**Goals** — Make the draft product-only, keep editing and clearing products accessible, show the calculated total and prevent empty drafts from reaching sale creation.

**Non-Goals** — Changes to product registration, discount rules, payment amounts, sale recovery or the backend API.

## Decisions

- Represent a draft as a list of product lines. Derive its total from catalog prices and quantities in integer cents.
- Replace the calculator with a scrollable list of selected products. The empty draft guides the operator to product selection; a populated draft offers editing and displays quantities, prices and totals.
- Reuse the existing picker, stock and monetary limits and clear-draft confirmation. Preserve the draft during Activity recreation and discard it on unit/account change.
- Keep sale review validation and the idempotent creation and payment flow. Subsequent payment uses the server total.
- Remove obsolete calculator resources from all four resource catalogs and localize the draft controls and counts.

## Risks / Trade-offs

Long product lists need scrollable space with visible checkout controls. The existing picker remains responsible for stock availability and quantity changes. Update tests that previously entered manual amounts to cover empty and populated drafts, edits and clearing.
