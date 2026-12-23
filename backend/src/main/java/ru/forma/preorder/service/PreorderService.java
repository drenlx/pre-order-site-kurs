package ru.forma.preorder.service;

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
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

public class PreorderService {
    private final PreorderRepository preorderRepository;
    private final ProductRepository productRepository;
    private final ProductSizeRepository productSizeRepository;
    private final UserRepository userRepository;
    private final PromoCodeService promoCodeService;

    public PreorderService(PreorderRepository preorderRepository,
                           ProductRepository productRepository,
                           ProductSizeRepository productSizeRepository,
                           UserRepository userRepository,
                           PromoCodeService promoCodeService) {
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

        userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Пользователь не найден"));
        Product product = productRepository.findById(req.productId())
                .orElseThrow(() -> ApiException.notFound("Товар с id=" + req.productId() + " не найден"));

        String sizeLabel = (req.size() == null || req.size().isBlank())
                ? "ONE SIZE"
                : req.size().trim().toUpperCase(Locale.ROOT);

        validateAvailability(product, sizeLabel, req.quantity());

        BigDecimal baseAmount = product.price().multiply(BigDecimal.valueOf(req.quantity()));
        PromoCodeService.AppliedPromo promo = promoCodeService.applyToOrder(req.promoCode(), baseAmount);

        String fullComment = buildComment(sizeLabel, req.comment());
        Preorder created = preorderRepository.insert(
                userId, product.id(), sizeLabel, req.quantity(), PreorderStatus.NEW,
                fullComment, promo.code(), promo.discountAmount(), promo.finalPrice(), null
        );
        return Dtos.PreorderResponse.from(created);
    }

    public List<Dtos.PreorderResponse> getMyPreorders(Long userId) {
        return preorderRepository.findByUserId(userId).stream()
                .map(Dtos.PreorderResponse::from)
                .toList();
    }

    public Dtos.PreorderResponse cancelMyPreorder(Long userId, Long preorderId) {
        Preorder preorder = preorderRepository.findById(preorderId)
                .orElseThrow(() -> ApiException.notFound("Предзаказ #" + preorderId + " не найден"));
        if (!preorder.userId().equals(userId)) {
            throw ApiException.forbidden("Нельзя отменить чужой предзаказ");
        }
        if (preorder.status() != PreorderStatus.NEW) {
            throw ApiException.conflict("Отменить можно только предзаказ в статусе «Новый»");
        }
        Preorder updated = preorderRepository.updateStatus(preorderId, PreorderStatus.CANCELLED);
        return Dtos.PreorderResponse.from(updated);
    }

    public List<Dtos.PreorderResponse> getAllPreorders(PreorderStatus status) {
        return preorderRepository.findAll(status).stream()
                .map(Dtos.PreorderResponse::from)
                .toList();
    }

    public Dtos.PreorderResponse updateStatus(Long preorderId, PreorderStatus nextStatus) {
        if (nextStatus == null) throw ApiException.badRequest("Не указан новый статус");
        Preorder preorder = preorderRepository.findById(preorderId)
                .orElseThrow(() -> ApiException.notFound("Предзаказ #" + preorderId + " не найден"));
        if (!preorder.status().canTransitionTo(nextStatus)) {
            throw ApiException.conflict("Недопустимый переход статуса: "
                    + preorder.status().getLabel() + " -> " + nextStatus.getLabel());
        }
        Preorder updated = preorderRepository.updateStatus(preorderId, nextStatus);
        return Dtos.PreorderResponse.from(updated);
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
