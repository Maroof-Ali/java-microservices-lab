CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sku VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    description TEXT NULL,
    price_amount DECIMAL(19, 4) NOT NULL,
    price_currency CHAR(3) NOT NULL,
    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT uk_products_sku UNIQUE (sku),
    CONSTRAINT chk_products_sku_not_empty
        CHECK (CHAR_LENGTH(TRIM(sku)) > 0),
    CONSTRAINT chk_products_name_not_empty
        CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    CONSTRAINT chk_products_price_positive
        CHECK (price_amount >= 0),
    CONSTRAINT chk_products_currency_not_empty
        CHECK (CHAR_LENGTH(TRIM(price_currency)) = 3)
);