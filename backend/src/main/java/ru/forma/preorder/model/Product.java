package ru.forma.preorder.model;

import ru.forma.preorder.model.enums.ProductStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record Product(
        Long id,
        Long categoryId,
        String categoryName,
        String name,
        String description,
        BigDecimal price,
        String size,
        String color,
        Integer stockLimit,
        LocalDate preorderStartDate,
        LocalDate preorderEndDate,
        LocalDate arrivalDate,
        ProductStatus status,
        String imageUrl,
        LocalDateTime createdAt
) {}
