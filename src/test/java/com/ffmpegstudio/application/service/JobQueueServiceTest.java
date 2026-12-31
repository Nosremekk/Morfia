package com.ffmpegstudio.application.service;

import com.ffmpegstudio.application.port.in.ManageSettingsUseCase;
import com.ffmpegstudio.application.port.in.TranscodeMediaUseCase;
import com.ffmpegstudio.domain.model.AppSettings;
import com.ffmpegstudio.domain.model.AudioStream;
import com.ffmpegstudio.domain.model.ConcatOperation;
import com.ffmpegstudio.domain.model.ConversionSettings;
import com.ffmpegstudio.domain.model.JobHistoryEntry;
import com.ffmpegstudio.domain.model.JobStatus;
import com.ffmpegstudio.domain.model.MediaFile;
import com.ffmpegstudio.domain.model.MediaMetadata;
import com.ffmpegstudio.domain.model.ProcessingJob;
import com.ffmpegstudio.domain.model.ProcessingProgress;
import com.ffmpegstudio.domain.model.TranscodeOperation;
import com.ffmpegstudio.domain.model.VideoStream;
import com.ffmpegstudio.infrastructure.config.JsonQueueHistoryRepository;
import com.ffmpegstudio.infrastructure.filesystem.FileSystemService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JobQueueService Unit Tests")
class JobQueueServiceTest {

    static class FakeSettingsService implements ManageSettingsUseCase {
        private AppSettings settings = new AppSettings("/usr/bin/ffmpeg", "/usr/bin/ffprobe", "/tmp", "DARK", 2);

        @Override
        public AppSettings getSettings() { return settings; }
        @Override
        public void updateSettings(AppSettings newSettings) { this.settings = newSettings; }
        @Override
        public AppSettings resetToDefaults() {
            this.settings = AppSettings.createDefault();
            return this.settings;
        }
    }

    static class ControlledFakeTranscodeUseCase implements TranscodeMediaUseCase {
        @Override
        public TranscodeExecutionHandle executeJob(ProcessingJob job, Consumer<ProcessingJob> onProgressUpdate) {
            job.start();
            CompletableFuture<ProcessingJob> future = new CompletableFuture<>();
            return new TranscodeMediaUseCase.TranscodeExecutionHandle() {
                @Override
                public CompletableFuture<ProcessingJob> completionFuture() {
                    return future;
                }

                @Override
                public void cancel() {
                    job.cancel();
                    future.complete(job);
                }

                @Override
                public boolean isRunning() {
                    return job.getStatus() == JobStatus.RUNNING;
                }
            };
        }
    }

    @Test
    @DisplayName("Should add, reorder and remove jobs in queue")
    void shouldAddReorderAndRemoveJobs() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        ProcessingJob job1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in1.mp4"), Paths.get("out1.mp4"), null);
        ProcessingJob job2 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in2.mp4"), Paths.get("out2.mp4"), null);
        ProcessingJob job3 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in3.mp4"), Paths.get("out3.mp4"), null);

        queue.addJobs(List.of(job1, job2, job3));
        assertEquals(3, queue.getAllJobs().size());
        assertEquals(job1.getId(), queue.getAllJobs().get(0).getId());

        // Move job2 up
        assertTrue(queue.moveJobUp(job2.getId()));
        assertEquals(job2.getId(), queue.getAllJobs().get(0).getId());
        assertEquals(job1.getId(), queue.getAllJobs().get(1).getId());

        // Move job2 down
        assertTrue(queue.moveJobDown(job2.getId()));
        assertEquals(job1.getId(), queue.getAllJobs().get(0).getId());
        assertEquals(job2.getId(), queue.getAllJobs().get(1).getId());

        // Remove job3
        assertTrue(queue.removeJob(job3.getId()));
        assertEquals(2, queue.getAllJobs().size());
    }

    @Test
    @DisplayName("Should respect max concurrent jobs limit")
    void shouldRespectMaxConcurrentJobsLimit() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        for (int i = 0; i < 5; i++) {
            queue.addJob(ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in" + i + ".mp4"), Paths.get("out" + i + ".mp4"), null));
        }

        queue.startQueue();

        assertTrue(queue.isQueueRunning());
        // Max concurrent jobs is 2 in FakeSettingsService
        assertEquals(2, queue.getActiveJobsCount());
    }

    @Test
    @DisplayName("Should cancel all running and pending jobs")
    void shouldCancelAllJobs() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        for (int i = 0; i < 4; i++) {
            queue.addJob(ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in" + i + ".mp4"), Paths.get("out" + i + ".mp4"), null));
        }

        queue.startQueue();
        queue.cancelAll();

        assertFalse(queue.isQueueRunning());
        assertEquals(0, queue.getActiveJobsCount());
        for (ProcessingJob job : queue.getAllJobs()) {
            assertEquals(JobStatus.CANCELLED, job.getStatus());
        }
    }

    @Test
    @DisplayName("Should reject job with colliding target destination")
    void shouldRejectCollidingDestination() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        ProcessingJob job1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in1.mp4"), Paths.get("/tmp/same_out.mp4"), null);
        ProcessingJob job2 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in2.mp4"), Paths.get("/tmp/same_out.mp4"), null);

        queue.addJob(job1);
        assertThrows(IllegalArgumentException.class, () -> queue.addJob(job2));
    }

    @Test
    @DisplayName("Should compute normalized aggregate progress across all job statuses and empty queue")
    void shouldComputeNormalizedAggregateProgress() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());
        assertEquals(0.0, queue.getAggregateProgress(), 1e-6);

        ProcessingJob pendingJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("p.mp4"), Paths.get("out_p.mp4"), null);
        ProcessingJob runningJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("r.mp4"), Paths.get("out_r.mp4"), null);
        ProcessingJob completedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("c.mp4"), Paths.get("out_c.mp4"), null);
        ProcessingJob failedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("f.mp4"), Paths.get("out_f.mp4"), null);
        ProcessingJob cancelledJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("x.mp4"), Paths.get("out_x.mp4"), null);
        ProcessingJob interruptedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("i.mp4"), Paths.get("out_i.mp4"), null);

        completedJob.start();
        completedJob.complete();

        runningJob.start();
        runningJob.updateProgress(new ProcessingProgress(50.0, 30.0, 1000, 5000, 10000, 1.0, 5));

        failedJob.start();
        failedJob.fail("simulated error");

        cancelledJob.cancel();
        interruptedJob.markInterrupted();

        queue.addJobs(List.of(pendingJob, runningJob, completedJob, failedJob, cancelledJob, interruptedJob));

        // Contributions: PENDING=0.0, RUNNING=0.5, COMPLETED=1.0, FAILED=0.0, CANCELLED=0.0, INTERRUPTED=0.0 => 1.5 / 6 = 0.25
        double aggregate = queue.getAggregateProgress();
        assertTrue(aggregate >= 0.0 && aggregate <= 1.0);
        assertEquals(0.25, aggregate, 1e-6);

        // If queue only has completed jobs, progress is 1.0
        JobQueueService allDoneQueue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());
        ProcessingJob done1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("d1.mp4"), Paths.get("out_d1.mp4"), null);
        done1.start();
        done1.complete();
        allDoneQueue.addJob(done1);
        assertEquals(1.0, allDoneQueue.getAggregateProgress(), 1e-6);
    }

    @Test
    @DisplayName("Should allow removing non-running jobs and reject removing running jobs")
    void shouldRemoveNonRunningJobsAndRejectRunning() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        ProcessingJob pendingJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("p.mp4"), Paths.get("out_p.mp4"), null);
        ProcessingJob completedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("c.mp4"), Paths.get("out_c.mp4"), null);
        ProcessingJob failedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("f.mp4"), Paths.get("out_f.mp4"), null);
        ProcessingJob cancelledJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("x.mp4"), Paths.get("out_x.mp4"), null);
        ProcessingJob interruptedJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("i.mp4"), Paths.get("out_i.mp4"), null);

        completedJob.start();
        completedJob.complete();
        failedJob.start();
        failedJob.fail("err");
        cancelledJob.cancel();
        interruptedJob.markInterrupted();

        queue.addJobs(List.of(pendingJob, completedJob, failedJob, cancelledJob, interruptedJob));

        assertTrue(queue.removeJob(completedJob.getId()));
        assertTrue(queue.removeJob(failedJob.getId()));
        assertTrue(queue.removeJob(cancelledJob.getId()));
        assertTrue(queue.removeJob(interruptedJob.getId()));
        assertTrue(queue.removeJob(pendingJob.getId()));
        assertTrue(queue.getAllJobs().isEmpty());

        ProcessingJob runningJob = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("run.mp4"), Paths.get("out_run.mp4"), null);
        queue.addJob(runningJob);
        queue.startQueue();

        assertEquals(JobStatus.RUNNING, runningJob.getStatus());
        assertFalse(queue.removeJob(runningJob.getId()));
        assertEquals(1, queue.getAllJobs().size());
    }

    @Test
    @DisplayName("Should reject addJobs atomically on active queue collision or intra-batch duplicate")
    void shouldRejectAddJobsAtomicallyOnCollisions() {
        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());

        ProcessingJob existing = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in0.mp4"), Paths.get("/tmp/out0.mp4"), null);
        queue.addJob(existing);

        // Collision against existing active/pending job in second element of batch -> neither should be added
        ProcessingJob batchValid = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in1.mp4"), Paths.get("/tmp/out1.mp4"), null);
        ProcessingJob batchCollidingWithQueue = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in2.mp4"), Paths.get("/tmp/sub/../out0.mp4"), null);

        assertThrows(IllegalArgumentException.class, () -> queue.addJobs(List.of(batchValid, batchCollidingWithQueue)));
        assertEquals(1, queue.getAllJobs().size());
        assertEquals(existing.getId(), queue.getAllJobs().get(0).getId());

        // Intra-batch duplicate target -> neither should be added
        ProcessingJob dupA = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in3.mp4"), Paths.get("/tmp/dup_batch.mp4"), null);
        ProcessingJob dupB = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), Paths.get("in4.mp4"), Paths.get("/tmp/./dup_batch.mp4"), null);

        assertThrows(IllegalArgumentException.class, () -> queue.addJobs(List.of(dupA, dupB)));
        assertEquals(1, queue.getAllJobs().size());
    }

    @Test
    @DisplayName("Should persist and restore queue state across all mutations via JsonQueueHistoryRepository")
    void shouldPersistAndRestoreAcrossAllQueueMutations(@TempDir Path tempDir) {
        JsonQueueHistoryRepository repo = new JsonQueueHistoryRepository(
                tempDir.resolve("queue-state.json"),
                tempDir.resolve("history.json"),
                new FileSystemService()
        );
        ControlledFakeTranscodeUseCase transcode = new ControlledFakeTranscodeUseCase();
        FakeSettingsService settings = new FakeSettingsService();

        JobQueueService queue = new JobQueueService(transcode, settings, repo);

        ProcessingJob j1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("in1.mp4"), tempDir.resolve("out1.mp4"), null);
        ProcessingJob j2 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("in2.mp4"), tempDir.resolve("out2.mp4"), null);
        ProcessingJob j3 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("in3.mp4"), tempDir.resolve("out3.mp4"), null);
        ProcessingJob j4 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()), tempDir.resolve("in4.mp4"), tempDir.resolve("out4.mp4"), null);

        // addJob
        queue.addJob(j1);
        JobQueueService restoredAfterAdd = new JobQueueService(transcode, settings, repo);
        assertEquals(1, restoredAfterAdd.getAllJobs().size());
        assertEquals(tempDir.resolve("out1.mp4").toAbsolutePath(), restoredAfterAdd.getAllJobs().get(0).getTargetOutputPath().toAbsolutePath());

        // addJobs
        queue.addJobs(List.of(j2, j3, j4));
        JobQueueService restoredAfterBatch = new JobQueueService(transcode, settings, repo);
        assertEquals(4, restoredAfterBatch.getAllJobs().size());

        // moveJobUp & moveJobDown
        assertTrue(queue.moveJobUp(j2.getId()));
        JobQueueService restoredAfterMoveUp = new JobQueueService(transcode, settings, repo);
        assertEquals(
                List.of(tempDir.resolve("out2.mp4").toAbsolutePath(),
                        tempDir.resolve("out1.mp4").toAbsolutePath(),
                        tempDir.resolve("out3.mp4").toAbsolutePath(),
                        tempDir.resolve("out4.mp4").toAbsolutePath()),
                restoredAfterMoveUp.getAllJobs().stream().map(j -> j.getTargetOutputPath().toAbsolutePath()).toList()
        );

        assertTrue(queue.moveJobDown(j2.getId()));
        JobQueueService restoredAfterMoveDown = new JobQueueService(transcode, settings, repo);
        assertEquals(
                List.of(tempDir.resolve("out1.mp4").toAbsolutePath(),
                        tempDir.resolve("out2.mp4").toAbsolutePath(),
                        tempDir.resolve("out3.mp4").toAbsolutePath(),
                        tempDir.resolve("out4.mp4").toAbsolutePath()),
                restoredAfterMoveDown.getAllJobs().stream().map(j -> j.getTargetOutputPath().toAbsolutePath()).toList()
        );

        // removeJob
        assertTrue(queue.removeJob(j4.getId()));
        JobQueueService restoredAfterRemove = new JobQueueService(transcode, settings, repo);
        assertEquals(3, restoredAfterRemove.getAllJobs().size());

        // cancelJob -> archives to history and removes from pending persisted queue
        queue.cancelJob(j3.getId());
        JobQueueService restoredAfterCancelJob = new JobQueueService(transcode, settings, repo);
        assertEquals(2, restoredAfterCancelJob.getAllJobs().size());
        List<JobHistoryEntry> historyAfterCancelJob = repo.loadHistory();
        assertTrue(historyAfterCancelJob.stream().anyMatch(e -> e.id().equals(j3.getId()) && e.status() == JobStatus.CANCELLED));

        // clearFinished -> clears finished in-memory job while keeping remaining pending jobs persisted
        queue.clearFinished();
        assertEquals(2, queue.getAllJobs().size());
        JobQueueService restoredAfterClear = new JobQueueService(transcode, settings, repo);
        assertEquals(2, restoredAfterClear.getAllJobs().size());

        // cancelAll -> cancels remaining pending jobs, archives them, and persists empty pending queue
        queue.cancelAll();
        JobQueueService restoredAfterCancelAll = new JobQueueService(transcode, settings, repo);
        assertTrue(restoredAfterCancelAll.getAllJobs().isEmpty());
        assertEquals(3, repo.loadHistory().size());

        // clearFinished removes remaining cancelled jobs from active queue
        queue.clearFinished();
        assertTrue(queue.getAllJobs().isEmpty());
    }

    @Test
    @DisplayName("Should prioritize ConcatOperation.totalDuration() over clip #1 metadata duration")
    void shouldUseConcatTotalDurationOverFirstClipMetadata() {
        MediaMetadata clip1Meta = new MediaMetadata(
                "mp4", "MP4", Duration.ofSeconds(4), 1000, 500, Map.of(),
                List.of(new VideoStream(0, "h264", "H.264", 1280, 720, 30.0, "yuv420p", 500),
                        new AudioStream(1, "aac", "AAC", 48000, 2, "stereo", 128))
        );
        MediaMetadata clip2Meta = new MediaMetadata(
                "mp4", "MP4", Duration.ofSeconds(6), 1500, 500, Map.of(),
                List.of(new VideoStream(0, "h264", "H.264", 1280, 720, 30.0, "yuv420p", 500),
                        new AudioStream(1, "aac", "AAC", 48000, 2, "stereo", 128))
        );

        MediaFile clip1 = new MediaFile(Paths.get("clip1.mp4"), "clip1.mp4", 1000, clip1Meta);
        MediaFile clip2 = new MediaFile(Paths.get("clip2.mp4"), "clip2.mp4", 1500, clip2Meta);

        ConcatOperation concatOp = new ConcatOperation(
                List.of(clip1, clip2),
                ConcatOperation.ConcatMode.COMPATIBLE_REENCODE,
                ConversionSettings.defaultMp4()
        );
        assertEquals(Duration.ofSeconds(10), concatOp.totalDuration());

        ProcessingJob concatJob = ProcessingJob.create(concatOp, clip1.path(), Paths.get("merged.mp4"), clip1Meta);
        assertEquals(10_000L, concatJob.getProgress().totalDurationMillis());

        JobQueueService queue = new JobQueueService(new ControlledFakeTranscodeUseCase(), new FakeSettingsService());
        queue.addJob(concatJob);
        queue.startQueue();
        concatJob.updateProgress(new ProcessingProgress(50.0, 30.0, 1000, 5000, concatJob.getProgress().totalDurationMillis(), 1.0, 5));

        assertEquals(0.5, queue.getAggregateProgress(), 1e-6);
    }

    @Test
    @DisplayName("Should synchronize persistQueueState during worker completion against concurrent clearFinished")
    void shouldSynchronizePersistQueueStateAgainstConcurrentClearFinished(@TempDir Path tempDir) throws Exception {
        CountDownLatch workerInsideStream = new CountDownLatch(1);
        CountDownLatch mainCleared = new CountDownLatch(1);

        JsonQueueHistoryRepository spyingRepo = new JsonQueueHistoryRepository(
                tempDir.resolve("q.json"), tempDir.resolve("h.json"), new FileSystemService()
        ) {
            @Override
            public JobHistoryEntry toEntry(ProcessingJob job, String logFilePath) {
                if (Thread.currentThread().getName().startsWith("queue-cme-worker")
                        && job.getTargetOutputPath().getFileName().toString().equals("out0.mp4")) {
                    workerInsideStream.countDown();
                    try {
                        mainCleared.await(2, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return super.toEntry(job, logFilePath);
            }
        };

        ManageSettingsUseCase singleSlotSettings = new ManageSettingsUseCase() {
            private AppSettings s = new AppSettings("/usr/bin/ffmpeg", "/usr/bin/ffprobe", tempDir.toString(), "DARK", 1);
            @Override public AppSettings getSettings() { return s; }
            @Override public void updateSettings(AppSettings n) { s = n; }
            @Override public AppSettings resetToDefaults() { return s; }
        };

        CompletableFuture<ProcessingJob> fut1 = new CompletableFuture<>();
        TranscodeMediaUseCase controlled = (job, cb) -> {
            job.start();
            CompletableFuture<ProcessingJob> f = job.getTargetOutputPath().getFileName().toString().equals("out1.mp4")
                    ? fut1
                    : new CompletableFuture<>();
            return new TranscodeMediaUseCase.TranscodeExecutionHandle() {
                @Override public CompletableFuture<ProcessingJob> completionFuture() { return f; }
                @Override public void cancel() {}
                @Override public boolean isRunning() { return !f.isDone(); }
            };
        };

        JobQueueService queue = new JobQueueService(controlled, singleSlotSettings, spyingRepo);
        ProcessingJob j1 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()),
                tempDir.resolve("in1.mp4"), tempDir.resolve("out1.mp4"), null);
        ProcessingJob j0 = ProcessingJob.create(new TranscodeOperation(ConversionSettings.defaultMp4()),
                tempDir.resolve("in0.mp4"), tempDir.resolve("out0.mp4"), null);
        queue.addJobs(List.of(j1, j0));
        queue.startQueue();

        Thread worker = new Thread(() -> {
            j1.complete();
            fut1.complete(j1);
        }, "queue-cme-worker");
        worker.start();

        assertTrue(workerInsideStream.await(2, TimeUnit.SECONDS));
        queue.clearFinished();
        mainCleared.countDown();
        worker.join(2000);

        assertEquals(JobStatus.RUNNING, j0.getStatus(),
                "j0 must be dispatched by whenComplete -> dispatchNext() without CME aborting completion");
    }
}
