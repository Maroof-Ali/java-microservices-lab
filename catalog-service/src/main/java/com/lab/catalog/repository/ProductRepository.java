package com.lab.catalog.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.lab.catalog.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /** "Containing" also escapes % and _, so they are searched as ordinary characters. */
    Page<Product> findByNameContainingIgnoreCase(String text, Pageable pageable);
}
