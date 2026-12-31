package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.domain.model.ConcatOperation;
import com.ffmpegstudio.domain.model.ContainerFormat;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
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
import java.util.concurrent.atomic.AtomicReference;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ConcatViewModel Unit Tests")
class ConcatViewModelTest {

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
    @DisplayName("Should preserve clip selection order in addFiles, update outputPath extension on container change, and compute total duration with async revalidate")
    void shouldPreserveClipOrderUpdateExtensionAndRevalidateAsync() throws Exception {
        Path c1 = Files.writeString(tempDir.resolve("clip_a.mp4"), "a");
        Path c2 = Files.writeString(tempDir.resolve("clip_b.mp4"), "b");
        Path c3 = Files.writeString(tempDir.resolve("clip_c.mp4"), "c");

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

        ConcatViewModel vm = new ConcatViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(5), true, 0)),
                failingTranscodeUseCase("unused"),
                new FakeQueueUseCase(),
                settingsUseCase(tempDir),
                blockingCaps
        );

        Thread caller = Thread.currentThread();
        vm.addFiles(List.of(c1, c2, c3));

        awaitCondition(() -> vm.getClips().size() == 3 && "00:00:15".equals(vm.totalDurationTextProperty().get()));
        assertEquals(List.of(c1, c2, c3),
                vm.getClips().stream().map(m -> m.path()).toList(),
                "addFiles must preserve exact selection order");

        // Total duration sums all 3 clips (3 * 5s = 15s -> 00:00:15)
        assertEquals("00:00:15", vm.totalDurationTextProperty().get());
        ConcatOperation op = vm.buildOperation();
        assertEquals(Duration.ofSeconds(15), op.totalDuration());

        // Async revalidate ran off caller thread
        assertTrue(capEntered.await(5, TimeUnit.SECONDS));
        assertNotSame(caller, capThread.get(), "revalidate() must call getCapabilities off caller thread");
        capRelease.countDown();

        awaitCondition(() -> vm.isCompatibleProperty().get());

        // targetContainer change updates populated outputPath extension
        assertTrue(vm.outputPathProperty().get().endsWith(".mp4"));
        vm.targetContainerProperty().set(ContainerFormat.MKV);
        assertTrue(vm.outputPathProperty().get().endsWith(".mkv"),
                "Expected .mkv extension, got: " + vm.outputPathProperty().get());
        vm.targetContainerProperty().set(ContainerFormat.WEBM);
        assertTrue(vm.outputPathProperty().get().endsWith(".webm"),
                "Expected .webm extension, got: " + vm.outputPathProperty().get());
    }
}
