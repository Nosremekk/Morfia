package com.ffmpegstudio.ui;

import com.ffmpegstudio.domain.model.CodecInfo;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.ui.controller.CompressionController;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.I18n;
import com.ffmpegstudio.ui.viewmodel.CompressionViewModel;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("UI Controller Regression Tests for Confirmed Defects")
class UiRegressionBugsTest {

    private static boolean fxAvailable = false;

    @TempDir
    Path tempDir;

    private AppContext isolatedContext;

    @BeforeAll
    static void initFx() {
        try {
            CountDownLatch latch = new CountDownLatch(1);
            try {
                Platform.startup(latch::countDown);
            } catch (IllegalStateException alreadyStarted) {
                latch.countDown();
            }
            fxAvailable = latch.await(5, TimeUnit.SECONDS);
        } catch (Throwable t) {
            fxAvailable = false;
        }
    }

    @AfterEach
    void tearDown() {
        if (isolatedContext != null) {
            isolatedContext.shutdown();
            isolatedContext = null;
        }
        AppContext.setInstance(null);
        AsyncHelper.setUiDispatcherForTest(null);
    }

    private static CapabilityDetectorPort availableDetector() {
        FFmpegCapabilities caps = new FFmpegCapabilities(
                "8.1.3",
                List.of(),
                List.of(
                        new CodecInfo("libx264", "H.264", CodecInfo.CodecType.VIDEO, true, false),
                        new CodecInfo("aac", "AAC", CodecInfo.CodecType.AUDIO, true, false)
                ),
                List.of(),
                List.of("scale"),
                List.of("mp4", "mkv")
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

    @Test
    @DisplayName("Dashboard banner subtitle must display detected FFmpeg version rather than stale 'Detecting...' text")
    void shouldDisplayDetectedVersionInDashboardBannerSubtitle() throws Exception {
        Assumptions.assumeTrue(fxAvailable, "JavaFX toolkit unavailable");
        isolatedContext = AppContext.createIsolated(tempDir.resolve("dash-cfg"), availableDetector());
        AppContext.setInstance(isolatedContext);

        AtomicReference<FXMLLoader> loaderRef = new AtomicReference<>();
        CountDownLatch loadLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/ffmpegstudio/views/dashboard.fxml"),
                        I18n.getBundle()
                );
                loader.load();
                loaderRef.set(loader);
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                loadLatch.countDown();
            }
        });
        assertTrue(loadLatch.await(5, TimeUnit.SECONDS));

        long deadline = System.currentTimeMillis() + 5000;
        AtomicReference<String> subtitleRef = new AtomicReference<>("");
        AtomicReference<String> titleRef = new AtomicReference<>("");
        while (System.currentTimeMillis() < deadline) {
            CountDownLatch checkLatch = new CountDownLatch(1);
            Platform.runLater(() -> {
                Label lblSub = (Label) loaderRef.get().getNamespace().get("lblBannerSubtitle");
                Label lblTitle = (Label) loaderRef.get().getNamespace().get("lblBannerTitle");
                subtitleRef.set(lblSub.getText());
                titleRef.set(lblTitle.getText());
                checkLatch.countDown();
            });
            checkLatch.await(2, TimeUnit.SECONDS);
            if ("FFmpeg Engine Ready".equals(titleRef.get())) {
                break;
            }
            Thread.sleep(20);
        }

        assertEquals("FFmpeg Engine Ready", titleRef.get());
        assertTrue(subtitleRef.get().contains("FFmpeg 8.1.3"),
                "Expected banner subtitle to contain FFmpeg version, got: '" + subtitleRef.get() + "'");
    }

    @Test
    @DisplayName("CompressionController must clear outputFilePathProperty when txtOutputPath is cleared")
    void shouldClearCompressionOutputFilePathWhenTextFieldIsCleared() throws Exception {
        Assumptions.assumeTrue(fxAvailable, "JavaFX toolkit unavailable");
        isolatedContext = AppContext.createIsolated(tempDir.resolve("comp-cfg"), availableDetector());
        AppContext.setInstance(isolatedContext);

        AtomicReference<FXMLLoader> loaderRef = new AtomicReference<>();
        CountDownLatch loadLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/ffmpegstudio/views/compression.fxml"),
                        I18n.getBundle()
                );
                loader.load();
                loaderRef.set(loader);
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                loadLatch.countDown();
            }
        });
        assertTrue(loadLatch.await(5, TimeUnit.SECONDS));

        CountDownLatch verifyLatch = new CountDownLatch(1);
        AtomicReference<Path> vmOutAfterClear = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = loaderRef.get();
                CompressionController controller = loader.getController();
                var f = CompressionController.class.getDeclaredField("viewModel");
                f.setAccessible(true);
                CompressionViewModel vm = (CompressionViewModel) f.get(controller);

                TextField txtOut = (TextField) loader.getNamespace().get("txtOutputPath");
                txtOut.setText(tempDir.resolve("valid_out.mp4").toString());
                assertNotNull(vm.outputFilePathProperty().get());

                txtOut.setText("   ");
                vmOutAfterClear.set(vm.outputFilePathProperty().get());
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                verifyLatch.countDown();
            }
        });
        assertTrue(verifyLatch.await(5, TimeUnit.SECONDS));
        assertNull(vmOutAfterClear.get(),
                "Clearing txtOutputPath in CompressionController must clear outputFilePathProperty, but kept: " + vmOutAfterClear.get());
    }
}
