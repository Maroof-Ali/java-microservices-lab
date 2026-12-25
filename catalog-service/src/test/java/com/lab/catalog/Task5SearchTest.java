package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@CatalogTest
class Task5SearchTest {

    @Autowired
    RestTestClient http;

    @Test
    void pagesDoNotRepeatOrSkipProducts() {
        // All names are equal, so sorting by name alone does not give a fixed order.
        String name = "Mug " + Products.newSku();
        List<String> created = IntStream.range(0, 7).mapToObj(i -> create(name)).toList();

        List<String> seen = IntStream.range(0, 3).boxed()
                .flatMap(page -> skus(name, page, 3).stream()).toList();

        assertThat(seen).containsExactlyInAnyOrderElementsOf(created);
        http.get().uri("/api/products?q={q}&page=2&size=3", name).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.items.length()").isEqualTo(1)
                .jsonPath("$.page").isEqualTo(2)
                .jsonPath("$.size").isEqualTo(3)
                .jsonPath("$.totalItems").isEqualTo(7)
                .jsonPath("$.totalPages").isEqualTo(3);
    }

    @Test
    void searchMatchesPartOfTheNameInAnyCase() {
        String sku = create("Espresso MACHINE " + Products.newSku());
        assertThat(skus("machine", 0, 100)).contains(sku);
    }

    @Test
    void percentAndUnderscoreAreOrdinaryCharacters() {
        String tag = Products.newSku();
        String cotton = create(tag + " 100% cotton");
        create(tag + " 100 cotton");
        assertThat(skus(tag + " 100%", 0, 20)).containsExactly(cotton);
        assertThat(skus(tag.replace('-', '_'), 0, 20)).isEmpty();
    }

    @Test
    void defaultsApplyAndHugePagesAreCapped() {
        http.get().uri("/api/products").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page").isEqualTo(0)
                .jsonPath("$.size").isEqualTo(20);
        http.get().uri("/api/products?size=100000").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.size").isEqualTo(100);
    }

    private String create(String name) {
        String sku = Products.newSku();
        http.post().uri("/api/products").body(Products.named(sku, name)).exchange()
                .expectStatus().isCreated();
        return sku;
    }

    @SuppressWarnings("unchecked")
    private List<String> skus(String q, int page, int size) {
        List<String> skus = new ArrayList<>();
        http.get().uri("/api/products?q={q}&page={page}&size={size}", q, page, size).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.items[*].sku").value(List.class, found -> skus.addAll(found));
        return skus;
    }
}
