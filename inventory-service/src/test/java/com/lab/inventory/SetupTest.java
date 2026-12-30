package com.lab.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

/** Passes from the start. If it fails, the problem is your machine's setup, not your code. */
@InventoryTest
class SetupTest {

    @Autowired
    RestTestClient http;

    @Test
    void serviceStartsAndReachesMySql() {
        http.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.db.status").isEqualTo("UP");
    }
}
