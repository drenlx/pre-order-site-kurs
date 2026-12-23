package ru.forma.preorder.service;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.Preorder;
import ru.forma.preorder.model.Product;
import ru.forma.preorder.model.ProductSize;
import ru.forma.preorder.model.enums.PreorderStatus;
import ru.forma.preorder.model.enums.ProductStatus;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.ProductRepository;
import ru.forma.preorder.repository.ProductSizeRepository;
import ru.forma.preorder.repository.UserRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PreorderService {
    private final DatabaseManager db;
    private final PreorderRepository preorderRepository;
    private final ProductRepository productRepository;
    private final ProductSizeRepository productSizeRepository;
    private final UserRepository userRepository;
    private final PromoCodeService promoCodeService;

    public PreorderService(DatabaseManager db,
                           PreorderRepository preorderRepository,
                           ProductRepository productRepository,
                           ProductSizeRepository productSizeRepository,
                           UserRepository userRepository,
                           PromoCodeService promoCodeService) {
        this.db = db;
        this.preorderRepository = preorderRepository;
        this.productRepository = productRepository;
        this.productSizeRepository = productSizeRepository;
        this.userRepository = userRepository;
        this.promoCodeService = promoCodeService;
    }

    public synchronized Dtos.PreorderResponse createPreorder(Long userId, Dtos.PreorderCreateRequest req) {
        if (req == null) throw ApiException.badRequest("Тело запроса не заполнено");
        if (req.productId() == null) throw ApiException.badRequest("Не указан товар");
        if (req.quantity() == null || req.quantity() < 1 || req.quantity() > 20) {
            throw ApiException.badRequest("Количество должно быть от 1 до 20");
        }

        return db.inTransaction(() -> {
            userRepository.findById(userId)
                    .orElseThrow(() -> ApiException.notFound("Пользователь не найден"));
            Product product = productRepository.findById(req.productId())
                    .orElseThrow(() -> ApiException.notFound("Товар с id=" + req.productId() + " не найден"));

            String sizeLabel = normalizeSize(req.size());
            validateAvailability(product, sizeLabel, req.quantity());

            BigDecimal baseAmount = product.price().multiply(BigDecimal.valueOf(req.quantity()));
            PromoCodeService.AppliedPromo promo = promoCodeService.applyToOrder(req.promoCode(), baseAmount);

            String fullComment = buildComment(sizeLabel, req.comment());
            Preorder created = preorderRepository.insert(
                    userId, product.id(), sizeLabel, req.quantity(), PreorderStatus.NEW,
                    fullComment, promo.code(), promo.discountAmount(), promo.finalPrice(), null
            );
            return Dtos.PreorderResponse.from(created);
        });
    }

    public synchronized List<Dtos.PreorderResponse> createBatchPreorders(Long userId, Dtos.PreorderBatchRequest req) {
        if (req == null || req.items() == null || req.items().isEmpty()) {
            throw ApiException.badRequest("Корзина пуста");
        }
        if (req.items().size() > 50) {
            throw ApiException.badRequest("Слишком много позиций в одном заказе");
        }

        return db.inTransaction(() -> {
            userRepository.findById(userId)
                    .orElseThrow(() -> ApiException.notFound("Пользователь не найден"));

            record ResolvedItem(Product product, String sizeLabel, int quantity, BigDecimal baseAmount) {}
            List<ResolvedItem> resolved = new ArrayList<>();
            Map<String, Integer> requestedPerKey = new HashMap<>();
            BigDecimal totalBase = BigDecimal.ZERO;

            for (Dtos.PreorderBatchItem item : req.items()) {
                if (item == null || item.productId() == null) {
                    throw ApiException.badRequest("Не указан товар в позиции корзины");
                }
                if (item.quantity() == null || item.quantity() < 1 || item.quantity() > 20) {
                    throw ApiException.badRequest("Количество по каждой позиции должно быть от 1 до 20");
                }
                Product product = productRepository.findById(item.productId())
                        .orElseThrow(() -> ApiException.notFound("Товар с id=" + item.productId() + " не найден"));
                String sizeLabel = normalizeSize(item.size());

                String key = product.id() + "::" + sizeLabel;
                int cumulativeQty = requestedPerKey.getOrDefault(key, 0) + item.quantity();
                validateAvailability(product, sizeLabel, cumulativeQty);
                requestedPerKey.put(key, cumulativeQty);

                BigDecimal base = product.price().multiply(BigDecimal.valueOf(item.quantity()));
                totalBase = totalBase.add(base);
                resolved.add(new ResolvedItem(product, sizeLabel, item.quantity(), base));
            }

            // Apply promo code ONCE against the combined cart total
            PromoCodeService.AppliedPromo promo = promoCodeService.applyToOrder(req.promoCode(), totalBase);
            BigDecimal totalDiscount = promo.discountAmount();
            BigDecimal remainingDiscount = totalDiscount;
            LocalDateTime batchTimestamp = LocalDateTime.now();

            List<Dtos.PreorderResponse> responses = new ArrayList<>();
            for (int i = 0; i < resolved.size(); i++) {
                ResolvedItem item = resolved.get(i);
                BigDecimal itemDiscount;
                if (totalDiscount.compareTo(BigDecimal.ZERO) <= 0 || totalBase.compareTo(BigDecimal.ZERO) <= 0) {
                    itemDiscount = BigDecimal.ZERO;
                } else if (i == resolved.size() - 1) {
                    itemDiscount = remainingDiscount.min(item.baseAmount()).max(BigDecimal.ZERO);
                } else {
                    itemDiscount = totalDiscount.multiply(item.baseAmount())
                            .divide(totalBase, 2, RoundingMode.HALF_UP)
                            .min(remainingDiscount)
                            .min(item.baseAmount());
                }
                remainingDiscount = remainingDiscount.subtract(itemDiscount);
                BigDecimal itemFinal = item.baseAmount().subtract(itemDiscount).max(BigDecimal.ZERO);

                String fullComment = buildComment(item.sizeLabel(), req.comment());
                Preorder created = preorderRepository.insert(
                        userId, item.product().id(), item.sizeLabel(), item.quantity(), PreorderStatus.NEW,
                        fullComment, promo.code(), itemDiscount, itemFinal, batchTimestamp
                );
                responses.add(Dtos.PreorderResponse.from(created));
            }
            return responses;
        });
    }

    public List<Dtos.PreorderResponse> getMyPreorders(Long userId) {
        return preorderRepository.findByUserId(userId).stream()
                .map(Dtos.PreorderResponse::from)
                .toList();
    }

    public synchronized Dtos.PreorderResponse cancelMyPreorder(Long userId, Long preorderId) {
        return db.inTransaction(() -> {
            Preorder preorder = preorderRepository.findById(preorderId)
                    .orElseThrow(() -> ApiException.notFound("Предзаказ #" + preorderId + " не найден"));
            if (!preorder.userId().equals(userId)) {
                throw ApiException.forbidden("Нельзя отменить чужой предзаказ");
            }
            if (preorder.status() != PreorderStatus.NEW) {
                throw ApiException.conflict("Отменить можно только предзаказ в статусе «Новый»");
            }
            Preorder updated = preorderRepository.updateStatus(preorderId, PreorderStatus.CANCELLED);
            refundPromoIfLastInBatch(preorder);
            return Dtos.PreorderResponse.from(updated);
        });
    }

    public List<Dtos.PreorderResponse> getAllPreorders(PreorderStatus status) {
        return preorderRepository.findAll(status).stream()
                .map(Dtos.PreorderResponse::from)
                .toList();
    }

    public synchronized Dtos.PreorderResponse updateStatus(Long preorderId, PreorderStatus nextStatus) {
        if (nextStatus == null) throw ApiException.badRequest("Не указан новый статус");
        return db.inTransaction(() -> {
            Preorder preorder = preorderRepository.findById(preorderId)
                    .orElseThrow(() -> ApiException.notFound("Предзаказ #" + preorderId + " не найден"));
            if (!preorder.status().canTransitionTo(nextStatus)) {
                throw ApiException.conflict("Недопустимый переход статуса: "
                        + preorder.status().getLabel() + " -> " + nextStatus.getLabel());
            }
            Preorder updated = preorderRepository.updateStatus(preorderId, nextStatus);
            if (nextStatus == PreorderStatus.CANCELLED) {
                refundPromoIfLastInBatch(preorder);
            }
            return Dtos.PreorderResponse.from(updated);
        });
    }

    private void refundPromoIfLastInBatch(Preorder cancelledOrder) {
        if (cancelledOrder.promoCode() == null || cancelledOrder.promoCode().isBlank()) return;
        boolean siblingsRemain = preorderRepository.existsOtherActiveInSameBatch(
                cancelledOrder.id(), cancelledOrder.userId(), cancelledOrder.promoCode(), cancelledOrder.createdAt()
        );
        if (!siblingsRemain) {
            promoCodeService.refundUsage(cancelledOrder.promoCode());
        }
    }

    private String normalizeSize(String size) {
        return (size == null || size.isBlank()) ? "ONE SIZE" : size.trim().toUpperCase(Locale.ROOT);
    }

    private void validateAvailability(Product product, String sizeLabel, int quantity) {
        if (product.status() != ProductStatus.ACTIVE) {
            throw ApiException.conflict("Предзаказ на товар «" + product.name() + "» сейчас закрыт ("
                    + product.status().getLabel() + ")");
        }
        LocalDate today = LocalDate.now();
        if (product.preorderStartDate() != null && today.isBefore(product.preorderStartDate())) {
            throw ApiException.conflict("Предзаказ на товар «" + product.name() + "» откроется " + product.preorderStartDate());
        }
        if (product.preorderEndDate() != null && today.isAfter(product.preorderEndDate())) {
            throw ApiException.conflict("Срок предзаказа на товар «" + product.name() + "» истёк " + product.preorderEndDate());
        }
        ProductSize ps = productSizeRepository.findByProductIdAndSizeLabelIgnoreCase(product.id(), sizeLabel)
                .orElseThrow(() -> ApiException.conflict("Размер «" + sizeLabel + "» отсутствует у товара «" + product.name() + "»"));

        long occupied = preorderRepository.sumOccupiedByProductAndSize(product.id(), ps.sizeLabel());
        long available = Math.max(0, ps.stockLimit() - occupied);
        if (quantity > available) {
            throw ApiException.conflict("Недостаточно остатка для «" + product.name() + "» (размер "
                    + ps.sizeLabel() + "). Доступно: " + available + " шт.");
        }
    }

    private String buildComment(String size, String comment) {
        String cleanSize = size == null ? "" : size.trim();
        String cleanComment = comment == null ? "" : comment.trim();
        if (!cleanSize.isEmpty() && !cleanComment.isEmpty()) {
            return "Размер: " + cleanSize + " · " + cleanComment;
        }
        if (!cleanSize.isEmpty()) {
            return "Размер: " + cleanSize;
        }
        return cleanComment.isEmpty() ? null : cleanComment;
    }
}
