package ru.forma.preorder.config;

import java.nio.file.Path;

public record AppConfig(
        int port,
        String profile,
        String dbUrl,
        String dbUsername,
        String dbPassword,
        String flywayLocation,
        String jwtSecret,
        long jwtExpirationMs,
        Path frontendDir
) {
    public static AppConfig fromEnv(String[] args) {
        String profile = env("DB_PROFILE", env("APP_PROFILE", "mysql")).toLowerCase();
        int port = Integer.parseInt(env("SERVER_PORT", "8080"));
        for (String arg : args) {
            if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            } else if (arg.startsWith("--profile=")) {
                profile = arg.substring("--profile=".length()).toLowerCase();
            }
        }

        String dbUrl;
        String dbUser;
        String dbPass;
        String flywayLoc;

        switch (profile) {
            case "h2" -> {
                dbUrl = env("DB_URL", "jdbc:h2:file:./data/forma_v3;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE");
                dbUser = env("DB_USERNAME", "sa");
                dbPass = env("DB_PASSWORD", "");
                flywayLoc = "classpath:db/migration/postgresql";
            }
            case "test" -> {
                dbUrl = env("DB_URL", "jdbc:h2:mem:forma_v3_test_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
                dbUser = "sa";
                dbPass = "";
                flywayLoc = "classpath:db/migration/postgresql";
            }
            case "postgres" -> {
                dbUrl = env("DB_URL", "jdbc:postgresql://localhost:5432/forma_v3");
                dbUser = env("DB_USERNAME", env("DB_USER", "postgres"));
                dbPass = env("DB_PASSWORD", "postgres");
                flywayLoc = "classpath:db/migration/postgresql";
            }
            default -> {
                dbUrl = env("DB_URL", "jdbc:mysql://127.0.0.1:3306/forma_v3?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false");
                dbUser = env("DB_USERNAME", "root");
                dbPass = env("DB_PASSWORD", "");
                flywayLoc = "classpath:db/migration/mysql";
            }
        }

        String jwtSecret = env("JWT_SECRET", "forma-preorder-v3-pure-java-secret-key-change-me-in-production-0123456789");
        long jwtExp = Long.parseLong(env("JWT_EXPIRATION_MS", "86400000"));
        Path frontend = Path.of(env("FRONTEND_DIR", "../frontend")).toAbsolutePath().normalize();

        return new AppConfig(port, profile, dbUrl, dbUser, dbPass, flywayLoc, jwtSecret, jwtExp, frontend);
    }

    private static String env(String key, String fallback) {
        String val = System.getenv(key);
        return (val == null || val.isBlank()) ? fallback : val.trim();
    }
}
