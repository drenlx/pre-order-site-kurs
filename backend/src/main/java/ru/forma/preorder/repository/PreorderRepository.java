package ru.forma.preorder.repository;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.model.Preorder;
import ru.forma.preorder.model.enums.PreorderStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class PreorderRepository {
    private static final String SELECT_BASE = """
            SELECT pr.id, pr.user_id, u.name AS user_name, u.email AS user_email,
                   pr.product_id, p.name AS product_name, p.image_url AS product_image, p.price AS unit_price,
                   pr.size_label, pr.quantity, pr.status, pr.comment,
                   pr.promo_code, pr.discount_amount, pr.final_price,
                   pr.created_at, pr.updated_at
            FROM preorders pr
            JOIN users u ON u.id = pr.user_id
            JOIN products p ON p.id = pr.product_id
            """;

    private final DatabaseManager db;

    public PreorderRepository(DatabaseManager db) {
        this.db = db;
    }

    public long count() {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM preorders");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean existsByProductId(Long productId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM preorders WHERE product_id = ? LIMIT 1")) {
            ps.setLong(1, productId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean existsByPromoCodeIgnoreCase(String promoCode) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM preorders WHERE UPPER(promo_code) = UPPER(?) LIMIT 1")) {
            ps.setString(1, promoCode);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean existsOtherActiveInSameBatch(Long excludeId, Long userId, String promoCode, LocalDateTime createdAt) {
        String sql = """
                SELECT 1 FROM preorders
                WHERE id <> ? AND user_id = ? AND UPPER(promo_code) = UPPER(?)
                  AND created_at = ? AND status <> 'CANCELLED'
                LIMIT 1
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, excludeId);
            ps.setLong(2, userId);
            ps.setString(3, promoCode);
            ps.setTimestamp(4, Timestamp.valueOf(createdAt));
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<Preorder> findById(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " WHERE pr.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<Preorder> findByUserId(Long userId) {
        return queryList(SELECT_BASE + " WHERE pr.user_id = ? ORDER BY pr.created_at DESC, pr.id DESC", ps -> ps.setLong(1, userId));
    }

    public List<Preorder> findAll(PreorderStatus status) {
        if (status == null) {
            return queryList(SELECT_BASE + " ORDER BY pr.created_at DESC, pr.id DESC", ps -> {});
        }
        return queryList(SELECT_BASE + " WHERE pr.status = ? ORDER BY pr.created_at DESC, pr.id DESC", ps -> ps.setString(1, status.name()));
    }

    public List<Preorder> findByPeriod(LocalDateTime from, LocalDateTime to) {
        return queryList(SELECT_BASE + " WHERE pr.created_at >= ? AND pr.created_at < ? ORDER BY pr.created_at DESC", ps -> {
            ps.setTimestamp(1, Timestamp.valueOf(from));
            ps.setTimestamp(2, Timestamp.valueOf(to));
        });
    }

    public Map<String, int[]> sumStockStatsByProductAndSize() {
        String sql = """
                SELECT product_id, UPPER(size_label) AS sz,
                       COALESCE(SUM(CASE WHEN status IN ('NEW','CONFIRMED','READY') THEN quantity ELSE 0 END), 0) AS reserved_qty,
                       COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN quantity ELSE 0 END), 0) AS sold_qty
                FROM preorders
                WHERE status <> 'CANCELLED'
                GROUP BY product_id, UPPER(size_label)
                """;
        Map<String, int[]> map = new HashMap<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String key = rs.getLong("product_id") + "::" + rs.getString("sz");
                map.put(key, new int[]{rs.getInt("reserved_qty"), rs.getInt("sold_qty")});
            }
            return map;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public long sumOccupiedByProductAndSize(Long productId, String sizeLabel) {
        String sql = "SELECT COALESCE(SUM(quantity), 0) FROM preorders WHERE product_id = ? AND UPPER(size_label) = UPPER(?) AND status <> 'CANCELLED'";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, productId);
            ps.setString(2, sizeLabel);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getLong(1) : 0L; }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Map<Long, long[]> countPreordersByUser() {
        String sql = """
                SELECT user_id,
                       COUNT(*) AS total_cnt,
                       SUM(CASE WHEN status IN ('NEW','CONFIRMED','READY') THEN 1 ELSE 0 END) AS active_cnt
                FROM preorders
                GROUP BY user_id
                """;
        Map<Long, long[]> map = new HashMap<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getLong("user_id"), new long[]{rs.getLong("total_cnt"), rs.getLong("active_cnt")});
            }
            return map;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Preorder insert(Long userId, Long productId, String sizeLabel, int quantity, PreorderStatus status,
                           String comment, String promoCode, BigDecimal discountAmount, BigDecimal finalPrice,
                           LocalDateTime createdAt) {
        LocalDateTime ts = createdAt == null ? LocalDateTime.now() : createdAt;
        String sql = """
                INSERT INTO preorders (user_id, product_id, size_label, quantity, status, comment,
                                       promo_code, discount_amount, final_price, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, productId);
            ps.setString(3, sizeLabel);
            ps.setInt(4, quantity);
            ps.setString(5, status.name());
            ps.setString(6, comment);
            ps.setString(7, promoCode);
            ps.setBigDecimal(8, discountAmount == null ? BigDecimal.ZERO : discountAmount);
            ps.setBigDecimal(9, finalPrice == null ? BigDecimal.ZERO : finalPrice);
            ps.setTimestamp(10, Timestamp.valueOf(ts));
            ps.setTimestamp(11, Timestamp.valueOf(ts));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 0L;
                return findById(id).orElseThrow();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Preorder updateStatus(Long id, PreorderStatus status) {
        String sql = "UPDATE preorders SET status = ?, updated_at = ? WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            ps.setLong(3, id);
            ps.executeUpdate();
            return findById(id).orElseThrow();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FunctionalInterface
    private interface Binder { void bind(PreparedStatement ps) throws SQLException; }

    private List<Preorder> queryList(String sql, Binder binder) {
        List<Preorder> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private Preorder map(ResultSet rs) throws SQLException {
        return new Preorder(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getString("user_name"),
                rs.getString("user_email"),
                rs.getLong("product_id"),
                rs.getString("product_name"),
                rs.getString("product_image"),
                rs.getBigDecimal("unit_price"),
                rs.getString("size_label"),
                rs.getInt("quantity"),
                PreorderStatus.valueOf(rs.getString("status")),
                rs.getString("comment"),
                rs.getString("promo_code"),
                rs.getBigDecimal("discount_amount"),
                rs.getBigDecimal("final_price"),
                rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("updated_at").toLocalDateTime()
        );
    }
}
