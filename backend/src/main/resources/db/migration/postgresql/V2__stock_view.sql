CREATE OR REPLACE VIEW v_product_size_stock AS
SELECT
    ps.id AS size_id,
    p.id AS product_id,
    p.name AS product_name,
    c.name AS category_name,
    ps.size_label,
    p.price,
    p.status,
    ps.stock_limit,
    COALESCE(SUM(CASE WHEN pr.status IN ('NEW', 'CONFIRMED', 'READY') THEN pr.quantity ELSE 0 END), 0) AS reserved_quantity,
    COALESCE(SUM(CASE WHEN pr.status = 'COMPLETED' THEN pr.quantity ELSE 0 END), 0) AS completed_quantity,
    CASE
        WHEN ps.stock_limit - COALESCE(SUM(CASE WHEN pr.status <> 'CANCELLED' THEN pr.quantity ELSE 0 END), 0) > 0
            THEN ps.stock_limit - COALESCE(SUM(CASE WHEN pr.status <> 'CANCELLED' THEN pr.quantity ELSE 0 END), 0)
        ELSE 0
    END AS available_quantity
FROM product_sizes ps
JOIN products p ON p.id = ps.product_id
JOIN categories c ON c.id = p.category_id
LEFT JOIN preorders pr
    ON pr.product_id = ps.product_id
   AND UPPER(pr.size_label) = UPPER(ps.size_label)
GROUP BY ps.id, p.id, p.name, c.name, ps.size_label, p.price, p.status, ps.stock_limit;

CREATE OR REPLACE VIEW v_product_stock AS
SELECT
    product_id,
    product_name,
    category_name,
    price,
    status,
    SUM(stock_limit) AS stock_limit,
    SUM(reserved_quantity) AS reserved_quantity,
    SUM(completed_quantity) AS completed_quantity,
    SUM(available_quantity) AS available_quantity
FROM v_product_size_stock
GROUP BY product_id, product_name, category_name, price, status;
