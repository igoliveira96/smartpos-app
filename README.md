# SmartPOS Android

Aplicativo local em Kotlin e Jetpack Compose, com login, conta, Home, produtos e fluxo de venda inspirados no Windows, seleção de unidade e logout. Android 8.0 ou superior, SDK 36 e JDK 17.

## Executar

Abra esta pasta no Android Studio, aguarde a sincronização do Gradle e execute o módulo `app`.

O backend deve estar rodando no computador na porta `8080`. No projeto backend:

```bash
./gradlew bootRun --args='--spring.profiles.active=dev'
```

O emulador Android acessa o computador por `http://10.0.2.2:8080/`, já configurado por padrão. Use o e-mail e a senha de um usuário existente no backend.

Para um SmartPOS ou celular conectado por USB e com depuração autorizada:

```bash
adb reverse tcp:8080 tcp:8080
./gradlew :app:installDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

O perfil `dev` do backend escuta apenas na interface local. Use o emulador ou
`adb reverse` para conectar um dispositivo físico por USB no ambiente de
desenvolvimento. Para uma instalação de produção, configure uma URL HTTPS com
certificado válido e mantenha as configurações locais fora do Git.

Para definir um endereço específico no Android Studio, use `apiBaseUrl` nas
propriedades do Gradle do usuário (`~/.gradle/gradle.properties`) ou passe a
opção pela linha de comando. HTTP é permitido somente no build de debug.

## Estrutura de módulos

- `:app`: Activity, Application, manifesto, configuração do endpoint e coordenação entre fluxos.
- `:core:model`: modelos e contratos compartilhados em Kotlin/JVM.
- `:core:data`: Retrofit, persistência da sessão, repositórios e bindings Hilt.
- `:core:ui`: tema, formatação, estado compartilhado, rascunho da venda e recursos traduzidos.
- `:feature:auth`, `:feature:home`, `:feature:commerce`, `:feature:sales`: telas e ViewModels de cada fluxo.

As features dependem somente de `:core:model` e `:core:ui`. `:app` faz a composição dos fluxos e `:core:data` implementa os contratos. Execute `python3 scripts/check_module_boundaries.py` para conferir as dependências entre projetos. Testes unitários ficam junto dos módulos que exercitam; jornadas instrumentadas de ponta a ponta continuam em `:app`.

## Rede e injeção de dependências

- Retrofit 3.0.0 declara os endpoints nas interfaces `AuthApi`, `HomeApi`, `ProductsApi` e `SalesApi`, usando funções `suspend` e o conversor oficial de kotlinx.serialization.
- Hilt 2.60.1, com KSP 2.3.9, injeta os serviços, repositórios, armazenamento e ViewModels. `SmartPosApplication` usa `@HiltAndroidApp`, `MainActivity` usa `@AndroidEntryPoint` e os ViewModels usam `@HiltViewModel`.
- Os módulos em `di/` separam endereço da API, rede, armazenamento e vínculos dos repositórios. O catálogo `gradle/libs.versions.toml` concentra as versões.
- Os clientes público e autenticado são separados. O primeiro atende login, refresh e logout; o segundo inclui `AccessTokenInterceptor` e `TokenAuthenticator`. A renovação usa o cliente público para evitar recursão e bloqueio do cliente autenticado.
- `AuthRepository` é singleton, mantém a renovação serializada por mutex e compartilha a mesma sessão entre os ViewModels. Erros HTTP do Retrofit são convertidos em `ApiException` para o tratamento das telas.
- A configuração local de `apiBaseUrl` e o armazenamento criptografado da sessão permanecem compatíveis com a versão anterior.

## Idiomas

O app oferece português, inglês e espanhol. As telas de login, conta, Home, unidades, produtos e vendas, as mensagens de validação/erro, os rótulos de acessibilidade e os comprovantes usam o idioma configurado no Android. No Android 13 ou superior, também é possível escolher o idioma do SmartPOS nas configurações de idioma de aplicativos do sistema. Em versões anteriores, o app acompanha os idiomas do aparelho.

Português é o padrão quando não há um idioma compatível. As variantes regionais de inglês e espanhol usam as respectivas traduções. O catálogo explícito `values-pt` garante que português tenha prioridade quando inglês for um idioma secundário do aparelho; ele deve permanecer igual ao catálogo padrão `values`. O build limita os idiomas dos recursos a `pt`, `en` e `es`, para que traduções de bibliotecas não interfiram na escolha do idioma.

Datas e separadores numéricos acompanham o idioma de exibição. A moeda continua sendo o real brasileiro (BRL), sem conversão; nomes de produtos, unidades, formas de pagamento e dados digitados pelo operador são preservados como recebidos. A entrada de decimais aceita vírgula ou ponto e mantém o formato da API. Mensagens retidas em ViewModels são resolvidas ao renderizar, permitindo atualizar o idioma após recriar a Activity.

Os textos ficam em `core/ui/src/main/res/values*/strings.xml`, com plurais e argumentos posicionais. `LocalizationCatalogTest` verifica a cobertura e os argumentos dos catálogos; `LocaleFormattingTest` verifica os formatos e valores monetários. `LocalizationTest` exercita inglês e espanhol em contextos Android isolados, incluindo troca de idioma, acessibilidade, rascunho de venda e comprovantes, com telas limitadas a 360 × 640. Os testes anteriores usam português apenas no processo de instrumentação, sem mudar o idioma do aparelho.

Os testes de localização cobrem inglês e espanhol e incluem os fluxos de autenticação, conta, produtos e vendas.

## OpenSpec

O projeto usa o fluxo `spec-driven` do OpenSpec, com configuração em `openspec/config.yaml`. Os [requisitos de localização](openspec/specs/app-localization/spec.md) descrevem o comportamento implementado. A mudança arquivada `add-english-spanish-localization` registra proposta, requisitos, decisões técnicas e tarefas da tradução. Para verificar as especificações:

```bash
openspec validate --all --strict --no-interactive
```

## Autenticação

- `POST /api/v1/auth/login` envia `email` e `password`. O resultado é um par de tokens após a validação das credenciais.
- `POST /api/v1/auth/refresh` envia `refreshToken` e substitui os dois tokens pela resposta.
- `POST /api/v1/auth/logout` revoga a sessão pelo refresh token atual e apaga a sessão local.
- A sessão é persistida com AES-GCM e chave no Android Keystore, fora do backup. A senha não é persistida.
- O access token é renovado com uma margem de 30 segundos antes de vencer, com verificação enquanto o app está em primeiro plano e ao voltar para ele.
- O cliente autenticado do Retrofit inclui o bearer token, renova após `401` e repete a requisição uma vez. As chamadas concorrentes compartilham a mesma renovação.
- Falhas temporárias de conexão preservam a sessão para uma nova tentativa. Refresh inválido ou expirado leva de volta ao login.
- O logout sempre remove a sessão do terminal. Caso a API esteja indisponível, a tela informa que a revogação no servidor não pôde ser confirmada.

## Home e unidades

Após autenticar, a Home carrega o catálogo da unidade selecionada em uma grade de produtos com nome, preço unitário, busca e controles de quantidade. O rodapé mostra os itens selecionados, o total e o botão Continuar para revisar a venda.

- O menu lateral oferece Nova venda, Histórico de vendas e Configurações.
- Configurações exibe a saudação e a conta carregadas por `GET /api/v1/me`, a unidade atual carregada por `GET /api/v1/me/units`, e os atalhos Gerenciar produtos, Histórico de vendas, Minha conta, Atualizar dados e Sair da conta.
- Com mais de uma unidade ativa, é possível pesquisar por nome ou código e confirmar a troca. A unidade selecionada é salva localmente por ID do usuário e validada novamente contra as unidades retornadas pela API. Com uma única unidade, o seletor não oferece troca.
- A escolha da unidade não altera os vínculos de acesso do usuário no servidor. A troca de unidade limpa a seleção de produtos e carrega o catálogo correspondente.
- Carregamento, falha de conexão e nova tentativa são tratados na tela. Sem uma unidade ativa, o operador pode consultar a situação em Configurações. O logout remove imediatamente os dados da Home.

Mockups aprovados: [Home](docs/home-redesign/home.png), [seleção](docs/home-redesign/home-sale.png), [menu lateral](docs/home-redesign/drawer.png) e [Configurações](docs/home-redesign/settings.png).

Capturas no emulador com dados de teste: [Home](docs/home-redesign/rendered/home-empty.png), [seleção](docs/home-redesign/rendered/home-selection.png), [menu lateral](docs/home-redesign/rendered/home-drawer.png) e [Configurações](docs/home-redesign/rendered/home-settings.png).

## Produtos e rascunho de venda

O catálogo consulta `GET /api/v1/units/{unitId}/products` em todas as páginas e busca o saldo em `GET /api/v1/units/{unitId}/products/{productId}/stock`. A busca local aceita nome, SKU e código de barras. Produtos e vínculos inativos não aparecem. Falha ao consultar estoque deixa o saldo indisponível e bloqueia a adição do item.

O cadastro envia `POST /api/v1/products`, associa o produto à unidade com preço por `POST /api/v1/units/{unitId}/products` e, quando informado, registra o estoque inicial por `POST /api/v1/units/{unitId}/products/{productId}/stock/movements` com tipo `ENTRY`. A API atual exige perfil `ADMIN` para esses endpoints; a tela informa a restrição em caso de `403`.

Se uma etapa falhar após criar o produto, o formulário preserva o progresso enquanto o app estiver aberto. Uma resposta perdida na associação é conferida por GET antes de repetir a associação. Uma entrada inicial de estoque com resultado incerto só é conferida no histórico de movimentos por referência; ela não é repetida automaticamente, evitando duplicar o saldo. Ao trocar de unidade, sair da conta ou encerrar o processo, esse progresso em memória é descartado; consulte o cadastro e o estoque antes de repetir um cadastro incompleto.

Na Home, o operador adiciona produtos à venda diretamente pela grade. Os controles de quantidade respeitam o estoque conhecido e o valor máximo permitido. O rascunho reúne os produtos selecionados mesmo quando a busca oculta alguns deles. O total usa centavos inteiros e `BigDecimal` na API.

O rascunho é mantido em memória, inclusive durante a recriação da Activity, e é descartado ao trocar de unidade, sair da conta, encerrar o processo ou criar a venda com sucesso. Continuar fica disponível quando há de 1 a 100 produtos válidos. Ao retornar do fluxo de venda, o catálogo é atualizado com o estoque atual. A API calcula os preços e totais da venda. Até confirmar a revisão, nenhuma venda ou movimentação de estoque é enviada.

Capturas renderizadas com dados de teste: [cadastro](docs/product-form-implemented.png) e [gerenciar produtos](docs/products-implemented.png).

## Fluxo de venda

O app usa os endpoints atuais do backend local, todos com autenticação e perfil `ADMIN`:

- `POST /api/v1/units/{unitId}/sales` cria a venda pendente com uma chave de idempotência, produtos, quantidades e desconto. Preços, itens e totais retornados pelo servidor passam a ser a referência da tela. A criação não reserva nem baixa estoque.
- `GET /api/v1/payment-methods` carrega todas as páginas das formas cadastradas. Somente formas ativas podem ser escolhidas; seus IDs reais são usados no pagamento. As telas tratam códigos `CASH`, `DINHEIRO`, `MONEY` e `ESPECIE` como dinheiro, com valor recebido e troco.
- `POST /api/v1/units/{unitId}/sales/{saleId}/complete` registra o recebimento confirmado pelo operador e conclui a venda. A baixa de estoque ocorre apenas no backend, na mesma transação. Totais zero enviam uma lista vazia de pagamentos.
- `GET /api/v1/units/{unitId}/sales` carrega o histórico por páginas, com os estados pendente, concluída, cancelada e estornada.
- `GET /api/v1/units/{unitId}/sales/{saleId}` consulta o resumo, os itens e os pagamentos originais. Uma venda pendente pode retomar o pagamento por essa tela.
- `POST .../{saleId}/cancel` e `POST .../{saleId}/refund` exigem motivo e confirmação do operador. O backend devolve os itens ao estoque quando aplicável e preserva o histórico dos pagamentos. O estorno financeiro é manual.

A revisão mostra produtos, desconto e total estimado. A seleção de pagamento usa o total confirmado pelo servidor. Dinheiro exige valor recebido suficiente e mostra o troco; Pix e cartão exigem confirmação explícita do recebimento. O backend atual não integra provedores, não gera QR Code Pix, não informa aprovação/recusa de adquirente e não recebe parcelas. Por isso o app não simula cobrança, QR Code, parcelamento ou aprovação automática.

A tela de resultado só informa conclusão após resposta ou consulta que confirme o estado no servidor. Falhas de conexão têm uma tela de verificação: criação repete exatamente a mesma chave e conteúdo; conclusão, cancelamento e estorno consultam o estado antes de repetir a operação. Trocar a forma de pagamento também consulta a venda antes de liberar nova escolha.

O rascunho é limpo quando a criação é confirmada. O contexto da operação em andamento usa `SavedStateHandle` para recuperação quando o Android restaura a Activity, validando conta e unidade. Trocar de unidade ou encerrar a sessão limpa o contexto local; vendas já criadas continuam no histórico do servidor. Após encerramento sem restauração do estado pelo Android, consulte o histórico antes de iniciar outra tentativa.

O comprovante não fiscal usa os dados retornados pela API e abre a impressão do Android, com geração de PDF e paginação. Impressão física depende de um serviço de impressão disponível no dispositivo; integração direta com a impressora proprietária do SmartPOS não faz parte deste fluxo.

Capturas com dados de teste: [revisão](docs/sale-review.png), [formas de pagamento](docs/sale-methods.png), [dinheiro e troco](docs/sale-cash.png), [Pix](docs/sale-pix.png), [crédito](docs/sale-credit.png), [débito](docs/sale-debit.png), [conclusão](docs/sale-completed.png), [falha de confirmação](docs/sale-failure.png) e [histórico](docs/sale-history.png).

## Validar

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

Os testes de autenticação, Home, produtos e vendas usam um servidor HTTP de teste e não dependem de contas reais. Os testes instrumentados precisam de um emulador ou dispositivo conectado.

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. A referência visual original está em [docs/login-reference.png](docs/login-reference.png).

A captura atual da tela de login, com o ícone SmartPOS também utilizado na Home, está em [docs/login-implemented.png](docs/login-implemented.png).

Os testes instrumentados usam arquivos e chaves de sessão próprios. O Gradle pode reinstalar ou remover os APKs ao executar `connectedDebugAndroidTest`; para manter o pacote e seus dados instalados, é possível instalar os APKs com atualização e executar o runner diretamente:

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.igorgoulart.smartpos.test/com.igorgoulart.smartpos.HiltTestRunner
```

O teste HiltAppJourneyTest abre a MainActivity com o grafo real de Hilt e Retrofit, substituindo apenas o endereço da API e o armazenamento por dependências de teste; cobre login, refresh, unidades, recriação da Activity e logout.

O teste `ProductsSaleJourneyTest` cobre cadastro, associação à unidade, estoque inicial, seleção direta de produtos na Home, busca, total e troca de unidade com o grafo real de Hilt e Retrofit. Ele verifica que preparar o rascunho não chama endpoints de venda ou pagamento e não registra saídas de estoque.

`SalesFlowJourneyTest` cobre criação, desconto, dinheiro e troco, Pix, instruções de cartão, retomada, resultado, histórico, cancelamento, estorno e recuperação após resposta perdida, com Hilt e Retrofit reais apontando para um servidor HTTP de teste. `SaleReceiptTest` valida o PDF paginado e o respeito à seleção de páginas para impressão. Nenhuma venda real é criada por esses testes.

Validação deste fluxo: build de debug, lint sem erros, 64 testes unitários e 14 testes instrumentados aprovados. O percurso de venda também foi repetido após o ajuste visual final em 360 × 640.
