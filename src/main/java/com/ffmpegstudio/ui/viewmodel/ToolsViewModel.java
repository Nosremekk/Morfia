package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.application.service.FilterPreviewService;
import com.ffmpegstudio.application.service.MediaPreviewService;
import com.ffmpegstudio.domain.model.AudioStream;
import com.ffmpegstudio.domain.model.AudioToolsOperation;
import com.ffmpegstudio.domain.model.AudioToolsOperation.AudioOutputFormat;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.ExtractFramesOperation;
import com.ffmpegstudio.domain.model.ExtractFramesOperation.ImageFormat;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.domain.model.GenerateGifOperation;
import com.ffmpegstudio.domain.model.ImageConversionOperation;
import com.ffmpegstudio.domain.model.ImageConversionOperation.TargetImageFormat;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaOperation;
import com.ffmpegstudio.domain.model.OutputPathValidator;
import com.ffmpegstudio.domain.model.PeriodicFramesOperation;
import com.ffmpegstudio.domain.model.PeriodicFramesOperation.ExtractionMode;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.ProcessingProgress;
import com.ffmpegstudio.domain.model.TrimOperation;
import com.ffmpegstudio.ui.util.AsyncHelper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.image.Image;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ToolsViewModel {
    private static final Logger logger = LoggerFactory.getLogger(ToolsViewModel.class);

    private final AnalyzeMediaUseCase analyzeUseCase;
    private final TranscodeMediaUseCase transcodeUseCase;
    private final ManageQueueUseCase queueUseCase;
    private final ManageSettingsUseCase settingsUseCase;
    private final DetectCapabilitiesUseCase capabilitiesUseCase;
    private final FilterPreviewService filterPreviewService;
    private final MediaPreviewService mediaPreviewService;

    // Shared State
    private final ObjectProperty<Path> sourceFilePath = new SimpleObjectProperty<>();
    private final ObjectProperty<MediaFile> currentMediaFile = new SimpleObjectProperty<>();
    private final StringProperty outputPath = new SimpleStringProperty("");
    private final StringProperty summaryText = new SimpleStringProperty("Selecione um arquivo de mídia para configurar a operação.");
    private final StringProperty statusMessage = new SimpleStringProperty("Selecione um arquivo de mídia.");
    private final StringProperty errorAlertMessage = new SimpleStringProperty("");
    private final BooleanProperty isProcessing = new SimpleBooleanProperty(false);
    private final DoubleProperty progressPercentage = new SimpleDoubleProperty(0.0);
    private final StringProperty commandPreview = new SimpleStringProperty("");
    private final BooleanProperty operationSuccess = new SimpleBooleanProperty(false);
    private final ObjectProperty<Path> lastGeneratedOutput = new SimpleObjectProperty<>();

    private int activeTabIndex = 0;
    private boolean outputPathUserEdited = false;
    private boolean updatingOutputPathInternally = false;

    // Audio Tools Properties
    private final ObjectProperty<AudioOutputFormat> audioFormat = new SimpleObjectProperty<>(AudioOutputFormat.MP3);
    private final IntegerProperty audioBitrate = new SimpleIntegerProperty(192);
    private final DoubleProperty audioVolume = new SimpleDoubleProperty(1.0); // 1.0 = 100%
    private final BooleanProperty audioLoudnorm = new SimpleBooleanProperty(false);
    private final ObjectProperty<Integer> audioChannels = new SimpleObjectProperty<>(null); // null = keep
    private final ObjectProperty<Integer> audioSampleRate = new SimpleObjectProperty<>(null); // null = keep
    private final ObservableList<String> audioTracksList = FXCollections.observableArrayList();
    private final ObjectProperty<Integer> selectedAudioTrackIndex = new SimpleObjectProperty<>(null);
    private final BooleanProperty hasAudioTracks = new SimpleBooleanProperty(false);

    // MediaPreviewService: Audio Waveform & Playback
    private final ObjectProperty<float[]> waveformPeaks = new SimpleObjectProperty<>(new float[0]);
    private final StringProperty waveformStatus = new SimpleStringProperty("Carregue uma mídia com áudio para visualizar a forma de onda.");
    private final BooleanProperty audioPreviewPlaying = new SimpleBooleanProperty(false);

    // Video Trim Properties
    private final StringProperty trimStartTime = new SimpleStringProperty("00:00:00");
    private final StringProperty trimEndTime = new SimpleStringProperty("00:00:10");
    private final StringProperty trimDurationText = new SimpleStringProperty("00:00:10");
    private final BooleanProperty trimAccurateReencode = new SimpleBooleanProperty(false);

    // Visual Previews (Trim Start/End + GIF Start) & Proxy
    private final ObjectProperty<Image> trimStartPreviewImage = new SimpleObjectProperty<>();
    private final ObjectProperty<Image> trimEndPreviewImage = new SimpleObjectProperty<>();
    private final StringProperty trimPreviewStatus = new SimpleStringProperty("Clique em Atualizar Prévia dos Pontos.");
    private final ObjectProperty<Image> gifStartPreviewImage = new SimpleObjectProperty<>();
    private final StringProperty gifPreviewStatus = new SimpleStringProperty("Clique em Atualizar Prévia.");
    private final BooleanProperty proxyGenerating = new SimpleBooleanProperty(false);
    private final ObjectProperty<Path> lastGeneratedProxy = new SimpleObjectProperty<>();
    private final AtomicBoolean proxyCancelSignal = new AtomicBoolean(false);

    // GIF & Frames Properties
    private final StringProperty gifStartTime = new SimpleStringProperty("00:00:00");
    private final IntegerProperty gifDurationSec = new SimpleIntegerProperty(5);
    private final IntegerProperty gifFps = new SimpleIntegerProperty(15);
    private final IntegerProperty gifWidth = new SimpleIntegerProperty(480);
    private final BooleanProperty gifPaletteOptimization = new SimpleBooleanProperty(true);

    private final StringProperty frameTimestamp = new SimpleStringProperty("00:00:01");
    private final ObjectProperty<ImageFormat> frameFormat = new SimpleObjectProperty<>(ImageFormat.PNG);

    // Periodic Frames Extraction Properties
    private final ObjectProperty<ExtractionMode> periodicMode = new SimpleObjectProperty<>(ExtractionMode.EVERY_N_SECONDS);
    private final StringProperty periodicValueText = new SimpleStringProperty("2.0");
    private final StringProperty periodicMaxFramesText = new SimpleStringProperty("100");
    private final ObjectProperty<ImageFormat> periodicFormat = new SimpleObjectProperty<>(ImageFormat.PNG);
    private final StringProperty periodicOutputDir = new SimpleStringProperty("");
    private final StringProperty periodicEstimateText = new SimpleStringProperty("Estimativa: -");

    // Image Conversion Properties
    private final ObservableList<Path> imageInputFiles = FXCollections.observableArrayList();
    private final ObjectProperty<TargetImageFormat> imageTargetFormat = new SimpleObjectProperty<>(TargetImageFormat.PNG);
    private final IntegerProperty imageQuality = new SimpleIntegerProperty(90);
    private final StringProperty imageTargetWidthText = new SimpleStringProperty("");
    private final StringProperty imageTargetHeightText = new SimpleStringProperty("");
    private final BooleanProperty imageKeepAspectRatio = new SimpleBooleanProperty(true);
    private final BooleanProperty imagePreserveTransparency = new SimpleBooleanProperty(true);
    private final StringProperty imageOutputDir = new SimpleStringProperty("");

    private final AtomicBoolean batchCancelled = new AtomicBoolean(false);
    private TranscodeMediaUseCase.TranscodeExecutionHandle activeExecutionHandle;

    public ToolsViewModel(AnalyzeMediaUseCase analyzeUseCase,
                          TranscodeMediaUseCase transcodeUseCase,
                          ManageQueueUseCase queueUseCase,
                          ManageSettingsUseCase settingsUseCase,
                          DetectCapabilitiesUseCase capabilitiesUseCase) {
        this(analyzeUseCase, transcodeUseCase, queueUseCase, settingsUseCase, capabilitiesUseCase, null, null);
    }

    public ToolsViewModel(AnalyzeMediaUseCase analyzeUseCase,
                          TranscodeMediaUseCase transcodeUseCase,
                          ManageQueueUseCase queueUseCase,
                          ManageSettingsUseCase settingsUseCase,
                          DetectCapabilitiesUseCase capabilitiesUseCase,
                          FilterPreviewService filterPreviewService,
                          MediaPreviewService mediaPreviewService) {
        this.analyzeUseCase = Objects.requireNonNull(analyzeUseCase);
        this.transcodeUseCase = Objects.requireNonNull(transcodeUseCase);
        this.queueUseCase = Objects.requireNonNull(queueUseCase);
        this.settingsUseCase = Objects.requireNonNull(settingsUseCase);
        this.capabilitiesUseCase = Objects.requireNonNull(capabilitiesUseCase);
        this.filterPreviewService = filterPreviewService;
        this.mediaPreviewService = mediaPreviewService;

        this.outputPath.addListener((obs, oldV, newV) -> {
            if (!updatingOutputPathInternally) {
                outputPathUserEdited = newV != null && !newV.isBlank();
            }
        });
    }

    public void loadMedia(Path path) {
        if (path == null || !Files.exists(path)) return;
        stopAudioPreview();
        sourceFilePath.set(path);
        outputPathUserEdited = false;
        statusMessage.set("Analisando metadados da mídia...");
        operationSuccess.set(false);
        lastGeneratedOutput.set(null);
        trimStartPreviewImage.set(null);
        trimEndPreviewImage.set(null);
        gifStartPreviewImage.set(null);
        waveformPeaks.set(new float[0]);
        waveformStatus.set("Carregando forma de onda...");

        // Auto-suggest periodic output directory
        periodicOutputDir.set(generateOutputPath(path, "_frames").toString());
        refreshSuggestedOutputPath();
        refreshSummary();

        AsyncHelper.supplyAsync(
                () -> analyzeUseCase.analyze(path),
                media -> {
                    currentMediaFile.set(media);
                    statusMessage.set("Mídia carregada com sucesso.");
                    populateAudioTracks(media);
                    initTrimTimes(media);
                    refreshSuggestedOutputPath();
                    refreshSummary();
                    updatePeriodicEstimate();
                    if (hasAudioTracks.get()) {
                        loadWaveformPeaks();
                    } else {
                        waveformPeaks.set(new float[0]);
                        waveformStatus.set("Esta mídia não possui faixa de áudio.");
                    }
                },
                err -> {
                    logger.error("Failed to analyze media for tools", err);
                    statusMessage.set("Erro ao analisar arquivo: " + err.getMessage());
                    waveformStatus.set("Não foi possível analisar o áudio.");
                }
        );
    }

    private void populateAudioTracks(MediaFile media) {
        audioTracksList.clear();
        if (media != null && media.metadata() != null) {
            List<AudioStream> streams = media.metadata().audioStreams();
            if (streams.isEmpty()) {
                audioTracksList.add("Nenhuma faixa de áudio encontrada");
                selectedAudioTrackIndex.set(null);
                hasAudioTracks.set(false);
            } else {
                for (int i = 0; i < streams.size(); i++) {
                    AudioStream s = streams.get(i);
                    String lang = s.language() != null ? " [" + s.language() + "]" : "";
                    audioTracksList.add(String.format("Faixa #%d: %s (%d canais)%s", i + 1, s.codecName(), s.channels(), lang));
                }
                selectedAudioTrackIndex.set(0);
                hasAudioTracks.set(true);
            }
        } else {
            hasAudioTracks.set(false);
            selectedAudioTrackIndex.set(null);
        }
    }

    private void initTrimTimes(MediaFile media) {
        if (media != null && media.metadata() != null && media.metadata().duration() != null) {
            Duration dur = media.metadata().duration();
            trimStartTime.set("00:00:00");
            Duration end = dur.toSeconds() > 10 ? Duration.ofSeconds(10) : dur;
            trimEndTime.set(FormatUtils.formatDuration(end));
            updateTrimDuration();
        }
    }

    public void setActiveTabIndex(int tabIndex) {
        this.activeTabIndex = tabIndex;
        refreshSuggestedOutputPath();
        refreshSummary();
    }

    public void setCustomOutputPath(Path customPath) {
        if (customPath == null) return;
        outputPath.set(customPath.toAbsolutePath().toString());
        outputPathUserEdited = true;
    }

    public void refreshSuggestedOutputPath() {
        if (outputPathUserEdited) return;
        Path input = sourceFilePath.get();
        if (input == null) {
            setOutputPathInternally("");
            return;
        }
        Path suggested = switch (activeTabIndex) {
            case 0 -> generateOutputPath(input, "_audio." + audioFormat.get().extension());
            case 1 -> buildTrimOutputPath(input, trimAccurateReencode.get());
            case 2 -> generateOutputPath(input, ".gif");
            default -> generateOutputPath(input, "_audio." + audioFormat.get().extension());
        };
        setOutputPathInternally(suggested.toString());
    }

    private void setOutputPathInternally(String value) {
        updatingOutputPathInternally = true;
        try {
            outputPath.set(value != null ? value : "");
        } finally {
            updatingOutputPathInternally = false;
        }
    }

    public void refreshSummary() {
        if (activeTabIndex == 3) {
            int count = imageInputFiles.size();
            TargetImageFormat fmt = imageTargetFormat.get() != null ? imageTargetFormat.get() : TargetImageFormat.PNG;
            if (count == 0) {
                summaryText.set("Conversão de Imagens: adicione uma ou mais imagens para converter para " + fmt.name() + ".");
            } else {
                String resizePart = "";
                if (!imageTargetWidthText.get().isBlank() || !imageTargetHeightText.get().isBlank()) {
                    String w = imageTargetWidthText.get().isBlank() ? "auto" : imageTargetWidthText.get().trim() + "px";
                    String h = imageTargetHeightText.get().isBlank() ? "auto" : imageTargetHeightText.get().trim() + "px";
                    resizePart = " • Redimensionar: " + w + " x " + h;
                }
                summaryText.set(String.format("Converter %d imagem(ns) para %s (qualidade %d%%)%s.",
                        count, fmt.name(), imageQuality.get(), resizePart));
            }
            return;
        }

        Path input = sourceFilePath.get();
        if (input == null) {
            summaryText.set("Selecione um arquivo de mídia para configurar a operação.");
            return;
        }

        switch (activeTabIndex) {
            case 0 -> {
                AudioOutputFormat fmt = audioFormat.get() != null ? audioFormat.get() : AudioOutputFormat.MP3;
                long volPct = Math.round(audioVolume.get() * 100.0);
                String norm = audioLoudnorm.get() ? " • Nivelamento EBU R128" : "";
                summaryText.set(String.format("Extrair áudio %s (%d kbps, volume %d%%%s).",
                        fmt.name(), audioBitrate.get(), volPct, norm));
            }
            case 1 -> {
                String mode = trimAccurateReencode.get() ? "Corte Exato (re-encode)" : "Corte Instantâneo (stream copy)";
                summaryText.set(String.format("Cortar de %s até %s (%s) — %s.",
                        trimStartTime.get(), trimEndTime.get(), trimDurationText.get(), mode));
            }
            case 2 -> {
                String pal = gifPaletteOptimization.get() ? "paleta otimizada" : "paleta padrão";
                summaryText.set(String.format("GIF a partir de %s (%ds, %d FPS, %dpx, %s) ou captura de frames.",
                        gifStartTime.get(), gifDurationSec.get(), gifFps.get(), gifWidth.get(), pal));
            }
            default -> summaryText.set("Pronto para processar " + input.getFileName() + ".");
        }
    }

    public void updateTrimDuration() {
        Optional<Duration> startOpt = tryParseTimestamp(trimStartTime.get());
        Optional<Duration> endOpt = tryParseTimestamp(trimEndTime.get());
        if (startOpt.isEmpty() || endOpt.isEmpty()) {
            trimDurationText.set("Timestamp inválido");
            refreshSummary();
            return;
        }
        Duration start = startOpt.get();
        Duration end = endOpt.get();
        if (end.compareTo(start) > 0) {
            trimDurationText.set(FormatUtils.formatDuration(end.minus(start)));
        } else {
            trimDurationText.set("Inválido (Início >= Fim)");
        }
        refreshSummary();
    }

    public static Optional<Duration> tryParseTimestamp(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        String trimmed = text.trim();
        String[] parts = trimmed.split(":", -1);
        if (parts.length < 1 || parts.length > 3) return Optional.empty();
        for (String part : parts) {
            String p = part.trim();
            if (p.isEmpty() || p.startsWith("-") || p.startsWith("+")) {
                return Optional.empty();
            }
        }
        try {
            long h = 0;
            long m = 0;
            double s;
            if (parts.length == 3) {
                h = Long.parseLong(parts[0].trim());
                m = Long.parseLong(parts[1].trim());
                s = Double.parseDouble(parts[2].trim().replace(",", "."));
                if (h < 0 || m < 0 || m >= 60 || !Double.isFinite(s) || s < 0.0 || s >= 60.0) {
                    return Optional.empty();
                }
            } else if (parts.length == 2) {
                m = Long.parseLong(parts[0].trim());
                s = Double.parseDouble(parts[1].trim().replace(",", "."));
                if (m < 0 || m >= 60 || !Double.isFinite(s) || s < 0.0 || s >= 60.0) {
                    return Optional.empty();
                }
            } else {
                s = Double.parseDouble(parts[0].trim().replace(",", "."));
                if (!Double.isFinite(s) || s < 0.0) {
                    return Optional.empty();
                }
            }
            long millis = Math.round(((h * 3600.0) + (m * 60.0) + s) * 1000.0);
            return Optional.of(Duration.ofMillis(millis));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    // -------------------------------------------------------------------------
    // Visual Frame Previews (FilterPreviewService)
    // -------------------------------------------------------------------------

    public void refreshTrimPreviews() {
        MediaFile media = currentMediaFile.get();
        if (media == null || filterPreviewService == null) {
            trimPreviewStatus.set("Carregue um vídeo para gerar a prévia dos pontos.");
            return;
        }
        Optional<Duration> startOpt = tryParseTimestamp(trimStartTime.get());
        Optional<Duration> endOpt = tryParseTimestamp(trimEndTime.get());
        if (startOpt.isEmpty() || endOpt.isEmpty()) {
            trimPreviewStatus.set("Informe timestamps válidos para atualizar as prévias.");
            return;
        }

        trimPreviewStatus.set("Extraindo frames de início e fim...");
        Duration startTs = startOpt.get();
        Duration endTs = endOpt.get();

        // Chain sequentially so FilterPreviewService.latestRequestId does not discard the first frame
        filterPreviewService.generatePreviewAsync(media, startTs, List.of())
                .thenCompose(startRes -> {
                    if (startRes != null && startRes.originalFramePath() != null && Files.exists(startRes.originalFramePath())) {
                        Image img = new Image(startRes.originalFramePath().toUri().toString(), 220, 124, true, true);
                        AsyncHelper.runOnUiThread(() -> trimStartPreviewImage.set(img));
                    }
                    return filterPreviewService.generatePreviewAsync(media, endTs, List.of());
                })
                .thenAccept(endRes -> AsyncHelper.runOnUiThread(() -> {
                    if (endRes != null && endRes.originalFramePath() != null && Files.exists(endRes.originalFramePath())) {
                        Image img = new Image(endRes.originalFramePath().toUri().toString(), 220, 124, true, true);
                        trimEndPreviewImage.set(img);
                    }
                    trimPreviewStatus.set("Prévias atualizadas (" + trimStartTime.get() + " -> " + trimEndTime.get() + ").");
                }))
                .exceptionally(ex -> {
                    logger.debug("Trim frame preview failed", ex);
                    AsyncHelper.runOnUiThread(() -> trimPreviewStatus.set("Não foi possível gerar prévia dos frames."));
                    return null;
                });
    }

    public void refreshGifPreview() {
        MediaFile media = currentMediaFile.get();
        if (media == null || filterPreviewService == null) {
            gifPreviewStatus.set("Carregue um vídeo para gerar a prévia inicial do GIF.");
            return;
        }
        Optional<Duration> startOpt = tryParseTimestamp(gifStartTime.get());
        if (startOpt.isEmpty()) {
            gifPreviewStatus.set("Timestamp inicial do GIF inválido.");
            return;
        }

        gifPreviewStatus.set("Extraindo frame inicial...");
        filterPreviewService.generatePreviewAsync(media, startOpt.get(), List.of())
                .thenAccept(res -> AsyncHelper.runOnUiThread(() -> {
                    if (res != null && res.originalFramePath() != null && Files.exists(res.originalFramePath())) {
                        Image img = new Image(res.originalFramePath().toUri().toString(), 220, 124, true, true);
                        gifStartPreviewImage.set(img);
                        gifPreviewStatus.set("Frame inicial em " + gifStartTime.get() + ".");
                    } else {
                        gifPreviewStatus.set("Não foi possível gerar prévia do frame.");
                    }
                }))
                .exceptionally(ex -> {
                    logger.debug("GIF start frame preview failed", ex);
                    AsyncHelper.runOnUiThread(() -> gifPreviewStatus.set("Falha ao extrair frame inicial."));
                    return null;
                });
    }

    // -------------------------------------------------------------------------
    // MediaPreviewService: Waveform, Audio Playback & Quick Proxy
    // -------------------------------------------------------------------------

    public void loadWaveformPeaks() {
        Path input = sourceFilePath.get();
        if (input == null || mediaPreviewService == null) return;
        MediaFile media = currentMediaFile.get();
        Duration totalDuration = (media != null && media.metadata() != null) ? media.metadata().duration() : null;

        waveformStatus.set("Extraindo forma de onda PCM...");
        mediaPreviewService.extractWaveformPeaksAsync(input, totalDuration, 140)
                .thenAccept(peaks -> AsyncHelper.runOnUiThread(() -> {
                    waveformPeaks.set(peaks != null ? peaks : new float[0]);
                    waveformStatus.set("Forma de onda pronta. Clique em Ouvir Prévia para testar o áudio.");
                }))
                .exceptionally(ex -> {
                    logger.debug("Waveform extraction failed", ex);
                    AsyncHelper.runOnUiThread(() -> waveformStatus.set("Não foi possível extrair a forma de onda."));
                    return null;
                });
    }

    public void playAudioPreview() {
        Path input = sourceFilePath.get();
        if (input == null || mediaPreviewService == null) return;
        if (currentMediaFile.get() != null && !hasAudioTracks.get()) {
            statusMessage.set("O arquivo selecionado não possui faixas de áudio disponíveis.");
            return;
        }
        float volPct = (float) Math.clamp(audioVolume.get() * 100.0, 1.0, 200.0);
        audioPreviewPlaying.set(true);
        waveformStatus.set(String.format("Reproduzindo prévia de áudio (%d%%)...", Math.round(volPct)));
        mediaPreviewService.playAudioAsync(input, Duration.ZERO, volPct);
    }

    public void stopAudioPreview() {
        if (mediaPreviewService != null) {
            mediaPreviewService.stopAudio();
        }
        if (audioPreviewPlaying.get()) {
            audioPreviewPlaying.set(false);
            waveformStatus.set("Reprodução parada.");
        }
    }

    public void generateProxyVideo() {
        Path input = sourceFilePath.get();
        if (input == null || mediaPreviewService == null || proxyGenerating.get()) return;

        proxyCancelSignal.set(false);
        proxyGenerating.set(true);
        lastGeneratedProxy.set(null);
        statusMessage.set("Gerando proxy rápido 640p (H.264 ultrafast)...");

        mediaPreviewService.generateProxyAsync(input, proxyCancelSignal)
                .thenAccept(proxyPath -> AsyncHelper.runOnUiThread(() -> {
                    proxyGenerating.set(false);
                    if (proxyPath != null && Files.exists(proxyPath)) {
                        lastGeneratedProxy.set(proxyPath);
                        lastGeneratedOutput.set(proxyPath);
                        operationSuccess.set(true);
                        statusMessage.set("Proxy 640p gerado: " + proxyPath.toAbsolutePath());
                    } else if (proxyCancelSignal.get()) {
                        statusMessage.set("Geração de proxy cancelada.");
                    } else {
                        statusMessage.set("Não foi possível gerar o proxy 640p para este arquivo.");
                    }
                }))
                .exceptionally(ex -> {
                    logger.error("Proxy generation failed", ex);
                    AsyncHelper.runOnUiThread(() -> {
                        proxyGenerating.set(false);
                        statusMessage.set("Erro ao gerar proxy: " + ex.getMessage());
                    });
                    return null;
                });
    }

    // -------------------------------------------------------------------------
    // Audio Execution
    // -------------------------------------------------------------------------

    public AudioToolsOperation buildAudioOperation() {
        return new AudioToolsOperation(
                audioFormat.get(),
                audioSampleRate.get(),
                audioChannels.get(),
                audioBitrate.get(),
                audioVolume.get(),
                audioLoudnorm.get(),
                selectedAudioTrackIndex.get()
        );
    }

    public void executeAudioOperation() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        if (currentMediaFile.get() != null && !hasAudioTracks.get()) {
            statusMessage.set("O arquivo selecionado não possui faixas de áudio disponíveis.");
            return;
        }
        AudioToolsOperation op = buildAudioOperation();
        Path defaultOut = generateOutputPath(input, "_audio." + op.format().extension());
        executeOperationWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    public void addAudioToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        if (currentMediaFile.get() != null && !hasAudioTracks.get()) {
            statusMessage.set("O arquivo selecionado não possui faixas de áudio disponíveis.");
            return;
        }
        AudioToolsOperation op = buildAudioOperation();
        Path defaultOut = generateOutputPath(input, "_audio." + op.format().extension());
        addOperationToQueueWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    // -------------------------------------------------------------------------
    // Trim Execution
    // -------------------------------------------------------------------------

    public TrimOperation buildTrimOperation() {
        Duration start = tryParseTimestamp(trimStartTime.get()).orElse(Duration.ZERO);
        Duration end = tryParseTimestamp(trimEndTime.get()).orElse(Duration.ZERO);
        return new TrimOperation(
                start,
                end,
                trimAccurateReencode.get(),
                trimAccurateReencode.get() ? ConversionSettings.defaultMp4() : null
        );
    }

    private Path buildTrimOutputPath(Path input, boolean accurateReencode) {
        String ext;
        if (!accurateReencode) {
            String fileName = input.getFileName() != null ? input.getFileName().toString() : "";
            int dot = fileName.lastIndexOf('.');
            ext = (dot > 0 && dot < fileName.length() - 1) ? fileName.substring(dot + 1) : "mp4";
        } else {
            ext = ConversionSettings.defaultMp4().container().extension();
        }
        return generateOutputPath(input, "_trim." + ext);
    }

    public void executeTrimOperation() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> startOpt = tryParseTimestamp(trimStartTime.get());
        Optional<Duration> endOpt = tryParseTimestamp(trimEndTime.get());
        if (startOpt.isEmpty() || endOpt.isEmpty()) {
            statusMessage.set("Timestamp de corte inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        boolean accurate = trimAccurateReencode.get();
        TrimOperation op = new TrimOperation(
                startOpt.get(),
                endOpt.get(),
                accurate,
                accurate ? ConversionSettings.defaultMp4() : null
        );
        Path defaultOut = buildTrimOutputPath(input, accurate);
        executeOperationWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    public void addTrimToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> startOpt = tryParseTimestamp(trimStartTime.get());
        Optional<Duration> endOpt = tryParseTimestamp(trimEndTime.get());
        if (startOpt.isEmpty() || endOpt.isEmpty()) {
            statusMessage.set("Timestamp de corte inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        boolean accurate = trimAccurateReencode.get();
        TrimOperation op = new TrimOperation(
                startOpt.get(),
                endOpt.get(),
                accurate,
                accurate ? ConversionSettings.defaultMp4() : null
        );
        Path defaultOut = buildTrimOutputPath(input, accurate);
        addOperationToQueueWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    // -------------------------------------------------------------------------
    // GIF Execution
    // -------------------------------------------------------------------------

    public GenerateGifOperation buildGifOperation() {
        Duration start = tryParseTimestamp(gifStartTime.get()).orElse(Duration.ZERO);
        Duration length = Duration.ofSeconds(gifDurationSec.get());
        return new GenerateGifOperation(
                start,
                length,
                gifFps.get(),
                gifWidth.get(),
                gifPaletteOptimization.get()
        );
    }

    public void executeGifOperation() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> startOpt = tryParseTimestamp(gifStartTime.get());
        if (startOpt.isEmpty()) {
            statusMessage.set("Timestamp inicial do GIF inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        GenerateGifOperation op = new GenerateGifOperation(
                startOpt.get(),
                Duration.ofSeconds(gifDurationSec.get()),
                gifFps.get(),
                gifWidth.get(),
                gifPaletteOptimization.get()
        );
        Path defaultOut = generateOutputPath(input, ".gif");
        executeOperationWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    public void addGifToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> startOpt = tryParseTimestamp(gifStartTime.get());
        if (startOpt.isEmpty()) {
            statusMessage.set("Timestamp inicial do GIF inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        GenerateGifOperation op = new GenerateGifOperation(
                startOpt.get(),
                Duration.ofSeconds(gifDurationSec.get()),
                gifFps.get(),
                gifWidth.get(),
                gifPaletteOptimization.get()
        );
        Path defaultOut = generateOutputPath(input, ".gif");
        addOperationToQueueWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    // -------------------------------------------------------------------------
    // Single Frame Extraction Execution
    // -------------------------------------------------------------------------

    public ExtractFramesOperation buildFrameOperation() {
        Duration at = tryParseTimestamp(frameTimestamp.get()).orElse(Duration.ZERO);
        return new ExtractFramesOperation(at, frameFormat.get(), -1);
    }

    public void executeFrameOperation() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> atOpt = tryParseTimestamp(frameTimestamp.get());
        if (atOpt.isEmpty()) {
            statusMessage.set("Timestamp do frame inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        ExtractFramesOperation op = new ExtractFramesOperation(atOpt.get(), frameFormat.get(), -1);
        Path defaultOut = generateOutputPath(input, "_frame." + op.format().extension());
        executeOperationWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    public void addFrameToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<Duration> atOpt = tryParseTimestamp(frameTimestamp.get());
        if (atOpt.isEmpty()) {
            statusMessage.set("Timestamp do frame inválido. Use o formato hh:mm:ss, mm:ss ou segundos.");
            return;
        }
        ExtractFramesOperation op = new ExtractFramesOperation(atOpt.get(), frameFormat.get(), -1);
        Path defaultOut = generateOutputPath(input, "_frame." + op.format().extension());
        addOperationToQueueWithRawOutput(op, input, resolveRawOutput(defaultOut));
    }

    // -------------------------------------------------------------------------
    // Periodic Frames Extraction (PeriodicFramesOperation)
    // -------------------------------------------------------------------------

    public Optional<PeriodicFramesOperation> tryBuildPeriodicFramesOperation() {
        double val;
        try {
            val = Double.parseDouble(periodicValueText.get().trim().replace(",", "."));
            if (!Double.isFinite(val) || val <= 0.0) {
                return Optional.empty();
            }
        } catch (Exception e) {
            return Optional.empty();
        }

        int maxFrames;
        try {
            maxFrames = Integer.parseInt(periodicMaxFramesText.get().trim());
            if (maxFrames <= 0) {
                return Optional.empty();
            }
        } catch (Exception e) {
            return Optional.empty();
        }

        String rawDir = periodicOutputDir.get();
        Path outDir;
        if (rawDir == null || rawDir.isBlank()) {
            Path input = sourceFilePath.get();
            if (input == null) return Optional.empty();
            outDir = generateOutputPath(input, "_frames");
        } else {
            try {
                outDir = Path.of(rawDir.trim());
            } catch (InvalidPathException e) {
                return Optional.empty();
            }
        }

        return Optional.of(new PeriodicFramesOperation(
                periodicMode.get() != null ? periodicMode.get() : ExtractionMode.EVERY_N_SECONDS,
                val,
                Duration.ZERO,
                null,
                periodicFormat.get() != null ? periodicFormat.get() : ImageFormat.PNG,
                -1,
                maxFrames,
                outDir,
                "frame_"
        ));
    }

    public void updatePeriodicEstimate() {
        Optional<PeriodicFramesOperation> opOpt = tryBuildPeriodicFramesOperation();
        MediaFile media = currentMediaFile.get();
        if (opOpt.isEmpty() || media == null) {
            periodicEstimateText.set("Estimativa: -");
            return;
        }
        long est = opOpt.get().estimateFrameCount(media);
        periodicEstimateText.set(String.format("Estimativa: ~%d frame(s)", est));
    }

    public void executePeriodicFramesOperation() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<PeriodicFramesOperation> opOpt = tryBuildPeriodicFramesOperation();
        if (opOpt.isEmpty()) {
            statusMessage.set("Parâmetros inválidos para extração periódica. Verifique o intervalo/FPS, limite e pasta de saída.");
            return;
        }
        PeriodicFramesOperation op = opOpt.get();
        executeOperation(op, input, op.outputDirectory());
    }

    public void addPeriodicFramesToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        Optional<PeriodicFramesOperation> opOpt = tryBuildPeriodicFramesOperation();
        if (opOpt.isEmpty()) {
            statusMessage.set("Parâmetros inválidos para extração periódica. Verifique o intervalo/FPS, limite e pasta de saída.");
            return;
        }
        PeriodicFramesOperation op = opOpt.get();
        addOperationToQueue(op, input, op.outputDirectory());
    }

    // -------------------------------------------------------------------------
    // Image Conversion (ImageConversionOperation)
    // -------------------------------------------------------------------------

    public void addImageFiles(List<Path> files) {
        if (files == null || files.isEmpty()) return;
        for (Path p : files) {
            if (p != null && Files.exists(p) && !imageInputFiles.contains(p)) {
                imageInputFiles.add(p);
            }
        }
        if ((imageOutputDir.get() == null || imageOutputDir.get().isBlank()) && !imageInputFiles.isEmpty()) {
            Path firstParent = imageInputFiles.get(0).getParent();
            Path suggestedDir = (firstParent != null ? firstParent : Path.of(".")).resolve("imagens_convertidas");
            imageOutputDir.set(suggestedDir.toString());
        }
        refreshSummary();
    }

    public void clearImageFiles() {
        imageInputFiles.clear();
        refreshSummary();
    }

    public Optional<ImageConversionOperation> tryBuildImageConversionOperation() {
        Integer width = null;
        String rawW = imageTargetWidthText.get();
        if (rawW != null && !rawW.isBlank()) {
            try {
                int w = Integer.parseInt(rawW.trim());
                if (w <= 0) return Optional.empty();
                width = w;
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }

        Integer height = null;
        String rawH = imageTargetHeightText.get();
        if (rawH != null && !rawH.isBlank()) {
            try {
                int h = Integer.parseInt(rawH.trim());
                if (h <= 0) return Optional.empty();
                height = h;
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }

        return Optional.of(new ImageConversionOperation(
                imageTargetFormat.get() != null ? imageTargetFormat.get() : TargetImageFormat.PNG,
                width,
                height,
                imageKeepAspectRatio.get(),
                imageQuality.get(),
                imagePreserveTransparency.get()
        ));
    }

    private Path resolveImageOutputFile(Path inputImage, Path outputDir, TargetImageFormat fmt) {
        String name = inputImage.getFileName() != null ? inputImage.getFileName().toString() : "image";
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        Path candidate = outputDir.resolve(base + "." + fmt.extension());
        if (candidate.toAbsolutePath().normalize().equals(inputImage.toAbsolutePath().normalize())) {
            candidate = outputDir.resolve(base + "_converted." + fmt.extension());
        }
        return candidate;
    }

    public void executeImageConversion() {
        if (isProcessing.get()) return;
        if (imageInputFiles.isEmpty()) {
            statusMessage.set("Selecione pelo menos uma imagem para converter.");
            return;
        }
        Optional<ImageConversionOperation> opOpt = tryBuildImageConversionOperation();
        if (opOpt.isEmpty()) {
            statusMessage.set("Dimensões de redimensionamento inválidas. Use inteiros positivos ou deixe em branco.");
            return;
        }

        String rawDir = imageOutputDir.get();
        if (rawDir == null || rawDir.isBlank()) {
            statusMessage.set("Informe uma pasta de saída para as imagens convertidas.");
            return;
        }
        final Path outDir;
        try {
            outDir = Path.of(rawDir.trim());
        } catch (InvalidPathException e) {
            statusMessage.set("Pasta de saída inválida: " + e.getReason());
            return;
        }

        ImageConversionOperation op = opOpt.get();
        List<Path> batch = List.copyOf(imageInputFiles);
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        isProcessing.set(true);
        operationSuccess.set(false);
        batchCancelled.set(false);
        progressPercentage.set(0.0);
        statusMessage.set("Validando conversão de imagens...");

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return op.validate(null, caps);
                },
                errs -> {
                    if (!errs.isEmpty()) {
                        isProcessing.set(false);
                        statusMessage.set("Validação: " + String.join(", ", errs));
                        return;
                    }
                    runImageBatchAt(op, batch, outDir, 0, 0);
                },
                err -> {
                    isProcessing.set(false);
                    statusMessage.set("Erro ao validar conversão de imagens: " + err.getMessage());
                    logger.error("Failed validating image conversion", err);
                }
        );
    }

    private void runImageBatchAt(ImageConversionOperation op, List<Path> batch, Path outDir, int index, int succeeded) {
        if (batchCancelled.get()) {
            isProcessing.set(false);
            statusMessage.set("Conversão de imagens cancelada (" + succeeded + " de " + batch.size() + " concluídas).");
            return;
        }
        if (index >= batch.size()) {
            isProcessing.set(false);
            operationSuccess.set(succeeded > 0);
            lastGeneratedOutput.set(outDir);
            progressPercentage.set(1.0);
            statusMessage.set(String.format("Sucesso! %d de %d imagem(ns) convertida(s) em %s.",
                    succeeded, batch.size(), outDir.getFileName() != null ? outDir.getFileName() : outDir));
            return;
        }

        Path inputImg = batch.get(index);
        Path targetFile = resolveImageOutputFile(inputImg, outDir, op.format());
        MediaFile mf = new MediaFile(inputImg, inputImg.getFileName().toString(), 0, null);
        ProcessingJob job = ProcessingJob.create(op, inputImg, targetFile, null);

        statusMessage.set(String.format("Convertendo imagem %d/%d: %s...",
                index + 1, batch.size(), inputImg.getFileName()));
        commandPreview.set(String.join(" ", op.buildCommand("ffmpeg", mf, targetFile, false)));

        activeExecutionHandle = transcodeUseCase.executeJob(
                job,
                updatedJob -> AsyncHelper.runOnUiThread(() -> {
                    ProcessingProgress p = updatedJob.getProgress();
                    double itemFrac = p != null ? (p.percentage() / 100.0) : 0.0;
                    progressPercentage.set((index + itemFrac) / batch.size());
                })
        );

        activeExecutionHandle.completionFuture().thenAccept(resJob -> AsyncHelper.runOnUiThread(() -> {
            if (resJob.getStatus() == JobStatus.CANCELLED || batchCancelled.get()) {
                isProcessing.set(false);
                statusMessage.set("Conversão de imagens cancelada.");
                return;
            }
            int nextSucceeded = resJob.getStatus() == JobStatus.COMPLETED ? succeeded + 1 : succeeded;
            progressPercentage.set((double) (index + 1) / batch.size());
            if (resJob.getStatus() == JobStatus.FAILED && batch.size() == 1) {
                isProcessing.set(false);
                statusMessage.set(FailureClassifier.formatUserFriendly(resJob.getErrorMessage()));
                return;
            }
            runImageBatchAt(op, batch, outDir, index + 1, nextSucceeded);
        }));
    }

    public void addImageConversionToQueue() {
        if (imageInputFiles.isEmpty()) {
            statusMessage.set("Selecione pelo menos uma imagem para adicionar à fila.");
            return;
        }
        Optional<ImageConversionOperation> opOpt = tryBuildImageConversionOperation();
        if (opOpt.isEmpty()) {
            statusMessage.set("Dimensões de redimensionamento inválidas. Use inteiros positivos ou deixe em branco.");
            return;
        }
        String rawDir = imageOutputDir.get();
        if (rawDir == null || rawDir.isBlank()) {
            statusMessage.set("Informe uma pasta de saída para as imagens convertidas.");
            return;
        }
        final Path outDir;
        try {
            outDir = Path.of(rawDir.trim());
        } catch (InvalidPathException e) {
            statusMessage.set("Pasta de saída inválida: " + e.getReason());
            return;
        }

        ImageConversionOperation op = opOpt.get();
        List<Path> batch = List.copyOf(imageInputFiles);
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return op.validate(null, caps);
                },
                errs -> {
                    if (!errs.isEmpty()) {
                        statusMessage.set("Validação: " + String.join(", ", errs));
                        return;
                    }
                    int added = 0;
                    for (Path img : batch) {
                        Path targetFile = resolveImageOutputFile(img, outDir, op.format());
                        Optional<String> pathErr = OutputPathValidator.validate(img, targetFile.toString());
                        if (pathErr.isPresent()) {
                            statusMessage.set(pathErr.get());
                            continue;
                        }
                        ProcessingJob job = ProcessingJob.create(op, img, targetFile, null);
                        try {
                            queueUseCase.addJob(job);
                            added++;
                        } catch (IllegalArgumentException ex) {
                            statusMessage.set(ex.getMessage());
                            raiseErrorAlert(ex.getMessage());
                            return;
                        }
                    }
                    if (added > 0) {
                        statusMessage.set(String.format("%d conversão(ões) de imagem adicionada(s) à fila!", added));
                    }
                },
                err -> {
                    statusMessage.set("Erro ao enfileirar imagens: " + err.getMessage());
                    logger.error("Failed validating image conversion for queue", err);
                }
        );
    }

    // -------------------------------------------------------------------------
    // Shared Execution Engine Helpers
    // -------------------------------------------------------------------------

    private String resolveRawOutput(Path defaultSuggested) {
        if (outputPathUserEdited) {
            String raw = outputPath.get();
            if (raw != null && !raw.isBlank()) {
                return raw.trim();
            }
        }
        return defaultSuggested != null ? defaultSuggested.toString() : "";
    }

    private Path generateOutputPath(Path input, String suffix) {
        String dir = input.getParent() != null ? input.getParent().toString() : ".";
        String name = input.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return Path.of(dir, base + suffix);
    }

    private void executeOperationWithRawOutput(MediaOperation op, Path input, String rawOutput) {
        Optional<String> pathErr = OutputPathValidator.validate(input, rawOutput);
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }
        executeOperation(op, input, Path.of(rawOutput.trim()));
    }

    private void addOperationToQueueWithRawOutput(MediaOperation op, Path input, String rawOutput) {
        Optional<String> pathErr = OutputPathValidator.validate(input, rawOutput);
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }
        addOperationToQueue(op, input, Path.of(rawOutput.trim()));
    }

    private void executeOperation(MediaOperation op, Path input, Path output) {
        if (isProcessing.get()) return;

        Optional<String> pathErr = OutputPathValidator.validate(input, output == null ? "" : output.toString());
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }

        MediaFile media = currentMediaFile.get();
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        isProcessing.set(true);
        operationSuccess.set(false);
        batchCancelled.set(false);
        progressPercentage.set(0.0);
        statusMessage.set("Validando operação: " + op.name() + "...");

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return op.validate(media, caps);
                },
                errs -> {
                    if (!errs.isEmpty()) {
                        isProcessing.set(false);
                        statusMessage.set("Validação: " + String.join(", ", errs));
                        return;
                    }

                    ProcessingJob job = ProcessingJob.create(op, input, output, media != null ? media.metadata() : null);
                    statusMessage.set("Executando: " + op.name() + "...");
                    commandPreview.set(String.join(" ", op.buildCommand("ffmpeg", media, output, true)));

                    activeExecutionHandle = transcodeUseCase.executeJob(
                            job,
                            updatedJob -> AsyncHelper.runOnUiThread(() -> {
                                ProcessingProgress p = updatedJob.getProgress();
                                if (p != null) {
                                    progressPercentage.set(p.percentage() / 100.0);
                                }
                            })
                    );

                    activeExecutionHandle.completionFuture().thenAccept(resJob -> AsyncHelper.runOnUiThread(() -> {
                        isProcessing.set(false);
                        if (resJob.getStatus() == JobStatus.COMPLETED) {
                            operationSuccess.set(true);
                            lastGeneratedOutput.set(output);
                            statusMessage.set("Sucesso! Arquivo gerado: " + output.getFileName());
                            progressPercentage.set(1.0);
                        } else if (resJob.getStatus() == JobStatus.CANCELLED) {
                            statusMessage.set("Operação cancelada pelo usuário.");
                        } else {
                            statusMessage.set(FailureClassifier.formatUserFriendly(resJob.getErrorMessage()));
                        }
                    }));
                },
                err -> {
                    isProcessing.set(false);
                    statusMessage.set("Erro ao validar operação: " + err.getMessage());
                    logger.error("Failed validating tools operation", err);
                }
        );
    }

    private void addOperationToQueue(MediaOperation op, Path input, Path output) {
        Optional<String> pathErr = OutputPathValidator.validate(input, output == null ? "" : output.toString());
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }

        MediaFile media = currentMediaFile.get();
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return op.validate(media, caps);
                },
                errs -> {
                    if (!errs.isEmpty()) {
                        statusMessage.set("Validação: " + String.join(", ", errs));
                        return;
                    }
                    ProcessingJob job = ProcessingJob.create(op, input, output, media != null ? media.metadata() : null);
                    try {
                        queueUseCase.addJob(job);
                        statusMessage.set("Operação '" + op.name() + "' adicionada à fila de processamento!");
                    } catch (IllegalArgumentException ex) {
                        statusMessage.set(ex.getMessage());
                        raiseErrorAlert(ex.getMessage());
                    }
                },
                err -> {
                    statusMessage.set("Erro ao enfileirar operação: " + err.getMessage());
                    logger.error("Failed validating tools operation for queue", err);
                }
        );
    }

    private void raiseErrorAlert(String message) {
        errorAlertMessage.set("");
        errorAlertMessage.set(message != null ? message : "");
    }

    public void cancelOperation() {
        batchCancelled.set(true);
        proxyCancelSignal.set(true);
        if (activeExecutionHandle != null && isProcessing.get()) {
            statusMessage.set("Cancelando...");
            activeExecutionHandle.cancel();
        }
    }

    // -------------------------------------------------------------------------
    // Properties
    // -------------------------------------------------------------------------

    public ObjectProperty<Path> sourceFilePathProperty() { return sourceFilePath; }
    public ObjectProperty<MediaFile> currentMediaFileProperty() { return currentMediaFile; }
    public StringProperty outputPathProperty() { return outputPath; }
    public StringProperty summaryTextProperty() { return summaryText; }
    public StringProperty statusMessageProperty() { return statusMessage; }
    public StringProperty errorAlertMessageProperty() { return errorAlertMessage; }
    public BooleanProperty isProcessingProperty() { return isProcessing; }
    public DoubleProperty progressPercentageProperty() { return progressPercentage; }
    public StringProperty commandPreviewProperty() { return commandPreview; }
    public BooleanProperty operationSuccessProperty() { return operationSuccess; }
    public ObjectProperty<Path> lastGeneratedOutputProperty() { return lastGeneratedOutput; }

    public ObjectProperty<AudioOutputFormat> audioFormatProperty() { return audioFormat; }
    public IntegerProperty audioBitrateProperty() { return audioBitrate; }
    public DoubleProperty audioVolumeProperty() { return audioVolume; }
    public BooleanProperty audioLoudnormProperty() { return audioLoudnorm; }
    public ObjectProperty<Integer> audioChannelsProperty() { return audioChannels; }
    public ObjectProperty<Integer> audioSampleRateProperty() { return audioSampleRate; }
    public ObservableList<String> getAudioTracksList() { return audioTracksList; }
    public ObjectProperty<Integer> selectedAudioTrackIndexProperty() { return selectedAudioTrackIndex; }
    public BooleanProperty hasAudioTracksProperty() { return hasAudioTracks; }

    public ObjectProperty<float[]> waveformPeaksProperty() { return waveformPeaks; }
    public StringProperty waveformStatusProperty() { return waveformStatus; }
    public BooleanProperty audioPreviewPlayingProperty() { return audioPreviewPlaying; }

    public StringProperty trimStartTimeProperty() { return trimStartTime; }
    public StringProperty trimEndTimeProperty() { return trimEndTime; }
    public StringProperty trimDurationTextProperty() { return trimDurationText; }
    public BooleanProperty trimAccurateReencodeProperty() { return trimAccurateReencode; }

    public ObjectProperty<Image> trimStartPreviewImageProperty() { return trimStartPreviewImage; }
    public ObjectProperty<Image> trimEndPreviewImageProperty() { return trimEndPreviewImage; }
    public StringProperty trimPreviewStatusProperty() { return trimPreviewStatus; }
    public ObjectProperty<Image> gifStartPreviewImageProperty() { return gifStartPreviewImage; }
    public StringProperty gifPreviewStatusProperty() { return gifPreviewStatus; }
    public BooleanProperty proxyGeneratingProperty() { return proxyGenerating; }
    public ObjectProperty<Path> lastGeneratedProxyProperty() { return lastGeneratedProxy; }

    public StringProperty gifStartTimeProperty() { return gifStartTime; }
    public IntegerProperty gifDurationSecProperty() { return gifDurationSec; }
    public IntegerProperty gifFpsProperty() { return gifFps; }
    public IntegerProperty gifWidthProperty() { return gifWidth; }
    public BooleanProperty gifPaletteOptimizationProperty() { return gifPaletteOptimization; }

    public StringProperty frameTimestampProperty() { return frameTimestamp; }
    public ObjectProperty<ImageFormat> frameFormatProperty() { return frameFormat; }

    public ObjectProperty<ExtractionMode> periodicModeProperty() { return periodicMode; }
    public StringProperty periodicValueTextProperty() { return periodicValueText; }
    public StringProperty periodicMaxFramesTextProperty() { return periodicMaxFramesText; }
    public ObjectProperty<ImageFormat> periodicFormatProperty() { return periodicFormat; }
    public StringProperty periodicOutputDirProperty() { return periodicOutputDir; }
    public StringProperty periodicEstimateTextProperty() { return periodicEstimateText; }

    public ObservableList<Path> getImageInputFiles() { return imageInputFiles; }
    public ObjectProperty<TargetImageFormat> imageTargetFormatProperty() { return imageTargetFormat; }
    public IntegerProperty imageQualityProperty() { return imageQuality; }
    public StringProperty imageTargetWidthTextProperty() { return imageTargetWidthText; }
    public StringProperty imageTargetHeightTextProperty() { return imageTargetHeightText; }
    public BooleanProperty imageKeepAspectRatioProperty() { return imageKeepAspectRatio; }
    public BooleanProperty imagePreserveTransparencyProperty() { return imagePreserveTransparency; }
    public StringProperty imageOutputDirProperty() { return imageOutputDir; }
}
