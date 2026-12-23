package ru.forma.preorder.service;

import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.User;
import ru.forma.preorder.model.enums.Role;
import ru.forma.preorder.repository.UserRepository;
import ru.forma.preorder.security.JwtService;
import ru.forma.preorder.security.PasswordService;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public class AuthService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordService passwordService, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.jwtService = jwtService;
    }

    public Dtos.AuthResponse register(Dtos.RegisterRequest request) {
        if (request == null) throw ApiException.badRequest("Тело запроса не заполнено");
        Map<String, String> errors = new LinkedHashMap<>();
        String name = request.name() == null ? "" : request.name().trim();
        String email = request.email() == null ? "" : request.email().trim().toLowerCase();
        String password = request.password() == null ? "" : request.password();

        if (name.length() < 2 || name.length() > 120) {
            errors.put("name", "Имя должно содержать от 2 до 120 символов");
        }
        if (email.isBlank() || !EMAIL_PATTERN.matcher(email).matches()) {
            errors.put("email", "Введите корректный адрес электронной почты");
        }
        if (password.length() < 8 || password.length() > 100) {
            errors.put("password", "Пароль должен содержать от 8 до 100 символов");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation("Ошибка валидации данных регистрации", errors);
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Пользователь с таким email уже зарегистрирован");
        }

        User user = userRepository.insert(name, email, passwordService.hash(password), Role.CLIENT);
        String token = jwtService.generateToken(user);
        return new Dtos.AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), Dtos.UserResponse.from(user));
    }

    public Dtos.AuthResponse login(Dtos.LoginRequest request) {
        if (request == null) throw ApiException.badRequest("Тело запроса не заполнено");
        String email = request.email() == null ? "" : request.email().trim().toLowerCase();
        String password = request.password() == null ? "" : request.password();
        if (email.isBlank() || password.isBlank()) {
            throw ApiException.badRequest("Введите email и пароль");
        }

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.unauthorized("Неверный email или пароль"));
        if (!passwordService.matches(password, user.passwordHash())) {
            throw ApiException.unauthorized("Неверный email или пароль");
        }

        String token = jwtService.generateToken(user);
        return new Dtos.AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), Dtos.UserResponse.from(user));
    }

    public Dtos.UserResponse currentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Пользователь не найден"));
        return Dtos.UserResponse.from(user);
    }
}
