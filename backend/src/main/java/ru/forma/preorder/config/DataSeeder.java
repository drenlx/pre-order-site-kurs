package ru.forma.preorder.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.forma.preorder.model.Category;
import ru.forma.preorder.model.Product;
import ru.forma.preorder.model.PromoCode;
import ru.forma.preorder.model.User;
import ru.forma.preorder.model.enums.DiscountType;
import ru.forma.preorder.model.enums.PreorderStatus;
import ru.forma.preorder.model.enums.ProductStatus;
import ru.forma.preorder.model.enums.Role;
import ru.forma.preorder.repository.CategoryRepository;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.ProductRepository;
import ru.forma.preorder.repository.ProductSizeRepository;
import ru.forma.preorder.repository.PromoCodeRepository;
import ru.forma.preorder.repository.UserRepository;
import ru.forma.preorder.security.PasswordService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

public class DataSeeder {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductSizeRepository productSizeRepository;
    private final PromoCodeRepository promoCodeRepository;
    private final PreorderRepository preorderRepository;
    private final PasswordService passwordService;

    public DataSeeder(UserRepository userRepository,
                      CategoryRepository categoryRepository,
                      ProductRepository productRepository,
                      ProductSizeRepository productSizeRepository,
                      PromoCodeRepository promoCodeRepository,
                      PreorderRepository preorderRepository,
                      PasswordService passwordService) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.productSizeRepository = productSizeRepository;
        this.promoCodeRepository = promoCodeRepository;
        this.preorderRepository = preorderRepository;
        this.passwordService = passwordService;
    }

    public void seedIfEmpty() {
        userRepository.findByEmailIgnoreCase("admin@forma.store")
                .orElseGet(() -> userRepository.insert(
                        "Администратор ФОРМА", "admin@forma.store",
                        passwordService.hash("admin12345"), Role.ADMIN));

        User client = userRepository.findByEmailIgnoreCase("client@forma.store")
                .orElseGet(() -> userRepository.insert(
                        "Анна Клиентова", "client@forma.store",
                        passwordService.hash("client12345"), Role.CLIENT));

        Category top = categoryRepository.findByNameIgnoreCase("Верх")
                .orElseGet(() -> categoryRepository.insert("Верх", "Футболки, лонгсливы, худи и куртки"));
        Category bottom = categoryRepository.findByNameIgnoreCase("Низ")
                .orElseGet(() -> categoryRepository.insert("Низ", "Брюки и шорты"));
        Category accessory = categoryRepository.findByNameIgnoreCase("Аксессуары")
                .orElseGet(() -> categoryRepository.insert("Аксессуары", "Кепки и сумки"));

        LocalDate today = LocalDate.now();

        if (promoCodeRepository.count() == 0) {
            promoCodeRepository.insert("FORMA10", DiscountType.PERCENT, new BigDecimal("10.00"),
                    BigDecimal.ZERO, 100, today.plusDays(120), true);
            promoCodeRepository.insert("DROP20", DiscountType.PERCENT, new BigDecimal("20.00"),
                    new BigDecimal("7000.00"), 50, today.plusDays(90), true);
            promoCodeRepository.insert("WELCOME500", DiscountType.FIXED, new BigDecimal("500.00"),
                    new BigDecimal("2500.00"), 100, today.plusDays(180), true);
        }

        if (productRepository.count() == 0) {
            Product longsleeve = saveProductWithSizes(top.id(), "Лонгслив Signal",
                    "Лонгслив из плотного хлопкового джерси. Свободная посадка, спущенное плечо и графика Signal на груди.",
                    "5990.00", "Белый", "assets/products/longsleeve-signal.svg", today,
                    sizes("XS", 2, "S", 3, "M", 5, "L", 4, "XL", 2));

            saveProductWithSizes(top.id(), "Футболка Grid",
                    "Базовая футболка с графикой Grid. Плотное полотно держит форму, а прямой крой легко сочетается с любыми вещами коллекции.",
                    "3990.00", "Чёрный", "assets/products/tee-grid.svg", today,
                    sizes("XS", 3, "S", 4, "M", 6, "L", 5, "XL", 2));

            Product hoodie = saveProductWithSizes(top.id(), "Худи Static",
                    "Тяжёлое худи из футера на флисе. Объёмный капюшон, карман-кенгуру и вышивка Static на груди.",
                    "7490.00", "Серый меланж", "assets/products/hoodie-static.svg", today,
                    sizes("XS", 2, "S", 3, "M", 5, "L", 3, "XL", 1));

            saveProductWithSizes(top.id(), "Куртка Work",
                    "Рабочая куртка с накладными карманами и металлической фурнитурой. Плотный хлопок с эффектом лёгкой потёртости.",
                    "11990.00", "Графит", "assets/products/jacket-work.svg", today,
                    sizes("S", 2, "M", 3, "L", 2, "XL", 1));

            saveProductWithSizes(bottom.id(), "Штаны Cargo Form",
                    "Карго-штаны свободного кроя с объёмными накладными карманами. Регулируемый пояс и зауженный низ.",
                    "7990.00", "Серый", "assets/products/pants-cargo.svg", today,
                    sizes("S", 3, "M", 4, "L", 4, "XL", 2));

            saveProductWithSizes(bottom.id(), "Шорты Field",
                    "Широкие шорты из плотного хлопка. Эластичный пояс со стяжкой и боковые карманы.",
                    "4490.00", "Песочный", "assets/products/shorts-field.svg", today,
                    sizes("S", 4, "M", 4, "L", 3, "XL", 3));

            Product cap = saveProductWithSizes(accessory.id(), "Кепка Orbit",
                    "Шестипанельная кепка с вышитым логотипом. Регулируемый ремешок с металлической пряжкой.",
                    "2490.00", "Чёрный", "assets/products/cap-orbit.svg", today,
                    sizes("ONE SIZE", 14));

            saveProductWithSizes(accessory.id(), "Сумка Tote Daily",
                    "Тоут из плотного хлопкового канваса. Вмещает ноутбук 14″ и всё необходимое на день.",
                    "2990.00", "Натуральный", "assets/products/tote-daily.svg", today,
                    sizes("ONE SIZE", 10));

            if (preorderRepository.count() == 0) {
                LocalDateTime now = LocalDateTime.now();
                // Preorder 1 with demo promo code FORMA10 (-10% = 599 ₽)
                preorderRepository.insert(client.id(), longsleeve.id(), "L", 1, PreorderStatus.NEW,
                        "Размер: L · Подарок", "FORMA10", new BigDecimal("599.00"), new BigDecimal("5391.00"),
                        now.minusDays(1));
                promoCodeRepository.findByCodeIgnoreCase("FORMA10")
                        .map(PromoCode::id)
                        .ifPresent(promoCodeRepository::incrementUsedCount);

                preorderRepository.insert(client.id(), hoodie.id(), "M", 1, PreorderStatus.CONFIRMED,
                        "Размер: M · Прошу связаться перед отправкой", null, BigDecimal.ZERO, new BigDecimal("7490.00"),
                        now.minusDays(5));

                preorderRepository.insert(client.id(), cap.id(), "ONE SIZE", 2, PreorderStatus.READY,
                        "Размер: ONE SIZE", null, BigDecimal.ZERO, new BigDecimal("4980.00"),
                        now.minusDays(3));
            }
            log.info("Демонстрационные данные FORMA v3 (Pure Java + SQL Промокоды) готовы: {} товаров, {} размеров, {} промокодов, {} предзаказов",
                    productRepository.count(), productSizeRepository.count(), promoCodeRepository.count(), preorderRepository.count());
        }
    }

    private Product saveProductWithSizes(Long categoryId, String name, String description, String price,
                                         String color, String imageUrl, LocalDate today,
                                         Map<String, Integer> sizeLimits) {
        int totalStock = sizeLimits.values().stream().mapToInt(Integer::intValue).sum();
        String labels = String.join(", ", sizeLimits.keySet());
        Product p = productRepository.insert(
                categoryId, name, description, new BigDecimal(price), labels, color, totalStock,
                today.minusDays(7), today.plusDays(30), today.plusDays(45), ProductStatus.ACTIVE, imageUrl
        );
        for (Map.Entry<String, Integer> e : sizeLimits.entrySet()) {
            productSizeRepository.insert(p.id(), e.getKey(), e.getValue());
        }
        return p;
    }

    private Map<String, Integer> sizes(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), ((Number) pairs[i + 1]).intValue());
        }
        return map;
    }
}
