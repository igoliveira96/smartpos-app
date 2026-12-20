## MODIFIED Requirements

### Requirement: Accessibility and quantities
The app SHALL translate accessibility descriptions and use Android plurals for item and product counts. Product selection and draft actions SHALL remain independent of display language.

#### Scenario: One or multiple selected products
- **WHEN** the selection contains one item or multiple items
- **THEN** the displayed count uses the selected language's singular or plural form

#### Scenario: Translated product draft
- **WHEN** the operator opens an empty product draft or edits or clears selected products in English or Spanish
- **THEN** product selection, checkout controls, clear-draft confirmation and accessibility descriptions are localized
- **AND** product names retain their original values
