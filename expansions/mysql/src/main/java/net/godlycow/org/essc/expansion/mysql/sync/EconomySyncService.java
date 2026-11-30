package net.godlycow.org.essc.expansion.mysql.sync;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.expansion.mysql.MySQLExpansion;
import net.godlycow.org.essc.expansion.mysql.config.ExpansionConfig;
import net.godlycow.org.essc.expansion.mysql.storage.ConnectionPool;
import net.godlycow.org.essc.expansion.mysql.storage.SchemaManager;
import net.godlycow.org.essc.plugin.economy.EconomyManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;


public class EconomySyncService {

    private final MySQLExpansion plugin;
    private final EssentialsC essentialsC;
    private final ConnectionPool pool;

    private final SchemaManager schema;
    private final ExpansionConfig config;

    private final String serverId;

    private final Map<UUID, BigDecimal> base = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<?>> running = new ConcurrentHashMap<>();

    private ScheduledTask pushTask;
    private ScheduledTask mirrorTask;
    private volatile boolean enabled = false;

    public EconomySyncService( MySQLExpansion plugin, EssentialsC essentialsC,  ConnectionPool pool, SchemaManager schema, ExpansionConfig config, String serverId) {

        this.plugin = plugin;
        this.essentialsC = essentialsC;
        this.pool = pool;
        this.config = config;
        this.serverId = serverId;
        this.schema = schema;


    }

    public void init() {
        if (!config.isEconomyEnabled()) {
            enabled = false;

            return;
        }
        if (essentialsC.getEconomyManager() == null) {
            enabled = false;
            plugin.getLogger().warning("Economy module is disabled in EssentialsC, economy sync will not run !");
            return;
        }
        enabled = true;
        plugin.getLogger().info("Economy network sync initialised (server-id: " + serverId + ")");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void start() {
        if (!enabled) {

            return;
        }
        int pushInterval = Math.max(1, config.getPushIntervalSeconds());

        pushTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, task -> pushOnline(),
                pushInterval, pushInterval, TimeUnit.SECONDS);

        plugin.debug("Scheduled economy push (on change) every " + pushInterval + "s");

        if (config.isSyncLocal()) {

            int mirrorInterval = Math.max(1, config.getMirrorIntervalSeconds());

            mirrorTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, task -> mirror(),
                    mirrorInterval, mirrorInterval, TimeUnit.SECONDS);
            plugin.debug("Scheduled local  network mirror every " + mirrorInterval + "s");
        }
    }

    public void stop() {

        if (pushTask != null) {
            pushTask.cancel();
            pushTask = null;
        }
        if (mirrorTask != null) {
            mirrorTask.cancel();
            mirrorTask = null;
        }
    }

    public void onJoin(Player player) {

        if (!enabled || !config.isPullOnJoin()) {
            return;
        }

        syncLogged(player.getUniqueId(), player.getName());
    }

    public void onQuit(Player player) {
        if (!enabled || !config.isPushOnQuit()) {
            return;
        }

        syncLogged(player.getUniqueId(), player.getName());
    }

    public void inheritState(EconomySyncService previous) {
        base.putAll(previous.base);
    }

    private CompletableFuture<BigDecimal> sync(UUID uuid, String name) {
        return queue(uuid, () -> readLocal(uuid, name).thenCompose(local -> {
            BigDecimal known = base.get(uuid);
            CompletableFuture<Void> pushed;

            if (known == null) {
                pushed = insertIfAbsent(uuid, name, local);
            } else if (known.compareTo(local) != 0) {
                pushed = pushDelta(uuid, name, known, local);
            } else {
                pushed = CompletableFuture.completedFuture(null);
            }

            return pushed.thenCompose(ignored -> fetchNetworkBalance(uuid))
                    .thenCompose(network -> {
                        if (network == null) { //row was removed from the database
                            base.remove(uuid);
                            return CompletableFuture.completedFuture(local);
                        }
                        return applyNetwork(uuid, local, network);
                    });
        }));
    }

    private void syncLogged(UUID uuid, String name) {
        sync(uuid, name).exceptionally(error -> {
            plugin.getLogger().warning("Failed to sync balance for " + name + ": " + rootMessage(error));
            return null;
        });
    }

    private CompletableFuture<Void> insertIfAbsent(UUID uuid, String name, BigDecimal local) {
        String sql = "INSERT IGNORE INTO " + schema.balancesTable()
                + " (uuid, username, balance, server_id, last_updated) VALUES (?, ?, ?, ?, ?)";

        return pool.update(sql, uuid.toString(), name, local, serverId, System.currentTimeMillis())
                .thenAccept(ignored -> { });
    }

    private CompletableFuture<Void> pushDelta(UUID uuid, String name, BigDecimal known, BigDecimal local) {
        String sql = "UPDATE " + schema.balancesTable()
                + " SET balance = balance + ?, username = ?, server_id = ?, last_updated = ? WHERE uuid = ?";
        BigDecimal delta = local.subtract(known);

        return pool.update(sql, delta, name, serverId, System.currentTimeMillis(), uuid.toString())
                .thenCompose(updated -> {
                    if (updated == 0) {
                        return insertIfAbsent(uuid, name, local);
                    }
                    //the delta is stored now, never send it twice even if a later step fails
                    base.put(uuid, local);
                    plugin.debug("Pushed balance change " + delta.toPlainString() + " for " + name);
                    return CompletableFuture.completedFuture(null);
                });
    }

    private CompletableFuture<BigDecimal> applyNetwork(UUID uuid, BigDecimal local, BigDecimal network) {
        BigDecimal difference = network.subtract(local);

        if (difference.signum() == 0) {
            base.put(uuid, network);
            return CompletableFuture.completedFuture(network);
        }

        EconomyManager manager = essentialsC.getEconomyManager();
        return manager.getDatabase().async(conn -> {
            //relative, so a deposit or withdrawal since the read is not overwritten
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE economy SET balance = ROUND(balance + ?, 2), last_updated = strftime('%s', 'now') WHERE uuid = ?")) {
                ps.setDouble(1, difference.doubleValue());
                ps.setString(2, uuid.toString());
                ps.executeUpdate();
            }
            manager.invalidateCache(uuid);
            base.put(uuid, network);
            return network;
        }).thenApply(applied -> {
            manager.getBalance(uuid); //refill the cache
            plugin.debug("Applied network balance " + applied.toPlainString() + " to " + uuid);
            return applied;
        });
    }

    private CompletableFuture<BigDecimal> readLocal(UUID uuid, String name) {
        EconomyManager manager = essentialsC.getEconomyManager();

        return manager.createAccount(uuid, name).thenCompose(ignored -> manager.getDatabase().async(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT balance FROM economy WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? scale(rs.getDouble("balance")) : scale(0);
                }
            }
        }));
    }

    //null reads every account
    private CompletableFuture<Map<UUID, BigDecimal>> readLocal(Collection<UUID> uuids) {
        return essentialsC.getEconomyManager().getDatabase().async(conn -> {
            Map<UUID, BigDecimal> balances = new HashMap<>();

            try (PreparedStatement ps = conn.prepareStatement("SELECT uuid, balance FROM economy" + whereUuidIn(uuids))) {
                if (uuids != null) {
                    int index = 1;
                    for (UUID uuid : uuids) {
                        ps.setString(index++, uuid.toString());
                    }
                }
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    try {
                        balances.put(UUID.fromString(rs.getString("uuid")), scale(rs.getDouble("balance")));
                    } catch (IllegalArgumentException ignored) {
                        //skip malformed uuid rows
                    }
                }
            }
            return balances;
        });
    }

    private static String whereUuidIn(Collection<UUID> uuids) {
        return uuids == null ? "" : " WHERE uuid IN (" + String.join(",", Collections.nCopies(uuids.size(), "?")) + ")";
    }

    private static BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }

    //one operation per player at a time
    private <T> CompletableFuture<T> queue(UUID uuid, Supplier<CompletableFuture<T>> operation) {
        CompletableFuture<T> result = new CompletableFuture<>();
        CompletableFuture<?> previous = running.put(uuid, result);

        CompletableFuture<?> start = previous == null ? CompletableFuture.completedFuture(null)
                : previous.handle((ignored, error) -> null);

        start.thenCompose(ignored -> operation.get()).whenComplete((value, error) -> {
            running.remove(uuid, result);
            if (error != null) {
                result.completeExceptionally(error);
            } else {
                result.complete(value);
            }
        });
        return result;
    }

    private CompletableFuture<BigDecimal> fetchNetworkBalance(UUID uuid) {
        String sql = "SELECT balance FROM " + schema.balancesTable() + " WHERE uuid = ?";

        return pool.query(sql, rs -> rs.next() ? rs.getBigDecimal("balance") : null, uuid.toString());
    }

    public CompletableFuture<BigDecimal> forcePush(UUID uuid, String name) {
        if (!enabled) {
            return CompletableFuture.failedFuture(new IllegalStateException("economy sync is disabled"));
        }

        String sql = "INSERT INTO " + schema.balancesTable()
                + " (uuid, username, balance, server_id, last_updated) VALUES (?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE balance = VALUES(balance), username = VALUES(username), "
                + "server_id = VALUES(server_id), last_updated = VALUES(last_updated)";

        return queue(uuid, () -> readLocal(uuid, name).thenCompose(local ->
                pool.update(sql, uuid.toString(), name, local, serverId, System.currentTimeMillis())
                        .thenApply(ignored -> {
                            base.put(uuid, local);
                            return local;
                        })));
    }

    public CompletableFuture<BigDecimal> forcePull(UUID uuid, String name) {
        if (!enabled) {
            return CompletableFuture.failedFuture(new IllegalStateException("economy sync is disabled"));
        }

        return queue(uuid, () -> readLocal(uuid, name).thenCompose(local ->
                fetchNetworkBalance(uuid).thenCompose(network -> network == null
                        ? CompletableFuture.completedFuture((BigDecimal) null)
                        : applyNetwork(uuid, local, network))));
    }

    private void pushOnline() {

        if (!enabled || essentialsC.getEconomyManager() == null) {
            return;
        }

        Map<UUID, String> online = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            online.put(player.getUniqueId(), player.getName());
        }
        if (online.isEmpty()) {
            return;
        }

        fetchNetworkBalances(online.keySet()).thenCombine(readLocal(online.keySet()), (rows, locals) -> {
            Map<UUID, BigDecimal> network = new HashMap<>();
            for (NetworkRow row : rows) {
                network.put(row.uuid(), row.balance());
            }

            online.forEach((uuid, name) -> syncIfChanged(uuid, name, network.get(uuid), locals.get(uuid)));
            return null;
        }).exceptionally(error -> {
            plugin.getLogger().warning("Failed to sync online balances: " + rootMessage(error));
            return null;
        });
    }

    private void syncIfChanged(UUID uuid, String name, BigDecimal network, BigDecimal local) {
        if (running.containsKey(uuid)) {
            return;
        }

        BigDecimal known = base.get(uuid);
        if (known == null || !known.equals(network) || !known.equals(local)) {
            syncLogged(uuid, name);
        }
    }

    private void mirror() {
        if (!enabled || !config.isSyncLocal() || essentialsC.getEconomyManager() == null) {
            return;
        }

        fetchNetworkBalances(null).thenCombine(readLocal((Collection<UUID>) null), (rows, locals) -> {
            for (NetworkRow row : rows) {
                //online players are handled by pushOnline
                if (Bukkit.getPlayer(row.uuid()) == null) {
                    syncIfChanged(row.uuid(), row.name(), row.balance(), locals.get(row.uuid()));
                }
            }
            return null;
        }).exceptionally(error -> {
            plugin.getLogger().warning("Failed to mirror network balances: " + rootMessage(error));
            return null;
        });
    }

    //null fetches every row
    private CompletableFuture<List<NetworkRow>> fetchNetworkBalances(Collection<UUID> uuids) {
        String sql = "SELECT uuid, username, balance FROM " + schema.balancesTable() + whereUuidIn(uuids);
        Object[] params = uuids == null ? new Object[0] : uuids.stream().map(UUID::toString).toArray();

        return pool.query(sql, rs -> {
            List<NetworkRow> rows = new ArrayList<>();

            while (rs.next()) {
                try {
                    rows.add(new NetworkRow(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("username"),
                            rs.getBigDecimal("balance")));
                } catch (IllegalArgumentException ignored) {
                    //skip malformed uuid rows
                }
            }
            return rows;
        }, params);
    }

    private record NetworkRow(UUID uuid, String name, BigDecimal balance) {
    }

    public CompletableFuture<Integer> forcePushAll() {
        List<CompletableFuture<BigDecimal>> futures = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            futures.add(forcePush(player.getUniqueId(), player.getName()));
        }
        return countApplied(futures);
    }

    public CompletableFuture<Integer> forcePullAll() {
        List<CompletableFuture<BigDecimal>> futures = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            futures.add(forcePull(player.getUniqueId(), player.getName()));
        }
        return countApplied(futures);
    }

    private CompletableFuture<Integer> countApplied(List<CompletableFuture<BigDecimal>> futures) {
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> (int) futures.stream().filter(future -> future.join() != null).count());
    }

    public CompletableFuture<List<BalanceEntry>>  getNetworkTop( int limit) {
        String sql = "SELECT uuid, username, balance FROM " + schema.balancesTable()
                + " ORDER BY balance DESC LIMIT ?";
        return pool.query(sql, rs -> {

            List<BalanceEntry> entries = new ArrayList<>();
            while (rs.next()) {
                try {
                    entries.add(new BalanceEntry(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("username"),
                            rs.getBigDecimal("balance")));

                } catch (IllegalArgumentException ignored) {
                }
            }
            return entries;

        }, limit).thenApply(entries -> {
            EconomyManager manager = essentialsC.getEconomyManager();
            if (manager != null) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    BigDecimal live = manager.getCachedBalance(player.getUniqueId());

                    boolean replaced = false;
                    for (int i = 0; i < entries.size(); i++) {
                        if (entries.get(i).uuid().equals(player.getUniqueId())) {
                            entries.set(i, new BalanceEntry(player.getUniqueId(), player.getName(), live));

                            replaced = true;



                            break;
                        }
                    }

                    if (!replaced) {
                        entries.add(new BalanceEntry(player.getUniqueId(), player.getName(), live));
                    }
                }
            }
            entries.sort(Comparator.comparing(BalanceEntry::balance).reversed());
            return entries;

        }).exceptionally(error -> {
            plugin.getLogger().warning("Failed to create network baltop: " + error.getMessage());
            return new ArrayList<>();
        });
    }

    public void flush() {
        if (!enabled || essentialsC.getEconomyManager() == null) {
            return;
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            syncLogged(player.getUniqueId(), player.getName());
        }

        //also covers players who quit moments ago
        try {
            CompletableFuture.allOf(running.values().toArray(new CompletableFuture[0])).get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            plugin.getLogger().warning("Timed out while saving balances to the network");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException ignored) {
            //already logged
        }
    }

    public record BalanceEntry(UUID uuid, String  name, BigDecimal balance)
    {
    }
}
