package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.ui.util.AsyncHelper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

public class DashboardViewModel {
    private final DetectCapabilitiesUseCase capabilitiesUseCase;
    private final ManageSettingsUseCase settingsUseCase;

    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final BooleanProperty ready = new SimpleBooleanProperty(false);
    private final StringProperty ffmpegVersionText = new SimpleStringProperty("Verificando...");
    private final StringProperty ffprobeVersionText = new SimpleStringProperty("Verificando...");

    public DashboardViewModel(DetectCapabilitiesUseCase capabilitiesUseCase, ManageSettingsUseCase settingsUseCase) {
        this.capabilitiesUseCase = capabilitiesUseCase;
        this.settingsUseCase = settingsUseCase;
    }

    public void loadStats() {
        loading.set(true);
        AppSettings settings = settingsUseCase.getSettings();

        AsyncHelper.supplyAsync(
                () -> {
                    ExecutableInfo ffmpeg = capabilitiesUseCase.checkFFmpeg(settings.ffmpegPath());
                    ExecutableInfo ffprobe = capabilitiesUseCase.checkFFprobe(settings.ffprobePath());
                    return new DashboardData(ffmpeg, ffprobe);
                },
                data -> {
                    loading.set(false);
                    if (data.ffmpeg.isAvailable()) {
                        ffmpegVersionText.set("FFmpeg " + data.ffmpeg.version());
                    } else {
                        ffmpegVersionText.set("FFmpeg não encontrado");
                    }

                    if (data.ffprobe.isAvailable()) {
                        ffprobeVersionText.set("FFprobe " + data.ffprobe.version());
                    } else {
                        ffprobeVersionText.set("FFprobe não encontrado");
                    }

                    ready.set(data.ffmpeg.isAvailable());
                },
                err -> {
                    loading.set(false);
                    ffmpegVersionText.set("Erro ao verificar FFmpeg");
                    ready.set(false);
                }
        );
    }

    public record DashboardData(
            ExecutableInfo ffmpeg,
            ExecutableInfo ffprobe
    ) {}

    public BooleanProperty loadingProperty() { return loading; }
    public BooleanProperty readyProperty() { return ready; }
    public StringProperty ffmpegVersionTextProperty() { return ffmpegVersionText; }
    public StringProperty ffprobeVersionTextProperty() { return ffprobeVersionText; }
}
