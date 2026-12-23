package ru.forma.preorder.model.enums;

public enum Role {
    CLIENT("Клиент"),
    ADMIN("Администратор");

    private final String label;
    Role(String label) { this.label = label; }
    public String getLabel() { return label; }
}
