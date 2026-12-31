package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.ManagePresetsUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaMetadata;
import com.ffmpegstudio.domain.model.OutputPathValidator;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.ui.util.AsyncHelper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class QueueViewModel {
    private static final Logger logger = LoggerFactory.getLogger(QueueViewModel.class);

    private final ManageQueueUseCase queueUseCase;
    private final ManagePresetsUseCase presetUseCase;
    private final AnalyzeMediaUseCase analyzeUseCase;

    private final ObservableList<ProcessingJob> jobsList = FXCollections.observableArrayList();
    private final ObservableList<ConversionPreset> availablePresets = FXCollections.observableArrayList();

    private final BooleanProperty isRunning = new SimpleBooleanProperty(false);
    private final IntegerProperty totalJobsCount = new SimpleIntegerProperty(0);
    private final IntegerProperty completedJobsCount = new SimpleIntegerProperty(0);
    private final IntegerProperty activeJobsCount = new SimpleIntegerProperty(0);
    private final IntegerProperty failedJobsCount = new SimpleIntegerProperty(0);
    private final DoubleProperty aggregateProgress = new SimpleDoubleProperty(0.0);
    private final StringProperty statusSummary = new SimpleStringProperty("Fila vazia.");
    private final LongProperty updateTick = new SimpleLongProperty(0L);
    private final StringProperty errorAlertMessage = new SimpleStringProperty("");

    public QueueViewModel(ManageQueueUseCase queueUseCase, ManagePresetsUseCase presetUseCase) {
        this(queueUseCase, presetUseCase, null);
    }

    public QueueViewModel(ManageQueueUseCase queueUseCase,
                          ManagePresetsUseCase presetUseCase,
                          AnalyzeMediaUseCase analyzeUseCase) {
        this.queueUseCase = Objects.requireNonNull(queueUseCase);
        this.presetUseCase = Objects.requireNonNull(presetUseCase);
        this.analyzeUseCase = analyzeUseCase;

        initPresets();
        queueUseCase.addListener(new ManageQueueUseCase.QueueChangeListener() {
            @Override
            public void onQueueChanged() {
                refreshFromQueueService();
            }

            @Override
            public void onJobUpdated(ProcessingJob job) {
                refreshFromQueueService();
            }
        });
        refreshFromQueueService();
    }

    private void initPresets() {
        availablePresets.setAll(presetUseCase.getAllPresets());
    }

    public void refreshFromQueueService() {
        AsyncHelper.runOnUiThread(() -> {
            List<ProcessingJob> all = queueUseCase.getAllJobs();
            syncJobsList(all);

            int total = all.size();
            int completed = 0;
            int active = 0;
            int failed = 0;

            for (ProcessingJob job : all) {
                if (job.getStatus() == JobStatus.COMPLETED) completed++;
                else if (job.getStatus() == JobStatus.RUNNING) active++;
                else if (job.getStatus() == JobStatus.FAILED) failed++;
            }

            totalJobsCount.set(total);
            completedJobsCount.set(completed);
            activeJobsCount.set(active);
            failedJobsCount.set(failed);
            isRunning.set(queueUseCase.isQueueRunning());
            aggregateProgress.set(Math.clamp(queueUseCase.getAggregateProgress(), 0.0, 1.0));

            if (total == 0) {
                statusSummary.set("Nenhuma tarefa na fila.");
            } else {
                statusSummary.set(String.format("%d de %d concluídas • %d em andamento • %d com falha",
                        completed, total, active, failed));
            }
        });
    }

    private void syncJobsList(List<ProcessingJob> all) {
        boolean structureChanged = jobsList.size() != all.size();
        if (!structureChanged) {
            for (int i = 0; i < all.size(); i++) {
                ProcessingJob current = jobsList.get(i);
                ProcessingJob incoming = all.get(i);
                if (current != incoming || !Objects.equals(current.getId(), incoming.getId())) {
                    structureChanged = true;
                    break;
                }
            }
        }
        if (structureChanged) {
            jobsList.setAll(all);
        } else {
            updateTick.set(updateTick.get() + 1L);
        }
    }

    public void addBatchFiles(List<Path> files, ConversionPreset preset) {
        if (files == null || files.isEmpty()) return;

        List<Path> inputFiles = List.copyOf(files);
        ConversionSettings settings = preset != null ? preset.settings() : ConversionSettings.defaultMp4();
        TranscodeOperation operation = new TranscodeOperation(settings);

        if (analyzeUseCase != null) {
            statusSummary.set("Inspecionando metadados de " + inputFiles.size() + " arquivo(s)...");
            AsyncHelper.supplyAsync(
                    () -> {
                        List<ProcessingJob> newJobs = new ArrayList<>(inputFiles.size());
                        for (Path input : inputFiles) {
                            MediaMetadata metadata = null;
                            try {
                                MediaFile analyzed = analyzeUseCase.analyze(input);
                                if (analyzed != null) {
                                    metadata = analyzed.metadata();
                                }
                            } catch (Exception e) {
                                logger.warn("Batch metadata inspection failed for {}: {}", input, e.getMessage());
                            }
                            Path output = buildBatchOutputPath(input, settings);
                            Optional<String> validationErr = OutputPathValidator.validate(input, output.toString());
                            if (validationErr.isPresent()) {
                                throw new IllegalArgumentException(validationErr.get());
                            }
                            newJobs.add(ProcessingJob.create(operation, input, output, metadata));
                        }
                        return newJobs;
                    },
                    this::enqueueBatchJobs,
                    err -> {
                        String msg = err != null && err.getMessage() != null
                                ? err.getMessage()
                                : "Falha ao preparar arquivos em lote.";
                        statusSummary.set(msg);
                        raiseErrorAlert(msg);
                    }
            );
        } else {
            try {
                List<ProcessingJob> newJobs = new ArrayList<>(inputFiles.size());
                for (Path input : inputFiles) {
                    Path output = buildBatchOutputPath(input, settings);
                    Optional<String> validationErr = OutputPathValidator.validate(input, output.toString());
                    if (validationErr.isPresent()) {
                        throw new IllegalArgumentException(validationErr.get());
                    }
                    newJobs.add(ProcessingJob.create(operation, input, output, null));
                }
                enqueueBatchJobs(newJobs);
            } catch (IllegalArgumentException ex) {
                statusSummary.set(ex.getMessage());
                raiseErrorAlert(ex.getMessage());
            }
        }
    }

    private Path buildBatchOutputPath(Path input, ConversionSettings settings) {
        String dir = input.getParent() != null ? input.getParent().toString() : ".";
        String name = input.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = settings.container().extension();
        return Path.of(dir, base + "_batch." + ext);
    }

    private void enqueueBatchJobs(List<ProcessingJob> newJobs) {
        try {
            queueUseCase.addJobs(newJobs);
        } catch (IllegalArgumentException ex) {
            statusSummary.set(ex.getMessage());
            raiseErrorAlert(ex.getMessage());
        }
    }

    private void raiseErrorAlert(String message) {
        errorAlertMessage.set("");
        errorAlertMessage.set(message == null ? "" : message);
    }

    public void startQueue() {
        queueUseCase.startQueue();
    }

    public void pauseQueue() {
        queueUseCase.pauseQueue();
    }

    public void cancelAll() {
        queueUseCase.cancelAll();
    }

    public void clearFinished() {
        queueUseCase.clearFinished();
    }

    public void moveUp(String jobId) {
        queueUseCase.moveJobUp(jobId);
    }

    public void moveDown(String jobId) {
        queueUseCase.moveJobDown(jobId);
    }

    public void reorderJob(String jobId, int targetIndex) {
        if (jobId == null) return;
        List<ProcessingJob> snapshot = queueUseCase.getAllJobs();
        int currentIdx = -1;
        for (int i = 0; i < snapshot.size(); i++) {
            if (jobId.equals(snapshot.get(i).getId())) {
                currentIdx = i;
                break;
            }
        }
        if (currentIdx < 0 || currentIdx == targetIndex || targetIndex < 0 || targetIndex >= snapshot.size()) {
            return;
        }
        if (snapshot.get(currentIdx).getStatus() != JobStatus.PENDING
                || snapshot.get(targetIndex).getStatus() != JobStatus.PENDING) {
            return;
        }
        if (currentIdx > targetIndex) {
            for (int i = currentIdx; i > targetIndex; i--) {
                if (!queueUseCase.moveJobUp(jobId)) {
                    break;
                }
            }
        } else {
            for (int i = currentIdx; i < targetIndex; i++) {
                if (!queueUseCase.moveJobDown(jobId)) {
                    break;
                }
            }
        }
    }

    public void removeJob(String jobId) {
        queueUseCase.removeJob(jobId);
    }

    public void cancelJob(String jobId) {
        queueUseCase.cancelJob(jobId);
    }

    // Properties
    public ObservableList<ProcessingJob> getJobsList() { return jobsList; }
    public ObservableList<ConversionPreset> getAvailablePresets() { return availablePresets; }
    public BooleanProperty isRunningProperty() { return isRunning; }
    public IntegerProperty totalJobsCountProperty() { return totalJobsCount; }
    public IntegerProperty completedJobsCountProperty() { return completedJobsCount; }
    public IntegerProperty activeJobsCountProperty() { return activeJobsCount; }
    public IntegerProperty failedJobsCountProperty() { return failedJobsCount; }
    public DoubleProperty aggregateProgressProperty() { return aggregateProgress; }
    public StringProperty statusSummaryProperty() { return statusSummary; }
    public LongProperty updateTickProperty() { return updateTick; }
    public StringProperty errorAlertMessageProperty() { return errorAlertMessage; }
}
