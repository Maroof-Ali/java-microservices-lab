package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Task4UpdateTest {

    @Autowired
    RestTestClient http;

    @Test
    void updateReplacesEverythingExceptTheSku() {
        String sku = Products.newSku();
        String path = http.post().uri("/api/products").body(Products.valid(sku)).exchange()
                .expectStatus().isCreated()
                .returnResult().getResponseHeaders().getLocation().getPath();

        // No description: PUT replaces the whole product, so the old one must go.
        http.put().uri(path).body(update("Quiet keyboard", "75.5")).exchange()
                .expectStatus().isOk();

        http.get().uri(path).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.sku").isEqualTo(sku)
                .jsonPath("$.name").isEqualTo("Quiet keyboard")
                .jsonPath("$.description").doesNotHaveJsonPath()
                .jsonPath("$.price.amount").value(BigDecimal.class,
                        amount -> assertThat(amount).isEqualByComparingTo("75.50"));
    }

    @Test
    void updatingAnUnknownProductIs404AndCreatesNothing() {
        http.put().uri("/api/products/987654321").body(update("Ghost", "1")).exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        http.get().uri("/api/products/987654321").exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void updateIsValidatedToo() {
        http.put().uri("/api/products/1").body(update("", "-5")).exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.name").exists()
                .jsonPath("$.errors['price.amount']").exists();
    }

    private static Map<String, Object> update(String name, String amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("price", Map.of("amount", amount, "currency", "EUR"));
        body.put("version", 0); // Phase 2, Task 3: every new product starts at version 0.
        return body;
    }
}
