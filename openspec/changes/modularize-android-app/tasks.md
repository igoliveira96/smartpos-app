## 1. Baseline and boundaries

- [x] 1.1 Capture baseline unit tests, debug build, lint, manifest and module dependency graph; record login, session restore, unit, products, checkout, sales and receipt journeys.
- [x] 1.2 Identify public models/contracts currently leaking DTOs, `R`, `BuildConfig` or app types; document target owners and required mappings.
- [x] 1.3 Add the target modules to settings and minimal Gradle build files using the existing version catalog; configure Hilt/KSP only where needed.

## 2. Shared core

- [ ] 2.1 Extract platform-independent business models and repository interfaces into `:core:model`, replacing public transport DTOs with mapped models where required; compile and run contract tests.
- [x] 2.2 Extract theme, shared `UiText`, locale formatting, shared controls and resources into `:core:ui`; verify four resource catalogs and previews/tests.
- [x] 2.3 Move network APIs, DTOs, token/session storage, repositories and bindings into `:core:data`; inject endpoint configuration from `:app` and verify Hilt and session compatibility.

## 3. Features and composition

- [x] 3.1 Extract authentication UI/ViewModel and focused tests into `:feature:auth`; keep login and MFA behavior.
- [x] 3.2 Extract Home/unit selection UI/ViewModel and focused tests into `:feature:home`.
- [x] 3.3 Extract product/catalog/cart UI/ViewModel and focused tests into `:feature:commerce`.
- [x] 3.4 Extract sale/history/payment/receipt UI/ViewModel and focused tests into `:feature:sales`.
- [x] 3.5 Keep `MainActivity` and cross-feature callbacks/results in `:app`; remove feature-to-feature and feature-to-data implementation dependencies.

## 4. Verification and cleanup

- [x] 4.1 Run each module's unit tests and `:app:assembleDebug`, `:app:lintDebug`, and relevant connected tests; inspect Hilt aggregation and merged manifest.
- [x] 4.2 Recheck session persistence, API requests, receipt formatting and pt/en/es UI resources against baseline.
- [x] 4.3 Add a module dependency boundary check, remove obsolete files/resources, update architecture documentation and validate OpenSpec.

## Estado da implementação

A extração dos módulos, os testes proprietários, o verificador de dependências e a composição pelo app estão implementados. O item 2.1 permanece aberto: os contratos em `:core:model` ainda expõem modelos serializáveis com nomes `*Dto` e tipos de request para preservar a API existente durante esta etapa. A separação completa entre modelos de domínio e transporte exige mapeadores e atualização coordenada dos repositórios, ViewModels e testes. Não considerar o requisito “Separated business contracts and data implementation” concluído até essa migração.

Validação executada após integrar `main`: `:app:assembleDebug`; testes unitários de `:app`, `:core:data`, `:core:ui`, `:feature:home`, `:feature:commerce` e `:feature:sales`; `:app:lintDebug`; 27 testes instrumentados de `:app` e 1 de `:feature:sales` no emulador; `python3 scripts/check_module_boundaries.py`; e validação estrita do OpenSpec. Todos esses comandos passaram. A jornada de venda fecha o teclado antes de confirmar estorno/cancelamento para evitar que o BackHandler trate o fechamento do IME como navegação.
