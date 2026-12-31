package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.domain.model.ChapterInfo;
import com.ffmpegstudio.domain.model.ContainerFormat;
import com.ffmpegstudio.domain.model.FormatUtils;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.component.UiComponents;
import com.ffmpegstudio.ui.util.IconHelper;
import com.ffmpegstudio.ui.viewmodel.StreamsMetadataViewModel;
import com.ffmpegstudio.ui.viewmodel.StreamsMetadataViewModel.StreamItem;
import javafx.beans.binding.BooleanBinding;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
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
import javafx.scene.control.Tooltip;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;

public class StreamsMetadataController {

    @FXML private ScrollPane rootScroll;
    @FXML private HBox mediaCard;
    @FXML private Label lblMediaName;
    @FXML private ComboBox<ContainerFormat> cmbContainer;
    @FXML private ListView<StreamItem> lvStreams;
    @FXML private ListView<ChapterInfo> lvChapters;

    @FXML private TextField txtTitle;
    @FXML private TextField txtArtist;
    @FXML private TextField txtAlbum;
    @FXML private TextField txtDate;
    @FXML private TextField txtGenre;
    @FXML private TextField txtLanguage;
    @FXML private TextField txtCopyright;
    @FXML private TextField txtComment;
    @FXML private TextField txtDescription;
    @FXML private CheckBox chkClearAll;
    @FXML private CheckBox chkPreserveChapters;

    @FXML private TextField txtOutputPath;
    @FXML private ProgressBar progressBar;
    @FXML private Label lblStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnQueueRemux;
    @FXML private Button btnExecuteRemux;
    @FXML private Button btnQueueMeta;
    @FXML private Button btnExecuteMeta;

    private StreamsMetadataViewModel viewModel;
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
        viewModel = new StreamsMetadataViewModel(
                ctx.getAnalyzeMediaService(),
                ctx.getTranscodeMediaService(),
                ctx.getQueueService()
        );

        cmbContainer.getItems().setAll(ContainerFormat.values());
        cmbContainer.valueProperty().bindBidirectional(viewModel.targetContainerProperty());

        txtTitle.textProperty().bindBidirectional(viewModel.tagTitleProperty());
        txtArtist.textProperty().bindBidirectional(viewModel.tagArtistProperty());
        txtAlbum.textProperty().bindBidirectional(viewModel.tagAlbumProperty());
        txtDate.textProperty().bindBidirectional(viewModel.tagDateProperty());
        txtGenre.textProperty().bindBidirectional(viewModel.tagGenreProperty());
        txtLanguage.textProperty().bindBidirectional(viewModel.tagLanguageProperty());
        txtCopyright.textProperty().bindBidirectional(viewModel.tagCopyrightProperty());
        txtComment.textProperty().bindBidirectional(viewModel.tagCommentProperty());
        txtDescription.textProperty().bindBidirectional(viewModel.tagDescriptionProperty());
        chkClearAll.selectedProperty().bindBidirectional(viewModel.clearAllMetadataProperty());
        chkPreserveChapters.selectedProperty().bindBidirectional(viewModel.preserveChaptersProperty());

        txtOutputPath.textProperty().bindBidirectional(viewModel.outputPathProperty());
        lblStatus.textProperty().bind(viewModel.statusMessageProperty());
        progressBar.progressProperty().bind(viewModel.progressPercentageProperty());

        viewModel.currentMediaProperty().addListener((obs, o, mf) -> {
            if (mf != null) lblMediaName.setText(mf.fileName());
        });

        BooleanBinding actionDisabled = viewModel.isProcessingProperty().or(viewModel.currentMediaProperty().isNull());
        btnQueueRemux.disableProperty().bind(actionDisabled);
        btnExecuteRemux.disableProperty().bind(actionDisabled);
        btnQueueMeta.disableProperty().bind(actionDisabled);
        btnExecuteMeta.disableProperty().bind(actionDisabled);

        viewModel.isProcessingProperty().addListener((obs, o, proc) -> {
            btnCancel.setVisible(proc);
            btnCancel.setManaged(proc);
        });

        viewModel.errorAlertMessageProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && !newV.isBlank()
                    && lvStreams.getScene() != null
                    && lvStreams.getScene().getWindow() != null
                    && lvStreams.getScene().getWindow().isShowing()) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Aviso da Fila");
                alert.setHeaderText("Não foi possível adicionar à fila");
                alert.setContentText(newV);
                alert.showAndWait();
            }
        });

        lvStreams.setPlaceholder(UiComponents.createEmptyState(
                "Nenhuma faixa carregada",
                "Selecione um arquivo de mídia para inspecionar, reordenar ou editar suas faixas."));
        lvStreams.setItems(viewModel.getStreamItems());
        lvStreams.setCellFactory(p -> new StreamItemCell());

        lvChapters.setPlaceholder(UiComponents.createEmptyState(
                "Nenhum capítulo encontrado",
                "Os capítulos detectados na mídia carregada aparecerão aqui."));
        lvChapters.setItems(viewModel.getChapters());
        lvChapters.setCellFactory(p -> new ListCell<>() {
            @Override
            protected void updateItem(ChapterInfo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("Capítulo #%d: %s (%s -> %s)",
                            item.id(), item.title(),
                            FormatUtils.formatDuration(item.startTime()),
                            FormatUtils.formatDuration(item.endTime())));
                }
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

    @FXML
    public void handleSelectMedia() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar Mídia");
        File f = chooser.showOpenDialog(lvStreams.getScene().getWindow());
        if (f != null) viewModel.loadMedia(f.toPath());
    }

    @FXML
    public void handleBrowseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Arquivo Como");
        File f = chooser.showSaveDialog(lvStreams.getScene().getWindow());
        if (f != null) viewModel.outputPathProperty().set(f.getAbsolutePath());
    }

    @FXML public void handleExecuteRemux() { viewModel.executeRemux(); }
    @FXML public void handleQueueRemux() { viewModel.queueRemux(); }
    @FXML public void handleExecuteMeta() { viewModel.executeMetadataSave(); }
    @FXML public void handleQueueMeta() { viewModel.queueMetadataSave(); }
    @FXML public void handleCancel() { viewModel.cancel(); }

    private class StreamItemCell extends ListCell<StreamItem> {
        private final HBox root = new HBox(10);
        private final CheckBox chkInclude = new CheckBox();
        private final VBox info = new VBox(2);
        private final Label lblMain = new Label();
        private final Label lblSub = new Label();
        private final TextField txtStreamTitle = new TextField();
        private final TextField txtStreamLang = new TextField();
        private final CheckBox chkDefault = new CheckBox("Padrão");
        private final Button btnUp = new Button();
        private final Button btnDown = new Button();
        private StreamItem boundItem;

        StreamItemCell() {
            root.setAlignment(Pos.CENTER_LEFT);
            lblMain.getStyleClass().add("cell-title");
            lblSub.getStyleClass().add("cell-subtitle");
            info.getChildren().addAll(lblMain, lblSub);
            HBox.setHgrow(info, Priority.ALWAYS);

            txtStreamTitle.setPromptText("Título");
            txtStreamTitle.setPrefWidth(130);
            txtStreamLang.setPromptText("Idioma");
            txtStreamLang.setPrefWidth(60);
            chkInclude.setTooltip(new Tooltip("Marque para manter esta faixa no arquivo final; desmarque para removê-la."));
            chkDefault.setTooltip(new Tooltip("Flag Default: define esta faixa como padrão ao reproduzir o arquivo no player."));

            btnUp.getStyleClass().addAll("button-outline", "button-sm");
            btnUp.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_UP, "button-icon", 0.75));
            btnUp.setTooltip(new Tooltip("Mover faixa para cima"));

            btnDown.getStyleClass().addAll("button-outline", "button-sm");
            btnDown.setGraphic(IconHelper.createIcon(IconHelper.ICON_ARROW_DOWN, "button-icon", 0.75));
            btnDown.setTooltip(new Tooltip("Mover faixa para baixo"));

            btnUp.setOnAction(e -> {
                int idx = getIndex();
                if (idx > 0) viewModel.moveStreamUp(idx);
            });
            btnDown.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0) viewModel.moveStreamDown(idx);
            });

            root.getChildren().addAll(chkInclude, info, txtStreamTitle, txtStreamLang, chkDefault, btnUp, btnDown);
        }

        @Override
        protected void updateItem(StreamItem item, boolean empty) {
            super.updateItem(item, empty);
            if (boundItem != null) {
                chkInclude.selectedProperty().unbindBidirectional(boundItem.includedProperty());
                txtStreamTitle.textProperty().unbindBidirectional(boundItem.titleProperty());
                txtStreamLang.textProperty().unbindBidirectional(boundItem.languageProperty());
                chkDefault.selectedProperty().unbindBidirectional(boundItem.defaultFlagProperty());
                boundItem = null;
            }
            if (empty || item == null) {
                setGraphic(null);
                return;
            }

            lblMain.setText(String.format("0:%d [%s] %s", item.getGlobalIndex(), item.getStreamType().toUpperCase(), item.getCodecName()));
            lblSub.setText(item.getTechnicalDetails());

            chkInclude.selectedProperty().bindBidirectional(item.includedProperty());
            txtStreamTitle.textProperty().bindBidirectional(item.titleProperty());
            txtStreamLang.textProperty().bindBidirectional(item.languageProperty());
            chkDefault.selectedProperty().bindBidirectional(item.defaultFlagProperty());
            boundItem = item;

            int idx = getIndex();
            btnUp.setDisable(idx <= 0);
            btnDown.setDisable(idx < 0 || idx >= viewModel.getStreamItems().size() - 1);
            setGraphic(root);
        }
    }
}
