# 02 — Auditoria Geral de Arquitetura, Produto, Navegação e i18n (`project-auditor`)

Auditoria técnica, de arquitetura, produto, navegação, internacionalização (i18n) e alinhamento documental realizada diretamente sobre o código-fonte do repositório.

---

## Sumário Executivo

O Morfia possui uma base de domínio e infraestrutura sólida (arquitetura hexagonal limpa no `domain`, execução segura via `ProcessBuilder` sem shell, persistência em JSON, suíte de testes). Contudo, a **camada de produto/UI (`com.ffmpegstudio.ui`) acumulou dívida técnica e fragmentação severa** ao longo das fases de expansão:

- **Inflação de navegação:** 13 abas planas na sidebar sem agrupamento, com alta sobreposição de funcionalidades e risco de corte vertical na altura mínima de janela (`620px`).
- **i18n incompleto e enganoso:** Embora `FEATURE_MATRIX.md` classifique `pt_BR / en` ao vivo como **Estável**, `FXMLLoader` não usa `ResourceBundle`, mais de 95% da UI está hardcoded e há mistura explícita de inglês e português **dentro das mesmas telas**.
- **Quebra de MVVM e acoplamento UI → Infrastructure:** 3 controllers não possuem ViewModel (`WorkspaceController`, `HistoryController`, `SetupWizardController`), vários controllers/ViewModels importam diretamente classes de `infrastructure` e 5 ViewModels executam `getCapabilities()` de forma síncrona na JavaFX Application Thread.
- **Funcionalidades documentadas sem UI real:** `ImageConversionOperation`, `PeriodicFramesOperation` e `MediaPreviewService` existem no backend/documentação como "Estável" ou "Parcial", mas não possuem nenhuma tela/controle conectado na interface.

---

## 1. Achados Críticos (Severidade: CRÍTICO)

### C1. Sistema de Internacionalização (i18n) quase inoperante e mistura severa de idiomas na mesma tela
- `messages_pt_BR.properties` e `messages_en.properties` possuem apenas **60 linhas** (~45 chaves), das quais a maioria (`common.*`, `error.*`, `settings.*`, `nav.diagnostics`) nunca é referenciada pela UI.
- `FFmpegStudioApp.java` (L32) e `MainLayoutController.loadViews()` (L193–259) instanciam todos os `FXMLLoader` **sem `ResourceBundle`**. Nenhum FXML utiliza `%chave`.
- `SettingsController.onSave()` chama `mainController.applyLocalizedLabels()` (L110–123), que **só atualiza 12 dos 13 botões da sidebar** (esquece `btnNavSetupWizard`). Nenhuma view interna muda de idioma ao vivo.
- **Mistura de idiomas dentro da mesma tela:**
  - `settings.fxml`: Card 1 e Card 3 em inglês (`"Engine & System Settings"`, `"Detected FFmpeg Capabilities"`), Card 2 e botão de hardware em português (`"Preferências Gerais e Aparência"`, `"Testar Encoders em Hardware Real"`).
  - `converter.fxml` + `ConverterViewModel.java`: FXML em inglês com `promptText="Carregar Preset..."`; ViewModel alterna mensagens em inglês (L50–54, L245–261) e português (L275–296).
  - `dashboard.fxml` + `DashboardController` + `DashboardViewModel` + `MainViewModel`: 100% hardcoded em inglês, contrastando com o resto do app em português.
  - `HistoryController.java` (L61) e `QueueController.java` (L188): misturam `"Todos"` / `"Pausar Fila"` com `status.name()` (`PENDING`, `RUNNING`, `COMPLETED`, `FAILED`, `CANCELLED`).

### C2. Funcionalidades documentadas como "Estável" ou "Parcial" não existem na camada de UI
- **Conversão de Imagens (`ImageConversionOperation`):** listada como **Estável** em `FEATURE_MATRIX.md` e `README.md`, mas não referenciada em nenhum Controller ou FXML.
- **Extração Periódica de Frames (`PeriodicFramesOperation`):** listada como **Estável**, mas `ToolsController`/`ToolsViewModel` só expõem extração de frame único (`ExtractFramesOperation`).
- **Preview de Vídeo Proxy e Forma de Onda PCM (`MediaPreviewService`):** instanciado em `AppContext.java` (L40, L62, L128), porém **nenhum Controller ou ViewModel chama `getMediaPreviewService()`**.

### C3. Inflação de telas na Sidebar (13 itens planos) e sobreposição grave de funcionalidades
- `main-layout.fxml` (L33–112) lista 13 botões planos sem agrupamento ou `ScrollPane` (~712px verticais vs `minHeight=620`).
- **Sobreposições diretas:**
  - `Converter` vs `Compressão`: ambos configuram H.264/H.265, CRF, Speed Preset, Resolução e AAC.
  - `Filtros` vs `Ferramentas` vs `Converter`: `FiltersController` duplica `Resize`, `Alterar FPS`, `Volume`, `Normalização EBU R128` e `Mono/Estéreo`.
  - `Legendas` vs `Streams & Metadados`: ambos listam legendas, editam `language`, `title`, `Default` e fazem remux.
  - `Assistente FFmpeg` vs `Configurações`: assistente de 9 etapas ocupa item permanente de 1º nível duplicando detecção e capacidades.
  - `Dashboard` vs `Biblioteca`: ambos têm DropZone; a do Dashboard ignora a Biblioteca e abre o Converter direto.

---

## 2. Achados de Alta Severidade (Severidade: ALTO)

### A1. Quebra do padrão MVVM e acoplamento direto `UI → Infrastructure`
- **3 Controllers sem ViewModel:** `WorkspaceController` (chama `MediaLibraryService` e `DesktopIntegrationService`), `HistoryController` (depende de `JsonQueueHistoryRepository`, cast `(JobQueueService)` e `DesktopIntegrationService`) e `SetupWizardController` (importa `ExecutableResolver` e `PlatformInfo` diretamente, com 320 linhas de estado no controller).
- **Acoplamentos `UI → Infrastructure`:** `ConverterViewModel` importa `FFmpegCommandBuilder`; `SettingsViewModel` importa `FileSystemService`; `CompressionController` e `ToolsController` chamam `DesktopIntegrationService.openDirectory(...)`; `SettingsController.onProbeHardware()` acessa `AppContext` diretamente contornando o ViewModel.

### A2. Bloqueio síncrono da JavaFX Application Thread em 5 ViewModels
- Chamadas síncronas a `capabilitiesUseCase.getCapabilities(...)` na UI thread:
  - `CompressionViewModel`: `initCodecs()` (L96, no startup!) e `startCompression()` (L208).
  - `ToolsViewModel`: `executeOperation()` (L299).
  - `ConcatViewModel`: `revalidate()` (L171), `executeConcat()` (L188), `addToQueue()` (L225).
  - `SubtitlesViewModel`: `execute()` (L130), `addToQueue()` (L164).
  - `FiltersViewModel`: `revalidateAndPreview()` (L145), `execute()` (L200), `addToQueue()` (L236).

### A3. Bug de Binding Bidirecional em `ListCell` reciclada (`StreamsMetadataController`)
- `StreamsMetadataController.java` (`StreamItemCell.updateItem()`, L169–189): chama `unbind()` em propriedades ligadas por `bindBidirectional(...)`. Em JavaFX, `unbind()` não remove bindings bidirecionais, podendo sobrescrever dados de outra `StreamItem` ao rolar a lista e vazar listeners.

### A4. Tema Claro (`light-theme.css`) visualmente quebrado por cores escuras inline hardcoded
- `ConcatController` (L159–160), `FiltersController` (L282), `StreamsMetadataController` (L150–151), `QueueController` (L151–152), `converter.fxml` (L55, L58–59) e `tools.fxml` (L90, L134) usam `#f8fafc`, `#1e2436` e `#a5b4fc` inline, tornando textos ilegíveis no tema claro.

### A5. Bugs funcionais e fluxos quebrados na UI
- `MainLayoutController.setActiveNav()` (L395–409) esquece `btnNavSetupWizard`.
- `ConcatViewModel` (L196, L231) passa `clips.get(0).metadata()` (duração só do 1º clipe) para `ProcessingJob.create(...)`, saturando o progresso em 100% antes do fim.
- `ToolsViewModel` (L234, L242) força sufixo `"_trim.mp4"` mesmo em Corte Rápido (`-c copy`) de `.mkv`/`.webm`/`.mov`.
- `QueueController.QueueJobListCell` (L193–199) não trata visualmente `JobStatus.INTERRUPTED` (e `HistoryController.cmbStatusFilter` também omite `INTERRUPTED`).
- Inconsistência de `defaultOutputDir()`: respeitado apenas em `ConverterViewModel`, ignorado nos outros 7 ViewModels.
- `HistoryController` (L183–187): `"Duplicar na Fila"` executa silenciosamente sem feedback visual.

---

## 3. Achados de Média e Baixa Severidade

- **M1 (Documentação desalinhada):** `docs/UI_DESIGN_SYSTEM.md` e `docs/ARCHITECTURE.md` ainda usam o nome "FFmpeg Studio", paleta antiga e omitem `SetupWizardController` e `infrastructure/platform`.
- **M2 (`FiltersController` inflado):** 28 strings hardcoded, `if/else if` de 55 linhas e `switch` de 35 linhas instanciando filtros do domínio via 4 `TextField` genéricos (`txtParam1..4`).
- **M3 (Duplicação nos ViewModels):** `ConverterViewModel.startConversion()` ainda usa construtor legado de `ProcessingJob`; 6 ViewModels repetem boilerplate de execução; `ToolsViewModel` só preenche `commandPreview` após clicar em Executar.
- **M4 (Dois mecanismos de autodetecção):** `SettingsViewModel.autoDetectPaths()` usa `FileSystemService.findInPath(...)`, enquanto `SetupWizardController` usa `ExecutableResolver.current().resolve(...)`.
- **B1/B2:** Baixo contraste de `.nav-button-active .nav-icon`; `.status-footer` azul escuro em superfície oliva; placeholder `"v8.1.3"` hardcoded em `main-layout.fxml:123`; imports `java.awt.Desktop` não utilizados em `WorkspaceController` e `HistoryController`.

---

## 4. Recomendações Priorizadas de Refatoração Estrutural

1. **Consolidar navegação de 13 abas planas para 6–7 módulos coesos com grupos semânticos**, transformando o Assistente FFmpeg em fluxo modal/sob demanda.
2. **Implementar i18n real com `ResourceBundle` em todos os `FXMLLoader`** e migrar 100% das strings hardcoded.
3. **Saneamento MVVM e thread safety:** criar portas na camada `application` para eliminar imports `infrastructure.*` da UI; tornar todas as leituras de `capabilities` assíncronas; corrigir `unbindBidirectional`, progresso de concatenação, extensão do trim e `defaultOutputDir()`.
4. **Alinhar documentação à realidade do código** (ou conectar `ImageConversionOperation`, `PeriodicFramesOperation` e `MediaPreviewService` à UI).
