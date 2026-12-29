package net.godlycow.org.essc.storage.database;

import net.godlycow.org.essc.exception.StorageException;
import net.godlycow.org.essc.EssentialsC;

import java.io.File;
import java.sql.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class Database {
    private static final ExecutorService SHARED_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "essc-dbase-worker");
        t.setDaemon(true);

        return t;
    });

    private final EssentialsC plugin;
    private final String dbPath;
    private final String jdbcUrl;
    private Connection connection;

    public Database(EssentialsC plugin, String filename) {
        this.plugin = plugin;

        File databasesDir = new File(plugin.getDataFolder(), "databases");
        if (!databasesDir.exists()) {
            databasesDir.mkdirs();
        }

        this.dbPath = new File(databasesDir, filename).getAbsolutePath();
        this.jdbcUrl = "jdbc:sqlite:" + dbPath;
    }

    public void connect() throws SQLException {
        if (connection != null && !connection.isClosed()) return;
        connection = DriverManager.getConnection(jdbcUrl);
    }

    public void disconnect() {
        if (connection != null) {
            try {
                connection.close();
                plugin.debug("Disconnected from SQLite database: " + new File(dbPath).getName());
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Error closing database connection", e);
            }
        }
    }

    //wait for queued writes to finish, the thread is a daemon so the server could exit with
    //quit saves / balances still in the queue and they would just be gone
    public static void shutdownExecutor(EssentialsC plugin) {
        SHARED_EXECUTOR.shutdown();
        try {
            if (!SHARED_EXECUTOR.awaitTermination(10, TimeUnit.SECONDS)) {
                int dropped = SHARED_EXECUTOR.shutdownNow().size();
                plugin.getLogger().warning("db writes took over 10s on shutdown, skipped " + dropped + " of them");
            }
        } catch (InterruptedException e) {
            SHARED_EXECUTOR.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public String getDbPath() {
        return dbPath;
    }

    public Connection getConnection() {
        try {
            if (connection == null || connection.isClosed()) {
                connect();
            }
            return connection;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to get database connection: " + e.getMessage());
            return null;
        }
    }

    public Connection openFreshConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA busy_timeout=5000");
            st.execute("PRAGMA synchronous=NORMAL");
        }
        return conn;
    }

    public <T> CompletableFuture<T> async(AsyncQuery<T> query) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection conn = openFreshConnection()) {
                return query.execute(conn);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Database error", e);
                throw new StorageException(e);
            }
        }, SHARED_EXECUTOR);
    }

    //runs the sql for every row in one transaction, returns how many rows changed. dryRun rolls it back
    public CompletableFuture<Integer> batch(String sql,  List<Object[]> rows, boolean dryRun) {
        return async(conn -> {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                int changed = 0;
                for (Object[] row : rows) {
                    for (int i = 0; i < row.length; i++) {
                        stmt.setObject(i + 1, row[i]);
                    }
                    changed += stmt.executeUpdate();
                }

                if (dryRun) {
                    conn.rollback();
                } else {
                    conn.commit();
                }
                return changed;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        });
    }

    @FunctionalInterface
    public interface AsyncQuery<T> {
        T execute(Connection connection) throws SQLException;
    }
}