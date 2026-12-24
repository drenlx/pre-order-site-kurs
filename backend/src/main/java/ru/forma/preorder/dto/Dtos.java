package ru.forma.preorder.dto;

import ru.forma.preorder.model.Category;
import ru.forma.preorder.model.Preorder;
import ru.forma.preorder.model.Product;
import ru.forma.preorder.model.PromoCode;
import ru.forma.preorder.model.User;
import ru.forma.preorder.model.enums.DiscountType;
import ru.forma.preorder.model.enums.PreorderStatus;
import ru.forma.preorder.model.enums.ProductStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class Dtos {
    private Dtos() {}

    public record ApiError(LocalDateTime timestamp, int status, String error, String message, Map<String, String> details) {}

    public record RegisterRequest(String name, String email, String password) {}
    public record LoginRequest(String email, String password) {}

    public record UserResponse(Long id, String name, String email, String role, String roleLabel, LocalDateTime createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.id(), u.name(), u.email(), u.role().name(), u.role().getLabel(), u.createdAt());
        }
    }

    public record AdminUserResponse(Long id, String name, String email, String role, String roleLabel,
                                    LocalDateTime createdAt, long preordersCount, long activePreordersCount) {
        public static AdminUserResponse from(User u, long total, long active) {
            return new AdminUserResponse(u.id(), u.name(), u.email(), u.role().name(), u.role().getLabel(), u.createdAt(), total, active);
        }
    }

    public record AuthResponse(String token, String tokenType, long expiresIn, UserResponse user) {}

    public record CategoryResponse(Long id, String name, String description) {
        public static CategoryResponse from(Category c) {
            return new CategoryResponse(c.id(), c.name(), c.description());
        }
    }

    public record SizeStockRequest(String label, Integer stockLimit) {}

    public record SizeStockResponse(
            Long id, String label, int stockLimit, int reservedQuantity, int soldQuantity, int availableQuantity
    ) {}

    public record ReplenishSizeRequest(String sizeLabel, Integer amount) {}

    public record ProductRequest(
            String name, String description, Long categoryId, BigDecimal price,
            String size, String color, Integer stockLimit,
            List<SizeStockRequest> sizes,
            LocalDate preorderStartDate, LocalDate preorderEndDate, LocalDate arrivalDate,
            ProductStatus status, String imageUrl
    ) {}

    public record ImageUploadRequest(String filename, String dataUrl) {}
    public record ImageUploadResponse(String url, String filename, long sizeBytes) {}

    public record ProductResponse(
            Long id, String name, String description, BigDecimal price, String size, String color,
            Integer stockLimit, Integer reservedQuantity, Integer soldQuantity, Integer availableQuantity,
            List<SizeStockResponse> sizes,
            LocalDate preorderStartDate, LocalDate preorderEndDate, LocalDate arrivalDate,
            String status, String statusLabel, String imageUrl,
            Long categoryId, String categoryName, LocalDateTime createdAt
    ) {
        public static ProductResponse from(Product p, List<SizeStockResponse> sizeRows) {
            int limit = sizeRows.stream().mapToInt(SizeStockResponse::stockLimit).sum();
            int reserved = sizeRows.stream().mapToInt(SizeStockResponse::reservedQuantity).sum();
            int sold = sizeRows.stream().mapToInt(SizeStockResponse::soldQuantity).sum();
            int available = sizeRows.stream().mapToInt(SizeStockResponse::availableQuantity).sum();
            String labels = sizeRows.isEmpty() ? p.size()
                    : String.join(", ", sizeRows.stream().map(SizeStockResponse::label).toList());
            return new ProductResponse(
                    p.id(), p.name(), p.description(), p.price(), labels, p.color(),
                    limit, reserved, sold, available, sizeRows,
                    p.preorderStartDate(), p.preorderEndDate(), p.arrivalDate(),
                    p.status().name(), p.status().getLabel(), p.imageUrl(),
                    p.categoryId(), p.categoryName(), p.createdAt()
            );
        }
    }

    public record PromoValidateRequest(String code, BigDecimal orderAmount) {}

    public record PromoValidateResponse(
            boolean valid, String code, String discountType, String discountTypeLabel,
            BigDecimal discountValue, BigDecimal minOrderAmount,
            BigDecimal discountAmount, BigDecimal finalAmount, String message
    ) {}

    public record PromoCodeCreateRequest(
            String code, DiscountType discountType, BigDecimal discountValue,
            BigDecimal minOrderAmount, Integer maxUses, LocalDate expiresAt, Boolean active
    ) {}

    public record PromoCodeResponse(
            Long id, String code, String discountType, String discountTypeLabel,
            BigDecimal discountValue, BigDecimal minOrderAmount,
            int maxUses, int usedCount, int remainingUses,
            LocalDate expiresAt, boolean active, LocalDateTime createdAt
    ) {
        public static PromoCodeResponse from(PromoCode pc) {
            int rem = Math.max(0, pc.maxUses() - pc.usedCount());
            return new PromoCodeResponse(
                    pc.id(), pc.code(), pc.discountType().name(), pc.discountType().getLabel(),
                    pc.discountValue(), pc.minOrderAmount(),
                    pc.maxUses(), pc.usedCount(), rem,
                    pc.expiresAt(), pc.active(), pc.createdAt()
            );
        }
    }

    public record PreorderCreateRequest(Long productId, Integer quantity, String size, String comment, String promoCode) {}
    public record PreorderBatchItem(Long productId, Integer quantity, String size) {}
    public record PreorderBatchRequest(List<PreorderBatchItem> items, String comment, String promoCode) {}
    public record PreorderStatusRequest(PreorderStatus status) {}

    public record PreorderResponse(
            Long id, Long userId, String userName, String userEmail,
            Long productId, String productName, String productImage,
            BigDecimal price, String sizeLabel, Integer quantity,
            BigDecimal basePrice, String promoCode, BigDecimal discountAmount, BigDecimal totalPrice,
            String status, String statusLabel, String comment,
            LocalDateTime createdAt, LocalDateTime updatedAt
    ) {
        public static PreorderResponse from(Preorder o) {
            BigDecimal base = o.unitPrice().multiply(BigDecimal.valueOf(o.quantity()));
            BigDecimal discount = o.discountAmount() == null ? BigDecimal.ZERO : o.discountAmount();
            BigDecimal total = (o.finalPrice() != null && o.finalPrice().compareTo(BigDecimal.ZERO) > 0)
                    ? o.finalPrice()
                    : base.subtract(discount).max(BigDecimal.ZERO);
            return new PreorderResponse(
                    o.id(), o.userId(), o.userName(), o.userEmail(),
                    o.productId(), o.productName(), o.productImage(),
                    o.unitPrice(), o.sizeLabel(), o.quantity(),
                    base, o.promoCode(), discount, total,
                    o.status().name(), o.status().getLabel(), o.comment(),
                    o.createdAt(), o.updatedAt()
            );
        }
    }

    public record TopProductStat(Long productId, String productName, long quantity, BigDecimal amount) {}
    public record DailyStat(LocalDate date, long count) {}
    public record ReportSummary(
            LocalDate from, LocalDate to, long totalPreorders, long totalQuantity,
            BigDecimal totalAmount, BigDecimal averageOrderAmount,
            long registeredUsers, long productsInCatalog,
            Map<String, Long> byStatus, List<TopProductStat> topProducts, List<DailyStat> daily
    ) {}
}
