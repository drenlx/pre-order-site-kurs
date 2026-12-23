package ru.forma.preorder.repository;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.model.PromoCode;
import ru.forma.preorder.model.enums.DiscountType;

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

public class PromoCodeRepository {
    private static final String SELECT_BASE = """
            SELECT id, code, discount_type, discount_value, min_order_amount,
                   max_uses, used_count, expires_at, active, created_at
            FROM promo_codes
            """;

    private final DatabaseManager db;

    public PromoCodeRepository(DatabaseManager db) {
        this.db = db;
    }

    public long count() {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM promo_codes");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<PromoCode> findAll() {
        List<PromoCode> list = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " ORDER BY id ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<PromoCode> findById(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<PromoCode> findByCodeIgnoreCase(String code) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_BASE + " WHERE UPPER(code) = UPPER(?)")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public PromoCode insert(String code, DiscountType type, BigDecimal value,
                            BigDecimal minOrderAmount, int maxUses, LocalDate expiresAt, boolean active) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO promo_codes (code, discount_type, discount_value, min_order_amount,
                                         max_uses, used_count, expires_at, active, created_at)
                VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?)
                """;
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, code.toUpperCase());
            ps.setString(2, type.name());
            ps.setBigDecimal(3, value);
            ps.setBigDecimal(4, minOrderAmount);
            ps.setInt(5, maxUses);
            if (expiresAt == null) ps.setNull(6, Types.DATE);
            else ps.setDate(6, Date.valueOf(expiresAt));
            ps.setBoolean(7, active);
            ps.setTimestamp(8, Timestamp.valueOf(now));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 0L;
                return findById(id).orElseThrow();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void incrementUsedCount(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE promo_codes SET used_count = used_count + 1 WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void decrementUsedCountByCode(String code) {
        String sql = "UPDATE promo_codes SET used_count = CASE WHEN used_count > 0 THEN used_count - 1 ELSE 0 END WHERE UPPER(code) = UPPER(?)";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, code);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public PromoCode updateActive(Long id, boolean active) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE promo_codes SET active = ? WHERE id = ?")) {
            ps.setBoolean(1, active);
            ps.setLong(2, id);
            ps.executeUpdate();
            return findById(id).orElseThrow();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteById(Long id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM promo_codes WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private PromoCode map(ResultSet rs) throws SQLException {
        Date exp = rs.getDate("expires_at");
        Timestamp ct = rs.getTimestamp("created_at");
        return new PromoCode(
                rs.getLong("id"),
                rs.getString("code"),
                DiscountType.valueOf(rs.getString("discount_type")),
                rs.getBigDecimal("discount_value"),
                rs.getBigDecimal("min_order_amount"),
                rs.getInt("max_uses"),
                rs.getInt("used_count"),
                exp == null ? null : exp.toLocalDate(),
                rs.getBoolean("active"),
                ct == null ? LocalDateTime.now() : ct.toLocalDateTime()
        );
    }
}
