package com.playground.commerce.controller.product;

import com.playground.commerce.common.dto.PageResponse;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.product.CreateProductRequest;
import com.playground.commerce.dto.product.ProductResponse;
import com.playground.commerce.dto.product.ProductSearchCriteria;
import com.playground.commerce.dto.product.UpdateProductRequest;
import com.playground.commerce.entity.user.Role;
import com.playground.commerce.service.product.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The product catalogue.
 *
 * <p>Reads are public; writes require {@link Role#ADMIN}. The requirement is declared per handler
 * with {@link RequireAuth}, so renaming a route cannot accidentally unprotect it.
 */
@Tag(name = "Product", description = "Browse the catalogue; admins may manage it")
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @Operation(summary = "List active products", description = "Paged. Inactive products are excluded.")
    @SecurityRequirements
    @GetMapping
    public ResponseEntity<PageResponse<ProductResponse>> list(
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC)
                    Pageable pageable) {
        return ResponseEntity.ok(productService.listActive(pageable));
    }

    /**
     * Mapped before {@code /{id}} in source order, but Spring resolves the literal {@code /search}
     * ahead of the {@code {id}} template regardless, so {@code GET /api/products/search} is never
     * mistaken for a lookup of a product whose id is "search".
     */
    @Operation(
            summary = "Search the catalogue",
            description = "All filters are optional. Keyword matches name, description, or SKU, case-insensitively.")
    @SecurityRequirements
    @GetMapping("/search")
    public ResponseEntity<PageResponse<ProductResponse>> search(
            @ParameterObject @Valid ProductSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC)
                    Pageable pageable) {
        return ResponseEntity.ok(productService.search(criteria, pageable));
    }

    /** Resolves inactive products too, so an order's historical line items stay dereferenceable. */
    @Operation(summary = "Fetch one product by id")
    @SecurityRequirements
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(productService.getById(id));
    }

    @Operation(summary = "Create a product", description = "Requires the ADMIN role. Fails with 409 on a duplicate SKU.")
    @RequireAuth(Role.ADMIN)
    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.create(request));
    }

    @Operation(
            summary = "Replace a product",
            description = "Requires ADMIN. Fails with 409 if the new stock is below the units already "
                    + "reserved by pending orders.")
    @RequireAuth(Role.ADMIN)
    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> update(
            @PathVariable Long id, @Valid @RequestBody UpdateProductRequest request) {
        return ResponseEntity.ok(productService.update(id, request));
    }

    /**
     * {@code 204 No Content}. This is a soft delete — the product is deactivated, not removed, so
     * that existing order line items keep resolving.
     */
    @Operation(
            summary = "Deactivate a product",
            description = "Requires ADMIN. Soft delete: the product is deactivated so purchase history survives. "
                    + "Fails with 409 if pending orders hold reservations against it.")
    @RequireAuth(Role.ADMIN)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        productService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
