package ru.forma.preorder.model.enums;

public enum ProductStatus {
    ACTIVE("Активен"),
    INACTIVE("Неактивен"),
    SOLD_OUT("Распродан"),
    COMING_SOON("Скоро в продаже");

    private final String label;
    ProductStatus(String label) { this.label = label; }
    public String getLabel() { return label; }
}
