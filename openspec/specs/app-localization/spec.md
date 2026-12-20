# app-localization Specification

## Purpose

Provide complete Portuguese, English and Spanish presentation for SmartPOS operators, including retained feedback, accessible controls and receipts, while preserving backend data and BRL transaction values.
## Requirements
### Requirement: Supported languages and fallback
The app SHALL display app-owned content in Portuguese, English or Spanish according to the Android application resources locale. Portuguese SHALL be the default for unsupported languages. Android 13+ SHALL list the supported languages in system app-language settings.

#### Scenario: English or Spanish device
- **WHEN** SmartPOS opens with an English or Spanish resources locale
- **THEN** login, Home, units, products, sales and account controls and help display in that language

#### Scenario: Unsupported language
- **WHEN** the selected language is unsupported and no supported preference exists
- **THEN** complete Portuguese resources are used

#### Scenario: Ordered language preferences
- **WHEN** Portuguese is preferred and English is a secondary Android language
- **THEN** the explicit Portuguese catalog takes priority
- **AND** an unsupported first language followed by English resolves to English

### Requirement: Localized retained feedback
The app SHALL resolve validation, success, connection and session feedback using the current resources when rendering, including messages retained across Activity recreation.

#### Scenario: Language changes while feedback is retained
- **WHEN** an error exists in a retained ViewModel and the resources locale changes
- **THEN** the same error renders in the newly selected supported language without changing the operation or exposing secrets

### Requirement: Accessibility and quantities
The app SHALL translate accessibility descriptions and use Android plurals for item and product counts. Product selection and draft actions SHALL remain independent of display language.

#### Scenario: One or multiple selected products
- **WHEN** the selection contains one item or multiple items
- **THEN** the displayed count uses the selected language's singular or plural form

#### Scenario: Translated product draft
- **WHEN** the operator opens an empty product draft or edits or clears selected products in English or Spanish
- **THEN** product selection, checkout controls, clear-draft confirmation and accessibility descriptions are localized
- **AND** product names retain their original values

### Requirement: Business formatting and receipts
The app SHALL format app-owned receipt text, dates and displayed numbers for the active locale. Monetary amounts SHALL remain BRL, preserving value and API decimal representation. Backend names, identifiers and user content SHALL remain unchanged.

#### Scenario: English or Spanish receipt
- **WHEN** a completed sale receipt is generated in English or Spanish
- **THEN** headings, sale status, totals and print failures use that language and monetary values still represent Brazilian reais

#### Scenario: Decimal entry
- **WHEN** an operator enters a decimal amount using a comma or a dot
- **THEN** both forms preserve the existing exact decimal value without currency conversion
