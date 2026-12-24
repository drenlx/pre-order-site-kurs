package ru.forma.preorder.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.forma.preorder.config.JsonMapper;
import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.exception.ApiException;
import ru.forma.preorder.model.enums.PreorderStatus;
import ru.forma.preorder.model.enums.ProductStatus;
import ru.forma.preorder.model.enums.Role;
import ru.forma.preorder.security.AuthPrincipal;
import ru.forma.preorder.security.JwtService;
import ru.forma.preorder.service.AdminUserService;
import ru.forma.preorder.service.AuthService;
import ru.forma.preorder.service.CatalogService;
import ru.forma.preorder.service.PreorderService;
import ru.forma.preorder.service.PromoCodeService;
import ru.forma.preorder.service.ReportService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FormaHttpServer implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(FormaHttpServer.class);

    private final HttpServer server;
    private final ExecutorService executor;
    private final Path frontendDir;
    private final JwtService jwtService;
    private final AuthService authService;
    private final CatalogService catalogService;
    private final PreorderService preorderService;
    private final PromoCodeService promoCodeService;
    private final ReportService reportService;
    private final AdminUserService adminUserService;

    public FormaHttpServer(int port, Path frontendDir, JwtService jwtService,
                           AuthService authService, CatalogService catalogService,
                           PreorderService preorderService, PromoCodeService promoCodeService,
                           ReportService reportService, AdminUserService adminUserService) throws IOException {
        this.frontendDir = frontendDir;
        this.jwtService = jwtService;
        this.authService = authService;
        this.catalogService = catalogService;
        this.preorderService = preorderService;
        this.promoCodeService = promoCodeService;
        this.reportService = reportService;
        this.adminUserService = adminUserService;

        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.executor = Executors.newFixedThreadPool(16);
        this.server.setExecutor(this.executor);
        this.server.createContext("/api/", this::handleApi);
        this.server.createContext("/", this::handleStatic);
    }

    public void start() { server.start(); }

    public int getPort() { return server.getAddress().getPort(); }

    @Override
    public void close() {
        server.stop(1);
        executor.shutdownNow();
    }

    private void handleApi(HttpExchange ex) throws IOException {
        addCorsHeaders(ex);
        String method = ex.getRequestMethod().toUpperCase();
        if ("OPTIONS".equals(method)) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }

        String path = ex.getRequestURI().getPath();
        Map<String, String> query = parseQuery(ex.getRequestURI().getRawQuery());

        try {
            // Auth
            if ("POST".equals(method) && "/api/auth/register".equals(path)) {
                sendJson(ex, 201, authService.register(readJson(ex, Dtos.RegisterRequest.class)));
                return;
            }
            if ("POST".equals(method) && "/api/auth/login".equals(path)) {
                sendJson(ex, 200, authService.login(readJson(ex, Dtos.LoginRequest.class)));
                return;
            }
            if ("GET".equals(method) && "/api/auth/me".equals(path)) {
                AuthPrincipal user = requireAuth(ex);
                sendJson(ex, 200, authService.currentUser(user.id()));
                return;
            }

            // Public Catalog & Promo validation
            if ("GET".equals(method) && "/api/categories".equals(path)) {
                sendJson(ex, 200, catalogService.getCategories());
                return;
            }
            if ("GET".equals(method) && "/api/products".equals(path)) {
                Long catId = parseLongOrNull(query.get("categoryId"));
                ProductStatus status = parseEnumOrNull(ProductStatus.class, query.get("status"), "статус товара");
                sendJson(ex, 200, catalogService.getProducts(catId, query.get("size"), query.get("search"), status, false));
                return;
            }
            if ("GET".equals(method) && path.startsWith("/api/products/")) {
                Long id = parsePathId(path, "/api/products/");
                sendJson(ex, 200, catalogService.getProduct(id));
                return;
            }
            if ("POST".equals(method) && "/api/promocodes/validate".equals(path)) {
                Dtos.PromoValidateRequest req = readJson(ex, Dtos.PromoValidateRequest.class);
                sendJson(ex, 200, promoCodeService.validateForPreview(req));
                return;
            }

            // Authenticated User Preorders
            if ("GET".equals(method) && "/api/preorders/my".equals(path)) {
                AuthPrincipal user = requireAuth(ex);
                sendJson(ex, 200, preorderService.getMyPreorders(user.id()));
                return;
            }
            if ("POST".equals(method) && "/api/preorders".equals(path)) {
                AuthPrincipal user = requireAuth(ex);
                Dtos.PreorderCreateRequest req = readJson(ex, Dtos.PreorderCreateRequest.class);
                sendJson(ex, 201, preorderService.createPreorder(user.id(), req));
                return;
            }
            if ("POST".equals(method) && "/api/preorders/batch".equals(path)) {
                AuthPrincipal user = requireAuth(ex);
                Dtos.PreorderBatchRequest req = readJson(ex, Dtos.PreorderBatchRequest.class);
                sendJson(ex, 201, preorderService.createBatchPreorders(user.id(), req));
                return;
            }
            if ("PATCH".equals(method) && path.startsWith("/api/preorders/") && path.endsWith("/cancel")) {
                AuthPrincipal user = requireAuth(ex);
                Long id = parseMiddleId(path, "/api/preorders/", "/cancel");
                sendJson(ex, 200, preorderService.cancelMyPreorder(user.id(), id));
                return;
            }

            // Admin Endpoints
            if (path.startsWith("/api/admin/")) {
                requireAdmin(ex);

                if ("GET".equals(method) && "/api/admin/products".equals(path)) {
                    sendJson(ex, 200, catalogService.getProducts(null, null, null, null, true));
                    return;
                }
                if ("POST".equals(method) && "/api/admin/products".equals(path)) {
                    sendJson(ex, 201, catalogService.createProduct(readJson(ex, Dtos.ProductRequest.class)));
                    return;
                }
                if ("POST".equals(method) && path.startsWith("/api/admin/products/") && path.endsWith("/sizes/replenish")) {
                    Long id = parseMiddleId(path, "/api/admin/products/", "/sizes/replenish");
                    sendJson(ex, 200, catalogService.replenishSize(id, readJson(ex, Dtos.ReplenishSizeRequest.class)));
                    return;
                }
                if ("PUT".equals(method) && path.startsWith("/api/admin/products/")) {
                    Long id = parsePathId(path, "/api/admin/products/");
                    sendJson(ex, 200, catalogService.updateProduct(id, readJson(ex, Dtos.ProductRequest.class)));
                    return;
                }
                if ("DELETE".equals(method) && path.startsWith("/api/admin/products/")) {
                    Long id = parsePathId(path, "/api/admin/products/");
                    catalogService.deleteProduct(id);
                    ex.sendResponseHeaders(204, -1);
                    ex.close();
                    return;
                }
                if ("GET".equals(method) && "/api/admin/preorders".equals(path)) {
                    PreorderStatus status = parseEnumOrNull(PreorderStatus.class, query.get("status"), "статус предзаказа");
                    sendJson(ex, 200, preorderService.getAllPreorders(status));
                    return;
                }
                if ("PATCH".equals(method) && path.startsWith("/api/admin/preorders/") && path.endsWith("/status")) {
                    Long id = parseMiddleId(path, "/api/admin/preorders/", "/status");
                    Dtos.PreorderStatusRequest req = readJson(ex, Dtos.PreorderStatusRequest.class);
                    sendJson(ex, 200, preorderService.updateStatus(id, req == null ? null : req.status()));
                    return;
                }
                if ("GET".equals(method) && "/api/admin/users".equals(path)) {
                    sendJson(ex, 200, adminUserService.getAll());
                    return;
                }
                if ("GET".equals(method) && "/api/admin/reports/summary".equals(path)) {
                    sendJson(ex, 200, reportService.getSummary(parseDateOrNull(query.get("from")), parseDateOrNull(query.get("to"))));
                    return;
                }
                // Admin Promo Codes
                if ("GET".equals(method) && "/api/admin/promocodes".equals(path)) {
                    sendJson(ex, 200, promoCodeService.getAll());
                    return;
                }
                if ("POST".equals(method) && "/api/admin/promocodes".equals(path)) {
                    sendJson(ex, 201, promoCodeService.create(readJson(ex, Dtos.PromoCodeCreateRequest.class)));
                    return;
                }
                if ("PATCH".equals(method) && path.startsWith("/api/admin/promocodes/") && path.endsWith("/toggle")) {
                    Long id = parseMiddleId(path, "/api/admin/promocodes/", "/toggle");
                    sendJson(ex, 200, promoCodeService.toggleActive(id));
                    return;
                }
                if ("DELETE".equals(method) && path.startsWith("/api/admin/promocodes/")) {
                    Long id = parsePathId(path, "/api/admin/promocodes/");
                    promoCodeService.delete(id);
                    ex.sendResponseHeaders(204, -1);
                    ex.close();
                    return;
                }
                if ("POST".equals(method) && "/api/admin/uploads".equals(path)) {
                    Dtos.ImageUploadRequest req = readJson(ex, Dtos.ImageUploadRequest.class);
                    sendJson(ex, 201, handleImageUpload(req));
                    return;
                }
            }

            throw ApiException.notFound("Маршрут не найден: " + method + " " + path);
        } catch (ApiException e) {
            sendJson(ex, e.getStatus(), new Dtos.ApiError(
                    LocalDateTime.now(), e.getStatus(), e.getError(), e.getMessage(), e.getDetails()));
        } catch (JsonProcessingException e) {
            sendJson(ex, 400, new Dtos.ApiError(
                    LocalDateTime.now(), 400, "Bad Request", "Некорректный формат JSON в теле запроса", null));
        } catch (Exception e) {
            log.error("Ошибка обработки запроса {} {}", method, path, e);
            sendJson(ex, 500, new Dtos.ApiError(
                    LocalDateTime.now(), 500, "Internal Server Error", "Внутренняя ошибка сервера", null));
        }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod()) && !"HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(405, -1);
            ex.close();
            return;
        }
        String rawPath = ex.getRequestURI().getPath();
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            rawPath = "/index.html";
        }
        String decoded = URLDecoder.decode(rawPath, StandardCharsets.UTF_8);
        Path target = frontendDir.resolve(decoded.startsWith("/") ? decoded.substring(1) : decoded).normalize();
        if (!target.startsWith(frontendDir) || !Files.exists(target) || Files.isDirectory(target)) {
            byte[] notFound = "404 Not Found".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(404, notFound.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(notFound); }
            return;
        }

        byte[] content = Files.readAllBytes(target);
        ex.getResponseHeaders().set("Content-Type", contentType(target.getFileName().toString()));
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        if ("HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            ex.close();
            return;
        }
        ex.sendResponseHeaders(200, content.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(content); }
    }

    private AuthPrincipal requireAuth(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Требуется авторизация");
        }
        Optional<AuthPrincipal> principal = jwtService.parseToken(auth.substring(7).trim());
        return principal.orElseThrow(() -> ApiException.unauthorized("Недействительный или просроченный токен"));
    }

    private AuthPrincipal requireAdmin(HttpExchange ex) {
        AuthPrincipal principal = requireAuth(ex);
        if (principal.role() != Role.ADMIN) {
            throw ApiException.forbidden("Недостаточно прав для выполнения операции");
        }
        return principal;
    }

    private <T> T readJson(HttpExchange ex, Class<T> clazz) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            byte[] bytes = is.readAllBytes();
            if (bytes.length == 0) return null;
            return JsonMapper.INSTANCE.readValue(bytes, clazz);
        }
    }

    private void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] body = JsonMapper.INSTANCE.writeValueAsBytes(payload);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(body); }
    }

    private void addCorsHeaders(HttpExchange ex) {
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Authorization, Content-Type, Accept");
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                if (!val.isBlank()) map.put(key, val);
            }
        }
        return map;
    }

    private Long parsePathId(String path, String prefix) {
        String tail = path.substring(prefix.length());
        if (tail.contains("/")) throw ApiException.badRequest("Некорректный идентификатор в URL");
        try { return Long.parseLong(tail); } catch (NumberFormatException e) { throw ApiException.badRequest("Идентификатор должен быть числом"); }
    }

    private Long parseMiddleId(String path, String prefix, String suffix) {
        String mid = path.substring(prefix.length(), path.length() - suffix.length());
        try { return Long.parseLong(mid); } catch (NumberFormatException e) { throw ApiException.badRequest("Идентификатор должен быть числом"); }
    }

    private Long parseLongOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        try { return Long.parseLong(value.trim()); } catch (NumberFormatException e) { throw ApiException.badRequest("Некорректный числовой параметр: " + value); }
    }

    private LocalDate parseDateOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value.trim()); } catch (DateTimeParseException e) { throw ApiException.badRequest("Некорректный формат даты: " + value); }
    }

    private <E extends Enum<E>> E parseEnumOrNull(Class<E> type, String value, String label) {
        if (value == null || value.isBlank()) return null;
        try { return Enum.valueOf(type, value.trim().toUpperCase()); } catch (IllegalArgumentException e) { throw ApiException.badRequest("Некорректный параметр (" + label + "): " + value); }
    }

    private Dtos.ImageUploadResponse handleImageUpload(Dtos.ImageUploadRequest req) throws IOException {
        if (req == null || req.dataUrl() == null || req.dataUrl().isBlank()) {
            throw ApiException.badRequest("Файл изображения не передан");
        }
        String dataUrl = req.dataUrl().trim();
        if (!dataUrl.startsWith("data:") || !dataUrl.contains(";base64,")) {
            throw ApiException.badRequest("Некорректный формат изображения (ожидается base64 data URL)");
        }
        int commaIdx = dataUrl.indexOf(";base64,");
        String mime = dataUrl.substring(5, commaIdx).toLowerCase();
        String ext = switch (mime) {
            case "image/png" -> ".png";
            case "image/jpeg", "image/jpg" -> ".jpg";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            case "image/svg+xml" -> ".svg";
            default -> throw ApiException.badRequest("Неподдерживаемый формат файла: " + mime + ". Разрешены PNG, JPG, WEBP, GIF, SVG.");
        };

        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataUrl.substring(commaIdx + 8));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Повреждённые данные base64 изображения");
        }
        if (bytes.length == 0) {
            throw ApiException.badRequest("Пустой файл изображения");
        }
        if (bytes.length > 5 * 1024 * 1024) {
            throw ApiException.badRequest("Файл слишком большой (максимум 5 МБ)");
        }

        Path uploadsDir = frontendDir.resolve("assets").resolve("uploads").normalize();
        if (!uploadsDir.startsWith(frontendDir)) {
            throw ApiException.forbidden("Недопустимый каталог загрузки");
        }
        Files.createDirectories(uploadsDir);

        String safeName = "prod-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8) + ext;
        Path target = uploadsDir.resolve(safeName).normalize();
        Files.write(target, bytes);
        return new Dtos.ImageUploadResponse("assets/uploads/" + safeName, safeName, bytes.length);
    }

    private String contentType(String filename) {
        String f = filename.toLowerCase();
        if (f.endsWith(".html")) return "text/html; charset=utf-8";
        if (f.endsWith(".css")) return "text/css; charset=utf-8";
        if (f.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (f.endsWith(".svg")) return "image/svg+xml";
        if (f.endsWith(".png")) return "image/png";
        if (f.endsWith(".jpg") || f.endsWith(".jpeg")) return "image/jpeg";
        if (f.endsWith(".webp")) return "image/webp";
        if (f.endsWith(".gif")) return "image/gif";
        if (f.endsWith(".json")) return "application/json; charset=utf-8";
        if (f.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }
}
