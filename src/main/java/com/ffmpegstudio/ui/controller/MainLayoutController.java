package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.util.I18n;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.MainViewModel;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Locale;

public class MainLayoutController {
    private static final Logger logger = LoggerFactory.getLogger(MainLayoutController.class);

    @FXML private Button btnNavDashboard;
    @FXML private Button btnNavWorkspace;
    @FXML private Button btnNavConverter;
    @FXML private Button btnNavCompression;
    @FXML private Button btnNavTools;
    @FXML private Button btnNavConcat;
    @FXML private Button btnNavSubtitles;
    @FXML private Button btnNavFilters;
    @FXML private Button btnNavStreams;
    @FXML private Button btnNavQueue;
    @FXML private Button btnNavHistory;
    @FXML private Button btnNavSettings;
    @FXML private Button btnNavSetupWizard;
    @FXML private StackPane contentArea;
    @FXML private Circle statusDot;
    @FXML private Label lblStatusText;
    @FXML private Label lblVersionBadge;
    @FXML private HBox brandBox;
    @FXML private VBox statusFooter;

    private Tooltip statusFooterTooltip;
    private String queueBaseLabel = "Fila";

    private MainViewModel viewModel;
    private Parent dashboardView;
    private Parent workspaceView;
    private Parent converterView;
    private Parent compressionView;
    private Parent toolsView;
    private Parent concatView;
    private Parent subtitlesView;
    private Parent filtersView;
    private Parent streamsView;
    private Parent queueView;
    private Parent historyView;
    private Parent settingsView;
    private Parent setupWizardView;
    private DashboardController dashboardController;
    private WorkspaceController workspaceController;
    private ConverterController converterController;
    private CompressionController compressionController;
    private ToolsController toolsController;
    private ConcatController concatController;
    private SubtitlesController subtitlesController;
    private FiltersController filtersController;
    private StreamsMetadataController streamsController;
    private QueueController queueController;
    private HistoryController historyController;
    private SettingsController settingsController;
    private SetupWizardController setupWizardController;

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new MainViewModel(context.getCapabilitiesService(), context.getSettingsService());

        // Bindings
        lblStatusText.textProperty().bind(viewModel.statusMessageProperty());
        lblVersionBadge.textProperty().bind(viewModel.ffmpegVersionProperty());
        lblVersionBadge.visibleProperty().bind(viewModel.ffmpegVersionProperty().isNotEmpty());
        lblVersionBadge.managedProperty().bind(viewModel.ffmpegVersionProperty().isNotEmpty());

        viewModel.systemReadyProperty().addListener((obs, oldVal, ready) ->
                applySystemReadyState(Boolean.TRUE.equals(ready)));
        applySystemReadyState(viewModel.systemReadyProperty().get());

        // Set up brand logo, icons, status footer tooltip and queue counter
        setupBrandLogo();
        setupNavIcons();
        setupStatusFooterTooltip();
        applyLocalizedLabels();
        setupQueueBadgeListener(context.getQueueService());

        // Load initial views
        loadViews();

        // Show dashboard by default
        showDashboard();

        // Initial check
        viewModel.refreshStatus();

        // Check interrupted jobs from previous session after UI is ready
        javafx.application.Platform.runLater(this::checkInterruptedJobs);
    }

    public void applyLocalizedLabels() {
        boolean isEnglish = Locale.ENGLISH.getLanguage().equals(I18n.getCurrentLocale().getLanguage());
        if (isEnglish) {
            btnNavDashboard.setText("Home");
            btnNavWorkspace.setText("Library");
            btnNavConverter.setText("Convert");
            btnNavCompression.setText("Reduce Size");
            btnNavTools.setText("Trim, Audio & GIF");
            btnNavConcat.setText("Merge Videos");
            btnNavFilters.setText("Filters & Adjustments");
            btnNavSubtitles.setText("Subtitles");
            btnNavStreams.setText("Tracks & Info");
            queueBaseLabel = "Queue";
            btnNavHistory.setText("History");
            btnNavSettings.setText("Settings");
            if (btnNavSetupWizard != null) {
                btnNavSetupWizard.setText("FFmpeg Assistant");
            }
        } else {
            btnNavDashboard.setText("Início");
            btnNavWorkspace.setText("Biblioteca");
            btnNavConverter.setText("Converter");
            btnNavCompression.setText("Reduzir Tamanho");
            btnNavTools.setText("Cortar, Áudio & GIF");
            btnNavConcat.setText("Juntar Vídeos");
            btnNavFilters.setText("Filtros & Ajustes");
            btnNavSubtitles.setText("Legendas");
            btnNavStreams.setText("Faixas & Informações");
            queueBaseLabel = "Fila";
            btnNavHistory.setText("Histórico");
            btnNavSettings.setText("Configurações");
            if (btnNavSetupWizard != null) {
                btnNavSetupWizard.setText("Assistente FFmpeg");
            }
        }
        updateQueueBadge();
    }

    private void setupStatusFooterTooltip() {
        if (statusFooter == null) return;
        statusFooterTooltip = new Tooltip("Verificando motor FFmpeg...");
        Tooltip.install(statusFooter, statusFooterTooltip);
        updateStatusFooterTooltip(isEngineReady());
    }

    private void updateStatusFooterTooltip(boolean isReady) {
        if (statusFooterTooltip == null) return;
        if (isReady) {
            statusFooterTooltip.setText("Motor FFmpeg pronto. Clique para abrir Configurações.");
        } else {
            statusFooterTooltip.setText("FFmpeg não configurado. Clique para abrir o Assistente FFmpeg.");
        }
    }

    @FXML
    public void onStatusFooterClicked() {
        if (!isEngineReady()) {
            showSetupWizard();
        } else {
            showSettings();
        }
    }

    private void setupQueueBadgeListener(ManageQueueUseCase queueService) {
        if (queueService == null) {
            updateQueueBadge();
            return;
        }
        queueService.addListener(new ManageQueueUseCase.QueueChangeListener() {
            @Override
            public void onQueueChanged() {
                updateQueueBadge();
            }

            @Override
            public void onJobUpdated(ProcessingJob job) {
                updateQueueBadge();
            }
        });
        updateQueueBadge();
    }

    private void updateQueueBadge() {
        if (btnNavQueue == null) return;
        AppContext context = AppContext.getInstance();
        ManageQueueUseCase queueService = context != null ? context.getQueueService() : null;
        long pendingOrActive = 0L;
        if (queueService != null) {
            pendingOrActive = queueService.getAllJobs().stream()
                    .filter(j -> j.getStatus() == JobStatus.PENDING || j.getStatus() == JobStatus.RUNNING)
                    .count();
        }
        String labelText = pendingOrActive > 0
                ? queueBaseLabel + " (" + pendingOrActive + ")"
                : queueBaseLabel;
        if (Platform.isFxApplicationThread()) {
            btnNavQueue.setText(labelText);
        } else {
            Platform.runLater(() -> btnNavQueue.setText(labelText));
        }
    }

    public void registerShortcuts(javafx.scene.Scene scene) {
        if (scene == null) return;
        scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.O, javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.handleImportFiles(); }
        );
        scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.O, javafx.scene.input.KeyCombination.CONTROL_DOWN, javafx.scene.input.KeyCombination.SHIFT_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.handleImportFolder(); }
        );
        scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F, javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.focusSearch(); }
        );
        scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.COMMA, javafx.scene.input.KeyCombination.CONTROL_DOWN),
                this::showSettings
        );
        scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.ESCAPE),
                () -> contentArea.requestFocus()
        );
    }

    private void checkInterruptedJobs() {
        var qs = AppContext.getInstance().getQueueService();
        if (qs instanceof com.ffmpegstudio.application.service.JobQueueService jobQueue) {
            var interrupted = jobQueue.getInterruptedJobs();
            if (!interrupted.isEmpty()) {
                boolean requeue = com.ffmpegstudio.ui.component.UiComponents.confirmAction(
                        com.ffmpegstudio.ui.util.I18n.get("queue.interrupted_confirm.title"),
                        com.ffmpegstudio.ui.util.I18n.format("queue.interrupted_confirm.header", interrupted.size()),
                        com.ffmpegstudio.ui.util.I18n.get("queue.interrupted_confirm.content")
                );
                if (requeue) {
                    jobQueue.requeueInterruptedJobs();
                    showQueue();
                } else {
                    jobQueue.discardInterruptedJobs();
                }
            }
        }
    }

    private void setupBrandLogo() {
        if (brandBox == null) return;
        try (InputStream is = getClass().getResourceAsStream("/com/ffmpegstudio/icons/morfia-128.png")) {
            if (is != null) {
                ImageView logo = new ImageView(new Image(is, 28, 28, true, true));
                logo.setFitWidth(28);
                logo.setFitHeight(28);
                logo.setPreserveRatio(true);
                logo.setSmooth(true);
                brandBox.getChildren().add(0, logo);
            }
        } catch (Exception e) {
            logger.debug("Could not load Morfia brand logo for sidebar", e);
        }
    }

    private void setupNavIcons() {
        btnNavDashboard.setGraphic(IconHelper.createIcon(IconHelper.ICON_DASHBOARD, "nav-icon", 0.9));
        btnNavWorkspace.setGraphic(IconHelper.createIcon(IconHelper.ICON_FOLDER, "nav-icon", 0.9));
        btnNavConverter.setGraphic(IconHelper.createIcon(IconHelper.ICON_CONVERT, "nav-icon", 0.9));
        btnNavCompression.setGraphic(IconHelper.createIcon(IconHelper.ICON_COMPRESS, "nav-icon", 0.9));
        btnNavTools.setGraphic(IconHelper.createIcon(IconHelper.ICON_TOOLS, "nav-icon", 0.9));
        btnNavConcat.setGraphic(IconHelper.createIcon(IconHelper.ICON_CONCAT, "nav-icon", 0.9));
        btnNavSubtitles.setGraphic(IconHelper.createIcon(IconHelper.ICON_SUBTITLES, "nav-icon", 0.9));
        btnNavFilters.setGraphic(IconHelper.createIcon(IconHelper.ICON_FILTERS, "nav-icon", 0.9));
        btnNavStreams.setGraphic(IconHelper.createIcon(IconHelper.ICON_STREAMS, "nav-icon", 0.9));
        btnNavQueue.setGraphic(IconHelper.createIcon(IconHelper.ICON_QUEUE, "nav-icon", 0.9));
        btnNavHistory.setGraphic(IconHelper.createIcon(IconHelper.ICON_REFRESH, "nav-icon", 0.9));
        btnNavSettings.setGraphic(IconHelper.createIcon(IconHelper.ICON_SETTINGS, "nav-icon", 0.9));
        if (btnNavSetupWizard != null) {
            btnNavSetupWizard.setGraphic(IconHelper.createIcon(IconHelper.ICON_WIZARD, "nav-icon", 0.9));
        }
    }

    private void loadViews() {
        try {
            FXMLLoader dashLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/dashboard.fxml"));
            dashboardView = dashLoader.load();
            dashboardController = dashLoader.getController();
            dashboardController.setMainController(this);

            FXMLLoader wsLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/workspace.fxml"));
            workspaceView = wsLoader.load();
            workspaceController = wsLoader.getController();
            workspaceController.setMainController(this);

            FXMLLoader convLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/converter.fxml"));
            converterView = convLoader.load();
            converterController = convLoader.getController();
            converterController.setMainController(this);

            FXMLLoader compLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/compression.fxml"));
            compressionView = compLoader.load();
            compressionController = compLoader.getController();
            compressionController.setMainController(this);

            FXMLLoader toolsLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/tools.fxml"));
            toolsView = toolsLoader.load();
            toolsController = toolsLoader.getController();
            toolsController.setMainController(this);

            FXMLLoader concatLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/concat.fxml"));
            concatView = concatLoader.load();
            concatController = concatLoader.getController();
            concatController.setMainController(this);

            FXMLLoader subLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/subtitles.fxml"));
            subtitlesView = subLoader.load();
            subtitlesController = subLoader.getController();
            subtitlesController.setMainController(this);

            FXMLLoader filtersLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/filters.fxml"));
            filtersView = filtersLoader.load();
            filtersController = filtersLoader.getController();
            filtersController.setMainController(this);

            FXMLLoader streamsLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/streams-metadata.fxml"));
            streamsView = streamsLoader.load();
            streamsController = streamsLoader.getController();
            streamsController.setMainController(this);

            FXMLLoader queueLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/queue.fxml"));
            queueView = queueLoader.load();
            queueController = queueLoader.getController();
            queueController.setMainController(this);

            FXMLLoader histLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/history.fxml"));
            historyView = histLoader.load();
            historyController = histLoader.getController();
            historyController.setMainController(this);

            FXMLLoader settingsLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/settings.fxml"));
            settingsView = settingsLoader.load();
            settingsController = settingsLoader.getController();
            settingsController.setMainController(this);

            FXMLLoader wizardLoader = new FXMLLoader(getClass().getResource("/com/ffmpegstudio/views/setup-wizard.fxml"));
            setupWizardView = wizardLoader.load();
            setupWizardController = wizardLoader.getController();
            setupWizardController.setMainController(this);
        } catch (IOException e) {
            logger.error("Failed to load initial FXML views", e);
        }
    }

    @FXML
    public void showDashboard() {
        setActiveNav(btnNavDashboard);
        contentArea.getChildren().setAll(dashboardView);
        if (dashboardController != null) {
            dashboardController.refresh();
        }
        viewModel.refreshStatus();
    }

    @FXML
    public void showConverter() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavConverter);
        contentArea.getChildren().setAll(converterView);
    }

    @FXML
    public void showCompression() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavCompression);
        contentArea.getChildren().setAll(compressionView);
    }

    @FXML
    public void showTools() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavTools);
        contentArea.getChildren().setAll(toolsView);
    }

    @FXML
    public void showConcat() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavConcat);
        contentArea.getChildren().setAll(concatView);
    }

    @FXML
    public void showSubtitles() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavSubtitles);
        contentArea.getChildren().setAll(subtitlesView);
    }

    @FXML
    public void showFilters() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavFilters);
        contentArea.getChildren().setAll(filtersView);
    }

    @FXML
    public void showStreams() {
        if (!ensureEngineReady()) return;
        setActiveNav(btnNavStreams);
        contentArea.getChildren().setAll(streamsView);
    }

    @FXML
    public void showWorkspace() {
        setActiveNav(btnNavWorkspace);
        contentArea.getChildren().setAll(workspaceView);
    }

    @FXML
    public void showQueue() {
        setActiveNav(btnNavQueue);
        contentArea.getChildren().setAll(queueView);
    }

    @FXML
    public void showHistory() {
        setActiveNav(btnNavHistory);
        contentArea.getChildren().setAll(historyView);
        if (historyController != null) historyController.refresh();
    }

    @FXML
    public void showSetupWizard() {
        if (btnNavSetupWizard != null) {
            setActiveNav(btnNavSetupWizard);
        }
        contentArea.getChildren().setAll(setupWizardView);
    }

    private void applySystemReadyState(boolean isReady) {
        statusDot.getStyleClass().removeAll("dot-success", "dot-danger", "dot-warning");
        statusDot.getStyleClass().add(isReady ? "dot-success" : "dot-danger");
        updateFfmpegDependentNav(isReady);
        updateStatusFooterTooltip(isReady);
    }

    public ReadOnlyBooleanProperty engineReadyProperty() {
        return viewModel.systemReadyProperty();
    }

    public boolean isEngineReady() {
        return viewModel != null && viewModel.systemReadyProperty().get();
    }

    private boolean ensureEngineReady() {
        if (isEngineReady()) {
            return true;
        }
        if (contentArea != null && contentArea.getScene() != null
                && contentArea.getScene().getWindow() != null
                && contentArea.getScene().getWindow().isShowing()) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("FFmpeg Não Configurado");
            alert.setHeaderText("Engine FFmpeg indisponível");
            alert.setContentText("Configure o executável FFmpeg em Configurações ou no Assistente FFmpeg antes de abrir esta ferramenta.");
            alert.showAndWait();
        }
        return false;
    }

    private void updateFfmpegDependentNav(boolean ready) {
        boolean disable = !ready;
        btnNavConverter.setDisable(disable);
        btnNavCompression.setDisable(disable);
        btnNavTools.setDisable(disable);
        btnNavConcat.setDisable(disable);
        btnNavSubtitles.setDisable(disable);
        btnNavFilters.setDisable(disable);
        btnNavStreams.setDisable(disable);
    }

    public void openFileInConverter(Path path) {
        if (!ensureEngineReady()) return;
        showConverter();
        if (converterController != null && path != null) {
            converterController.loadMedia(path);
        }
    }

    public void openFileInCompression(Path path) {
        if (!ensureEngineReady()) return;
        showCompression();
        if (compressionController != null && path != null) {
            compressionController.loadMedia(path);
        }
    }

    public void openFileInTools(Path path) {
        if (!ensureEngineReady()) return;
        showTools();
        if (toolsController != null && path != null) {
            toolsController.loadMedia(path);
        }
    }

    public void openFileInFilters(Path path) {
        if (!ensureEngineReady()) return;
        showFilters();
        if (filtersController != null && path != null) {
            filtersController.loadMedia(path);
        }
    }

    public void openFileInSubtitles(Path path) {
        if (!ensureEngineReady()) return;
        showSubtitles();
        if (subtitlesController != null && path != null) {
            subtitlesController.loadMedia(path);
        }
    }

    public void openFileInStreams(Path path) {
        if (!ensureEngineReady()) return;
        showStreams();
        if (streamsController != null && path != null) {
            streamsController.loadMedia(path);
        }
    }

    @FXML
    public void showSettings() {
        setActiveNav(btnNavSettings);
        contentArea.getChildren().setAll(settingsView);
        if (settingsController != null) {
            settingsController.refresh();
        }
    }

    private void setActiveNav(Button activeButton) {
        btnNavDashboard.getStyleClass().remove("nav-button-active");
        btnNavWorkspace.getStyleClass().remove("nav-button-active");
        btnNavConverter.getStyleClass().remove("nav-button-active");
        btnNavCompression.getStyleClass().remove("nav-button-active");
        btnNavTools.getStyleClass().remove("nav-button-active");
        btnNavConcat.getStyleClass().remove("nav-button-active");
        btnNavSubtitles.getStyleClass().remove("nav-button-active");
        btnNavFilters.getStyleClass().remove("nav-button-active");
        btnNavStreams.getStyleClass().remove("nav-button-active");
        btnNavQueue.getStyleClass().remove("nav-button-active");
        btnNavHistory.getStyleClass().remove("nav-button-active");
        btnNavSettings.getStyleClass().remove("nav-button-active");
        if (btnNavSetupWizard != null) {
            btnNavSetupWizard.getStyleClass().remove("nav-button-active");
        }
        if (activeButton != null) {
            activeButton.getStyleClass().add("nav-button-active");
        }
    }

    public void onSettingsUpdated() {
        viewModel.refreshStatus();
        if (dashboardController != null) {
            dashboardController.refresh();
        }
    }
}
