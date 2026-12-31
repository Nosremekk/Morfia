package com.ffmpegstudio.ui;

import com.ffmpegstudio.domain.model.CodecInfo;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.ui.controller.MainLayoutController;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.I18n;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JavaFX FXML Loading Verification Tests")
class FxmlLoadingTest {

    private static boolean fxAvailable = false;
    private static volatile boolean shouldLoadFxmlViewExecuted = false;
    private static final AtomicInteger allViewsDetectorInvocations = new AtomicInteger(0);
    private static final AtomicBoolean allViewsCalledOnFxThread = new AtomicBoolean(false);
    private static final CountDownLatch allViewsDetectorLatch = new CountDownLatch(1);
    private static long realSettingsMtimeBefore = -1L;

    @TempDir
    Path tempConfigDir;

    private AppContext activeContext;

    @BeforeAll
    static void initJavaFx() {
        Path realSettings = Path.of(System.getProperty("user.home", "."), ".config", "morfia", "settings.json");
        if (Files.exists(realSettings)) {
            realSettingsMtimeBefore = realSettings.toFile().lastModified();
        }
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

    @BeforeEach
    void setUpIsolatedContext() {
        CapabilityDetectorPort spyDetector = createRecordingDetector(true, allViewsDetectorInvocations, allViewsCalledOnFxThread, allViewsDetectorLatch);
        activeContext = AppContext.createIsolated(tempConfigDir, spyDetector);
        AppContext.setInstance(activeContext);
    }

    @AfterEach
    void tearDownIsolatedContext() throws Exception {
        if (fxAvailable) {
            CountDownLatch fxFlush = new CountDownLatch(1);
            Platform.runLater(fxFlush::countDown);
            fxFlush.await(5, TimeUnit.SECONDS);
        }
        if (activeContext != null) {
            activeContext.shutdown();
            activeContext = null;
        }
        AppContext.setInstance(null);
        AsyncHelper.setUiDispatcherForTest(null);
    }

    @AfterAll
    static void verifyRealUserConfigUntouched() throws Exception {
        if (fxAvailable && shouldLoadFxmlViewExecuted) {
            assertTrue(allViewsDetectorLatch.await(5, TimeUnit.SECONDS),
                    "Spy detector must have been invoked across the 14 FXML views");
            assertTrue(allViewsDetectorInvocations.get() > 0, "Detector invocations across FXML views must be > 0");
            assertFalse(allViewsCalledOnFxThread.get(), "No FXML view may call capability detector on FX Application Thread");
        }
        AppContext.setInstance(null);
        AsyncHelper.setUiDispatcherForTest(null);
        if (realSettingsMtimeBefore >= 0) {
            Path realSettings = Path.of(System.getProperty("user.home", "."), ".config", "morfia", "settings.json");
            assertEquals(realSettingsMtimeBefore, realSettings.toFile().lastModified(),
                    "Real ~/.config/morfia/settings.json must never be modified by FxmlLoadingTest");
        }
    }

    private static CapabilityDetectorPort createRecordingDetector(
            boolean available,
            AtomicInteger invocations,
            AtomicBoolean calledOnFxThread,
            CountDownLatch latch
    ) {
        FFmpegCapabilities caps = available
                ? new FFmpegCapabilities(
                        "8.1.3",
                        List.of(),
                        List.of(
                                new CodecInfo("libx264", "H.264", CodecInfo.CodecType.VIDEO, true, false),
                                new CodecInfo("aac", "AAC", CodecInfo.CodecType.AUDIO, true, false)
                        ),
                        List.of(),
                        List.of("scale"),
                        List.of("mp4", "mkv")
                )
                : FFmpegCapabilities.empty();

        return new CapabilityDetectorPort() {
            @Override
            public ExecutableInfo checkExecutable(String executablePath, String name, String versionFlag) {
                if (Platform.isFxApplicationThread()) {
                    calledOnFxThread.set(true);
                }
                invocations.incrementAndGet();
                if (latch != null) latch.countDown();
                return available
                        ? ExecutableInfo.available(name, executablePath, "8.1.3", "mocked")
                        : ExecutableInfo.unavailable(name, executablePath, "NOT_FOUND");
            }

            @Override
            public FFmpegCapabilities detectCapabilities(String ffmpegPath) {
                if (Platform.isFxApplicationThread()) {
                    calledOnFxThread.set(true);
                }
                invocations.incrementAndGet();
                if (latch != null) latch.countDown();
                return caps;
            }
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/com/ffmpegstudio/views/dashboard.fxml",
            "/com/ffmpegstudio/views/workspace.fxml",
            "/com/ffmpegstudio/views/converter.fxml",
            "/com/ffmpegstudio/views/compression.fxml",
            "/com/ffmpegstudio/views/tools.fxml",
            "/com/ffmpegstudio/views/concat.fxml",
            "/com/ffmpegstudio/views/subtitles.fxml",
            "/com/ffmpegstudio/views/filters.fxml",
            "/com/ffmpegstudio/views/streams-metadata.fxml",
            "/com/ffmpegstudio/views/queue.fxml",
            "/com/ffmpegstudio/views/history.fxml",
            "/com/ffmpegstudio/views/settings.fxml",
            "/com/ffmpegstudio/views/setup-wizard.fxml",
            "/com/ffmpegstudio/views/main-layout.fxml"
    })
    @DisplayName("Should load FXML view without errors using isolated AppContext")
    void shouldLoadFxmlView(String fxmlPath) throws Exception {
        Assumptions.assumeTrue(fxAvailable, "JavaFX graphical toolkit not available; skipping FXML load test");
        if (fxmlPath.endsWith("dashboard.fxml") || fxmlPath.endsWith("settings.fxml") || fxmlPath.endsWith("main-layout.fxml")) {
            shouldLoadFxmlViewExecuted = true;
        }

        AtomicReference<Throwable> error = new AtomicReference<>();
        AtomicReference<Parent> loaded = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                URL url = getClass().getResource(fxmlPath);
                assertNotNull(url, "Missing FXML resource: " + fxmlPath);
                FXMLLoader loader = new FXMLLoader(url, I18n.getBundle());
                loaded.set(loader.load());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(10, TimeUnit.SECONDS), "Timed out loading " + fxmlPath);
        if (error.get() != null) {
            fail("Failed to load " + fxmlPath + ": " + error.get().getMessage(), error.get());
        }
        assertNotNull(loaded.get());
        assertTrue(Files.exists(tempConfigDir.resolve("settings.json")),
                "Isolated settings.json must be created inside @TempDir");
    }

    @Test
    @DisplayName("Should execute capability checks off FX thread, isolate config, disable tool nav when FFmpeg missing, and wrap sidebar in ScrollPane for 960x620")
    void shouldVerifyAsyncOffFxThreadDisabledNavWhenUnavailableAndScrollableSidebar() throws Exception {
        Assumptions.assumeTrue(fxAvailable, "JavaFX graphical toolkit not available; skipping FXML layout verification");

        // 1. Verify async capability checks ran off the FX Application Thread with available spyDetector
        AtomicInteger localInvocations = new AtomicInteger(0);
        AtomicBoolean localCalledOnFxThread = new AtomicBoolean(false);
        CountDownLatch localCheckLatch = new CountDownLatch(1);

        activeContext.shutdown();
        activeContext = AppContext.createIsolated(
                tempConfigDir.resolve("available-check"),
                createRecordingDetector(true, localInvocations, localCalledOnFxThread, localCheckLatch)
        );
        AppContext.setInstance(activeContext);

        AtomicReference<Parent> mainRootRef = new AtomicReference<>();
        AtomicReference<FXMLLoader> mainLoaderRef = new AtomicReference<>();
        AtomicReference<Throwable> loadErr = new AtomicReference<>();
        CountDownLatch loadLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/ffmpegstudio/views/main-layout.fxml"),
                        I18n.getBundle()
                );
                Parent root = loader.load();
                mainLoaderRef.set(loader);
                mainRootRef.set(root);

                // Verify ScrollPane wrapping nav buttons and layout inside 960x620
                Scene scene = new Scene(root, 960, 620);
                root.applyCss();
                root.layout();

                Node scrollNode = root.lookup(".sidebar-scroll");
                assertInstanceOf(ScrollPane.class, scrollNode, "main-layout.fxml must wrap nav buttons in .sidebar-scroll ScrollPane");
                ScrollPane scrollPane = (ScrollPane) scrollNode;
                assertEquals(0.0, scrollPane.getMinHeight(), 0.01, "ScrollPane must have minHeight=0 so footer stays visible at 620px");
                assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, scrollPane.getVbarPolicy());
                assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scrollPane.getHbarPolicy());

                Node footer = root.lookup(".status-footer");
                assertNotNull(footer);
                double footerBottom = footer.localToScene(footer.getBoundsInLocal()).getMaxY();
                assertTrue(footerBottom <= 620.5,
                        "Status footer must not clip below 620px height (footerBottom=" + footerBottom + ")");
            } catch (Throwable t) {
                loadErr.set(t);
            } finally {
                loadLatch.countDown();
            }
        });

        assertTrue(loadLatch.await(10, TimeUnit.SECONDS));
        if (loadErr.get() != null) {
            fail("Failed main-layout.fxml verification", loadErr.get());
        }
        assertTrue(localCheckLatch.await(5, TimeUnit.SECONDS), "Spy detector must be invoked in background");
        assertTrue(localInvocations.get() > 0, "Detector invocations must be > 0 (never vacuous)");
        assertFalse(localCalledOnFxThread.get(), "Capability checks must NEVER run on JavaFX Application Thread");
        assertTrue(Files.exists(tempConfigDir.resolve("available-check").resolve("settings.json")));

        // 2. Verify MainLayoutController disables FFmpeg-dependent nav buttons when FFmpeg is unavailable
        CountDownLatch fxFlushBeforeUnavailable = new CountDownLatch(1);
        Platform.runLater(fxFlushBeforeUnavailable::countDown);
        assertTrue(fxFlushBeforeUnavailable.await(5, TimeUnit.SECONDS));

        AtomicInteger unavailInvocations = new AtomicInteger(0);
        AtomicBoolean unavailCalledOnFxThread = new AtomicBoolean(false);
        CountDownLatch unavailCheckLatch = new CountDownLatch(2);

        activeContext.shutdown();
        activeContext = AppContext.createIsolated(
                tempConfigDir.resolve("unavailable-check"),
                createRecordingDetector(false, unavailInvocations, unavailCalledOnFxThread, unavailCheckLatch)
        );
        AppContext.setInstance(activeContext);

        AtomicReference<FXMLLoader> unavailLoaderRef = new AtomicReference<>();
        AtomicReference<Throwable> unavailErr = new AtomicReference<>();
        CountDownLatch unavailLoadLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/ffmpegstudio/views/main-layout.fxml"),
                        I18n.getBundle()
                );
                loader.load();
                unavailLoaderRef.set(loader);
            } catch (Throwable t) {
                unavailErr.set(t);
            } finally {
                unavailLoadLatch.countDown();
            }
        });

        assertTrue(unavailLoadLatch.await(10, TimeUnit.SECONDS));
        if (unavailErr.get() != null) {
            fail("Failed loading main-layout.fxml with unavailable FFmpeg", unavailErr.get());
        }
        assertTrue(unavailCheckLatch.await(5, TimeUnit.SECONDS));
        assertTrue(unavailInvocations.get() > 0 && !unavailCalledOnFxThread.get());

        // Flush pending Platform.runLater callbacks from MainViewModel.refreshStatus()
        CountDownLatch fxFlush = new CountDownLatch(1);
        Platform.runLater(fxFlush::countDown);
        assertTrue(fxFlush.await(5, TimeUnit.SECONDS));

        AtomicReference<Throwable> assertErr = new AtomicReference<>();
        CountDownLatch assertLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = unavailLoaderRef.get();
                MainLayoutController controller = loader.getController();
                assertFalse(controller.isEngineReady(), "Engine must not be ready when FFmpeg is NOT_FOUND");

                var ns = loader.getNamespace();
                for (String disabledId : List.of(
                        "btnNavConverter", "btnNavCompression", "btnNavTools",
                        "btnNavFilters", "btnNavConcat", "btnNavSubtitles", "btnNavStreams")) {
                    Button btn = (Button) ns.get(disabledId);
                    assertNotNull(btn, "Missing nav button: " + disabledId);
                    assertTrue(btn.isDisabled(), disabledId + " must be disabled when FFmpeg is unavailable");
                }
                for (String enabledId : List.of(
                        "btnNavDashboard", "btnNavWorkspace", "btnNavQueue",
                        "btnNavHistory", "btnNavSettings", "btnNavSetupWizard")) {
                    Button btn = (Button) ns.get(enabledId);
                    assertNotNull(btn, "Missing nav button: " + enabledId);
                    assertFalse(btn.isDisabled(), enabledId + " must remain enabled when FFmpeg is unavailable");
                }
            } catch (Throwable t) {
                assertErr.set(t);
            } finally {
                assertLatch.countDown();
            }
        });
        assertTrue(assertLatch.await(5, TimeUnit.SECONDS));
        if (assertErr.get() != null) {
            fail("Unavailable-FFmpeg nav state assertion failed", assertErr.get());
        }
    }

    @Test
    @DisplayName("Should load all 14 FXML views without errors or missing keys in English locale")
    void shouldLoadAllFxmlViewsInEnglishLocale() throws Exception {
        Assumptions.assumeTrue(fxAvailable, "JavaFX graphical toolkit not available; skipping English FXML load test");

        List<String> allFxmls = List.of(
                "/com/ffmpegstudio/views/dashboard.fxml",
                "/com/ffmpegstudio/views/workspace.fxml",
                "/com/ffmpegstudio/views/converter.fxml",
                "/com/ffmpegstudio/views/compression.fxml",
                "/com/ffmpegstudio/views/tools.fxml",
                "/com/ffmpegstudio/views/concat.fxml",
                "/com/ffmpegstudio/views/subtitles.fxml",
                "/com/ffmpegstudio/views/filters.fxml",
                "/com/ffmpegstudio/views/streams-metadata.fxml",
                "/com/ffmpegstudio/views/queue.fxml",
                "/com/ffmpegstudio/views/history.fxml",
                "/com/ffmpegstudio/views/settings.fxml",
                "/com/ffmpegstudio/views/setup-wizard.fxml",
                "/com/ffmpegstudio/views/main-layout.fxml"
        );

        I18n.setLocale("en");
        try {
            for (String fxmlPath : allFxmls) {
                AtomicReference<Throwable> error = new AtomicReference<>();
                AtomicReference<Parent> loaded = new AtomicReference<>();
                CountDownLatch latch = new CountDownLatch(1);

                Platform.runLater(() -> {
                    try {
                        URL url = getClass().getResource(fxmlPath);
                        assertNotNull(url, "Missing FXML resource: " + fxmlPath);
                        FXMLLoader loader = new FXMLLoader(url, I18n.getBundle());
                        loaded.set(loader.load());
                    } catch (Throwable t) {
                        error.set(t);
                    } finally {
                        latch.countDown();
                    }
                });

                assertTrue(latch.await(10, TimeUnit.SECONDS), "Timed out loading (en) " + fxmlPath);
                if (error.get() != null) {
                    fail("Failed to load (en) " + fxmlPath + ": " + error.get().getMessage(), error.get());
                }
                assertNotNull(loaded.get(), "Loaded root was null for (en) " + fxmlPath);
            }
        } finally {
            I18n.setLocale("pt_BR");
        }
    }
}
