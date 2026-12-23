package ru.forma.preorder.model.enums;

public enum DiscountType {
    PERCENT("Процент"),
    FIXED("Фиксированная сумма");

    private final String label;
    DiscountType(String label) { this.label = label; }
    public String getLabel() { return label; }
}
