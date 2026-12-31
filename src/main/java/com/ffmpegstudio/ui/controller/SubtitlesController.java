package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.ContainerFormat;
import com.ffmpegstudio.domain.model.SubtitleFormat;
import com.ffmpegstudio.domain.model.SubtitleOperation.SubtitleAction;
import com.ffmpegstudio.domain.model.SubtitleStream;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.viewmodel.SubtitlesViewModel;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.util.Locale;
import java.util.Set;

public class SubtitlesController {

    private static final Set<String> SUBTITLE_EXTENSIONS = Set.of(".srt", ".ass", ".ssa", ".vtt", ".sup", ".sub");

    @FXML private ScrollPane rootScroll;
    @FXML private HBox mediaCard;
    @FXML private Label lblMediaName;
    @FXML private Label lblSubCount;
    @FXML private ListView<SubtitleStream> lvSubtitles;
    @FXML private Button btnRevertDefaults;
    @FXML private ComboBox<SubtitleAction> cmbAction;
    @FXML private VBox boxFormat;
    @FXML private ComboBox<SubtitleFormat> cmbFormat;
    @FXML private VBox boxContainer;
    @FXML private ComboBox<ContainerFormat> cmbContainer;
    @FXML private Label lblActionHint;
    @FXML private VBox boxExternalSub;
    @FXML private Label lblExternalSub;
    @FXML private TextField txtExternalSub;
    @FXML private HBox boxMetadataRow;
    @FXML private VBox boxLanguage;
    @FXML private TextField txtLanguage;
    @FXML private VBox boxTitle;
    @FXML private TextField txtTitle;
    @FXML private VBox boxOffset;
    @FXML private TextField txtOffset;
    @FXML private HBox boxFlags;
    @FXML private CheckBox chkDefault;
    @FXML private CheckBox chkForced;
    @FXML private TextField txtOutputPath;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnQueue;
    @FXML private Button btnExecute;

    private SubtitlesViewModel viewModel;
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
        viewModel = new SubtitlesViewModel(
                ctx.getAnalyzeMediaService(),
                ctx.getTranscodeMediaService(),
                ctx.getQueueService(),
                ctx.getSettingsService(),
                ctx.getCapabilitiesService()
        );

        cmbAction.getItems().setAll(SubtitleAction.values());
        cmbAction.setConverter(new StringConverter<>() {
            @Override
            public String toString(SubtitleAction action) {
                if (action == null) return "";
                return switch (action) {
                    case EXTRACT -> "Extrair legenda para arquivo separado";
                    case EMBED_SOFT -> "Adicionar faixa selecionável (sem recodificar)";
                    case BURN_IN -> "Fixar legenda permanentemente no vídeo";
                    case REMOVE -> "Remover faixa de legenda do vídeo";
                    case UPDATE_METADATA -> "Editar idioma, título e opções da faixa";
                };
            }

            @Override
            public SubtitleAction fromString(String string) {
                return cmbAction.getValue();
            }
        });
        cmbAction.valueProperty().bindBidirectional(viewModel.selectedActionProperty());
        cmbAction.valueProperty().addListener((obs, o, action) -> updateActionFields(action));
        updateActionFields(cmbAction.getValue());

        cmbFormat.getItems().setAll(SubtitleFormat.values());
        cmbFormat.valueProperty().bindBidirectional(viewModel.targetFormatProperty());

        cmbContainer.getItems().setAll(ContainerFormat.values());
        cmbContainer.valueProperty().bindBidirectional(viewModel.targetContainerProperty());

        txtExternalSub.textProperty().bindBidirectional(viewModel.externalSubPathProperty());
        txtLanguage.textProperty().bindBidirectional(viewModel.languageProperty());
        txtTitle.textProperty().bindBidirectional(viewModel.titleProperty());
        txtOffset.textProperty().bindBidirectional(viewModel.timeOffsetTextProperty());
        chkDefault.selectedProperty().bindBidirectional(viewModel.defaultFlagProperty());
        chkForced.selectedProperty().bindBidirectional(viewModel.forcedFlagProperty());
        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());

        lblStatus.textProperty().bind(viewModel.statusMessageProperty());
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());

        viewModel.currentMediaProperty().addListener((obs, o, mf) -> {
            if (mf != null) {
                lblMediaName.setText(mf.fileName());
                lblSubCount.setText(viewModel.getSubtitleStreams().size() + " legendas");
            }
        });

        btnExecute.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaProperty().isNull()));
        btnQueue.disableProperty().bind(viewModel.isProcessingProperty().or(viewModel.currentMediaProperty().isNull()));
        if (btnRevertDefaults != null) {
            btnRevertDefaults.disableProperty().bind(viewModel.isProcessingProperty());
        }

        viewModel.isProcessingProperty().addListener((obs, o, proc) -> {
            btnCancel.setVisible(proc);
            btnCancel.setManaged(proc);
        });

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && lvSubtitles.getScene() != null
                    && lvSubtitles.getScene().getWindow() != null
                    && lvSubtitles.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        lvSubtitles.setPlaceholder(UiComponents.createEmptyState(
                "Nenhuma faixa de legenda encontrada",
                "Carregue um vídeo para listar faixas embutidas ou adicione um arquivo de legenda externo."));
        lvSubtitles.setItems(viewModel.getSubtitleStreams());
        lvSubtitles.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(SubtitleStream item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                SubtitleFormat fmt = SubtitleFormat.fromCodecOrExtension(item.codecName());
                String kind = fmt.isTextBased() ? "Texto" : "Imagem";
                String flags = (item.isDefault() ? " [DEFAULT]" : "") + (item.isForced() ? " [FORCED]" : "");
                setText(String.format("Faixa #%d (Global %d) — %s (%s) • Idioma: %s • %s%s",
                        getIndex(), item.index(), item.codecName(), kind, item.language(),
                        item.title().isBlank() ? "Sem título" : item.title(), flags));
            }
        });

        lvSubtitles.getSelectionModel().selectedIndexProperty().addListener((obs, o, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                viewModel.selectedStreamIndexProperty().set(idx.intValue());
                SubtitleStream sel = lvSubtitles.getItems().get(idx.intValue());
                viewModel.languageProperty().set(sel.language());
                viewModel.titleProperty().set(sel.title());
                viewModel.defaultFlagProperty().set(sel.isDefault());
                viewModel.forcedFlagProperty().set(sel.isForced());
            }
        });

        setupDragAndDrop();
    }

    private void setupDragAndDrop() {
        if (rootScroll == null) return;
        rootScroll.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        rootScroll.setOnDragEntered(e -> {
            if (e.getDragboard().hasFiles() && mediaCard != null) {
                if (!mediaCard.getStyleClass().contains("dropzone-hover")) {
                    mediaCard.getStyleClass().add("dropzone-hover");
                }
            }
        });
        rootScroll.setOnDragExited(e -> {
            if (mediaCard != null) {
                mediaCard.getStyleClass().remove("dropzone-hover");
            }
        });
        rootScroll.setOnDragDropped(e -> {
            if (mediaCard != null) {
                mediaCard.getStyleClass().remove("dropzone-hover");
            }
            if (e.getDragboard().hasFiles()) {
                boolean handled = false;
                for (File file : e.getDragboard().getFiles()) {
                    if (file == null || !file.isFile()) continue;
                    String lower = file.getName().toLowerCase(Locale.ROOT);
                    boolean isSubtitle = SUBTITLE_EXTENSIONS.stream().anyMatch(lower::endsWith);
                    if (isSubtitle) {
                        viewModel.externalSubPathProperty().set(file.getAbsolutePath());
                        viewModel.statusMessageProperty().set("Legenda externa selecionada: " + file.getName());
                    } else {
                        viewModel.loadMedia(file.toPath());
                    }
                    handled = true;
                }
                if (handled) {
                    e.setDropCompleted(true);
                }
                e.consume();
            }
        });
    }

    private void setNodeVisible(Node node, boolean visible) {
        if (node != null) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }

    private void updateActionFields(SubtitleAction action) {
        SubtitleAction effective = action != null ? action : SubtitleAction.EMBED_SOFT;

        boolean showFormat = effective == SubtitleAction.EXTRACT;
        boolean showContainer = effective != SubtitleAction.EXTRACT;
        boolean showExternalSub = effective == SubtitleAction.EMBED_SOFT || effective == SubtitleAction.BURN_IN;
        boolean showLangTitle = effective == SubtitleAction.EMBED_SOFT || effective == SubtitleAction.UPDATE_METADATA;
        boolean showOffset = effective == SubtitleAction.EMBED_SOFT;
        boolean showMetadataRow = showLangTitle || showOffset;
        boolean showFlags = effective == SubtitleAction.EMBED_SOFT || effective == SubtitleAction.UPDATE_METADATA;

        setNodeVisible(boxFormat, showFormat);
        setNodeVisible(boxContainer, showContainer);
        setNodeVisible(boxExternalSub, showExternalSub);
        setNodeVisible(boxMetadataRow, showMetadataRow);
        setNodeVisible(boxLanguage, showLangTitle);
        setNodeVisible(boxTitle, showLangTitle);
        setNodeVisible(boxOffset, showOffset);
        setNodeVisible(boxFlags, showFlags);

        if (lblExternalSub != null) {
            lblExternalSub.setText(effective == SubtitleAction.BURN_IN
                    ? "Arquivo de Legenda Externa (opcional — deixe em branco para usar a faixa selecionada acima)"
                    : "Arquivo de Legenda Externa (.srt, .ass, .vtt)");
        }

        if (lblActionHint != null) {
            lblActionHint.setText(switch (effective) {
                case EXTRACT -> "Salva a faixa de legenda selecionada acima em um arquivo de texto separado.";
                case EMBED_SOFT -> "Adiciona a legenda como faixa selecionável no player, mantendo o vídeo original sem recodificar.";
                case BURN_IN -> "Grava o texto da legenda diretamente na imagem do vídeo (requer recodificação e não pode ser desativada depois).";
                case REMOVE -> "Remove a faixa de legenda selecionada acima sem alterar a qualidade de vídeo ou áudio.";
                case UPDATE_METADATA -> "Atualiza idioma, nome e opções de reprodução da faixa selecionada acima sem recodificar.";
            });
        }

        if (btnExecute != null) {
            btnExecute.setText(switch (effective) {
                case EXTRACT -> "Extrair Legenda";
                case EMBED_SOFT -> "Adicionar Legenda";
                case BURN_IN -> "Fixar Legenda";
                case REMOVE -> "Remover Legenda";
                case UPDATE_METADATA -> "Salvar Alterações";
            });
        }
    }

    @FXML
    public void handleSelectMedia() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Vídeo");
        File f = chooser.showOpenDialog(lvSubtitles.getScene().getWindow());
        if (f != null) {
            viewModel.loadMedia(f.toPath());
        }
    }

    @FXML
    public void handleSelectExternalSub() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Arquivo de Legenda");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Legendas", "*.srt", "*.ass", "*.ssa", "*.vtt", "*.sup", "*.sub"));
        File f = chooser.showOpenDialog(lvSubtitles.getScene().getWindow());
        if (f != null) {
            viewModel.externalSubPathProperty().set(f.getAbsolutePath());
        }
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Arquivo Como");
        File f = chooser.showSaveDialog(lvSubtitles.getScene().getWindow());
        if (f != null) {
            viewModel.outputPathProperty().set(f.getAbsolutePath());
        }
    }

    @FXML
    public void handleRevertDefaults() {
        viewModel.externalSubPathProperty().set("");
        viewModel.languageProperty().set("");
        viewModel.titleProperty().set("");
        viewModel.timeOffsetTextProperty().set("0.0");
        viewModel.defaultFlagProperty().set(false);
        viewModel.forcedFlagProperty().set(false);
        viewModel.statusMessageProperty().set("Parâmetros de legenda revertidos para o padrão.");
    }

    @FXML public void handleExecute() { viewModel.execute(); }
    @FXML public void handleAddToQueue() { viewModel.addToQueue(); }
    @FXML public void handleCancel() { viewModel.cancel(); }
}
