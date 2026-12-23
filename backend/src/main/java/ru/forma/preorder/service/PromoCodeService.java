package ru.forma.preorder.service;

import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.PromoCode;
import ru.forma.preorder.model.enums.DiscountType;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.PromoCodeRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PromoCodeService {
    private final PromoCodeRepository promoCodeRepository;
    private final PreorderRepository preorderRepository;

    public PromoCodeService(PromoCodeRepository promoCodeRepository, PreorderRepository preorderRepository) {
        this.promoCodeRepository = promoCodeRepository;
        this.preorderRepository = preorderRepository;
    }

    public List<Dtos.PromoCodeResponse> getAll() {
        return promoCodeRepository.findAll().stream()
                .map(Dtos.PromoCodeResponse::from)
                .toList();
    }

    public Dtos.PromoCodeResponse create(Dtos.PromoCodeCreateRequest req) {
        if (req == null) throw ApiException.badRequest("Тело запроса не заполнено");
        Map<String, String> errors = new LinkedHashMap<>();
        String code = req.code() == null ? "" : req.code().trim().toUpperCase();
        DiscountType type = req.discountType() == null ? DiscountType.PERCENT : req.discountType();
        BigDecimal value = req.discountValue();
        BigDecimal minAmount = req.minOrderAmount() == null ? BigDecimal.ZERO : req.minOrderAmount();
        int maxUses = req.maxUses() == null ? 100 : req.maxUses();
        boolean active = req.active() == null || req.active();

        if (code.length() < 3 || code.length() > 50 || !code.matches("^[A-Z0-9_-]+$")) {
            errors.put("code", "Код должен содержать 3–50 латинских букв, цифр, «-» или «_»");
        }
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            errors.put("discountValue", "Размер скидки должен быть больше 0");
        } else if (type == DiscountType.PERCENT && value.compareTo(new BigDecimal("90")) > 0) {
            errors.put("discountValue", "Процентная скидка не может превышать 90%");
        }
        if (minAmount.compareTo(BigDecimal.ZERO) < 0) {
            errors.put("minOrderAmount", "Минимальная сумма заказа не может быть отрицательной");
        }
        if (maxUses < 1) {
            errors.put("maxUses", "Лимит использований должен быть не меньше 1");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation("Ошибка валидации промокода", errors);
        }
        if (promoCodeRepository.findByCodeIgnoreCase(code).isPresent()) {
            throw ApiException.conflict("Промокод «" + code + "» уже существует");
        }

        PromoCode saved = promoCodeRepository.insert(code, type, value, minAmount, maxUses, req.expiresAt(), active);
        return Dtos.PromoCodeResponse.from(saved);
    }

    public Dtos.PromoCodeResponse toggleActive(Long id) {
        PromoCode existing = promoCodeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Промокод #" + id + " не найден"));
        PromoCode updated = promoCodeRepository.updateActive(id, !existing.active());
        return Dtos.PromoCodeResponse.from(updated);
    }

    public void delete(Long id) {
        PromoCode existing = promoCodeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Промокод #" + id + " не найден"));
        if (existing.usedCount() > 0 || preorderRepository.existsByPromoCodeIgnoreCase(existing.code())) {
            throw ApiException.conflict("Невозможно удалить промокод «" + existing.code()
                    + "», так как он уже использовался в предзаказах. Отключите его вместо удаления.");
        }
        promoCodeRepository.deleteById(id);
    }

    public void refundUsage(String code) {
        if (code == null || code.isBlank()) return;
        promoCodeRepository.decrementUsedCountByCode(code.trim().toUpperCase());
    }

    public Dtos.PromoValidateResponse validateForPreview(Dtos.PromoValidateRequest req) {
        if (req == null || req.code() == null || req.code().isBlank()) {
            throw ApiException.badRequest("Введите промокод");
        }
        BigDecimal orderAmount = req.orderAmount() == null ? BigDecimal.ZERO : req.orderAmount().max(BigDecimal.ZERO);
        PromoCode promo = requireValidPromo(req.code(), orderAmount);
        BigDecimal discount = computeDiscount(promo, orderAmount);
        BigDecimal finalAmount = orderAmount.subtract(discount).max(BigDecimal.ZERO);
        String msg = promo.discountType() == DiscountType.PERCENT
                ? "Промокод " + promo.code() + " применён (−" + promo.discountValue().stripTrailingZeros().toPlainString() + "%)"
                : "Промокод " + promo.code() + " применён (−" + promo.discountValue().stripTrailingZeros().toPlainString() + " ₽)";
        return new Dtos.PromoValidateResponse(
                true, promo.code(), promo.discountType().name(), promo.discountType().getLabel(),
                promo.discountValue(), promo.minOrderAmount(), discount, finalAmount, msg
        );
    }

    public record AppliedPromo(String code, BigDecimal discountAmount, BigDecimal finalPrice) {}

    public AppliedPromo applyToOrder(String rawCode, BigDecimal baseAmount) {
        if (rawCode == null || rawCode.isBlank()) {
            return new AppliedPromo(null, BigDecimal.ZERO, baseAmount);
        }
        PromoCode promo = requireValidPromo(rawCode, baseAmount);
        BigDecimal discount = computeDiscount(promo, baseAmount);
        BigDecimal finalPrice = baseAmount.subtract(discount).max(BigDecimal.ZERO);
        promoCodeRepository.incrementUsedCount(promo.id());
        return new AppliedPromo(promo.code(), discount, finalPrice);
    }

    private PromoCode requireValidPromo(String rawCode, BigDecimal orderAmount) {
        String code = rawCode.trim().toUpperCase();
        PromoCode promo = promoCodeRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> ApiException.notFound("Промокод «" + code + "» не найден"));
        if (!promo.active()) {
            throw ApiException.conflict("Промокод «" + promo.code() + "» деактивирован");
        }
        if (promo.expiresAt() != null && LocalDate.now().isAfter(promo.expiresAt())) {
            throw ApiException.conflict("Срок действия промокода «" + promo.code() + "» истёк " + promo.expiresAt());
        }
        if (promo.usedCount() >= promo.maxUses()) {
            throw ApiException.conflict("Лимит использований промокода «" + promo.code() + "» исчерпан");
        }
        if (orderAmount.compareTo(promo.minOrderAmount()) < 0) {
            throw ApiException.conflict("Промокод «" + promo.code() + "» действует при сумме от "
                    + promo.minOrderAmount().stripTrailingZeros().toPlainString() + " ₽");
        }
        return promo;
    }

    private BigDecimal computeDiscount(PromoCode promo, BigDecimal orderAmount) {
        if (orderAmount.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        BigDecimal raw = promo.discountType() == DiscountType.PERCENT
                ? orderAmount.multiply(promo.discountValue())
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                : promo.discountValue();
        return raw.min(orderAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
