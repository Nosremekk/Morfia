package com.ffmpegstudio.ui.controller;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.domain.model.AppIdentity;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.infrastructure.platform.ExecutableResolver;
import com.ffmpegstudio.infrastructure.platform.PlatformInfo;
import com.ffmpegstudio.ui.AppContext;
import com.ffmpegstudio.ui.util.AsyncHelper;
import com.ffmpegstudio.ui.util.UiPreferences;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 3-step guided setup wizard for external FFmpeg & FFprobe configuration
 * plus centralized product & MIT license information.
 */
public class SetupWizardController {

    private static final int TOTAL_STEPS = 3;

    @FXML private Label lblStepIndicator;
    @FXML private ProgressBar stepProgress;
    @FXML private Label lblStepHeading;
    @FXML private Label lblStepDescription;
    @FXML private Label lblDetectionBadge;
    @FXML private VBox stepContentBox;
    @FXML private Separator manualSeparator;
    @FXML private VBox manualPathsBox;
    @FXML private TextField txtFfmpegPath;
    @FXML private TextField txtFfprobePath;
    @FXML private TextArea txtDetailsOutput;
    @FXML private Button btnActionPrimary;
    @FXML private Button btnPrev;
    @FXML private Button btnNext;
    @FXML private Label lblAboutIdentity;
    @FXML private Label lblAboutLicense;

    private MainLayoutController mainController;
    private ManageSettingsUseCase settingsUseCase;
    private DetectCapabilitiesUseCase capabilitiesUseCase;
    private int currentStep = 1;
    private boolean autoDetectionSucceeded = false;
    private final AtomicLong stepGeneration = new AtomicLong(0L);

    public void setMainController(MainLayoutController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        AppContext ctx = AppContext.getInstance();
        this.settingsUseCase = ctx.getSettingsService();
        this.capabilitiesUseCase = ctx.getCapabilitiesService();

        AppSettings settings = settingsUseCase.getSettings();
        txtFfmpegPath.setText(settings.ffmpegPath());
        txtFfprobePath.setText(settings.ffprobePath());

        lblAboutIdentity.setText(AppIdentity.DISPLAY_NAME + " — " + AppIdentity.SUBTITLE
                + " | v" + AppIdentity.VERSION + " (" + AppIdentity.APPLICATION_ID + ")");
        lblAboutLicense.setText("Licença: " + AppIdentity.LICENSE_SPDX
                + " • Copyright (c) " + AppIdentity.COPYRIGHT_YEAR + " " + AppIdentity.COPYRIGHT_HOLDER
                + " • " + AppIdentity.OFFICIAL_URL);

        renderStep();
    }

    @FXML
    public void handlePrevStep() {
        if (currentStep > 1) {
            currentStep--;
            renderStep();
        }
    }

    @FXML
    public void handleNextStep() {
        if (currentStep == 1 && autoDetectionSucceeded) {
            currentStep = 3;
            renderStep();
        } else if (currentStep < TOTAL_STEPS) {
            currentStep++;
            renderStep();
        } else {
            persistAndFinish();
        }
    }

    @FXML
    public void handleSkipForNow() {
        if (mainController != null) {
            mainController.showDashboard();
        }
    }

    @FXML
    public void handleBrowseFfmpeg() {
        chooseExecutable("Selecionar Executável FFmpeg", txtFfmpegPath);
    }

    @FXML
    public void handleBrowseFfprobe() {
        chooseExecutable("Selecionar Executável FFprobe", txtFfprobePath);
    }

    @FXML
    public void handleStepAction() {
        switch (currentStep) {
            case 1 -> runAutoDetection();
            case 2 -> runPathValidation();
            case 3 -> runFinalCheck();
            default -> runAutoDetection();
        }
    }

    private void renderStep() {
        stepGeneration.incrementAndGet();
        stepProgress.setProgress((double) currentStep / TOTAL_STEPS);
        btnPrev.setDisable(currentStep == 1);

        boolean showManual = (currentStep == 2);
        manualPathsBox.setVisible(showManual);
        manualPathsBox.setManaged(showManual);
        if (manualSeparator != null) {
            manualSeparator.setVisible(showManual);
            manualSeparator.setManaged(showManual);
        }

        switch (currentStep) {
            case 1 -> {
                lblStepIndicator.setText("Etapa 1 de 3 — Detecção Automática");
                lblStepHeading.setText("1. Detecção Automática do Ambiente");
                lblStepDescription.setText("Identificamos seu sistema operacional, procuramos FFmpeg e FFprobe automaticamente e verificamos versões e codecs disponíveis.");
                btnActionPrimary.setText("Detectar Novamente");
                btnNext.setText(autoDetectionSucceeded ? "Ir para Conclusão" : "Seleção Manual");
                runAutoDetection();
            }
            case 2 -> {
                lblStepIndicator.setText("Etapa 2 de 3 — Seleção Manual e Instalação");
                lblStepHeading.setText("2. Seleção Manual e Instruções de Instalação");
                lblStepDescription.setText("Se algum executável não foi encontrado, aponte os caminhos abaixo ou siga as instruções de instalação para o seu sistema operacional.");
                btnActionPrimary.setText("Validar Caminhos");
                btnNext.setText("Ir para Teste Final");
                setBadge("Ajuste manual", "badge-info");
                showInstallInstructions();
            }
            case 3 -> {
                lblStepIndicator.setText("Etapa 3 de 3 — Teste Final e Conclusão");
                lblStepHeading.setText("3. Teste Final e Conclusão");
                lblStepDescription.setText("Validando os executáveis selecionados antes de salvar e liberar todas as ferramentas.");
                btnActionPrimary.setText("Testar Novamente");
                btnNext.setText("Concluir e Salvar");
                runFinalCheck();
            }
            default -> {
            }
        }
    }

    private void setBadge(String text, String styleClass) {
        if (lblDetectionBadge == null) return;
        lblDetectionBadge.getStyleClass().removeAll("badge-success", "badge-warning", "badge-danger", "badge-info");
        lblDetectionBadge.getStyleClass().add(styleClass);
        lblDetectionBadge.setText(text);
    }

    private record AutoDetectionSummary(
            PlatformInfo platformInfo,
            String resolvedFfmpegPath,
            String ffmpegSource,
            String resolvedFfprobePath,
            String ffprobeSource,
            ExecutableInfo ffmpegInfo,
            ExecutableInfo ffprobeInfo,
            FFmpegCapabilities capabilities
    ) {}

    private void runAutoDetection() {
        long gen = stepGeneration.incrementAndGet();
        String configuredFfmpeg = txtFfmpegPath.getText() != null ? txtFfmpegPath.getText().trim() : "";
        String configuredFfprobe = txtFfprobePath.getText() != null ? txtFfprobePath.getText().trim() : "";
        setBadge("Detectando...", "badge-info");
        txtDetailsOutput.setText("Identificando sistema operacional, buscando FFmpeg/FFprobe e inspecionando codecs...");

        AsyncHelper.supplyAsync(() -> {
            PlatformInfo platform = PlatformInfo.detect();
            ExecutableResolver resolver = ExecutableResolver.current();

            Optional<ExecutableResolver.ResolvedExecutable> ffResolved = resolver.resolve("ffmpeg", configuredFfmpeg);
            Optional<ExecutableResolver.ResolvedExecutable> fpResolved = resolver.resolve("ffprobe", configuredFfprobe);

            String ffPath = ffResolved.map(r -> r.path().toString()).orElse(configuredFfmpeg);
            String fpPath = fpResolved.map(r -> r.path().toString()).orElse(configuredFfprobe);
            String ffSrc = ffResolved.map(r -> String.valueOf(r.source())).orElse("não encontrado");
            String fpSrc = fpResolved.map(r -> String.valueOf(r.source())).orElse("não encontrado");

            ExecutableInfo ffInfo = capabilitiesUseCase.checkFFmpeg(ffPath);
            ExecutableInfo fpInfo = capabilitiesUseCase.checkFFprobe(fpPath);
            FFmpegCapabilities caps = ffInfo.isAvailable()
                    ? capabilitiesUseCase.getCapabilities(ffPath)
                    : FFmpegCapabilities.empty();

            return new AutoDetectionSummary(platform, ffPath, ffSrc, fpPath, fpSrc, ffInfo, fpInfo, caps);
        }, summary -> {
            if (stepGeneration.get() != gen) return;

            if (summary.resolvedFfmpegPath() != null && !summary.resolvedFfmpegPath().isBlank()) {
                txtFfmpegPath.setText(summary.resolvedFfmpegPath());
            }
            if (summary.resolvedFfprobePath() != null && !summary.resolvedFfprobePath().isBlank()) {
                txtFfprobePath.setText(summary.resolvedFfprobePath());
            }

            boolean allOk = summary.ffmpegInfo().isAvailable() && summary.ffprobeInfo().isAvailable();
            autoDetectionSucceeded = allOk;

            if (allOk) {
                setBadge("Detectado e pronto", "badge-success");
                btnNext.setText("Ir para Conclusão");
            } else {
                setBadge("Configuração necessária", "badge-warning");
                btnNext.setText("Seleção Manual");
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Sistema: ").append(summary.platformInfo().osName()).append(" ")
                    .append(summary.platformInfo().osVersion())
                    .append(" (").append(summary.platformInfo().architecture()).append(")\n");
            sb.append("Java Runtime: ").append(System.getProperty("java.version")).append("\n\n");

            sb.append("FFmpeg: ").append(summary.ffmpegInfo().isAvailable()
                    ? "OK — " + summary.ffmpegInfo().version() + " [" + summary.resolvedFfmpegPath() + " • " + summary.ffmpegSource() + "]"
                    : "NÃO ENCONTRADO").append("\n");
            sb.append("FFprobe: ").append(summary.ffprobeInfo().isAvailable()
                    ? "OK — " + summary.ffprobeInfo().version() + " [" + summary.resolvedFfprobePath() + " • " + summary.ffprobeSource() + "]"
                    : "NÃO ENCONTRADO").append("\n");

            if (summary.ffmpegInfo().isAvailable()) {
                FFmpegCapabilities caps = summary.capabilities();
                sb.append("\nCapacidades detectadas:\n");
                sb.append("- Encoders: ").append(caps.encoders().size())
                        .append(" (H.264=").append(caps.hasEncoder("libx264"))
                        .append(", H.265=").append(caps.hasEncoder("libx265"))
                        .append(", AAC=").append(caps.hasEncoder("aac")).append(")\n");
                sb.append("- Aceleração de hardware: ")
                        .append(caps.hardwareAccelerators().isEmpty() ? "somente CPU (totalmente suportado)" : caps.hardwareAccelerators())
                        .append("\n");
            } else {
                sb.append("\nAvance para a Etapa 2 para informar os caminhos manualmente ou ver como instalar.");
            }

            txtDetailsOutput.setText(sb.toString());
        }, err -> {
            if (stepGeneration.get() != gen) return;
            autoDetectionSucceeded = false;
            setBadge("Erro na detecção", "badge-danger");
            btnNext.setText("Seleção Manual");
            txtDetailsOutput.setText("Falha na detecção automática: " + (err != null ? err.getMessage() : "erro desconhecido"));
        });
    }

    private void showInstallInstructions() {
        PlatformInfo info = PlatformInfo.detect();
        String instructions = switch (info.osFamily()) {
            case LINUX -> """
                    Como instalar FFmpeg no Linux:
                    - Fedora:
                        sudo dnf install ffmpeg-free   # ou ffmpeg via RPM Fusion
                    - Debian / Ubuntu:
                        sudo apt update && sudo apt install ffmpeg
                    - Arch Linux:
                        sudo pacman -S ffmpeg

                    Após instalar, clique em 'Validar Caminhos' ou selecione os executáveis acima.
                    """;
            case WINDOWS -> """
                    Como instalar FFmpeg no Windows:
                    - Via Winget (recomendado):
                        winget install Gyan.FFmpeg
                    - Ou baixe um build confiável (Gyan.dev / BtbN), extraia em uma pasta fixa
                      e selecione 'ffmpeg.exe' e 'ffprobe.exe' nos campos acima.
                    """;
            case MACOS -> """
                    Como instalar FFmpeg no macOS:
                    - Via Homebrew:
                        brew install ffmpeg

                    Os binários costumam ficar em /opt/homebrew/bin (Apple Silicon) ou /usr/local/bin (Intel).
                    """;
            default -> "Instale o FFmpeg e FFprobe oficiais para o seu sistema e informe os caminhos nos campos acima.";
        };
        txtDetailsOutput.setText(instructions);
    }

    private void runPathValidation() {
        long gen = stepGeneration.incrementAndGet();
        String ffPath = txtFfmpegPath.getText() != null ? txtFfmpegPath.getText().trim() : "";
        String fpPath = txtFfprobePath.getText() != null ? txtFfprobePath.getText().trim() : "";
        setBadge("Validando...", "badge-info");
        txtDetailsOutput.setText("Validando caminhos informados...");

        AsyncHelper.supplyAsync(() -> {
            ExecutableInfo ffInfo = capabilitiesUseCase.checkFFmpeg(ffPath);
            ExecutableInfo fpInfo = capabilitiesUseCase.checkFFprobe(fpPath);
            return new ExecutableInfo[]{ffInfo, fpInfo};
        }, infos -> {
            if (stepGeneration.get() != gen) return;
            ExecutableInfo ff = infos[0];
            ExecutableInfo fp = infos[1];
            boolean ok = ff.isAvailable() && fp.isAvailable();
            autoDetectionSucceeded = ok;
            setBadge(ok ? "Caminhos válidos" : "Verifique os caminhos", ok ? "badge-success" : "badge-warning");
            txtDetailsOutput.setText(
                    "Validação manual:\n"
                            + "- FFmpeg (" + ffPath + "): " + (ff.isAvailable() ? "OK (" + ff.version() + ")" : "INDISPONÍVEL") + "\n"
                            + "- FFprobe (" + fpPath + "): " + (fp.isAvailable() ? "OK (" + fp.version() + ")" : "INDISPONÍVEL") + "\n\n"
                            + (ok ? "Tudo certo! Clique em 'Ir para Teste Final' para concluir." : "Corrija o caminho ou siga as instruções de instalação do seu sistema.")
            );
        }, err -> {
            if (stepGeneration.get() != gen) return;
            setBadge("Erro na validação", "badge-danger");
            txtDetailsOutput.setText("Erro ao validar caminhos: " + (err != null ? err.getMessage() : "erro desconhecido"));
        });
    }

    private void runFinalCheck() {
        long gen = stepGeneration.incrementAndGet();
        String ffPath = txtFfmpegPath.getText() != null ? txtFfmpegPath.getText().trim() : "";
        String fpPath = txtFfprobePath.getText() != null ? txtFfprobePath.getText().trim() : "";
        setBadge("Testando...", "badge-info");
        txtDetailsOutput.setText("Executando teste final dos executáveis...");

        AsyncHelper.supplyAsync(() -> {
            ExecutableInfo ff = capabilitiesUseCase.checkFFmpeg(ffPath);
            ExecutableInfo fp = capabilitiesUseCase.checkFFprobe(fpPath);
            return new ExecutableInfo[]{ff, fp};
        }, infos -> {
            if (stepGeneration.get() != gen) return;
            ExecutableInfo ff = infos[0];
            ExecutableInfo fp = infos[1];
            boolean ok = ff.isAvailable() && fp.isAvailable();
            setBadge(ok ? "Pronto para uso" : "Pendente", ok ? "badge-success" : "badge-warning");
            txtDetailsOutput.setText(
                    "Resultado do Teste Final:\n"
                            + "- FFmpeg (" + ffPath + "): " + (ff.isAvailable() ? "OK (" + ff.version() + ")" : "INDISPONÍVEL") + "\n"
                            + "- FFprobe (" + fpPath + "): " + (fp.isAvailable() ? "OK (" + fp.version() + ")" : "INDISPONÍVEL") + "\n\n"
                            + (ok
                            ? "Ambiente validado! Clique em 'Concluir e Salvar' para começar a usar o Morfia."
                            : "Você ainda pode salvar e voltar depois; as ferramentas de mídia ficarão desabilitadas até configurar.")
            );
        }, err -> {
            if (stepGeneration.get() != gen) return;
            setBadge("Erro no teste", "badge-danger");
            txtDetailsOutput.setText("Erro no teste final: " + (err != null ? err.getMessage() : "erro desconhecido"));
        });
    }

    private void persistAndFinish() {
        AppSettings updated = settingsUseCase.getSettings()
                .withFfmpegPath(txtFfmpegPath.getText().trim())
                .withFfprobePath(txtFfprobePath.getText().trim());
        settingsUseCase.updateSettings(updated);
        if (mainController != null) {
            mainController.onSettingsUpdated();
            mainController.showDashboard();
            mainController.showToast("Configuração do FFmpeg salva.");
        }
    }

    private void chooseExecutable(String title, TextField targetField) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        File lastDir = UiPreferences.getLastDirectory();
        if (lastDir != null) {
            chooser.setInitialDirectory(lastDir);
        }
        File file = chooser.showOpenDialog(targetField.getScene().getWindow());
        if (file != null) {
            UiPreferences.saveLastDirectory(file);
            Path selected = file.toPath().toAbsolutePath().normalize();
            targetField.setText(selected.toString());
        }
    }
}
