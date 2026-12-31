package com.ffmpegstudio.ui.util;

import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class AsyncHelper {
    private static final Logger logger = LoggerFactory.getLogger(AsyncHelper.class);
    private static final Object EXECUTOR_LOCK = new Object();

    private static volatile ExecutorService executor;
    private static volatile Consumer<Runnable> uiDispatcher;

    private static ExecutorService getExecutor() {
        ExecutorService current = executor;
        if (current == null || current.isShutdown()) {
            synchronized (EXECUTOR_LOCK) {
                current = executor;
                if (current == null || current.isShutdown()) {
                    current = Executors.newFixedThreadPool(
                            Math.max(2, Runtime.getRuntime().availableProcessors()),
                            r -> {
                                Thread t = new Thread(r, "ffmpeg-studio-worker");
                                t.setDaemon(true);
                                return t;
                            }
                    );
                    executor = current;
                }
            }
        }
        return current;
    }

    public static void setUiDispatcherForTest(Consumer<Runnable> dispatcher) {
        uiDispatcher = dispatcher;
    }

    public static void runOnUiThread(Runnable action) {
        if (action == null) return;
        Consumer<Runnable> custom = uiDispatcher;
        if (custom != null) {
            custom.accept(action);
        } else {
            Platform.runLater(action);
        }
    }

    public static <T> CompletableFuture<T> supplyAsync(
            Supplier<T> supplier,
            Consumer<T> onSuccessOnFxThread,
            Consumer<Throwable> onErrorOnFxThread
    ) {
        return CompletableFuture.supplyAsync(supplier, getExecutor())
                .whenComplete((result, throwable) -> {
                    if (throwable != null) {
                        logger.error("Error executing background task: {}", throwable.getMessage(), throwable);
                        if (onErrorOnFxThread != null) {
                            runOnUiThread(() -> onErrorOnFxThread.accept(throwable));
                        }
                    } else {
                        if (onSuccessOnFxThread != null) {
                            runOnUiThread(() -> onSuccessOnFxThread.accept(result));
                        }
                    }
                });
    }

    public static CompletableFuture<Void> runAsync(
            Runnable runnable,
            Runnable onSuccessOnFxThread,
            Consumer<Throwable> onErrorOnFxThread
    ) {
        return CompletableFuture.runAsync(runnable, getExecutor())
                .whenComplete((result, throwable) -> {
                    if (throwable != null) {
                        logger.error("Error executing background task: {}", throwable.getMessage(), throwable);
                        if (onErrorOnFxThread != null) {
                            runOnUiThread(() -> onErrorOnFxThread.accept(throwable));
                        }
                    } else {
                        if (onSuccessOnFxThread != null) {
                            runOnUiThread(onSuccessOnFxThread);
                        }
                    }
                });
    }

    public static void shutdown() {
        synchronized (EXECUTOR_LOCK) {
            if (executor != null) {
                executor.shutdownNow();
                executor = null;
            }
        }
    }
}
