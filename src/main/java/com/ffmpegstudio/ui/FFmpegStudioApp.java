package com.ffmpegstudio.ui;

import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.controller.MainLayoutController;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.I18n;
import com.ffmpegstudio.ui.util.UiPreferences;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class FFmpegStudioApp extends Application {
    private static final Logger logger = LoggerFactory.getLogger(FFmpegStudioApp.class);

    public static final String APP_NAME = com.ffmpegstudio.domain.model.AppIdentity.DISPLAY_NAME;
    public static final String APP_VERSION = com.ffmpegstudio.domain.model.AppIdentity.VERSION;

    private static final String BASE_CSS = "/com/ffmpegstudio/css/base.css";
    private static final String DARK_THEME_CSS = "/com/ffmpegstudio/css/dark-theme.css";
    private static final String LIGHT_THEME_CSS = "/com/ffmpegstudio/css/light-theme.css";

    private static volatile List<String> activeStylesheets = resolveStylesheets("DARK");

    @Override
    public void start(Stage primaryStage) {
        logger.info("Starting {} v{}", APP_NAME, APP_VERSION);
        try {
            AppContext context = AppContext.getInstance();
            AppSettings settings = context.getSettingsService().getSettings();
            I18n.setLocale(settings.language());

            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/com/ffmpegstudio/views/main-layout.fxml"),
                    I18n.getBundle()
            );
            Parent root = loader.load();
            MainLayoutController mainController = loader.getController();

            double initialWidth = Math.max(960, UiPreferences.getWindowWidth(1200));
            double initialHeight = Math.max(620, UiPreferences.getWindowHeight(740));
            Scene scene = new Scene(root, initialWidth, initialHeight);
            applyTheme(scene, settings.theme());
            mainController.registerShortcuts(scene);

            primaryStage.setTitle(com.ffmpegstudio.domain.model.AppIdentity.windowTitle());
            try (var iconStream = getClass().getResourceAsStream("/com/ffmpegstudio/icons/morfia-128.png")) {
                if (iconStream != null) {
                    primaryStage.getIcons().add(new javafx.scene.image.Image(iconStream));
                }
            } catch (Exception ignored) {
            }
            primaryStage.setMinWidth(960);
            primaryStage.setMinHeight(620);
            primaryStage.setScene(scene);
            if (UiPreferences.isWindowMaximized()) {
                primaryStage.setMaximized(true);
            }

            primaryStage.setOnCloseRequest(event -> {
                int activeOperations = context.getTotalActiveOperationsCount();
                if (activeOperations > 0) {
                    event.consume();
                    boolean confirmExit = UiComponents.confirmAction(
                            I18n.get("shutdown.title"),
                            I18n.format("shutdown.header", activeOperations),
                            I18n.get("shutdown.content")
                    );
                    if (confirmExit) {
                        saveWindowBounds(primaryStage);
                        context.shutdown();
                        AsyncHelper.shutdown();
                        Platform.exit();
                    }
                } else {
                    saveWindowBounds(primaryStage);
                    context.shutdown();
                }
            });

            primaryStage.show();
            logger.info("Application window initialized successfully");
        } catch (IOException e) {
            logger.error("Failed to start application", e);
            throw new RuntimeException("Application startup failed", e);
        }
    }

    public static void applyTheme(Scene scene, String theme) {
        List<String> stylesheets = resolveStylesheets(theme);
        activeStylesheets = stylesheets;
        if (scene == null) return;
        scene.getStylesheets().setAll(stylesheets);
    }

    public static List<String> getActiveStylesheets() {
        return activeStylesheets;
    }

    public static void applyActiveTheme(DialogPane pane) {
        if (pane == null) return;
        pane.getStylesheets().setAll(activeStylesheets);
    }

    private static List<String> resolveStylesheets(String theme) {
        List<String> sheets = new ArrayList<>(2);
        var baseUrl = FFmpegStudioApp.class.getResource(BASE_CSS);
        if (baseUrl != null) {
            sheets.add(baseUrl.toExternalForm());
        }
        String themePath = "LIGHT".equalsIgnoreCase(theme) ? LIGHT_THEME_CSS : DARK_THEME_CSS;
        var themeUrl = FFmpegStudioApp.class.getResource(themePath);
        if (themeUrl != null) {
            sheets.add(themeUrl.toExternalForm());
        }
        return List.copyOf(sheets);
    }

    private static void saveWindowBounds(Stage stage) {
        if (stage == null) return;
        UiPreferences.saveWindowBounds(stage.getWidth(), stage.getHeight(), stage.isMaximized());
    }

    @Override
    public void stop() {
        logger.info("Shutting down {}...", APP_NAME);
        AppContext.getInstance().shutdown();
        AsyncHelper.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
