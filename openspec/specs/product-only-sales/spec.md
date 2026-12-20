# product-only-sales Specification

## Purpose

Ensure every sale is constructed from products in the current unit catalog and their quantities, with totals calculated from catalog prices.

## Requirements
### Requirement: Product-only sale drafts
The app SHALL represent a new sale using selected products from the current unit catalog and positive quantities. The draft SHALL calculate its total from the selected product prices and quantities. The app SHALL NOT expose a calculator or arbitrary sale amount entry.

#### Scenario: Empty draft
- **WHEN** the operator opens a new sale with no products selected
- **THEN** the app displays a zero total and an action to select products
- **AND** checkout is disabled

#### Scenario: Confirmed product selection
- **WHEN** the operator confirms available products and quantities from the current unit catalog
- **THEN** the draft lists the selected products, quantities, unit prices and line totals
- **AND** the sale total equals the sum of those line totals

#### Scenario: Edit or clear a draft
- **WHEN** the operator edits product selection or confirms clearing the draft
- **THEN** the total is recalculated from the remaining product lines
- **AND** checkout is disabled when the last product is removed

#### Scenario: Draft lifecycle
- **WHEN** the Activity is recreated
- **THEN** the selected product draft remains available
- **AND** changing the unit or ending the session clears the draft

### Requirement: Product-linked checkout
The app SHALL permit sale creation only for a valid draft containing one to one hundred distinct catalog products within the supported monetary limit. Sale creation SHALL send product identifiers and quantities through the existing API with any valid discount.

#### Scenario: Review and creation
- **WHEN** the operator continues with a valid product draft and confirms sale review
- **THEN** the creation request contains the selected product IDs and quantities
- **AND** the server determines the sale total used for subsequent payment

#### Scenario: Invalid product draft
- **WHEN** the draft is empty or exceeds the product or monetary limit
- **THEN** the app prevents sale creation
- **AND** no sale creation request is sent
