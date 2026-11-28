package com.fitsphere.config;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Small thread-safe JDBC connection pool.
 *
 * <p>Usage is plain JDBC with try-with-resources:</p>
 * <pre>
 * try (Connection c = DatabaseConnection.getConnection()) { ... }
 * </pre>
 * <p>Closing the returned connection hands the physical connection back to the
 * pool (after rolling back anything left uncommitted) instead of closing it,
 * which avoids a new network + TLS handshake to the database on every request.</p>
 */
public final class DatabaseConnection {

    private static final Logger LOG = Logger.getLogger(DatabaseConnection.class.getName());

    /** Upper bound on connections open at the same time. */
    private static final int MAX_ACTIVE = 10;
    /** Idle connections kept ready for the next request. */
    private static final int MAX_IDLE = 4;
    /** An idle connection older than this is closed instead of reused. */
    private static final long MAX_IDLE_MILLIS = 4 * 60 * 1000L;
    /** A connection older than this is retired when it is returned. */
    private static final long MAX_LIFETIME_MILLIS = 30 * 60 * 1000L;
    /** How long a request may wait for a free connection. */
    private static final long ACQUIRE_TIMEOUT_SECONDS = 15;

    private static final Semaphore PERMITS = new Semaphore(MAX_ACTIVE, true);
    private static final Deque<PooledConnection> IDLE = new ArrayDeque<>();

    private static volatile DatabaseConfig config;

    static {
        // Inside Tomcat the driver bundled in WEB-INF/lib is not always picked
        // up automatically, so register MySQL Connector/J explicitly.
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            LOG.fine("MySQL Connector/J not on the classpath; relying on DriverManager discovery.");
        }
    }

    private DatabaseConnection() {
    }

    private static final class PooledConnection {
        final Connection physical;
        final long createdAt;
        long idleSince;

        PooledConnection(Connection physical) {
            this.physical = physical;
            this.createdAt = System.currentTimeMillis();
        }
    }

    private static DatabaseConfig config() {
        DatabaseConfig current = config;
        if (current == null) {
            synchronized (DatabaseConnection.class) {
                current = config;
                if (current == null) {
                    current = DatabaseConfig.load();
                    config = current;
                }
            }
        }
        return current;
    }

    /**
     * Returns a connection in auto-commit mode. Always close it (try-with-resources).
     *
     * @throws IllegalStateException if the database environment variables are missing
     * @throws SQLException          if no connection can be obtained
     */
    public static Connection getConnection() throws SQLException {
        DatabaseConfig cfg = config();
        boolean acquired;
        try {
            acquired = PERMITS.tryAcquire(ACQUIRE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for a database connection.");
        }
        if (!acquired) {
            throw new SQLException("Timed out waiting for a free database connection.");
        }
        try {
            PooledConnection pooled = takeIdle();
            if (pooled == null) {
                pooled = new PooledConnection(open(cfg));
            }
            return wrap(pooled);
        } catch (SQLException | RuntimeException e) {
            PERMITS.release();
            throw e;
        }
    }

    private static PooledConnection takeIdle() {
        while (true) {
            PooledConnection candidate;
            synchronized (IDLE) {
                candidate = IDLE.pollFirst();
            }
            if (candidate == null) {
                return null;
            }
            long now = System.currentTimeMillis();
            boolean fresh = now - candidate.idleSince < MAX_IDLE_MILLIS
                    && now - candidate.createdAt < MAX_LIFETIME_MILLIS;
            if (fresh && isUsable(candidate.physical)) {
                return candidate;
            }
            closeQuietly(candidate.physical);
        }
    }

    private static boolean isUsable(Connection physical) {
        try {
            return physical.isValid(3);
        } catch (SQLException | RuntimeException e) {
            return false;
        }
    }

    private static Connection open(DatabaseConfig cfg) throws SQLException {
        Connection physical = DriverManager.getConnection(cfg.getUrl(), cfg.getUsername(), cfg.getPassword());
        try (Statement st = physical.createStatement()) {
            st.execute("SET time_zone = '" + gymOffset() + "'");
        } catch (SQLException e) {
            closeQuietly(physical);
            throw e;
        }
        return physical;
    }

    /** Current UTC offset of the gym's time zone, formatted for MySQL (for example +01:00). */
    private static String gymOffset() {
        ZoneOffset offset = AppConfig.gymZone().getRules().getOffset(Instant.now());
        int totalMinutes = offset.getTotalSeconds() / 60;
        char sign = totalMinutes < 0 ? '-' : '+';
        int abs = Math.abs(totalMinutes);
        return String.format("%c%02d:%02d", sign, abs / 60, abs % 60);
    }

    private static Connection wrap(PooledConnection pooled) {
        AtomicBoolean closed = new AtomicBoolean(false);
        InvocationHandler handler = (proxy, method, args) -> {
            String name = method.getName();
            if ("close".equals(name)) {
                if (closed.compareAndSet(false, true)) {
                    release(pooled);
                }
                return null;
            }
            if ("isClosed".equals(name)) {
                return closed.get();
            }
            if (closed.get() && method.getDeclaringClass() != Object.class) {
                throw new SQLException("Connection is closed.");
            }
            try {
                return method.invoke(pooled.physical, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return (Connection) Proxy.newProxyInstance(
                DatabaseConnection.class.getClassLoader(), new Class<?>[] {Connection.class}, handler);
    }

    private static void release(PooledConnection pooled) {
        try {
            boolean reusable = false;
            try {
                Connection physical = pooled.physical;
                if (!physical.isClosed()) {
                    if (!physical.getAutoCommit()) {
                        physical.rollback();
                        physical.setAutoCommit(true);
                    }
                    reusable = System.currentTimeMillis() - pooled.createdAt < MAX_LIFETIME_MILLIS;
                }
            } catch (SQLException | RuntimeException e) {
                reusable = false;
            }
            if (reusable) {
                synchronized (IDLE) {
                    if (IDLE.size() < MAX_IDLE) {
                        pooled.idleSince = System.currentTimeMillis();
                        IDLE.addFirst(pooled);
                        return;
                    }
                }
            }
            closeQuietly(pooled.physical);
        } finally {
            PERMITS.release();
        }
    }

    /** Closes every idle connection. Called when the application stops. */
    public static void shutdown() {
        while (true) {
            PooledConnection pooled;
            synchronized (IDLE) {
                pooled = IDLE.pollFirst();
            }
            if (pooled == null) {
                return;
            }
            closeQuietly(pooled.physical);
        }
    }

    private static void closeQuietly(Connection physical) {
        try {
            physical.close();
        } catch (SQLException | RuntimeException e) {
            LOG.log(Level.FINE, "Error while closing a database connection", e);
        }
    }
}
