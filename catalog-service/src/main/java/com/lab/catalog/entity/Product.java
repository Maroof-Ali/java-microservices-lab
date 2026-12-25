package com.lab.catalog.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private String sku;

    private String name;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String description;

    private BigDecimal priceAmount;

    @JdbcTypeCode(SqlTypes.CHAR)
    private String priceCurrency;

    /** Only for Hibernate. */
    protected Product() {
    }

    public Product(String sku, String name, String description, BigDecimal priceAmount, String priceCurrency) {
        this.sku = sku;
        update(name, description, priceAmount, priceCurrency);
    }

    /** Replaces everything except the SKU, which never changes. */
    public void update(String name, String description, BigDecimal priceAmount, String priceCurrency) {
        this.name = name;
        this.description = description;
        this.priceAmount = priceAmount;
        this.priceCurrency = priceCurrency;
    }

    public Long getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPriceAmount() {
        return priceAmount;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }
}
