package com.lab.catalog.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lab.catalog.entity.Product;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductResponse(Long id, String sku, String name, String description, Price price) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getDescription(),
                new Price(product.getPriceAmount(), product.getPriceCurrency()));
    }
}
