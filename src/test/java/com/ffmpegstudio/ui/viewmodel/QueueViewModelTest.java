package com.ffmpegstudio.ui.viewmodel;

import com.ffmpegstudio.application.port.in.ManageQueueUseCase;
import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.application.service.JobQueueService;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.ConversionPreset;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.ProcessingProgress;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.ui.util.AsyncHelper;
import javafx.collections.ListChangeListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static com.ffmpegstudio.ui.viewmodel.ViewModelTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("QueueViewModel Unit Tests")
class QueueViewModelTest {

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
    @DisplayName("Should expose normalized [0.0..1.0] aggregate progress and allow removing terminal jobs")
    void shouldExposeNormalizedAggregateProgressAndRemoveTerminalJobs() {
        ManageSettingsUseCase settings = settingsUseCase(tempDir);
        TranscodeMediaUseCase controlledTranscode = (job, cb) -> {
            job.start();
            return new TranscodeMediaUseCase.TranscodeExecutionHandle() {
                private final CompletableFuture<ProcessingJob> future = new CompletableFuture<>();
                @Override public CompletableFuture<ProcessingJob> completionFuture() { return future; }
                @Override public void cancel() { job.cancel(); future.complete(job); }
                @Override public boolean isRunning() { return job.getStatus() == JobStatus.RUNNING; }
            };
        };

        JobQueueService queueService = new JobQueueService(controlledTranscode, settings);
        QueueViewModel vm = new QueueViewModel(queueService, presetsUseCase(List.of()));

        ProcessingJob j1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("a.mp4"), tempDir.resolve("a_out.mp4"), null);
        ProcessingJob j2 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("b.mp4"), tempDir.resolve("b_out.mp4"), null);
        ProcessingJob j3 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("c.mp4"), tempDir.resolve("c_out.mp4"), null);
        ProcessingJob j4 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("d.mp4"), tempDir.resolve("d_out.mp4"), null);

        j1.start();
        j1.complete(); // 1.0
        j2.start();
        j2.updateProgress(new ProcessingProgress(50.0, 30, 1000, 5000, 10000, 1.0, 5)); // 0.5
        j3.start();
        j3.fail("err"); // 0.0
        j4.cancel(); // 0.0

        queueService.addJobs(List.of(j1, j2, j3, j4));

        assertEquals(4, vm.totalJobsCountProperty().get());
        assertEquals(1, vm.completedJobsCountProperty().get());
        assertEquals(1, vm.failedJobsCountProperty().get());
        assertEquals(0.375, vm.aggregateProgressProperty().get(), 1e-6);

        // Remove terminal jobs (COMPLETED, FAILED, CANCELLED)
        vm.removeJob(j1.getId());
        vm.removeJob(j3.getId());
        vm.removeJob(j4.getId());
        assertEquals(1, vm.getJobsList().size());
        assertEquals(j2.getId(), vm.getJobsList().get(0).getId());
    }

    @Test
    @DisplayName("Should increment updateTick without firing structural jobsList changes on progress updates")
    void shouldIncrementUpdateTickWithoutRebuildingJobsListOnProgress() {
        FakeQueueUseCase fakeQueue = new FakeQueueUseCase();
        QueueViewModel vm = new QueueViewModel(fakeQueue, presetsUseCase(List.of()));

        ProcessingJob j1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("a.mp4"), tempDir.resolve("a_out.mp4"), null);
        fakeQueue.addJob(j1);
        assertEquals(1, vm.getJobsList().size());

        AtomicInteger structuralChanges = new AtomicInteger(0);
        vm.getJobsList().addListener((ListChangeListener<ProcessingJob>) c -> structuralChanges.incrementAndGet());

        long tickBefore = vm.updateTickProperty().get();
        j1.start();
        j1.updateProgress(new ProcessingProgress(40.0, 30, 1000, 4000, 10000, 1.0, 6));
        fakeQueue.aggregateProgress = 0.4;
        fakeQueue.notifyUpdated(j1);

        assertEquals(0, structuralChanges.get(), "Same job IDs in same order must not mutate ObservableList structurally");
        assertTrue(vm.updateTickProperty().get() > tickBefore, "updateTickProperty must increment on non-structural progress update");
        assertEquals(0.4, vm.aggregateProgressProperty().get(), 1e-6);

        // Structural change (adding another job) DOES update jobsList
        ProcessingJob j2 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("b.mp4"), tempDir.resolve("b_out.mp4"), null);
        fakeQueue.addJob(j2);
        assertEquals(1, structuralChanges.get());
        assertEquals(2, vm.getJobsList().size());
    }

    @Test
    @DisplayName("Should set errorAlertMessage on destination collision during addBatchFiles")
    void shouldSetErrorAlertMessageOnDestinationCollision() throws Exception {
        FakeQueueUseCase fakeQueue = new FakeQueueUseCase();
        fakeQueue.collisionToThrow = new IllegalArgumentException("Colisão de destino: saída já existente");
        QueueViewModel vm = new QueueViewModel(fakeQueue, presetsUseCase(List.of()));

        Path in1 = Files.writeString(tempDir.resolve("v1.mp4"), "x");
        ConversionPreset preset = customPreset("p1", "MP4", 23);

        vm.addBatchFiles(List.of(in1), preset);

        assertTrue(vm.errorAlertMessageProperty().get().contains("Colisão de destino"));
        assertTrue(vm.statusSummaryProperty().get().contains("Colisão de destino"));
        assertTrue(fakeQueue.addedJobs.isEmpty());
    }

    @Test
    @DisplayName("Should inspect batch files asynchronously preserving exact input selection order")
    void shouldInspectBatchFilesAsyncPreservingOrder() throws Exception {
        FakeQueueUseCase fakeQueue = new FakeQueueUseCase();
        Path f1 = Files.writeString(tempDir.resolve("first.mp4"), "1");
        Path f2 = Files.writeString(tempDir.resolve("second.mp4"), "2");
        Path f3 = Files.writeString(tempDir.resolve("third.mp4"), "3");

        QueueViewModel vm = new QueueViewModel(
                fakeQueue,
                presetsUseCase(List.of()),
                analyzeUseCase(p -> {
                    long secs = switch (p.getFileName().toString()) {
                        case "first.mp4" -> 11;
                        case "second.mp4" -> 22;
                        default -> 33;
                    };
                    return sampleMedia(p, Duration.ofSeconds(secs), true, 0);
                })
        );

        vm.addBatchFiles(List.of(f1, f2, f3), null);

        awaitCondition(() -> fakeQueue.addedJobs.size() == 3);

        assertEquals(List.of(f1, f2, f3),
                fakeQueue.addedJobs.stream().map(ProcessingJob::getInputPath).toList());
        assertEquals(11_000L, fakeQueue.addedJobs.get(0).getProgress().totalDurationMillis());
        assertEquals(22_000L, fakeQueue.addedJobs.get(1).getProgress().totalDurationMillis());
        assertEquals(33_000L, fakeQueue.addedJobs.get(2).getProgress().totalDurationMillis());
    }
}
