package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.service.FilterPreviewService;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.filter.VideoFilters;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegProcessExecutor;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("FiltersViewModel Unit Tests")
class FiltersViewModelTest {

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
    @DisplayName("Should discard stale async revalidateAndPreview results when a newer validation completes first")
    void shouldDiscardStaleValidationSeq() throws Exception {
        CountDownLatch slowEntered = new CountDownLatch(1);
        CountDownLatch allowSlowFinish = new CountDownLatch(1);
        AtomicInteger callCount = new AtomicInteger(0);

        DetectCapabilitiesUseCase seqDetector = new DetectCapabilitiesUseCase() {
            @Override public ExecutableInfo checkFFmpeg(String p) { return ExecutableInfo.available("FFmpeg", p, "8.1.3", "ok"); }
            @Override public ExecutableInfo checkFFprobe(String p) { return ExecutableInfo.available("FFprobe", p, "8.1.3", "ok"); }
            @Override public FFmpegCapabilities getCapabilities(String ffmpegPath) {
                int idx = callCount.incrementAndGet();
                if (idx == 1) {
                    slowEntered.countDown();
                    try {
                        allowSlowFinish.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    // Stale response missing "eq" filter (would report error if not discarded)
                    return new FFmpegCapabilities("8.1.3", List.of(), List.of(), List.of(), List.of(), List.of("mp4"));
                }
                // Newer response has all filters
                return fullCapabilities();
            }
        };

        var settings = settingsUseCase(tempDir);
        FiltersViewModel vm = new FiltersViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(10), true, 0)),
                failingTranscodeUseCase("unused"),
                new FakeQueueUseCase(),
                settings,
                seqDetector,
                new FilterPreviewService(new FFmpegProcessExecutor(), settings)
        );

        // First call (blocks in getCapabilities)
        vm.getFilterChain().setAll(new VideoFilters.ColorAdjust(0.1, 1.0, 1.0, 1.0));
        vm.revalidateAndPreview();
        assertTrue(slowEntered.await(5, TimeUnit.SECONDS));

        // Second newer call (valid Resize using "scale" filter, completes immediately)
        vm.getFilterChain().setAll(new VideoFilters.Resize(1280, 720, true));
        vm.revalidateAndPreview();
        awaitCondition(() -> vm.validationSummaryProperty().get().contains("Cadeia válida (1 filtro(s))"));

        // Release slow stale call -> must NOT overwrite the newer valid summary
        allowSlowFinish.countDown();
        Thread.sleep(60);
        assertEquals("Cadeia válida (1 filtro(s)).", vm.validationSummaryProperty().get());
    }

    @Test
    @DisplayName("Should enforce overwrite protection and format friendly FFmpeg errors")
    void shouldEnforceOverwriteProtectionAndFormatFriendlyErrors() throws Exception {
        Path input = Files.writeString(tempDir.resolve("clip.mp4"), "video");
        MediaFile media = sampleMedia(input, Duration.ofSeconds(10), true, 0);
        FakeQueueUseCase queue = new FakeQueueUseCase();
        var settings = settingsUseCase(tempDir);

        FiltersViewModel vm = new FiltersViewModel(
                analyzeUseCase(p -> media),
                failingTranscodeUseCase("No such filter: 'bogus_filter'"),
                queue,
                settings,
                capabilitiesUseCase(fullCapabilities()),
                new FilterPreviewService(new FFmpegProcessExecutor(), settings)
        );

        vm.currentMediaProperty().set(media);
        vm.getFilterChain().setAll(new VideoFilters.Resize(1280, 720, true));

        // Overwrite protection
        vm.outputPathProperty().set(input.toString());
        vm.execute();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("sobrescreveria"));

        vm.addToQueue();
        assertTrue(queue.addedJobs.isEmpty());

        // Friendly error formatting on failed execution
        vm.outputPathProperty().set(tempDir.resolve("clip_filtered.mp4").toString());
        vm.execute();
        awaitCondition(() -> !vm.isProcessingProperty().get()
                && vm.statusMessageProperty().get().startsWith(FailureClassifier.FailureCategory.FILTER_UNAVAILABLE.label() + ":"));
    }
}
