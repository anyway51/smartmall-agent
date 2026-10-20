package com.smartmall.agent.model;

import com.smartmall.agent.config.AgentRuntimeProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class AgentModelExecutor {

    private final AgentRuntimeProperties properties;
    private final ThreadPoolExecutor executor;

    public AgentModelExecutor(AgentRuntimeProperties properties) {
        this.properties = properties;
        int threads = Math.max(1, properties.getModelExecutorThreads());
        int queueCapacity = Math.max(1, properties.getModelExecutorQueueCapacity());
        this.executor = new ThreadPoolExecutor(
                threads,
                threads,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new AgentThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    public <T> T execute(Callable<T> action) {
        Future<T> future;
        try {
            future = executor.submit(action);
        } catch (RejectedExecutionException exception) {
            throw new AgentCapacityExceededException(
                    "The Agent is handling too many model requests. Please try again shortly.");
        }
        try {
            return future.get(properties.getModelTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            throw new AgentModelTimeoutException(
                    "The AI model did not respond within the configured timeout. Please try again later.");
        } catch (InterruptedException exception) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new AgentModelUnavailableException("The AI model request was interrupted.");
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new AgentModelUnavailableException("The AI model request could not be completed.");
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    private static final class AgentThreadFactory implements ThreadFactory {

        private final AtomicInteger sequence = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "smartmall-agent-model-" + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
