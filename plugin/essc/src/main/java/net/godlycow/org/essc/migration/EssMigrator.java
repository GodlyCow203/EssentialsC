package net.godlycow.org.essc.migration;

import com.destroystokyo.paper.profile.PlayerProfile;
import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.punishment.PunishmentManager;
import net.godlycow.org.essc.modules.warp.Warp;
import net.godlycow.org.essc.plugin.economy.EconomyManager;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class EssMigrator {
    public static final List<String> PARTS = List.of("kits", "warps", "bans", "economy", "homes", "nicks", "mutes");

    private static final String ECONOMY_SQL = """
            INSERT INTO economy (uuid, username, balance) VALUES (?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET balance = excluded.balance, last_updated = strftime('%s', 'now')
            """;
    private static final String HOMES_SQL = """
            INSERT INTO homes (uuid, name, world, x, y, z, yaw, pitch) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid, name) DO\s""";
    private static final String HOMES_UPDATE = """
            UPDATE SET world = excluded.world, x = excluded.x, y = excluded.y, z = excluded.z,
            yaw = excluded.yaw, pitch = excluded.pitch
            """;
    private static final String CLAIMS_SQL = "INSERT OR IGNORE INTO kit_claims (uuid, kit_name, last_claimed, claim_count) VALUES (?, ?, ?, 1)";

    private final EssentialsC plugin;
    private final File folder;
    private final Set<String> parts;
    private final boolean dryRun;
    private final boolean overwrite;

    private final Map<String, int[]> counts = new LinkedHashMap<>(); //imported, total, already there
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, Integer> missingWorlds = new TreeMap<>();
    private final Set<String> importedKits = new HashSet<>();
    private final List<CompletableFuture<Boolean>> warpWrites = new ArrayList<>();

    public EssMigrator(EssentialsC plugin, File folder, Set<String> parts, boolean dryRun, boolean overwrite) {
        this.plugin = plugin;
        this.folder = folder;
        this.parts = parts;
        this.dryRun = dryRun;
        this.overwrite = overwrite;
    }

    public Map<String, int[]> getCounts() {
        return counts;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public CompletableFuture<Void> run() {
        Executor global = task -> plugin.getServer().getGlobalRegionScheduler().execute(plugin, task);
        Executor async = task -> plugin.getServer().getAsyncScheduler().runNow(plugin, t -> task.run());

        requireManager("kits", plugin.getKitManager());
        requireManager("warps", plugin.getWarpManager());
        requireManager("bans", plugin.getPunishmentManager());
        requireManager("mutes", plugin.getPunishmentManager());
        requireManager("economy", plugin.getEconomyManager());
        requireManager("homes", plugin.getHomeManager());
        requireManager("nicks", plugin.getNickManager());

        //warp events are sync so warps cant be created async
        return CompletableFuture.runAsync(() -> {
            runPart("warps", this::importWarps);
            runPart("bans", this::importBans);
        }, global).thenRunAsync(() -> {
            for (CompletableFuture<Boolean> write : warpWrites) {
                if (write.join()) {
                    counts.get("warps")[0]++;
                }
            }
            runPart("kits", this::importKits);
            importUsers();
            missingWorlds.forEach((world, amount) ->
                    warn(amount + " homes/warps skipped, world '" + world + "' isn't loaded"));
        }, async).thenRunAsync(this::refreshCaches, global);
    }

    private void requireManager(String part, Object manager) {
        if (manager == null && parts.remove(part)) {
            warn(part + " skipped, it's disabled in EssentialsC");
        }
    }

    //one broken part shouldnt stop the otehrs
    private void runPart(String part, Part importer) {
        if (!parts.contains(part)) {
            return;
        }
        counts.put(part, new int[3]);
        try {
            importer.run();
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            warn(part  + " failed: " + cause);
        }
    }

    private void importWarps() {
        for (File file : ymlFiles(folder, "warps")) {
            YamlConfiguration yml = load(file);
            if (yml == null) {
                continue;
            }

            counts.get("warps")[1]++;
            String name = yml.getString("name", file.getName().replace(".yml", ""));
            Location location = readLocation(yml);

            if (location == null){
                continue;
            }

            Warp existing = plugin.getWarpManager().getWarp(name);
            if (existing != null && !overwrite) {
                counts.get("warps")[2]++;
                continue;
            }

            if (dryRun) {
                counts.get("warps")[0]++;
            } else if (existing != null) {
                existing.setLocation(location);
                warpWrites.add(plugin.getWarpManager().updateWarp(existing));
            } else {
                warpWrites.add(plugin.getWarpManager().createWarp(name, location));
            }
        }
    }

    //essentials just uses the vanilla ban list
    private void importBans() {
        PunishmentManager punishments = plugin.getPunishmentManager();
        ProfileBanList banList = Bukkit.getBanList(BanList.Type.PROFILE);
        Set<BanEntry<PlayerProfile>> entries = banList.getEntries();

        for (BanEntry<PlayerProfile> entry : entries) {
            UUID uuid = entry.getBanTarget().getId();
            long expires = entry.getExpiration() == null ? 0 : entry.getExpiration().getTime();
            if (uuid == null || (expires > 0 && expires < System.currentTimeMillis())) {
                continue;
            }

            counts.get("bans")[1]++;
            if (!overwrite && punishments.isBanned(uuid)) {
                counts.get("bans")[2]++;
                continue;
            }

            if (!dryRun) {
                String name = entry.getBanTarget().getName();
                punishments.banPlayer(uuid, name == null ? "Unknown" : name,
                        entry.getReason() == null ? "Migrated from EssentialsX" : entry.getReason(),
                        entry.getSource(), expires);
            }
            counts.get("bans")[0]++;
        }
    }

    private void importKits() throws IOException, InvalidConfigurationException {
        File kitsFile = new File(plugin.getDataFolder(), "kits.yml");
        //dont use loadConfiguration() here, it gives a empty config on yaml errors and we would save over the file
        YamlConfiguration target = new YamlConfiguration();
        target.options().width(4096);
        target.load(kitsFile);

        ConfigurationSection targetKits = target.getConfigurationSection("kits");
        if (targetKits == null) {
            targetKits = target.createSection("kits");
        }

        YamlConfiguration essConfig = load(new File(folder, "config.yml"));
        String firstJoinKit = essConfig == null ? "" : essConfig.getString("newbies.kit", "");
        EssKitParser parser = new EssKitParser(plugin, folder, this::warn);

        List<String> keptKits = new ArrayList<>();
        List<File> files = new ArrayList<>(List.of(new File(folder, "kits.yml")));
        files.addAll(List.of(ymlFiles(folder, "kits")));

        for (File file : files) {
            YamlConfiguration yml = file.exists() ? load(file) : null;
            ConfigurationSection kits = yml == null ? null : yml.getConfigurationSection("kits");
            if (kits == null) {
                continue;
            }

            for (String key : kits.getKeys(false)) {
                ConfigurationSection kit = kits.getConfigurationSection(key);
                if (kit == null) {
                    continue;
                }

                counts.get("kits")[1]++;
                String name = key.toLowerCase(Locale.ROOT);
                String existing = targetKits.getKeys(false).stream().filter(name::equalsIgnoreCase).findFirst().orElse(null);
                if (existing != null && !overwrite) {
                    counts.get("kits")[2]++;
                    keptKits.add(name);
                    continue;
                }

                List<Map<String, Object>> items = new ArrayList<>();
                for (String line : kit.getStringList("items")) {
                    items.addAll(parser.parse(name, line));
                }

                if (items.isEmpty()){
                    warn("kit '" + name + "' skipped, it has no items");
                    continue;
                }

                if (existing != null) {
                    targetKits.set(existing, null);
                }

                long delay = kit.getLong("delay");
                ConfigurationSection out = targetKits.createSection(name);
                out.set("display-name", key);
                out.set("cooldown", Math.max(0, delay));
                out.set("one-time", delay < 0);
                out.set("first-join", name.equalsIgnoreCase(firstJoinKit));
                out.set("items", items);

                importedKits.add(name);
                counts.get("kits")[0]++;
            }
        }

        if (!keptKits.isEmpty()) {
            warn("kits that already exist were kept, use --overwrite to replace them: " + String.join(", ", keptKits));
        }
        if (!dryRun && !importedKits.isEmpty()) {
            target.save(kitsFile);
        }
    }

    private void importUsers() {
        for (String part : List.of("economy", "homes", "nicks", "mutes")) {
            if (parts.contains(part)) {
                counts.put(part, new int[3]);
            }
        }
        if (importedKits.isEmpty() && Collections.disjoint(parts, List.of("economy", "homes", "nicks", "mutes"))) {
            return;
        }

        List<Object[]> balances = new ArrayList<>();
        List<Object[]> homes = new ArrayList<>();
        List<Object[]> claims = new ArrayList<>();

        for (File file : ymlFiles(folder, "userdata")) {
            try {
                UUID uuid = UUID.fromString(file.getName().replace(".yml", ""));
                YamlConfiguration user = load(file);
                if (user == null) {
                    continue;
                }

                String name = user.getString("last-account-name", "Unknown");
                if (parts.contains("economy")) {
                    readBalance(uuid, name, user, balances);
                }

                if (parts.contains("homes")) {
                    readHomes(uuid, user, homes);
                }
                if (parts.contains("nicks")) {
                    importNick(uuid, user);
                }
                if (parts.contains("mutes")) {
                    importMute(uuid, name, user);
                }

                //needed for the kit cooldowns
                readKitClaims(uuid, user, claims);
            } catch (Exception e) {
                warn("userdata/" + file.getName() + " failed: " + e.getMessage());
            }
        }

        if (parts.contains("economy")) {
            EconomyManager economy = plugin.getEconomyManager();
            counts.get("economy")[0] = economy.getDatabase().batch(ECONOMY_SQL, balances, dryRun).join();
            for (Object[] row : balances) {
                economy.invalidateCache(UUID.fromString((String) row[0]));
            }
        }
        if (parts.contains("homes")) {
            String sql = HOMES_SQL + (overwrite ? HOMES_UPDATE : "NOTHING");
            int imported =  plugin.getHomeManager().getDatabase().batch(sql, homes, dryRun).join();
            counts.get("homes")[0] = imported;
            counts.get("homes")[2] = homes.size() - imported;
        }
        if (!claims.isEmpty()) {
            plugin.getKitManager().getDatabase().batch(CLAIMS_SQL, claims, dryRun).join();
        }
    }

    private void readBalance(UUID uuid, String name,  YamlConfiguration user, List<Object[]> rows) {
        String money = user.getString("money");
        if (money == null){
            return;
        }

        counts.get("economy")[1]++;
        BigDecimal balance = new BigDecimal(money);
        BigDecimal max = plugin.getEconomyManager().getMaxBalance();
        BigDecimal allowed = balance.max(BigDecimal.ZERO);
        if (max != null) {
            allowed = allowed.min(max);
        }

        if (allowed.compareTo(balance) != 0) {
            warn("balance of " + name + " changed from " + balance.toPlainString() + " to " + allowed.toPlainString()
                    + ", EssentialsC doesn't allow negative balances or more than max-balance");
        }
        rows.add(new Object[]{uuid.toString(), name, allowed.doubleValue()});
    }

    private void readHomes(UUID uuid, YamlConfiguration user, List<Object[]> rows) {
        ConfigurationSection homes = user.getConfigurationSection("homes");
        if (homes == null) {
            return;
        }

        for (String home : homes.getKeys(false)) {
            counts.get("homes")[1]++;
            Location loc = readLocation(homes.getConfigurationSection(home));
            if (loc == null) {
                continue;
            }
            rows.add(new Object[]{uuid.toString(), home.toLowerCase(), loc.getWorld().getName(),
                    loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch()});
        }
    }

    //without this everyone could claim there one time kits again
    private void readKitClaims(UUID uuid, YamlConfiguration user, List<Object[]> rows) {
        ConfigurationSection timestamps = user.getConfigurationSection("timestamps.kits");
        if (timestamps == null) {
            return;
        }

        for (String kit : timestamps.getKeys(false)) {
            String name = kit.toLowerCase(Locale.ROOT);
            long lastUsed = timestamps.getLong(kit);
            if (lastUsed > 0 && importedKits.contains(name)) {
                rows.add(new Object[]{uuid.toString(), name, lastUsed});
            }
        }
    }

    private void importNick(UUID uuid, YamlConfiguration user) {
        String nick = user.getString("nickname");
        if (nick == null || nick.isEmpty()) {
            return;
        }

        counts.get("nicks")[1]++;
        if (!overwrite && plugin.getNickManager().getNickname(uuid).join().isPresent()) {
            counts.get("nicks")[2]++;
            return;
        }
        if (!dryRun) {
            plugin.getNickManager().setNickname(uuid, EssKitParser.toMiniMessage(nick)).join();
        }
        counts.get("nicks")[0]++;
    }

    private void importMute(UUID uuid, String name, YamlConfiguration user) {
        long expires = user.getLong("timestamps.mute");
        if (!user.getBoolean("muted") || (expires > 0 && expires < System.currentTimeMillis())) {
            return;
        }

        counts.get("mutes")[1]++;
        if (!overwrite && plugin.getPunishmentManager().isMuted(uuid)) {
            counts.get("mutes")[2]++;
            return;
        }
        if (!dryRun) {
            String reason = user.getString("mute-reason", "Migrated from EssentialsX");
            plugin.getPunishmentManager().mutePlayer(uuid, name, reason, "EssentialsX", expires);
        }
        counts.get("mutes")[0]++;
    }

    private void refreshCaches() {
        if (dryRun){
            return;
        }

        if (!importedKits.isEmpty()) {
            plugin.getKitManager().reload();
        }
        if (parts.contains("nicks")) {
            plugin.getNickManager().reload();
        }

        if (parts.contains("homes")) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                plugin.getHomeManager().getHomes(player.getUniqueId());
            }
        }
    }

    private Location readLocation(ConfigurationSection section) {
        if (section == null){
            return null;
        }

        String id = section.getString("world", "");
        String name = section.getString("world-name", id);
        World world = null;
        try {
            world = Bukkit.getWorld(UUID.fromString(id));
        } catch (IllegalArgumentException ignored) {
            //old files have the name here
        }
        if (world == null) {
            world = Bukkit.getWorld(name);
        }

        if (world == null) {
            missingWorlds.merge(name, 1, Integer::sum);
            return null;
        }

        return new Location(world, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
    }

    private YamlConfiguration load(File file) {
        YamlConfiguration yml = new YamlConfiguration();
        try {
            yml.load(file);
            return yml;
        } catch (IOException | InvalidConfigurationException e) {
            //yaml errors print half the file, first line is enough
            warn("couldn't read " + file.getName() + ": " + String.valueOf(e.getMessage()).lines().findFirst().orElse(""));
            return null;
        }
    }

    static File[] ymlFiles(File folder, String sub) {
        File[] files = new File(folder, sub).listFiles((dir, name) -> name.endsWith(".yml"));
        return files == null ? new File[0] : files;
    }

    private void warn(String message) {
        warnings.add(message);
        plugin.getLogger().warning("[Migration] " + message);
    }

    @FunctionalInterface
    private interface Part {
        void run() throws Exception;
    }
}
