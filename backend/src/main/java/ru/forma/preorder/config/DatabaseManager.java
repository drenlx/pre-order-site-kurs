package ru.forma.preorder.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Supplier;

public class DatabaseManager implements AutoCloseable {
    private final HikariDataSource dataSource;
    private final ThreadLocal<Connection> txConnection = new ThreadLocal<>();

    public DatabaseManager(AppConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.dbUrl());
        hc.setUsername(config.dbUsername());
        hc.setPassword(config.dbPassword());
        hc.setMaximumPoolSize(10);
        hc.setMinimumIdle(2);
        hc.setConnectionTimeout(10_000);
        this.dataSource = new HikariDataSource(hc);

        Flyway.configure()
                .dataSource(this.dataSource)
                .locations(config.flywayLocation())
                .load()
                .migrate();
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public Connection getConnection() throws SQLException {
        Connection active = txConnection.get();
        if (active != null) {
            return closeShield(active);
        }
        return dataSource.getConnection();
    }

    public <T> T inTransaction(Supplier<T> action) {
        if (txConnection.get() != null) {
            return action.get();
        }
        Connection conn = null;
        try {
            conn = dataSource.getConnection();
            conn.setAutoCommit(false);
            txConnection.set(conn);

            T result = action.get();
            conn.commit();
            return result;
        } catch (RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw new RuntimeException("Ошибка SQL-транзакции", e);
        } finally {
            txConnection.remove();
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {}
                try {
                    conn.close();
                } catch (SQLException ignored) {}
            }
        }
    }

    public void inTransactionVoid(Runnable action) {
        inTransaction(() -> {
            action.run();
            return null;
        });
    }

    private void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {}
        }
    }

    private Connection closeShield(Connection target) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if ("close".equals(method.getName())) {
                        return null;
                    }
                    try {
                        return method.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getTargetException();
                    }
                }
        );
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
