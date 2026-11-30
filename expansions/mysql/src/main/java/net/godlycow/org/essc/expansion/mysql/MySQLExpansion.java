package net.godlycow.org.essc.expansion.mysql;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.expansion.mysql.command.MySQLCommand;
import net.godlycow.org.essc.expansion.mysql.config.ExpansionConfig;
import net.godlycow.org.essc.expansion.mysql.storage.ConnectionPool;
import net.godlycow.org.essc.expansion.mysql.storage.SchemaManager;
import net.godlycow.org.essc.expansion.mysql.sync.EconomySyncListener;
import net.godlycow.org.essc.expansion.mysql.sync.EconomySyncService;
import net.godlycow.org.essc.expansion.mysql.sync.NicknameSyncListener;
import net.godlycow.org.essc.expansion.mysql.sync.NicknameSyncService;
import net.godlycow.org.essc.language.LanguageManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class MySQLExpansion extends JavaPlugin {

    private static MySQLExpansion instance;

    private EssentialsC essentialsC;
    private ExpansionConfig config;

    private LanguageManager lang;
    private ConnectionPool pool;
    private SchemaManager schema;
    private EconomySyncService economySync;
    private EconomySyncListener listener;
    private NicknameSyncService nicknameSync;
    private NicknameSyncListener nicknameListener;

    private long startTime;

    @Override
    public void onEnable() {
        instance = this;
        startTime = System.currentTimeMillis();

        var esscPlugin = Bukkit.getPluginManager().getPlugin("EssentialsC");

        if (!(esscPlugin instanceof EssentialsC essc)) {
            getLogger().severe("EssentialsC was not found or is disabled. Disabling MySQL expansion : (");
            Bukkit.getPluginManager().disablePlugin(this);

            return;
        }
        this.essentialsC = essc;
        this.lang = essc.getLanguageManager();

        saveDefaultConfig();
        this.config = new ExpansionConfig(this);

        CommandSender console = Bukkit.getConsoleSender();
        console.sendMessage(lang.get(console, "mysql.enable.connecting"));

        this.pool = new ConnectionPool(this, config);
        boolean created = pool.connect();

        this.schema = new SchemaManager(this, pool,  config.getTablePrefix());
        CompletableFuture<Boolean> ready = created ? schema.ensureSchema() : CompletableFuture.completedFuture(false);

        this.economySync = new EconomySyncService(this, essentialsC, pool, schema, config, config.getServerId());
        this.economySync.init();
        this.economySync.start();

        if (economySync.isEnabled()) {
            this.listener = new EconomySyncListener(economySync);
            Bukkit.getPluginManager().registerEvents(listener, this);
        } else if (essentialsC.getEconomyManager() == null) {

            console.sendMessage(lang.get(console, "mysql.enable.economy_disabled"));
        }

        startNicknameSync();

        registerCommand();

        boolean economyActive = economySync.isEnabled();
        runWhenDone(ready, connected -> {
            if (!connected) {
                console.sendMessage(lang.get(console, "mysql.enable.failed_not_configured"));
            } else if (economyActive) {
                console.sendMessage(lang.get(console, "mysql.enable.connected"));
            }
        });
    }

    private void runWhenDone( CompletableFuture<Boolean> future, Consumer<Boolean> action) {
        future.thenAccept(result -> {
            if (isEnabled()) {
                Bukkit.getGlobalRegionScheduler().run(this, task -> action.accept(result));
            }
        });
    }

    private void startNicknameSync() {
        this.nicknameSync = new NicknameSyncService(this, essentialsC, pool,schema,config, config.getServerId());

        this.nicknameSync.init();
        this.nicknameSync.start();

        if ( nicknameSync.isEnabled()  )
        {
            this.nicknameListener = new NicknameSyncListener(nicknameSync);
            Bukkit.getPluginManager().registerEvents(nicknameListener, this);
        }
    }

    private void stopNicknameSync() {
        if ( nicknameSync != null ) {
            nicknameSync.stop();
        }

        if ( nicknameListener != null ) {
            HandlerList.unregisterAll(nicknameListener);
            nicknameListener = null;
        }
    }

    public ConnectionPool getPool() {
        return pool;
    }

    public ExpansionConfig getExpansionConfig() {
        return config;
    }

    public EconomySyncService getEconomySync() {
        return economySync;
    }

    public NicknameSyncService getNicknameSync() {
        return nicknameSync;
    }

    private void registerCommand() {
        MySQLCommand executor = new MySQLCommand(this, essentialsC);
        getCommand("mysql").setExecutor(executor);
        getCommand("mysql").setTabCompleter(executor);
    }

    @Override
    public void onDisable() {
        if (economySync != null) {
            economySync.stop();
            economySync.flush();
        }
        if (listener != null) {
            org.bukkit.event.HandlerList.unregisterAll(listener);
            listener = null;
        }
        stopNicknameSync();
        if (pool != null) {
            pool.close();
        }
        getLogger().info("EssentialsC MySQL expansion disabled.");
    }

    public void reloadExpansion(Consumer<Boolean> callback) {
        String oldNetwork = networkKey();
        reloadConfig();
        this.config = new ExpansionConfig(this);

        EconomySyncService oldEconomySync = economySync;
        if (economySync != null) {
            economySync.stop();
            economySync.flush();
        }

        stopNicknameSync();

        if (pool != null) {
            pool.close();
        }
        if (listener != null) {
            org.bukkit.event.HandlerList.unregisterAll(listener);
            listener = null;
        }

        this.pool = new ConnectionPool(this, config);
        boolean created = pool.connect();

        this.schema = new SchemaManager(this, pool, config.getTablePrefix());
        CompletableFuture<Boolean> ready = created ? schema.ensureSchema() : CompletableFuture.completedFuture(false);

        this.economySync = new EconomySyncService(this, essentialsC, pool, schema, config, config.getServerId());
        if (oldEconomySync != null && oldNetwork.equals(networkKey())) {
            economySync.inheritState(oldEconomySync);
        }
        this.economySync.init();
        this.economySync.start();

        if (economySync.isEnabled()) {
            this.listener = new EconomySyncListener(economySync);
            Bukkit.getPluginManager().registerEvents(listener, this);
        }


        startNicknameSync();

        runWhenDone(ready, callback);
    }

    private String networkKey() {
        return config.getMysqlHost() + ":" + config.getMysqlPort() + "/" + config.getMysqlDatabase() + "/" + config.getTablePrefix();
    }


    public void debug(String message) {
        if (config != null && config.isDebug()) {
            getLogger().info("[Debug] " + message);
        }
    }

    public long getStartTime() {
        return startTime;
    }


}
