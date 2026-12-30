package com.lab.catalog;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Phase2Task3LostUpdateTest {

    @Autowired
    RestTestClient http;

    @Test
    void theSecondEditorIsToldInsteadOfOverwritingTheFirst() {
        String path = createProduct();

        // Two people open the same product and both see version 0. Then both press save.
        http.put().uri(path).body(edit("First editor", 0)).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.version").isEqualTo(1);
        http.put().uri(path).body(edit("Second editor", 0)).exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

        http.get().uri(path).exchange()
                .expectBody()
                .jsonPath("$.name").isEqualTo("First editor")
                .jsonPath("$.version").isEqualTo(1);
    }

    @Test
    void afterReloadingTheSecondEditorCanSave() {
        String path = createProduct();
        http.put().uri(path).body(edit("First editor", 0)).exchange().expectStatus().isOk();
        http.put().uri(path).body(edit("Second editor", 1)).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.version").isEqualTo(2);
    }

    @Test
    void anEditWithoutAVersionIs400() {
        String path = createProduct();
        Map<String, Object> body = edit("No version", 0);
        body.remove("version");
        http.put().uri(path).body(body).exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.version").exists();
    }

    private String createProduct() {
        return http.post().uri("/api/products").body(Products.valid(Products.newSku())).exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.version").isEqualTo(0)
                .returnResult().getResponseHeaders().getLocation().getPath();
    }

    private static Map<String, Object> edit(String name, int version) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("price", Map.of("amount", "10", "currency", "EUR"));
        body.put("version", version);
        return body;
    }
}
