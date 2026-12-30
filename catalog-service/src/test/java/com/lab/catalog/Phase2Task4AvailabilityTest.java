package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Future;

import com.zaxxer.hikari.HikariDataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Phase2Task4AvailabilityTest {

    @Autowired
    RestTestClient http;

    @Autowired
    HikariDataSource database;

    ProductPage page;

    @BeforeEach
    void healthyStart() throws InterruptedException {
        page = ProductPage.create(http);
        page.waitUntilHealthy();
    }

    @Test
    void theProductPageShowsWhetherItIsInStock() {
        FakeInventory.hasStock(5);
        assertThat(page.open().availability()).isEqualTo("IN_STOCK");
        FakeInventory.hasStock(0);
        assertThat(page.open().availability()).isEqualTo("OUT_OF_STOCK");
    }

    @Test
    void aSkuInventoryHasNeverSeenIsOutOfStock() {
        FakeInventory.answers(404);
        assertThat(page.open().availability()).isEqualTo("OUT_OF_STOCK");
    }

    @Test
    void aBrokenInventoryDoesNotBreakTheProductPage() {
        FakeInventory.answers(500);
        assertThat(page.open().availability()).isEqualTo("UNKNOWN");
    }

    @Test
    void aSlowInventoryDoesNotMakeTheProductPageSlow() {
        FakeInventory.takes(Duration.ofSeconds(5));
        ProductPage.Answer answer = page.open();
        assertThat(answer.availability()).isEqualTo("UNKNOWN");
        assertThat(answer.time()).isLessThan(Duration.ofMillis(1500));
    }

    /** A database connection held while waiting for another service is one that nobody else can use. */
    @Test
    void noDatabaseConnectionIsHeldWhileWaitingForInventory() throws Exception {
        FakeInventory.takes(Duration.ofMillis(400));
        List<Future<ProductPage.Answer>> answers = page.openInParallel(5);

        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (FakeInventory.running() < 5) {
            assertThat(System.nanoTime()).as("five calls to inventory should be running").isLessThan(deadline);
            Thread.sleep(5);
        }
        int held = database.getHikariPoolMXBean().getActiveConnections();

        for (Future<ProductPage.Answer> answer : answers) {
            answer.get();
        }
        assertThat(held).as("database connections in use while waiting").isZero();
    }
}
