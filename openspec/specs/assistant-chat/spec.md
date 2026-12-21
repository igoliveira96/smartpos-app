# assistant-chat Specification

## Purpose
TBD - created by archiving change add-assistant-chat. Update Purpose after archive.
## Requirements
### Requirement: Floating assistant entry point
The authenticated Home sale catalog SHALL provide an accessible SmartPOS AI floating action button when an active unit is selected. The button SHALL open a dedicated conversation screen without obstructing catalog or checkout controls.

#### Scenario: Open and return to the assistant
- **WHEN** an authenticated operator with an active selected unit taps the floating AI action
- **THEN** the conversation screen opens for that unit
- **AND** returning to Home preserves the current sale draft and navigation state

#### Scenario: No active unit or session
- **WHEN** the account is signed out or no active unit is selected
- **THEN** the assistant cannot be opened for a unit

### Requirement: Conversation and composer
The assistant screen SHALL display the selected unit, a back action, appropriate greeting and stock suggestions when empty, and a chronological list of user messages and assistant answers. The composer SHALL accept non-blank input up to 2000 characters and SHALL remain accessible with the keyboard open.

#### Scenario: Use a stock suggestion
- **WHEN** the operator selects a suggested stock question
- **THEN** the composer contains the suggested text and allows editing before submission

#### Scenario: Invalid or pending input
- **WHEN** the message is blank, exceeds 2000 characters, or another message is in flight
- **THEN** a further submission is prevented and applicable feedback is displayed

### Requirement: Authenticated assistant request
The app SHALL send each submitted message once through its authenticated API client to `POST /api/v1/units/{unitId}/assistant/chat`, using the active selected unit and the current session. The app SHALL display the returned `answer` string as an assistant message and SHALL show a waiting state during the request.

#### Scenario: Ask about low stock
- **WHEN** the operator sends a valid stock question and the API returns an answer
- **THEN** the conversation displays the submitted question followed by the backend's answer
- **AND** the waiting state clears and a new message can be composed

#### Scenario: Request an inventory entry
- **WHEN** the operator explicitly sends a stock increase request containing the product, quantity and reason
- **THEN** the same assistant endpoint receives the message and its answer is displayed
- **AND** returning to Home refreshes product stock through the existing catalog flow

#### Scenario: Access denied or expired session
- **WHEN** the backend rejects access to the unit or the authentication flow cannot renew the session
- **THEN** the app displays appropriate localized access feedback or follows its existing session-expiration flow

### Requirement: Conversation context lifecycle
The app SHALL retain the transcript and composer for the current authenticated account and unit across configuration changes and navigation. The transcript SHALL be cleared when the account or unit changes, or when the operator confirms the clear conversation action. Each API request SHALL contain only the current message, according to the current backend contract.

#### Scenario: Rotate or reopen
- **WHEN** the screen is recreated or the operator returns to the chat for the same account and unit
- **THEN** its conversation and unsent text are preserved and pending requests are not duplicated

#### Scenario: Switch account or unit during a request
- **WHEN** the operator signs out, changes account or selects a different unit while a request is pending
- **THEN** the old conversation and composer are cleared and late responses cannot appear in the new context

#### Scenario: Clear the current conversation
- **WHEN** the operator confirms clearing the conversation after any pending message completes
- **THEN** the transcript, unsent text and visible error are removed and the welcome state is displayed
- **AND** the selected unit, sale draft and previous stock operations are preserved

#### Scenario: Cancel clearing or wait for a pending request
- **WHEN** the operator cancels the clear dialog or a request is in flight
- **THEN** the conversation is retained and no request is replayed

### Requirement: Failure handling and stock refresh
The app SHALL display actionable localized errors for assistant API and connectivity failures. It SHALL avoid automatic resubmission of assistant messages and SHALL refresh the catalog on return to Home.

#### Scenario: A request times out
- **WHEN** an assistant request fails with a timeout or connection loss and execution cannot be determined
- **THEN** the app indicates that the operation's outcome is uncertain and enables composition of a new message
- **AND** the submitted message is not automatically replayed

#### Scenario: Return from chat after a stock change or uncertain outcome
- **WHEN** the operator returns to the sale catalog
- **THEN** stock is refreshed using the existing reconciliation flow while valid draft selections are retained

### Requirement: Localized accessible presentation
The assistant's app-owned text and accessibility labels SHALL be available in Portuguese, English and Spanish using Android resources. User content and backend answers SHALL be preserved as received.

#### Scenario: Locale changes
- **WHEN** the app locale changes while a conversation or retained error exists
- **THEN** the app-owned interface and feedback render in the selected locale
- **AND** the existing user messages and backend answers retain their original content
