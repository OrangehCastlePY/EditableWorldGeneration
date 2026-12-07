package com.customworldgen.client.preview;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static com.customworldgen.CustomWorldGen.LOGGER;

/**
 * Runs a preview generation on a background thread.
 *
 * <p>Generating 1024 noise columns takes long enough to drop frames, so it never touches the render
 * thread; the editor polls this each frame for progress and picks the result up when it lands.
 */
public final class PreviewTask {

    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger();

    private volatile float progress;
    private volatile PreviewData result;
    private volatile String error;
    private volatile boolean cancelled;

    private PreviewTask() {
    }

    public static PreviewTask start(Function<PreviewGenerator.ProgressSink, PreviewData> work) {
        PreviewTask task = new PreviewTask();
        Thread thread = new Thread(() -> {
            long started = System.nanoTime();
            try {
                PreviewData data = work.apply(fraction -> task.progress = fraction);
                if (!task.cancelled) {
                    task.result = data;
                }
                // Logged so it is possible to tell whether the "Generating" state is simply too
                // brief to see, rather than failing to draw.
                LOGGER.info("Preview generated in {} ms", (System.nanoTime() - started) / 1_000_000L);
            } catch (Throwable t) {
                // Deliberately broad: a bad rule combination should surface as a message in the
                // editor, never as a crash out of the world creation screen.
                LOGGER.error("World preview generation failed", t);
                task.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            }
        }, "customworldgen-preview-" + THREAD_COUNTER.incrementAndGet());
        thread.setDaemon(true);
        thread.start();
        return task;
    }

    public float progress() {
        return progress;
    }

    public PreviewData result() {
        return result;
    }

    public String error() {
        return error;
    }

    public boolean isRunning() {
        return result == null && error == null && !cancelled;
    }

    /** Marks the result unwanted; the worker finishes but its output is dropped. */
    public void cancel() {
        cancelled = true;
    }
}
