package com.smartmall.agent;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.agent.model.AgentModelExecutor;
import com.smartmall.agent.model.AgentModelTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentModelExecutorTest {

    private AgentModelExecutor executor;

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    @Test
    void shouldReturnCompletedModelResult() {
        AgentRuntimeProperties properties = properties(Duration.ofSeconds(1));
        executor = new AgentModelExecutor(properties);

        assertThat(executor.execute(() -> "answer")).isEqualTo("answer");
    }

    @Test
    void shouldBoundModelWaitingTime() {
        AgentRuntimeProperties properties = properties(Duration.ofMillis(30));
        executor = new AgentModelExecutor(properties);

        assertThatThrownBy(() -> executor.execute(() -> {
            Thread.sleep(5_000);
            return "late";
        })).isInstanceOf(AgentModelTimeoutException.class);
    }

    private AgentRuntimeProperties properties(Duration timeout) {
        AgentRuntimeProperties properties = new AgentRuntimeProperties();
        properties.setModelTimeout(timeout);
        properties.setModelExecutorThreads(1);
        properties.setModelExecutorQueueCapacity(1);
        return properties;
    }
}
