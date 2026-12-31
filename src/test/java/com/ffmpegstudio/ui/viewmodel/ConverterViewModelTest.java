package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.domain.model.AudioCodecOption;
import com.ffmpegstudio.domain.model.ContainerFormat;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.PresetSpeed;
import com.ffmpegstudio.domain.model.ResolutionPreset;
import com.ffmpegstudio.domain.model.VideoCodecOption;
import com.ffmpegstudio.ui.util.AsyncHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ConverterViewModel Unit Tests")
class ConverterViewModelTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        AsyncHelper.setUiDispatcherForTest(Runnable::run);
    }

    @AfterEach
    void tearDown() {
        AsyncHelper.setUiDispatcherForTest(null);
    }

    @Test
    @DisplayName("Should sync CRF on preset apply, block overwrite, raise collision alert, and format friendly errors")
    void shouldSyncPresetProtectOverwriteHandleCollisionAndFormatErrors() throws Exception {
        Path input = Files.writeString(tempDir.resolve("source.mp4"), "data");
        ConversionPreset preset = customPreset("p-crf18", "High Quality MKV", 18);
        FakeQueueUseCase queue = new FakeQueueUseCase();

        ConverterViewModel vm = new ConverterViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(15), true, 0)),
                failingTranscodeUseCase("Permission denied opening output"),
                settingsUseCase(tempDir),
                presetsUseCase(List.of(preset)),
                queue
        );

        assertEquals(1, vm.getAvailablePresets().size());

        vm.loadMediaFile(input);
        awaitCondition(() -> vm.isMediaLoadedProperty().get()
                && vm.statusMessageProperty().get().startsWith("Loaded ")
                && !vm.outputPathProperty().get().isBlank());

        // Preset CRF sync
        vm.applyPreset(preset);
        assertEquals(18, vm.crfValueProperty().get());
        assertEquals(ContainerFormat.MKV, vm.selectedContainerProperty().get());

        // Overwrite protection
        vm.outputPathProperty().set(input.toString());
        vm.startConversion();
        assertFalse(vm.isTranscodingProperty().get());
        assertTrue(vm.statusMessageProperty().get().contains("sobrescreveria"));

        vm.addToQueue();
        assertTrue(queue.addedJobs.isEmpty());

        // Collision alert
        vm.outputPathProperty().set(tempDir.resolve("out.mkv").toString());
        queue.collisionToThrow = new IllegalArgumentException("Colisão de destino");
        vm.addToQueue();
        assertTrue(vm.errorAlertMessageProperty().get().contains("Colisão de destino"));

        // Friendly error formatting
        vm.startConversion();
        awaitCondition(() -> !vm.isTranscodingProperty().get()
                && vm.statusMessageProperty().get().startsWith(FailureClassifier.FailureCategory.PERMISSION_DENIED.label() + ":"));
    }

    @Test
    @DisplayName("Should apply preset with null CRF without throwing NullPointerException")
    void shouldApplyPresetWithNullCrfSafely() {
        ConversionSettings audioOnly = new ConversionSettings(
                ContainerFormat.MP3,
                VideoCodecOption.NONE,
                AudioCodecOption.MP3_LIBMP3LAME,
                PresetSpeed.MEDIUM,
                null,
                null,
                320,
                ResolutionPreset.ORIGINAL,
                null, null, null, true, null, null, null
        );
        ConversionPreset audioPreset = new ConversionPreset("mp3-320", "MP3 320k", "Audio only", "Audio", audioOnly, false);

        ConverterViewModel vm = new ConverterViewModel(
                analyzeUseCase(p -> sampleMedia(p, Duration.ofSeconds(10), true, 0)),
                failingTranscodeUseCase("unused"),
                settingsUseCase(tempDir),
                presetsUseCase(List.of(audioPreset)),
                new FakeQueueUseCase()
        );

        assertDoesNotThrow(() -> vm.applyPreset(audioPreset));
        assertEquals(ContainerFormat.MP3, vm.selectedContainerProperty().get());
        assertEquals(AudioCodecOption.MP3_LIBMP3LAME, vm.selectedAudioCodecProperty().get());
    }
}
