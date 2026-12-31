package com.ffmpegstudio.ui;

import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.CodecInfo;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AppContext Lifecycle & Isolation Tests")
class AppContextLifecycleTest {

    @TempDir
    Path tempDir;

    private AppContext createdContext;

    @AfterEach
    void tearDown() {
        if (createdContext != null) {
            createdContext.shutdown();
            createdContext = null;
        }
        AppContext.setInstance(null);
        AsyncHelper.setUiDispatcherForTest(null);
    }

    private static CapabilityDetectorPort fakeDetector() {
        FFmpegCapabilities caps = new FFmpegCapabilities(
                "8.1.3",
                List.of(),
                List.of(
                        new CodecInfo("libx264", "H.264", CodecInfo.CodecType.VIDEO, true, false),
                        new CodecInfo("aac", "AAC", CodecInfo.CodecType.AUDIO, true, false)
                ),
                List.of(),
                List.of(),
                List.of("mp4")
        );
        return new CapabilityDetectorPort() {
            @Override
            public ExecutableInfo checkExecutable(String executablePath, String name, String versionFlag) {
                return ExecutableInfo.available(name, executablePath, "8.1.3", "ok");
            }

            @Override
            public FFmpegCapabilities detectCapabilities(String ffmpegPath) {
                return caps;
            }
        };
    }

    private Path createMockFfmpegScript(Path markerStarted) throws Exception {
        Path mockFfmpeg = tempDir.resolve("mock-ffmpeg-" + System.nanoTime() + ".sh");
        Files.writeString(mockFfmpeg, """
                #!/bin/sh
                for last do :; done
                touch "$last"
                touch "%s"
                sleep 10
                """.formatted(markerStarted.toAbsolutePath().toString()));
        assertTrue(mockFfmpeg.toFile().setExecutable(true));
        return mockFfmpeg;
    }

    @Test
    @DisplayName("Should isolate config files in tempDir without touching ~/.config/morfia")
    void shouldIsolateConfigFilesInTempDir() {
        Path configDir = tempDir.resolve("isolated-config");
        Path realUserMorfiaDir = Path.of(System.getProperty("user.home", "."), ".config", "morfia");
        Path realSettings = realUserMorfiaDir.resolve("settings.json");
        long realSettingsMtimeBefore = Files.exists(realSettings) ? realSettings.toFile().lastModified() : -1L;

        createdContext = AppContext.createIsolated(configDir, fakeDetector());
        AppContext.setInstance(createdContext);

        // Trigger settings, presets, and queue persistence
        AppSettings updated = createdContext.getSettingsService().getSettings().withMaxConcurrentJobs(3);
        createdContext.getSettingsService().updateSettings(updated);

        ConversionPreset customPreset = new ConversionPreset(
                "iso-preset", "Isolated Preset", "Desc", "Custom", ConversionSettings.defaultMp4(), false
        );
        createdContext.getPresetService().savePreset(customPreset);

        ProcessingJob job = ProcessingJob.create(
                new TranscodeOperation(ConversionSettings.defaultMp4()),
                tempDir.resolve("in.mp4"),
                tempDir.resolve("out.mp4"),
                null
        );
        createdContext.getQueueService().addJob(job);
        createdContext.getQueueService().cancelJob(job.getId());

        assertTrue(Files.exists(configDir.resolve("settings.json")), "settings.json must be written to isolated tempDir");
        assertTrue(Files.exists(configDir.resolve("presets.json")), "presets.json must be written to isolated tempDir");
        assertTrue(Files.exists(configDir.resolve("queue-state.json")), "queue-state.json must be written to isolated tempDir");
        assertTrue(Files.exists(configDir.resolve("history.json")), "history.json must be written to isolated tempDir");

        if (realSettingsMtimeBefore >= 0) {
            assertEquals(realSettingsMtimeBefore, realSettings.toFile().lastModified(),
                    "Real ~/.config/morfia/settings.json must not be modified by isolated AppContext");
        }
    }

    @Test
    @DisplayName("Should track direct operations and cancel them via cancelAllDirectOperations()")
    void shouldTrackAndCancelDirectOperations() throws Exception {
        Path configDir = tempDir.resolve("direct-ops-config");
        createdContext = AppContext.createIsolated(configDir, fakeDetector());

        Path markerStarted = tempDir.resolve("direct_started.flag");
        Path mockFfmpeg = createMockFfmpegScript(markerStarted);
        createdContext.getSettingsService().updateSettings(
                createdContext.getSettingsService().getSettings().withFfmpegPath(mockFfmpeg.toAbsolutePath().toString())
        );

        Path input = tempDir.resolve("src.mp4");
        Files.writeString(input, "dummy");

        ProcessingJob directJob = ProcessingJob.create(
                new TranscodeOperation(ConversionSettings.defaultMp4()),
                input,
                tempDir.resolve("direct_out.mp4"),
                null
        );

        TranscodeMediaUseCase.TranscodeExecutionHandle handle = createdContext.getTranscodeMediaService().executeJob(directJob, null);

        long deadline = System.currentTimeMillis() + 5000;
        while ((!Files.exists(markerStarted) || !Files.exists(directJob.getTemporaryOutputPath())) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(Files.exists(markerStarted), "Mock ffmpeg process should have started");

        assertEquals(1, createdContext.getActiveDirectOperationsCount());
        assertEquals(1, createdContext.getTotalActiveOperationsCount());

        // Also verify manual tracking counts alongside
        CompletableFuture<ProcessingJob> manualFuture = new CompletableFuture<>();
        AtomicBoolean manualCancelled = new AtomicBoolean(false);
        ProcessingJob manualJob = ProcessingJob.create(
                new TranscodeOperation(ConversionSettings.defaultMp4()),
                input,
                tempDir.resolve("manual_out.mp4"),
                null
        );
        manualJob.start();
        createdContext.trackDirectOperation(new TranscodeMediaUseCase.TranscodeExecutionHandle() {
            @Override public CompletableFuture<ProcessingJob> completionFuture() { return manualFuture; }
            @Override public void cancel() {
                manualCancelled.set(true);
                manualJob.cancel();
                manualFuture.complete(manualJob);
            }
            @Override public boolean isRunning() { return !manualFuture.isDone(); }
        });

        assertEquals(2, createdContext.getActiveDirectOperationsCount());
        assertEquals(2, createdContext.getTotalActiveOperationsCount());

        createdContext.cancelAllDirectOperations();

        assertTrue(manualCancelled.get());
        assertEquals(JobStatus.CANCELLED, handle.completionFuture().get(5, TimeUnit.SECONDS).getStatus());
        assertEquals(0, createdContext.getActiveDirectOperationsCount());
        assertEquals(0, createdContext.getTotalActiveOperationsCount());
    }

    @Test
    @DisplayName("Should cancel active direct streaming operations and clean .~tmp_* files on shutdown()")
    void shouldCancelDirectOperationsAndCleanTempFilesOnShutdown() throws Exception {
        Path configDir = tempDir.resolve("shutdown-config");
        createdContext = AppContext.createIsolated(configDir, fakeDetector());

        Path markerStarted = tempDir.resolve("mock_started.flag");
        Path mockFfmpeg = createMockFfmpegScript(markerStarted);

        AppSettings settings = createdContext.getSettingsService().getSettings()
                .withFfmpegPath(mockFfmpeg.toAbsolutePath().toString());
        createdContext.getSettingsService().updateSettings(settings);

        Path input = tempDir.resolve("input.mp4");
        Files.writeString(input, "dummy");
        Path targetOut = tempDir.resolve("final.mp4");
        ProcessingJob job = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), input, targetOut, null);

        Path tempOut = job.getTemporaryOutputPath();
        assertTrue(tempOut.getFileName().toString().startsWith(".~tmp_"));

        TranscodeMediaUseCase.TranscodeExecutionHandle handle = createdContext.getTranscodeMediaService().executeJob(job, null);

        long deadline = System.currentTimeMillis() + 5000;
        while ((!Files.exists(markerStarted) || !Files.exists(tempOut)) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(Files.exists(tempOut), "Mock ffmpeg should have created .~tmp_* file before shutdown");
        assertEquals(1, createdContext.getActiveDirectOperationsCount());
        assertEquals(1, createdContext.getTotalActiveOperationsCount());

        createdContext.shutdown();

        ProcessingJob done = handle.completionFuture().get(5, TimeUnit.SECONDS);
        assertEquals(JobStatus.CANCELLED, done.getStatus());
        assertEquals(0, createdContext.getActiveDirectOperationsCount());
        assertEquals(0, createdContext.getTotalActiveOperationsCount());
        assertFalse(Files.exists(tempOut), ".~tmp_* temporary file must be deleted on shutdown");
        assertFalse(Files.exists(targetOut), "Final target file must not exist after shutdown cancellation");
    }
}
