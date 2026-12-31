package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.FilterOperation;
import com.ffmpegstudio.domain.model.filter.AudioFilters;
import com.ffmpegstudio.domain.model.filter.MediaFilter;
import com.ffmpegstudio.domain.model.filter.VideoFilters;
import com.ffmpegstudio.domain.model.filter.VideoFilters.RotationAngle;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.FiltersViewModel;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class FiltersController {

    @FXML private BorderPane rootPane;
    @FXML private HBox mediaCard;
    @FXML private Label lblMediaName;
    @FXML private Label lblImpact;
    @FXML private Slider sliderTimestamp;
    @FXML private Label lblTimestamp;
    @FXML private ImageView imgBefore;
    @FXML private ImageView imgAfter;
    @FXML private Label lblPreviewNotice;

    @FXML private ComboBox<String> cmbFilterPreset;
    @FXML private VBox boxParam1;
    @FXML private VBox boxParam2;
    @FXML private VBox boxParam3;
    @FXML private VBox boxParam4;
    @FXML private Label lblParam1;
    @FXML private Label lblParam2;
    @FXML private Label lblParam3;
    @FXML private Label lblParam4;
    @FXML private TextField txtParam1;
    @FXML private TextField txtParam2;
    @FXML private TextField txtParam3;
    @FXML private TextField txtParam4;
    @FXML private Label lblParamHint;

    @FXML private ListView<MediaFilter> lvFilterChain;
    @FXML private Button btnRevertFilters;
    @FXML private Label lblValidation;
    @FXML private TextArea txtCommandPreview;
    @FXML private TextField txtOutputPath;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnQueue;
    @FXML private Button btnExecute;

    private FiltersViewModel viewModel;
    private MainLayoutController mainController;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    public void loadMedia(java.nio.file.Path path) {
        viewModel.loadMedia(path);
    }

    @FXML
    public void initialize() {
        AppContext ctx = AppContext.getInstance();
        viewModel = new FiltersViewModel(
                ctx.getAnalyzeMediaService(),
                ctx.getTranscodeMediaService(),
                ctx.getQueueService(),
                ctx.getSettingsService(),
                ctx.getCapabilitiesService(),
                ctx.getFilterPreviewService()
        );

        cmbFilterPreset.getItems().addAll(
                "Resize (Largura)",
                "Crop (W, H, X, Y)",
                "Pad (W, H)",
                "Rotação 90° Horário",
                "Rotação 90° Anti-horário",
                "Rotação 180°",
                "Espelhar Horizontal",
                "Espelhar Vertical",
                "Proporção DAR (16/9)",
                "Cor (Brilho, Contraste, Sat, Gamma)",
                "Escala de Cinza",
                "Nitidez (Sharpen)",
                "Desfoque (Blur)",
                "Redução de Ruído",
                "Desentrelaçamento (YADIF)",
                "Alterar FPS",
                "Velocidade Vídeo (Multiplier)",
                "Fade In Vídeo (Início, Duração)",
                "Fade Out Vídeo (Início, Duração)",
                "Reverter Vídeo (Clipes curtos!)",
                "Áudio: Volume (Multiplier)",
                "Áudio: Velocidade (Multiplier)",
                "Áudio: Fade In (Início, Duração)",
                "Áudio: Fade Out (Início, Duração)",
                "Áudio: Equalizador (Graves, Médios, Agudos)",
                "Áudio: Normalização EBU R128",
                "Áudio: Mono (1.0)",
                "Áudio: Estéreo (2.0)"
        );
        cmbFilterPreset.getSelectionModel().selectFirst();
        cmbFilterPreset.valueProperty().addListener((obs, o, sel) -> updateParamDefaults(sel));
        updateParamDefaults(cmbFilterPreset.getValue());

        sliderTimestamp.maxProperty().bind(viewModel.maxDurationSecProperty());
        sliderTimestamp.valueProperty().bindBidirectional(viewModel.previewTimestampSecProperty());
        viewModel.previewTimestampSecProperty().addListener((obs, o, val) ->
                lblTimestamp.setText(String.format(Locale.US, "%.1fs", val.doubleValue())));

        imgBefore.imageProperty().bind(viewModel.beforeImageProperty());
        imgAfter.imageProperty().bind(viewModel.afterImageProperty());
        lblPreviewNotice.textProperty().bind(viewModel.previewNoticeProperty());

        lblImpact.textProperty().bind(viewModel.impactSummaryProperty());
        lblValidation.textProperty().bind(viewModel.validationSummaryProperty());
        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());

        viewModel.currentMediaProperty().addListener((obs, o, mf) -> {
            if (mf != null) lblMediaName.setText(mf.fileName());
            refreshCommandPreview();
        });
        viewModel.outputPathProperty().addListener((obs, o, n) -> refreshCommandPreview());
        viewModel.getFilterChain().addListener((ListChangeListener<MediaFilter>) c -> refreshCommandPreview());

        btnExecute.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaProperty().isNull()));
        btnQueue.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaProperty().isNull()));
        if (btnRevertFilters != null) {
            btnRevertFilters.disableProperty().bind(viewModel.isProcessingProperty());
        }

        viewModel.isProcessingProperty().addListener((obs, o, proc) -> {
            btnCancel.setVisible(proc);
            btnCancel.setManaged(proc);
        });

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && lvFilterChain.getScene() != null
                    && lvFilterChain.getScene().getWindow() != null
                    && lvFilterChain.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        lvFilterChain.setPlaceholder(UiComponents.createEmptyState(
                "Nenhum filtro na cadeia",
                "Escolha um filtro acima e clique em Adicionar para montar o pipeline de efeitos."));
        lvFilterChain.setItems(viewModel.getFilterChain());
        lvFilterChain.setCellFactory(param -> new FilterCell());
        setupDragAndDrop();
        refreshCommandPreview();
    }

    private void setupDragAndDrop() {
        if (rootPane == null) return;
        rootPane.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        rootPane.setOnDragEntered(e -> {
            if (e.getDragboard().hasFiles() && mediaCard != null) {
                if (!mediaCard.getStyleClass().contains("dropzone-hover")) {
                    mediaCard.getStyleClass().add("dropzone-hover");
                }
            }
        });
        rootPane.setOnDragExited(e -> {
            if (mediaCard != null) {
                mediaCard.getStyleClass().remove("dropzone-hover");
            }
        });
        rootPane.setOnDragDropped(e -> {
            if (mediaCard != null) {
                mediaCard.getStyleClass().remove("dropzone-hover");
            }
            if (e.getDragboard().hasFiles()) {
                e.getDragboard().getFiles().stream()
                        .filter(File::isFile)
                        .findFirst()
                        .ifPresent(file -> {
                            viewModel.loadMedia(file.toPath());
                            e.setDropCompleted(true);
                        });
                e.consume();
            }
        });
    }

    private void refreshCommandPreview() {
        if (txtCommandPreview == null) return;
        if (viewModel.getFilterChain().isEmpty()) {
            txtCommandPreview.setText("Adicione pelo menos um filtro para visualizar o comando FFmpeg.");
            return;
        }
        String outRaw = viewModel.outputPathProperty().get();
        Path outPath = (outRaw != null && !outRaw.isBlank()) ? Path.of(outRaw.trim()) : Path.of("output_filtered.mp4");
        FilterOperation op = new FilterOperation(viewModel.getFilterChain(), ConversionSettings.defaultMp4());
        List<String> cmd = op.buildCommand("ffmpeg", viewModel.currentMediaProperty().get(), outPath, false);
        txtCommandPreview.setText(String.join(" ", cmd));
    }

    private void configureParam(VBox box, Label label, TextField field,
                                String labelText, String defaultValue, String promptText) {
        boolean visible = labelText != null;
        box.setVisible(visible);
        box.setManaged(visible);
        if (visible) {
            label.setText(labelText);
            field.setText(defaultValue != null ? defaultValue : "");
            field.setPromptText(promptText != null ? promptText : "");
        } else {
            field.clear();
            field.setPromptText("");
        }
    }

    private void hideAllParams() {
        configureParam(boxParam1, lblParam1, txtParam1, null, null, null);
        configureParam(boxParam2, lblParam2, txtParam2, null, null, null);
        configureParam(boxParam3, lblParam3, txtParam3, null, null, null);
        configureParam(boxParam4, lblParam4, txtParam4, null, null, null);
    }

    private void updateParamDefaults(String type) {
        if (type == null) return;
        hideAllParams();

        if (type.startsWith("Resize")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Largura (px)", "1280", "ex: 1280");
            lblParamHint.setText("Redimensiona o vídeo para a largura informada, mantendo a proporção original.");
        } else if (type.startsWith("Crop")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Largura (px)", "640", "ex: 640");
            configureParam(boxParam2, lblParam2, txtParam2, "Altura (px)", "480", "ex: 480");
            configureParam(boxParam3, lblParam3, txtParam3, "Posição X (px)", "0", "ex: 0");
            configureParam(boxParam4, lblParam4, txtParam4, "Posição Y (px)", "0", "ex: 0");
            lblParamHint.setText("Recorta uma região retangular do quadro a partir das coordenadas (X, Y).");
        } else if (type.startsWith("Pad")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Largura final (px)", "1920", "ex: 1920");
            configureParam(boxParam2, lblParam2, txtParam2, "Altura final (px)", "1080", "ex: 1080");
            lblParamHint.setText("Centraliza o vídeo dentro da resolução final adicionando bordas pretas.");
        } else if (type.startsWith("Proporção")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Proporção (W/H)", "16/9", "ex: 16/9 ou 4/3");
            lblParamHint.setText("Define a proporção de exibição do vídeo (ex: 16/9, 4/3, 1/1).");
        } else if (type.startsWith("Cor")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Brilho (-1.0 a 1.0)", "0.05", "0.0 = padrão");
            configureParam(boxParam2, lblParam2, txtParam2, "Contraste (0.0 a 10.0)", "1.10", "1.0 = padrão");
            configureParam(boxParam3, lblParam3, txtParam3, "Saturação (0.0 a 10.0)", "1.15", "1.0 = padrão");
            configureParam(boxParam4, lblParam4, txtParam4, "Gamma (0.1 a 10.0)", "1.00", "1.0 = padrão");
            lblParamHint.setText("Ajusta equilíbrio de luz, contraste e saturação do vídeo.");
        } else if (type.startsWith("Nitidez")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Intensidade (0.0 a 5.0)", "1.0", "ex: 1.0");
            lblParamHint.setText("Realça bordas e detalhes da imagem (valores recomendados entre 0.5 e 2.5).");
        } else if (type.startsWith("Desfoque")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Raio / Sigma (0.1 a 50.0)", "2.0", "ex: 2.0");
            lblParamHint.setText("Aplica desfoque gaussiano suave sobre o vídeo.");
        } else if (type.startsWith("Redução de Ruído")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Força (0.1 a 50.0)", "4.0", "ex: 4.0");
            lblParamHint.setText("Suaviza granulação e ruído visual (valores recomendados entre 2.0 e 8.0).");
        } else if (type.startsWith("Alterar FPS")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Quadros/seg (FPS)", "30", "ex: 24, 30, 60");
            lblParamHint.setText("Altera a taxa de quadros por segundo do vídeo (0.1 a 240).");
        } else if (type.startsWith("Velocidade Vídeo")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Velocidade (0.1x a 10x)", "1.5", "ex: 0.5 ou 2.0");
            lblParamHint.setText("Multiplica a velocidade do vídeo (0.5 = câmera lenta, 2.0 = 2x mais rápido).");
        } else if (type.startsWith("Áudio: Velocidade")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Velocidade (0.25x a 4x)", "1.5", "ex: 1.25");
            lblParamHint.setText("Altera a velocidade do áudio mantendo o tom (entre 0.25x e 4.0x).");
        } else if (type.contains("Fade")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Início (s)", "0.0", "ex: 0.0");
            configureParam(boxParam2, lblParam2, txtParam2, "Duração (s)", "1.0", "ex: 1.5");
            lblParamHint.setText("Transição suave de entrada ou saída a partir do instante inicial informado.");
        } else if (type.contains("Volume")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Volume (multiplicador)", "1.5", "ex: 1.5 = 150%");
            lblParamHint.setText("Multiplica o volume do áudio (0.5 = metade, 1.5 = 150%, 2.0 = dobro).");
        } else if (type.contains("Equalizador")) {
            configureParam(boxParam1, lblParam1, txtParam1, "Graves (dB)", "3.0", "-24 a +24");
            configureParam(boxParam2, lblParam2, txtParam2, "Médios (dB)", "0.0", "-24 a +24");
            configureParam(boxParam3, lblParam3, txtParam3, "Agudos (dB)", "2.0", "-24 a +24");
            lblParamHint.setText("Ajuste de ganho em decibéis para graves, médios e agudos (-24 a +24 dB).");
        } else {
            lblParamHint.setText("Este filtro não requer parâmetros adicionais — clique em Adicionar.");
        }
    }

    @FXML
    public void handleAddFilter() {
        String sel = cmbFilterPreset.getValue();
        if (sel == null) return;

        try {
            MediaFilter f = switch (sel) {
                case "Resize (Largura)" -> new VideoFilters.Resize(
                        requireInt(txtParam1, "Largura", 2, 16384), -1, true);
                case "Crop (W, H, X, Y)" -> new VideoFilters.Crop(
                        requireInt(txtParam1, "Largura", 2, 16384),
                        requireInt(txtParam2, "Altura", 2, 16384),
                        requireInt(txtParam3, "X", 0, 16384),
                        requireInt(txtParam4, "Y", 0, 16384));
                case "Pad (W, H)" -> new VideoFilters.Pad(
                        requireInt(txtParam1, "Largura", 2, 16384),
                        requireInt(txtParam2, "Altura", 2, 16384),
                        "black");
                case "Rotação 90° Horário" -> new VideoFilters.Rotate(RotationAngle.CW_90);
                case "Rotação 90° Anti-horário" -> new VideoFilters.Rotate(RotationAngle.CCW_90);
                case "Rotação 180°" -> new VideoFilters.Rotate(RotationAngle.ROTATE_180);
                case "Espelhar Horizontal" -> new VideoFilters.Flip(true, false);
                case "Espelhar Vertical" -> new VideoFilters.Flip(false, true);
                case "Proporção DAR (16/9)" -> new VideoFilters.AspectRatio(requireAspectRatio(txtParam1));
                case "Cor (Brilho, Contraste, Sat, Gamma)" -> new VideoFilters.ColorAdjust(
                        requireDouble(txtParam1, "Brilho", -1.0, 1.0),
                        requireDouble(txtParam2, "Contraste", 0.0, 10.0),
                        requireDouble(txtParam3, "Saturação", 0.0, 10.0),
                        requireDouble(txtParam4, "Gamma", 0.1, 10.0));
                case "Escala de Cinza" -> new VideoFilters.Grayscale();
                case "Nitidez (Sharpen)" -> new VideoFilters.Sharpen(requireDouble(txtParam1, "Nitidez", 0.0, 5.0));
                case "Desfoque (Blur)" -> new VideoFilters.Blur(requireDouble(txtParam1, "Sigma do Desfoque", 0.1, 50.0));
                case "Redução de Ruído" -> new VideoFilters.Denoise(requireDouble(txtParam1, "Força da Redução de Ruído", 0.1, 50.0));
                case "Desentrelaçamento (YADIF)" -> new VideoFilters.Deinterlace();
                case "Alterar FPS" -> new VideoFilters.ChangeFps(requireDouble(txtParam1, "FPS", 0.1, 240.0));
                case "Velocidade Vídeo (Multiplier)" -> new VideoFilters.Speed(requireDouble(txtParam1, "Velocidade de Vídeo", 0.1, 10.0));
                case "Fade In Vídeo (Início, Duração)" -> new VideoFilters.VideoFade(
                        true,
                        requireDouble(txtParam1, "Início", 0.0, 86400.0),
                        requireDouble(txtParam2, "Duração", 0.01, 86400.0));
                case "Fade Out Vídeo (Início, Duração)" -> new VideoFilters.VideoFade(
                        false,
                        requireDouble(txtParam1, "Início", 0.0, 86400.0),
                        requireDouble(txtParam2, "Duração", 0.01, 86400.0));
                case "Reverter Vídeo (Clipes curtos!)" -> new VideoFilters.Reverse();
                case "Áudio: Volume (Multiplier)" -> new AudioFilters.Volume(requireDouble(txtParam1, "Volume", 0.0, 10.0));
                case "Áudio: Velocidade (Multiplier)" -> new AudioFilters.AudioSpeed(requireDouble(txtParam1, "Velocidade de Áudio", 0.25, 4.0));
                case "Áudio: Fade In (Início, Duração)" -> new AudioFilters.AudioFade(
                        true,
                        requireDouble(txtParam1, "Início", 0.0, 86400.0),
                        requireDouble(txtParam2, "Duração", 0.01, 86400.0));
                case "Áudio: Fade Out (Início, Duração)" -> new AudioFilters.AudioFade(
                        false,
                        requireDouble(txtParam1, "Início", 0.0, 86400.0),
                        requireDouble(txtParam2, "Duração", 0.01, 86400.0));
                case "Áudio: Equalizador (Graves, Médios, Agudos)" -> new AudioFilters.Equalizer(
                        requireDouble(txtParam1, "Graves", -24.0, 24.0),
                        requireDouble(txtParam2, "Médios", -24.0, 24.0),
                        requireDouble(txtParam3, "Agudos", -24.0, 24.0));
                case "Áudio: Normalização EBU R128" -> AudioFilters.Loudnorm.standardEbuR128();
                case "Áudio: Mono (1.0)" -> new AudioFilters.Channels(1);
                case "Áudio: Estéreo (2.0)" -> new AudioFilters.Channels(2);
                default -> null;
            };

            if (f != null) {
                viewModel.addFilter(f);
            }
        } catch (IllegalArgumentException ex) {
            String msg = "Parâmetro inválido: " + ex.getMessage();
            viewModel.validationSummaryProperty().set(msg);
            viewModel.statusMessageProperty().set(msg);
        }
    }

    private int requireInt(TextField tf, String label, int min, int max) {
        String raw = tf.getText() == null ? "" : tf.getText().trim();
        if (raw.isEmpty()) {
            throw new IllegalArgumentException(label + " não pode ficar em branco.");
        }
        try {
            int val = Integer.parseInt(raw);
            if (val < min || val > max) {
                throw new IllegalArgumentException(label + " deve estar entre " + min + " e " + max + ".");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " deve ser um número inteiro válido.");
        }
    }

    private double requireDouble(TextField tf, String label, double min, double max) {
        String raw = tf.getText() == null ? "" : tf.getText().trim().replace(",", ".");
        if (raw.isEmpty()) {
            throw new IllegalArgumentException(label + " não pode ficar em branco.");
        }
        try {
            double val = Double.parseDouble(raw);
            if (!Double.isFinite(val) || val < min || val > max) {
                throw new IllegalArgumentException(String.format(Locale.US, "%s deve estar entre %.2f e %.2f.", label, min, max));
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " deve ser um número válido.");
        }
    }

    private String requireAspectRatio(TextField tf) {
        String raw = tf.getText() == null ? "" : tf.getText().trim();
        if (raw.isEmpty()) {
            throw new IllegalArgumentException("Proporção DAR não pode ficar em branco (ex: 16/9).");
        }
        String normalized = raw.replace(":", "/");
        if (normalized.contains("/")) {
            String[] parts = normalized.split("/", -1);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalArgumentException("Proporção DAR inválida. Use o formato W/H (ex: 16/9).");
            }
            try {
                double w = Double.parseDouble(parts[0].trim());
                double h = Double.parseDouble(parts[1].trim());
                if (!Double.isFinite(w) || !Double.isFinite(h) || w <= 0 || h <= 0) {
                    throw new IllegalArgumentException("Proporção DAR deve ter valores positivos (ex: 16/9).");
                }
                return normalized;
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Proporção DAR inválida. Use números positivos (ex: 16/9).");
            }
        }
        try {
            double val = Double.parseDouble(normalized.replace(",", "."));
            if (!Double.isFinite(val) || val <= 0) {
                throw new IllegalArgumentException("Proporção DAR deve ser positiva.");
            }
            return String.valueOf(val);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Proporção DAR inválida. Use W/H (ex: 16/9) ou decimal positivo.");
        }
    }

    @FXML
    public void handleSelectMedia() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Vídeo para Filtros");
        File f = chooser.showOpenDialog(lvFilterChain.getScene().getWindow());
        if (f != null) viewModel.loadMedia(f.toPath());
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Arquivo Filtrado");
        File f = chooser.showSaveDialog(lvFilterChain.getScene().getWindow());
        if (f != null) viewModel.outputPathProperty().set(f.getAbsolutePath());
    }

    @FXML
    public void handleClearFilters() {
        viewModel.clearFilters();
        updateParamDefaults(cmbFilterPreset.getValue());
        viewModel.statusMessageProperty().set("Cadeia de filtros limpa e parâmetros restaurados.");
    }
    @FXML public void handleExecute() { viewModel.execute(); }
    @FXML public void handleAddToQueue() { viewModel.addToQueue(); }
    @FXML public void handleCancel() { viewModel.cancel(); }

    private class FilterCell extends ListCell<MediaFilter> {
        private final HBox root = new HBox(10);
        private final Label lblName = new Label();
        private final Button btnUp = new Button();
        private final Button btnDown = new Button();
        private final Button btnDel = new Button();

        FilterCell() {
            root.setAlignment(Pos.CENTER_LEFT);
            lblName.getStyleClass().add("cell-title");
            lblName.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(lblName, Priority.ALWAYS);

            btnUp.getStyleClass().addAll("button-outline", "button-sm");
            btnUp.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_UP, "button-icon", 0.75));
            btnUp.setTooltip(new Tooltip("Mover filtro para cima"));

            btnDown.getStyleClass().addAll("button-outline", "button-sm");
            btnDown.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_DOWN, "button-icon", 0.75));
            btnDown.setTooltip(new Tooltip("Mover filtro para baixo"));

            btnDel.getStyleClass().addAll("button-danger", "button-sm");
            btnDel.setGraphic(IconHelper.createIcon(IconHelper.ICON_STOP, "button-icon", 0.75));
            btnDel.setTooltip(new Tooltip("Remover filtro"));

            btnUp.setOnAction(e -> {
                int idx = getIndex();
                if (idx > 0) viewModel.moveUp(idx);
            });
            btnDown.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0) viewModel.moveDown(idx);
            });
            btnDel.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0) viewModel.removeAt(idx);
            });

            root.getChildren().addAll(lblName, btnUp, btnDown, btnDel);
        }

        @Override
        protected void updateItem(MediaFilter item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            int idx = getIndex();
            lblName.setText((idx + 1) + ". [" + item.category().label() + "] " + item.displayName() + " (" + item.toFilterExpression() + ")");
            btnUp.setDisable(idx <= 0);
            btnDown.setDisable(idx < 0 || idx >= viewModel.getFilterChain().size() - 1);
            setGraphic(root);
        }
    }
}
