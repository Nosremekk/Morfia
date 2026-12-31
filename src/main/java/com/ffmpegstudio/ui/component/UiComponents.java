package com.ffmpegstudio.ui.component;

import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.ui.FFmpegStudioApp;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Reusable UI component helpers adhering to the Morfia Design System.
 */
public final class UiComponents {

    private UiComponents() {}

    public static void copyToClipboard(String text) {
        if (text == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    public static boolean confirmAction(String title, String header, String body) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(body);
        FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());
        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == ButtonType.OK;
    }

    public static void showErrorWithDetails(String title, String friendlyMessage, String technicalDetails) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(friendlyMessage);
        FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());
        if (technicalDetails != null && !technicalDetails.isBlank()) {
            TextArea area = new TextArea(technicalDetails);
            area.setEditable(false);
            area.setWrapText(true);
            area.setPrefRowCount(8);
            area.getStyleClass().add("mono-field");
            alert.getDialogPane().setExpandableContent(area);
        }
        alert.showAndWait();
    }

    public static VBox createEmptyState(String title, String subtitle) {
        return createEmptyState(null, title, subtitle);
    }

    public static VBox createEmptyState(Node icon, String title, String subtitle) {
        VBox box = new VBox(8);
        box.getStyleClass().add("empty-state");
        if (icon != null) {
            box.getChildren().add(icon);
        }
        Label t = new Label(title);
        t.getStyleClass().add("empty-state-title");
        t.setWrapText(true);
        Label s = new Label(subtitle);
        s.getStyleClass().add("empty-state-subtitle");
        s.setWrapText(true);
        box.getChildren().addAll(t, s);
        return box;
    }

    public static void showToast(StackPane host, String message, String actionLabel, Runnable onAction) {
        if (host == null || message == null || message.isBlank()) {
            return;
        }
        Runnable render = () -> {
            host.getChildren().removeIf(node -> node.getStyleClass().contains("toast"));

            HBox toast = new HBox(12);
            toast.getStyleClass().add("toast");
            toast.setAlignment(Pos.CENTER_LEFT);
            toast.setMaxWidth(Region.USE_PREF_SIZE);
            toast.setMaxHeight(Region.USE_PREF_SIZE);
            toast.setPickOnBounds(false);

            Label msgLabel = new Label(message);
            msgLabel.getStyleClass().add("toast-message");
            msgLabel.setWrapText(true);
            msgLabel.setMaxWidth(340);
            toast.getChildren().add(msgLabel);

            PauseTransition autoDismiss = new PauseTransition(Duration.seconds(4));
            autoDismiss.setOnFinished(e -> host.getChildren().remove(toast));

            if (actionLabel != null && !actionLabel.isBlank() && onAction != null) {
                Button actionBtn = new Button(actionLabel);
                actionBtn.getStyleClass().add("toast-action");
                actionBtn.setOnAction(e -> {
                    autoDismiss.stop();
                    host.getChildren().remove(toast);
                    onAction.run();
                });
                toast.getChildren().add(actionBtn);
            }

            StackPane.setAlignment(toast, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(toast, new Insets(18));
            host.getChildren().add(toast);
            autoDismiss.play();
        };

        if (Platform.isFxApplicationThread()) {
            render.run();
        } else {
            Platform.runLater(render);
        }
    }

    public static Optional<Path> resolveOutputConflict(Path desiredPath) {
        if (desiredPath == null) {
            return Optional.empty();
        }
        if (!Files.exists(desiredPath)) {
            return Optional.of(desiredPath);
        }

        Path uniquePath = generateUniquePath(desiredPath);
        String uniqueFileName = uniquePath.getFileName() != null
                ? uniquePath.getFileName().toString()
                : uniquePath.toString();

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Arquivo já existe");
        alert.setHeaderText("O arquivo \"" + desiredPath.getFileName() + "\" já existe.");
        alert.setContentText("Escolha como deseja prosseguir sem sobrescrever por engano:");
        FFmpegStudioApp.applyActiveTheme(alert.getDialogPane());

        ButtonType btnSaveUnique = new ButtonType("Salvar como " + uniqueFileName, ButtonBar.ButtonData.OK_DONE);
        ButtonType btnOverwrite = new ButtonType("Substituir", ButtonBar.ButtonData.OTHER);
        ButtonType btnCancel = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(btnSaveUnique, btnOverwrite, btnCancel);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isEmpty() || result.get() == btnCancel) {
            return Optional.empty();
        }
        if (result.get() == btnOverwrite) {
            return Optional.of(desiredPath);
        }
        return Optional.of(uniquePath);
    }

    private static Path generateUniquePath(Path desiredPath) {
        Path parent = desiredPath.getParent();
        String fileName = desiredPath.getFileName() != null ? desiredPath.getFileName().toString() : "output";
        int dotIndex = fileName.lastIndexOf('.');
        String baseName = dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
        String extension = dotIndex > 0 ? fileName.substring(dotIndex) : "";

        int counter = 1;
        Path candidate;
        do {
            String candidateName = baseName + " (" + counter + ")" + extension;
            candidate = parent != null ? parent.resolve(candidateName) : Path.of(candidateName);
            counter++;
        } while (Files.exists(candidate) && counter < 10_000);
        return candidate;
    }

    /**
     * Configures a ComboBox of ConversionPreset to show only the human-readable name
     * in the button area and a clean title + short description in the dropdown list.
     */
    public static void configurePresetComboBox(ComboBox<ConversionPreset> comboBox) {
        if (comboBox == null) {
            return;
        }
        comboBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ConversionPreset item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
            }
        });
        comboBox.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(ConversionPreset item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label title = new Label(item.name());
                title.getStyleClass().add("cell-title");

                VBox box = new VBox(2, title);
                box.setMaxWidth(340);
                if (item.description() != null && !item.description().isBlank()) {
                    Label desc = new Label(item.description());
                    desc.getStyleClass().add("cell-subtitle");
                    desc.setWrapText(true);
                    desc.setMaxWidth(340);
                    box.getChildren().add(desc);
                }
                setText(null);
                setGraphic(box);
            }
        });
    }
}
