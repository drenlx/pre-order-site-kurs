package ru.forma.preorder.repository;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.model.ProductSize;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ProductSizeRepository {
    private final DatabaseManager db;

    public ProductSizeRepository(DatabaseManager db) {
        this.db = db;
    }

    public long count() {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM product_sizes");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<ProductSize> findByProductId(Long productId) {
        String sql = "SELECT id, product_id, size_label, stock_limit FROM product_sizes WHERE product_id = ? ORDER BY id ASC";
        List<ProductSize> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Map<Long, List<ProductSize>> findAllGroupedByProductId() {
        String sql = "SELECT id, product_id, size_label, stock_limit FROM product_sizes ORDER BY product_id ASC, id ASC";
        Map<Long, List<ProductSize>> map = new LinkedHashMap<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ProductSize psRow = map(rs);
                map.computeIfAbsent(psRow.productId(), k -> new ArrayList<>()).add(psRow);
            }
            return map;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<ProductSize> findByProductIdAndSizeLabelIgnoreCase(Long productId, String sizeLabel) {
        String sql = "SELECT id, product_id, size_label, stock_limit FROM product_sizes WHERE product_id = ? AND UPPER(size_label) = UPPER(?)";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, productId);
            ps.setString(2, sizeLabel);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public ProductSize insert(Long productId, String sizeLabel, int stockLimit) {
        String sql = "INSERT INTO product_sizes (product_id, size_label, stock_limit) VALUES (?, ?, ?)";
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, productId);
            ps.setString(2, sizeLabel);
            ps.setInt(3, stockLimit);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 0L;
                return new ProductSize(id, productId, sizeLabel, stockLimit);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void updateStockLimit(Long id, int stockLimit) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE product_sizes SET stock_limit = ? WHERE id = ?")) {
            ps.setInt(1, Math.max(0, stockLimit));
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteByProductId(Long productId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM product_sizes WHERE product_id = ?")) {
            ps.setLong(1, productId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void syncProductSummary(Long productId) {
        List<ProductSize> rows = findByProductId(productId);
        int total = rows.stream().mapToInt(ProductSize::stockLimit).sum();
        String labels = String.join(", ", rows.stream().map(ProductSize::sizeLabel).toList());
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE products SET stock_limit = ?, size = ? WHERE id = ?")) {
            ps.setInt(1, total);
            ps.setString(2, labels.isEmpty() ? "ONE SIZE" : labels);
            ps.setLong(3, productId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private ProductSize map(ResultSet rs) throws SQLException {
        return new ProductSize(
                rs.getLong("id"),
                rs.getLong("product_id"),
                rs.getString("size_label"),
                rs.getInt("stock_limit")
        );
    }
}
