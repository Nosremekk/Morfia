package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.application.service.DiagnosticsService;
import com.ffmpegstudio.application.service.JobQueueService;
import com.ffmpegstudio.domain.model.JobHistoryEntry;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.infrastructure.config.JsonQueueHistoryRepository;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.IconHelper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

public class HistoryController {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    @FXML private TextField txtSearch;
    @FXML private ComboBox<String> cmbStatusFilter;
    @FXML private HBox historyFeedbackBox;
    @FXML private Label lblHistoryFeedback;
    @FXML private ListView<JobHistoryEntry> lvHistory;

    @FXML private CheckBox chkIncludePaths;
    @FXML private TextArea txtDiagnostics;

    private JsonQueueHistoryRepository historyRepo;
    private JobQueueService queueService;
    private DiagnosticsService diagnosticsService;
    private MainLayoutController mainController;

    private final AtomicLong refreshGeneration = new AtomicLong(0L);
    private volatile CompletableFuture<String> diagnosticsFuture;
    private volatile boolean diagnosticsReady = false;

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext ctx = AppContext.getInstance();
        historyRepo = ctx.getQueueHistoryRepository();
        queueService = (JobQueueService) ctx.getQueueService();
        diagnosticsService = ctx.getDiagnosticsService();

        cmbStatusFilter.getItems().addAll("Todos", "COMPLETED", "FAILED", "CANCELLED", "INTERRUPTED");
        cmbStatusFilter.getSelectionModel().selectFirst();
        cmbStatusFilter.valueProperty().addListener((obs, o, n) -> refresh());
        txtSearch.textProperty().addListener((obs, o, n) -> refresh());

        lvHistory.setPlaceholder(UiComponents.createEmptyState(
                "Nenhuma operação registrada no histórico",
                "Tarefas concluídas, falhadas ou canceladas aparecerão aqui automaticamente."));
        lvHistory.setCellFactory(p -> new HistoryCell());

        refresh();
    }

    @FXML
    public void handleRefresh() {
        refresh();
    }

    public void refresh() {
        if (historyRepo == null) return;
        long gen = refreshGeneration.incrementAndGet();
        String q = txtSearch.getText() == null ? "" : txtSearch.getText().trim().toLowerCase();
        String st = cmbStatusFilter.getValue();
        JsonQueueHistoryRepository repo = historyRepo;

        AsyncHelper.supplyAsync(
                () -> {
                    if (refreshGeneration.get() != gen) {
                        return null;
                    }
                    return repo.loadHistory().stream()
                            .filter(e -> st == null || "Todos".equals(st) || e.status().name().equals(st))
                            .filter(e -> q.isEmpty()
                                    || (e.operationName() != null && e.operationName().toLowerCase().contains(q))
                                    || (e.outputPath() != null && e.outputPath().toLowerCase().contains(q)))
                            .toList();
                },
                filtered -> {
                    if (refreshGeneration.get() == gen && filtered != null) {
                        lvHistory.getItems().setAll(filtered);
                    }
                },
                err -> {
                    if (refreshGeneration.get() == gen && isWindowShowing()) {
                        UiComponents.showErrorWithDetails(
                                "Erro ao Carregar Histórico",
                                "Não foi possível carregar os registros do histórico.",
                                err != null ? err.getMessage() : "Erro inesperado.");
                    }
                }
        );
    }

    @FXML
    public void handleClearHistory() {
        if (UiComponents.confirmAction("Limpar Histórico",
                "Deseja limpar todos os registros do histórico?",
                "Esta ação remove apenas os registros de log; os arquivos multimídia no disco serão preservados.")) {
            AsyncHelper.runAsync(
                    () -> historyRepo.clearHistory(),
                    this::refresh,
                    err -> {
                        if (isWindowShowing()) {
                            UiComponents.showErrorWithDetails(
                                    "Erro ao Limpar Histórico",
                                    "Não foi possível limpar os registros do histórico.",
                                    err != null ? err.getMessage() : "Erro inesperado.");
                        }
                    }
            );
        }
    }

    @FXML
    public CompletableFuture<String> handleGenerateDiagnostics() {
        boolean includePaths = chkIncludePaths.isSelected();
        diagnosticsReady = false;
        txtDiagnostics.setText("Gerando diagnóstico local...");
        CompletableFuture<String> future = AsyncHelper.supplyAsync(
                () -> diagnosticsService.generateReport(includePaths),
                report -> {
                    diagnosticsReady = true;
                    txtDiagnostics.setText(report);
                },
                err -> {
                    diagnosticsReady = false;
                    String msg = err != null ? err.getMessage() : "Erro desconhecido";
                    txtDiagnostics.setText("Erro ao gerar diagnóstico: " + msg);
                }
        );
        this.diagnosticsFuture = future;
        return future;
    }

    @FXML
    public void handleCopyDiagnostics() {
        UiComponents.copyToClipboard(txtDiagnostics.getText());
    }

    @FXML
    public void handleExportDiagnostics() {
        if (diagnosticsReady && txtDiagnostics.getText() != null && !txtDiagnostics.getText().isBlank()) {
            openExportDialogAndWrite(txtDiagnostics.getText());
            return;
        }
        CompletableFuture<String> future = this.diagnosticsFuture;
        if (future == null || future.isCompletedExceptionally()) {
            future = handleGenerateDiagnostics();
        }
        future.whenComplete((report, throwable) -> AsyncHelper.runOnUiThread(() -> {
            if (throwable != null || report == null || report.isBlank()) {
                String details = throwable != null ? throwable.getMessage() : "Relatório vazio.";
                if (isWindowShowing()) {
                    UiComponents.showErrorWithDetails(
                            "Erro ao Gerar Diagnóstico",
                            "Não foi possível gerar o relatório antes da exportação.",
                            details);
                }
                return;
            }
            diagnosticsReady = true;
            txtDiagnostics.setText(report);
            openExportDialogAndWrite(report);
        }));
    }

    private void openExportDialogAndWrite(String report) {
        if (txtDiagnostics.getScene() == null || txtDiagnostics.getScene().getWindow() == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar Relatório de Diagnóstico");
        chooser.setInitialFileName(com.ffmpegstudio.domain.model.AppIdentity.diagnosticsFilename());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texto (*.txt)", "*.txt"));
        File f = chooser.showSaveDialog(txtDiagnostics.getScene().getWindow());
        if (f != null) {
            Path target = f.toPath();
            AsyncHelper.runAsync(
                    () -> {
                        try {
                            Files.writeString(target, report);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    },
                    null,
                    err -> {
                        if (isWindowShowing()) {
                            UiComponents.showErrorWithDetails(
                                    "Erro ao Exportar",
                                    "Não foi possível salvar o relatório.",
                                    err != null ? err.getMessage() : "Erro inesperado.");
                        }
                    }
            );
        }
    }

    private boolean isWindowShowing() {
        return lvHistory != null
                && lvHistory.getScene() != null
                && lvHistory.getScene().getWindow() != null
                && lvHistory.getScene().getWindow().isShowing();
    }

    private void showInfoAlert(String title, String header, String body) {
        if (!isWindowShowing()) return;
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(body);
        alert.showAndWait();
    }

    private void showWarningAlert(String title, String header, String body) {
        if (!isWindowShowing()) return;
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(body);
        alert.showAndWait();
    }

    private void showHistoryFeedback(String message, boolean warning) {
        if (lblHistoryFeedback != null) {
            lblHistoryFeedback.setText(message != null ? message : "");
        }
        if (historyFeedbackBox != null) {
            boolean hasMsg = message != null && !message.isBlank();
            historyFeedbackBox.getStyleClass().removeAll("callout-info", "callout-warning");
            historyFeedbackBox.getStyleClass().add(warning ? "callout-warning" : "callout-info");
            historyFeedbackBox.setVisible(hasMsg);
            historyFeedbackBox.setManaged(hasMsg);
        }
    }

    private class HistoryCell extends ListCell<JobHistoryEntry> {
        private final HBox root = new HBox(10);
        private final VBox info = new VBox(2);
        private final HBox titleRow = new HBox(6);
        private final Label lblOperation = new Label();
        private final Label lblOutput = new Label();
        private final Label lblDetails = new Label();
        private final Label lblBadge = new Label();
        private final Button btnOpenDir = new Button("Abrir Pasta");
        private final Button btnDup = new Button("Repetir / Duplicar na Fila");
        private final Button btnDel = new Button();

        HistoryCell() {
            root.setAlignment(Pos.CENTER_LEFT);
            titleRow.setAlignment(Pos.CENTER_LEFT);
            lblOperation.getStyleClass().add("cell-title");
            lblOutput.getStyleClass().add("cell-title");
            titleRow.getChildren().addAll(
                    lblOperation,
                    IconHelper.createIcon(IconHelper.ICON_ARROW_RIGHT, "button-icon", 0.65),
                    lblOutput
            );
            lblDetails.getStyleClass().add("cell-subtitle");
            info.getChildren().addAll(titleRow, lblDetails);
            HBox.setHgrow(info, Priority.ALWAYS);

            btnOpenDir.getStyleClass().addAll("button-primary", "button-sm");
            btnOpenDir.setGraphic(IconHelper.createIcon(IconHelper.ICON_FOLDER, "button-icon", 0.75));
            btnOpenDir.setTooltip(new Tooltip("Abrir a pasta do arquivo de saída no gerenciador de arquivos"));

            btnDup.getStyleClass().addAll("button-outline", "button-sm");
            btnDup.setTooltip(new Tooltip("Cria uma nova cópia desta operação na fila de processamento"));

            btnDel.getStyleClass().addAll("button-danger", "button-sm");
            btnDel.setGraphic(IconHelper.createIcon(IconHelper.ICON_STOP, "button-icon", 0.75));
            btnDel.setTooltip(new Tooltip("Excluir registro do histórico"));
            root.getChildren().addAll(info, lblBadge, btnOpenDir, btnDup, btnDel);
        }

        @Override
        protected void updateItem(JobHistoryEntry item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            Path outPath = Path.of(item.outputPath());
            lblOperation.setText(item.operationName());
            lblOutput.setText(outPath.getFileName() != null ? outPath.getFileName().toString() : item.outputPath());
            String when = item.createdAt() != null ? FMT.format(item.createdAt()) : "";
            String err = item.errorMessage() != null && !item.errorMessage().isBlank() ? " • " + item.errorMessage() : "";
            lblDetails.setText(when + " • " + item.operationDescription() + err);

            lblBadge.setText(item.status().name());
            lblBadge.getStyleClass().removeAll("badge", "badge-success", "badge-danger", "badge-neutral", "badge-warning");
            lblBadge.getStyleClass().add("badge");
            if (item.status() == JobStatus.COMPLETED) {
                lblBadge.getStyleClass().add("badge-success");
            } else if (item.status() == JobStatus.FAILED) {
                lblBadge.getStyleClass().add("badge-danger");
            } else if (item.status() == JobStatus.INTERRUPTED) {
                lblBadge.getStyleClass().add("badge-warning");
            } else {
                lblBadge.getStyleClass().add("badge-neutral");
            }

            btnOpenDir.setOnAction(e -> {
                com.ffmpegstudio.infrastructure.platform.DesktopIntegrationService.openDirectory(outPath);
                Path dir = outPath.getParent() != null ? outPath.getParent() : outPath;
                showHistoryFeedback("Abrindo pasta de destino: " + dir, false);
            });

            btnDup.setOnAction(e -> {
                Optional<ProcessingJob> reconstructed = historyRepo.reconstructJob(item);
                if (reconstructed.isEmpty()) {
                    showHistoryFeedback(
                            "Não foi possível repetir esta operação: snapshot incompatível para duplicação na fila.",
                            true);
                    return;
                }
                try {
                    ProcessingJob duplicated = queueService.duplicateJob(reconstructed.get());
                    showHistoryFeedback(
                            "Tarefa adicionada à fila com sucesso: " + duplicated.getTargetOutputPath().getFileName(),
                            false);
                } catch (IllegalArgumentException ex) {
                    showHistoryFeedback(
                            "Não foi possível repetir a tarefa na fila: " + ex.getMessage(),
                            true);
                }
            });

            btnDel.setOnAction(e -> AsyncHelper.runAsync(
                    () -> historyRepo.deleteHistoryEntry(item.id()),
                    HistoryController.this::refresh,
                    err2 -> showWarningAlert("Erro ao Excluir", "Não foi possível excluir o registro.", err2.getMessage())
            ));

            setGraphic(root);
        }
    }
}
