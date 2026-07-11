package com.playground.commerce.service.product;

import com.playground.commerce.common.dto.PageResponse;
import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.product.CreateProductRequest;
import com.playground.commerce.dto.product.ProductResponse;
import com.playground.commerce.dto.product.ProductSearchCriteria;
import com.playground.commerce.dto.product.UpdateProductRequest;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.mapper.product.ProductMapper;
import com.playground.commerce.repository.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The product catalogue.
 *
 * <h2>Domain: Product</h2>
 * Reads are public; writes require {@code ADMIN}. This service owns the catalogue's <em>shape</em>
 * (name, price, category, active flag) while {@link InventoryService} owns its <em>quantities</em>.
 * Splitting them keeps admin CRUD out of the transactional path that checkout and payment share.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listActive(Pageable pageable) {
        return PageResponse.from(productRepository.findByActiveTrue(pageable), productMapper::toResponse);
    }

    /** Retrieves any product, active or not — a deactivated product must still resolve for existing orders. */
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return productMapper.toResponse(requireProduct(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(ProductSearchCriteria criteria, Pageable pageable) {
        // Caught here rather than in the repository: an inverted range is a client mistake that
        // would otherwise silently return an empty page and look like "no results".
        if (criteria.hasInvertedPriceRange()) {
            throw new BusinessRuleException(
                    "INVALID_PRICE_RANGE", "minPrice must not be greater than maxPrice");
        }

        return PageResponse.from(
                productRepository.search(
                        criteria.keyword(),
                        criteria.category(),
                        criteria.minPrice(),
                        criteria.maxPrice(),
                        criteria.activeOnly(),
                        pageable),
                productMapper::toResponse);
    }

    /** @throws ConflictException if the SKU is already taken */
    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        String sku = request.sku().trim();
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU_ALREADY_EXISTS", "A product with SKU '%s' already exists".formatted(sku));
        }

        Product saved = productRepository.save(productMapper.toEntity(request));
        log.info("Created product id={} sku={}", saved.getId(), saved.getSku());
        return productMapper.toResponse(saved);
    }

    /**
     * Replaces a product's mutable fields.
     *
     * <p>Two rules protect state that other domains already depend on:
     * <ul>
     *   <li>Stock may not drop below {@code reservedQuantity} — those units are promised to
     *       pending orders, and honouring the update would drive availability negative.</li>
     *   <li>A product with live reservations may not be deactivated, or checkout would hold
     *       stock for something no one can buy.</li>
     * </ul>
     *
     * <p>Changing the price is allowed and deliberately does <em>not</em> re-price existing carts,
     * because {@code CartItem} snapshots the price it was added at.
     *
     * @throws ConflictException when the update would violate an existing reservation
     */
    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request) {
        Product product = requireProduct(id);

        if (request.stockQuantity() < product.getReservedQuantity()) {
            throw new ConflictException(
                    "STOCK_BELOW_RESERVED",
                    "Cannot set stock to %d: %d units are reserved by pending orders"
                            .formatted(request.stockQuantity(), product.getReservedQuantity()));
        }

        if (!request.active() && product.getReservedQuantity() > 0) {
            throw new ConflictException(
                    "PRODUCT_HAS_RESERVATIONS",
                    "Cannot deactivate a product with %d reserved units".formatted(product.getReservedQuantity()));
        }

        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setCategory(request.category().trim());
        product.setPrice(MoneyUtils.normalize(request.price()));
        product.setStockQuantity(request.stockQuantity());
        product.setActive(request.active());

        log.info("Updated product id={} sku={}", product.getId(), product.getSku());
        return productMapper.toResponse(product);
    }

    /**
     * Soft-deletes a product by deactivating it.
     *
     * <p>A hard delete would orphan the {@code OrderItem} rows that reference it, destroying
     * purchase history. Deactivation removes it from the catalogue while keeping it resolvable.
     *
     * @throws ConflictException if pending orders still hold reservations against it
     */
    @Transactional
    public void delete(Long id) {
        Product product = requireProduct(id);

        if (product.getReservedQuantity() > 0) {
            throw new ConflictException(
                    "PRODUCT_HAS_RESERVATIONS",
                    "Cannot delete a product with %d reserved units".formatted(product.getReservedQuantity()));
        }

        product.setActive(false);
        log.info("Deactivated product id={} sku={}", product.getId(), product.getSku());
    }

    /** Shared lookup, so every "product not found" in this domain reports the same error code. */
    private Product requireProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
    }
}
