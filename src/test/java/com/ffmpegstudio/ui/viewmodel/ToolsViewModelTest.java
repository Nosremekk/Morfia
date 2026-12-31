package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.TrimOperation;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ToolsViewModel Unit Tests")
class ToolsViewModelTest {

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

    @ParameterizedTest
    @CsvSource({
            "5, 5000",
            "01:30, 90000",
            "01:02:03.500, 3723500"
    })
    @DisplayName("Should parse valid timestamps strictly")
    void shouldParseValidTimestamps(String input, long expectedMillis) {
        Optional<Duration> parsed = ToolsViewModel.tryParseTimestamp(input);
        assertTrue(parsed.isPresent());
        assertEquals(expectedMillis, parsed.get().toMillis());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "-5", "00:65", "00:00:60", "abc", "1:2:3:4", "+10"})
    @DisplayName("Should reject invalid timestamps without silent fallback")
    void shouldRejectInvalidTimestamps(String badInput) {
        assertTrue(ToolsViewModel.tryParseTimestamp(badInput).isEmpty());
    }

    @Test
    @DisplayName("Should preserve non-MP4 extension for fast trim and use .mp4 for accurate re-encode trim")
    void shouldPreserveNonMp4ExtensionForFastTrim() throws Exception {
        Path mkvInput = Files.writeString(tempDir.resolve("movie.mkv"), "mkv");
        FakeQueueUseCase queue = new FakeQueueUseCase();

        ToolsViewModel vm = new ToolsViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(30), true, 0)),
                failingTranscodeUseCase("unused"),
                queue,
                settingsUseCase(tempDir),
                capabilitiesUseCase(fullCapabilities())
        );

        vm.loadMedia(mkvInput);
        awaitCondition(() -> vm.currentMediaFileProperty().get() != null && vm.hasAudioTracksProperty().get());

        vm.trimStartTimeProperty().set("00:00:02");
        vm.trimEndTimeProperty().set("00:00:08");
        vm.trimAccurateReencodeProperty().set(false);
        vm.addTrimToQueue();

        awaitCondition(() -> queue.addedJobs.size() == 1);
        ProcessingJob fastJob = queue.addedJobs.get(0);
        assertInstanceOf(TrimOperation.class, fastJob.getOperation());
        assertEquals("movie_trim.mkv", fastJob.getTargetOutputPath().getFileName().toString());

        // Accurate re-encode -> .mp4
        vm.trimAccurateReencodeProperty().set(true);
        vm.addTrimToQueue();

        awaitCondition(() -> queue.addedJobs.size() == 2);
        assertEquals("movie_trim.mp4", queue.addedJobs.get(1).getTargetOutputPath().getFileName().toString());
    }

    @Test
    @DisplayName("Should block audio operations when hasAudioTracks is false and reject invalid timestamps")
    void shouldBlockAudioOpsWhenNoAudioTracksAndRejectInvalidTimestamps() throws Exception {
        Path videoOnly = Files.writeString(tempDir.resolve("silent.mp4"), "video");
        FakeQueueUseCase queue = new FakeQueueUseCase();

        ToolsViewModel vm = new ToolsViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(20), false, 0)),
                failingTranscodeUseCase("should not run"),
                queue,
                settingsUseCase(tempDir),
                capabilitiesUseCase(fullCapabilities())
        );

        vm.loadMedia(videoOnly);
        awaitCondition(() -> vm.currentMediaFileProperty().get() != null && !vm.getAudioTracksList().isEmpty());

        assertFalse(vm.hasAudioTracksProperty().get());
        assertNull(vm.selectedAudioTrackIndexProperty().get());

        vm.executeAudioOperation();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("faixas de áudio"));

        vm.addAudioToQueue();
        assertTrue(queue.addedJobs.isEmpty());

        // Invalid trim timestamp must abort cleanly
        vm.trimStartTimeProperty().set("00:99:00");
        vm.updateTrimDuration();
        assertEquals("Timestamp inválido", vm.trimDurationTextProperty().get());

        vm.executeTrimOperation();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("inválido"));

        vm.addTrimToQueue();
        assertTrue(queue.addedJobs.isEmpty());
    }

    @Test
    @DisplayName("Should block overwrite when generated output equals input and fetch capabilities off caller thread")
    void shouldBlockOverwriteAndFetchCapabilitiesOffCallerThread() throws Exception {
        Path gifInput = Files.writeString(tempDir.resolve("clip.gif"), "gif");
        Path mp4Input = Files.writeString(tempDir.resolve("clip.mp4"), "mp4");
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

        ToolsViewModel vm = new ToolsViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(10), true, 0)),
                failingTranscodeUseCase("unused"),
                queue,
                settingsUseCase(tempDir),
                blockingCaps
        );

        // Overwrite protection: .gif input -> generateOutputPath(input, ".gif") == input!
        vm.loadMedia(gifInput);
        awaitCondition(() -> vm.currentMediaFileProperty().get() != null);
        vm.executeGifOperation();
        assertFalse(vm.isProcessingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("sobrescreveria"));

        vm.addGifToQueue();
        assertTrue(queue.addedJobs.isEmpty());

        // Async getCapabilities off caller thread during addTrimToQueue
        vm.loadMedia(mp4Input);
        awaitCondition(() -> mp4Input.equals(vm.sourceFilePathProperty().get()) && vm.currentMediaFileProperty().get().path().equals(mp4Input));

        Thread caller = Thread.currentThread();
        vm.addTrimToQueue();
        assertTrue(capEntered.await(5, TimeUnit.SECONDS));
        assertNotSame(caller, capThread.get(), "capabilitiesUseCase.getCapabilities must run off caller thread");
        capRelease.countDown();
        awaitCondition(() -> queue.addedJobs.size() == 1);
    }
}
