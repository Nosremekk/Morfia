package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MainViewModel Unit Tests")
class MainViewModelTest {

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
    @DisplayName("Should start with systemReady=false and transition false -> true -> false on refreshStatus()")
    void shouldTransitionSystemReadyState() throws Exception {
        AtomicBoolean ffmpegPresent = new AtomicBoolean(false);
        AtomicBoolean ffprobePresent = new AtomicBoolean(false);

        DetectCapabilitiesUseCase dynamicCaps = new DetectCapabilitiesUseCase() {
            @Override
            public ExecutableInfo checkFFmpeg(String path) {
                return ffmpegPresent.get()
                        ? ExecutableInfo.available("FFmpeg", path, "8.1.3", "ok")
                        : ExecutableInfo.unavailable("FFmpeg", path, "not found");
            }

            @Override
            public ExecutableInfo checkFFprobe(String path) {
                return ffprobePresent.get()
                        ? ExecutableInfo.available("FFprobe", path, "8.1.3", "ok")
                        : ExecutableInfo.unavailable("FFprobe", path, "not found");
            }

            @Override
            public FFmpegCapabilities getCapabilities(String ffmpegPath) {
                return fullCapabilities();
            }
        };

        MainViewModel vm = new MainViewModel(dynamicCaps, settingsUseCase(tempDir));

        // Initial state
        assertFalse(vm.systemReadyProperty().get());
        assertEquals("", vm.ffmpegVersionProperty().get());

        // Refresh while FFmpeg missing -> stays false
        vm.refreshStatus();
        awaitCondition(() -> vm.statusMessageProperty().get().contains("not detected"));
        assertFalse(vm.systemReadyProperty().get());
        assertEquals("", vm.ffmpegVersionProperty().get());

        // FFmpeg available (without FFprobe) -> transitions to true
        ffmpegPresent.set(true);
        vm.refreshStatus();
        awaitCondition(() -> vm.systemReadyProperty().get()
                && vm.statusMessageProperty().get().contains("FFprobe missing"));
        assertEquals("v8.1.3", vm.ffmpegVersionProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("FFprobe missing"));

        // Both available -> stays true with full ready message
        ffprobePresent.set(true);
        vm.refreshStatus();
        awaitCondition(() -> vm.systemReadyProperty().get()
                && vm.statusMessageProperty().get().contains("FFprobe ready"));
        assertTrue(vm.systemReadyProperty().get());

        // FFmpeg disappears -> transitions back to false
        ffmpegPresent.set(false);
        vm.refreshStatus();
        awaitCondition(() -> !vm.systemReadyProperty().get()
                && vm.statusMessageProperty().get().contains("not detected"));
        assertEquals("", vm.ffmpegVersionProperty().get());
    }
}
