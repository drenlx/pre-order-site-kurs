package ru.forma.preorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.forma.preorder.config.AppConfig;
import ru.forma.preorder.config.DataSeeder;
import ru.forma.preorder.config.DatabaseManager;
import ru.forma.preorder.http.FormaHttpServer;
import ru.forma.preorder.repository.CategoryRepository;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.ProductRepository;
import ru.forma.preorder.repository.ProductSizeRepository;
import ru.forma.preorder.repository.PromoCodeRepository;
import ru.forma.preorder.repository.UserRepository;
import ru.forma.preorder.security.JwtService;
import ru.forma.preorder.security.PasswordService;
import ru.forma.preorder.service.AdminUserService;
import ru.forma.preorder.service.AuthService;
import ru.forma.preorder.service.CatalogService;
import ru.forma.preorder.service.PreorderService;
import ru.forma.preorder.service.PromoCodeService;
import ru.forma.preorder.service.ReportService;

import java.io.IOException;

public class PreorderServerApplication {
    private static final Logger log = LoggerFactory.getLogger(PreorderServerApplication.class);

    public record ServerHandle(FormaHttpServer httpServer, DatabaseManager databaseManager) implements AutoCloseable {
        public int port() { return httpServer.getPort(); }

        @Override
        public void close() {
            httpServer.close();
            databaseManager.close();
        }
    }

    public static ServerHandle start(AppConfig config) throws IOException {
        DatabaseManager db = new DatabaseManager(config);

        UserRepository userRepo = new UserRepository(db);
        CategoryRepository categoryRepo = new CategoryRepository(db);
        ProductRepository productRepo = new ProductRepository(db);
        ProductSizeRepository productSizeRepo = new ProductSizeRepository(db);
        PromoCodeRepository promoCodeRepo = new PromoCodeRepository(db);
        PreorderRepository preorderRepo = new PreorderRepository(db);

        PasswordService passwordService = new PasswordService();
        JwtService jwtService = new JwtService(config.jwtSecret(), config.jwtExpirationMs());

        AuthService authService = new AuthService(userRepo, passwordService, jwtService);
        CatalogService catalogService = new CatalogService(db, categoryRepo, productRepo, productSizeRepo, preorderRepo);
        PromoCodeService promoCodeService = new PromoCodeService(promoCodeRepo, preorderRepo);
        PreorderService preorderService = new PreorderService(db, preorderRepo, productRepo, productSizeRepo, userRepo, promoCodeService);
        ReportService reportService = new ReportService(preorderRepo, userRepo, productRepo);
        AdminUserService adminUserService = new AdminUserService(userRepo, preorderRepo);

        new DataSeeder(userRepo, categoryRepo, productRepo, productSizeRepo, promoCodeRepo, preorderRepo, passwordService)
                .seedIfEmpty();

        FormaHttpServer http = new FormaHttpServer(
                config.port(), config.frontendDir(), jwtService,
                authService, catalogService, preorderService, promoCodeService, reportService, adminUserService
        );
        http.start();

        log.info("FORMA v3 (Pure Java 17 без Spring Boot + Поразмерный учёт + SQL Промокоды) запущен на http://localhost:{} [profile={}]",
                http.getPort(), config.profile());
        return new ServerHandle(http, db);
    }

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.fromEnv(args);
        ServerHandle handle = start(config);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Остановка сервера FORMA v3...");
            handle.close();
        }));
    }
}
