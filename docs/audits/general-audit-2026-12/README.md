# Auditoria Geral do Morfia — Consolidado Executivo (UX, UI, Arquitetura e QA)

- **Data:** 30/12/2026
- **Versão Auditada:** `1.0.0-rc.1` (branch `main`)
- **Escopo:** Auditoria completa da experiência do usuário final, identidade visual/CSS, arquitetura de informação, aderência MVVM/Hexagonal, bugs funcionais e cobertura real de testes.
- **Equipe de Agentes Especializados:**
  1. **Design & UI Specialist** (`design-specialist`) → [01-design-ui-audit.md](01-design-ui-audit.md)
  2. **Project & Architecture Auditor** (`project-auditor`) → [02-architecture-product-audit.md](02-architecture-product-audit.md)
  3. **QA & Reliability Tester** (`qa-tester`) → [03-qa-bugs-testing-audit.md](03-qa-bugs-testing-audit.md)
  4. **UX Flow & Product Simplifier** (`ux-simplifier`) → [04-ux-flows-simplification.md](04-ux-flows-simplification.md)

---

## 1. Diagnóstico Executivo: Por que o Morfia hoje parece feio, confuso e pouco funcional

O núcleo de engenharia do Morfia (domínio, execução segura de processos via `ProcessBuilder`, persistência atômica e testes de integração FFmpeg) é consistente. Entretanto, a **camada de produto e interface (`com.ffmpegstudio.ui`) acumulou cinco problemas estruturais graves** que explicam diretamente a percepção de aplicativo feio, complicado e confuso para o usuário final:

1. **Dois temas colados pela metade + ícones SVG quebrados + vazamento do Modena:**
   - `dark-theme.css` mistura a paleta retrô oliva/bege (`#171B18`, `#1F2420`, `#B7C99B`) com ~60% de seletores da paleta azul-marinho/índigo antiga (`#161923`, `#222738`, `#6366f1`).
   - `light-theme.css` (161 linhas vs 553 do dark) está sem ~25 componentes e ainda tem cores brancas hardcoded (`#f8fafc`) em FXMLs e células Java, deixando textos **invisíveis** no tema claro.
   - `IconHelper.java` usa paths vetoriais *stroke-based* dentro de `SVGPath` (que renderiza apenas `-fx-fill`), deixando vários ícones invisíveis ou deformados em triângulos sólidos.
   - `TextArea`, `CheckBox`, `RadioButton`, `Separator`, `ContextMenu`, `Tooltip` e diálogos `Alert` não têm CSS e vazam o estilo cinza/branco padrão do JavaFX (Modena).
2. **Arquitetura de informação inflada e orientada ao FFmpeg (não ao usuário):**
   - A sidebar tem **13 botões planos** sem agrupamento e sem `ScrollPane` (cortando itens na altura mínima de `620px`).
   - A tela inicial (`dashboard.fxml`) exibe 4 cards de engenharia (`VIDEO ENCODERS`, `AUDIO ENCODERS`, `HW ACCELERATION`, `AV FILTERS`) em vez de ajudar o usuário a realizar uma tarefa.
   - Funcionalidades se sobrepõem (`Converter` vs `Compressão`, `Filtros` vs `Ferramentas`, `Legendas` vs `Streams & Metadados`, `Dashboard` vs `Biblioteca`, `Assistente FFmpeg` vs `Configurações`).
   - Telas como `tools.fxml` (4 ferramentas sem seletor de destino e sem prévia de corte), `filters.fxml` (`Param 1..4` genéricos para 28 filtros) e `converter.fxml` (slider CRF `0–51` sem explicação, comando FFmpeg e console abertos o tempo todo, sem botão "Abrir Pasta") geram alta fricção.
3. **Mistura de idiomas ("portuglês") e i18n praticamente inoperante:**
   - Nenhum `FXMLLoader` carrega `ResourceBundle`. Alternar o idioma em Configurações atualiza apenas 12 dos 13 botões da sidebar; telas como `settings.fxml` e `converter.fxml` misturam inglês e português no mesmo ecrã.
4. **Bugs funcionais graves e travamentos da UI Thread escondidos atrás de 106 testes verdes:**
   - Os 106 testes existentes cobrem bem o domínio/FFmpeg, mas têm **0% de cobertura em ViewModels e Controllers** (`FxmlLoadingTest` apenas verifica se o FXML abre sem exceção).
   - A barra de progresso da fila multiplica o percentual por **100x** (exibindo até `10000%`).
   - **5 ViewModels + `TranscodeMediaService`** executam processos `ffmpeg` (incluindo o Pass 1 do Loudnorm!) **sincronamente na `JavaFX Application Thread`**, congelando a janela.
   - Primeiro uso sem FFmpeg **não desabilita** os botões da sidebar (listener só reage a mudança de `false -> true`).
   - Fechar a janela durante uma conversão direta (fora da fila) **não pede confirmação** e abandona processos `ffmpeg` órfãos.
   - `StreamsMetadataController.StreamItemCell` usa `unbind()` em vez de `unbindBidirectional()`, corrompendo dados ao rolar a lista.
   - Clicar duas vezes em "Adicionar à Fila" lança `IllegalArgumentException` não tratada na UI thread.
5. **Funcionalidades prometidas na documentação sem interface conectada:**
   - `ImageConversionOperation`, `PeriodicFramesOperation` e `MediaPreviewService` existem no código, mas não estão conectados a nenhuma tela ou botão na UI.

---

## 2. Matriz Priorizada de Ação (Roadmap Recomendado)

### Fase A — P0: Correção de Bugs Críticos e Estabilização (Antes de qualquer nova feature)
1. **Corrigir bug de 100x no progresso da Fila** (`JobQueueService.getAggregateProgress()` / `QueueViewModel` / `QueueController`).
2. **Eliminar bloqueios da `JavaFX Application Thread`**: mover `CompressionViewModel.initCodecs()`, Pass 1 do `Loudnorm`, chamadas a `getCapabilities()` nos 5 ViewModels, `SetupWizardController.autoDiscoverExecutables()` e `HistoryController.refresh()` para `AsyncHelper`.
3. **Corrigir primeiro uso sem FFmpeg**: aplicar `updateFfmpegDependentNav(false)` no estado inicial em `MainLayoutController` e bloquear atalhos no `Dashboard`/`Workspace` quando o engine não estiver pronto.
4. **Proteger fechamento do app para execuções diretas**: rastrear handles ativos de operações diretas no `AppContext` (ou unificar toda execução pela fila) para pedir confirmação e encerrar processos `ffmpeg` + `.~tmp_*` ao fechar.
5. **Corrigir corrupção de binding em `StreamsMetadataController.StreamItemCell`** (`unbindBidirectional` com referência ao item anterior).
6. **Tratar exceções de colisão de destino na Fila** (`IllegalArgumentException` -> alerta amigável) e corrigir `removeJob()` para estados finais, persistência completa de fila (`addJobs`, `removeJob`, `moveJob`, `cancelAll`), contagem de legendas em `SubtitlesViewModel`, extensão do `Trim` para não-MP4 e exportação assíncrona de diagnósticos.

### Fase B — P1: Redesign Visual Coeso (Design System JavaFX Real)
1. **Unificar CSS em `base.css` + tokens `-mf-*` (`dark-theme.css` e `light-theme.css`)**: eliminar 100% da mistura oliva/azul-marinho e garantir paridade total entre tema escuro e tema claro.
2. **Estilizar todos os controles JavaFX órfãos**: `TextArea`, `CheckBox`, `RadioButton`, `Separator`, `ContextMenu`, `Tooltip`, `ScrollPane > .viewport`, `Spinner`, `DialogPane` (`UiComponents`).
3. **Corrigir `IconHelper.java`**: renderizar paths stroke-based com `-fx-fill: transparent` e `-fx-stroke` em `StackPane` de tamanho fixo; substituir `▲`, `▼`, `✕`, `➔` por ícones SVG; corrigir contraste de ícones em `.nav-button-active` e `.button-primary`.
4. **Remover todos os estilos inline com cores hardcoded** (`#f8fafc`, `#a5b4fc`, `#1e2436`, `#232838`) em FXMLs e Controllers; corrigir classes fantasma em `setup-wizard.fxml` e bug de `btnNavSetupWizard` em `setActiveNav()`.

### Fase C — P2: Simplificação de Produto, Navegação e Fluxos de Usuário Final
1. **Reorganizar a Sidebar (de 13 itens planos para 3 grupos limpos + `ScrollPane` + badge de Fila)**:
   - *Início* (hub orientado a objetivo com Dropzone Inteligente, sem cards de engenharia)
   - *Tarefas Rápidas*: `Converter`, `Reduzir Tamanho`, `Cortar & GIF`, `Juntar Vídeos`
   - *Avançado*: `Áudio & Volume`, `Filtros & Ajustes`, `Legendas`, `Faixas & Metadados`
   - *Atividade*: `Fila [badge]`, `Histórico`
   - *Rodapé*: `Configurações` (absorve Diagnóstico e Assistente FFmpeg sob demanda em 3 etapas) + status dot clicável.
2. **Separar Modo Simples (padrão) vs Opções Avançadas (`TitledPane` recolhido)** em todas as telas, incluindo preview de comando FFmpeg e logs recolhidos por padrão.
3. **Padronizar todas as telas em 3 blocos + rodapé fixo (sticky footer)**: Passo 1 (Arquivo), Passo 2 (Configuração simples + Avançado recolhido), Passo 3 (Destino + Botão com verbo claro + Adicionar à fila com toast/feedback) + Card de conclusão com **`Abrir Arquivo`** e **`Abrir Pasta`**.
4. **Refazer UX de `filters.fxml` e `subtitles.fxml`**: substituir `Param 1..4` por controles específicos por filtro; exibir em Legendas apenas os campos aplicáveis à ação escolhida; automatizar modo rápido/compatível em `Juntar Vídeos`.
5. **Internacionalização 100% real (`I18n` / `ResourceBundle`)** eliminando todo "portuglês" e traduzindo jargões técnicos para microcopy humana.

### Fase D — P3: Cobertura de Testes de UI/ViewModel e Alinhamento Documental
1. Criar testes unitários para os ViewModels críticos (`QueueViewModel`, `ConverterViewModel`, `CompressionViewModel`, `ToolsViewModel`, `SubtitlesViewModel`, `MainViewModel`).
2. Isolar `FxmlLoadingTest` (sem tocar `~/.config/morfia/` real) com asserção de zero subprocessos na UI thread.
3. Conectar `ImageConversionOperation`, `PeriodicFramesOperation` e `MediaPreviewService` à UI (ou ajustar honestamente `FEATURE_MATRIX.md` e `README.md`) e atualizar `UI_DESIGN_SYSTEM.md` e `ARCHITECTURE.md`.

---

## 3. Índice dos Relatórios Detalhados

- **[01 — Auditoria de Design, UI e Design System](01-design-ui-audit.md)** (`design-specialist`)
- **[02 — Auditoria Geral de Arquitetura, Produto e i18n](02-architecture-product-audit.md)** (`project-auditor`)
- **[03 — Auditoria de QA, Bugs Funcionais e Cobertura de Testes](03-qa-bugs-testing-audit.md)** (`qa-tester`)
- **[04 — Auditoria de Fluxos de Usuário Final e Simplificação de UX](04-ux-flows-simplification.md)** (`ux-simplifier`)
