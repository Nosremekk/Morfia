package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AudioCodecOption;
import com.ffmpegstudio.domain.model.CompressOperation;
import com.ffmpegstudio.domain.model.CompressOperation.CompressionProfile;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.OutputPathValidator;
import com.ffmpegstudio.domain.model.PresetSpeed;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.ProcessingProgress;
import com.ffmpegstudio.domain.model.ResolutionPreset;
import com.ffmpegstudio.domain.model.VideoCodecOption;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class CompressionViewModel {
    private static final Logger logger = LoggerFactory.getLogger(CompressionViewModel.class);

    private final AnalyzeMediaUseCase analyzeUseCase;
    private final TranscodeMediaUseCase transcodeUseCase;
    private final ManageQueueUseCase queueUseCase;
    private final ManageSettingsUseCase settingsUseCase;
    private final DetectCapabilitiesUseCase capabilitiesUseCase;

    // Observable properties
    private final ObjectProperty<Path> sourceFilePath = new SimpleObjectProperty<>();
    private final ObjectProperty<MediaFile> currentMediaFile = new SimpleObjectProperty<>();
    private final StringProperty originalSizeText = new SimpleStringProperty("-");
    private final ObjectProperty<Path> outputFilePath = new SimpleObjectProperty<>();
    private final StringProperty outputPathText = new SimpleStringProperty("");
    private boolean syncingOutputPath;

    private final ObjectProperty<CompressionProfile> selectedProfile = new SimpleObjectProperty<>(CompressionProfile.BALANCED);
    private final ObjectProperty<VideoCodecOption> selectedVideoCodec = new SimpleObjectProperty<>(VideoCodecOption.H264_LIBX264);
    private final IntegerProperty crfValue = new SimpleIntegerProperty(26);
    private final ObjectProperty<PresetSpeed> selectedSpeed = new SimpleObjectProperty<>(PresetSpeed.MEDIUM);
    private final ObjectProperty<ResolutionPreset> selectedResolution = new SimpleObjectProperty<>(ResolutionPreset.ORIGINAL);
    private final IntegerProperty audioBitrateKbps = new SimpleIntegerProperty(128);

    private final StringProperty commandPreview = new SimpleStringProperty("");
    private final StringProperty operationSummary = new SimpleStringProperty("");
    private final StringProperty statusMessage = new SimpleStringProperty("Selecione um arquivo de vídeo para comprimir.");
    private final StringProperty errorAlertMessage = new SimpleStringProperty("");
    private final BooleanProperty isProcessing = new SimpleBooleanProperty(false);
    private final DoubleProperty progressPercentage = new SimpleDoubleProperty(0.0);
    private final StringProperty currentFps = new SimpleStringProperty("-");
    private final StringProperty currentSpeed = new SimpleStringProperty("-");
    private final StringProperty etaText = new SimpleStringProperty("-");
    private final StringProperty finalSizeText = new SimpleStringProperty("-");
    private final StringProperty compressionRatioText = new SimpleStringProperty("");
    private final BooleanProperty compressionSuccess = new SimpleBooleanProperty(false);

    private final ObservableList<VideoCodecOption> availableVideoCodecs = FXCollections.observableArrayList();
    private final ObservableList<CompressionProfile> availableProfiles = FXCollections.observableArrayList(CompressionProfile.values());
    private final ObservableList<PresetSpeed> availableSpeeds = FXCollections.observableArrayList(PresetSpeed.values());
    private final ObservableList<ResolutionPreset> availableResolutions = FXCollections.observableArrayList(ResolutionPreset.values());

    private TranscodeMediaUseCase.TranscodeExecutionHandle activeExecutionHandle;

    public CompressionViewModel(AnalyzeMediaUseCase analyzeUseCase,
                                TranscodeMediaUseCase transcodeUseCase,
                                ManageQueueUseCase queueUseCase,
                                ManageSettingsUseCase settingsUseCase,
                                DetectCapabilitiesUseCase capabilitiesUseCase) {
        this.analyzeUseCase = Objects.requireNonNull(analyzeUseCase);
        this.transcodeUseCase = Objects.requireNonNull(transcodeUseCase);
        this.queueUseCase = Objects.requireNonNull(queueUseCase);
        this.settingsUseCase = Objects.requireNonNull(settingsUseCase);
        this.capabilitiesUseCase = Objects.requireNonNull(capabilitiesUseCase);

        initCodecs();
        setupListeners();
    }

    private void initCodecs() {
        availableVideoCodecs.setAll(VideoCodecOption.H264_LIBX264);
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();
        AsyncHelper.supplyAsync(
                () -> capabilitiesUseCase.getCapabilities(ffmpegPath),
                caps -> {
                    if (caps != null && caps.hasEncoder("libx265") && !availableVideoCodecs.contains(VideoCodecOption.H265_LIBX265)) {
                        availableVideoCodecs.add(VideoCodecOption.H265_LIBX265);
                    }
                },
                err -> logger.warn("Could not check H.265 capabilities", err)
        );
    }

    private void setupListeners() {
        sourceFilePath.addListener((obs, oldV, newV) -> updateOutputFile());
        outputFilePath.addListener((obs, oldV, newV) -> {
            if (!syncingOutputPath) {
                syncingOutputPath = true;
                try {
                    outputPathText.set(newV != null ? newV.toAbsolutePath().toString() : "");
                } finally {
                    syncingOutputPath = false;
                }
            }
            updatePreview();
        });
        outputPathText.addListener((obs, oldV, newV) -> {
            if (!syncingOutputPath) {
                syncingOutputPath = true;
                try {
                    if (newV == null || newV.isBlank()) {
                        outputFilePath.set(null);
                    } else {
                        try {
                            outputFilePath.set(Path.of(newV.trim()));
                        } catch (InvalidPathException e) {
                            outputFilePath.set(null);
                        }
                    }
                } finally {
                    syncingOutputPath = false;
                }
            }
            updatePreview();
        });
        selectedProfile.addListener((obs, oldV, profile) -> {
            applyProfileDefaults(profile);
            updateOperationSummary();
        });
        selectedVideoCodec.addListener((obs, oldV, codec) -> {
            updatePreview();
            updateOperationSummary();
        });
        crfValue.addListener((obs, oldV, crf) -> {
            updatePreview();
            updateOperationSummary();
        });
        selectedSpeed.addListener((obs, oldV, speed) -> {
            updatePreview();
            updateOperationSummary();
        });
        selectedResolution.addListener((obs, oldV, res) -> {
            updatePreview();
            updateOperationSummary();
        });
        audioBitrateKbps.addListener((obs, oldV, bit) -> {
            updatePreview();
            updateOperationSummary();
        });
        updateOperationSummary();
    }

    public void loadMedia(Path path) {
        if (path == null || !Files.exists(path)) return;
        sourceFilePath.set(path);
        statusMessage.set("Analisando metadados do arquivo...");
        compressionSuccess.set(false);
        finalSizeText.set("-");
        compressionRatioText.set("");

        try {
            long sizeBytes = Files.size(path);
            originalSizeText.set(FormatUtils.formatFileSize(sizeBytes));
        } catch (Exception e) {
            originalSizeText.set("-");
        }

        AsyncHelper.supplyAsync(
                () -> analyzeUseCase.analyze(path),
                mediaFile -> {
                    currentMediaFile.set(mediaFile);
                    statusMessage.set("Arquivo pronto para compressão.");
                    updateOutputFile();
                    updatePreview();
                },
                err -> {
                    logger.error("Failed to inspect media file for compression", err);
                    statusMessage.set("Erro ao analisar arquivo: " + err.getMessage());
                }
        );
    }

    public void applyProfileDefaults(CompressionProfile profile) {
        if (profile == null || profile == CompressionProfile.CUSTOM) {
            updatePreview();
            return;
        }
        crfValue.set(profile.suggestedCrf());
        audioBitrateKbps.set(profile.suggestedAudioBitrate());
        if (profile == CompressionProfile.AGGRESSIVE) {
            selectedResolution.set(ResolutionPreset.P720);
        } else if (profile == CompressionProfile.BALANCED) {
            selectedResolution.set(ResolutionPreset.P1080);
        } else {
            selectedResolution.set(ResolutionPreset.ORIGINAL);
        }
        updatePreview();
    }

    private void updateOutputFile() {
        Path input = sourceFilePath.get();
        if (input == null) return;
        String dir = input.getParent() != null ? input.getParent().toString() : ".";
        String name = input.getFileName().toString();
        int dotIdx = name.lastIndexOf('.');
        String baseName = dotIdx > 0 ? name.substring(0, dotIdx) : name;
        String outName = baseName + "_compressed.mp4";
        outputFilePath.set(Path.of(dir, outName));
    }

    public CompressOperation buildOperation() {
        return new CompressOperation(
                selectedVideoCodec.get(),
                selectedSpeed.get(),
                crfValue.get(),
                null,
                selectedResolution.get(),
                null,
                AudioCodecOption.AAC,
                audioBitrateKbps.get(),
                selectedProfile.get()
        );
    }

    private void updatePreview() {
        Path input = sourceFilePath.get();
        Path output = outputFilePath.get();
        if (input == null || output == null) {
            commandPreview.set("");
            return;
        }
        CompressOperation op = buildOperation();
        List<String> cmd = op.buildCommand("ffmpeg", currentMediaFile.get(), output, true);
        commandPreview.set(String.join(" ", cmd));
    }

    public void startCompression() {
        Path input = sourceFilePath.get();
        if (input == null || isProcessing.get()) return;

        String rawText = outputPathText.get();
        Path existingOut = outputFilePath.get();
        String rawOutput = (rawText != null && !rawText.isBlank())
                ? rawText
                : (existingOut != null ? existingOut.toString() : "");
        Optional<String> pathErr = OutputPathValidator.validate(input, rawOutput);
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }
        Path output = existingOut != null ? existingOut : Path.of(rawOutput.trim());

        CompressOperation operation = buildOperation();
        MediaFile media = currentMediaFile.get();
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        isProcessing.set(true);
        compressionSuccess.set(false);
        progressPercentage.set(0.0);
        etaText.set("-");
        statusMessage.set("Validando e preparando compressão...");
        finalSizeText.set("-");
        compressionRatioText.set("");

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return operation.validate(media, caps);
                },
                validationErrors -> {
                    if (!validationErrors.isEmpty()) {
                        isProcessing.set(false);
                        statusMessage.set("Validação falhou: " + String.join(", ", validationErrors));
                        return;
                    }
                    ProcessingJob job = ProcessingJob.create(operation, input, output, media != null ? media.metadata() : null);
                    statusMessage.set("Comprimindo vídeo...");
                    activeExecutionHandle = transcodeUseCase.executeJob(job, this::onProgressUpdate);
                    activeExecutionHandle.completionFuture().thenAccept(this::onCompleted);
                },
                err -> {
                    isProcessing.set(false);
                    statusMessage.set("Erro ao validar compressão: " + err.getMessage());
                    logger.error("Failed validating compression", err);
                }
        );
    }

    public void cancelCompression() {
        if (activeExecutionHandle != null && isProcessing.get()) {
            statusMessage.set("Cancelando compressão...");
            activeExecutionHandle.cancel();
        }
    }

    public void addToQueue() {
        Path input = sourceFilePath.get();
        if (input == null) return;

        String rawText = outputPathText.get();
        Path existingOut = outputFilePath.get();
        String rawOutput = (rawText != null && !rawText.isBlank())
                ? rawText
                : (existingOut != null ? existingOut.toString() : "");
        Optional<String> pathErr = OutputPathValidator.validate(input, rawOutput);
        if (pathErr.isPresent()) {
            statusMessage.set(pathErr.get());
            return;
        }
        Path output = existingOut != null ? existingOut : Path.of(rawOutput.trim());

        CompressOperation operation = buildOperation();
        MediaFile media = currentMediaFile.get();
        String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();

        AsyncHelper.supplyAsync(
                () -> {
                    FFmpegCapabilities caps = capabilitiesUseCase.getCapabilities(ffmpegPath);
                    return operation.validate(media, caps);
                },
                validationErrors -> {
                    if (!validationErrors.isEmpty()) {
                        statusMessage.set("Validação falhou: " + String.join(", ", validationErrors));
                        return;
                    }
                    ProcessingJob job = ProcessingJob.create(operation, input, output, media != null ? media.metadata() : null);
                    try {
                        queueUseCase.addJob(job);
                        statusMessage.set("Adicionado à fila: " + output.getFileName() + ". Abra a aba Fila para iniciar o processamento.");
                    } catch (IllegalArgumentException ex) {
                        statusMessage.set(ex.getMessage());
                        raiseErrorAlert(ex.getMessage());
                    }
                },
                err -> {
                    statusMessage.set("Erro ao enfileirar compressão: " + err.getMessage());
                    logger.error("Failed validating compression for queue", err);
                }
        );
    }

    public void resetToDefaults() {
        selectedProfile.set(CompressionProfile.BALANCED);
        selectedResolution.set(ResolutionPreset.ORIGINAL);
        crfValue.set(CompressionProfile.BALANCED.suggestedCrf());
        audioBitrateKbps.set(CompressionProfile.BALANCED.suggestedAudioBitrate());
        selectedVideoCodec.set(VideoCodecOption.H264_LIBX264);
        selectedSpeed.set(PresetSpeed.MEDIUM);
        updatePreview();
        updateOperationSummary();
        statusMessage.set("Padrão equilibrado com resolução original restaurado.");
    }

    public final void updateOperationSummary() {
        ResolutionPreset res = selectedResolution.get() != null ? selectedResolution.get() : ResolutionPreset.ORIGINAL;
        VideoCodecOption codec = selectedVideoCodec.get() != null ? selectedVideoCodec.get() : VideoCodecOption.H264_LIBX264;
        int crf = crfValue.get();
        int audioKbps = audioBitrateKbps.get();

        String resText = switch (res) {
            case ORIGINAL -> "resolução original";
            case P1080 -> "1080p";
            case P720 -> "720p";
            case P480 -> "480p";
            case CUSTOM -> "resolução personalizada";
        };

        String qualityText;
        if (crf <= 22) {
            qualityText = "alta qualidade";
        } else if (crf <= 27) {
            qualityText = "qualidade equilibrada";
        } else {
            qualityText = "máxima redução";
        }

        String codecText = codec == VideoCodecOption.H265_LIBX265 ? "H.265" : "H.264";
        operationSummary.set(String.format("Vai comprimir para MP4 %s (%s, %s, CRF %d), áudio AAC %d kbps.",
                codecText, resText, qualityText, crf, audioKbps));
    }

    private static String formatReadableEta(long etaSeconds) {
        if (etaSeconds < 0) {
            return "-";
        }
        if (etaSeconds < 60) {
            return "~" + etaSeconds + "s restantes";
        }
        long minutes = etaSeconds / 60;
        long seconds = etaSeconds % 60;
        if (minutes < 60) {
            return seconds == 0
                    ? "~" + minutes + "m restantes"
                    : "~" + minutes + "m " + seconds + "s restantes";
        }
        long hours = minutes / 60;
        long remMinutes = minutes % 60;
        return remMinutes == 0
                ? "~" + hours + "h restantes"
                : "~" + hours + "h " + remMinutes + "m restantes";
    }

    private void raiseErrorAlert(String message) {
        errorAlertMessage.set("");
        errorAlertMessage.set(message != null ? message : "");
    }

    private void onProgressUpdate(ProcessingJob updatedJob) {
        ProcessingProgress p = updatedJob.getProgress();
        AsyncHelper.runOnUiThread(() -> {
            if (p != null) {
                progressPercentage.set(p.percentage() / 100.0);
                if (p.currentFps() > 0) {
                    currentFps.set(String.format("%.1f", p.currentFps()));
                }
                if (p.speedMultiplier() > 0) {
                    currentSpeed.set(String.format("%.2fx", p.speedMultiplier()));
                }
                etaText.set(formatReadableEta(p.etaSeconds()));
                statusMessage.set(String.format("Comprimindo... %.1f%% (%s fps, %s)",
                        p.percentage(),
                        currentFps.get(),
                        currentSpeed.get()));
            }
        });
    }

    private void onCompleted(ProcessingJob finishedJob) {
        AsyncHelper.runOnUiThread(() -> {
            isProcessing.set(false);
            if (finishedJob.getStatus() == JobStatus.COMPLETED) {
                compressionSuccess.set(true);
                statusMessage.set("Compressão concluída com sucesso!");
                progressPercentage.set(1.0);

                Path outPath = outputFilePath.get();
                if (outPath != null && Files.exists(outPath)) {
                    try {
                        long finalBytes = Files.size(outPath);
                        finalSizeText.set(FormatUtils.formatFileSize(finalBytes));

                        Path inPath = sourceFilePath.get();
                        if (inPath != null && Files.exists(inPath)) {
                            long origBytes = Files.size(inPath);
                            if (origBytes > 0) {
                                double reduction = (1.0 - ((double) finalBytes / origBytes)) * 100.0;
                                compressionRatioText.set(String.format("Redução de %.1f%%", reduction));
                            }
                        }
                    } catch (Exception e) {
                        logger.warn("Could not calculate final compressed size", e);
                    }
                }
            } else if (finishedJob.getStatus() == JobStatus.CANCELLED) {
                statusMessage.set("Compressão cancelada pelo usuário.");
            } else {
                statusMessage.set(FailureClassifier.formatUserFriendly(finishedJob.getErrorMessage()));
            }
        });
    }

    // Property getters
    public ObjectProperty<Path> sourceFilePathProperty() { return sourceFilePath; }
    public ObjectProperty<MediaFile> currentMediaFileProperty() { return currentMediaFile; }
    public StringProperty originalSizeTextProperty() { return originalSizeText; }
    public ObjectProperty<Path> outputFilePathProperty() { return outputFilePath; }
    public StringProperty outputPathTextProperty() { return outputPathText; }
    public ObjectProperty<CompressionProfile> selectedProfileProperty() { return selectedProfile; }
    public ObjectProperty<VideoCodecOption> selectedVideoCodecProperty() { return selectedVideoCodec; }
    public IntegerProperty crfValueProperty() { return crfValue; }
    public ObjectProperty<PresetSpeed> selectedSpeedProperty() { return selectedSpeed; }
    public ObjectProperty<ResolutionPreset> selectedResolutionProperty() { return selectedResolution; }
    public IntegerProperty audioBitrateKbpsProperty() { return audioBitrateKbps; }
    public StringProperty commandPreviewProperty() { return commandPreview; }
    public StringProperty operationSummaryProperty() { return operationSummary; }
    public StringProperty statusMessageProperty() { return statusMessage; }
    public StringProperty errorAlertMessageProperty() { return errorAlertMessage; }
    public BooleanProperty isProcessingProperty() { return isProcessing; }
    public DoubleProperty progressPercentageProperty() { return progressPercentage; }
    public StringProperty currentFpsProperty() { return currentFps; }
    public StringProperty currentSpeedProperty() { return currentSpeed; }
    public StringProperty etaTextProperty() { return etaText; }
    public StringProperty finalSizeTextProperty() { return finalSizeText; }
    public StringProperty compressionRatioTextProperty() { return compressionRatioText; }
    public BooleanProperty compressionSuccessProperty() { return compressionSuccess; }

    public ObservableList<VideoCodecOption> getAvailableVideoCodecs() { return availableVideoCodecs; }
    public ObservableList<CompressionProfile> getAvailableProfiles() { return availableProfiles; }
    public ObservableList<PresetSpeed> getAvailableSpeeds() { return availableSpeeds; }
    public ObservableList<ResolutionPreset> getAvailableResolutions() { return availableResolutions; }
}
