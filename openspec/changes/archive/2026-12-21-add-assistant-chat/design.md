## Context

`MainActivity` composes the authenticated Home, commerce and sales flows using retained ViewModels. `HomeScreen` presents the sale catalog and a settings drawer. `SaleCatalogScreen` has a scrollable product grid followed by the sale total and Continue button. The app uses the existing light SmartPOS theme, localized resources in `:core:ui`, Hilt and an authenticated Retrofit client.

The backend currently accepts a single natural-language `message` (1–2000 characters) at `POST /api/v1/units/{unitId}/assistant/chat` and returns an `answer` string. It enforces ADMIN and an active unit assigned to the authenticated user. Stock tools can read low balances and register an explicitly requested entry; the response is text. The current API treats every request independently. The app can retain the displayed conversation, but previous turns are not sent to the model.

## Goals / Non-Goals

**Goals**

- Make SmartPOS AI discoverable without interrupting a sale draft.
- Provide a dedicated Compose chat experience for a selected active unit.
- Integrate with the existing backend and show the real answer from tool calling.
- Handle authentication, connection failures, uncertain outcomes, lifecycle changes and localization consistently with existing flows.

**Non-Goals**

- Server-side conversation memory, streaming, A2UI or generated UI components.
- New backend endpoints or a new tool confirmation protocol. Human-in-the-loop interaction will use a backend confirmation contract when one is available to the app.

## Decisions

### Entry point and navigation

- Add an extended Material 3 FAB with a sparkle icon and a localized SmartPOS AI label to the Home sale catalog. Anchor it above the total and Continue button at the trailing edge, with sufficient reserved grid space and safe insets. Keep product rows, quantity controls and checkout usable on compact and large screens.
- Pass an `onAssistant` callback through `HomeScreen` from `MainActivity`. Add the assistant destination alongside the existing top-level flows, using the existing state-driven composition and `BackHandler`. Opening the assistant preserves the sale draft and Home navigation state. Back returns to the same catalog and refreshes product stock with `CommerceViewModel` through its existing refresh path.
- A Home FAB is available only when a session and active selected unit are present. The current profile DTO exposes no roles; the server remains authoritative for ADMIN access. Handle 403 with localized access feedback.

### Conversation experience

- Use the current SmartPOS theme, typography and resources. Show a top bar with back navigation, SmartPOS AI and selected unit, then an empty-state welcome and stock suggestions. Include a low-stock question such as “Quais produtos estão com estoque baixo?” and an editable entry suggestion requiring an exact product name, quantity and reason; write suggestions only populate the composer.
- Display the operator's messages and the assistant's returned answers in a chronological `LazyColumn`, with a fixed composer and send action that accommodate keyboard and system insets. Show loading while the request is pending. Store UI labels, suggestion text and accessibility descriptions in the existing Portuguese, English and Spanish resource catalogs.
- Render response text returned by the server, including its actual language. The current backend explicitly responds in Portuguese. Present a neutral waiting state while respecting the text-only contract; do not simulate tool events or render imaginary data.

### Module and data flow

- Create `:feature:assistant` following the existing feature convention (depends on `:core:model` and `:core:ui`). Register it in `settings.gradle.kts`, the app dependencies and `scripts/check_module_boundaries.py`.
- In `:core:model`, define serializable `AssistantRequest(message)` and `AssistantResponse(answer)` plus `AssistantDataSource`. In `:core:data`, implement `AssistantApi` with the existing unit-scoped Retrofit route, an `AssistantRepository` using `apiCall`, and Hilt bindings. Reuse the existing authenticated token interceptor, authenticator and configured base URL. The OpenAI key stays in the backend.
- `AssistantViewModel` owns the conversation, composer, request state and localized error representation. Bind it to the authenticated user ID and active unit ID, similarly to the commerce and sales ViewModels. Keep messages and unsent input in memory across configuration changes and reopening the screen within the same context. Clear the state on logout, account changes, or unit changes and discard responses from an outdated context.
- Validate a trimmed message (1–2000 characters), admit one in-flight submission, and append the assistant's answer only when the matching request completes. A new question sends only its message, as required by the API. A visible conversation is retained locally for review; contextual follow-up requires the user to include relevant details in the next message until the backend supports history.

### Failures and inventory consistency

- Decode API errors using existing `ApiException` and session behavior. Display localized feedback for invalid input, 403, server errors, timeout and unavailable network. Review the existing 15-second read and 30-second call timeouts against a real tool-calling response; if needed, configure an assistant-specific authenticated client with bounded timeouts and the same token handling.
- A request can execute an inventory entry even when the answer is lost. Never automatically resend a submitted chat after network failure, timeout or screen recreation. Show that its outcome is uncertain and allow the user to check the stock before explicitly sending a new operation. A successful response is shown verbatim; the app does not infer a stock quantity from the natural-language text.
- Refresh the catalog on return from chat, including after uncertain outcomes or cancellations. Preserve selected product quantities and apply the existing stock reconciliation rules.

## Risks / Trade-offs

- The current API lacks stored conversation context. A transcript improves readability but independent questions must be self-contained.
- The client cannot distinguish read and write operations from the generic text response. Inventory refresh and careful handling of ambiguous failures avoid misleading stock display or accidental resubmission.
- Floating controls can obstruct checkout on small devices. Verify touch targets, scroll space and the position of the FAB above the sale summary during instrumentation.
- Tool-calling latency may exceed typical REST request timeouts. Measure and handle the timeout explicitly without automatic retries.
