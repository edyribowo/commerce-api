package com.playground.commerce.mapper.product;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.product.CreateProductRequest;
import com.playground.commerce.dto.product.ProductResponse;
import com.playground.commerce.entity.product.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    public ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                MoneyUtils.normalize(product.getPrice()),
                product.getAvailableQuantity(),
                product.getAvailableQuantity() > 0,
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }

    /** A newly created product starts with nothing reserved and is active by default. */
    public Product toEntity(CreateProductRequest request) {
        return Product.builder()
                .sku(request.sku().trim().toUpperCase())
                .name(request.name().trim())
                .description(request.description())
                .category(request.category().trim())
                .price(MoneyUtils.normalize(request.price()))
                .stockQuantity(request.stockQuantity())
                .reservedQuantity(0)
                .active(true)
                .build();
    }
}
