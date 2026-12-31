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
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.CompressionViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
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
import java.util.List;

public class CompressionController {
    private static final Logger logger = LoggerFactory.getLogger(CompressionController.class);

    @FXML private VBox dropZone;
    @FXML private VBox mediaInfoCard;
    @FXML private Label lblFileName;
    @FXML private Label lblOriginalSize;
    @FXML private Label lblMediaResolution;
    @FXML private Label lblMediaDuration;
    @FXML private Label lblMediaVideoCodec;
    @FXML private Label lblMediaAudioCodec;

    @FXML private Button btnProfileLight;
    @FXML private Button btnProfileBalanced;
    @FXML private Button btnProfileAggressive;

    @FXML private Slider sliderCrf;
    @FXML private Label lblCrfValue;
    @FXML private Label lblCrfLegend;
    @FXML private ComboBox<VideoCodecOption> cmbVideoCodec;
    @FXML private ComboBox<PresetSpeed> cmbSpeed;
    @FXML private ComboBox<ResolutionPreset> cmbResolution;
    @FXML private ComboBox<Integer> cmbAudioBitrate;

    @FXML private TextField txtOutputPath;
    @FXML private TextField txtCommandPreview;

    @FXML private VBox progressCard;
    @FXML private Label lblProgressTitle;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Label lblFps;
    @FXML private Label lblSpeed;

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
        setupIcons();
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
        dropZone.setOnDragOver(event -> {
            if (event.getGestureSource() != dropZone && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        dropZone.setOnDragDropped(event -> {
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

        // Command Preview
        txtCommandPreview.textProperty().bind(viewModel.commandPreviewProperty());

        // Processing & Progress
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());
        lblFps.textProperty().bind(viewModel.currentFpsProperty());
        lblSpeed.textProperty().bind(viewModel.currentSpeedProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());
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
    public void handleCompress() {
        viewModel.startCompression();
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
