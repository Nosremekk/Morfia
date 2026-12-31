# Arquitetura do Morfia

O **Morfia** adota uma variante da **Arquitetura Hexagonal (Ports and Adapters)** combinada com **Model-View-ViewModel (MVVM)** para a camada de apresentação desktop.

```mermaid
graph TD
    UI[Camada de Apresentação JavaFX / MVVM] --> Application[Camada de Aplicação / Casos de Uso]
    Application --> Domain[Camada de Domínio / Modelos Puros]
    Infrastructure[Adaptadores de Infraestrutura] --> Domain
    Application --> Infrastructure
    Infrastructure --> External[FFmpeg / FFprobe / Sistema de Arquivos]
```

---

## 1. Princípios Arquiteturais

### Desacoplamento do Domínio
O núcleo de negócio (`com.ffmpegstudio.domain`) não possui dependência com frameworks de interface gráfica (`javafx.*`), APIs nativas ou bibliotecas de terceiros como Jackson. O modelo é expresso em `records` imutáveis, validadores puros e interfaces (`Ports`). O namespace Java `com.ffmpegstudio.*` foi preservado na `1.0.0-rc.1` por decisão de estabilidade (`KD-001`), mantendo a identidade pública centralizada em `AppIdentity`.

### Segurança na Execução de Processos
A camada de infraestrutura (`FFmpegProcessExecutor` e `FFmpegCommandBuilder`) proíbe concatenações de strings para shell (`/bin/sh -c`, `cmd.exe`). Toda chamada utiliza `java.lang.ProcessBuilder` passando `List<String>`, prevenindo injeção de parâmetros e problemas com espaços ou caracteres Unicode.

### Modelo Assíncrono e Ciclo de Vida Seguro
Operações externas (codificação, probes FFprobe, detecção de capacidades, Pass 1 do Loudnorm, descoberta de executáveis e leitura de histórico) executam fora da `JavaFX Application Thread` por meio de `AsyncHelper` e sincronizam com a UI via `Platform.runLater()`. O `AppContext` rastreia handles ativos tanto da fila quanto de operações diretas, garantindo confirmação ao fechar e encerramento limpo de processos `ffmpeg` e arquivos temporários `.~tmp_*`.

---

## 2. Camadas do Sistema

### 1. Domínio (`com.ffmpegstudio.domain`)
- **`model`**:
  - `AppIdentity`: metadados centralizados de produto, versão SemVer, mapeamento nativo (`RPM`/`DEB`/`MSI`) e licença.
  - `ExecutableInfo`, `CodecInfo`, `FFmpegCapabilities`: representação de binários e capacidades detectadas.
  - `AppSettings`: preferências de diretórios, idioma, tema, concorrência e caminhos de binários.
  - `MediaFile`, `MediaMetadata`, `MediaStream`, `VideoStream`, `AudioStream`, `SubtitleStream`, `OtherStream`, `ChapterInfo`: modelos imutáveis de mídias inspecionadas.
  - `ConversionSettings`, `ContainerFormat`, `VideoCodecOption`, `AudioCodecOption`, `PresetSpeed`, `ResolutionPreset`, `ConversionPreset`.
  - `MediaOperation` e especializações tipadas: `TranscodeOperation`, `CompressOperation`, `AudioToolsOperation`, `TrimOperation`, `GenerateGifOperation`, `ExtractFramesOperation`, `PeriodicFramesOperation`, `ImageConversionOperation`, `ConcatOperation`, `SubtitleOperation`, `FilterOperation`, `StreamOperation`, `MetadataOperation`.
  - `LoudnormMetrics`, `WorkspaceMedia`, `JobHistoryEntry` (com allowlist `ALLOWED_OPERATION_TYPES`), `FailureClassifier`, `OutputPathValidator`, `ConversionValidator`.
  - `com.ffmpegstudio.domain.model.filter`: `MediaFilter`, `VideoFilters`, `AudioFilters`, `FilterGraphBuilder`, `FilterValidationResult`, `PreviewResult`.
  - `HardwareBackend`, `HardwareEncoderProbeResult`, `HardwareProbeReport`.
  - `JobStatus` (incluindo `INTERRUPTED`), `ProcessingJob`, `ProcessingProgress`.
- **`port`**:
  - `CapabilityDetectorPort`, `MediaInspectionPort`, `SettingsRepositoryPort`, `PresetRepositoryPort`, `QueueHistoryRepositoryPort`, `ProcessExecutorPort`.

### 2. Aplicação (`com.ffmpegstudio.application`)
- **`port.in`**: `DetectCapabilitiesUseCase`, `AnalyzeMediaUseCase`, `TranscodeMediaUseCase`, `ManagePresetsUseCase`, `ManageQueueUseCase`, `ManageSettingsUseCase`.
- **`service`**: `DetectCapabilitiesService`, `AnalyzeMediaService`, `TranscodeMediaService`, `PresetService`, `JobQueueService`, `MediaLibraryService`, `MediaPreviewService`, `FilterPreviewService`, `HardwareAccelerationService`, `DiagnosticsService`, `SettingsService`.

### 3. Infraestrutura (`com.ffmpegstudio.infrastructure`)
- **`ffmpeg`**: `FFmpegProcessExecutor`, `FFmpegCommandBuilder`, `FFmpegProgressParser`, `LoudnormMetricsParser`, `FFprobeClient`, `FFmpegCapabilityDetector`.
- **`config`**: `JsonSettingsRepository`, `JsonPresetRepository`, `JsonQueueHistoryRepository` (persistência atômica em JSON versionado).
- **`filesystem`**: `FileSystemService`.
- **`platform`**: `PlatformInfo`, `PlatformDirectories` (XDG Linux, `APPDATA`/`LOCALAPPDATA` Windows, `~/Library/*` macOS + migração não destrutiva de `~/.config/ffmpeg-studio` para `~/.config/morfia`), `ExecutableResolver`, `DesktopIntegrationService`, `ProcessLifecycleService`.

### 4. Apresentação (`com.ffmpegstudio.ui`)
- **Bootstrap e Composição:** `Launcher`, `FFmpegStudioApp`, `AppContext` (suporta `createIsolated(...)` para isolamento completo em testes automatizados).
- **Controllers (14):** `MainLayoutController`, `DashboardController`, `WorkspaceController`, `ConverterController`, `CompressionController`, `ToolsController`, `ConcatController`, `SubtitlesController`, `FiltersController`, `StreamsMetadataController`, `QueueController`, `HistoryController`, `SettingsController`, `SetupWizardController`.
- **ViewModels (11):** `MainViewModel`, `DashboardViewModel`, `ConverterViewModel`, `CompressionViewModel`, `ToolsViewModel`, `ConcatViewModel`, `SubtitlesViewModel`, `FiltersViewModel`, `StreamsMetadataViewModel`, `QueueViewModel`, `SettingsViewModel`.
- **Views e Design System:** 14 arquivos FXML em `src/main/resources/com/ffmpegstudio/views/`, estilização unificada em `base.css` + tokens `-mf-*` (`dark-theme.css` e `light-theme.css`), `UiComponents`, `IconHelper` (ícones vetoriais SVG *stroke-based* em `StackPane`), `AsyncHelper` e `I18n` (`pt_BR` e `en`).
