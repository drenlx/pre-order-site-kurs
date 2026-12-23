package ru.forma.preorder.model.enums;

import java.util.EnumSet;
import java.util.Set;

public enum PreorderStatus {
    NEW("Новый"),
    CONFIRMED("Подтверждён"),
    READY("Готов к выдаче"),
    COMPLETED("Завершён"),
    CANCELLED("Отменён");

    private final String label;
    PreorderStatus(String label) { this.label = label; }
    public String getLabel() { return label; }

    public Set<PreorderStatus> allowedTransitions() {
        return switch (this) {
            case NEW -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(READY, CANCELLED);
            case READY -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(PreorderStatus.class);
        };
    }

    public boolean canTransitionTo(PreorderStatus target) {
        return target != null && allowedTransitions().contains(target);
    }
}
