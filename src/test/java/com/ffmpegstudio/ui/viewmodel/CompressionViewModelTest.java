package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.domain.model.CompressOperation.CompressionProfile;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.ResolutionPreset;
import com.ffmpegstudio.domain.model.VideoCodecOption;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CompressionViewModel Unit Tests")
class CompressionViewModelTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        AsyncHelper.setUiDispatcherForTest(Runnable::run);
    }

    @AfterEach
    void tearDown() {
        AsyncHelper.setUiDispatcherForTest(null);
    }

    @Test
    @DisplayName("Should initialize H264 immediately and add H265 asynchronously off caller thread")
    void shouldInitCodecsAsyncAddingH265() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Thread> workerThread = new AtomicReference<>();

        DetectCapabilitiesUseCase blockingCaps = new DetectCapabilitiesUseCase() {
            @Override public ExecutableInfo checkFFmpeg(String p) { return ExecutableInfo.available("FFmpeg", p, "8.1.3", "ok"); }
            @Override public ExecutableInfo checkFFprobe(String p) { return ExecutableInfo.available("FFprobe", p, "8.1.3", "ok"); }
            @Override public FFmpegCapabilities getCapabilities(String ffmpegPath) {
                workerThread.set(Thread.currentThread());
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return fullCapabilities();
            }
        };

        Thread caller = Thread.currentThread();
        CompressionViewModel vm = new CompressionViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(10), true, 0)),
                failingTranscodeUseCase("unused"),
                new FakeQueueUseCase(),
                settingsUseCase(tempDir),
                blockingCaps
        );

        assertEquals(1, vm.getAvailableVideoCodecs().size());
        assertTrue(vm.getAvailableVideoCodecs().contains(VideoCodecOption.H264_LIBX264));

        assertTrue(entered.await(5, TimeUnit.SECONDS));
        assertNotSame(caller, workerThread.get());
        release.countDown();

        awaitCondition(() -> vm.getAvailableVideoCodecs().contains(VideoCodecOption.H265_LIBX265));
    }

    @Test
    @DisplayName("Should sync profile defaults, block overwrite, raise collision alert, and format friendly errors")
    void shouldSyncProfileProtectOverwriteHandleCollisionAndFormatErrors() throws Exception {
        Path input = Files.writeString(tempDir.resolve("video.mp4"), "video");
        FakeQueueUseCase queue = new FakeQueueUseCase();

        CompressionViewModel vm = new CompressionViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(12), true, 0)),
                failingTranscodeUseCase("Unknown encoder 'libx265'"),
                queue,
                settingsUseCase(tempDir),
                capabilitiesUseCase(fullCapabilities())
        );
        awaitCondition(() -> vm.getAvailableVideoCodecs().contains(VideoCodecOption.H265_LIBX265));

        // Profile sync
        vm.selectedProfileProperty().set(CompressionProfile.AGGRESSIVE);
        assertEquals(CompressionProfile.AGGRESSIVE.suggestedCrf(), vm.crfValueProperty().get());
        assertEquals(CompressionProfile.AGGRESSIVE.suggestedAudioBitrate(), vm.audioBitrateKbpsProperty().get());
        assertEquals(ResolutionPreset.P720, vm.selectedResolutionProperty().get());

        vm.selectedProfileProperty().set(CompressionProfile.LIGHT);
        assertEquals(CompressionProfile.LIGHT.suggestedCrf(), vm.crfValueProperty().get());
        assertEquals(ResolutionPreset.ORIGINAL, vm.selectedResolutionProperty().get());

        // Load media
        vm.loadMedia(input);
        awaitCondition(() -> vm.currentMediaFileProperty().get() != null
                && vm.outputFilePathProperty().get() != null
                && !vm.commandPreviewProperty().get().isBlank());

        // Overwrite protection
        vm.outputFilePathProperty().set(input);
        vm.startCompression();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("sobrescreveria"));

        vm.addToQueue();
        assertTrue(queue.addedJobs.isEmpty());

        // Collision alert
        vm.outputFilePathProperty().set(tempDir.resolve("compressed.mp4"));
        queue.collisionToThrow = new IllegalArgumentException("Colisão de destino");
        vm.addToQueue();
        awaitCondition(() -> vm.errorAlertMessageProperty().get().contains("Colisão de destino"));

        // Friendly FFmpeg error formatting
        vm.startCompression();
        awaitCondition(() -> !vm.isProcessingProperty().get()
                && vm.statusMessageProperty().get().startsWith(FailureClassifier.FailureCategory.CODEC_UNAVAILABLE.label() + ":"));
    }
}
