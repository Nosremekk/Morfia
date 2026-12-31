package com.ffmpegstudio.ui;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManagePresetsUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.application.service.AnalyzeMediaService;
import com.ffmpegstudio.application.service.DetectCapabilitiesService;
import com.ffmpegstudio.application.service.DiagnosticsService;
import com.ffmpegstudio.application.service.FilterPreviewService;
import com.ffmpegstudio.application.service.HardwareAccelerationService;
import com.ffmpegstudio.application.service.JobQueueService;
import com.ffmpegstudio.application.service.MediaLibraryService;
import com.ffmpegstudio.application.service.MediaPreviewService;
import com.ffmpegstudio.application.service.PresetService;
import com.ffmpegstudio.application.service.SettingsService;
import com.ffmpegstudio.application.service.TranscodeMediaService;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.infrastructure.config.JsonPresetRepository;
import com.ffmpegstudio.infrastructure.config.JsonQueueHistoryRepository;
import com.ffmpegstudio.infrastructure.config.JsonSettingsRepository;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegCapabilityDetector;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegProcessExecutor;
import com.ffmpegstudio.infrastructure.ffmpeg.FFprobeClient;
import com.ffmpegstudio.infrastructure.filesystem.FileSystemService;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Composition root for FFmpeg Studio services.
 */
public class AppContext {
    private static AppContext instance;

    private final FileSystemService fileSystemService;
    private final FFmpegProcessExecutor processExecutor;
    private final CapabilityDetectorPort capabilityDetector;
    private final FFprobeClient ffprobeClient;
    private final JsonSettingsRepository settingsRepository;
    private final JsonPresetRepository presetRepository;
    private final SettingsService settingsService;
    private final DetectCapabilitiesService capabilitiesService;
    private final PresetService presetService;
    private final AnalyzeMediaService analyzeMediaService;
    private final TranscodeMediaService transcodeMediaService;
    private final TranscodeMediaUseCase directTranscodeUseCase;
    private final JsonQueueHistoryRepository queueHistoryRepository;
    private final JobQueueService queueService;
    private final FilterPreviewService filterPreviewService;
    private final MediaPreviewService mediaPreviewService;
    private final MediaLibraryService mediaLibraryService;
    private final HardwareAccelerationService hardwareAccelerationService;
    private final DiagnosticsService diagnosticsService;

    private final Set<TranscodeMediaUseCase.TranscodeExecutionHandle> activeDirectHandles = ConcurrentHashMap.newKeySet();

    public AppContext() {
        this(null, null);
    }

    private AppContext(Path isolatedConfigDir, CapabilityDetectorPort customCapabilityDetector) {
        this.fileSystemService = new FileSystemService();
        this.processExecutor = new FFmpegProcessExecutor();
        this.capabilityDetector = customCapabilityDetector != null
                ? customCapabilityDetector
                : new FFmpegCapabilityDetector(processExecutor, fileSystemService);
        this.ffprobeClient = new FFprobeClient(processExecutor);

        if (isolatedConfigDir != null) {
            this.settingsRepository = new JsonSettingsRepository(isolatedConfigDir.resolve("settings.json"), fileSystemService);
            this.presetRepository = new JsonPresetRepository(isolatedConfigDir.resolve("presets.json"), fileSystemService);
            this.queueHistoryRepository = new JsonQueueHistoryRepository(
                    isolatedConfigDir.resolve("queue-state.json"),
                    isolatedConfigDir.resolve("history.json"),
                    fileSystemService
            );
        } else {
            this.settingsRepository = JsonSettingsRepository.defaultLocation(fileSystemService);
            this.presetRepository = JsonPresetRepository.defaultLocation(fileSystemService);
            this.queueHistoryRepository = JsonQueueHistoryRepository.defaultLocation(fileSystemService);
        }

        this.settingsService = new SettingsService(settingsRepository);
        this.capabilitiesService = new DetectCapabilitiesService(capabilityDetector);
        this.presetService = new PresetService(presetRepository);
        this.analyzeMediaService = new AnalyzeMediaService(ffprobeClient, settingsService);
        this.transcodeMediaService = new TranscodeMediaService(processExecutor, settingsService, capabilityDetector);
        this.directTranscodeUseCase = (job, onProgressUpdate) -> {
            TranscodeMediaUseCase.TranscodeExecutionHandle handle = transcodeMediaService.executeJob(job, onProgressUpdate);
            trackDirectOperation(handle);
            return handle;
        };
        this.queueService = new JobQueueService(transcodeMediaService, settingsService, queueHistoryRepository);
        this.filterPreviewService = new FilterPreviewService(processExecutor, settingsService);
        this.mediaPreviewService = new MediaPreviewService(processExecutor, settingsService);
        this.mediaLibraryService = new MediaLibraryService(analyzeMediaService);
        this.hardwareAccelerationService = new HardwareAccelerationService(processExecutor, capabilitiesService, settingsService);
        this.diagnosticsService = new DiagnosticsService(capabilitiesService, settingsService, hardwareAccelerationService);
    }

    public static AppContext createIsolated(Path configDir, CapabilityDetectorPort capabilityDetector) {
        Objects.requireNonNull(configDir, "configDir must not be null");
        return new AppContext(configDir, capabilityDetector);
    }

    public static synchronized AppContext getInstance() {
        if (instance == null) {
            instance = new AppContext();
        }
        return instance;
    }

    public static synchronized void setInstance(AppContext customContext) {
        instance = customContext;
    }

    public FileSystemService getFileSystemService() {
        return fileSystemService;
    }

    public FFmpegProcessExecutor getProcessExecutor() {
        return processExecutor;
    }

    public FFmpegCapabilityDetector getCapabilityDetector() {
        return (capabilityDetector instanceof FFmpegCapabilityDetector det) ? det : null;
    }

    public CapabilityDetectorPort getCapabilityDetectorPort() {
        return capabilityDetector;
    }

    public FFprobeClient getFfprobeClient() {
        return ffprobeClient;
    }

    public DetectCapabilitiesUseCase getCapabilitiesService() {
        return capabilitiesService;
    }

    public ManageSettingsUseCase getSettingsService() {
        return settingsService;
    }

    public ManagePresetsUseCase getPresetService() {
        return presetService;
    }

    public AnalyzeMediaUseCase getAnalyzeMediaService() {
        return analyzeMediaService;
    }

    public TranscodeMediaUseCase getTranscodeMediaService() {
        return directTranscodeUseCase;
    }

    public ManageQueueUseCase getQueueService() {
        return queueService;
    }

    public FilterPreviewService getFilterPreviewService() {
        return filterPreviewService;
    }

    public HardwareAccelerationService getHardwareAccelerationService() {
        return hardwareAccelerationService;
    }

    public MediaPreviewService getMediaPreviewService() {
        return mediaPreviewService;
    }

    public MediaLibraryService getMediaLibraryService() {
        return mediaLibraryService;
    }

    public JsonQueueHistoryRepository getQueueHistoryRepository() {
        return queueHistoryRepository;
    }

    public DiagnosticsService getDiagnosticsService() {
        return diagnosticsService;
    }

    public void trackDirectOperation(TranscodeMediaUseCase.TranscodeExecutionHandle handle) {
        if (handle == null) return;
        if (!handle.completionFuture().isDone()) {
            activeDirectHandles.add(handle);
            handle.completionFuture().whenComplete((job, throwable) -> activeDirectHandles.remove(handle));
        }
    }

    public int getActiveDirectOperationsCount() {
        activeDirectHandles.removeIf(h -> h.completionFuture().isDone());
        int count = 0;
        for (var handle : activeDirectHandles) {
            if (handle.isRunning()) {
                count++;
            }
        }
        return count;
    }

    public int getTotalActiveOperationsCount() {
        return queueService.getActiveJobsCount() + getActiveDirectOperationsCount();
    }

    public void cancelAllDirectOperations() {
        List<TranscodeMediaUseCase.TranscodeExecutionHandle> handles = List.copyOf(activeDirectHandles);
        if (handles.isEmpty()) return;
        List<CompletableFuture<ProcessingJob>> futures = new ArrayList<>();
        for (var handle : handles) {
            try {
                futures.add(handle.completionFuture());
                handle.cancel();
            } catch (Exception ignored) {}
        }
        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                    .get(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {}
        activeDirectHandles.removeIf(h -> h.completionFuture().isDone());
    }

    public void shutdown() {
        try { queueService.cancelAll(); } catch (Exception ignored) {}
        try { cancelAllDirectOperations(); } catch (Exception ignored) {}
        try { queueService.awaitActiveCancellations(Duration.ofSeconds(2)); } catch (Exception ignored) {}
        try { filterPreviewService.clearCache(); } catch (Exception ignored) {}
        try { mediaPreviewService.shutdown(); } catch (Exception ignored) {}
    }
}
