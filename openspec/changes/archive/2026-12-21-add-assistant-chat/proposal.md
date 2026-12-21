## Why

SmartPOS operators need a convenient way to ask questions about the selected store and request supported inventory operations in natural language. The backend already exposes the authenticated assistant chat endpoint and stock tools, enabling an in-app demonstration of tool calling.

## What Changes

- Add an accessible floating AI button to the authenticated Home sale catalog, positioned above the checkout area.
- Open a dedicated SmartPOS AI conversation screen with a greeting, relevant stock question suggestions, a message list and a composer.
- Connect messages to the selected unit's assistant API and display its text answers, with loading, input validation and failure feedback.
- Retain the current conversation while navigating within the same authenticated unit; reset it when the account or unit changes. Refresh the sale catalog when returning from the assistant so stock changes become visible.
- Localize app-owned labels, suggestions and accessibility descriptions in Portuguese, English and Spanish.

## Capabilities

### New Capabilities

- `assistant-chat`: Floating assistant entry point, conversation UI, authenticated unit-scoped communication and message lifecycle.

### Modified Capabilities

## Impact

Home and app flow composition, a new `:feature:assistant` module, assistant contracts and Retrofit integration in `:core:model` and `:core:data`, shared resources and Android tests. The current backend contract is `POST /api/v1/units/{unitId}/assistant/chat` with `message` and `answer` fields.
