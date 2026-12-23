package ru.forma.preorder.repository;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.model.Product;
import ru.forma.preorder.model.enums.ProductStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ProductRepository {
    private static final String SELECT_BASE = """
            SELECT p.id, p.category_id, c.name AS category_name, p.name, p.description,
                   p.price, p.size, p.color, p.stock_limit,
                   p.preorder_start_date, p.preorder_end_date, p.arrival_date,
                   p.status, p.image_url, p.created_at
            FROM products p
            JOIN categories c ON c.id = p.category_id
            """;

    private final DatabaseManager db;

    public ProductRepository(DatabaseManager db) {
        this.db = db;
    }

    public long count() {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM products");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<Product> findAllOrderByIdAsc() {
        List<Product> list = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " ORDER BY p.id ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<Product> findById(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " WHERE p.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Product insert(Long categoryId, String name, String description, BigDecimal price,
                          String size, String color, int stockLimit,
                          LocalDate start, LocalDate end, LocalDate arrival,
                          ProductStatus status, String imageUrl) {
        String sql = """
                INSERT INTO products (category_id, name, description, price, size, color, stock_limit,
                                      preorder_start_date, preorder_end_date, arrival_date, status, image_url, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        LocalDateTime now = LocalDateTime.now();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindFields(ps, categoryId, name, description, price, size, color, stockLimit, start, end, arrival, status, imageUrl);
            ps.setTimestamp(13, Timestamp.valueOf(now));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 0L;
                return findById(id).orElseThrow();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Product update(Long id, Long categoryId, String name, String description, BigDecimal price,
                          String size, String color, int stockLimit,
                          LocalDate start, LocalDate end, LocalDate arrival,
                          ProductStatus status, String imageUrl) {
        String sql = """
                UPDATE products
                SET category_id = ?, name = ?, description = ?, price = ?, size = ?, color = ?, stock_limit = ?,
                    preorder_start_date = ?, preorder_end_date = ?, arrival_date = ?, status = ?, image_url = ?
                WHERE id = ?
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bindFields(ps, categoryId, name, description, price, size, color, stockLimit, start, end, arrival, status, imageUrl);
            ps.setLong(13, id);
            ps.executeUpdate();
            return findById(id).orElseThrow();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteById(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM products WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void bindFields(PreparedStatement ps, Long categoryId, String name, String description, BigDecimal price,
                            String size, String color, int stockLimit,
                            LocalDate start, LocalDate end, LocalDate arrival,
                            ProductStatus status, String imageUrl) throws SQLException {
        ps.setLong(1, categoryId);
        ps.setString(2, name);
        ps.setString(3, description);
        ps.setBigDecimal(4, price);
        ps.setString(5, size);
        ps.setString(6, color);
        ps.setInt(7, stockLimit);
        setDate(ps, 8, start);
        setDate(ps, 9, end);
        setDate(ps, 10, arrival);
        ps.setString(11, status.name());
        ps.setString(12, imageUrl);
    }

    private void setDate(PreparedStatement ps, int idx, LocalDate d) throws SQLException {
        if (d == null) ps.setNull(idx, Types.DATE);
        else ps.setDate(idx, Date.valueOf(d));
    }

    private Product map(ResultSet rs) throws SQLException {
        Date s = rs.getDate("preorder_start_date");
        Date e = rs.getDate("preorder_end_date");
        Date a = rs.getDate("arrival_date");
        Timestamp ct = rs.getTimestamp("created_at");
        return new Product(
                rs.getLong("id"),
                rs.getLong("category_id"),
                rs.getString("category_name"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getBigDecimal("price"),
                rs.getString("size"),
                rs.getString("color"),
                rs.getInt("stock_limit"),
                s == null ? null : s.toLocalDate(),
                e == null ? null : e.toLocalDate(),
                a == null ? null : a.toLocalDate(),
                ProductStatus.valueOf(rs.getString("status")),
                rs.getString("image_url"),
                ct == null ? LocalDateTime.now() : ct.toLocalDateTime()
        );
    }
}
