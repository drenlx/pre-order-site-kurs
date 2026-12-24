package ru.forma.preorder;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ru.forma.preorder.config.AppConfig;
import ru.forma.preorder.config.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FormaV3IntegrationTest {
    private PreorderServerApplication.ServerHandle server;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        AppConfig cfg = new AppConfig(
                0,
                "test",
                "jdbc:h2:mem:forma_v3_test_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                "",
                "classpath:db/migration/postgresql",
                "test-secret-key-for-forma-v3-pure-java-promocodes-tests-0123456789",
                86_400_000L,
                Path.of("../frontend").toAbsolutePath().normalize()
        );
        server = PreorderServerApplication.start(cfg);
        baseUrl = "http://localhost:" + server.port();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.close();
    }

    private HttpResponse<String> req(String method, String path, Object body, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Accept", "application/json");
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (body != null) {
            String json = JsonMapper.INSTANCE.writeValueAsString(body);
            b.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String login(String email, String password) throws Exception {
        HttpResponse<String> res = req("POST", "/api/auth/login",
                Map.of("email", email, "password", password), null);
        assertEquals(200, res.statusCode(), res.body());
        return JsonMapper.INSTANCE.readTree(res.body()).get("token").asText();
    }

    @Test
    @DisplayName("1. Каталог возвращает поразмерные остатки по каждому товару (product_sizes)")
    void catalogHasPerSizeStock() throws Exception {
        HttpResponse<String> res = req("GET", "/api/products/1", null, null);
        assertEquals(200, res.statusCode());
        JsonNode p = JsonMapper.INSTANCE.readTree(res.body());
        assertEquals("Лонгслив Signal", p.get("name").asText());
        assertEquals(5, p.get("sizes").size());
        // Size L had limit 4 and 1 seeded preorder -> available 3
        boolean foundL = false;
        for (JsonNode s : p.get("sizes")) {
            if ("L".equals(s.get("label").asText())) {
                foundL = true;
                assertEquals(4, s.get("stockLimit").asInt());
                assertEquals(1, s.get("reservedQuantity").asInt());
                assertEquals(3, s.get("availableQuantity").asInt());
            }
        }
        assertTrue(foundL);
    }

    @Test
    @DisplayName("2. Фильтрация каталога по размеру и категории на сервере")
    void filterBySizeAndCategory() throws Exception {
        HttpResponse<String> xs = req("GET", "/api/products?size=XS", null, null);
        assertEquals(200, xs.statusCode());
        assertEquals(3, JsonMapper.INSTANCE.readTree(xs.body()).size());

        HttpResponse<String> catBottomM = req("GET", "/api/products?categoryId=2&size=M", null, null);
        assertEquals(200, catBottomM.statusCode());
        assertEquals(2, JsonMapper.INSTANCE.readTree(catBottomM.body()).size());
    }

    @Test
    @DisplayName("3. Поразмерный предзаказ уменьшает остаток только выбранного размера, не затрагивая другие")
    void perSizePreorderIsolation() throws Exception {
        String token = login("client@forma.store", "client12345");
        HttpResponse<String> order = req("POST", "/api/preorders",
                Map.of("productId", 1, "size", "S", "quantity", 2, "comment", "Тест размера S"), token);
        assertEquals(201, order.statusCode(), order.body());

        JsonNode p = JsonMapper.INSTANCE.readTree(req("GET", "/api/products/1", null, null).body());
        for (JsonNode s : p.get("sizes")) {
            if ("S".equals(s.get("label").asText())) assertEquals(1, s.get("availableQuantity").asInt());
            if ("M".equals(s.get("label").asText())) assertEquals(5, s.get("availableQuantity").asInt());
        }

        // Ordering 2 more of S when only 1 left must fail with 409
        HttpResponse<String> over = req("POST", "/api/preorders",
                Map.of("productId", 1, "size", "S", "quantity", 2), token);
        assertEquals(409, over.statusCode());
    }

    @Test
    @DisplayName("4. Пополнение отдельного размера администратором через API и добавление нового размера")
    void replenishExistingAndNewSize() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        HttpResponse<String> res = req("POST", "/api/admin/products/1/sizes/replenish",
                Map.of("sizeLabel", "XS", "amount", 5), admin);
        assertEquals(200, res.statusCode(), res.body());
        JsonNode p = JsonMapper.INSTANCE.readTree(res.body());
        for (JsonNode s : p.get("sizes")) {
            if ("XS".equals(s.get("label").asText())) assertEquals(7, s.get("stockLimit").asInt());
        }

        HttpResponse<String> addXxl = req("POST", "/api/admin/products/1/sizes/replenish",
                Map.of("sizeLabel", "XXL", "amount", 3), admin);
        assertEquals(200, addXxl.statusCode());
        assertEquals(6, JsonMapper.INSTANCE.readTree(addXxl.body()).get("sizes").size());
    }

    @Test
    @DisplayName("5. Валидация процентного (FORMA10) и фиксированного (WELCOME500) промокода из SQL")
    void validatePercentAndFixedPromoCodes() throws Exception {
        HttpResponse<String> r1 = req("POST", "/api/promocodes/validate",
                Map.of("code", "forma10", "orderAmount", 5990), null);
        assertEquals(200, r1.statusCode(), r1.body());
        JsonNode b1 = JsonMapper.INSTANCE.readTree(r1.body());
        assertTrue(b1.get("valid").asBoolean());
        assertEquals("FORMA10", b1.get("code").asText());
        assertEquals(0, new BigDecimal("599.00").compareTo(b1.get("discountAmount").decimalValue()));
        assertEquals(0, new BigDecimal("5391.00").compareTo(b1.get("finalAmount").decimalValue()));

        HttpResponse<String> r2 = req("POST", "/api/promocodes/validate",
                Map.of("code", "WELCOME500", "orderAmount", 3990), null);
        assertEquals(200, r2.statusCode(), r2.body());
        JsonNode b2 = JsonMapper.INSTANCE.readTree(r2.body());
        assertEquals(0, new BigDecimal("500.00").compareTo(b2.get("discountAmount").decimalValue()));
        assertEquals(0, new BigDecimal("3490.00").compareTo(b2.get("finalAmount").decimalValue()));
    }

    @Test
    @DisplayName("6. Отказ промокода при сумме ниже min_order_amount (DROP20 требует >= 7000 ₽)")
    void promoMinOrderAmountCheck() throws Exception {
        HttpResponse<String> low = req("POST", "/api/promocodes/validate",
                Map.of("code", "DROP20", "orderAmount", 4000), null);
        assertEquals(409, low.statusCode());

        HttpResponse<String> ok = req("POST", "/api/promocodes/validate",
                Map.of("code", "DROP20", "orderAmount", 7490), null);
        assertEquals(200, ok.statusCode());
        assertEquals(0, new BigDecimal("1498.00").compareTo(
                JsonMapper.INSTANCE.readTree(ok.body()).get("discountAmount").decimalValue()));
    }

    @Test
    @DisplayName("7. Оформление предзаказа с промокодом сохраняет скидку и увеличивает used_count в SQL")
    void createPreorderWithPromoCodeIncrementsUsage() throws Exception {
        String token = login("client@forma.store", "client12345");
        String admin = login("admin@forma.store", "admin12345");

        HttpResponse<String> order = req("POST", "/api/preorders",
                Map.of("productId", 3, "size", "L", "quantity", 1, "promoCode", "DROP20", "comment", "Скидка 20%"), token);
        assertEquals(201, order.statusCode(), order.body());
        JsonNode o = JsonMapper.INSTANCE.readTree(order.body());
        assertEquals("DROP20", o.get("promoCode").asText());
        assertEquals(0, new BigDecimal("1498.00").compareTo(o.get("discountAmount").decimalValue()));
        assertEquals(0, new BigDecimal("5992.00").compareTo(o.get("totalPrice").decimalValue()));

        JsonNode promos = JsonMapper.INSTANCE.readTree(req("GET", "/api/admin/promocodes", null, admin).body());
        boolean checked = false;
        for (JsonNode pc : promos) {
            if ("DROP20".equals(pc.get("code").asText())) {
                checked = true;
                assertEquals(1, pc.get("usedCount").asInt());
                assertEquals(49, pc.get("remainingUses").asInt());
            }
        }
        assertTrue(checked);
    }

    @Test
    @DisplayName("8. CRUD промокодов администратором: создание, деактивация (блокирует применение), удаление")
    void adminPromoCodeCrudAndToggle() throws Exception {
        String admin = login("admin@forma.store", "admin12345");

        HttpResponse<String> created = req("POST", "/api/admin/promocodes", Map.of(
                "code", "VIP15",
                "discountType", "PERCENT",
                "discountValue", 15,
                "minOrderAmount", 1000,
                "maxUses", 10,
                "expiresAt", LocalDate.now().plusDays(30).toString()
        ), admin);
        assertEquals(201, created.statusCode(), created.body());
        long id = JsonMapper.INSTANCE.readTree(created.body()).get("id").asLong();

        // Duplicate blocked with 409
        assertEquals(409, req("POST", "/api/admin/promocodes", Map.of(
                "code", "VIP15", "discountType", "PERCENT", "discountValue", 10
        ), admin).statusCode());

        // Toggle inactive -> validate returns 409
        HttpResponse<String> toggled = req("PATCH", "/api/admin/promocodes/" + id + "/toggle", null, admin);
        assertEquals(200, toggled.statusCode());
        assertFalse(JsonMapper.INSTANCE.readTree(toggled.body()).get("active").asBoolean());

        assertEquals(409, req("POST", "/api/promocodes/validate",
                Map.of("code", "VIP15", "orderAmount", 5000), null).statusCode());

        // Delete
        assertEquals(204, req("DELETE", "/api/admin/promocodes/" + id, null, admin).statusCode());
    }

    @Test
    @DisplayName("9. Истекший промокод и промокод с исчерпанным лимитом отклоняются с 409")
    void expiredAndExhaustedPromoRejected() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        String clientToken = login("client@forma.store", "client12345");

        req("POST", "/api/admin/promocodes", Map.of(
                "code", "OLD2020", "discountType", "FIXED", "discountValue", 300,
                "expiresAt", LocalDate.now().minusDays(1).toString()
        ), admin);
        assertEquals(409, req("POST", "/api/promocodes/validate",
                Map.of("code", "OLD2020", "orderAmount", 5000), null).statusCode());

        req("POST", "/api/admin/promocodes", Map.of(
                "code", "ONCE500", "discountType", "FIXED", "discountValue", 500, "maxUses", 1
        ), admin);
        assertEquals(201, req("POST", "/api/preorders",
                Map.of("productId", 2, "size", "M", "quantity", 1, "promoCode", "ONCE500"), clientToken).statusCode());
        assertEquals(409, req("POST", "/api/preorders",
                Map.of("productId", 2, "size", "M", "quantity", 1, "promoCode", "ONCE500"), clientToken).statusCode());
    }

    @Test
    @DisplayName("10. Регистрация, дубликат email (409) и RBAC для /api/admin/promocodes (401/403)")
    void authAndPromoRbac() throws Exception {
        assertEquals(401, req("GET", "/api/admin/promocodes", null, null).statusCode());
        String clientToken = login("client@forma.store", "client12345");
        assertEquals(403, req("GET", "/api/admin/promocodes", null, clientToken).statusCode());

        HttpResponse<String> reg = req("POST", "/api/auth/register",
                Map.of("name", "Тест Клиент", "email", "new@forma.store", "password", "password123"), null);
        assertEquals(201, reg.statusCode());
        assertEquals(409, req("POST", "/api/auth/register",
                Map.of("name", "Тест Клиент", "email", "new@forma.store", "password", "password123"), null).statusCode());
    }

    @Test
    @DisplayName("11. Отмена предзаказа клиентом освобождает остаток конкретного размера")
    void cancelRestoresSizeStock() throws Exception {
        String token = login("client@forma.store", "client12345");
        long id = JsonMapper.INSTANCE.readTree(
                req("POST", "/api/preorders", Map.of("productId", 4, "size", "XL", "quantity", 1), token).body()
        ).get("id").asLong();

        // XL had limit 1 -> now 0 -> second order fails
        assertEquals(409, req("POST", "/api/preorders",
                Map.of("productId", 4, "size", "XL", "quantity", 1), token).statusCode());

        assertEquals(200, req("PATCH", "/api/preorders/" + id + "/cancel", null, token).statusCode());

        // Now XL is back to 1 -> succeeds
        assertEquals(201, req("POST", "/api/preorders",
                Map.of("productId", 4, "size", "XL", "quantity", 1), token).statusCode());
    }

    @Test
    @DisplayName("12. Жизненный цикл статусов заказа администратором и запрет невалидного перехода")
    void adminStatusLifecycle() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        assertEquals(200, req("PATCH", "/api/admin/preorders/1/status", Map.of("status", "CONFIRMED"), admin).statusCode());
        assertEquals(200, req("PATCH", "/api/admin/preorders/1/status", Map.of("status", "READY"), admin).statusCode());
        assertEquals(200, req("PATCH", "/api/admin/preorders/1/status", Map.of("status", "COMPLETED"), admin).statusCode());
        assertEquals(409, req("PATCH", "/api/admin/preorders/1/status", Map.of("status", "CANCELLED"), admin).statusCode());
    }

    @Test
    @DisplayName("13. Создание товара администратором с поразмерной сеткой и отчёт с учётом скидок")
    void adminCreateProductWithSizesAndDiscountedReport() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        Map<String, Object> payload = Map.ofEntries(
                Map.entry("name", "Зип-худи Night"),
                Map.entry("categoryId", 1),
                Map.entry("price", 8900),
                Map.entry("color", "Чёрный"),
                Map.entry("status", "ACTIVE"),
                Map.entry("sizes", List.of(Map.of("label", "M", "stockLimit", 3), Map.of("label", "L", "stockLimit", 4)))
        );
        HttpResponse<String> created = req("POST", "/api/admin/products", payload, admin);
        assertEquals(201, created.statusCode(), created.body());
        JsonNode p = JsonMapper.INSTANCE.readTree(created.body());
        assertEquals(7, p.get("stockLimit").asInt());
        assertEquals(2, p.get("sizes").size());

        // Report reflects discounted totalPrice of preorder #1 (5391 + 7490 + 4980 = 17861)
        JsonNode rep = JsonMapper.INSTANCE.readTree(req("GET", "/api/admin/reports/summary", null, admin).body());
        assertEquals(0, new BigDecimal("17861.00").compareTo(rep.get("totalAmount").decimalValue()));
    }

    @Test
    @DisplayName("14. Прямая JDBC-проверка SQL-таблиц и представлений (promo_codes, v_promo_codes_stats, v_product_size_stock, v_user_preorders)")
    void directJdbcVerificationOfAllSqlViews() throws Exception {
        try (Connection c = server.databaseManager().getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM promo_codes");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(3, rs.getInt(1));
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT code, used_count, total_discount_given FROM v_promo_codes_stats WHERE code = 'FORMA10'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("FORMA10", rs.getString("code"));
                assertEquals(1, rs.getInt("used_count"));
                assertEquals(0, new BigDecimal("599.00").compareTo(rs.getBigDecimal("total_discount_given")));
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM v_product_size_stock");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(29, rs.getInt(1));
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT promo_code, discount_amount, total_price FROM v_user_preorders WHERE preorder_id = 1");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("FORMA10", rs.getString("promo_code"));
                assertEquals(0, new BigDecimal("599.00").compareTo(rs.getBigDecimal("discount_amount")));
                assertEquals(0, new BigDecimal("5391.00").compareTo(rs.getBigDecimal("total_price")));
            }
        }
    }

    @Test
    @DisplayName("15. Пакетное оформление корзины с пороговым и фиксированным промокодом (High #1, #2)")
    void batchPreorderAppliesPromoOnceAndRollsBackOnError() throws Exception {
        String token = login("client@forma.store", "client12345");
        String admin = login("admin@forma.store", "admin12345");

        // 1) Two items of 3990 each (total 7980 >= 7000) qualify for DROP20 (-20% = 1596) and increment used_count ONCE
        Map<String, Object> dropBatch = Map.of(
                "items", List.of(
                        Map.of("productId", 2, "size", "S", "quantity", 1),
                        Map.of("productId", 2, "size", "M", "quantity", 1)
                ),
                "comment", "Пакетный заказ DROP20",
                "promoCode", "DROP20"
        );
        HttpResponse<String> resDrop = req("POST", "/api/preorders/batch", dropBatch, token);
        assertEquals(201, resDrop.statusCode(), resDrop.body());
        JsonNode ordersDrop = JsonMapper.INSTANCE.readTree(resDrop.body());
        assertEquals(2, ordersDrop.size());
        BigDecimal totalDisc = ordersDrop.get(0).get("discountAmount").decimalValue()
                .add(ordersDrop.get(1).get("discountAmount").decimalValue());
        assertEquals(0, new BigDecimal("1596.00").compareTo(totalDisc));

        // 2) Fixed promo WELCOME500 (-500) on 2 different items splits 500 ₽ across items (NOT 500 per item!)
        Map<String, Object> fixedBatch = Map.of(
                "items", List.of(
                        Map.of("productId", 7, "size", "ONE SIZE", "quantity", 1),
                        Map.of("productId", 8, "size", "ONE SIZE", "quantity", 1)
                ),
                "comment", "Пакетный заказ WELCOME500",
                "promoCode", "WELCOME500"
        );
        HttpResponse<String> resFixed = req("POST", "/api/preorders/batch", fixedBatch, token);
        assertEquals(201, resFixed.statusCode(), resFixed.body());
        JsonNode ordersFixed = JsonMapper.INSTANCE.readTree(resFixed.body());
        BigDecimal fixedDiscSum = ordersFixed.get(0).get("discountAmount").decimalValue()
                .add(ordersFixed.get(1).get("discountAmount").decimalValue());
        assertEquals(0, new BigDecimal("500.00").compareTo(fixedDiscSum));

        // Verify used_count incremented by exactly 1 for DROP20 and 1 for WELCOME500
        JsonNode promos = JsonMapper.INSTANCE.readTree(req("GET", "/api/admin/promocodes", null, admin).body());
        for (JsonNode pc : promos) {
            if ("DROP20".equals(pc.get("code").asText())) assertEquals(1, pc.get("usedCount").asInt());
            if ("WELCOME500".equals(pc.get("code").asText())) assertEquals(1, pc.get("usedCount").asInt());
        }

        // 3) Failing second item (insufficient stock) rolls back entire transaction (first item NOT created, used_count unchanged)
        int countBefore = JsonMapper.INSTANCE.readTree(req("GET", "/api/preorders/my", null, token).body()).size();
        Map<String, Object> failingBatch = Map.of(
                "items", List.of(
                        Map.of("productId", 6, "size", "S", "quantity", 1),
                        Map.of("productId", 4, "size", "XL", "quantity", 10)
                ),
                "promoCode", "DROP20"
        );
        assertEquals(409, req("POST", "/api/preorders/batch", failingBatch, token).statusCode());
        int countAfter = JsonMapper.INSTANCE.readTree(req("GET", "/api/preorders/my", null, token).body()).size();
        assertEquals(countBefore, countAfter, "Транзакция должна полностью откатиться при ошибке второй позиции");
    }

    @Test
    @DisplayName("16. Отмена предзаказа возвращает used_count промокода (включая пакетные заказы, Medium #7)")
    void cancelOrderRefundsPromoCodeUsage() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        String clientToken = login("client@forma.store", "client12345");

        // Create single-use promo code
        req("POST", "/api/admin/promocodes", Map.of(
                "code", "SINGLE1", "discountType", "FIXED", "discountValue", 400, "maxUses", 1
        ), admin);

        // Place order with SINGLE1 -> exhausted (cannot be used again)
        long orderId = JsonMapper.INSTANCE.readTree(
                req("POST", "/api/preorders", Map.of("productId", 2, "size", "M", "quantity", 1, "promoCode", "SINGLE1"), clientToken).body()
        ).get("id").asLong();
        assertEquals(409, req("POST", "/api/promocodes/validate", Map.of("code", "SINGLE1", "orderAmount", 3990), null).statusCode());

        // Cancel order -> SINGLE1 usage refunded and works again!
        assertEquals(200, req("PATCH", "/api/preorders/" + orderId + "/cancel", null, clientToken).statusCode());
        assertEquals(200, req("POST", "/api/promocodes/validate", Map.of("code", "SINGLE1", "orderAmount", 3990), null).statusCode());

        // Batch order with 2 items using SINGLE1: cancelling only 1 item must NOT refund yet; cancelling both DOES refund
        JsonNode batch = JsonMapper.INSTANCE.readTree(
                req("POST", "/api/preorders/batch", Map.of(
                        "items", List.of(
                                Map.of("productId", 2, "size", "S", "quantity", 1),
                                Map.of("productId", 2, "size", "L", "quantity", 1)
                        ),
                        "promoCode", "SINGLE1"
                ), clientToken).body()
        );
        long id1 = batch.get(0).get("id").asLong();
        long id2 = batch.get(1).get("id").asLong();

        assertEquals(200, req("PATCH", "/api/preorders/" + id1 + "/cancel", null, clientToken).statusCode());
        assertEquals(409, req("POST", "/api/promocodes/validate", Map.of("code", "SINGLE1", "orderAmount", 3990), null).statusCode());

        assertEquals(200, req("PATCH", "/api/preorders/" + id2 + "/cancel", null, clientToken).statusCode());
        assertEquals(200, req("POST", "/api/promocodes/validate", Map.of("code", "SINGLE1", "orderAmount", 3990), null).statusCode());
    }

    @Test
    @DisplayName("17. Запрет удаления промокода, уже использованного в предзаказах (409 Conflict, Medium #7)")
    void usedPromoCodeCannotBeDeleted() throws Exception {
        String admin = login("admin@forma.store", "admin12345");

        // FORMA10 (id=1) is already used in seeded preorder #1 -> DELETE must return 409
        HttpResponse<String> delUsed = req("DELETE", "/api/admin/promocodes/1", null, admin);
        assertEquals(409, delUsed.statusCode(), delUsed.body());

        // Unused promo code can still be deleted (204)
        long freshId = JsonMapper.INSTANCE.readTree(
                req("POST", "/api/admin/promocodes", Map.of(
                        "code", "UNUSED10", "discountType", "PERCENT", "discountValue", 10
                ), admin).body()
        ).get("id").asLong();
        assertEquals(204, req("DELETE", "/api/admin/promocodes/" + freshId, null, admin).statusCode());
    }

    @Test
    @DisplayName("18. Создание товара с размерами через пробел, с явными остатками S:3 и валидация длин (400 вместо 500)")
    void createProductFlexibleSizesAndValidation() throws Exception {
        String admin = login("admin@forma.store", "admin12345");

        // Space-separated sizes + ONE SIZE
        HttpResponse<String> spaceRes = req("POST", "/api/admin/products", Map.of(
                "name", "Свитшот Space", "categoryId", 1, "price", 6900,
                "size", "XS S M L XL", "stockLimit", 10, "status", "ACTIVE"
        ), admin);
        assertEquals(201, spaceRes.statusCode(), spaceRes.body());
        JsonNode p1 = JsonMapper.INSTANCE.readTree(spaceRes.body());
        assertEquals(5, p1.get("sizes").size());
        assertEquals(10, p1.get("stockLimit").asInt());

        // Explicit per-size counts syntax S:3, M:5, L:2
        HttpResponse<String> kvRes = req("POST", "/api/admin/products", Map.of(
                "name", "Куртка PerSize", "categoryId", 1, "price", 12900,
                "size", "S:3, M:5, L:2", "stockLimit", 0, "status", "ACTIVE"
        ), admin);
        assertEquals(201, kvRes.statusCode(), kvRes.body());
        JsonNode p2 = JsonMapper.INSTANCE.readTree(kvRes.body());
        assertEquals(10, p2.get("stockLimit").asInt());
        assertEquals(3, p2.get("sizes").get(0).get("stockLimit").asInt());
        assertEquals(5, p2.get("sizes").get(1).get("stockLimit").asInt());
        assertEquals(2, p2.get("sizes").get(2).get("stockLimit").asInt());

        // Overlong single size label (>20 chars) -> 400 Bad Request, NOT 500
        HttpResponse<String> badSize = req("POST", "/api/admin/products", Map.of(
                "name", "Ошибка размера", "categoryId", 1, "price", 5000,
                "size", "VERY_LONG_INVALID_SIZE_LABEL_12345", "stockLimit", 5, "status", "ACTIVE"
        ), admin);
        assertEquals(400, badSize.statusCode(), badSize.body());
    }

    @Test
    @DisplayName("19. Загрузка фото товара с компьютера (POST /api/admin/uploads) и раздача по GET")
    void adminCanUploadProductImageAndFetchIt() throws Exception {
        String admin = login("admin@forma.store", "admin12345");
        String clientToken = login("client@forma.store", "client12345");

        // 1x1 transparent PNG in base64
        String pngDataUrl = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

        // Non-admin blocked (403)
        assertEquals(403, req("POST", "/api/admin/uploads",
                Map.of("filename", "photo.png", "dataUrl", pngDataUrl), clientToken).statusCode());

        // Unsupported MIME blocked (400)
        assertEquals(400, req("POST", "/api/admin/uploads",
                Map.of("filename", "hack.txt", "dataUrl", "data:text/plain;base64,SGVsbG8="), admin).statusCode());

        // Valid PNG upload succeeds (201) and is served via HTTP GET (200 image/png)
        HttpResponse<String> up = req("POST", "/api/admin/uploads",
                Map.of("filename", "coat.png", "dataUrl", pngDataUrl), admin);
        assertEquals(201, up.statusCode(), up.body());
        String url = JsonMapper.INSTANCE.readTree(up.body()).get("url").asText();
        assertTrue(url.startsWith("assets/uploads/prod-") && url.endsWith(".png"));

        HttpResponse<byte[]> fetched = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/" + url)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray()
        );
        assertEquals(200, fetched.statusCode());
        assertEquals("image/png", fetched.headers().firstValue("Content-Type").orElse(""));
        assertTrue(fetched.body().length > 20);

        // Clean up test file
        java.nio.file.Files.deleteIfExists(Path.of("../frontend").toAbsolutePath().normalize().resolve(url));
    }
}
