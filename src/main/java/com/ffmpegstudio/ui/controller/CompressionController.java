package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.CompressOperation.CompressionProfile;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.PresetSpeed;
import com.ffmpegstudio.domain.model.ResolutionPreset;
import com.ffmpegstudio.domain.model.VideoCodecOption;
import com.ffmpegstudio.infrastructure.platform.DesktopIntegrationService;
import com.ffmpegstudio.infrastructure.platform.PlatformInfo;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.FFmpegStudioApp;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.CompressionViewModel;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

public class CompressionController {
    private static final Logger logger = LoggerFactory.getLogger(CompressionController.class);

    @FXML private VBox dropZone;
    @FXML private VBox mediaInfoCard;
    @FXML private ImageView imgThumbnail;
    @FXML private Label lblFileName;
    @FXML private Label lblOriginalSize;
    @FXML private Label lblMediaResolution;
    @FXML private Label lblMediaDuration;
    @FXML private Label lblMediaVideoCodec;
    @FXML private Label lblMediaAudioCodec;

    @FXML private Button btnProfileLight;
    @FXML private Button btnProfileBalanced;
    @FXML private Button btnProfileAggressive;
    @FXML private Button btnResetDefaults;

    @FXML private Slider sliderCrf;
    @FXML private Label lblCrfValue;
    @FXML private Label lblCrfLegend;
    @FXML private ComboBox<VideoCodecOption> cmbVideoCodec;
    @FXML private ComboBox<PresetSpeed> cmbSpeed;
    @FXML private ComboBox<ResolutionPreset> cmbResolution;
    @FXML private ComboBox<Integer> cmbAudioBitrate;

    @FXML private TextField txtOutputPath;
    @FXML private TextField txtCommandPreview;
    @FXML private Label lblOperationSummary;

    @FXML private VBox progressCard;
    @FXML private Label lblProgressTitle;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Label lblFps;
    @FXML private Label lblSpeed;
    @FXML private Label lblEta;

    @FXML private HBox resultBox;
    @FXML private Label lblResultOriginalSize;
    @FXML private Label lblResultFinalSize;
    @FXML private Label lblResultRatio;
    @FXML private Button btnOpenFile;
    @FXML private Button btnOpenFolder;

    @FXML private Label lblGlobalStatus;
    @FXML private Button btnAddToQueue;
    @FXML private Button btnCancel;
    @FXML private Button btnCompress;

    private CompressionViewModel viewModel;
    private MainLayoutController mainController;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new CompressionViewModel(
                context.getAnalyzeMediaService(),
                context.getTranscodeMediaService(),
                context.getQueueService(),
                context.getSettingsService(),
                context.getCapabilitiesService()
        );

        setupComboBoxes();
        setupDragAndDrop();
        setupBindings();
        setupTooltips();
        setupIcons();
    }

    private void setupTooltips() {
        sliderCrf.setTooltip(new Tooltip(
                "Fator de qualidade constante (CRF). Valores maiores reduzem mais o tamanho do arquivo, mas diminuem a nitidez."));
        cmbVideoCodec.setTooltip(new Tooltip(
                "H.264 é compatível com praticamente qualquer aparelho; H.265 gera arquivos menores mantendo a qualidade."));
        cmbSpeed.setTooltip(new Tooltip(
                "Define quanto tempo o codificador dedica para otimizar a compressão. Mais lento = arquivo menor."));
        cmbAudioBitrate.setTooltip(new Tooltip(
                "Taxa de bits do áudio AAC. 128 kbps é ótimo para a maioria dos vídeos; 64–96 kbps economiza mais espaço."));
    }

    private void setupIcons() {
        if (btnOpenFile != null) {
            btnOpenFile.setGraphic(IconHelper.createIcon(IconHelper.ICON_PLAY, "button-icon", 0.8));
        }
        if (btnOpenFolder != null) {
            btnOpenFolder.setGraphic(IconHelper.createIcon(IconHelper.ICON_FOLDER, "button-icon", 0.8));
        }
    }

    private void setupComboBoxes() {
        cmbVideoCodec.setItems(viewModel.getAvailableVideoCodecs());
        if (!viewModel.getAvailableVideoCodecs().isEmpty()) {
            cmbVideoCodec.getSelectionModel().selectFirst();
        }

        cmbSpeed.setItems(viewModel.getAvailableSpeeds());
        cmbSpeed.getSelectionModel().select(PresetSpeed.MEDIUM);

        cmbResolution.setItems(viewModel.getAvailableResolutions());
        cmbResolution.getSelectionModel().select(ResolutionPreset.ORIGINAL);

        cmbAudioBitrate.getItems().addAll(64, 96, 128, 192, 256);
        cmbAudioBitrate.getSelectionModel().select(Integer.valueOf(128));
    }

    private void setupDragAndDrop() {
        attachDropTarget(dropZone);
        if (mediaInfoCard != null) {
            attachDropTarget(mediaInfoCard);
        }
    }

    private void attachDropTarget(Node target) {
        target.setOnDragOver(event -> {
            if (event.getGestureSource() != target && event.getDragboard().hasFiles()) {
                if (!target.getStyleClass().contains("drag-over")) {
                    target.getStyleClass().add("drag-over");
                }
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        target.setOnDragExited(event -> {
            target.getStyleClass().remove("drag-over");
            event.consume();
        });

        target.setOnDragDropped(event -> {
            target.getStyleClass().remove("drag-over");
            Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !db.getFiles().isEmpty()) {
                loadMedia(db.getFiles().get(0).toPath());
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private void setupBindings() {
        // Output path
        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathTextProperty());

        // CRF slider
        sliderCrf.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                int val = (int) Math.round(newV.doubleValue());
                updateCrfLabels(val);
                if (viewModel.crfValueProperty().get() != val) {
                    viewModel.crfValueProperty().set(val);
                }
            }
        });
        viewModel.crfValueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                int val = newV.intValue();
                if ((int) Math.round(sliderCrf.getValue()) != val) {
                    sliderCrf.setValue(val);
                }
                updateCrfLabels(val);
            }
        });
        sliderCrf.setValue(viewModel.crfValueProperty().get());
        updateCrfLabels(viewModel.crfValueProperty().get());

        // Options
        cmbVideoCodec.valueProperty().bindBidirectional(viewModel.selectedVideoCodecProperty());
        cmbSpeed.valueProperty().bindBidirectional(viewModel.selectedSpeedProperty());
        cmbResolution.valueProperty().bindBidirectional(viewModel.selectedResolutionProperty());
        cmbAudioBitrate.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && viewModel.audioBitrateKbpsProperty().get() != newV) {
                viewModel.audioBitrateKbpsProperty().set(newV);
            }
        });
        viewModel.audioBitrateKbpsProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                Integer val = newV.intValue();
                if (!val.equals(cmbAudioBitrate.getValue())) {
                    if (!cmbAudioBitrate.getItems().contains(val)) {
                        cmbAudioBitrate.getItems().add(val);
                    }
                    cmbAudioBitrate.setValue(val);
                }
            }
        });
        viewModel.selectedProfileProperty().addListener((obs, oldV, profile) -> syncProfileHighlight(profile));
        syncProfileHighlight(viewModel.selectedProfileProperty().get());

        // Command Preview & Summary
        txtCommandPreview.textProperty().bind(viewModel.commandPreviewProperty());
        if (lblOperationSummary != null) {
            lblOperationSummary.textProperty().bind(viewModel.operationSummaryProperty());
        }

        // Processing & Progress
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());
        lblFps.textProperty().bind(viewModel.currentFpsProperty());
        lblSpeed.textProperty().bind(viewModel.currentSpeedProperty());
        if (lblEta != null) {
            lblEta.textProperty().bind(viewModel.etaTextProperty());
        }
        if (lblStatus != null) {
            lblStatus.textProperty().bind(viewModel.statusMessageProperty());
        }
        lblGlobalStatus.textProperty().bind(viewModel.statusMessageProperty());

        btnCompress.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaFileProperty().isNull()));
        btnAddToQueue.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaFileProperty().isNull()));

        viewModel.isProcessingProperty().addListener((obs, oldV, processing) -> {
            progressCard.setVisible(processing || viewModel.compressionSuccessProperty().get());
            progressCard.setManaged(processing || viewModel.compressionSuccessProperty().get());
            btnCancel.setVisible(processing);
            btnCancel.setManaged(processing);
        });

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && dropZone.getScene() != null
                    && dropZone.getScene().getWindow() != null
                    && dropZone.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        // Results
        lblOriginalSize.textProperty().bind(viewModel.originalSizeTextProperty());
        lblResultOriginalSize.textProperty().bind(viewModel.originalSizeTextProperty());
        lblResultFinalSize.textProperty().bind(viewModel.finalSizeTextProperty());
        lblResultRatio.textProperty().bind(viewModel.compressionRatioTextProperty());

        viewModel.compressionSuccessProperty().addListener((obs, oldV, success) -> {
            resultBox.setVisible(Boolean.TRUE.equals(success));
            resultBox.setManaged(Boolean.TRUE.equals(success));
            if (Boolean.TRUE.equals(success)) {
                progressCard.setVisible(true);
                progressCard.setManaged(true);
            }
        });

        // Media Info visibility
        viewModel.currentMediaFileProperty().addListener((obs, oldV, media) -> {
            boolean hasMedia = media != null;
            mediaInfoCard.setVisible(hasMedia);
            mediaInfoCard.setManaged(hasMedia);
            if (hasMedia) {
                updateMediaInfoDisplay(media);
            }
            updateVideoThumbnail(media);
        });
    }

    private void updateVideoThumbnail(MediaFile media) {
        if (imgThumbnail == null) {
            return;
        }
        if (media == null || media.metadata() == null || media.metadata().primaryVideoStream().isEmpty()) {
            imgThumbnail.setImage(null);
            imgThumbnail.setVisible(false);
            imgThumbnail.setManaged(false);
            return;
        }

        Duration duration = media.metadata().duration();
        Duration sampleTs = (duration != null && duration.toMillis() > 1500)
                ? Duration.ofSeconds(1)
                : Duration.ZERO;

        AppContext.getInstance().getFilterPreviewService()
                .generatePreviewAsync(media, sampleTs, List.of())
                .thenAccept(result -> AsyncHelper.runOnUiThread(() -> {
                    if (viewModel.currentMediaFileProperty().get() != media) {
                        return;
                    }
                    if (result != null && result.originalFramePath() != null && Files.exists(result.originalFramePath())) {
                        Image thumb = new Image(result.originalFramePath().toUri().toString(), 96, 54, true, true, true);
                        imgThumbnail.setImage(thumb);
                        imgThumbnail.setVisible(true);
                        imgThumbnail.setManaged(true);
                    } else {
                        imgThumbnail.setImage(null);
                        imgThumbnail.setVisible(false);
                        imgThumbnail.setManaged(false);
                    }
                }))
                .exceptionally(ex -> {
                    logger.debug("Could not extract video thumbnail for {}", media.path(), ex);
                    AsyncHelper.runOnUiThread(() -> {
                        if (viewModel.currentMediaFileProperty().get() == media) {
                            imgThumbnail.setImage(null);
                            imgThumbnail.setVisible(false);
                            imgThumbnail.setManaged(false);
                        }
                    });
                    return null;
                });
    }

    private void updateMediaInfoDisplay(MediaFile media) {
        lblFileName.setText(media.path().getFileName().toString());
        if (media.metadata() != null) {
            lblMediaDuration.setText(FormatUtils.formatDuration(media.metadata().duration()));
            if (!media.metadata().videoStreams().isEmpty()) {
                var v = media.metadata().videoStreams().get(0);
                lblMediaResolution.setText(v.width() + "x" + v.height());
                lblMediaVideoCodec.setText(v.codecName() != null ? v.codecName() : "-");
            } else {
                lblMediaResolution.setText("-");
                lblMediaVideoCodec.setText("Nenhum vídeo");
            }
            if (!media.metadata().audioStreams().isEmpty()) {
                var a = media.metadata().audioStreams().get(0);
                lblMediaAudioCodec.setText(a.codecName() != null ? a.codecName() : "-");
            } else {
                lblMediaAudioCodec.setText("Nenhum áudio");
            }
        }
    }

    public void loadMedia(Path path) {
        viewModel.loadMedia(path);
    }

    @FXML
    public void handleSelectFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo de Vídeo para Compressão");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Arquivos de Vídeo", "*.mp4", "*.mkv", "*.mov", "*.avi", "*.webm", "*.flv", "*.wmv"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        File file = chooser.showOpenDialog(dropZone.getScene().getWindow());
        if (file != null) {
            loadMedia(file.toPath());
        }
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Arquivo Comprimido Como");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Vídeo MP4 (*.mp4)", "*.mp4"));
        Path current = viewModel.outputFilePathProperty().get();
        if (current != null && current.getParent() != null) {
            chooser.setInitialDirectory(current.getParent().toFile());
            chooser.setInitialFileName(current.getFileName().toString());
        }
        File file = chooser.showSaveDialog(dropZone.getScene().getWindow());
        if (file != null) {
            viewModel.outputFilePathProperty().set(file.toPath());
        }
    }

    @FXML
    public void handleProfileLight() {
        highlightProfileButton(btnProfileLight);
        viewModel.selectedProfileProperty().set(CompressionProfile.LIGHT);
        sliderCrf.setValue(CompressionProfile.LIGHT.suggestedCrf());
    }

    @FXML
    public void handleProfileBalanced() {
        highlightProfileButton(btnProfileBalanced);
        viewModel.selectedProfileProperty().set(CompressionProfile.BALANCED);
        sliderCrf.setValue(CompressionProfile.BALANCED.suggestedCrf());
    }

    @FXML
    public void handleProfileAggressive() {
        highlightProfileButton(btnProfileAggressive);
        viewModel.selectedProfileProperty().set(CompressionProfile.AGGRESSIVE);
        sliderCrf.setValue(CompressionProfile.AGGRESSIVE.suggestedCrf());
    }

    private void syncProfileHighlight(CompressionProfile profile) {
        if (profile == CompressionProfile.LIGHT) {
            highlightProfileButton(btnProfileLight);
        } else if (profile == CompressionProfile.BALANCED) {
            highlightProfileButton(btnProfileBalanced);
        } else if (profile == CompressionProfile.AGGRESSIVE) {
            highlightProfileButton(btnProfileAggressive);
        } else {
            btnProfileLight.getStyleClass().removeAll("button-primary", "button-outline");
            btnProfileBalanced.getStyleClass().removeAll("button-primary", "button-outline");
            btnProfileAggressive.getStyleClass().removeAll("button-primary", "button-outline");
            btnProfileLight.getStyleClass().add("button-outline");
            btnProfileBalanced.getStyleClass().add("button-outline");
            btnProfileAggressive.getStyleClass().add("button-outline");
        }
    }

    private void highlightProfileButton(Button active) {
        btnProfileLight.getStyleClass().removeAll("button-primary", "button-outline");
        btnProfileBalanced.getStyleClass().removeAll("button-primary", "button-outline");
        btnProfileAggressive.getStyleClass().removeAll("button-primary", "button-outline");

        btnProfileLight.getStyleClass().add(active == btnProfileLight ? "button-primary" : "button-outline");
        btnProfileBalanced.getStyleClass().add(active == btnProfileBalanced ? "button-primary" : "button-outline");
        btnProfileAggressive.getStyleClass().add(active == btnProfileAggressive ? "button-primary" : "button-outline");
    }

    @FXML
    public void handleResetDefaults() {
        viewModel.resetToDefaults();
    }

    @FXML
    public void handleCompress() {
        if (!confirmOverwriteIfNeeded()) {
            return;
        }
        viewModel.startCompression();
    }

    private boolean confirmOverwriteIfNeeded() {
        Path source = viewModel.sourceFilePathProperty().get();
        String rawText = viewModel.outputPathTextProperty().get();
        Path existingOut = viewModel.outputFilePathProperty().get();
        if (source == null) {
            return true;
        }
        Path outPath;
        try {
            if (rawText != null && !rawText.isBlank()) {
                outPath = Path.of(rawText.trim()).toAbsolutePath().normalize();
            } else if (existingOut != null) {
                outPath = existingOut.toAbsolutePath().normalize();
            } else {
                return true;
            }
        } catch (Exception e) {
            return true;
        }

        Path inPath = source.toAbsolutePath().normalize();
        if (inPath.equals(outPath) || !Files.exists(outPath)) {
            return true;
        }

        Path uniquePath = resolveUniquePath(outPath);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());
        alert.setTitle("Arquivo de destino já existe");
        alert.setHeaderText("O arquivo \"" + outPath.getFileName() + "\" já existe na pasta de destino.");
        alert.setContentText("Escolha se deseja salvar com um novo nome, substituir o arquivo existente ou cancelar.");

        ButtonType btnRename = new ButtonType("Salvar como " + uniquePath.getFileName());
        ButtonType btnOverwrite = new ButtonType("Substituir");
        ButtonType btnCancelAction = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(btnRename, btnOverwrite, btnCancelAction);

        Optional<ButtonType> choice = alert.showAndWait();
        if (choice.isEmpty() || choice.get() == btnCancelAction) {
            return false;
        }
        if (choice.get() == btnRename) {
            viewModel.outputFilePathProperty().set(uniquePath);
        }
        return true;
    }

    private static Path resolveUniquePath(Path existing) {
        Path parent = existing.getParent();
        String fileName = existing.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        int counter = 1;
        Path candidate;
        do {
            String candidateName = base + " (" + counter + ")" + ext;
            candidate = parent != null ? parent.resolve(candidateName) : Path.of(candidateName);
            counter++;
        } while (Files.exists(candidate));
        return candidate;
    }

    @FXML
    public void handleCancel() {
        viewModel.cancelCompression();
    }

    @FXML
    public void handleAddToQueue() {
        viewModel.addToQueue();
    }

    private void updateCrfLabels(int val) {
        lblCrfValue.setText(String.valueOf(val));
        if (lblCrfLegend != null) {
            lblCrfLegend.setText("Melhor qualidade ← (" + val + ") → Menor arquivo");
        }
    }

    @FXML
    public void handleOpenOutputFile() {
        Path output = viewModel.outputFilePathProperty().get();
        if (output == null || !Files.exists(output)) {
            return;
        }
        AsyncHelper.runAsync(() -> {
            PlatformInfo platform = PlatformInfo.detect();
            try {
                if (platform.isLinux()) {
                    new ProcessBuilder(List.of("xdg-open", output.toAbsolutePath().toString())).start();
                    return;
                }
                if (platform.isMacOs()) {
                    new ProcessBuilder(List.of("open", output.toAbsolutePath().toString())).start();
                    return;
                }
            } catch (Exception e) {
                logger.debug("Native file open failed for {}, trying AWT Desktop fallback", output, e);
            }
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(output.toFile());
                }
            } catch (Exception e) {
                logger.warn("Unable to open file {}", output, e);
            }
        }, null, null);
    }

    @FXML
    public void handleOpenOutputFolder() {
        Path output = viewModel.outputFilePathProperty().get();
        if (output != null) {
            DesktopIntegrationService.openDirectory(output);
        }
    }
}
