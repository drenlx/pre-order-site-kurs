package ru.forma.preorder.model;

import ru.forma.preorder.model.enums.PreorderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Preorder(
        Long id,
        Long userId,
        String userName,
        String userEmail,
        Long productId,
        String productName,
        String productImage,
        BigDecimal unitPrice,
        String sizeLabel,
        int quantity,
        PreorderStatus status,
        String comment,
        String promoCode,
        BigDecimal discountAmount,
        BigDecimal finalPrice,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
