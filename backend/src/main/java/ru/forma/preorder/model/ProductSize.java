package ru.forma.preorder.model;

public record ProductSize(
        Long id,
        Long productId,
        String sizeLabel,
        int stockLimit
) {}
