package com.lab.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

@InventoryTest
class Task1StockTest {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void stockCanBeSetReadAndSetAgain() {
        String sku = newSku();
        setStock(http, sku, 7);
        assertAvailable(http, sku, 7);
        setStock(http, sku, 3);
        assertAvailable(http, sku, 3);
    }

    @Test
    void unknownSkuIs404() {
        http.get().uri("/api/stock/NO-SUCH-SKU").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("NO-SUCH-SKU"));
    }

    @Test
    void negativeStockIs400() {
        http.put().uri("/api/stock/{sku}", newSku()).body(Map.of("quantity", -1)).exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errors.quantity").exists();
    }

    @Test
    void theDatabaseItselfRejectsNegativeStock() {
        String sku = newSku();
        setStock(http, sku, 1);
        assertThatThrownBy(() -> jdbc.update("UPDATE stock SET available = -1 WHERE sku = ?", sku))
                .isInstanceOf(DataAccessException.class);
    }

    static String newSku() {
        return "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    static void setStock(RestTestClient http, String sku, int quantity) {
        http.put().uri("/api/stock/{sku}", sku).body(Map.of("quantity", quantity)).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.sku").isEqualTo(sku)
                .jsonPath("$.available").isEqualTo(quantity);
    }

    static void assertAvailable(RestTestClient http, String sku, int expected) {
        http.get().uri("/api/stock/{sku}", sku).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.available").isEqualTo(expected);
    }
}
