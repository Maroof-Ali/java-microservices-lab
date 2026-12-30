package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.springframework.test.web.servlet.client.RestTestClient;

/** Opens one product the way a customer would, and measures how long it takes. */
record ProductPage(RestTestClient http, String path) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Body(String availability) {
    }

    record Answer(String availability, Duration time) {
    }

    static ProductPage create(RestTestClient http) {
        String path = http.post().uri("/api/products").body(Products.valid(Products.newSku())).exchange()
                .expectStatus().isCreated()
                .returnResult().getResponseHeaders().getLocation().getPath();
        return new ProductPage(http, path);
    }

    Answer open() {
        long start = System.nanoTime();
        Body body = http.get().uri(path).exchange()
                .expectStatus().isOk()
                .expectBody(Body.class).returnResult().getResponseBody();
        assertThat(body.availability()).as("the availability field of %s", path).isNotNull();
        return new Answer(body.availability(), Duration.ofNanos(System.nanoTime() - start));
    }

    List<Future<Answer>> openInParallel(int times) {
        var threads = Executors.newVirtualThreadPerTaskExecutor();
        List<Future<Answer>> answers = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            answers.add(threads.submit(this::open));
        }
        threads.shutdown();
        return answers;
    }

    /** Leaves no trace of an earlier test: the circuit is closed and its last ten calls were good. */
    void waitUntilHealthy() throws InterruptedException {
        FakeInventory.hasStock(5);
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        int goodInARow = 0;
        while (goodInARow < 12) {
            assertThat(System.nanoTime()).as("a healthy inventory must be used again within 20 seconds")
                    .isLessThan(deadline);
            if ("IN_STOCK".equals(open().availability())) {
                goodInARow++;
            } else {
                goodInARow = 0;
                Thread.sleep(200);
            }
        }
        FakeInventory.resetCounters();
    }
}
