DELIMITER $$

CREATE PROCEDURE sp_replenish_size(
    IN p_product_id BIGINT,
    IN p_size_label VARCHAR(20),
    IN p_amount INT
)
BEGIN
    DECLARE v_clean_size VARCHAR(20);
    SET v_clean_size = UPPER(TRIM(p_size_label));

    INSERT INTO product_sizes (product_id, size_label, stock_limit)
    VALUES (p_product_id, v_clean_size, GREATEST(0, p_amount))
    ON DUPLICATE KEY UPDATE
        stock_limit = GREATEST(0, stock_limit + p_amount);

    UPDATE products
    SET stock_limit = (
        SELECT COALESCE(SUM(stock_limit), 0)
        FROM product_sizes
        WHERE product_id = p_product_id
    )
    WHERE id = p_product_id;
END$$

DELIMITER ;
