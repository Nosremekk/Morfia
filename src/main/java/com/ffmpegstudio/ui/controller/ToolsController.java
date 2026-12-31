package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.AudioToolsOperation.AudioOutputFormat;
import com.ffmpegstudio.domain.model.ExtractFramesOperation.ImageFormat;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.domain.model.ImageConversionOperation.TargetImageFormat;
import com.ffmpegstudio.domain.model.PeriodicFramesOperation.ExtractionMode;
import com.ffmpegstudio.infrastructure.platform.DesktopIntegrationService;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.viewmodel.ToolsViewModel;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

public class ToolsController {
    private static final Logger logger = LoggerFactory.getLogger(ToolsController.class);

    @FXML private HBox sourceBox;
    @FXML private Label lblFileName;
    @FXML private Label lblMediaSummary;
    @FXML private Label lblDurationBadge;
    @FXML private Label lblToolsSummary;

    @FXML private TabPane toolsTabPane;

    // Audio Tab
    @FXML private ComboBox<AudioOutputFormat> cmbAudioFormat;
    @FXML private ComboBox<Integer> cmbAudioBitrate;
    @FXML private ComboBox<String> cmbAudioChannels;
    @FXML private ComboBox<String> cmbAudioSampleRate;
    @FXML private ComboBox<String> cmbAudioTracks;
    @FXML private Slider sliderVolume;
    @FXML private Label lblVolumeValue;
    @FXML private CheckBox chkLoudnorm;
    @FXML private Label lblWaveformStatus;
    @FXML private Canvas canvasWaveform;
    @FXML private Button btnPlayAudioPreview;
    @FXML private Button btnStopAudioPreview;

    // Trim Tab
    @FXML private TextField txtTrimStart;
    @FXML private TextField txtTrimEnd;
    @FXML private Label lblTrimDuration;
    @FXML private ToggleGroup trimModeGroup;
    @FXML private RadioButton rbTrimFast;
    @FXML private RadioButton rbTrimAccurate;
    @FXML private Label lblTrimExplainTitle;
    @FXML private Label lblTrimExplainDesc;
    @FXML private Label lblTrimPreviewStatus;
    @FXML private Button btnRefreshTrimPreview;
    @FXML private ImageView imgTrimStartPreview;
    @FXML private ImageView imgTrimEndPreview;
    @FXML private Button btnGenerateProxy;

    // GIF & Frames Tab
    @FXML private TextField txtGifStart;
    @FXML private ComboBox<Integer> cmbGifDuration;
    @FXML private ComboBox<Integer> cmbGifFps;
    @FXML private ComboBox<Integer> cmbGifWidth;
    @FXML private CheckBox chkGifPalette;
    @FXML private ImageView imgGifStartPreview;
    @FXML private Label lblGifPreviewStatus;
    @FXML private Button btnRefreshGifPreview;

    @FXML private TextField txtFrameTime;
    @FXML private ComboBox<ImageFormat> cmbFrameFormat;

    // Periodic Frames Section
    @FXML private ComboBox<ExtractionMode> cmbPeriodicMode;
    @FXML private Label lblPeriodicValue;
    @FXML private TextField txtPeriodicValue;
    @FXML private TextField txtPeriodicMaxFrames;
    @FXML private ComboBox<ImageFormat> cmbPeriodicFormat;
    @FXML private TextField txtPeriodicOutputDir;
    @FXML private Label lblPeriodicEstimate;
    @FXML private Button btnPeriodicQueue;
    @FXML private Button btnPeriodicExecute;

    // Image Conversion Tab
    @FXML private VBox imageDropBox;
    @FXML private Button btnClearImages;
    @FXML private Label lblImagesCount;
    @FXML private ListView<Path> lvImages;
    @FXML private ComboBox<TargetImageFormat> cmbImageFormat;
    @FXML private Slider sliderImageQuality;
    @FXML private Label lblImageQualityValue;
    @FXML private TextField txtImageWidth;
    @FXML private TextField txtImageHeight;
    @FXML private CheckBox chkImageKeepAspect;
    @FXML private CheckBox chkImageTransparency;
    @FXML private TextField txtImageOutputDir;
    @FXML private Button btnImageQueue;
    @FXML private Button btnImageExecute;

    // Common Output & Execution
    @FXML private TextField txtOutputPath;
    @FXML private TextField txtCommandPreview;
    @FXML private VBox progressCard;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnOpenOutput;
    @FXML private Button btnAudioQueue;
    @FXML private Button btnAudioExecute;
    @FXML private Button btnTrimQueue;
    @FXML private Button btnTrimExecute;
    @FXML private Button btnGifQueue;
    @FXML private Button btnGifExecute;
    @FXML private Button btnFrameQueue;
    @FXML private Button btnFrameExecute;

    private ToolsViewModel viewModel;
    private MainLayoutController mainController;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new ToolsViewModel(
                context.getAnalyzeMediaService(),
                context.getTranscodeMediaService(),
                context.getQueueService(),
                context.getSettingsService(),
                context.getCapabilitiesService(),
                context.getFilterPreviewService(),
                context.getMediaPreviewService()
        );

        setupComboBoxes();
        setupTooltips();
        setupImageListView();
        setupDragAndDrop();
        setupBindings();
        drawWaveform(new float[0]);
    }

    private void setupComboBoxes() {
        // Audio
        cmbAudioFormat.getItems().addAll(AudioOutputFormat.values());
        cmbAudioFormat.getSelectionModel().select(AudioOutputFormat.MP3);

        cmbAudioBitrate.getItems().addAll(64, 128, 192, 256, 320);
        cmbAudioBitrate.getSelectionModel().select(Integer.valueOf(192));

        cmbAudioChannels.getItems().addAll("Manter Original", "Estéreo (2.0)", "Mono (1.0)");
        cmbAudioChannels.getSelectionModel().selectFirst();

        cmbAudioSampleRate.getItems().addAll("Manter Original", "44100 Hz (CD)", "48000 Hz (Estúdio / Vídeo)");
        cmbAudioSampleRate.getSelectionModel().selectFirst();

        cmbAudioTracks.setItems(viewModel.getAudioTracksList());

        // GIF
        cmbGifDuration.getItems().addAll(1, 2, 3, 5, 8, 10, 15, 20);
        cmbGifDuration.getSelectionModel().select(Integer.valueOf(5));

        cmbGifFps.getItems().addAll(10, 12, 15, 20, 24, 30);
        cmbGifFps.getSelectionModel().select(Integer.valueOf(15));

        cmbGifWidth.getItems().addAll(320, 480, 640, 800);
        cmbGifWidth.getSelectionModel().select(Integer.valueOf(480));

        // Single Frame
        cmbFrameFormat.getItems().addAll(ImageFormat.values());
        cmbFrameFormat.getSelectionModel().select(ImageFormat.PNG);

        // Periodic Frames
        cmbPeriodicMode.getItems().addAll(ExtractionMode.values());
        cmbPeriodicMode.getSelectionModel().select(ExtractionMode.EVERY_N_SECONDS);

        cmbPeriodicFormat.getItems().addAll(ImageFormat.values());
        cmbPeriodicFormat.getSelectionModel().select(ImageFormat.PNG);

        // Image Conversion
        cmbImageFormat.getItems().addAll(TargetImageFormat.values());
        cmbImageFormat.getSelectionModel().select(TargetImageFormat.PNG);
    }

    private void setupTooltips() {
        chkLoudnorm.setTooltip(new Tooltip(
                "Normalização EBU R128 (loudnorm): mede e ajusta o volume percebido (-16 LUFS) em dois passos lineares, " +
                "mantendo falas e músicas equilibradas sem distorção."));
        rbTrimFast.setTooltip(new Tooltip(
                "Stream Copy (-c copy): copia os fluxos de vídeo e áudio sem recodificar. " +
                "É instantâneo e sem perda de qualidade, mas o corte se alinha ao quadro-chave (keyframe) mais próximo."));
        chkGifPalette.setTooltip(new Tooltip(
                "Otimização por paleta (palettegen + paletteuse): gera uma paleta personalizada de 256 cores " +
                "específica para o trecho, produzindo GIFs muito mais nítidos e com menos granulação."));
        cmbAudioSampleRate.setTooltip(new Tooltip(
                "Frequência de amostragem (Sample Rate): número de amostras de áudio por segundo. " +
                "44100 Hz é o padrão de música/CD; 48000 Hz é o padrão profissional de vídeo."));
        cmbAudioBitrate.setTooltip(new Tooltip(
                "Taxa de bits (Bitrate em kbps): controla a qualidade e o tamanho do áudio comprimido. " +
                "128-192 kbps é ideal para voz e uso geral; 256-320 kbps preserva máxima fidelidade musical."));
    }

    private void setupImageListView() {
        lvImages.setPlaceholder(UiComponents.createEmptyState(
                "Nenhuma imagem selecionada",
                "Clique em Selecionar Imagens ou arraste arquivos PNG, JPEG, WebP, BMP ou TIFF para cá."));
        lvImages.setItems(viewModel.getImageInputFiles());
        lvImages.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item.getFileName() != null ? item.getFileName().toString() : item.toString());
                    setTooltip(new Tooltip(item.toAbsolutePath().toString()));
                }
            }
        });
    }

    private void setupDragAndDrop() {
        sourceBox.setOnDragOver(event -> {
            if (event.getGestureSource() != sourceBox && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
                if (!sourceBox.getStyleClass().contains("dropzone-hover")) {
                    sourceBox.getStyleClass().add("dropzone-hover");
                }
            }
            event.consume();
        });

        sourceBox.setOnDragExited(event -> {
            sourceBox.getStyleClass().remove("dropzone-hover");
            event.consume();
        });

        sourceBox.setOnDragDropped(event -> {
            sourceBox.getStyleClass().remove("dropzone-hover");
            Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !db.getFiles().isEmpty()) {
                loadMedia(db.getFiles().get(0).toPath());
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });

        // Image batch drag-and-drop
        imageDropBox.setOnDragOver(event -> {
            if (event.getGestureSource() != imageDropBox && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
                if (!imageDropBox.getStyleClass().contains("dropzone-hover")) {
                    imageDropBox.getStyleClass().add("dropzone-hover");
                }
            }
            event.consume();
        });

        imageDropBox.setOnDragExited(event -> {
            imageDropBox.getStyleClass().remove("dropzone-hover");
            event.consume();
        });

        imageDropBox.setOnDragDropped(event -> {
            imageDropBox.getStyleClass().remove("dropzone-hover");
            Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !db.getFiles().isEmpty()) {
                List<Path> paths = db.getFiles().stream().map(File::toPath).toList();
                viewModel.addImageFiles(paths);
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private void setupBindings() {
        // Tab selection updates suggested output path and 1-line summary
        toolsTabPane.getSelectionModel().selectedIndexProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                viewModel.setActiveTabIndex(newV.intValue());
            }
        });

        lblToolsSummary.textProperty().bind(viewModel.summaryTextProperty());
        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());

        // Audio bindings
        cmbAudioFormat.valueProperty().bindBidirectional(viewModel.audioFormatProperty());
        cmbAudioFormat.valueProperty().addListener((obs, o, n) -> {
            viewModel.refreshSuggestedOutputPath();
            viewModel.refreshSummary();
        });
        cmbAudioBitrate.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                viewModel.audioBitrateProperty().set(newV);
                viewModel.refreshSummary();
            }
        });
        cmbAudioChannels.getSelectionModel().selectedIndexProperty().addListener((obs, oldV, newV) -> {
            int idx = newV.intValue();
            if (idx == 1) viewModel.audioChannelsProperty().set(2);
            else if (idx == 2) viewModel.audioChannelsProperty().set(1);
            else viewModel.audioChannelsProperty().set(null);
        });
        cmbAudioSampleRate.getSelectionModel().selectedIndexProperty().addListener((obs, oldV, newV) -> {
            int idx = newV.intValue();
            if (idx == 1) viewModel.audioSampleRateProperty().set(44100);
            else if (idx == 2) viewModel.audioSampleRateProperty().set(48000);
            else viewModel.audioSampleRateProperty().set(null);
        });
        cmbAudioTracks.disableProperty().bind(viewModel.hasAudioTracksProperty().not());
        cmbAudioTracks.getSelectionModel().selectedIndexProperty().addListener((obs, oldV, newV) -> {
            if (viewModel.hasAudioTracksProperty().get() && newV != null && newV.intValue() >= 0) {
                viewModel.selectedAudioTrackIndexProperty().set(newV.intValue());
            }
        });

        sliderVolume.valueProperty().addListener((obs, oldV, newV) -> {
            double vol = newV.doubleValue();
            viewModel.audioVolumeProperty().set(vol);
            lblVolumeValue.setText(String.format("%d%%", Math.round(vol * 100)));
            viewModel.refreshSummary();
        });
        chkLoudnorm.selectedProperty().bindBidirectional(viewModel.audioLoudnormProperty());
        chkLoudnorm.selectedProperty().addListener((obs, o, n) -> viewModel.refreshSummary());

        // Waveform & Audio Preview bindings
        lblWaveformStatus.textProperty().bind(viewModel.waveformStatusProperty());
        viewModel.waveformPeaksProperty().addListener((obs, oldPeaks, newPeaks) -> drawWaveform(newPeaks));
        btnPlayAudioPreview.disableProperty().bind(
                viewModel.currentMediaFileProperty().isNull().or(viewModel.hasAudioTracksProperty().not()));
        btnStopAudioPreview.disableProperty().bind(viewModel.audioPreviewPlayingProperty().not());

        // Trim bindings
        txtTrimStart.textProperty().bindBidirectional(viewModel.trimStartTimeProperty());
        txtTrimEnd.textProperty().bindBidirectional(viewModel.trimEndTimeProperty());
        lblTrimDuration.textProperty().bind(viewModel.trimDurationTextProperty());

        txtTrimStart.textProperty().addListener((obs, oldV, newV) -> viewModel.updateTrimDuration());
        txtTrimEnd.textProperty().addListener((obs, oldV, newV) -> viewModel.updateTrimDuration());

        rbTrimAccurate.selectedProperty().addListener((obs, oldV, accurate) -> {
            viewModel.trimAccurateReencodeProperty().set(Boolean.TRUE.equals(accurate));
            if (Boolean.TRUE.equals(accurate)) {
                lblTrimExplainTitle.setText("Corte Exato (no segundo exato):");
                lblTrimExplainDesc.setText("Reprocessa o trecho selecionado para garantir início e fim exatos no segundo escolhido.");
            } else {
                lblTrimExplainTitle.setText("Corte Instantâneo (sem perda de qualidade):");
                lblTrimExplainDesc.setText("Conclui em segundos sem reconverter o vídeo. O corte é ajustado ao quadro-chave mais próximo.");
            }
            viewModel.refreshSuggestedOutputPath();
            viewModel.refreshSummary();
        });

        imgTrimStartPreview.imageProperty().bind(viewModel.trimStartPreviewImageProperty());
        imgTrimEndPreview.imageProperty().bind(viewModel.trimEndPreviewImageProperty());
        lblTrimPreviewStatus.textProperty().bind(viewModel.trimPreviewStatusProperty());
        btnRefreshTrimPreview.disableProperty().bind(viewModel.currentMediaFileProperty().isNull());
        btnGenerateProxy.disableProperty().bind(
                viewModel.currentMediaFileProperty().isNull()
                        .or(viewModel.proxyGeneratingProperty())
                        .or(viewModel.isProcessingProperty()));

        viewModel.lastGeneratedProxyProperty().addListener((obs, oldV, proxyPath) -> {
            if (proxyPath != null) {
                DesktopIntegrationService.openDirectory(proxyPath);
            }
        });

        // GIF bindings
        txtGifStart.textProperty().bindBidirectional(viewModel.gifStartTimeProperty());
        txtGifStart.textProperty().addListener((obs, o, n) -> viewModel.refreshSummary());
        cmbGifDuration.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                viewModel.gifDurationSecProperty().set(newV);
                viewModel.refreshSummary();
            }
        });
        cmbGifFps.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                viewModel.gifFpsProperty().set(newV);
                viewModel.refreshSummary();
            }
        });
        cmbGifWidth.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                viewModel.gifWidthProperty().set(newV);
                viewModel.refreshSummary();
            }
        });
        chkGifPalette.selectedProperty().bindBidirectional(viewModel.gifPaletteOptimizationProperty());
        chkGifPalette.selectedProperty().addListener((obs, o, n) -> viewModel.refreshSummary());
        imgGifStartPreview.imageProperty().bind(viewModel.gifStartPreviewImageProperty());
        lblGifPreviewStatus.textProperty().bind(viewModel.gifPreviewStatusProperty());
        btnRefreshGifPreview.disableProperty().bind(viewModel.currentMediaFileProperty().isNull());

        // Single Frame bindings
        txtFrameTime.textProperty().bindBidirectional(viewModel.frameTimestampProperty());
        cmbFrameFormat.valueProperty().bindBidirectional(viewModel.frameFormatProperty());

        // Periodic Frames bindings
        cmbPeriodicMode.valueProperty().bindBidirectional(viewModel.periodicModeProperty());
        cmbPeriodicMode.valueProperty().addListener((obs, o, mode) -> {
            if (mode == ExtractionMode.TARGET_FPS) {
                lblPeriodicValue.setText("Taxa (FPS):");
                txtPeriodicValue.setPromptText("1.0");
            } else {
                lblPeriodicValue.setText("Intervalo (segundos):");
                txtPeriodicValue.setPromptText("2.0");
            }
            viewModel.updatePeriodicEstimate();
        });
        txtPeriodicValue.textProperty().bindBidirectional(viewModel.periodicValueTextProperty());
        txtPeriodicMaxFrames.textProperty().bindBidirectional(viewModel.periodicMaxFramesTextProperty());
        cmbPeriodicFormat.valueProperty().bindBidirectional(viewModel.periodicFormatProperty());
        txtPeriodicOutputDir.textProperty().bindBidirectional(viewModel.periodicOutputDirProperty());
        lblPeriodicEstimate.textProperty().bind(viewModel.periodicEstimateTextProperty());

        txtPeriodicValue.textProperty().addListener((obs, o, n) -> viewModel.updatePeriodicEstimate());
        txtPeriodicMaxFrames.textProperty().addListener((obs, o, n) -> viewModel.updatePeriodicEstimate());

        // Image Conversion bindings
        cmbImageFormat.valueProperty().bindBidirectional(viewModel.imageTargetFormatProperty());
        cmbImageFormat.valueProperty().addListener((obs, o, n) -> viewModel.refreshSummary());
        sliderImageQuality.valueProperty().addListener((obs, o, newV) -> {
            int q = (int) Math.round(newV.doubleValue());
            viewModel.imageQualityProperty().set(q);
            lblImageQualityValue.setText(q + "%");
            viewModel.refreshSummary();
        });
        txtImageWidth.textProperty().bindBidirectional(viewModel.imageTargetWidthTextProperty());
        txtImageHeight.textProperty().bindBidirectional(viewModel.imageTargetHeightTextProperty());
        txtImageWidth.textProperty().addListener((obs, o, n) -> viewModel.refreshSummary());
        txtImageHeight.textProperty().addListener((obs, o, n) -> viewModel.refreshSummary());
        chkImageKeepAspect.selectedProperty().bindBidirectional(viewModel.imageKeepAspectRatioProperty());
        chkImageTransparency.selectedProperty().bindBidirectional(viewModel.imagePreserveTransparencyProperty());
        txtImageOutputDir.textProperty().bindBidirectional(viewModel.imageOutputDirProperty());

        viewModel.getImageInputFiles().addListener((ListChangeListener<Path>) c ->
                lblImagesCount.setText(viewModel.getImageInputFiles().size() + " imagem(ns)"));

        BooleanBinding imageActionDisabled = viewModel.isProcessingProperty()
                .or(Bindings.isEmpty(viewModel.getImageInputFiles()));
        btnImageQueue.disableProperty().bind(imageActionDisabled);
        btnImageExecute.disableProperty().bind(imageActionDisabled);
        btnClearImages.disableProperty().bind(Bindings.isEmpty(viewModel.getImageInputFiles()));

        // Common bindings
        txtCommandPreview.textProperty().bind(viewModel.commandPreviewProperty());
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());

        BooleanBinding actionDisabled = viewModel.isProcessingProperty().or(viewModel.currentMediaFileProperty().isNull());
        btnAudioQueue.disableProperty().bind(actionDisabled);
        btnAudioExecute.disableProperty().bind(actionDisabled);
        btnTrimQueue.disableProperty().bind(actionDisabled);
        btnTrimExecute.disableProperty().bind(actionDisabled);
        btnGifQueue.disableProperty().bind(actionDisabled);
        btnGifExecute.disableProperty().bind(actionDisabled);
        btnFrameQueue.disableProperty().bind(actionDisabled);
        btnFrameExecute.disableProperty().bind(actionDisabled);
        btnPeriodicQueue.disableProperty().bind(actionDisabled);
        btnPeriodicExecute.disableProperty().bind(actionDisabled);

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && sourceBox.getScene() != null
                    && sourceBox.getScene().getWindow() != null
                    && sourceBox.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        viewModel.isProcessingProperty().addListener((obs, oldV, processing) -> {
            progressCard.setVisible(processing || viewModel.operationSuccessProperty().get());
            progressCard.setManaged(processing || viewModel.operationSuccessProperty().get());
            btnCancel.setVisible(processing);
            btnCancel.setManaged(processing);
        });

        viewModel.operationSuccessProperty().addListener((obs, oldV, success) -> {
            boolean done = Boolean.TRUE.equals(success);
            btnOpenOutput.setVisible(done);
            btnOpenOutput.setManaged(done);
            if (done) {
                progressCard.setVisible(true);
                progressCard.setManaged(true);
            }
        });

        viewModel.currentMediaFileProperty().addListener((obs, oldV, media) -> {
            if (media != null) {
                lblFileName.setText(media.path().getFileName().toString());
                if (media.metadata() != null) {
                    lblDurationBadge.setText(FormatUtils.formatDuration(media.metadata().duration()));
                    String summary = String.format("%s • %s",
                            media.metadata().formatName() != null ? media.metadata().formatName().toUpperCase() : "Mídia",
                            FormatUtils.formatFileSize(media.metadata().sizeBytes()));
                    lblMediaSummary.setText(summary);
                }
            }
        });
    }

    private void drawWaveform(float[] peaks) {
        if (canvasWaveform == null) return;
        double w = canvasWaveform.getWidth();
        double h = canvasWaveform.getHeight();
        GraphicsContext gc = canvasWaveform.getGraphicsContext2D();

        gc.setFill(Color.web("#0E120F"));
        gc.fillRect(0, 0, w, h);

        double midY = h / 2.0;
        gc.setStroke(Color.web("#2D352E"));
        gc.setLineWidth(1.0);
        gc.strokeLine(0, midY, w, midY);

        if (peaks == null || peaks.length == 0) {
            return;
        }

        double step = w / peaks.length;
        double barWidth = Math.max(1.5, step - 1.0);
        gc.setFill(Color.web("#A9C489"));

        for (int i = 0; i < peaks.length; i++) {
            float amp = Math.clamp(peaks[i], 0.0f, 1.0f);
            double barHalf = Math.max(1.0, amp * (midY - 4.0));
            double x = i * step;
            gc.fillRect(x, midY - barHalf, barWidth, barHalf * 2.0);
        }
    }

    public void loadMedia(Path path) {
        viewModel.loadMedia(path);
    }

    @FXML
    public void handleSelectFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo Multimídia");
        File file = chooser.showOpenDialog(sourceBox.getScene().getWindow());
        if (file != null) {
            loadMedia(file.toPath());
        }
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Definir Arquivo de Saída");
        String current = viewModel.outputPathProperty().get();
        if (current != null && !current.isBlank()) {
            try {
                Path p = Path.of(current.trim());
                if (p.getParent() != null && p.getParent().toFile().isDirectory()) {
                    chooser.setInitialDirectory(p.getParent().toFile());
                }
                if (p.getFileName() != null) {
                    chooser.setInitialFileName(p.getFileName().toString());
                }
            } catch (Exception ignored) {
            }
        }
        File file = chooser.showSaveDialog(sourceBox.getScene().getWindow());
        if (file != null) {
            viewModel.setCustomOutputPath(file.toPath());
        }
    }

    @FXML
    public void handlePlayAudioPreview() {
        viewModel.playAudioPreview();
    }

    @FXML
    public void handleStopAudioPreview() {
        viewModel.stopAudioPreview();
    }

    @FXML
    public void handleAudioExecute() {
        viewModel.executeAudioOperation();
    }

    @FXML
    public void handleAudioAddToQueue() {
        viewModel.addAudioToQueue();
    }

    @FXML
    public void handleRefreshTrimPreview() {
        viewModel.refreshTrimPreviews();
    }

    @FXML
    public void handleGenerateProxy() {
        viewModel.generateProxyVideo();
    }

    @FXML
    public void handleTrimExecute() {
        viewModel.executeTrimOperation();
    }

    @FXML
    public void handleTrimAddToQueue() {
        viewModel.addTrimToQueue();
    }

    @FXML
    public void handleRefreshGifPreview() {
        viewModel.refreshGifPreview();
    }

    @FXML
    public void handleGifExecute() {
        viewModel.executeGifOperation();
    }

    @FXML
    public void handleGifAddToQueue() {
        viewModel.addGifToQueue();
    }

    @FXML
    public void handleFrameExecute() {
        viewModel.executeFrameOperation();
    }

    @FXML
    public void handleFrameAddToQueue() {
        viewModel.addFrameToQueue();
    }

    @FXML
    public void handleBrowsePeriodicDir() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Selecionar Pasta de Saída dos Frames");
        File dir = chooser.showDialog(sourceBox.getScene().getWindow());
        if (dir != null) {
            viewModel.periodicOutputDirProperty().set(dir.getAbsolutePath());
        }
    }

    @FXML
    public void handlePeriodicExecute() {
        viewModel.executePeriodicFramesOperation();
    }

    @FXML
    public void handlePeriodicAddToQueue() {
        viewModel.addPeriodicFramesToQueue();
    }

    @FXML
    public void handleSelectImages() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Imagens para Converter");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Imagens", "*.png", "*.jpg", "*.jpeg", "*.webp", "*.bmp", "*.tif", "*.tiff"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        List<File> files = chooser.showOpenMultipleDialog(sourceBox.getScene().getWindow());
        if (files != null && !files.isEmpty()) {
            viewModel.addImageFiles(files.stream().map(File::toPath).toList());
        }
    }

    @FXML
    public void handleClearImages() {
        viewModel.clearImageFiles();
    }

    @FXML
    public void handleBrowseImageOutputDir() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Selecionar Pasta de Saída das Imagens");
        File dir = chooser.showDialog(sourceBox.getScene().getWindow());
        if (dir != null) {
            viewModel.imageOutputDirProperty().set(dir.getAbsolutePath());
        }
    }

    @FXML
    public void handleImageExecute() {
        viewModel.executeImageConversion();
    }

    @FXML
    public void handleImageAddToQueue() {
        viewModel.addImageConversionToQueue();
    }

    @FXML
    public void handleCancel() {
        viewModel.cancelOperation();
    }

    @FXML
    public void handleOpenOutput() {
        Path path = viewModel.lastGeneratedOutputProperty().get();
        if (path != null) {
            DesktopIntegrationService.openDirectory(path);
        }
    }
}
