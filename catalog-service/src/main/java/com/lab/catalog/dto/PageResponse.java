package com.lab.catalog.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/** Our own page format. Returning Spring's Page would tie the API to a Spring class. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
