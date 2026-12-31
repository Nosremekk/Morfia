package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.ManagePresetsUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaMetadata;
import com.ffmpegstudio.domain.model.OutputPathValidator;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.FFmpegStudioApp;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.I18n;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.MainViewModel;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

public class MainLayoutController {
    private static final Logger logger = LoggerFactory.getLogger(MainLayoutController.class);

    @FXML private StackPane rootOverlay;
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
    private Button activeNavButton;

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
                new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN),
                this::showCommandPalette
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.DIGIT1, KeyCombination.CONTROL_DOWN),
                this::showDashboard
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.DIGIT2, KeyCombination.CONTROL_DOWN),
                this::showConverter
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.DIGIT3, KeyCombination.CONTROL_DOWN),
                this::showCompression
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.DIGIT4, KeyCombination.CONTROL_DOWN),
                this::showTools
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.DIGIT5, KeyCombination.CONTROL_DOWN),
                this::showConcat
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.O, KeyCombination.CONTROL_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.handleImportFiles(); }
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.O, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.handleImportFolder(); }
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.F, KeyCombination.CONTROL_DOWN),
                () -> { showWorkspace(); if (workspaceController != null) workspaceController.focusSearch(); }
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.COMMA, KeyCombination.CONTROL_DOWN),
                this::showSettings
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.ESCAPE),
                () -> contentArea.requestFocus()
        );
    }

    public void showToast(String message) {
        showToast(message, null, null);
    }

    public void showToast(String message, String actionLabel, Runnable onAction) {
        UiComponents.showToast(rootOverlay, message, actionLabel, onAction);
    }

    private record CommandEntry(String title, String description, String shortcut, String keywords, Runnable action) {}

    public void showCommandPalette() {
        List<CommandEntry> commands = List.of(
                new CommandEntry("Início", "Tela inicial e dropzone rápida", "Ctrl+1",
                        "inicio home dashboard principal dropzone", this::showDashboard),
                new CommandEntry("Biblioteca", "Importar e organizar arquivos de mídia", "Ctrl+O",
                        "biblioteca workspace arquivos midia importar pasta", this::showWorkspace),
                new CommandEntry("Converter", "Mudar formato para MP4, MKV, WebM, MP3 ou WAV", "Ctrl+2",
                        "converter convert formato mp4 mkv webm mov avi transcodificar", this::showConverter),
                new CommandEntry("Reduzir Tamanho", "Comprimir vídeo para WhatsApp, Discord ou menor peso", "Ctrl+3",
                        "comprimir reduzir tamanho whatsapp discord email leve peso", this::showCompression),
                new CommandEntry("Cortar, Áudio & GIF", "Recortar trechos, extrair MP3, criar GIF ou capturar frames", "Ctrl+4",
                        "cortar trim recortar mp3 audio extrair gif frames imagem captura ferramentas", this::showTools),
                new CommandEntry("Juntar Vídeos", "Unir vários vídeos ou clipes em sequência", "Ctrl+5",
                        "juntar concat unir mesclar combinar clipes", this::showConcat),
                new CommandEntry("Filtros & Ajustes", "Girar, recortar tela, ajustar cor, brilho ou velocidade", "",
                        "filtros ajustes girar rotacionar crop cor brilho nitidez velocidade", this::showFilters),
                new CommandEntry("Legendas", "Adicionar, embutir ou fixar legendas SRT/ASS", "",
                        "legendas subtitles srt ass embutir queimar", this::showSubtitles),
                new CommandEntry("Faixas & Informações", "Gerenciar faixas de áudio/legenda e editar metadados", "",
                        "faixas streams metadados metadata informacoes inspecionar codec ffprobe", this::showStreams),
                new CommandEntry("Fila", "Acompanhar e processar tarefas em lote", "",
                        "fila queue lote batch tarefas processamento", this::showQueue),
                new CommandEntry("Histórico", "Ver conversões e tarefas concluídas recentemente", "",
                        "historico history recentes concluidos", this::showHistory),
                new CommandEntry("Configurações", "Tema, idioma, pasta de saída e caminhos do FFmpeg", "Ctrl+,",
                        "configuracoes settings tema idioma pasta preferencias", this::showSettings),
                new CommandEntry("Assistente FFmpeg", "Detectar, configurar e testar FFmpeg e FFprobe", "",
                        "assistente wizard ffmpeg ffprobe instalar configurar diagnostico", this::showSetupWizard)
        );

        FilteredList<CommandEntry> filtered = new FilteredList<>(FXCollections.observableArrayList(commands), item -> true);

        Stage dialog = new Stage(StageStyle.UTILITY);
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (contentArea != null && contentArea.getScene() != null && contentArea.getScene().getWindow() != null) {
            dialog.initOwner(contentArea.getScene().getWindow());
        }
        dialog.setTitle("Paleta de Comandos");
        dialog.setResizable(false);

        Label header = new Label("Ir para ferramenta ou ação");
        header.getStyleClass().add("section-title");

        TextField searchField = new TextField();
        searchField.setPromptText("Digite o que deseja fazer (ex: converter, whatsapp, mp3, cortar, gif)...");

        ListView<CommandEntry> listView = new ListView<>(filtered);
        listView.setPrefHeight(320);
        listView.setCellFactory(lv -> new ListCell<>() {
            private final HBox row = new HBox(10);
            private final VBox textCol = new VBox(2);
            private final Label lblTitle = new Label();
            private final Label lblDesc = new Label();
            private final Label lblShortcut = new Label();

            {
                row.setAlignment(Pos.CENTER_LEFT);
                lblTitle.getStyleClass().add("cell-title");
                lblDesc.getStyleClass().add("cell-subtitle");
                lblShortcut.getStyleClass().add("shortcut-hint");
                textCol.getChildren().addAll(lblTitle, lblDesc);
                HBox.setHgrow(textCol, Priority.ALWAYS);
                row.getChildren().addAll(textCol, lblShortcut);
            }

            @Override
            protected void updateItem(CommandEntry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                lblTitle.setText(item.title());
                lblDesc.setText(item.description());
                boolean hasShortcut = item.shortcut() != null && !item.shortcut().isBlank();
                lblShortcut.setText(item.shortcut());
                lblShortcut.setVisible(hasShortcut);
                lblShortcut.setManaged(hasShortcut);
                setGraphic(row);
            }
        });

        if (!filtered.isEmpty()) {
            listView.getSelectionModel().selectFirst();
        }

        Runnable executeSelected = () -> {
            CommandEntry chosen = listView.getSelectionModel().getSelectedItem();
            if (chosen == null && !filtered.isEmpty()) {
                chosen = filtered.get(0);
            }
            if (chosen != null) {
                dialog.close();
                chosen.action().run();
            }
        };

        searchField.textProperty().addListener((obs, oldVal, query) -> {
            String normalized = normalizeSearchText(query);
            filtered.setPredicate(item -> {
                if (normalized.isEmpty()) return true;
                String haystack = normalizeSearchText(item.title() + " " + item.description() + " " + item.keywords());
                for (String token : normalized.split("\\s+")) {
                    if (!token.isBlank() && !haystack.contains(token)) {
                        return false;
                    }
                }
                return true;
            });
            if (!filtered.isEmpty()) {
                listView.getSelectionModel().selectFirst();
            }
        });

        searchField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DOWN) {
                int idx = listView.getSelectionModel().getSelectedIndex();
                if (idx + 1 < filtered.size()) {
                    listView.getSelectionModel().select(idx + 1);
                    listView.scrollTo(idx + 1);
                }
                event.consume();
            } else if (event.getCode() == KeyCode.UP) {
                int idx = listView.getSelectionModel().getSelectedIndex();
                if (idx > 0) {
                    listView.getSelectionModel().select(idx - 1);
                    listView.scrollTo(idx - 1);
                }
                event.consume();
            } else if (event.getCode() == KeyCode.ENTER) {
                executeSelected.run();
                event.consume();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                dialog.close();
                event.consume();
            }
        });

        listView.setOnMouseClicked(event -> {
            if (event.getClickCount() >= 2) {
                executeSelected.run();
            }
        });
        listView.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                executeSelected.run();
                event.consume();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                dialog.close();
                event.consume();
            }
        });

        Label hint = new Label("Enter para abrir  •  Setas para navegar  •  Esc para fechar");
        hint.getStyleClass().add("cell-subtitle");

        VBox root = new VBox(10, header, searchField, listView, hint);
        root.getStyleClass().add("command-palette");
        root.setPrefWidth(520);

        Scene scene = new Scene(root);
        scene.getStylesheets().setAll(FFmpegStudioApp.getActiveStylesheets());
        dialog.setScene(scene);
        dialog.setOnShown(e -> searchField.requestFocus());
        dialog.show();
    }

    private static String normalizeSearchText(String text) {
        if (text == null || text.isBlank()) return "";
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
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

    private FXMLLoader createLocalizedLoader(String fxmlPath) {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
        try {
            ResourceBundle bundle = I18n.getBundle();
            if (bundle != null) {
                loader.setResources(bundle);
            }
        } catch (Exception e) {
            logger.debug("Loading {} without ResourceBundle fallback: {}", fxmlPath, e.getMessage());
        }
        return loader;
    }

    private void loadViews() {
        try {
            FXMLLoader dashLoader = createLocalizedLoader("/com/ffmpegstudio/views/dashboard.fxml");
            dashboardView = dashLoader.load();
            dashboardController = dashLoader.getController();
            dashboardController.setMainController(this);

            FXMLLoader wsLoader = createLocalizedLoader("/com/ffmpegstudio/views/workspace.fxml");
            workspaceView = wsLoader.load();
            workspaceController = wsLoader.getController();
            workspaceController.setMainController(this);

            FXMLLoader convLoader = createLocalizedLoader("/com/ffmpegstudio/views/converter.fxml");
            converterView = convLoader.load();
            converterController = convLoader.getController();
            converterController.setMainController(this);

            FXMLLoader compLoader = createLocalizedLoader("/com/ffmpegstudio/views/compression.fxml");
            compressionView = compLoader.load();
            compressionController = compLoader.getController();
            compressionController.setMainController(this);

            FXMLLoader toolsLoader = createLocalizedLoader("/com/ffmpegstudio/views/tools.fxml");
            toolsView = toolsLoader.load();
            toolsController = toolsLoader.getController();
            toolsController.setMainController(this);

            FXMLLoader concatLoader = createLocalizedLoader("/com/ffmpegstudio/views/concat.fxml");
            concatView = concatLoader.load();
            concatController = concatLoader.getController();
            concatController.setMainController(this);

            FXMLLoader subLoader = createLocalizedLoader("/com/ffmpegstudio/views/subtitles.fxml");
            subtitlesView = subLoader.load();
            subtitlesController = subLoader.getController();
            subtitlesController.setMainController(this);

            FXMLLoader filtersLoader = createLocalizedLoader("/com/ffmpegstudio/views/filters.fxml");
            filtersView = filtersLoader.load();
            filtersController = filtersLoader.getController();
            filtersController.setMainController(this);

            FXMLLoader streamsLoader = createLocalizedLoader("/com/ffmpegstudio/views/streams-metadata.fxml");
            streamsView = streamsLoader.load();
            streamsController = streamsLoader.getController();
            streamsController.setMainController(this);

            FXMLLoader queueLoader = createLocalizedLoader("/com/ffmpegstudio/views/queue.fxml");
            queueView = queueLoader.load();
            queueController = queueLoader.getController();
            queueController.setMainController(this);

            FXMLLoader histLoader = createLocalizedLoader("/com/ffmpegstudio/views/history.fxml");
            historyView = histLoader.load();
            historyController = histLoader.getController();
            historyController.setMainController(this);

            FXMLLoader settingsLoader = createLocalizedLoader("/com/ffmpegstudio/views/settings.fxml");
            settingsView = settingsLoader.load();
            settingsController = settingsLoader.getController();
            settingsController.setMainController(this);

            FXMLLoader wizardLoader = createLocalizedLoader("/com/ffmpegstudio/views/setup-wizard.fxml");
            setupWizardView = wizardLoader.load();
            setupWizardController = wizardLoader.getController();
            setupWizardController.setMainController(this);
        } catch (IOException e) {
            logger.error("Failed to load initial FXML views", e);
        }
    }

    public void reloadLocalizedViews() {
        Button previouslyActive = activeNavButton;
        applyLocalizedLabels();
        loadViews();
        if (previouslyActive == btnNavSettings) {
            showSettings();
        } else if (previouslyActive == btnNavWorkspace) {
            showWorkspace();
        } else if (previouslyActive == btnNavConverter && isEngineReady()) {
            showConverter();
        } else if (previouslyActive == btnNavCompression && isEngineReady()) {
            showCompression();
        } else if (previouslyActive == btnNavTools && isEngineReady()) {
            showTools();
        } else if (previouslyActive == btnNavConcat && isEngineReady()) {
            showConcat();
        } else if (previouslyActive == btnNavFilters && isEngineReady()) {
            showFilters();
        } else if (previouslyActive == btnNavSubtitles && isEngineReady()) {
            showSubtitles();
        } else if (previouslyActive == btnNavStreams && isEngineReady()) {
            showStreams();
        } else if (previouslyActive == btnNavQueue) {
            showQueue();
        } else if (previouslyActive == btnNavHistory) {
            showHistory();
        } else if (previouslyActive == btnNavSetupWizard) {
            showSetupWizard();
        } else {
            showDashboard();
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

    public void enqueueBatchFiles(List<Path> paths) {
        if (!ensureEngineReady() || paths == null || paths.isEmpty()) return;
        AppContext context = AppContext.getInstance();
        ManageQueueUseCase queueService = context.getQueueService();
        ManagePresetsUseCase presetService = context.getPresetService();
        AnalyzeMediaUseCase analyzeService = context.getAnalyzeMediaService();

        List<Path> inputFiles = List.copyOf(paths);
        List<ConversionPreset> presets = presetService != null ? presetService.getAllPresets() : List.of();
        ConversionSettings settings = !presets.isEmpty() ? presets.get(0).settings() : ConversionSettings.defaultMp4();
        TranscodeOperation operation = new TranscodeOperation(settings);

        AsyncHelper.supplyAsync(() -> {
            List<ProcessingJob> jobs = new ArrayList<>(inputFiles.size());
            for (Path input : inputFiles) {
                MediaMetadata metadata = null;
                if (analyzeService != null) {
                    try {
                        MediaFile analyzed = analyzeService.analyze(input);
                        if (analyzed != null) {
                            metadata = analyzed.metadata();
                        }
                    } catch (Exception e) {
                        logger.debug("Batch metadata inspection skipped for {}: {}", input, e.getMessage());
                    }
                }
                String fileName = input.getFileName() != null ? input.getFileName().toString() : "media";
                int dot = fileName.lastIndexOf('.');
                String base = dot > 0 ? fileName.substring(0, dot) : fileName;
                String ext = settings.container().extension();
                Path parent = input.getParent() != null ? input.getParent() : Path.of(".");
                Path output = parent.resolve(base + "_batch." + ext);
                Optional<String> validationErr = OutputPathValidator.validate(input, output.toString());
                if (validationErr.isPresent()) {
                    throw new IllegalArgumentException(validationErr.get());
                }
                jobs.add(ProcessingJob.create(operation, input, output, metadata));
            }
            return jobs;
        }, jobs -> {
            if (queueService != null) {
                queueService.addJobs(jobs);
            }
            showQueue();
            showToast(jobs.size() + " arquivo(s) adicionado(s) à fila em lote.");
        }, err -> {
            String msg = err != null && err.getMessage() != null ? err.getMessage() : "Falha ao adicionar lote à fila.";
            showToast(msg);
        });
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
        this.activeNavButton = activeButton;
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
