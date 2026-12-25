package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Task2CreateAndReadTest {

    @Autowired
    RestTestClient http;

    @Test
    void createReturns201AndALocationThatWorks() {
        String sku = Products.newSku();

        URI location = http.post().uri("/api/products").body(Products.valid(sku)).exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.sku").isEqualTo(sku)
                .returnResult().getResponseHeaders().getLocation();

        assertThat(location).as("Location header").isNotNull();
        http.get().uri(location.getPath()).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.sku").isEqualTo(sku)
                .jsonPath("$.name").isEqualTo("Mechanical keyboard")
                .jsonPath("$.description").isEqualTo("Brown switches")
                .jsonPath("$.price.currency").isEqualTo("EUR")
                .jsonPath("$.price.amount").value(BigDecimal.class,
                        amount -> assertThat(amount).isEqualByComparingTo("89.90"));
    }

    @Test
    void theClientCannotChooseTheId() {
        Map<String, Object> body = Products.valid(Products.newSku());
        body.put("id", 999_999_999);

        http.post().uri("/api/products").body(body).exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").value(Integer.class, id -> assertThat(id).isNotEqualTo(999_999_999));
    }
}
