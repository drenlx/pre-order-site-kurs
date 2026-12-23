package ru.forma.preorder.security;

import ru.forma.preorder.model.enums.Role;

public record AuthPrincipal(Long id, String email, String name, Role role) {}
