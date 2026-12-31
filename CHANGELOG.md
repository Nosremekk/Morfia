# Changelog

Todas as alterações notáveis deste projeto serão documentadas neste arquivo.
O formato segue o padrão [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Adicionado
- **Auditoria Geral de UX, UI, Arquitetura e QA (`docs/audits/general-audit-2026-12/`):** diagnóstico técnico estruturado em 4 frentes (Design System, Arquitetura/Produto, QA/Testes e Fluxos de Usuário Final).
- **Design System Unificado (`base.css` + tokens `-mf-*`):** folha estrutural compartilhada com 41 tokens Looked-Up Colors em paridade total entre tema escuro (*Morfia Workstation*) e tema claro (*Morfia Daylight*), incluindo estilização completa de controles nativos JavaFX (`TextArea`, `CheckBox`, `RadioButton`, `Separator`, `Tooltip`, `ContextMenu`, `Spinner`, `DialogPane`).
- **Hub Início e Sidebar Agrupada:** barra lateral organizada em 5 grupos semânticos com contador dinâmico `Fila (N)` e rodapé de status clicável; tela inicial redesenhada em português com Dropzone amigável e 6 cards de ação rápida.
- **Modo Simples vs. Opções Avançadas:** controles técnicos, logs e prévia de comando FFmpeg recolhidos em `TitledPane` nas telas de Conversão, Compressão, Ferramentas, Filtros e Juntar Vídeos; legenda intuitiva no controle de qualidade CRF; botões `Abrir Arquivo` e `Abrir Pasta` pós-conclusão; controles dinâmicos por filtro em `Filtros` e por ação em `Legendas`; detecção automática de modo em `Juntar Vídeos`; `Configurações` reorganizada em 3 abas limpas (**Geral**, **Desempenho & GPU**, **FFmpeg & Capacidades**).
- **Pacote Avançado de Produtividade e UX:** notificações **Toast** (`UiComponents.showToast`), **Paleta de Comandos (`Ctrl+K`)**, atalhos `Ctrl+1..5`, memória de tamanho/maximização de janela e última pasta (`UiPreferences`), **Sticky Footer** em Converter/Compressão/Filtros/Configurações, **Dropzone Inteligente** no Início, miniatura de vídeo e resumo legível de 1 linha, **confirmação de sobrescrita inteligente** (`Salvar como (1)` / `Substituir` / `Cancelar`), salvar presets personalizados, botões `Reverter Padrão`, tooltips educativos, opção **Iniciar fila automaticamente**, reordenação por **drag-and-drop** na Fila e em Juntar Vídeos, drag-and-drop de arquivos em todas as telas e **Assistente FFmpeg enxuto em 3 etapas**.
- **Integração Completa de Recursos do Backend na UI (`tools.fxml`):** campo de destino editável, prévia visual de frames de início/fim no Corte e no GIF (`FilterPreviewService`), **forma de onda PCM + prévia de áudio + proxy rápido 640p** (`MediaPreviewService`), **Extração Periódica de Frames** (`PeriodicFramesOperation`) e nova aba **Converter Imagens** em lote (`ImageConversionOperation`).
- **Cobertura de Testes de Regressão e ViewModels:** expansão da suíte automatizada de **106 para 159 testes** (43 classes), incluindo `OutputPathValidatorTest`, `TranscodeMediaServiceTest`, `AppContextLifecycleTest`, `UiRegressionBugsTest`, testes unitários de ViewModels e isolamento de `FxmlLoadingTest` via `AppContext.createIsolated(...)`.

### Corrigido
- **Progresso da Fila (bug de 100x):** normalização da barra de progresso para `0.0..1.0` e percentual `0%..100%` em `JobQueueService`, `QueueViewModel` e `QueueController`.
- **Bloqueios na `JavaFX Application Thread`:** execução assíncrona de `CompressionViewModel.initCodecs()`, `getCapabilities()` nos ViewModels, Pass 1 do Two-Pass Loudnorm em `TranscodeMediaService`, `SetupWizardController.autoDiscoverExecutables()`, `HistoryController.refresh()` e exportação de diagnósticos.
- **Primeiro Uso sem FFmpeg e Encerramento Seguro:** desabilitação correta de ferramentas dependentes e atalhos quando o FFmpeg não está disponível; rastreamento de operações diretas no `AppContext` com confirmação ao fechar e encerramento limpo de processos `ffmpeg` e `.~tmp_*`.
- **Integridade de Bindings e Fluxos:** `unbindBidirectional` em `StreamsMetadataController.StreamItemCell`, contagem imediata de legendas em `SubtitlesViewModel`, preservação de extensão não-MP4 no corte rápido (`Trim`), tratamento amigável de colisão de destino na fila, remoção de jobs finalizados (`COMPLETED`/`FAILED`/`CANCELLED`/`INTERRUPTED`), persistência completa de mutações da fila, proteção contra sobrescrita (`OutputPathValidator`) e tradução amigável de erros (`FailureClassifier`).
- **Renderização de Ícones e Estilos:** correção de ícones vetoriais *stroke-based* em `IconHelper` (encapsulados em `StackPane` de tamanho fixo), remoção de 100% dos estilos inline hardcoded em FXMLs e Controllers, eliminação de mistura inglês/português e aplicação automática do tema ativo nos diálogos `Alert`.

---

## [1.0.0-rc.1] — 2026-11-21 (Primeira Release Candidate Pública)

Publicada oficialmente no GitHub: [Morfia v1.0.0-rc.1](https://github.com/Nosremekk/Morfia/releases/tag/v1.0.0-rc.1)  
Tag: [`v1.0.0-rc.1`](https://github.com/Nosremekk/Morfia/releases/tag/v1.0.0-rc.1) apontando para o commit `ba370c1831bc97f7af2e76561095d591a3709fac`.

### Adicionado
- **Identidade Definitiva (`Morfia`)**: Consolidação da marca Morfia (`AppIdentity.java`), paleta retrô inspirada em estações multimídia dos anos 1990/2000 (`dark-theme.css`), logotipo SVG original (`docs/branding/logo/morfia-logo.svg`), PNGs (16–1024px) e `morfia.ico` em `packaging/icons/`.
- **Decisões do Proprietário (`docs/decisions/OWNER_DECISIONS.md`)**: Registro formal de KD-001 a KD-009.
- **Camada Multiplataforma (`infrastructure/platform`)**: `PlatformInfo`, `PlatformDirectories` (XDG Linux, `APPDATA`/`LOCALAPPDATA` Windows, `~/Library/*` macOS + migração não destrutiva e idempotente de `~/.config/ffmpeg-studio` para `~/.config/morfia`), `ExecutableResolver`, `DesktopIntegrationService` e `ProcessLifecycleService`.
- **Assistente de Configuração FFmpeg (`SetupWizardController` / `setup-wizard.fxml`)**: Fluxo guiado em 9 etapas com detecção do SO, busca automática, verificação de versões/capacidades, seleção manual, instruções por plataforma, teste final e seção Sobre/Licenciamento; permite abertura do app sem FFmpeg desabilitando apenas operações dependentes.
- **Licenciamento e Governança**: `LICENSE` (MIT, `Copyright (c) 2026 Emerson Vinicius Santos de Santana`), `THIRD_PARTY_NOTICES.md`, `CONTRIBUTING.md`, `SECURITY.md`, `docs/FEATURE_MATRIX.md`, `docs/releases/1.0.0-rc.1.md`, templates GitHub e workflows multiplataforma.
- **Artefatos Oficiais de Distribuição**:
  - Linux `x86_64`: `.tar.gz` portátil, `.rpm` (Fedora) e `.deb` (Ubuntu 24.04 com runtime `jlink` integrado).
  - Windows `x86_64`: `.zip` portátil, `.exe` e `.msi` (`0.99.1`).
  - Manifesto de verificação `SHA256SUMS`.
- **Segurança de Dependências e SBOM**: Zero vulnerabilidades no Trivy após atualização de Jackson para `2.18.11` e Logback para `1.5.34`.

### Anteriormente (Fases 1 a 5)
- **Fase 5**: Tema claro/escuro ao vivo, internacionalização (`pt_BR`/`en`), Workspace de mídia compartilhado, proxy de vídeo e forma de onda/reprodução de áudio PCM, fila persistente com recuperação `INTERRUPTED`, histórico, classificação de erros, diagnóstico sanitizado, normalização `loudnorm` em 2 passagens, extração periódica de frames, conversão de imagens e proteção de RAM no filtro `reverse`.
- **Fase 4**: Concatenação rápida/compatível, gerenciamento e queima de legendas, motor tipado de filtros, pré-visualização Antes/Depois, gerenciamento de streams/metadados e sondagem de aceleração por hardware em 3 níveis.
- **Fase 3**: Compressão dedicada, ferramentas de áudio, cortes, GIFs em 2 passagens, extração de frames, fila concorrente e sistema de presets JSON.
- **Fases 1–2**: Arquitetura hexagonal + MVVM, detecção de FFmpeg/FFprobe, inspeção JSON via FFprobe, pipeline de transcodificação e monitor de progresso.
