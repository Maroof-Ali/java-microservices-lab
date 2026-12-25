package com.lab.catalog;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Request bodies for the tests. Each test uses its own SKUs, so tests never share rows. */
final class Products {

    private Products() {
    }

    static String newSku() {
        return "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    static Map<String, Object> valid(String sku) {
        return named(sku, "Mechanical keyboard");
    }

    static Map<String, Object> named(String sku, String name) {
        Map<String, Object> body = new HashMap<>();
        body.put("sku", sku);
        body.put("name", name);
        body.put("description", "Brown switches");
        body.put("price", Map.of("amount", "89.90", "currency", "EUR"));
        return body;
    }
}
