-- ============================================================================
-- Полная SQL-схема базы данных ФОРМА v3 (MySQL / MariaDB / phpMyAdmin)
-- Чистая Java 17 + JDBC + Поразмерный учёт + Система промокодов в SQL
-- ============================================================================
CREATE DATABASE IF NOT EXISTS forma_v3 CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE forma_v3;

CREATE TABLE IF NOT EXISTS users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'CLIENT',
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT ux_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('CLIENT', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS categories (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    PRIMARY KEY (id),
    CONSTRAINT ux_categories_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS products (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    category_id         BIGINT        NOT NULL,
    name                VARCHAR(200)  NOT NULL,
    description         TEXT,
    price               DECIMAL(12,2) NOT NULL,
    size                VARCHAR(50),
    color               VARCHAR(50),
    stock_limit         INT           NOT NULL DEFAULT 0,
    preorder_start_date DATE,
    preorder_end_date   DATE,
    arrival_date        DATE,
    status              VARCHAR(20)   NOT NULL DEFAULT 'COMING_SOON',
    image_url           VARCHAR(500),
    created_at          TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS product_sizes (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    product_id  BIGINT      NOT NULL,
    size_label  VARCHAR(20) NOT NULL,
    stock_limit INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_product_sizes_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
    CONSTRAINT ux_product_sizes_label UNIQUE (product_id, size_label)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS promo_codes (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    code             VARCHAR(50)   NOT NULL,
    discount_type    VARCHAR(20)   NOT NULL DEFAULT 'PERCENT',
    discount_value   DECIMAL(12,2) NOT NULL,
    min_order_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    max_uses         INT           NOT NULL DEFAULT 100,
    used_count       INT           NOT NULL DEFAULT 0,
    expires_at       DATE          NULL,
    active           BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT ux_promo_codes_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS preorders (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    user_id         BIGINT        NOT NULL,
    product_id      BIGINT        NOT NULL,
    size_label      VARCHAR(20)   NOT NULL DEFAULT 'ONE SIZE',
    quantity        INT           NOT NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'NEW',
    comment         VARCHAR(500),
    promo_code      VARCHAR(50)   NULL,
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    final_price     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_preorders_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_preorders_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Примеры управления через phpMyAdmin:
-- 1) Пополнение размера M у товара #1 на +10 шт:
--    CALL sp_replenish_size(1, 'M', 10);
-- 2) Добавление нового промокода на скидку 15%:
--    INSERT INTO promo_codes (code, discount_type, discount_value, min_order_amount, max_uses, expires_at, active)
--    VALUES ('SPRING15', 'PERCENT', 15.00, 5000.00, 50, '2027-06-01', TRUE);
-- 3) Просмотр статистики промокодов:
--    SELECT * FROM v_promo_codes_stats;
