# 03 — Auditoria de QA, Bugs Funcionais e Cobertura de Testes (`qa-tester`)

Auditoria realizada por inspeção estática completa dos Controllers, ViewModels, Services, FXMLs e suíte de testes, combinada com execução real de `mvn test` (**106 testes executados, 0 falhas, 0 erros, 0 skipped, ~26.6s**).

---

## 1. Análise Real da Cobertura de Testes (106 Testes vs. Pontos Cegos Críticos)

### O que os 106 testes realmente garantem
A suíte possui **31 classes de teste**:
- **Domínio puro (9 classes / ~29 testes):** construção de comandos e validações de operações (`AudioToolsOperation`, `CompressOperation`, `ConcatOperation`, `SubtitleOperation`, `TrimOperation`, `GenerateGif`/`ExtractFrames`, `FilterGraphBuilder`, `ConversionValidator`, `ProcessingJob`).
- **Infraestrutura & Integração FFmpeg/FFprobe (19 classes / ~57 testes):** `FFmpegCommandBuilder`, `FFmpegProgressParser`, `FFmpegProcessExecutor`, `FFprobeClient`, `FFmpegCapabilityDetector`, repositórios JSON, `FileSystemService`, `PlatformDirectories` e testes de integração executando FFmpeg real em mídias sintéticas (`lavfi`).
- **Camada de Aplicação (2 classes / 6 testes):** `HardwareAccelerationServiceTest` (2) e `JobQueueServiceTest` (4).
- **Camada de UI (1 classe / 14 execuções parametrizadas):** `FxmlLoadingTest` — **apenas verifica se os 14 arquivos `.fxml` carregam sem lançar exceção**.

### Pontos cegos críticos (0% de cobertura)
1. **Zero testes de ViewModels (11 classes)** e **Zero testes de Controllers (14 classes)**.
2. **`FxmlLoadingTest` não isola ambiente:** executa `AppContext.getInstance()`, lendo `~/.config/morfia/settings.json` real do usuário e disparando processos reais do sistema durante o teste.
3. **Zero testes de persistência/restauração de fila e histórico** (`JobQueueService` + `JsonQueueHistoryRepository`).
4. **Zero testes de `getAggregateProgress()`**, permitindo a passagem de um bug de 100x na UI da fila.
5. **Zero testes de comportamento sem FFmpeg/FFprobe** na UI (primeiro uso, botões desabilitados, `SetupWizardController`).
6. **Zero testes de ciclo de vida/fechamento da janela** (`FFmpegStudioApp.setOnCloseRequest` + `AppContext.shutdown()`).

---

## 2. Bugs Funcionais, Falhas Silenciosas e Riscos de Usabilidade Encontrados

### Severidade CRÍTICA

1. **Barra de progresso e percentual da Fila multiplicados por 100x (exibe até `10000%`)**
   - **Onde:** `JobQueueService.getAggregateProgress()` (L284–294), `QueueViewModel.refreshFromQueueService()` (L90) e `QueueController.setupBindings()` (L71–76).
   - **Evidência:** `getAggregateProgress()` retorna média em `0.0..100.0`; `QueueController` faz bind direto no `ProgressBar` (que espera `0.0..1.0`) e ainda faz `Math.round(p.doubleValue() * 100) + "%"`, exibindo `5000%` ou `10000%`.

2. **Bloqueio da `JavaFX Application Thread` por processos externos FFmpeg**
   - `CompressionViewModel.initCodecs()` (L98–109): executa 6 processos `ffmpeg` sincronamente na UI thread durante o carregamento de views (comprovado no log do `FxmlLoadingTest`).
   - `TranscodeMediaService.executeJob()` (L48, L129–143): executa `detectCapabilities()` e o **Pass 1 do Two-Pass Loudnorm sincronamente** (`Duration.ofMinutes(10)`) na thread chamadora (UI thread quando acionado por `ToolsViewModel.executeOperation()`), congelando a janela sem possibilidade de cancelar.
   - `FiltersViewModel`, `ToolsViewModel`, `ConcatViewModel` e `SubtitlesViewModel` invocam `capabilitiesUseCase.getCapabilities(...)` na UI thread.
   - `SetupWizardController.autoDiscoverExecutables()` (L217) e `HistoryController.refresh()` (L81 — lê e parseia JSON do disco na UI thread a cada tecla digitada em `txtSearch`).

3. **Primeiro uso sem FFmpeg: ferramentas NÃO ficam desabilitadas e Dashboard não atualiza estado**
   - **Onde:** `MainViewModel.java:18`, `MainLayoutController.java:80-89`, `DashboardViewModel.java:22`, `DashboardController.java:53-65`.
   - **Evidência:** `systemReady` e `ready` iniciam como `false`. Os listeners só disparam em mudança de valor (`false -> true`). Sem FFmpeg no startup, `updateFfmpegDependentNav(false)` nunca é chamado, deixando botões habilitados e `statusDot` preso em `dot-warning`. Além disso, atalhos em `WorkspaceController` e `DashboardController` abrem ferramentas mesmo sem FFmpeg.

4. **Fechar o app durante operação direta abandona processos FFmpeg órfãos sem pedir confirmação**
   - **Onde:** `FFmpegStudioApp.java:51-67` e `AppContext.shutdown()` (L143–147).
   - **Evidência:** `setOnCloseRequest` verifica apenas `getQueueService().getActiveJobsCount() > 0`. Operações diretas não são rastreadas, fecham sem confirmação e deixam processos `ffmpeg` e arquivos `.~tmp_*` ativos.

5. **Corrupção de dados em `StreamsMetadataController.StreamItemCell` por `unbind()` incorreto**
   - **Onde:** `StreamsMetadataController.java:175-186`.
   - **Evidência:** `unbind()` não remove `bindBidirectional(...)`; células recicladas acoplam múltiplos `StreamItem`s simultaneamente.

### Severidade ALTA

6. **Exceção não tratada (`IllegalArgumentException`) na UI thread ao adicionar tarefa duplicada à Fila:** `JobQueueService.validateNoDestinationCollision()` lança exceção que nenhum ViewModel captura.
7. **Botão `"✕"` (Remover) da Fila é morto para jobs `COMPLETED`, `FAILED` e `CANCELLED`:** `JobQueueService.removeJob()` só remove se `status == PENDING`.
8. **Persistência da Fila dessincronizada em disco:** `addJobs()`, `removeJob()`, `moveJobUp()`, `moveJobDown()`, `cancelJob()`, `cancelAll()` e `clearFinished()` não chamam `persistQueueState()`.
9. **Jobs em lote na Fila não exibem progresso (sempre 0% até concluir):** `QueueViewModel.addBatchFiles()` (L118) cria job com metadados `null` (`duration == 0`).
10. **Exportar Diagnóstico salva literalmente `"Gerando diagnóstico local..."`:** `HistoryController.handleExportDiagnostics()` (L113–128) abre o `FileChooser` e salva o texto antes da conclusão assíncrona de `handleGenerateDiagnostics()`.
11. **Contagem de legendas sempre defasada em `SubtitlesController`:** `SubtitlesViewModel.loadMedia()` (L86–88) seta `currentMedia` antes de popular `subtitleStreams`.
12. **Corte Rápido (`Trim`) quebra para formatos não-MP4:** `ToolsViewModel` (L244, L252) fixa sufixo `_trim.mp4`.
13. **Sidebar sem scroll corta botões e status em `960x620`:** `main-layout.fxml` empilha 13 botões sem `ScrollPane`.

### Severidade MÉDIA

14. **Dessincronização após aplicar Presets/Perfis:** `ConverterController` (`sliderCrf`) e `CompressionController` (`cmbAudioBitrate`) têm listener unidirecional (UI → ViewModel), ficando desatualizados ao aplicar presets.
15. **Botões habilitados sem mídia e falhas silenciosas:** 6 controllers não desabilitam botões quando `mf == null` (retornam silenciosamente); `ToolsController` não desabilita botões durante `isProcessing`; `WorkspaceController` passa `onError = null` para `AsyncHelper`.
16. **Ordem aleatória de clipes em `ConcatViewModel.addFiles()`** (probes paralelos) e extensão não atualizada ao mudar `targetContainer`.
17. **Validação silenciosa de entrada:** `ToolsViewModel.parseTimestamp()` engole erros retornando `Duration.ZERO`; `FiltersController` cai em defaults silenciosos; `"Nenhuma faixa de áudio encontrada"` selecionável no combo gera índice `0`.
18. **Re-renderização destrutiva da `ListView` da Fila:** `QueueViewModel.refreshFromQueueService()` chama `jobsList.setAll(all)` a cada update de progresso, prejudicando cliques e seleção.
19. **Idioma e navegação incompletos + race condition no `SetupWizardController`** ao avançar/voltar rapidamente entre etapas assíncronas.
20. **Erros técnicos crus do FFmpeg** (`stderr` última linha) expostos diretamente nos labels sem tradução amigável.
21. **Proteção inconsistente contra sobrescrita (`output == input` ou `outputPath.isBlank()`)** antes de enfileirar em múltiplos ViewModels.

---

## 3. Matriz de Cenários Críticos de Teste E2E / UX

| ID | Fluxo / Cenário | Critério de Aceitação |
| :--- | :--- | :--- |
| **QA-01** | Primeiro uso sem FFmpeg/FFprobe | Todos os botões dependentes desabilitados desde o boot (inclusive via Dashboard/Workspace); zero travamentos. |
| **QA-02** | Setup Wizard + navegação rápida | Sem I/O na UI thread; sem race condition entre etapas; atualização imediata do estado pronto. |
| **QA-03** | Janela mínima (`960x620`) | Sidebar rolável, nenhum botão/barra cortado em tema claro e escuro. |
| **QA-04** | Workspace → Ferramentas | Erros de importação exibidos; arquivos ausentes sinalizados; metadados e contagem de legendas corretos. |
| **QA-05** | Conversão/Compressão com Presets | Controles refletem valores do preset; cancelamento encerra processo e limpa `.~tmp_*`; sobrescrita bloqueada. |
| **QA-06** | Ferramentas (Loudnorm 2-pass, Trim não-MP4) | UI responsiva no Pass 1 do Loudnorm; Trim preserva extensão compatível; timestamp inválido mostra erro. |
| **QA-07** | Fila completa + reinício | Progresso 0..100%; colisão mostra alerta amigável; `"✕"` remove jobs finalizados; persistência exata em disco. |
| **QA-08** | Fechar app com operação direta ativa | Pede confirmação, encerra processo `ffmpeg` e apaga temporários. |
| **QA-09** | Filtros + Preview + Debounce | Entradas inválidas bloqueadas; preview descarta obsoletos e limpa cache no shutdown. |
| **QA-10** | Concatenação & Streams/Metadados | Ordem preservada; extensão acompanha container; `StreamItemCell` sem vazamento de binding. |
| **QA-11** | Histórico & Diagnóstico | Busca assíncrona; duplicação com feedback; exportação aguarda geração concluída. |
| **QA-12** | Troca de Idioma e Tema em Runtime | Todas as telas atualizam tema e idioma sem texto ilegível ou mistura de idiomas. |

---

## 4. Recomendações de Cobertura Automatizada

1. Criar testes unitários de **ViewModels** com fakes leves cobrindo `QueueViewModel`, `ConverterViewModel`, `CompressionViewModel`, `ToolsViewModel`, `SubtitlesViewModel` e `MainViewModel`.
2. Isolar `FxmlLoadingTest` com `AppContext` de teste e diretório temporário, validando **zero subprocessos na JavaFX Application Thread** no carregamento de views.
3. Expandir `JobQueueServiceTest` para cobrir `getAggregateProgress()`, `removeJob()` em estados finais e persistência/restauração completa via `JsonQueueHistoryRepository`.
