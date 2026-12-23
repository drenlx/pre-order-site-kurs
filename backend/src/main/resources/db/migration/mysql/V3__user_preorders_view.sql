CREATE OR REPLACE VIEW v_user_preorders AS
SELECT
    pr.id AS preorder_id,
    u.name AS user_name,
    u.email AS user_email,
    p.name AS product_name,
    pr.size_label,
    pr.quantity,
    (p.price * pr.quantity) AS total_price,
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
