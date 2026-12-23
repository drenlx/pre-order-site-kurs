package ru.forma.preorder.service;

import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.Preorder;
import ru.forma.preorder.model.enums.PreorderStatus;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.ProductRepository;
import ru.forma.preorder.repository.UserRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ReportService {
    private final PreorderRepository preorderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public ReportService(PreorderRepository preorderRepository,
                         UserRepository userRepository,
                         ProductRepository productRepository) {
        this.preorderRepository = preorderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    public Dtos.ReportSummary getSummary(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(30) : from;

        if (end.isBefore(start)) {
            throw ApiException.badRequest("Дата окончания периода не может быть раньше даты начала");
        }
        if (ChronoUnit.DAYS.between(start, end) > 366) {
            throw ApiException.badRequest("Период отчёта не может превышать 366 дней");
        }

        List<Preorder> preorders = preorderRepository.findByPeriod(
                start.atStartOfDay(),
                end.plusDays(1).atStartOfDay()
        );

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (PreorderStatus st : PreorderStatus.values()) {
            byStatus.put(st.name(), 0L);
        }

        long totalQuantity = 0L;
        BigDecimal totalAmount = BigDecimal.ZERO;
        long activeOrdersCount = 0L;

        Map<Long, ProductAcc> productAcc = new LinkedHashMap<>();
        Map<LocalDate, Long> dailyMap = new LinkedHashMap<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            dailyMap.put(d, 0L);
        }

        for (Preorder p : preorders) {
            byStatus.computeIfPresent(p.status().name(), (k, v) -> v + 1L);
            LocalDate day = p.createdAt().toLocalDate();
            if (dailyMap.containsKey(day)) {
                dailyMap.put(day, dailyMap.get(day) + 1L);
            }
            if (p.status() != PreorderStatus.CANCELLED) {
                BigDecimal base = p.unitPrice().multiply(BigDecimal.valueOf(p.quantity()));
                BigDecimal discount = p.discountAmount() == null ? BigDecimal.ZERO : p.discountAmount();
                BigDecimal amount = (p.finalPrice() != null && p.finalPrice().compareTo(BigDecimal.ZERO) > 0)
                        ? p.finalPrice()
                        : base.subtract(discount).max(BigDecimal.ZERO);

                totalQuantity += p.quantity();
                totalAmount = totalAmount.add(amount);
                activeOrdersCount++;

                ProductAcc acc = productAcc.computeIfAbsent(p.productId(),
                        id -> new ProductAcc(id, p.productName()));
                acc.quantity += p.quantity();
                acc.amount = acc.amount.add(amount);
            }
        }

        BigDecimal avgOrder = activeOrdersCount == 0
                ? BigDecimal.ZERO
                : totalAmount.divide(BigDecimal.valueOf(activeOrdersCount), 2, RoundingMode.HALF_UP);

        List<Dtos.TopProductStat> topProducts = productAcc.values().stream()
                .sorted(Comparator.comparingLong((ProductAcc a) -> a.quantity).reversed())
                .limit(5)
                .map(a -> new Dtos.TopProductStat(a.productId, a.productName, a.quantity, a.amount))
                .toList();

        List<Dtos.DailyStat> daily = new ArrayList<>();
        for (Map.Entry<LocalDate, Long> e : dailyMap.entrySet()) {
            daily.add(new Dtos.DailyStat(e.getKey(), e.getValue()));
        }

        return new Dtos.ReportSummary(
                start, end, preorders.size(), totalQuantity, totalAmount, avgOrder,
                userRepository.count(), productRepository.count(),
                byStatus, topProducts, daily
        );
    }

    private static class ProductAcc {
        final Long productId;
        final String productName;
        long quantity = 0L;
        BigDecimal amount = BigDecimal.ZERO;

        ProductAcc(Long productId, String productName) {
            this.productId = productId;
            this.productName = productName;
        }
    }
}
