CREATE TABLE promo_codes (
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
    CONSTRAINT ux_promo_codes_code UNIQUE (code),
    CONSTRAINT ck_promo_discount_type CHECK (discount_type IN ('PERCENT', 'FIXED')),
    CONSTRAINT ck_promo_discount_value CHECK (discount_value > 0),
    CONSTRAINT ck_promo_min_order CHECK (min_order_amount >= 0),
    CONSTRAINT ck_promo_max_uses CHECK (max_uses > 0),
    CONSTRAINT ck_promo_used_count CHECK (used_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_promo_codes_active ON promo_codes (active);

ALTER TABLE preorders
    ADD COLUMN promo_code VARCHAR(50) NULL AFTER comment,
    ADD COLUMN discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 AFTER promo_code,
    ADD COLUMN final_price DECIMAL(12,2) NOT NULL DEFAULT 0.00 AFTER discount_amount;

CREATE INDEX idx_preorders_promo_code ON preorders (promo_code);

CREATE OR REPLACE VIEW v_user_preorders AS
SELECT
    pr.id AS preorder_id,
    u.name AS user_name,
    u.email AS user_email,
    p.name AS product_name,
    pr.size_label,
    pr.quantity,
    (p.price * pr.quantity) AS base_price,
    pr.promo_code,
    pr.discount_amount,
    CASE
        WHEN pr.final_price > 0 THEN pr.final_price
        ELSE GREATEST(0, (p.price * pr.quantity) - pr.discount_amount)
    END AS total_price,
    pr.status,
    pr.comment,
    pr.created_at,
    c.name AS category_name,
    p.price AS unit_price,
    u.id AS user_id,
    p.id AS product_id
FROM preorders pr
JOIN users u ON u.id = pr.user_id
JOIN products p ON p.id = pr.product_id
JOIN categories c ON c.id = p.category_id;

CREATE OR REPLACE VIEW v_promo_codes_stats AS
SELECT
    pc.id AS promo_id,
    pc.code,
    pc.discount_type,
    pc.discount_value,
    pc.min_order_amount,
    pc.used_count,
    pc.max_uses,
    GREATEST(0, pc.max_uses - pc.used_count) AS remaining_uses,
    pc.active,
    pc.expires_at,
    COUNT(pr.id) AS orders_count,
    COALESCE(SUM(CASE WHEN pr.status <> 'CANCELLED' THEN pr.discount_amount ELSE 0 END), 0.00) AS total_discount_given
FROM promo_codes pc
LEFT JOIN preorders pr ON UPPER(pr.promo_code) = UPPER(pc.code)
GROUP BY pc.id, pc.code, pc.discount_type, pc.discount_value, pc.min_order_amount,
         pc.used_count, pc.max_uses, pc.active, pc.expires_at;
