package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.ProcessingProgress;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.QueueViewModel;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

public class QueueController {
    private static final Logger logger = LoggerFactory.getLogger(QueueController.class);
    private static final String JOB_DRAG_PREFIX = "morfia-queue-job:";

    @FXML private Button btnAddBatch;
    @FXML private ComboBox<ConversionPreset> cmbBatchPreset;
    @FXML private Button btnStartPause;
    @FXML private Button btnClearFinished;
    @FXML private Button btnCancelAll;

    @FXML private Label lblSummaryStatus;
    @FXML private Label lblProgressPercent;
    @FXML private ProgressBar progressAggregate;

    @FXML private VBox queueListCard;
    @FXML private Label lblJobsCount;
    @FXML private ListView<ProcessingJob> lvQueueJobs;

    private QueueViewModel viewModel;
    private MainLayoutController mainController;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext context = AppContext.getInstance();
        viewModel = new QueueViewModel(
                context.getQueueService(),
                context.getPresetService(),
                context.getAnalyzeMediaService()
        );

        setupPresetsComboBox();
        setupListView();
        setupFileDragAndDrop();
        setupBindings();
    }

    private void setupPresetsComboBox() {
        UiComponents.configurePresetComboBox(cmbBatchPreset);
        cmbBatchPreset.setItems(viewModel.getAvailablePresets());
        if (!viewModel.getAvailablePresets().isEmpty()) {
            cmbBatchPreset.getSelectionModel().selectFirst();
        }
    }

    private void setupBindings() {
        lblSummaryStatus.textProperty().bind(viewModel.statusSummaryProperty());
        progressAggregate.progressProperty().bind(viewModel.aggregateProgressProperty());

        updateAggregatePercentLabel(viewModel.aggregateProgressProperty().get());
        viewModel.aggregateProgressProperty().addListener((obs, oldV, p) ->
                updateAggregatePercentLabel(p != null ? p.doubleValue() : 0.0));

        lblJobsCount.setText(viewModel.totalJobsCountProperty().get() + " tarefas");
        viewModel.totalJobsCountProperty().addListener((obs, oldV, total) ->
                lblJobsCount.setText(total + " tarefas"));

        updateStartPauseButton(viewModel.isRunningProperty().get());
        viewModel.isRunningProperty().addListener((obs, oldV, running) ->
                updateStartPauseButton(Boolean.TRUE.equals(running)));

        viewModel.updateTickProperty().addListener((obs, oldV, newV) -> lvQueueJobs.refresh());

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, msg) -> {
            if (msg != null && !msg.isBlank()
                    && lvQueueJobs.getScene() != null
                    && lvQueueJobs.getScene().getWindow() != null
                    && lvQueueJobs.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar tarefa(s) à fila");
                alert.setContentText(msg);
                alert.showAndWait();
            }
        });
    }

    private void updateAggregatePercentLabel(double rawProgress) {
        int pct = Math.clamp((int) Math.round(rawProgress * 100.0), 0, 100);
        lblProgressPercent.setText(pct + "%");
    }

    private void updateStartPauseButton(boolean running) {
        if (running) {
            btnStartPause.setText("Pausar Fila");
            btnStartPause.getStyleClass().removeAll("button-success", "button-outline");
            btnStartPause.getStyleClass().add("button-outline");
        } else {
            btnStartPause.setText("Iniciar Fila");
            btnStartPause.getStyleClass().removeAll("button-success", "button-outline");
            btnStartPause.getStyleClass().add("button-success");
        }
    }

    private void setupListView() {
        lvQueueJobs.setPlaceholder(UiComponents.createEmptyState(
                "Fila de processamento vazia",
                "Adicione ou arraste arquivos aqui em lote, ou envie tarefas das outras ferramentas."));
        lvQueueJobs.setItems(viewModel.getJobsList());
        lvQueueJobs.setCellFactory(param -> new QueueJobListCell());
    }

    private void setupFileDragAndDrop() {
        if (queueListCard == null) return;
        queueListCard.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        queueListCard.setOnDragEntered(e -> {
            if (e.getDragboard().hasFiles()) {
                if (!queueListCard.getStyleClass().contains("dropzone-hover")) {
                    queueListCard.getStyleClass().add("dropzone-hover");
                }
            }
        });
        queueListCard.setOnDragExited(e -> queueListCard.getStyleClass().remove("dropzone-hover"));
        queueListCard.setOnDragDropped(e -> {
            queueListCard.getStyleClass().remove("dropzone-hover");
            if (e.getDragboard().hasFiles()) {
                List<Path> paths = e.getDragboard().getFiles().stream()
                        .filter(File::isFile)
                        .map(File::toPath)
                        .toList();
                if (!paths.isEmpty()) {
                    viewModel.addBatchFiles(paths, cmbBatchPreset.getValue());
                    e.setDropCompleted(true);
                }
                e.consume();
            }
        });
    }

    @FXML
    public void handleAddBatchFiles() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivos para Processamento em Lote");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Arquivos Multimídia", "*.mp4", "*.mkv", "*.mov", "*.avi", "*.webm", "*.mp3", "*.flac", "*.wav"),
                new FileChooser.ExtensionFilter("Todos os Arquivos", "*.*")
        );
        List<File> files = chooser.showOpenMultipleDialog(lvQueueJobs.getScene().getWindow());
        if (files != null && !files.isEmpty()) {
            List<Path> paths = files.stream().map(File::toPath).toList();
            ConversionPreset preset = cmbBatchPreset.getValue();
            viewModel.addBatchFiles(paths, preset);
        }
    }

    @FXML
    public void handleToggleStartPause() {
        if (viewModel.isRunningProperty().get()) {
            viewModel.pauseQueue();
        } else {
            viewModel.startQueue();
        }
    }

    @FXML
    public void handleClearFinished() {
        viewModel.clearFinished();
    }

    @FXML
    public void handleCancelAll() {
        viewModel.cancelAll();
    }

    private class QueueJobListCell extends ListCell<ProcessingJob> {
        private final HBox root = new HBox(12);
        private final VBox infoBox = new VBox(4);
        private final HBox filesRow = new HBox(6);
        private final Label lblInputFile = new Label();
        private final Label lblOutputFile = new Label();
        private final Label lblOperation = new Label();
        private final Label lblStatusBadge = new Label();
        private final ProgressBar jobProgress = new ProgressBar(0.0);
        private final Button btnUp = new Button();
        private final Button btnDown = new Button();
        private final Button btnAction = new Button();
        private final Tooltip tipCancel = new Tooltip("Cancelar tarefa em execução");
        private final Tooltip tipRemove = new Tooltip("Remover tarefa da fila");

        QueueJobListCell() {
            root.setAlignment(Pos.CENTER_LEFT);
            root.setPadding(new Insets(8, 10, 8, 10));

            filesRow.setAlignment(Pos.CENTER_LEFT);
            lblInputFile.getStyleClass().add("cell-title");
            lblOutputFile.getStyleClass().add("cell-title");
            filesRow.getChildren().addAll(
                    lblInputFile,
                    IconHelper.createIcon(IconHelper.ICON_ARROW_RIGHT, "button-icon", 0.65),
                    lblOutputFile
            );
            lblOperation.getStyleClass().add("cell-subtitle");

            infoBox.getChildren().addAll(filesRow, lblOperation);
            HBox.setHgrow(infoBox, Priority.ALWAYS);

            jobProgress.setPrefWidth(120);
            jobProgress.setPrefHeight(6);

            btnUp.getStyleClass().addAll("button-outline", "button-sm");
            btnUp.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_UP, "button-icon", 0.75));
            btnUp.setTooltip(new Tooltip("Mover para cima"));

            btnDown.getStyleClass().addAll("button-outline", "button-sm");
            btnDown.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_DOWN, "button-icon", 0.75));
            btnDown.setTooltip(new Tooltip("Mover para baixo"));

            btnAction.getStyleClass().addAll("button-danger", "button-sm");
            btnAction.setGraphic(IconHelper.createIcon(IconHelper.ICON_STOP, "button-icon", 0.75));
            btnAction.setTooltip(tipRemove);

            btnUp.setOnAction(e -> {
                ProcessingJob item = getItem();
                if (item != null) {
                    viewModel.moveUp(item.getId());
                }
            });
            btnDown.setOnAction(e -> {
                ProcessingJob item = getItem();
                if (item != null) {
                    viewModel.moveDown(item.getId());
                }
            });
            btnAction.setOnAction(e -> {
                ProcessingJob item = getItem();
                if (item == null) return;
                if (item.getStatus() == JobStatus.RUNNING) {
                    viewModel.cancelJob(item.getId());
                } else {
                    viewModel.removeJob(item.getId());
                }
            });

            HBox controlsBox = new HBox(6, jobProgress, lblStatusBadge, btnUp, btnDown, btnAction);
            controlsBox.setAlignment(Pos.CENTER_RIGHT);

            root.getChildren().addAll(infoBox, controlsBox);
            setupCellDragReorder();
        }

        private void setupCellDragReorder() {
            setOnDragDetected(event -> {
                ProcessingJob item = getItem();
                if (isEmpty() || item == null || item.getStatus() != JobStatus.PENDING) {
                    return;
                }
                Dragboard db = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.put(DataFormat.PLAIN_TEXT, JOB_DRAG_PREFIX + item.getId());
                db.setContent(content);
                event.consume();
            });

            setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith(JOB_DRAG_PREFIX)) {
                    ProcessingJob target = getItem();
                    String draggedId = db.getString().substring(JOB_DRAG_PREFIX.length());
                    if (!isEmpty() && target != null
                            && target.getStatus() == JobStatus.PENDING
                            && !draggedId.equals(target.getId())) {
                        event.acceptTransferModes(TransferMode.MOVE);
                    }
                    event.consume();
                }
            });

            setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith(JOB_DRAG_PREFIX)) {
                    ProcessingJob target = getItem();
                    String draggedId = db.getString().substring(JOB_DRAG_PREFIX.length());
                    if (!isEmpty() && target != null
                            && target.getStatus() == JobStatus.PENDING
                            && !draggedId.equals(target.getId())) {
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
                if (db.hasString() && db.getString().startsWith(JOB_DRAG_PREFIX)) {
                    ProcessingJob target = getItem();
                    String draggedId = db.getString().substring(JOB_DRAG_PREFIX.length());
                    if (!isEmpty() && target != null
                            && target.getStatus() == JobStatus.PENDING
                            && !draggedId.equals(target.getId())) {
                        viewModel.reorderJob(draggedId, getIndex());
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
        protected void updateItem(ProcessingJob job, boolean empty) {
            super.updateItem(job, empty);

            if (empty || job == null) {
                setGraphic(null);
                setText(null);
                return;
            }

            String inName = job.getInputFile() != null ? job.getInputFile().getFileName().toString() : "Arquivo";
            String outName = job.getOutputFile() != null ? job.getOutputFile().getFileName().toString() : "Saída";
            lblInputFile.setText(inName);
            lblOutputFile.setText(outName);

            String opName = job.getOperation() != null ? job.getOperation().name() : "Operação";
            lblOperation.setText(opName);

            JobStatus status = job.getStatus();
            lblStatusBadge.setText(status.name());
            lblStatusBadge.getStyleClass().removeAll("badge", "badge-info", "badge-success", "badge-warning", "badge-danger", "badge-neutral");
            lblStatusBadge.getStyleClass().add("badge");

            switch (status) {
                case PENDING -> lblStatusBadge.getStyleClass().add("badge-neutral");
                case RUNNING, INTERRUPTED -> lblStatusBadge.getStyleClass().add("badge-warning");
                case COMPLETED -> lblStatusBadge.getStyleClass().add("badge-success");
                case FAILED -> lblStatusBadge.getStyleClass().add("badge-danger");
                case CANCELLED -> lblStatusBadge.getStyleClass().add("badge-neutral");
            }

            ProcessingProgress p = job.getProgress();
            if (status == JobStatus.COMPLETED) {
                jobProgress.setProgress(1.0);
            } else if (p != null) {
                jobProgress.setProgress(Math.clamp(p.percentage() / 100.0, 0.0, 1.0));
            } else {
                jobProgress.setProgress(0.0);
            }

            boolean isPending = status == JobStatus.PENDING;
            boolean isRunning = status == JobStatus.RUNNING;

            btnUp.setDisable(!isPending);
            btnDown.setDisable(!isPending);

            btnAction.setDisable(false);
            btnAction.setText(isRunning ? "Parar" : null);
            btnAction.setTooltip(isRunning ? tipCancel : tipRemove);

            setGraphic(root);
        }
    }
}
