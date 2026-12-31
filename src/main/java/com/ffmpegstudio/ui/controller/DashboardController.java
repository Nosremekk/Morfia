package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.DashboardViewModel;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.List;

public class DashboardController {

    @FXML private VBox bannerContainer;
    @FXML private Label lblBannerTitle;
    @FXML private Label lblBannerSubtitle;
    @FXML private Label lblReadyBadge;
    @FXML private Button btnOpenSetupWizard;
    @FXML private Button btnOpenSettings;
    @FXML private Button btnRefresh;
    @FXML private Button btnBrowseFiles;
    @FXML private VBox dropZone;
    @FXML private ProgressIndicator loadingSpinner;
    @FXML private GridPane quickActionsGrid;
    @FXML private VBox cardQuickConverter;
    @FXML private VBox cardQuickCompression;
    @FXML private VBox cardQuickTools;
    @FXML private VBox cardQuickConcat;
    @FXML private VBox cardQuickFilters;
    @FXML private VBox cardQuickSubtitles;
    @FXML private HBox hdrQuickConverter;
    @FXML private HBox hdrQuickCompression;
    @FXML private HBox hdrQuickTools;
    @FXML private HBox hdrQuickConcat;
    @FXML private HBox hdrQuickFilters;
    @FXML private HBox hdrQuickSubtitles;

    private DashboardViewModel viewModel;
    private MainLayoutController mainController;

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new DashboardViewModel(context.getCapabilitiesService(), context.getSettingsService());

        loadingSpinner.visibleProperty().bind(viewModel.loadingProperty());
        loadingSpinner.managedProperty().bind(viewModel.loadingProperty());

        viewModel.readyProperty().addListener((obs, oldVal, ready) ->
                applyReadyState(Boolean.TRUE.equals(ready)));
        viewModel.ffmpegVersionTextProperty().addListener((obs, oldVal, ver) -> {
            if (viewModel.readyProperty().get()) {
                updateReadyVersionTexts(ver);
            }
        });
        applyReadyState(viewModel.readyProperty().get());

        setupIcons();
        setupDropZone();
        refresh();
    }

    private void applyReadyState(boolean isReady) {
        bannerContainer.getStyleClass().removeAll("banner-ready", "banner-warning");
        if (isReady) {
            bannerContainer.getStyleClass().add("banner-ready");
            bannerContainer.setVisible(false);
            bannerContainer.setManaged(false);
            lblBannerTitle.setText("FFmpeg Engine Ready");
            updateReadyVersionTexts(viewModel.ffmpegVersionTextProperty().get());
            lblReadyBadge.setVisible(true);
            lblReadyBadge.setManaged(true);
        } else {
            bannerContainer.getStyleClass().add("banner-warning");
            bannerContainer.setVisible(true);
            bannerContainer.setManaged(true);
            lblBannerTitle.setText("FFmpeg não configurado");
            lblBannerSubtitle.setText("O FFmpeg não foi encontrado neste computador. Abra o Assistente FFmpeg para configurar.");
            lblReadyBadge.setVisible(false);
            lblReadyBadge.setManaged(false);
            dropZone.getStyleClass().remove("dropzone-hover");
        }

        boolean disableTools = !isReady;
        btnBrowseFiles.setDisable(disableTools);
        for (VBox card : List.of(
                cardQuickConverter,
                cardQuickCompression,
                cardQuickTools,
                cardQuickConcat,
                cardQuickFilters,
                cardQuickSubtitles
        )) {
            if (card != null) {
                card.setDisable(disableTools);
            }
        }
    }

    private void updateReadyVersionTexts(String versionText) {
        String safeVersion = (versionText == null || versionText.isBlank()) ? "FFmpeg" : versionText;
        lblBannerSubtitle.setText(safeVersion + " pronto para uso.");
        lblReadyBadge.setText(safeVersion + " pronto");
    }

    private void setupIcons() {
        btnRefresh.setGraphic(IconHelper.createIcon(IconHelper.ICON_REFRESH, "button-icon", 0.8));
        btnOpenSettings.setGraphic(IconHelper.createIcon(IconHelper.ICON_SETTINGS, "button-icon", 0.8));
        if (btnOpenSetupWizard != null) {
            btnOpenSetupWizard.setGraphic(IconHelper.createIcon(IconHelper.ICON_WIZARD, "button-icon", 0.85));
        }
        dropZone.getChildren().add(0, IconHelper.createIcon(IconHelper.ICON_UPLOAD, "dropzone-icon", 1.8));

        prependCardIcon(hdrQuickConverter, IconHelper.ICON_CONVERT);
        prependCardIcon(hdrQuickCompression, IconHelper.ICON_COMPRESS);
        prependCardIcon(hdrQuickTools, IconHelper.ICON_SCISSORS);
        prependCardIcon(hdrQuickConcat, IconHelper.ICON_CONCAT);
        prependCardIcon(hdrQuickFilters, IconHelper.ICON_FILTERS);
        prependCardIcon(hdrQuickSubtitles, IconHelper.ICON_SUBTITLES);
    }

    private void prependCardIcon(HBox headerBox, String iconPath) {
        if (headerBox != null) {
            headerBox.getChildren().add(0, IconHelper.createIcon(iconPath, "nav-icon", 0.95));
        }
    }

    private void setupDropZone() {
        dropZone.setOnDragOver(event -> {
            if (viewModel.readyProperty().get() && event.getDragboard().hasFiles()) {
                dropZone.getStyleClass().add("dropzone-hover");
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        dropZone.setOnDragExited(event -> {
            dropZone.getStyleClass().remove("dropzone-hover");
            event.consume();
        });

        dropZone.setOnDragDropped(event -> {
            dropZone.getStyleClass().remove("dropzone-hover");
            if (!viewModel.readyProperty().get()) {
                event.setDropCompleted(false);
                event.consume();
                return;
            }
            var db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !db.getFiles().isEmpty()) {
                File file = db.getFiles().get(0);
                if (mainController != null) {
                    mainController.openFileInConverter(file.toPath());
                }
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    @FXML
    public void onBrowseFiles() {
        if (!viewModel.readyProperty().get()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo de Mídia");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Arquivos de Mídia", "*.mp4", "*.mkv", "*.avi", "*.mov", "*.mp3", "*.flac", "*.wav", "*.webm", "*.gif"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        File selected = chooser.showOpenDialog(dropZone.getScene().getWindow());
        if (selected != null && mainController != null) {
            mainController.openFileInConverter(selected.toPath());
        }
    }

    @FXML
    public void onOpenSettings() {
        if (mainController != null) {
            mainController.showSettings();
        }
    }

    @FXML
    public void onOpenSetupWizard() {
        if (mainController != null) {
            mainController.showSetupWizard();
        }
    }

    @FXML
    public void onQuickConverter() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showConverter();
        }
    }

    @FXML
    public void onQuickCompression() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showCompression();
        }
    }

    @FXML
    public void onQuickTools() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showTools();
        }
    }

    @FXML
    public void onQuickConcat() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showConcat();
        }
    }

    @FXML
    public void onQuickFilters() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showFilters();
        }
    }

    @FXML
    public void onQuickSubtitlesCardClicked(MouseEvent event) {
        if (event != null && isClickInsideButton(event.getTarget())) {
            return;
        }
        onQuickSubtitles();
    }

    private boolean isClickInsideButton(Object target) {
        Node node = target instanceof Node n ? n : null;
        while (node != null) {
            if (node instanceof Button) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    @FXML
    public void onQuickSubtitles() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showSubtitles();
        }
    }

    @FXML
    public void onQuickStreams() {
        if (mainController != null && viewModel.readyProperty().get()) {
            mainController.showStreams();
        }
    }

    @FXML
    public void refresh() {
        viewModel.loadStats();
    }

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }
}
