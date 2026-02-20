package com.codex.devenv.core;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

public final class TaskEngine {
    private final Consumer<String> uiLog;
    private final IntConsumer uiProgress;
    private final Consumer<String> uiStatus;

    public TaskEngine(Consumer<String> uiLog, IntConsumer uiProgress, Consumer<String> uiStatus) {
        this.uiLog = Objects.requireNonNull(uiLog);
        this.uiProgress = Objects.requireNonNull(uiProgress);
        this.uiStatus = Objects.requireNonNull(uiStatus);
    }

    public void runAsync(
            final String name,
            final TaskAction task,
            final Runnable onDone,
            final Consumer<Throwable> onError) {
        SwingWorker<Void, String> worker = new SwingWorker<Void, String>() {
            @Override
            protected Void doInBackground() throws Exception {
                TaskContext ctx = new TaskContext(new Consumer<String>() {
                    @Override
                    public void accept(String s) {
                        publish(s);
                    }
                }, new IntConsumer() {
                    @Override
                    public void accept(int value) {
                        setProgress(value);
                    }
                }, new Consumer<String>() {
                    @Override
                    public void accept(String value) {
                        uiStatus.accept(value);
                    }
                }, Paths.get("").toAbsolutePath());
                ctx.log("Task started: " + name);
                ctx.status(name);
                ctx.progress(0);
                try {
                    task.run(ctx);
                    ctx.progress(100);
                    ctx.status("");
                    ctx.log("Task completed: " + name);
                } catch (Exception ex) {
                    ctx.status("");
                    publish("Task failed: " + name + " -> " + ex.getMessage());
                    throw ex;
                } catch (Throwable ex) {
                    ctx.status("");
                    publish("Task failed: " + name + " -> " + ex.getMessage());
                    throw new RuntimeException(ex);
                }
                return null;
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) {
                    uiLog.accept(line);
                }
            }

            @Override
            protected void done() {
                uiProgress.accept(getProgress());
                try {
                    get();
                    if (onDone != null) {
                        SwingUtilities.invokeLater(onDone);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    dispatchError(onError, ex);
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    dispatchError(onError, cause);
                } catch (Exception ex) {
                    dispatchError(onError, ex);
                } finally {
                    uiStatus.accept("");
                }
            }
        };

        worker.addPropertyChangeListener(evt -> {
            if ("progress".equals(evt.getPropertyName())) {
                Object value = evt.getNewValue();
                if (value instanceof Integer) {
                    uiProgress.accept(((Integer) value).intValue());
                }
            }
        });
        worker.execute();
    }

    public void runPipeline(
            String taskName,
            List<PipelineStep> steps,
            Runnable onDone,
            Consumer<Throwable> onError) {
        final List<PipelineStep> safeSteps = steps == null
                ? Collections.<PipelineStep>emptyList()
                : new ArrayList<PipelineStep>(steps);
        runAsync(taskName, new TaskAction() {
            @Override
            public void run(TaskContext ctx) throws Exception {
                int total = safeSteps.size();
                if (total == 0) {
                    ctx.log("No pipeline step to run");
                    return;
                }
                for (int i = 0; i < total; i++) {
                    PipelineStep step = safeSteps.get(i);
                    ctx.log("Step " + (i + 1) + "/" + total + ": " + step.name());
                    int start = (int) ((i * 100.0) / total);
                    ctx.progress(start);
                    step.action().run(ctx);
                }
            }
        }, onDone, onError);
    }

    private void dispatchError(final Consumer<Throwable> onError, final Throwable error) {
        if (onError == null) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                onError.accept(error);
            }
        });
    }

    public interface TaskAction {
        void run(TaskContext ctx) throws Exception;
    }

    public static final class PipelineStep {
        private final String name;
        private final TaskAction action;

        public PipelineStep(String name, TaskAction action) {
            this.name = name;
            this.action = action;
        }

        public String name() {
            return name;
        }

        public TaskAction action() {
            return action;
        }
    }
}
