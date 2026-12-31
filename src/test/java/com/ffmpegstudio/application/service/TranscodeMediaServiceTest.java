package com.ffmpegstudio.application.service;

import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.AudioStream;
import com.ffmpegstudio.domain.model.AudioToolsOperation;
import com.ffmpegstudio.domain.model.CodecInfo;
import com.ffmpegstudio.domain.model.ConcatOperation;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.ExecutableInfo;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.FailureClassifier;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaMetadata;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.domain.model.VideoStream;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.domain.port.ProcessExecutionResult;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegProcessExecutor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("TranscodeMediaService Unit Tests")
class TranscodeMediaServiceTest {

    @TempDir
    Path tempDir;

    private static ManageSettingsUseCase defaultSettingsUseCase() {
        return new ManageSettingsUseCase() {
            private AppSettings settings = AppSettings.createDefault();
            @Override public AppSettings getSettings() { return settings; }
            @Override public void updateSettings(AppSettings s) { this.settings = s; }
            @Override public AppSettings resetToDefaults() {
                this.settings = AppSettings.createDefault();
                return this.settings;
            }
        };
    }

    private static FFmpegCapabilities basicCapabilities() {
        return new FFmpegCapabilities(
                "8.1.3",
                List.of(),
                List.of(
                        new CodecInfo("libx264", "H.264", CodecInfo.CodecType.VIDEO, true, false),
                        new CodecInfo("aac", "AAC", CodecInfo.CodecType.AUDIO, true, false),
                        new CodecInfo("libmp3lame", "MP3", CodecInfo.CodecType.AUDIO, true, false)
                ),
                List.of(),
                List.of(),
                List.of("mp4", "mp3")
        );
    }

    private static CapabilityDetectorPort fixedDetector(FFmpegCapabilities caps) {
        return new CapabilityDetectorPort() {
            @Override
            public ExecutableInfo checkExecutable(String executablePath, String name, String versionFlag) {
                return ExecutableInfo.available(name, executablePath, "8.1.3", "ok");
            }
            @Override public FFmpegCapabilities detectCapabilities(String ffmpegPath) { return caps; }
        };
    }

    @Test
    @DisplayName("Should return TranscodeExecutionHandle immediately off caller thread without blocking on detectCapabilities or Loudnorm Pass 1")
    void shouldReturnHandleImmediatelyWithoutBlockingCallerThread() throws Exception {
        Path input = tempDir.resolve("input.mp4");
        Files.writeString(input, "dummy");

        // Part A: detectCapabilities blocks on a latch
        CountDownLatch detectEntered = new CountDownLatch(1);
        CountDownLatch allowDetectProceed = new CountDownLatch(1);
        AtomicReference<Thread> detectThread = new AtomicReference<>();

        CapabilityDetectorPort blockingDetector = new CapabilityDetectorPort() {
            @Override
            public ExecutableInfo checkExecutable(String executablePath, String name, String versionFlag) {
                return ExecutableInfo.available(name, executablePath, "8.1.3", "ok");
            }
            @Override public FFmpegCapabilities detectCapabilities(String ffmpegPath) {
                detectThread.set(Thread.currentThread());
                detectEntered.countDown();
                try {
                    allowDetectProceed.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return basicCapabilities();
            }
        };

        FFmpegProcessExecutor quickExecutor = new FFmpegProcessExecutor() {
            @Override
            public LiveProcessHandle executeStreaming(List<String> command, Consumer<String> stdoutLineConsumer,
                                                      Consumer<String> stderrLineConsumer, Path tempOutputFile) {
                CompletableFuture<ProcessExecutionResult> future = new CompletableFuture<>();
                CompletableFuture.runAsync(() -> {
                    try {
                        if (tempOutputFile != null) Files.writeString(tempOutputFile, "out");
                        future.complete(new ProcessExecutionResult(0, List.of(), List.of(), false));
                    } catch (IOException e) {
                        future.completeExceptionally(e);
                    }
                });
                return new LiveProcessHandle(null, future, new AtomicBoolean(false), tempOutputFile);
            }
        };

        TranscodeMediaService serviceA = new TranscodeMediaService(quickExecutor, defaultSettingsUseCase(), blockingDetector);
        ProcessingJob jobA = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), input, tempDir.resolve("outA.mp4"), null);

        Thread callerThread = Thread.currentThread();
        TranscodeMediaUseCase.TranscodeExecutionHandle handleA = serviceA.executeJob(jobA, null);
        assertNotNull(handleA);
        assertFalse(handleA.completionFuture().isDone(), "executeJob must return before detectCapabilities finishes");
        assertTrue(detectEntered.await(5, TimeUnit.SECONDS));
        assertNotSame(callerThread, detectThread.get(), "detectCapabilities must execute off caller thread");

        allowDetectProceed.countDown();
        assertEquals(JobStatus.COMPLETED, handleA.completionFuture().get(5, TimeUnit.SECONDS).getStatus());

        // Part B: Two-Pass Loudnorm Pass 1 blocks on a latch
        CountDownLatch pass1Entered = new CountDownLatch(1);
        CompletableFuture<ProcessExecutionResult> pass1Future = new CompletableFuture<>();
        AtomicReference<Thread> pass1Thread = new AtomicReference<>();

        FFmpegProcessExecutor pass1BlockingExecutor = new FFmpegProcessExecutor() {
            private int calls = 0;

            @Override
            public LiveProcessHandle executeStreaming(List<String> command, Consumer<String> stdoutLineConsumer,
                                                      Consumer<String> stderrLineConsumer, Path tempOutputFile) {
                calls++;
                if (calls == 1) {
                    pass1Thread.set(Thread.currentThread());
                    pass1Entered.countDown();
                    return new LiveProcessHandle(null, pass1Future, new AtomicBoolean(false), tempOutputFile);
                }
                CompletableFuture<ProcessExecutionResult> pass2Future = new CompletableFuture<>();
                CompletableFuture.runAsync(() -> {
                    try {
                        if (tempOutputFile != null) Files.writeString(tempOutputFile, "mp3");
                        pass2Future.complete(new ProcessExecutionResult(0, List.of(), List.of(), false));
                    } catch (IOException e) {
                        pass2Future.completeExceptionally(e);
                    }
                });
                return new LiveProcessHandle(null, pass2Future, new AtomicBoolean(false), tempOutputFile);
            }
        };

        TranscodeMediaService serviceB = new TranscodeMediaService(pass1BlockingExecutor, defaultSettingsUseCase(), fixedDetector(basicCapabilities()));
        AudioToolsOperation loudnormOp = new AudioToolsOperation(
                AudioToolsOperation.AudioOutputFormat.MP3, 44100, 2, 192, 1.0, true, 0,
                AudioToolsOperation.LoudnormMode.TWO_PASS_LINEAR, null
        );
        ProcessingJob jobB = ProcessingJob.create(loudnormOp, input, tempDir.resolve("outB.mp3"), null);

        TranscodeMediaUseCase.TranscodeExecutionHandle handleB = serviceB.executeJob(jobB, null);
        assertNotNull(handleB);
        assertFalse(handleB.completionFuture().isDone(), "executeJob must return before Loudnorm Pass 1 finishes");
        assertTrue(pass1Entered.await(5, TimeUnit.SECONDS));
        assertNotSame(callerThread, pass1Thread.get(), "Loudnorm Pass 1 must run on background worker thread");

        pass1Future.complete(new ProcessExecutionResult(0, List.of(), List.of(), false));
        assertEquals(JobStatus.COMPLETED, handleB.completionFuture().get(5, TimeUnit.SECONDS).getStatus());
    }

    @Test
    @DisplayName("Should cancel Loudnorm Pass 1 cleanly, skip Pass 2, clean up temp files, and complete future")
    void shouldCancelDuringLoudnormPass1AndSkipPass2() throws Exception {
        Path input = tempDir.resolve("audio_in.mp4");
        Files.writeString(input, "dummy audio");

        CountDownLatch pass1Started = new CountDownLatch(1);
        AtomicBoolean pass1Cancelled = new AtomicBoolean(false);
        List<List<String>> recordedCommands = Collections.synchronizedList(new ArrayList<>());

        FFmpegProcessExecutor executor = new FFmpegProcessExecutor() {
            @Override
            public LiveProcessHandle executeStreaming(List<String> command, Consumer<String> stdoutLineConsumer,
                                                      Consumer<String> stderrLineConsumer, Path tempOutputFile) {
                recordedCommands.add(command);
                CompletableFuture<ProcessExecutionResult> future = new CompletableFuture<>();
                AtomicBoolean cancelledFlag = new AtomicBoolean(false);
                LiveProcessHandle handle = new LiveProcessHandle(null, future, cancelledFlag, tempOutputFile) {
                    @Override
                    public void cancel() {
                        if (cancelledFlag.compareAndSet(false, true)) {
                            pass1Cancelled.set(true);
                            future.complete(new ProcessExecutionResult(-1, List.of(), List.of("Cancelled"), true));
                        }
                    }
                };
                pass1Started.countDown();
                return handle;
            }
        };

        TranscodeMediaService service = new TranscodeMediaService(executor, defaultSettingsUseCase(), fixedDetector(basicCapabilities()));
        AudioToolsOperation loudnormOp = new AudioToolsOperation(
                AudioToolsOperation.AudioOutputFormat.MP3, 44100, 2, 192, 1.0, true, 0,
                AudioToolsOperation.LoudnormMode.TWO_PASS_LINEAR, null
        );
        Path targetOut = tempDir.resolve("norm_cancelled.mp3");
        ProcessingJob job = ProcessingJob.create(loudnormOp, input, targetOut, null);
        // Simulate temp file existing during processing to verify cleanup
        Files.writeString(job.getTemporaryOutputPath(), "partial");

        TranscodeMediaUseCase.TranscodeExecutionHandle handle = service.executeJob(job, null);
        assertTrue(pass1Started.await(5, TimeUnit.SECONDS), "Pass 1 should start");

        handle.cancel();

        ProcessingJob done = handle.completionFuture().get(5, TimeUnit.SECONDS);
        assertEquals(JobStatus.CANCELLED, done.getStatus());
        assertTrue(pass1Cancelled.get(), "Pass 1 process handle must be cancelled");
        assertEquals(1, recordedCommands.size(), "Pass 2 must NOT be executed after Pass 1 cancellation");
        assertFalse(Files.exists(job.getTemporaryOutputPath()), "Temporary output file must be cleaned up");
        assertFalse(Files.exists(targetOut), "Target output file must not exist after cancellation");
    }

    @Test
    @DisplayName("Should prioritize ConcatOperation.totalDuration() over clip #1 metadata duration for progress")
    void shouldPrioritizeConcatTotalDurationForProgress() throws Exception {
        Path clip1Path = tempDir.resolve("clip1.mp4");
        Path clip2Path = tempDir.resolve("clip2.mp4");
        Files.writeString(clip1Path, "v1");
        Files.writeString(clip2Path, "v2");

        MediaMetadata clip1Meta = new MediaMetadata(
                "mp4", "MP4", Duration.ofSeconds(3), 100, 500, Map.of(),
                List.of(new VideoStream(0, "h264", "H.264", 1280, 720, 30.0, "yuv420p", 500),
                        new AudioStream(1, "aac", "AAC", 48000, 2, "stereo", 128))
        );
        MediaMetadata clip2Meta = new MediaMetadata(
                "mp4", "MP4", Duration.ofSeconds(7), 200, 500, Map.of(),
                List.of(new VideoStream(0, "h264", "H.264", 1280, 720, 30.0, "yuv420p", 500),
                        new AudioStream(1, "aac", "AAC", 48000, 2, "stereo", 128))
        );

        MediaFile clip1 = new MediaFile(clip1Path, "clip1.mp4", 100, clip1Meta);
        MediaFile clip2 = new MediaFile(clip2Path, "clip2.mp4", 200, clip2Meta);

        ConcatOperation concatOp = new ConcatOperation(
                List.of(clip1, clip2),
                ConcatOperation.ConcatMode.COMPATIBLE_REENCODE,
                ConversionSettings.defaultMp4()
        );

        Path targetOut = tempDir.resolve("concat_out.mp4");
        Path tempOut = tempDir.resolve(".~tmp_concat_out.mp4");
        // Use constructor with clip1 as sourceMedia (duration 3s) and initial progress (totalDurationMillis=0)
        // so TranscodeMediaService.resolveTotalDurationMillis must prioritize ConcatOperation.totalDuration() (10s).
        ProcessingJob job = new ProcessingJob(clip1, targetOut, tempOut, concatOp);

        List<Double> observedPercentages = Collections.synchronizedList(new ArrayList<>());
        List<Long> observedTotals = Collections.synchronizedList(new ArrayList<>());

        FFmpegProcessExecutor executor = new FFmpegProcessExecutor() {
            @Override
            public LiveProcessHandle executeStreaming(List<String> command, Consumer<String> stdoutLineConsumer,
                                                      Consumer<String> stderrLineConsumer, Path tempOutputFile) {
                CompletableFuture<ProcessExecutionResult> future = new CompletableFuture<>();
                CompletableFuture.runAsync(() -> {
                    try {
                        if (stdoutLineConsumer != null) {
                            // 5 seconds out of 10 seconds total => 50% (if clip1's 3s were used, it would clamp to 100%)
                            stdoutLineConsumer.accept("out_time_us=5000000");
                            stdoutLineConsumer.accept("progress=continue");
                        }
                        Files.writeString(tempOutputFile, "merged");
                        future.complete(new ProcessExecutionResult(0, List.of(), List.of(), false));
                    } catch (IOException e) {
                        future.completeExceptionally(e);
                    }
                });
                return new LiveProcessHandle(null, future, new AtomicBoolean(false), tempOutputFile);
            }
        };

        TranscodeMediaService service = new TranscodeMediaService(executor, defaultSettingsUseCase(), fixedDetector(basicCapabilities()));
        ProcessingJob done = service.executeJob(job, updated -> {
            if (updated.getStatus() == JobStatus.RUNNING && updated.getProgress().currentTimeMillis() > 0) {
                observedPercentages.add(updated.getProgress().percentage());
                observedTotals.add(updated.getProgress().totalDurationMillis());
            }
        }).completionFuture().get(5, TimeUnit.SECONDS);

        assertEquals(JobStatus.COMPLETED, done.getStatus());
        assertTrue(Files.exists(targetOut));
        assertFalse(observedPercentages.isEmpty(), "Expected at least one progress update");
        assertEquals(10_000L, observedTotals.get(0));
        assertEquals(50.0, observedPercentages.get(0), 0.5);
    }

    @Test
    @DisplayName("Should extract meaningful stderr lines on non-zero exit and classify via FailureClassifier")
    void shouldExtractStderrAndClassifyFailure() throws Exception {
        Path input = tempDir.resolve("video.mp4");
        Files.writeString(input, "dummy");

        FFmpegProcessExecutor failingExecutor = new FFmpegProcessExecutor() {
            @Override
            public LiveProcessHandle executeStreaming(List<String> command, Consumer<String> stdoutLineConsumer,
                                                      Consumer<String> stderrLineConsumer, Path tempOutputFile) {
                List<String> stderrLines = List.of(
                        "Stream mapping:",
                        "Unknown encoder 'libx265'",
                        "Error opening output files: Invalid argument",
                        "Conversion failed!"
                );
                if (stderrLineConsumer != null) {
                    stderrLines.forEach(stderrLineConsumer);
                }
                CompletableFuture<ProcessExecutionResult> future = CompletableFuture.completedFuture(
                        new ProcessExecutionResult(1, List.of(), stderrLines, false)
                );
                return new LiveProcessHandle(null, future, new AtomicBoolean(false), tempOutputFile);
            }
        };

        TranscodeMediaService service = new TranscodeMediaService(failingExecutor, defaultSettingsUseCase(), fixedDetector(basicCapabilities()));
        ProcessingJob job = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), input, tempDir.resolve("out_fail.mp4"), null);

        ProcessingJob done = service.executeJob(job, null).completionFuture().get(5, TimeUnit.SECONDS);
        assertEquals(JobStatus.FAILED, done.getStatus());
        assertNotNull(done.getErrorMessage());
        assertTrue(done.getErrorMessage().contains("Unknown encoder 'libx265'"),
                "Expected meaningful stderr line, got: " + done.getErrorMessage());
        assertFalse(done.getErrorMessage().contains("Conversion failed!"),
                "Generic 'Conversion failed!' summary should be skipped when root cause lines exist");

        String friendly = FailureClassifier.formatUserFriendly(done.getErrorMessage());
        assertTrue(friendly.startsWith(FailureClassifier.FailureCategory.CODEC_UNAVAILABLE.label() + ":"),
                "Expected CODEC_UNAVAILABLE classification, got: " + friendly);
    }
}
