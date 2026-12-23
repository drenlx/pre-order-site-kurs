package ru.forma.preorder.model;

import ru.forma.preorder.model.enums.Role;
import java.time.LocalDateTime;

public record User(Long id, String name, String email, String passwordHash, Role role, LocalDateTime createdAt) {}
