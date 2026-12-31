package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.AnalyzeMediaUseCase;
import com.ffmpegstudio.application.port.in.DetectCapabilitiesUseCase;
import com.ffmpegstudio.application.port.in.ManagePresetsUseCase;
import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.AudioStream;
import com.ffmpegstudio.domain.model.CodecInfo;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaMetadata;
import com.ffmpegstudio.domain.model.MediaStream;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.SubtitleStream;
import com.ffmpegstudio.domain.model.VideoStream;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

final class ViewModelTestSupport {

    private ViewModelTestSupport() {}

    static ManageSettingsUseCase settingsUseCase(Path defaultOutputDir) {
        AppSettings initial = new AppSettings("ffmpeg", "ffprobe", defaultOutputDir.toString(), "DARK", 2);
        return new ManageSettingsUseCase() {
            private AppSettings current = initial;

            @Override public AppSettings getSettings() { return current; }
            @Override public void updateSettings(AppSettings settings) { this.current = settings; }
            @Override public AppSettings resetToDefaults() {
                this.current = initial;
                return current;
            }
        };
    }

    static FFmpegCapabilities fullCapabilities() {
        return new FFmpegCapabilities(
                "8.1.3",
                List.of(),
                List.of(
                        new CodecInfo("libx264", "H.264", CodecInfo.CodecType.VIDEO, true, false),
                        new CodecInfo("libx265", "H.265", CodecInfo.CodecType.VIDEO, true, false),
                        new CodecInfo("aac", "AAC", CodecInfo.CodecType.AUDIO, true, false),
                        new CodecInfo("libmp3lame", "MP3", CodecInfo.CodecType.AUDIO, true, false),
                        new CodecInfo("srt", "SubRip", CodecInfo.CodecType.SUBTITLE, true, false),
                        new CodecInfo("ass", "ASS", CodecInfo.CodecType.SUBTITLE, true, false)
                ),
                List.of(),
                List.of("scale", "crop", "eq", "fps"),
                List.of("mp4", "mkv", "mov", "mp3")
        );
    }

    static DetectCapabilitiesUseCase capabilitiesUseCase(FFmpegCapabilities caps) {
        return new DetectCapabilitiesUseCase() {
            @Override public ExecutableInfo checkFFmpeg(String path) { return ExecutableInfo.available("FFmpeg", path, caps.version(), "ok"); }
            @Override public ExecutableInfo checkFFprobe(String path) { return ExecutableInfo.available("FFprobe", path, caps.version(), "ok"); }
            @Override public FFmpegCapabilities getCapabilities(String ffmpegPath) { return caps; }
        };
    }

    static AnalyzeMediaUseCase analyzeUseCase(Function<Path, MediaFile> analyzer) {
        return analyzer::apply;
    }

    static ManagePresetsUseCase presetsUseCase(List<ConversionPreset> presets) {
        List<ConversionPreset> store = new ArrayList<>(presets);
        return new ManagePresetsUseCase() {
            @Override public List<ConversionPreset> getAllPresets() { return List.copyOf(store); }
            @Override public List<ConversionPreset> getPresetsByCategory(String category) {
                return store.stream().filter(p -> p.category().equalsIgnoreCase(category)).toList();
            }
            @Override public void savePreset(ConversionPreset preset) { store.add(preset); }
            @Override public void deletePreset(String presetId) { store.removeIf(p -> p.id().equals(presetId)); }
            @Override public Optional<ConversionPreset> getPresetById(String id) {
                return store.stream().filter(p -> p.id().equals(id)).findFirst();
            }
            @Override public void exportPresets(Path targetFile, List<ConversionPreset> p) {}
            @Override public List<ConversionPreset> importPresets(Path sourceFile) { return List.of(); }
        };
    }

    static class FakeQueueUseCase implements ManageQueueUseCase {
        final List<ProcessingJob> addedJobs = new CopyOnWriteArrayList<>();
        final List<QueueChangeListener> listeners = new CopyOnWriteArrayList<>();
        IllegalArgumentException collisionToThrow;
        boolean running = false;
        double aggregateProgress = 0.0;

        @Override public void addJob(ProcessingJob job) {
            if (collisionToThrow != null) throw collisionToThrow;
            addedJobs.add(job);
            notifyChanged();
        }
        @Override public void addJobs(List<ProcessingJob> jobs) {
            if (collisionToThrow != null) throw collisionToThrow;
            addedJobs.addAll(jobs);
            notifyChanged();
        }
        @Override public boolean removeJob(String jobId) {
            boolean removed = addedJobs.removeIf(j -> j.getId().equals(jobId));
            if (removed) notifyChanged();
            return removed;
        }
        @Override public boolean moveJobUp(String jobId) { return false; }
        @Override public boolean moveJobDown(String jobId) { return false; }
        @Override public void startQueue() { running = true; notifyChanged(); }
        @Override public void pauseQueue() { running = false; notifyChanged(); }
        @Override public void cancelJob(String jobId) {}
        @Override public void cancelAll() { running = false; notifyChanged(); }
        @Override public void clearFinished() {}
        @Override public List<ProcessingJob> getAllJobs() { return List.copyOf(addedJobs); }
        @Override public boolean isQueueRunning() { return running; }
        @Override public int getActiveJobsCount() { return 0; }
        @Override public double getAggregateProgress() { return aggregateProgress; }
        @Override public void addListener(QueueChangeListener listener) { if (listener != null) listeners.add(listener); }
        @Override public void removeListener(QueueChangeListener listener) { listeners.remove(listener); }

        void notifyChanged() { listeners.forEach(QueueChangeListener::onQueueChanged); }
        void notifyUpdated(ProcessingJob job) { listeners.forEach(l -> l.onJobUpdated(job)); }
    }

    static TranscodeMediaUseCase failingTranscodeUseCase(String errorMessage) {
        return (job, onProgressUpdate) -> {
            job.start();
            job.fail(errorMessage);
            if (onProgressUpdate != null) onProgressUpdate.accept(job);
            CompletableFuture<ProcessingJob> future = CompletableFuture.completedFuture(job);
            return new TranscodeMediaUseCase.TranscodeExecutionHandle() {
                @Override public CompletableFuture<ProcessingJob> completionFuture() { return future; }
                @Override public void cancel() {}
                @Override public boolean isRunning() { return false; }
            };
        };
    }

    static MediaFile sampleMedia(Path path, Duration duration, boolean withAudio, int subtitleCount) {
        List<MediaStream> streams = new ArrayList<>();
        streams.add(new VideoStream(0, "h264", "H.264", 1920, 1080, 30.0, "yuv420p", 4000));
        if (withAudio) {
            streams.add(new AudioStream(1, "aac", "AAC", 48000, 2, "stereo", 192));
        }
        for (int i = 0; i < subtitleCount; i++) {
            streams.add(new SubtitleStream(streams.size(), "subrip", "SubRip", "por", "Subtitle " + (i + 1), i == 0, false));
        }
        MediaMetadata meta = new MediaMetadata("mp4", "MP4", duration, 1_000_000, 4200, Map.of(), streams);
        return new MediaFile(path, path.getFileName().toString(), 1_000_000, meta);
    }

    static void awaitCondition(Supplier<Boolean> condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (!Boolean.TRUE.equals(condition.get()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(15);
        }
        if (!Boolean.TRUE.equals(condition.get())) {
            throw new AssertionError("Timed out waiting for async condition");
        }
    }

    static ConversionPreset customPreset(String id, String name, int crf) {
        ConversionSettings settings = new ConversionSettings(
                com.ffmpegstudio.domain.model.ContainerFormat.MKV,
                com.ffmpegstudio.domain.model.VideoCodecOption.H265_LIBX265,
                com.ffmpegstudio.domain.model.AudioCodecOption.AAC,
                com.ffmpegstudio.domain.model.PresetSpeed.SLOW,
                crf,
                null,
                192,
                com.ffmpegstudio.domain.model.ResolutionPreset.P1080,
                null, null, null, true, null, null, null
        );
        return new ConversionPreset(id, name, "Desc", "Custom", settings, false);
    }
}
