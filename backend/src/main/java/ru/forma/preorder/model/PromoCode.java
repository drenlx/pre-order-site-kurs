package ru.forma.preorder.model;

import ru.forma.preorder.model.enums.DiscountType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PromoCode(
        Long id,
        String code,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal minOrderAmount,
        int maxUses,
        int usedCount,
        LocalDate expiresAt,
        boolean active,
        LocalDateTime createdAt
) {}
