# ФОРМА v3 — веб-система предзаказа одежды (чистая Java 17 без Spring Boot + поразмерный учёт + SQL-промокоды)

Версия 3 объединяет расширенный функционал интернет-магазина с лёгкой архитектурой **на чистой Java 17 без Spring Boot**:
- **Отдельные счётчики остатков для каждого размера** (`product_sizes`, `v_product_size_stock`, `sp_replenish_size`) и пополнение размеров через админ-панель и SQL/phpMyAdmin.
- **Отдельные HTML-страницы категорий** (`category-top.html`, `category-bottom.html`, `category-accessories.html`) и **двойной фильтр** (категория + размер в наличии) на главной странице.
- **Система промокодов в SQL** (`promo_codes`, `v_promo_codes_stats`, поля `promo_code`, `discount_amount`, `final_price` в `preorders`): процентные и фиксированные скидки, минимальная сумма заказа, лимит использований, срок действия, применение в корзине и управление на вкладке «Промокоды» в админ-панели или через phpMyAdmin.
- **Сервер без Spring Boot:** встроенный в JDK `com.sun.net.httpserver.HttpServer`, прямой JDBC (`PreparedStatement`), HikariCP, Flyway, Jackson, jBCrypt и JJWT.

## Быстрый запуск (XAMPP MySQL/MariaDB + phpMyAdmin)

1. Включите **MySQL** и **Apache** в панели XAMPP.
2. Запустите `v3/Запуск.command` двойным кликом либо из терминала:

```bash
cd v3/backend
./mvnw package
java -jar target/preorder-v3-1.0.0.jar
```

После запуска:
- **Сайт:** http://localhost:8080
- **phpMyAdmin (БД `forma_v3`):** http://localhost/phpmyadmin/index.php?route=/database/structure&db=forma_v3

## Демо-промокоды (в таблице `promo_codes`)

- `FORMA10` — скидка **10%** без минимальной суммы (лимит 100)
- `DROP20` — скидка **20%** при заказе от **7 000 ₽** (лимит 50)
- `WELCOME500` — фиксированная скидка **500 ₽** от **2 500 ₽** (лимит 100)

## Профили БД и автотесты

```bash
# Автономный запуск без XAMPP (H2)
java -jar target/preorder-v3-1.0.0.jar --profile=h2

# 14 интеграционных тестов (JUnit 5 + java.net.http.HttpClient)
cd v3/backend && ./mvnw test
```

## Демо-аккаунты

- **Администратор:** `admin@forma.store` / `admin12345`
- **Клиент:** `client@forma.store` / `client12345`
