package com.smartmall.system;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SystemControllerTest {

    private final SystemController controller = new SystemController();

    @Test
    void shouldReturnApplicationHealth() {
        SystemController.PingResponse response = controller.ping();

        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.application()).isEqualTo("smartmall-backend");
    }
}

