package com.lab.inventory;

import static com.lab.inventory.Task1StockTest.assertAvailable;
import static com.lab.inventory.Task1StockTest.newSku;
import static com.lab.inventory.Task1StockTest.setStock;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

@InventoryTest
class Task2ReservationTest {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aReservationTakesStockAndIsRecorded() {
        String sku = newSku();
        setStock(http, sku, 5);

        http.post().uri("/api/stock/{sku}/reservations", sku).body(Map.of("quantity", 2)).exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.sku").isEqualTo(sku)
                .jsonPath("$.quantity").isEqualTo(2);

        assertAvailable(http, sku, 3);
        assertThat(reserved(sku)).isEqualTo(2);
    }

    @Test
    void reservingMoreThanIsLeftIs409AndTakesNothing() {
        String sku = newSku();
        setStock(http, sku, 2);

        http.post().uri("/api/stock/{sku}/reservations", sku).body(Map.of("quantity", 3)).exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

        assertAvailable(http, sku, 2);
        assertThat(reserved(sku)).isZero();
    }

    @Test
    void anUnknownSkuIs404AndAZeroQuantityIs400() {
        assertThat(reserve("NO-SUCH-SKU", 1)).isEqualTo(404);
        String sku = newSku();
        setStock(http, sku, 1);
        assertThat(reserve(sku, 0)).isEqualTo(400);
    }

    @Test
    void fiftyBuyersOneItemOneWinner() throws Exception {
        String sku = newSku();
        setStock(http, sku, 1);

        List<Integer> statuses = Parallel.run(50, () -> reserve(sku, 1));

        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
        assertAvailable(http, sku, 0);
        assertThat(reserved(sku)).isEqualTo(1);
    }

    /** Nobody may be turned away while items are left. This is where some correct-looking solutions fail. */
    @Test
    void fiftyBuyersThirtyItemsThirtyWinners() throws Exception {
        String sku = newSku();
        setStock(http, sku, 30);

        List<Integer> statuses = Parallel.run(50, () -> reserve(sku, 1));

        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses).filteredOn(status -> status == 201).hasSize(30);
        assertAvailable(http, sku, 0);
        assertThat(reserved(sku)).isEqualTo(30);
    }

    private int reserve(String sku, int quantity) {
        return http.post().uri("/api/stock/{sku}/reservations", sku).body(Map.of("quantity", quantity)).exchange()
                .returnResult().getStatus().value();
    }

    private int reserved(String sku) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM reservations WHERE sku = ?",
                Integer.class, sku);
    }
}
