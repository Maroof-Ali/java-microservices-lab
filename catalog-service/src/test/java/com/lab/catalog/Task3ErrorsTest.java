package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Task3ErrorsTest {

    @Autowired
    RestTestClient http;

    @Test
    void unknownProductIs404() {
        http.get().uri("/api/products/987654321").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(404)
                .jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("987654321"));
    }

    @Test
    void invalidRequestNamesEveryBadField() {
        Map<String, Object> body = new HashMap<>();
        body.put("sku", " ");
        body.put("name", "");
        body.put("price", Map.of("amount", "-1", "currency", "EURO"));

        http.post().uri("/api/products").body(body).exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errors.sku").exists()
                .jsonPath("$.errors.name").exists()
                .jsonPath("$.errors['price.amount']").exists()
                .jsonPath("$.errors['price.currency']").exists();
    }

    @Test
    void brokenJsonIs400WithoutLeakingClassNames() {
        http.post().uri("/api/products").contentType(MediaType.APPLICATION_JSON).body("{\"sku\": ").exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class)
                .value(text -> assertThat(text).doesNotContain("com.lab", "jackson", "Exception"));
    }

    @Test
    void duplicateSkuIs409() {
        String sku = Products.newSku();
        assertThat(create(sku)).isEqualTo(201);

        http.post().uri("/api/products").body(Products.valid(sku)).exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains(sku));
    }

    @Test
    void twentyCreatesAtTheSameMomentGiveOneProductAndNo500s() throws Exception {
        String sku = Products.newSku();
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> attempt = () -> {
            start.await();
            return create(sku);
        };

        List<Integer> statuses = new ArrayList<>();
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> attempts = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                attempts.add(threads.submit(attempt));
            }
            start.countDown();
            for (Future<Integer> result : attempts) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
    }

    private int create(String sku) {
        return http.post().uri("/api/products").body(Products.valid(sku)).exchange()
                .returnResult().getStatus().value();
    }
}
