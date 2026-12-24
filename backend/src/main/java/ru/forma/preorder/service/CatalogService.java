package ru.forma.preorder.service;

import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.Product;
import ru.forma.preorder.model.ProductSize;
import ru.forma.preorder.model.enums.ProductStatus;
import ru.forma.preorder.repository.CategoryRepository;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.ProductRepository;
import ru.forma.preorder.repository.ProductSizeRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CatalogService {
    private final DatabaseManager db;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductSizeRepository productSizeRepository;
    private final PreorderRepository preorderRepository;

    public CatalogService(DatabaseManager db,
                          CategoryRepository categoryRepository,
                          ProductRepository productRepository,
                          ProductSizeRepository productSizeRepository,
                          PreorderRepository preorderRepository) {
        this.db = db;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.productSizeRepository = productSizeRepository;
        this.preorderRepository = preorderRepository;
    }

    public List<Dtos.CategoryResponse> getCategories() {
        return categoryRepository.findAll().stream().map(Dtos.CategoryResponse::from).toList();
    }

    public List<Dtos.ProductResponse> getProducts(Long categoryId, String sizeFilter, String search,
                                                  ProductStatus status, boolean includeInactive) {
        Map<Long, List<ProductSize>> allSizes = productSizeRepository.findAllGroupedByProductId();
        Map<String, int[]> stockStats = preorderRepository.sumStockStatsByProductAndSize();
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        String cleanSize = sizeFilter == null ? "" : sizeFilter.trim().toUpperCase(Locale.ROOT);

        return productRepository.findAllOrderByIdAsc().stream()
                .filter(p -> includeInactive || p.status() != ProductStatus.INACTIVE)
                .filter(p -> categoryId == null || categoryId.equals(p.categoryId()))
                .filter(p -> status == null || p.status() == status)
                .filter(p -> query.isEmpty() || matchesSearch(p, query))
                .map(p -> toResponse(p, allSizes.getOrDefault(p.id(), List.of()), stockStats))
                .filter(resp -> cleanSize.isEmpty() || resp.sizes().stream()
                        .anyMatch(s -> s.label().equalsIgnoreCase(cleanSize) && s.availableQuantity() > 0))
                .toList();
    }

    public Dtos.ProductResponse getProduct(Long id) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Товар с id=" + id + " не найден"));
        List<ProductSize> sizes = productSizeRepository.findByProductId(id);
        Map<String, int[]> stats = preorderRepository.sumStockStatsByProductAndSize();
        return toResponse(p, sizes, stats);
    }

    public Dtos.ProductResponse createProduct(Dtos.ProductRequest req) {
        validateProductRequest(req);
        return db.inTransaction(() -> {
            categoryRepository.findById(req.categoryId())
                    .orElseThrow(() -> ApiException.notFound("Категория с id=" + req.categoryId() + " не найдена"));

            Map<String, Integer> sizeMap = extractSizeLimits(req);
            int totalStock = sizeMap.values().stream().mapToInt(Integer::intValue).sum();
            String sizeLabels = truncateSizeSummary(String.join(", ", sizeMap.keySet()));

            Product saved = productRepository.insert(
                    req.categoryId(),
                    req.name().trim(),
                    trimOrNull(req.description()),
                    req.price(),
                    sizeLabels,
                    trimOrNull(req.color()),
                    totalStock,
                    req.preorderStartDate(),
                    req.preorderEndDate(),
                    req.arrivalDate(),
                    req.status() == null ? ProductStatus.ACTIVE : req.status(),
                    trimOrNull(req.imageUrl())
            );

            for (Map.Entry<String, Integer> entry : sizeMap.entrySet()) {
                productSizeRepository.insert(saved.id(), entry.getKey(), entry.getValue());
            }
            return getProduct(saved.id());
        });
    }

    public Dtos.ProductResponse updateProduct(Long id, Dtos.ProductRequest req) {
        validateProductRequest(req);
        return db.inTransaction(() -> {
            productRepository.findById(id)
                    .orElseThrow(() -> ApiException.notFound("Товар с id=" + id + " не найден"));
            categoryRepository.findById(req.categoryId())
                    .orElseThrow(() -> ApiException.notFound("Категория с id=" + req.categoryId() + " не найдена"));

            Map<String, Integer> sizeMap = extractSizeLimits(req);
            int totalStock = sizeMap.values().stream().mapToInt(Integer::intValue).sum();
            String sizeLabels = truncateSizeSummary(String.join(", ", sizeMap.keySet()));

            productRepository.update(
                    id,
                    req.categoryId(),
                    req.name().trim(),
                    trimOrNull(req.description()),
                    req.price(),
                    sizeLabels,
                    trimOrNull(req.color()),
                    totalStock,
                    req.preorderStartDate(),
                    req.preorderEndDate(),
                    req.arrivalDate(),
                    req.status() == null ? ProductStatus.ACTIVE : req.status(),
                    trimOrNull(req.imageUrl())
            );

            productSizeRepository.deleteByProductId(id);
            for (Map.Entry<String, Integer> entry : sizeMap.entrySet()) {
                productSizeRepository.insert(id, entry.getKey(), entry.getValue());
            }
            return getProduct(id);
        });
    }

    public synchronized Dtos.ProductResponse replenishSize(Long productId, Dtos.ReplenishSizeRequest req) {
        if (req == null || req.sizeLabel() == null || req.sizeLabel().isBlank()) {
            throw ApiException.badRequest("Укажите размер для пополнения");
        }
        if (req.amount() == null || req.amount() == 0) {
            throw ApiException.badRequest("Укажите ненулевое изменение количества");
        }
        return db.inTransaction(() -> {
            productRepository.findById(productId)
                    .orElseThrow(() -> ApiException.notFound("Товар с id=" + productId + " не найден"));

            String label = req.sizeLabel().trim().toUpperCase(Locale.ROOT);
            ProductSize existing = productSizeRepository.findByProductIdAndSizeLabelIgnoreCase(productId, label).orElse(null);
            if (existing == null) {
                if (req.amount() < 0) {
                    throw ApiException.badRequest("Нельзя создать новый размер с отрицательным количеством");
                }
                productSizeRepository.insert(productId, label, req.amount());
            } else {
                int nextLimit = existing.stockLimit() + req.amount();
                if (nextLimit < 0) {
                    throw ApiException.conflict("Итоговый лимит размера «" + label + "» не может быть меньше 0");
                }
                productSizeRepository.updateStockLimit(existing.id(), nextLimit);
            }
            productSizeRepository.syncProductSummary(productId);
            return getProduct(productId);
        });
    }

    public void deleteProduct(Long id) {
        productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Товар с id=" + id + " не найден"));
        if (preorderRepository.existsByProductId(id)) {
            throw ApiException.conflict("Невозможно удалить товар, по которому уже оформлены предзаказы. Переведите его в статус «Неактивен».");
        }
        productRepository.deleteById(id);
    }

    private Map<String, Integer> extractSizeLimits(Dtos.ProductRequest req) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (req.sizes() != null && !req.sizes().isEmpty()) {
            for (Dtos.SizeStockRequest s : req.sizes()) {
                if (s == null || s.label() == null || s.label().isBlank()) continue;
                String label = validateSizeLabel(s.label());
                int lim = s.stockLimit() == null ? 0 : Math.max(0, s.stockLimit());
                result.put(label, lim);
            }
        }
        if (result.isEmpty()) {
            int fallback = req.stockLimit() == null ? 0 : Math.max(0, req.stockLimit());
            String raw = (req.size() == null || req.size().isBlank()) ? "ONE SIZE" : req.size().trim();
            String normalized = raw.replaceAll("(?i)\\bONE\\s+SIZE\\b", "ONE_SIZE");
            String[] tokens = normalized.contains(",") || normalized.contains(";") || normalized.contains("/")
                    ? normalized.split("[,;/]+")
                    : normalized.split("\\s+");

            List<String> labelsWithoutCounts = new ArrayList<>();
            boolean hasExplicitCounts = false;
            for (String tok : tokens) {
                String t = tok.trim();
                if (t.isEmpty()) continue;
                if (t.contains(":") || t.contains("=")) {
                    String[] kv = t.split("[:=]", 2);
                    String label = validateSizeLabel(kv[0].replace("ONE_SIZE", "ONE SIZE"));
                    int cnt;
                    try {
                        cnt = Math.max(0, Integer.parseInt(kv[1].trim()));
                    } catch (NumberFormatException e) {
                        throw ApiException.validation("Ошибка валидации размеров",
                                Map.of("size", "Некорректное количество для размера «" + label + "»"));
                    }
                    result.put(label, cnt);
                    hasExplicitCounts = true;
                } else {
                    String label = validateSizeLabel(t.replace("ONE_SIZE", "ONE SIZE"));
                    if (!labelsWithoutCounts.contains(label)) {
                        labelsWithoutCounts.add(label);
                    }
                }
            }

            if (!hasExplicitCounts) {
                if (labelsWithoutCounts.isEmpty()) labelsWithoutCounts.add("ONE SIZE");
                int base = fallback / labelsWithoutCounts.size();
                int rem = fallback % labelsWithoutCounts.size();
                for (int i = 0; i < labelsWithoutCounts.size(); i++) {
                    result.put(labelsWithoutCounts.get(i), base + (i < rem ? 1 : 0));
                }
            } else {
                for (String label : labelsWithoutCounts) {
                    result.putIfAbsent(label, 0);
                }
            }
        }
        return result;
    }

    private String validateSizeLabel(String raw) {
        String label = raw.trim().toUpperCase(Locale.ROOT);
        if (label.isEmpty()) {
            throw ApiException.validation("Ошибка валидации размеров", Map.of("size", "Название размера не может быть пустым"));
        }
        if (label.length() > 20) {
            throw ApiException.validation("Ошибка валидации размеров",
                    Map.of("size", "Название одного размера не может превышать 20 символов (разделяйте размеры запятой или пробелом)"));
        }
        return label;
    }

    private String truncateSizeSummary(String labels) {
        if (labels == null || labels.isBlank()) return "ONE SIZE";
        return labels.length() <= 50 ? labels : labels.substring(0, 50);
    }

    private void validateProductRequest(Dtos.ProductRequest req) {
        if (req == null) throw ApiException.badRequest("Тело запроса не заполнено");
        Map<String, String> errors = new LinkedHashMap<>();
        if (req.name() == null || req.name().isBlank()) {
            errors.put("name", "Название товара обязательно");
        } else if (req.name().trim().length() > 200) {
            errors.put("name", "Название товара не может превышать 200 символов");
        }
        if (req.categoryId() == null) errors.put("categoryId", "Категория обязательна");
        if (req.price() == null || req.price().compareTo(BigDecimal.ZERO) <= 0) {
            errors.put("price", "Цена должна быть больше нуля");
        }
        if (req.stockLimit() != null && req.stockLimit() < 0) {
            errors.put("stockLimit", "Лимит предзаказа не может быть отрицательным");
        }
        if (req.color() != null && req.color().trim().length() > 50) {
            errors.put("color", "Цвет не может превышать 50 символов");
        }
        if (req.imageUrl() != null && req.imageUrl().trim().length() > 500) {
            errors.put("imageUrl", "Ссылка на изображение не может превышать 500 символов");
        }
        if (req.preorderStartDate() != null && req.preorderEndDate() != null && req.preorderEndDate().isBefore(req.preorderStartDate())) {
            errors.put("preorderEndDate", "Дата окончания предзаказа не может быть раньше даты начала");
        }
        if (req.preorderEndDate() != null && req.arrivalDate() != null && req.arrivalDate().isBefore(req.preorderEndDate())) {
            errors.put("arrivalDate", "Дата поступления не может быть раньше окончания предзаказа");
        }
        if (!errors.isEmpty()) throw ApiException.validation("Ошибка валидации данных товара", errors);
    }

    private boolean matchesSearch(Product p, String query) {
        return (p.name() != null && p.name().toLowerCase(Locale.ROOT).contains(query))
                || (p.description() != null && p.description().toLowerCase(Locale.ROOT).contains(query))
                || (p.color() != null && p.color().toLowerCase(Locale.ROOT).contains(query))
                || (p.categoryName() != null && p.categoryName().toLowerCase(Locale.ROOT).contains(query));
    }

    private Dtos.ProductResponse toResponse(Product p, List<ProductSize> sizes, Map<String, int[]> stats) {
        List<Dtos.SizeStockResponse> sizeRows = new ArrayList<>();
        for (ProductSize s : sizes) {
            String key = p.id() + "::" + s.sizeLabel().toUpperCase(Locale.ROOT);
            int[] st = stats.getOrDefault(key, new int[]{0, 0});
            int available = Math.max(0, s.stockLimit() - st[0] - st[1]);
            sizeRows.add(new Dtos.SizeStockResponse(s.id(), s.sizeLabel(), s.stockLimit(), st[0], st[1], available));
        }
        return Dtos.ProductResponse.from(p, sizeRows);
    }

    private String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
