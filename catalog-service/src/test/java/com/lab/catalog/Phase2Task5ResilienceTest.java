package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Phase2Task5ResilienceTest {

    @Autowired
    RestTestClient http;

    ProductPage page;

    @BeforeEach
    void healthyStart() throws InterruptedException {
        page = ProductPage.create(http);
        page.waitUntilHealthy();
    }

    @Test
    void oneShortFailureIsHiddenByARetry() {
        FakeInventory.failsOnceThenHasStock(5);
        assertThat(page.open().availability()).isEqualTo("IN_STOCK");
        assertThat(FakeInventory.calls()).isEqualTo(2);
    }

    @Test
    void a404IsAnAnswerSoItIsNotRetriedAndNeverOpensTheCircuit() {
        FakeInventory.answers(404);
        for (int i = 0; i < 20; i++) {
            assertThat(page.open().availability()).isEqualTo("OUT_OF_STOCK");
        }
        assertThat(FakeInventory.calls()).isEqualTo(20);
    }

    @Test
    void afterManyFailuresInventoryIsLeftAloneAndLaterUsedAgain() throws Exception {
        FakeInventory.answers(500);
        for (int i = 0; i < 20; i++) {
            assertThat(page.open().availability()).isEqualTo("UNKNOWN");
        }

        FakeInventory.resetCounters();
        for (int i = 0; i < 10; i++) {
            assertThat(page.open().availability()).isEqualTo("UNKNOWN");
        }
        assertThat(FakeInventory.calls()).as("calls while the circuit is open").isZero();

        page.waitUntilHealthy();
    }

    @Test
    void onlyTenCallsWaitForInventoryAtTheSameTime() throws Exception {
        FakeInventory.takes(Duration.ofMillis(300));
        List<Future<ProductPage.Answer>> answers = page.openInParallel(60);
        for (Future<ProductPage.Answer> answer : answers) {
            assertThat(answer.get().availability()).isIn("IN_STOCK", "UNKNOWN");
        }
        assertThat(FakeInventory.mostAtOnce()).isBetween(2, 10);
    }
}
