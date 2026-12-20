## ADDED Requirements

### Requirement: Directed module boundaries
The project SHALL have a single installable `:app` module and separate core and feature modules with acyclic Gradle dependencies. Feature modules SHALL depend only on approved core contracts/UI and SHALL NOT depend on `:app`, data implementations or other features.

#### Scenario: Inspecting module dependencies
- **WHEN** the module graph is inspected after migration
- **THEN** it contains no dependency cycle or feature-to-feature edge
- **AND** `:app` is the only application module

### Requirement: Separated business contracts and data implementation
Business-facing models and repository contracts SHALL be usable without Android, Compose, Retrofit or Hilt. Transport DTOs, APIs, storage and repository implementations SHALL remain in the data layer. Data SHALL map transport models at the contract boundary.

#### Scenario: Compiling core contracts independently
- **WHEN** `:core:model` is compiled alone
- **THEN** it succeeds without Android or networking plugins and dependencies

### Requirement: Feature and app ownership
Each feature SHALL own its UI, ViewModel, resources and focused tests. `:app` SHALL own process entry points, application identity and cross-feature coordination through callbacks or typed results.

#### Scenario: Completing a sale from commerce
- **WHEN** the operator checks out a product draft
- **THEN** app-level coordination opens the sale flow without a commerce-to-sales module dependency

### Requirement: Behavior and localization parity
Modularization SHALL preserve authentication, session restoration, unit selection, products, sales, receipt output, backend payloads and persisted session compatibility. App-owned strings SHALL continue to resolve in Portuguese, English and Spanish with Portuguese fallback.

#### Scenario: Existing operator workflow
- **WHEN** an existing installation is upgraded and the operator signs in, selects a unit and completes a sale
- **THEN** the flow, stored session and API behavior match the pre-migration application

#### Scenario: Resource move
- **WHEN** a screen or receipt is rendered in each supported locale after its resources move modules
- **THEN** all app-owned text, plural forms and formatting follow the active locale and amounts remain BRL

### Requirement: Incremental verification
Each extraction stage SHALL compile and run its affected unit tests before the next stage. The final application SHALL pass debug assembly, unit tests, lint and relevant instrumented journeys.

#### Scenario: Feature extraction checkpoint
- **WHEN** a feature is moved to its library module
- **THEN** its tests run in the owning module and the app still compiles and launches
