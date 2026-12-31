package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.AudioCodecOption;
import com.ffmpegstudio.domain.model.ContainerFormat;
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
import com.ffmpegstudio.ui.viewmodel.ConverterViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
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

public class ConverterController {
    private static final Logger logger = LoggerFactory.getLogger(ConverterController.class);

    @FXML private VBox mediaDropZone;
    @FXML private ImageView imgThumbnail;
    @FXML private Label lblMediaTitle;
    @FXML private Label lblMediaDetails;
    @FXML private Label lblVideoDetails;
    @FXML private Label lblAudioDetails;
    @FXML private ProgressIndicator inspectProgress;
    @FXML private Button btnSelectInput;

    @FXML private ComboBox<ContainerFormat> comboContainer;
    @FXML private ComboBox<VideoCodecOption> comboVideoCodec;
    @FXML private ComboBox<AudioCodecOption> comboAudioCodec;
    @FXML private ComboBox<PresetSpeed> comboPreset;
    @FXML private ComboBox<ResolutionPreset> comboResolution;
    @FXML private ComboBox<com.ffmpegstudio.domain.model.ConversionPreset> comboPresets;
    @FXML private Button btnSavePreset;
    @FXML private Slider sliderCrf;
    @FXML private Label lblCrfValue;
    @FXML private Label lblCrfLegend;

    @FXML private TextField txtOutputPath;
    @FXML private Button btnBrowseOutput;
    @FXML private TextArea txtPreviewCommand;
    @FXML private Label lblOperationSummary;

    @FXML private VBox progressSection;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblProgressPercent;
    @FXML private Label lblFps;
    @FXML private Label lblSpeed;
    @FXML private Label lblEta;
    @FXML private Label lblStatus;
    @FXML private Button btnAddToQueue;
    @FXML private Button btnConvert;
    @FXML private Button btnCancel;

    @FXML private HBox resultBox;
    @FXML private Label lblResultSummary;
    @FXML private Button btnOpenFile;
    @FXML private Button btnOpenFolder;

    @FXML private ListView<String> listLogs;
    @FXML private VBox logsContainer;

    private ConverterViewModel viewModel;
    private MainLayoutController mainController;

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new ConverterViewModel(
                context.getAnalyzeMediaService(),
                context.getTranscodeMediaService(),
                context.getSettingsService(),
                context.getPresetService(),
                context.getQueueService()
        );

        // Bindings for Media Info
        lblMediaTitle.textProperty().bind(viewModel.mediaTitleProperty());
        lblMediaDetails.textProperty().bind(viewModel.mediaDetailsProperty());
        lblVideoDetails.textProperty().bind(viewModel.videoDetailsProperty());
        lblAudioDetails.textProperty().bind(viewModel.audioDetailsProperty());

        inspectProgress.visibleProperty().bind(viewModel.isInspectingProperty());
        inspectProgress.managedProperty().bind(viewModel.isInspectingProperty());

        // Setup Dropdown Combos
        comboContainer.getItems().setAll(ContainerFormat.values());
        comboContainer.valueProperty().bindBidirectional(viewModel.selectedContainerProperty());

        comboVideoCodec.getItems().setAll(VideoCodecOption.values());
        comboVideoCodec.valueProperty().bindBidirectional(viewModel.selectedVideoCodecProperty());

        comboAudioCodec.getItems().setAll(AudioCodecOption.values());
        comboAudioCodec.valueProperty().bindBidirectional(viewModel.selectedAudioCodecProperty());

        comboPreset.getItems().setAll(PresetSpeed.values());
        comboPreset.valueProperty().bindBidirectional(viewModel.selectedPresetProperty());

        comboResolution.getItems().setAll(ResolutionPreset.values());
        comboResolution.valueProperty().bindBidirectional(viewModel.selectedResolutionProperty());

        // CRF slider
        sliderCrf.setValue(viewModel.crfValueProperty().get());
        sliderCrf.valueProperty().addListener((obs, o, n) -> {
            if (n != null) {
                int val = (int) Math.round(n.doubleValue());
                if (viewModel.crfValueProperty().get() != val) {
                    viewModel.crfValueProperty().set(val);
                }
                updateCrfLabels(val);
            }
        });
        viewModel.crfValueProperty().addListener((obs, o, n) -> {
            if (n != null) {
                int val = n.intValue();
                if ((int) Math.round(sliderCrf.getValue()) != val) {
                    sliderCrf.setValue(val);
                }
                updateCrfLabels(val);
            }
        });
        updateCrfLabels(viewModel.crfValueProperty().get());

        // Output destination, summary & command preview
        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());
        txtPreviewCommand.textProperty().bind(viewModel.previewCommandProperty());
        if (lblOperationSummary != null) {
            lblOperationSummary.textProperty().bind(viewModel.operationSummaryProperty());
        }

        // Video thumbnail loader
        viewModel.currentMediaFileProperty().addListener((obs, oldV, media) -> updateVideoThumbnail(media));

        // Progress bindings
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());
        lblProgressPercent.textProperty().bind(viewModel.progressTextProperty());
        lblFps.textProperty().bind(viewModel.fpsTextProperty());
        lblSpeed.textProperty().bind(viewModel.speedTextProperty());
        lblEta.textProperty().bind(viewModel.etaTextProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());

        btnConvert.disableProperty().bind(viewModel.isTranscodingProperty().or(viewModel.isMediaLoadedProperty().not()));
        btnCancel.disableProperty().bind(viewModel.isTranscodingProperty().not());
        btnAddToQueue.disableProperty().bind(viewModel.isTranscodingProperty().or(viewModel.isMediaLoadedProperty().not()));

        if (resultBox != null) {
            resultBox.visibleProperty().bind(viewModel.conversionSuccessProperty());
            resultBox.managedProperty().bind(viewModel.conversionSuccessProperty());
        }
        viewModel.lastOutputPathProperty().addListener((obs, oldV, newPath) -> {
            if (lblResultSummary != null) {
                if (newPath != null && newPath.getFileName() != null) {
                    lblResultSummary.setText("Salvo em: " + newPath.getFileName());
                } else {
                    lblResultSummary.setText("Arquivo convertido com sucesso.");
                }
            }
        });

        // Presets
        com.ffmpegstudio.ui.component.UiComponents.configurePresetComboBox(comboPresets);
        comboPresets.setItems(viewModel.getAvailablePresets());
        comboPresets.getSelectionModel().selectedItemProperty().addListener((obs, oldV, preset) -> {
            if (preset != null) {
                viewModel.applyPreset(preset);
            }
        });

        // Logs
        listLogs.setItems(viewModel.getLogLines());

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && mediaDropZone.getScene() != null
                    && mediaDropZone.getScene().getWindow() != null
                    && mediaDropZone.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        setupIcons();
        setupTooltips();
        setupDragAndDrop();
    }

    private void setupTooltips() {
        sliderCrf.setTooltip(new Tooltip(
                "Controla a qualidade do vídeo (CRF). Valores menores geram melhor qualidade e arquivos maiores; 18 a 24 é o intervalo mais equilibrado."));
        comboVideoCodec.setTooltip(new Tooltip(
                "Define o codificador de vídeo. H.264 oferece máxima compatibilidade; H.265 compacta mais mantendo a qualidade."));
        comboAudioCodec.setTooltip(new Tooltip(
                "Define o formato de áudio. AAC é o padrão mais compatível; 'Stream Copy' mantém o áudio original sem recodificar."));
        comboPreset.setTooltip(new Tooltip(
                "Controla o equilíbrio entre velocidade e compressão. Perfis mais lentos geram arquivos menores com a mesma qualidade."));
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

    private void updateCrfLabels(int val) {
        lblCrfValue.setText(String.valueOf(val));
        if (lblCrfLegend != null) {
            lblCrfLegend.setText("Melhor qualidade ← (" + val + ") → Menor arquivo");
        }
    }

    private void setupIcons() {
        btnConvert.setGraphic(IconHelper.createIcon(IconHelper.ICON_PLAY, "button-icon", 0.8));
        btnCancel.setGraphic(IconHelper.createIcon(IconHelper.ICON_STOP, "button-icon", 0.8));
        btnSelectInput.setGraphic(IconHelper.createIcon(IconHelper.ICON_FOLDER, "button-icon", 0.8));
        if (btnOpenFile != null) {
            btnOpenFile.setGraphic(IconHelper.createIcon(IconHelper.ICON_PLAY, "button-icon", 0.8));
        }
        if (btnOpenFolder != null) {
            btnOpenFolder.setGraphic(IconHelper.createIcon(IconHelper.ICON_FOLDER, "button-icon", 0.8));
        }
    }

    private void setupDragAndDrop() {
        mediaDropZone.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles()) {
                if (!mediaDropZone.getStyleClass().contains("drag-over")) {
                    mediaDropZone.getStyleClass().add("drag-over");
                }
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        mediaDropZone.setOnDragExited(event -> {
            mediaDropZone.getStyleClass().remove("drag-over");
            event.consume();
        });

        mediaDropZone.setOnDragDropped(event -> {
            mediaDropZone.getStyleClass().remove("drag-over");
            var db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !db.getFiles().isEmpty()) {
                File file = db.getFiles().get(0);
                loadMedia(file.toPath());
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    @FXML
    public void onSelectInput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo para Converter");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Arquivos de Mídia", "*.mp4", "*.mkv", "*.mov", "*.avi", "*.webm", "*.flv", "*.mp3", "*.wav"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        File selected = chooser.showOpenDialog(mediaDropZone.getScene().getWindow());
        if (selected != null) {
            loadMedia(selected.toPath());
        }
    }

    public void loadMedia(Path path) {
        viewModel.loadMediaFile(path);
    }

    @FXML
    public void onBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Arquivo Convertido Como");
        ContainerFormat c = viewModel.selectedContainerProperty().get();
        String ext = "*." + (c != null ? c.extension() : "mp4");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Formato de Saída (" + ext + ")", ext));

        File currentOut = new File(txtOutputPath.getText());
        if (currentOut.getParentFile() != null && currentOut.getParentFile().exists()) {
            chooser.setInitialDirectory(currentOut.getParentFile());
            chooser.setInitialFileName(currentOut.getName());
        }

        File selected = chooser.showSaveDialog(txtOutputPath.getScene().getWindow());
        if (selected != null) {
            txtOutputPath.setText(selected.getAbsolutePath());
        }
    }

    @FXML
    public void onSavePreset() {
        TextInputDialog dialog = new TextInputDialog();
        FFmpegStudioApp.applyActiveTheme(dialog.getDialogPane());
        dialog.setTitle("Salvar Preset Personalizado");
        dialog.setHeaderText("Salvar configurações atuais como preset");
        dialog.setContentText("Nome do preset:");
        Optional<String> result = dialog.showAndWait();
        if (result.isPresent() && !result.get().isBlank()) {
            var saved = viewModel.saveCurrentAsPreset(result.get().trim());
            if (saved != null) {
                comboPresets.getSelectionModel().select(saved);
            }
        }
    }

    @FXML
    public void onStartConversion() {
        if (!confirmOverwriteIfNeeded()) {
            return;
        }
        viewModel.startConversion();
    }

    private boolean confirmOverwriteIfNeeded() {
        MediaFile media = viewModel.currentMediaFileProperty().get();
        String rawOut = viewModel.outputPathProperty().get();
        if (media == null || rawOut == null || rawOut.isBlank()) {
            return true;
        }
        Path inPath = media.path().toAbsolutePath().normalize();
        Path outPath;
        try {
            outPath = Path.of(rawOut.trim()).toAbsolutePath().normalize();
        } catch (Exception e) {
            return true;
        }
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
            viewModel.outputPathProperty().set(uniquePath.toAbsolutePath().toString());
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
    public void onAddToQueue() {
        viewModel.addToQueue();
    }

    @FXML
    public void onCancelConversion() {
        viewModel.cancelConversion();
    }

    @FXML
    public void onOpenOutputFile() {
        Path output = resolveOutputPath();
        if (output == null || !Files.exists(output)) {
            return;
        }
        openFileSafely(output);
    }

    @FXML
    public void onOpenOutputFolder() {
        Path output = resolveOutputPath();
        if (output != null) {
            DesktopIntegrationService.openDirectory(output);
        }
    }

    private Path resolveOutputPath() {
        Path last = viewModel.lastOutputPathProperty().get();
        if (last != null) {
            return last;
        }
        String raw = viewModel.outputPathProperty().get();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Path.of(raw.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private void openFileSafely(Path target) {
        AsyncHelper.runAsync(() -> {
            PlatformInfo platform = PlatformInfo.detect();
            try {
                if (platform.isLinux()) {
                    new ProcessBuilder(List.of("xdg-open", target.toAbsolutePath().toString())).start();
                    return;
                }
                if (platform.isMacOs()) {
                    new ProcessBuilder(List.of("open", target.toAbsolutePath().toString())).start();
                    return;
                }
            } catch (Exception e) {
                logger.debug("Native file open failed for {}, trying AWT Desktop fallback", target, e);
            }
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(target.toFile());
                }
            } catch (Exception e) {
                logger.warn("Unable to open file {}", target, e);
            }
        }, null, null);
    }

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }
}
