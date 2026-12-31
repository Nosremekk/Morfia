package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.ConcatOperation;
import com.ffmpegstudio.domain.model.ConcatOperation.ConcatMode;
import com.ffmpegstudio.domain.model.ContainerFormat;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.ResolutionPreset;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.ConcatViewModel;
import javafx.beans.binding.Bindings;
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
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public class ConcatController {

    private static final String CLIP_DRAG_PREFIX = "morfia-concat-clip:";

    @FXML private VBox clipsCard;
    @FXML private Label lblTotalDuration;
    @FXML private ListView<MediaFile> lvClips;
    @FXML private ComboBox<ConcatMode> cmbMode;
    @FXML private ComboBox<ContainerFormat> cmbContainer;
    @FXML private ComboBox<ResolutionPreset> cmbResolution;
    @FXML private VBox compatBox;
    @FXML private Label lblCompatibilityInfo;
    @FXML private Label lblCompatibility;
    @FXML private TextField txtOutputPath;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnQueue;
    @FXML private Button btnExecute;

    private ConcatViewModel viewModel;
    private MainLayoutController mainController;
    private final AtomicLong autoModeSeq = new AtomicLong(0);
    private boolean updatingAutoMode = false;
    private boolean lastClipsFastCompatible = false;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext ctx = AppContext.getInstance();
        viewModel = new ConcatViewModel(
                ctx.getAnalyzeMediaService(),
                ctx.getTranscodeMediaService(),
                ctx.getQueueService(),
                ctx.getSettingsService(),
                ctx.getCapabilitiesService()
        );

        cmbMode.getItems().setAll(ConcatMode.values());
        cmbMode.setConverter(new StringConverter<>() {
            @Override
            public String toString(ConcatMode mode) {
                if (mode == null) return "";
                return switch (mode) {
                    case FAST_DEMUXER -> "União instantânea (sem recodificar)";
                    case COMPATIBLE_REENCODE -> "Ajustar formatos automaticamente (compatível)";
                };
            }

            @Override
            public ConcatMode fromString(String string) {
                return cmbMode.getValue();
            }
        });
        cmbMode.valueProperty().bindBidirectional(viewModel.selectedModeProperty());

        cmbContainer.getItems().setAll(ContainerFormat.values());
        cmbContainer.valueProperty().bindBidirectional(viewModel.targetContainerProperty());

        cmbResolution.getItems().setAll(ResolutionPreset.values());
        cmbResolution.valueProperty().bindBidirectional(viewModel.targetResolutionProperty());

        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());
        lblTotalDuration.textProperty().bind(viewModel.totalDurationTextProperty());
        lblCompatibility.textProperty().bind(viewModel.compatibilityMessageProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());

        viewModel.getClips().addListener((ListChangeListener<MediaFile>) change -> evaluateAutoMode());
        viewModel.selectedModeProperty().addListener((obs, o, mode) -> {
            if (!updatingAutoMode && viewModel.getClips().size() >= 2) {
                updateManualModeBanner(mode);
            }
        });
        evaluateAutoMode();

        btnExecute.disableProperty().bind(viewModel.isProcessingProperty().or(Bindings.size(viewModel.getClips()).lessThan(2)));
        btnQueue.disableProperty().bind(viewModel.isProcessingProperty().or(Bindings.size(viewModel.getClips()).lessThan(2)));

        viewModel.isProcessingProperty().addListener((obs, o, proc) -> {
            btnCancel.setVisible(proc);
            btnCancel.setManaged(proc);
        });

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && lvClips.getScene() != null
                    && lvClips.getScene().getWindow() != null
                    && lvClips.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        lvClips.setPlaceholder(UiComponents.createEmptyState(
                "Nenhum vídeo adicionado",
                "Adicione ou arraste 2 ou mais vídeos/áudios para juntar em sequência."));
        lvClips.setItems(viewModel.getClips());
        lvClips.setCellFactory(param -> new ClipCell());

        setupDragAndDrop();
    }

    private void evaluateAutoMode() {
        long seq = autoModeSeq.incrementAndGet();
        List<MediaFile> snapshot = List.copyOf(viewModel.getClips());

        if (snapshot.size() < 2) {
            lastClipsFastCompatible = false;
            setCompatBanner("Adicione 2 ou mais vídeos para juntar.", false);
            return;
        }

        AsyncHelper.supplyAsync(
                () -> {
                    ConcatOperation fastCheck = new ConcatOperation(
                            snapshot, ConcatMode.FAST_DEMUXER, ConversionSettings.defaultMp4());
                    return fastCheck.validate(null, null).isEmpty();
                },
                fastCompatible -> {
                    if (autoModeSeq.get() != seq) return;
                    lastClipsFastCompatible = fastCompatible;
                    updatingAutoMode = true;
                    try {
                        if (fastCompatible) {
                            viewModel.selectedModeProperty().set(ConcatMode.FAST_DEMUXER);
                            setCompatBanner("Clipes compatíveis — união instantânea sem perda de qualidade.", false);
                        } else {
                            viewModel.selectedModeProperty().set(ConcatMode.COMPATIBLE_REENCODE);
                            setCompatBanner("Formatos diferentes — os vídeos serão ajustados automaticamente para juntar.", true);
                        }
                    } finally {
                        updatingAutoMode = false;
                    }
                },
                err -> {
                    if (autoModeSeq.get() != seq) return;
                    lastClipsFastCompatible = false;
                    setCompatBanner("Formatos diferentes — os vídeos serão ajustados automaticamente para juntar.", true);
                }
        );
    }

    private void updateManualModeBanner(ConcatMode mode) {
        if (mode == ConcatMode.FAST_DEMUXER) {
            if (lastClipsFastCompatible) {
                setCompatBanner("Clipes compatíveis — união instantânea sem perda de qualidade.", false);
            } else {
                setCompatBanner("Modo instantâneo selecionado manualmente — formatos incompatíveis podem impedir a união.", true);
            }
        } else {
            if (lastClipsFastCompatible) {
                setCompatBanner("Ajuste manual selecionado — os vídeos serão recodificados com as opções avançadas.", false);
            } else {
                setCompatBanner("Formatos diferentes — os vídeos serão ajustados automaticamente para juntar.", true);
            }
        }
    }

    private void setCompatBanner(String message, boolean warning) {
        if (lblCompatibilityInfo != null) {
            lblCompatibilityInfo.setText(message);
        }
        if (compatBox != null) {
            compatBox.getStyleClass().removeAll("callout-info", "callout-warning");
            compatBox.getStyleClass().add(warning ? "callout-warning" : "callout-info");
        }
    }

    private void setupDragAndDrop() {
        clipsCard.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        clipsCard.setOnDragEntered(e -> {
            if (e.getDragboard().hasFiles()) {
                if (!clipsCard.getStyleClass().contains("dropzone-hover")) {
                    clipsCard.getStyleClass().add("dropzone-hover");
                }
            }
        });
        clipsCard.setOnDragExited(e -> clipsCard.getStyleClass().remove("dropzone-hover"));
        clipsCard.setOnDragDropped(e -> {
            clipsCard.getStyleClass().remove("dropzone-hover");
            if (e.getDragboard().hasFiles()) {
                List<Path> paths = e.getDragboard().getFiles().stream()
                        .filter(File::isFile)
                        .map(File::toPath)
                        .toList();
                if (!paths.isEmpty()) {
                    viewModel.addFiles(paths);
                    e.setDropCompleted(true);
                }
                e.consume();
            }
        });
    }

    @FXML
    public void handleAddClips() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Vídeos para Juntar");
        List<File> files = chooser.showOpenMultipleDialog(lvClips.getScene().getWindow());
        if (files != null && !files.isEmpty()) {
            viewModel.addFiles(files.stream().map(File::toPath).toList());
        }
    }

    @FXML
    public void handleClearClips() {
        viewModel.clearAll();
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Vídeo Unido Como");
        File f = chooser.showSaveDialog(lvClips.getScene().getWindow());
        if (f != null) {
            viewModel.outputPathProperty().set(f.getAbsolutePath());
        }
    }

    @FXML
    public void handleExecute() {
        viewModel.executeConcat();
    }

    @FXML
    public void handleAddToQueue() {
        viewModel.addToQueue();
    }

    @FXML
    public void handleCancel() {
        viewModel.cancel();
    }

    private class ClipCell extends ListCell<MediaFile> {
        private final HBox root = new HBox(10);
        private final VBox info = new VBox(2);
        private final Label lblName = new Label();
        private final Label lblMeta = new Label();
        private final Button btnUp = new Button();
        private final Button btnDown = new Button();
        private final Button btnDel = new Button();

        ClipCell() {
            root.setAlignment(Pos.CENTER_LEFT);
            lblName.getStyleClass().add("cell-title");
            lblMeta.getStyleClass().add("cell-subtitle");
            info.getChildren().addAll(lblName, lblMeta);
            HBox.setHgrow(info, Priority.ALWAYS);

            btnUp.getStyleClass().addAll("button-outline", "button-sm");
            btnUp.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_UP, "button-icon", 0.75));
            btnUp.setTooltip(new Tooltip("Mover clipe para cima"));

            btnDown.getStyleClass().addAll("button-outline", "button-sm");
            btnDown.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_DOWN, "button-icon", 0.75));
            btnDown.setTooltip(new Tooltip("Mover clipe para baixo"));

            btnDel.getStyleClass().addAll("button-danger", "button-sm");
            btnDel.setGraphic(IconHelper.createIcon(IconHelper.ICON_STOP, "button-icon", 0.75));
            btnDel.setTooltip(new Tooltip("Remover clipe"));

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

            root.getChildren().addAll(info, btnUp, btnDown, btnDel);
            setupCellDragReorder();
        }

        private int parseDraggedIndex(String payload) {
            if (payload == null || !payload.startsWith(CLIP_DRAG_PREFIX)) return -1;
            try {
                return Integer.parseInt(payload.substring(CLIP_DRAG_PREFIX.length()));
            } catch (NumberFormatException ex) {
                return -1;
            }
        }

        private void setupCellDragReorder() {
            setOnDragDetected(event -> {
                if (isEmpty() || getItem() == null) return;
                Dragboard db = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.put(DataFormat.PLAIN_TEXT, CLIP_DRAG_PREFIX + getIndex());
                db.setContent(content);
                event.consume();
            });

            setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith(CLIP_DRAG_PREFIX)) {
                    int fromIdx = parseDraggedIndex(db.getString());
                    if (!isEmpty() && getItem() != null && fromIdx >= 0 && fromIdx != getIndex()) {
                        event.acceptTransferModes(TransferMode.MOVE);
                    }
                    event.consume();
                }
            });

            setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith(CLIP_DRAG_PREFIX)) {
                    int fromIdx = parseDraggedIndex(db.getString());
                    if (!isEmpty() && getItem() != null && fromIdx >= 0 && fromIdx != getIndex()) {
                        if (!getStyleClass().contains("dropzone-hover")) {
                            getStyleClass().add("dropzone-hover");
                        }
                    }
                }
            });

            setOnDragExited(event -> getStyleClass().remove("dropzone-hover"));

            setOnDragDropped(event -> {
                getStyleClass().remove("dropzone-hover");
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith(CLIP_DRAG_PREFIX)) {
                    int fromIdx = parseDraggedIndex(db.getString());
                    int toIdx = getIndex();
                    if (!isEmpty() && getItem() != null && fromIdx >= 0 && toIdx >= 0
                            && fromIdx != toIdx && toIdx < viewModel.getClips().size()) {
                        if (fromIdx > toIdx) {
                            for (int i = fromIdx; i > toIdx; i--) {
                                viewModel.moveUp(i);
                            }
                        } else {
                            for (int i = fromIdx; i < toIdx; i++) {
                                viewModel.moveDown(i);
                            }
                        }
                        event.setDropCompleted(true);
                    }
                    event.consume();
                }
            });

            setOnDragDone(event -> {
                getStyleClass().remove("dropzone-hover");
                event.consume();
            });
        }

        @Override
        protected void updateItem(MediaFile item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            int idx = getIndex();
            lblName.setText((idx + 1) + ". " + item.fileName());
            StringBuilder meta = new StringBuilder();
            if (item.metadata() != null) {
                meta.append(FormatUtils.formatDuration(item.metadata().duration()));
                item.metadata().primaryVideoStream().ifPresent(v ->
                        meta.append(" • ").append(v.width()).append("x").append(v.height()).append(" ").append(v.codecName()));
                if (!item.metadata().audioStreams().isEmpty()) {
                    var a = item.metadata().audioStreams().get(0);
                    meta.append(" • Áudio: ").append(a.codecName()).append(" ").append(a.sampleRate()).append("Hz");
                } else {
                    meta.append(" • Sem Áudio");
                }
            }
            lblMeta.setText(meta.toString());
            btnUp.setDisable(idx <= 0);
            btnDown.setDisable(idx < 0 || idx >= viewModel.getClips().size() - 1);
            setGraphic(root);
        }
    }
}
