package com.ffmpegstudio.application.service;

import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AudioToolsOperation;
import com.ffmpegstudio.domain.model.ConcatOperation;
import com.ffmpegstudio.domain.model.FFmpegCapabilities;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaOperation;
import com.ffmpegstudio.domain.model.PeriodicFramesOperation;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.port.CapabilityDetectorPort;
import com.ffmpegstudio.domain.port.ProcessExecutionResult;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegProcessExecutor;
import com.ffmpegstudio.infrastructure.ffmpeg.FFmpegProgressParser;
import com.ffmpegstudio.infrastructure.ffmpeg.LoudnormMetricsParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class TranscodeMediaService implements TranscodeMediaUseCase {
    private static final Logger logger = LoggerFactory.getLogger(TranscodeMediaService.class);
    private static final AtomicInteger WORKER_COUNTER = new AtomicInteger(1);

    private final FFmpegProcessExecutor processExecutor;
    private final ManageSettingsUseCase settingsUseCase;
    private final CapabilityDetectorPort capabilityDetector;
    private final ExecutorService workerExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "morfia-transcode-worker-" + WORKER_COUNTER.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    public TranscodeMediaService(
            FFmpegProcessExecutor processExecutor,
            ManageSettingsUseCase settingsUseCase,
            CapabilityDetectorPort capabilityDetector
    ) {
        this.processExecutor = Objects.requireNonNull(processExecutor, "processExecutor must not be null");
        this.settingsUseCase = Objects.requireNonNull(settingsUseCase, "settingsUseCase must not be null");
        this.capabilityDetector = Objects.requireNonNull(capabilityDetector, "capabilityDetector must not be null");
    }

    @Override
    public TranscodeExecutionHandle executeJob(ProcessingJob job, Consumer<ProcessingJob> onProgressUpdate) {
        Objects.requireNonNull(job, "job must not be null");

        CompletableFuture<ProcessingJob> jobFuture = new CompletableFuture<>();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicReference<FFmpegProcessExecutor.LiveProcessHandle> activeProcessHandle = new AtomicReference<>();

        workerExecutor.execute(() -> runJobAsync(job, onProgressUpdate, jobFuture, cancelled, activeProcessHandle));

        return new TranscodeExecutionHandle() {
            @Override
            public CompletableFuture<ProcessingJob> completionFuture() {
                return jobFuture;
            }

            @Override
            public void cancel() {
                if (cancelled.compareAndSet(false, true)) {
                    FFmpegProcessExecutor.LiveProcessHandle ph = activeProcessHandle.get();
                    if (ph != null) {
                        ph.cancel();
                    }
                }
            }

            @Override
            public boolean isRunning() {
                return !jobFuture.isDone() && !cancelled.get();
            }
        };
    }

    private void runJobAsync(
            ProcessingJob job,
            Consumer<ProcessingJob> onProgressUpdate,
            CompletableFuture<ProcessingJob> jobFuture,
            AtomicBoolean cancelled,
            AtomicReference<FFmpegProcessExecutor.LiveProcessHandle> activeProcessHandle
    ) {
        Path tempOutput = job.getTemporaryOutputPath();
        Path concatListToClean = null;

        try {
            if (cancelled.get()) {
                cancelSafely(job);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            String ffmpegPath = settingsUseCase.getSettings().ffmpegPath();
            FFmpegCapabilities capabilities = capabilityDetector.detectCapabilities(ffmpegPath);

            if (cancelled.get()) {
                cancelSafely(job);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            MediaFile mediaFile = job.getSourceMedia() != null
                    ? job.getSourceMedia()
                    : new MediaFile(job.getInputPath(),
                    job.getInputPath().getFileName() != null ? job.getInputPath().getFileName().toString() : job.getInputPath().toString(),
                    0, null);

            List<String> validationErrors = job.getOperation().validate(mediaFile, capabilities);
            if (!validationErrors.isEmpty()) {
                failSafely(job, String.join("; ", validationErrors));
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            Path input = job.getInputPath();
            Path targetOutput = job.getTargetOutputPath();

            if (input.toAbsolutePath().normalize().equals(targetOutput.toAbsolutePath().normalize())) {
                failSafely(job, "Output path must not match input path. Original file would be destroyed.");
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            if (!Files.exists(input)) {
                failSafely(job, "Input file does not exist: " + input);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            try {
                Path targetParent = targetOutput.getParent();
                if (targetParent != null && !Files.exists(targetParent)) {
                    Files.createDirectories(targetParent);
                }
            } catch (IOException e) {
                failSafely(job, "Failed to create destination directory: " + e.getMessage());
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            if (cancelled.get()) {
                cancelSafely(job);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            job.start();
            notifyProgress(job, onProgressUpdate);

            long totalDurationMillis = resolveTotalDurationMillis(job, mediaFile);
            FFmpegProgressParser progressParser = new FFmpegProgressParser(totalDurationMillis);

            MediaOperation effectiveOp = job.getOperation();
            if (effectiveOp instanceof ConcatOperation concatOp
                    && concatOp.mode() == ConcatOperation.ConcatMode.FAST_DEMUXER) {
                try {
                    Path parentDir = targetOutput.getParent() != null ? targetOutput.getParent() : Path.of(".");
                    concatListToClean = parentDir.resolve(".~tmp_concat_" + job.getId().substring(0, 8) + ".txt");
                    Files.writeString(concatListToClean, concatOp.generateConcatListContent(), StandardCharsets.UTF_8);
                    effectiveOp = concatOp.withConcatListFile(concatListToClean);
                } catch (IOException e) {
                    cleanupTempFile(concatListToClean);
                    failSafely(job, "Failed to create temporary concat list file: " + e.getMessage());
                    notifyProgress(job, onProgressUpdate);
                    jobFuture.complete(job);
                    return;
                }
            }

            if (cancelled.get()) {
                cleanupTempFile(concatListToClean);
                cleanupTempFile(tempOutput);
                cancelSafely(job);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            // Two-pass loudnorm Pass 1 analysis via streaming process so it can be cancelled mid-flight
            if (effectiveOp instanceof AudioToolsOperation audioOp
                    && audioOp.enableLoudnorm()
                    && audioOp.loudnormMode() == AudioToolsOperation.LoudnormMode.TWO_PASS_LINEAR
                    && audioOp.measuredMetrics() == null) {
                job.addLog("[Loudnorm Pass 1] Analisando LUFS, True Peak e LRA...");
                List<String> pass1Cmd = audioOp.buildFirstPassAnalysisCommand(ffmpegPath, mediaFile);
                List<String> pass1Stderr = Collections.synchronizedList(new ArrayList<>());

                FFmpegProcessExecutor.LiveProcessHandle pass1Handle = processExecutor.executeStreaming(
                        pass1Cmd,
                        null,
                        line -> {
                            pass1Stderr.add(line);
                            job.addLog(line);
                        },
                        null
                );
                activeProcessHandle.set(pass1Handle);
                if (cancelled.get()) {
                    pass1Handle.cancel();
                }

                ProcessExecutionResult pass1Res = pass1Handle.getCompletionFuture().get();
                activeProcessHandle.compareAndSet(pass1Handle, null);

                if (cancelled.get() || pass1Handle.isCancelled()) {
                    cleanupTempFile(concatListToClean);
                    cleanupTempFile(tempOutput);
                    cancelSafely(job);
                    notifyProgress(job, onProgressUpdate);
                    jobFuture.complete(job);
                    return;
                }

                var parsedMetrics = LoudnormMetricsParser.parseFromStderr(pass1Stderr);
                if (pass1Res.isSuccess() && parsedMetrics.isPresent()) {
                    var m = parsedMetrics.get();
                    job.addLog(String.format(Locale.US,
                            "[Loudnorm Pass 1] Medido: Integrated=%.2f LUFS, TruePeak=%.2f dBTP, LRA=%.2f LU. Aplicando Pass 2 linear.",
                            m.inputIntegratedLufs(), m.inputTruePeakDbtp(), m.inputLraLu()));
                    effectiveOp = audioOp.withMeasuredMetrics(m);
                } else {
                    job.addLog("[Loudnorm Pass 1] Métricas inválidas ou áudio silencioso; aplicando fallback para normalização dinâmica (Pass 1 único).");
                }
            }

            if (cancelled.get()) {
                cleanupTempFile(concatListToClean);
                cleanupTempFile(tempOutput);
                cancelSafely(job);
                notifyProgress(job, onProgressUpdate);
                jobFuture.complete(job);
                return;
            }

            if (effectiveOp instanceof PeriodicFramesOperation periodicOp && periodicOp.outputDirectory() != null) {
                try {
                    Files.createDirectories(periodicOp.outputDirectory());
                } catch (IOException e) {
                    cleanupTempFile(concatListToClean);
                    cleanupTempFile(tempOutput);
                    failSafely(job, "Failed to create frames output directory: " + e.getMessage());
                    notifyProgress(job, onProgressUpdate);
                    jobFuture.complete(job);
                    return;
                }
            }

            List<String> command = effectiveOp.buildCommand(ffmpegPath, mediaFile, tempOutput, true);

            FFmpegProcessExecutor.LiveProcessHandle processHandle = processExecutor.executeStreaming(
                    command,
                    line -> progressParser.processLine(line).ifPresent(progress -> {
                        job.updateProgress(progress);
                        notifyProgress(job, onProgressUpdate);
                    }),
                    job::addLog,
                    tempOutput
            );
            activeProcessHandle.set(processHandle);
            if (cancelled.get()) {
                processHandle.cancel();
            }

            ProcessExecutionResult result = processHandle.getCompletionFuture().get();
            activeProcessHandle.compareAndSet(processHandle, null);

            cleanupTempFile(concatListToClean);

            if (cancelled.get() || processHandle.isCancelled()) {
                logger.info("Job {} was cancelled by user.", job.getId());
                cleanupTempFile(tempOutput);
                cancelSafely(job);
            } else if (result.isSuccess()) {
                try {
                    if (job.getOperation() instanceof PeriodicFramesOperation) {
                        cleanupTempFile(tempOutput);
                        job.complete();
                        logger.info("Job {} periodic frames completed -> {}", job.getId(), targetOutput);
                    } else if (Files.exists(tempOutput)) {
                        Files.move(tempOutput, targetOutput, StandardCopyOption.REPLACE_EXISTING);
                        job.complete();
                        logger.info("Job {} completed successfully -> {}", job.getId(), targetOutput);
                    } else {
                        failSafely(job, "FFmpeg exited with code 0 but temporary output file was not found.");
                    }
                } catch (IOException e) {
                    logger.error("Failed to move temporary output to final target", e);
                    cleanupTempFile(tempOutput);
                    failSafely(job, "Failed to finalize output file: " + e.getMessage());
                }
            } else {
                cleanupTempFile(tempOutput);
                String errorDetails = extractBestErrorMessage(result.standardErrorLines(), result.exitCode());
                failSafely(job, errorDetails);
            }

            notifyProgress(job, onProgressUpdate);
            jobFuture.complete(job);

        } catch (Throwable t) {
            Throwable root = (t instanceof ExecutionException ee && ee.getCause() != null) ? ee.getCause() : t;
            if (t instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            logger.error("Job {} execution threw exception: {}", job.getId(), root.getMessage(), root);
            cleanupTempFile(concatListToClean);
            cleanupTempFile(tempOutput);
            if (cancelled.get()) {
                cancelSafely(job);
            } else {
                String msg = root.getMessage();
                failSafely(job, (msg != null && !msg.isBlank()) ? msg : root.getClass().getSimpleName());
            }
            notifyProgress(job, onProgressUpdate);
            jobFuture.complete(job);
        }
    }

    private long resolveTotalDurationMillis(ProcessingJob job, MediaFile mediaFile) {
        if (job.getOperation() instanceof ConcatOperation concatOp && concatOp.totalDuration().toMillis() > 0) {
            return concatOp.totalDuration().toMillis();
        }
        if (job.getProgress().totalDurationMillis() > 0) {
            return job.getProgress().totalDurationMillis();
        }
        if (mediaFile.metadata() != null && mediaFile.metadata().duration() != null) {
            return Math.max(0L, mediaFile.metadata().duration().toMillis());
        }
        return 0L;
    }

    private String extractBestErrorMessage(List<String> stderrLines, int exitCode) {
        if (stderrLines == null || stderrLines.isEmpty()) {
            return "Process exited with code " + exitCode;
        }
        List<String> snapshot;
        synchronized (stderrLines) {
            snapshot = new ArrayList<>(stderrLines);
        }
        List<String> nonBlank = snapshot.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (nonBlank.isEmpty()) {
            return "Process exited with code " + exitCode;
        }
        List<String> selected = new ArrayList<>();
        for (int i = nonBlank.size() - 1; i >= 0 && selected.size() < 3; i--) {
            String line = nonBlank.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            boolean genericSummary = lower.equals("conversion failed!")
                    || lower.startsWith("error opening input files:")
                    || lower.startsWith("error opening output files:");
            if (genericSummary && (!selected.isEmpty() || i > 0)) {
                continue;
            }
            selected.add(line);
        }
        if (selected.isEmpty()) {
            return nonBlank.get(nonBlank.size() - 1);
        }
        Collections.reverse(selected);
        return String.join(" | ", selected);
    }

    private void cancelSafely(ProcessingJob job) {
        synchronized (job) {
            JobStatus st = job.getStatus();
            if (st != JobStatus.COMPLETED && st != JobStatus.FAILED && st != JobStatus.CANCELLED) {
                job.cancel();
            }
        }
    }

    private void failSafely(ProcessingJob job, String message) {
        synchronized (job) {
            JobStatus st = job.getStatus();
            if (st != JobStatus.COMPLETED && st != JobStatus.CANCELLED && st != JobStatus.FAILED) {
                job.fail(message);
            }
        }
    }

    private void notifyProgress(ProcessingJob job, Consumer<ProcessingJob> onProgressUpdate) {
        if (onProgressUpdate != null) {
            try {
                onProgressUpdate.accept(job);
            } catch (Exception e) {
                logger.debug("Progress listener threw exception for job {}: {}", job.getId(), e.getMessage());
            }
        }
    }

    private void cleanupTempFile(Path tempFile) {
        if (tempFile != null) {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ignored) {}
        }
    }
}
