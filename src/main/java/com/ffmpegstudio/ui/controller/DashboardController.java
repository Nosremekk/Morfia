package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.util.UiPreferences;
import com.ffmpegstudio.ui.viewmodel.DashboardViewModel;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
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
    @FXML private VBox quickDropBox;
    @FXML private Label lblQuickDropPrompt;
    @FXML private FlowPane singleFileActionsBox;
    @FXML private HBox multiFileActionsBox;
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
    private final List<Path> pendingDropFiles = new ArrayList<>();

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
                List<File> droppedFiles = db.getFiles().stream()
                        .filter(File::isFile)
                        .toList();
                if (!droppedFiles.isEmpty()) {
                    UiPreferences.saveLastDirectory(droppedFiles.get(0));
                    presentQuickDropChoices(droppedFiles.stream().map(File::toPath).toList());
                    success = true;
                }
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private void presentQuickDropChoices(List<Path> files) {
        pendingDropFiles.clear();
        if (files == null || files.isEmpty()) {
            hideQuickDropBar();
            return;
        }
        pendingDropFiles.addAll(files);

        boolean single = pendingDropFiles.size() == 1;
        if (single) {
            Path p = pendingDropFiles.get(0);
            String name = p.getFileName() != null ? p.getFileName().toString() : p.toString();
            lblQuickDropPrompt.setText("O que deseja fazer com " + name + "?");
        } else {
            lblQuickDropPrompt.setText("O que deseja fazer com " + pendingDropFiles.size() + " arquivos selecionados?");
        }

        singleFileActionsBox.setVisible(single);
        singleFileActionsBox.setManaged(single);
        multiFileActionsBox.setVisible(!single);
        multiFileActionsBox.setManaged(!single);

        quickDropBox.setVisible(true);
        quickDropBox.setManaged(true);
    }

    private void hideQuickDropBar() {
        pendingDropFiles.clear();
        if (quickDropBox != null) {
            quickDropBox.setVisible(false);
            quickDropBox.setManaged(false);
        }
    }

    @FXML
    public void onDismissQuickDrop() {
        hideQuickDropBar();
    }

    @FXML
    public void onDropConverter() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        Path target = pendingDropFiles.get(0);
        hideQuickDropBar();
        mainController.openFileInConverter(target);
    }

    @FXML
    public void onDropCompression() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        Path target = pendingDropFiles.get(0);
        hideQuickDropBar();
        mainController.openFileInCompression(target);
    }

    @FXML
    public void onDropTools() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        Path target = pendingDropFiles.get(0);
        hideQuickDropBar();
        mainController.openFileInTools(target);
    }

    @FXML
    public void onDropExtractAudio() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        Path target = pendingDropFiles.get(0);
        hideQuickDropBar();
        mainController.openFileInTools(target);
    }

    @FXML
    public void onDropFilters() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        Path target = pendingDropFiles.get(0);
        hideQuickDropBar();
        mainController.openFileInFilters(target);
    }

    @FXML
    public void onDropConcat() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        int count = pendingDropFiles.size();
        hideQuickDropBar();
        mainController.showConcat();
        mainController.showToast("Juntar Vídeos aberto. Arraste ou adicione os " + count + " arquivos selecionados.");
    }

    @FXML
    public void onDropBatchQueue() {
        if (mainController == null || pendingDropFiles.isEmpty()) return;
        List<Path> batch = List.copyOf(pendingDropFiles);
        hideQuickDropBar();
        mainController.enqueueBatchFiles(batch);
    }

    @FXML
    public void onBrowseFiles() {
        if (!viewModel.readyProperty().get()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo(s) de Mídia");
        File lastDir = UiPreferences.getLastDirectory();
        if (lastDir != null) {
            chooser.setInitialDirectory(lastDir);
        }
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Arquivos de Mídia", "*.mp4", "*.mkv", "*.avi", "*.mov", "*.mp3", "*.flac", "*.wav", "*.webm", "*.gif"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        List<File> selected = chooser.showOpenMultipleDialog(dropZone.getScene().getWindow());
        if (selected != null && !selected.isEmpty()) {
            UiPreferences.saveLastDirectory(selected.get(0));
            presentQuickDropChoices(selected.stream().map(File::toPath).toList());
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
