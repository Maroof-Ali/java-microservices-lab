package com.lab.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

@CatalogTest
class Task1SchemaTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayCreatedTheProductsTable() {
        List<Map<String, Object>> applied = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 AND version = '1'");
        assertThat(applied).as("a migration with version 1").hasSize(1);
        assertThat(columnType("sku")).startsWith("varchar");
        assertThat(columnType("name")).startsWith("varchar");
    }

    @Test
    void moneyIsStoredExactly() {
        assertThat(columnType("price_amount")).isEqualTo("decimal(19,4)");
        assertThat(columnType("price_currency")).isIn("char(3)", "varchar(3)");
    }

    @Test
    void theDatabaseItselfRejectsADuplicateSku() {
        String sku = Products.newSku();
        insert(sku, "10.00");
        assertThatThrownBy(() -> insert(sku, "10.00")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void theDatabaseItselfRejectsANegativePrice() {
        insert(Products.newSku(), "0.00");
        assertThatThrownBy(() -> insert(Products.newSku(), "-0.01")).isInstanceOf(DataAccessException.class);
    }

    private void insert(String sku, String amount) {
        jdbc.update("INSERT INTO products (sku, name, price_amount, price_currency) VALUES (?, 'Test', ?, 'EUR')",
                sku, amount);
    }

    private String columnType(String column) {
        List<String> types = jdbc.queryForList("""
                SELECT LOWER(column_type) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'products' AND column_name = ?
                """, String.class, column);
        assertThat(types).as("column products.%s", column).hasSize(1);
        return types.getFirst();
    }
}
