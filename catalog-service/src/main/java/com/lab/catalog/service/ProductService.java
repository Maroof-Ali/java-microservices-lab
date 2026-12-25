package com.lab.catalog.service;

import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lab.catalog.dto.CreateProductRequest;
import com.lab.catalog.dto.PageResponse;
import com.lab.catalog.dto.ProductResponse;
import com.lab.catalog.dto.UpdateProductRequest;
import com.lab.catalog.entity.Product;
import com.lab.catalog.exception.DuplicateSkuException;
import com.lab.catalog.exception.ProductNotFoundException;
import com.lab.catalog.repository.ProductRepository;

@Service
public class ProductService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    /**
     * Does not ask "does this SKU exist?" first, because another request can insert it right after the answer.
     * The unique constraint decides the winner. With IDENTITY ids, save() already sends the INSERT at once.
     * The flush keeps the error inside this try block even if the id strategy changes later.
     */
    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        Product product = new Product(request.sku(), request.name(), request.description(),
                request.price().amount(), request.price().currency());
        try {
            return ProductResponse.from(products.saveAndFlush(product));
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicate(exception)) {
                throw new DuplicateSkuException(request.sku(), exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public ProductResponse get(long id) {
        return ProductResponse.from(find(id));
    }

    /**
     * There is no save() call: Hibernate writes changes to a loaded entity when the transaction ends.
     * If two people edit the same product, the last one wins without a warning. Phase 2 fixes that.
     */
    @Transactional
    public ProductResponse update(long id, UpdateProductRequest request) {
        Product product = find(id);
        product.update(request.name(), request.description(), request.price().amount(), request.price().currency());
        return ProductResponse.from(product);
    }

    /** Sorts by id after name. Without it, products with the same name could repeat or vanish between pages. */
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(String text, int page, int size) {
        PageRequest request = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), Sort.by("name", "id"));
        return PageResponse.from(products.findByNameContainingIgnoreCase(text, request).map(ProductResponse::from));
    }

    /** Other rules, such as a CHECK, also arrive as DataIntegrityViolationException. Those are not a 409. */
    private static boolean isDuplicate(DataIntegrityViolationException exception) {
        return exception.getCause() instanceof ConstraintViolationException violation
                && violation.getKind() == ConstraintKind.UNIQUE;
    }

    private Product find(long id) {
        return products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }
}
