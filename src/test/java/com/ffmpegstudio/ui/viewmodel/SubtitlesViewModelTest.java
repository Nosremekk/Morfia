package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.SubtitleOperation.SubtitleAction;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SubtitlesViewModel Unit Tests")
class SubtitlesViewModelTest {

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
    @DisplayName("Should populate subtitleStreams BEFORE currentMedia changes in loadMedia()")
    void shouldPopulateSubtitleStreamsBeforeCurrentMediaChanges() throws Exception {
        Path input = Files.writeString(tempDir.resolve("movie.mkv"), "mkv");

        SubtitlesViewModel vm = new SubtitlesViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(60), true, 2)),
                failingTranscodeUseCase("unused"),
                new FakeQueueUseCase(),
                settingsUseCase(tempDir),
                capabilitiesUseCase(fullCapabilities())
        );

        AtomicInteger observedStreamsDuringMediaChange = new AtomicInteger(-1);
        AtomicReference<Integer> observedSelectedIdx = new AtomicReference<>();
        AtomicBoolean listenerFired = new AtomicBoolean(false);

        vm.currentMediaProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                listenerFired.set(true);
                observedStreamsDuringMediaChange.set(vm.getSubtitleStreams().size());
                observedSelectedIdx.set(vm.selectedStreamIndexProperty().get());
            }
        });

        vm.loadMedia(input);
        awaitCondition(listenerFired::get);

        assertEquals(2, observedStreamsDuringMediaChange.get(),
                "subtitleStreams must already be populated when currentMedia listener fires");
        assertEquals(0, observedSelectedIdx.get());
    }

    @Test
    @DisplayName("Should reject invalid timeOffsetText and run getCapabilities asynchronously off caller thread")
    void shouldRejectInvalidTimeOffsetAndRunCapabilitiesAsync() throws Exception {
        Path input = Files.writeString(tempDir.resolve("movie.mkv"), "mkv");
        FakeQueueUseCase queue = new FakeQueueUseCase();

        CountDownLatch capEntered = new CountDownLatch(1);
        CountDownLatch capRelease = new CountDownLatch(1);
        AtomicReference<Thread> capThread = new AtomicReference<>();

        DetectCapabilitiesUseCase blockingCaps = new DetectCapabilitiesUseCase() {
            @Override public ExecutableInfo checkFFmpeg(String p) { return ExecutableInfo.available("FFmpeg", p, "8.1.3", "ok"); }
            @Override public ExecutableInfo checkFFprobe(String p) { return ExecutableInfo.available("FFprobe", p, "8.1.3", "ok"); }
            @Override public FFmpegCapabilities getCapabilities(String ffmpegPath) {
                capThread.set(Thread.currentThread());
                capEntered.countDown();
                try {
                    capRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return fullCapabilities();
            }
        };

        SubtitlesViewModel vm = new SubtitlesViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(60), true, 2)),
                failingTranscodeUseCase("unused"),
                queue,
                settingsUseCase(tempDir),
                blockingCaps
        );

        vm.loadMedia(input);
        awaitCondition(() -> vm.currentMediaProperty().get() != null
                && vm.statusMessageProperty().get().startsWith("Carregado:"));

        vm.selectedActionProperty().set(SubtitleAction.EXTRACT);

        // Invalid timeOffsetText rejected in execute() and addToQueue()
        vm.timeOffsetTextProperty().set("not-a-number");
        vm.execute();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("inválido"));

        vm.addToQueue();
        assertTrue(queue.addedJobs.isEmpty());
        assertEquals(0, capEntered.getCount() == 1 ? 0 : 1);

        // Valid timeOffsetText triggers async getCapabilities off caller thread
        vm.timeOffsetTextProperty().set("-1.5");
        Thread caller = Thread.currentThread();
        vm.addToQueue();

        assertTrue(capEntered.await(5, TimeUnit.SECONDS));
        assertNotSame(caller, capThread.get(), "getCapabilities must execute off caller thread");
        capRelease.countDown();

        awaitCondition(() -> queue.addedJobs.size() == 1);
    }
}
