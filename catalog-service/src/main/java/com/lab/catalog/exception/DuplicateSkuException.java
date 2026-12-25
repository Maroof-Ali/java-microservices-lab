package com.lab.catalog.exception;

public class DuplicateSkuException extends RuntimeException {

    public DuplicateSkuException(String sku, Throwable cause) {
        super("SKU " + sku + " already exists", cause);
    }
}
