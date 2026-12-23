CREATE TABLE users (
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

CREATE TABLE categories (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    PRIMARY KEY (id),
    CONSTRAINT ux_categories_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE products (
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
    CONSTRAINT fk_products_category FOREIGN KEY (category_id)
        REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT ck_products_price CHECK (price >= 0),
    CONSTRAINT ck_products_stock CHECK (stock_limit >= 0),
    CONSTRAINT ck_products_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SOLD_OUT', 'COMING_SOON')),
    CONSTRAINT ck_products_preorder_dates CHECK (
        preorder_end_date IS NULL OR preorder_start_date IS NULL
        OR preorder_end_date >= preorder_start_date
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product_sizes (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    product_id  BIGINT      NOT NULL,
    size_label  VARCHAR(20) NOT NULL,
    stock_limit INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_product_sizes_product FOREIGN KEY (product_id)
        REFERENCES products (id) ON DELETE CASCADE,
    CONSTRAINT ux_product_sizes_label UNIQUE (product_id, size_label),
    CONSTRAINT ck_product_sizes_stock CHECK (stock_limit >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE preorders (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    product_id BIGINT      NOT NULL,
    size_label VARCHAR(20) NOT NULL DEFAULT 'ONE SIZE',
    quantity   INT         NOT NULL,
    status     VARCHAR(20) NOT NULL DEFAULT 'NEW',
    comment    VARCHAR(500),
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_preorders_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_preorders_product FOREIGN KEY (product_id)
        REFERENCES products (id) ON DELETE RESTRICT,
    CONSTRAINT ck_preorders_quantity CHECK (quantity > 0),
    CONSTRAINT ck_preorders_status CHECK (status IN ('NEW', 'CONFIRMED', 'READY', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_products_category_id ON products (category_id);
CREATE INDEX idx_products_status ON products (status);
CREATE INDEX idx_product_sizes_product_id ON product_sizes (product_id);
CREATE INDEX idx_product_sizes_label ON product_sizes (size_label);
CREATE INDEX idx_preorders_user_id ON preorders (user_id);
CREATE INDEX idx_preorders_product_size ON preorders (product_id, size_label);
CREATE INDEX idx_preorders_status ON preorders (status);
CREATE INDEX idx_preorders_created_at ON preorders (created_at);
