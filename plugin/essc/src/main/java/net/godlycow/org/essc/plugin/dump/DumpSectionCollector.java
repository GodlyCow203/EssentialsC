package net.godlycow.org.essc.plugin.dump;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.punishment.PunishmentManager;
import net.godlycow.org.essc.plugin.economy.EconomyManager;
import net.godlycow.org.essc.server.software.ServerSoftware;
import net.godlycow.org.essc.util.VersionCheckUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.BufferedReader;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

//builds the /essc dump json
//this gets uploaded to a public paste site so NO player stuff in here (uuids, ips, chat, reasons, coords)
//the log still has join/leave lines with names, I kinda need those for support
public class DumpSectionCollector {

    public static final int SCHEMA = 2;

    //whole session if it fits, otherwise the startup + the newest lines
    private static final int LOG_HEAD = 1500;
    private static final int LOG_TAIL = 3500;
    private static final int MAX_ISSUES = 30;
    private static final int MAX_TRACE = 14;

    private static final Set<String> CONFLICTS = Set.of(
            "Essentials", "EssentialsX", "CMI", "EssentialsXChat", "EssentialsXSpawn", "EssentialsXAntiBuild");

    private final EssentialsC plugin;

    private final List<String> sectionNames = List.of("server", "modules", "plugins", "config", "data", "logs");

    public DumpSectionCollector(EssentialsC plugin) {
        this.plugin = plugin;
    }

    public List<String> getSectionNames() {
        return sectionNames;
    }

    public void collect(List<String> sections, Map<String, Object> out) {
        boolean all = sections == null || sections.isEmpty();

        Map<String, String> failed = new LinkedHashMap<>();

        out.put("schema", SCHEMA);
        out.put("generatedAt", Instant.now().toString());
        out.put("plugin", safe(failed, "plugin", this::buildPlugin));

        if (all || sections.contains("server")) {
            out.put("server", safe(failed, "server", this::buildServer));
            out.put("performance", safe(failed, "performance", this::buildPerformance));
            out.put("worlds", safe(failed, "worlds", this::buildWorlds));
        }
        if (all || sections.contains("modules")) {
            out.put("modules", safe(failed, "modules", this::buildModules));
            out.put("integrations", safe(failed, "integrations", this::buildIntegrations));
        }
        if (all || sections.contains("plugins")) {
            out.put("plugins", safe(failed, "plugins", this::buildPlugins));
        }
        if (all || sections.contains("config")) {
            out.put("config", safe(failed, "config", this::buildConfig));
        }
        if (all || sections.contains("data")) {
            out.put("data", safe(failed, "data", this::buildData));
        }

        Map<String, Object> logs = null;
        if (all || sections.contains("logs")) {
            logs = safe(failed, "logs", this::buildLogs);
            out.put("logs", logs);
        }

        //always there since its the first thing the viewer shows
        out.put("problems", buildProblems(logs, failed));

        out.values().removeIf(Objects::isNull);
        if (!failed.isEmpty()) out.put("failedSections", failed);
    }

    private Map<String, Object> buildPlugin() {
        Map<String, Object> m = new LinkedHashMap<>();
        String latest = VersionCheckUtil.getLatestVersion();
        m.put("version", plugin.getDescription().getVersion());
        m.put("latest", "unknown".equals(latest) ? null : latest);
        m.put("updateAvailable", VersionCheckUtil.isUpdateAvailable());
        m.put("debug", plugin.getConfigManager().isDebug());
        m.put("language", plugin.getConfigManager().getDefaultLanguage());

        return m;
    }

    private Map<String, Object> buildServer() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("software", ServerSoftware.get().name());
        m.put("version", Bukkit.getVersion());
        m.put("minecraft", Bukkit.getMinecraftVersion());
        m.put("folia", ServerSoftware.isFolia());
        m.put("onlineMode", Bukkit.getOnlineMode());
        m.put("players", Bukkit.getOnlinePlayers().size());
        m.put("maxPlayers", Bukkit.getMaxPlayers());
        m.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        m.put("java", System.getProperty("java.version"));
        m.put("javaVendor", System.getProperty("java.vendor"));
        m.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        m.put("cpus", Runtime.getRuntime().availableProcessors());


        return m;
    }

    private Map<String, Object> buildPerformance() {
        Map<String, Object> m = new LinkedHashMap<>();

        try {
            List<Double> tps = new ArrayList<>();
            for (double t : Bukkit.getServer().getTPS()) tps.add(round(Math.min(t, 20.0)));
            m.put("tps", tps);
        } catch (Throwable ignored) {
            //folia doesnt have a global tps
        }
        try {
            m.put("mspt", round(Bukkit.getServer().getAverageTickTime()));
        } catch (Throwable ignored) {
            //some forks dont have it
        }
        Runtime rt = Runtime.getRuntime();
        m.put("memoryUsedMb", (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024);
        m.put("memoryMaxMb", rt.maxMemory() / 1024 / 1024);

        return m;

    }

    private List<Map<String, Object>> buildWorlds() {
        var list = new ArrayList<Map<String, Object>>();

        for (World w : Bukkit.getWorlds()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", w.getName());
            m.put("environment", w.getEnvironment().name());
            m.put("players", w.getPlayers().size());
            //getLoadedChunks isnt safe off the region thread on folia
            if (!ServerSoftware.isFolia()){
                m.put("chunks", w.getLoadedChunks().length);
            }

            list.add(m);
        }
        return list;
    }

    private List<Map<String, Object>> buildModules() {
        var c = plugin.getConfigManager();
        List<Map<String, Object>> list = new ArrayList<>();
        module(list, "economy", c.isEconomyEnabled(), plugin.getEconomyManager());
        module(list, "tpa", c.isTPAEnabled(), plugin.getTPAManager());
        module(list, "homes", c.isHomesEnabled(), plugin.getHomeManager());
        module(list, "warps", c.isWarpEnabled(), plugin.getWarpManager());
        module(list, "spawn", c.isSpawnEnabled(), plugin.getSpawnManager());
        module(list, "back", c.isBackEnabled(), plugin.getBackManager());
        module(list, "afk", c.isAfkEnabled(), plugin.getAfkManager());
        module(list, "vanish", c.isVanishEnabled(), plugin.getVanishManager());
        module(list, "fly", true, plugin.getFlyManager()); //fly has no config toggle
        module(list, "kits", c.isKitsEnabled(), plugin.getKitManager());
        module(list, "shop", c.isShopEnabled(), plugin.getShopManager());
        module(list, "auction", c.isAHEnabled(), plugin.getAuctionManager());
        module(list, "sell", c.isSellEnabled(), plugin.getSellManager());
        module(list, "punishments", c.isPunishmentsEnabled(), plugin.getPunishmentManager());
        module(list, "nick", c.isNickEnabled(), plugin.getNickManager());
        module(list, "scoreboard", c.isScoreboardEnabled(), plugin.getScoreboardManager());
        module(list, "backup", c.isBackupEnabled(), plugin.getBackupManager());
        module(list, "chat", c.isChatSystemEnabled(), plugin.getChatManager());
        module(list, "rtp", c.isRTPEnabled(), plugin.getRtpManager());
        module(list, "rules", c.isRulesEnabled(), plugin.getRulesManager());
        return list;
    }

    private void module(List<Map<String, Object>> list, String id, boolean enabled, Object manager) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("enabled", enabled);
        m.put("loaded", manager != null);
        list.add(m);
    }

    private List<Map<String, Object>>  buildIntegrations() {
        List<Map<String, Object>> list = new ArrayList<>();
        integration(list, "Vault", "Vault", plugin.isVaultHooked());
        integration(list, "LuckPerms", "LuckPerms", installed("LuckPerms"));
        integration(list, "PlaceholderAPI", "PlaceholderAPI", installed("PlaceholderAPI"));
        integration(list, "DiscordSRV", "DiscordSRV", plugin.getDiscordSRVHook() != null && plugin.getDiscordSRVHook().isHooked());
        integration(list, "Floodgate", "floodgate", installed("floodgate") && plugin.getBedrockUtil() != null);
        integration(list, "TAB", "TAB", installed("TAB"));
        return list;
    }

    private void integration(List<Map<String, Object>> list, String name,  String pluginName, boolean hooked) {
        Plugin p = Bukkit.getPluginManager().getPlugin(pluginName);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("installed", p != null);
        m.put("hooked", p != null && hooked);

        if (p != null){
            m.put("version", p.getDescription().getVersion());
        }
        list.add(m);
    }

    private boolean installed(String name) {
        return Bukkit.getPluginManager().isPluginEnabled(name);
    }

    private List<Map<String, Object>> buildPlugins() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getName());
            m.put("version", p.getDescription().getVersion());
            m.put("enabled", p.isEnabled());
            if (CONFLICTS.contains(p.getName())) m.put("conflict", true);
            var desc = p.getDescription();

            if (desc.getDescription() != null && !desc.getDescription().isBlank()) {
                m.put("description", desc.getDescription().strip());
            }

            if (!desc.getAuthors().isEmpty()){
                m.put("authors", desc.getAuthors());
            }
            if (desc.getWebsite() != null && !desc.getWebsite().isBlank()) {
                m.put("website", desc.getWebsite());
            }
            //addons = plugins that hook into essc
            boolean addon = !p.getName().equals(plugin.getName()) && (desc.getDepend().contains(plugin.getName()) || desc.getSoftDepend().contains(plugin.getName()));
            if (addon) m.put("addon", true);
            list.add(m);
        }
        list.sort(Comparator.comparing(m -> String.valueOf(m.get("name")), String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private Map<String, Object> buildConfig() throws Exception {
        var c = plugin.getConfigManager();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("general", map("language", c.getDefaultLanguage(), "debug", c.isDebug()));
        m.put("homes", map("enabled", c.isHomesEnabled(), "maxHomes", c.getMaxHomes(), "cooldown", c.getHomeCooldown(), "warmup", c.getHomeWarmup()));
        m.put("warps", map("enabled", c.isWarpEnabled(), "cooldown", c.getWarpCooldown(), "warmup", c.getWarpWarmup()));
        m.put("spawn", map("enabled", c.isSpawnEnabled(), "cooldown", c.getSpawnCooldown(), "warmup", c.getSpawnWarmup()));
        m.put("rtp", map("enabled", c.isRTPEnabled(), "cooldown", c.getRTPCooldown(), "warmup", c.getRTPWarmup(), "minY", c.getRTPMinY(), "maxY", c.getRTPMaxY(), "maxAttempts", c.getRTPMaxAttempts()));
        m.put("afk", map("enabled", c.isAfkEnabled(), "timeout", c.getAfkTimeout()));
        m.put("kits", map("enabled", c.isKitsEnabled(), "mode", c.getKitMode()));
        m.put("backups", map("enabled", c.isBackupEnabled(), "keepLast", c.getBackupKeepLast()));
        m.put("other", map("tpa", c.isTPAEnabled(), "back", c.isBackEnabled(), "vanish", c.isVanishEnabled(), "nick", c.isNickEnabled(), "scoreboard", c.isScoreboardEnabled(), "rules", c.isRulesEnabled()));

        Map<String, Object> files = new LinkedHashMap<>();
        for (String name : List.of("config.yml", "kits.yml")) {
            File f = new File(plugin.getDataFolder(), name);
            if (f.isFile() && f.length() < 512 * 1024) files.put(name, redactYaml(Files.readString(f.toPath(), StandardCharsets.UTF_8)));
        }
        if (!files.isEmpty()) m.put("files", files);

        return m;
    }

    private Map<String, Object> buildData() {
        Map<String, Object> m = new LinkedHashMap<>();

        EconomyManager eco = plugin.getEconomyManager();
        if (eco != null) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("currency", eco.currencyNamePlural());
            e.put("startingBalance", eco.getStartingBalance().toPlainString());
            e.put("maxBalance", eco.hasMaxBalance() ? eco.getMaxBalance().toPlainString() : null);
            try (Connection conn = eco.getDatabase().openFreshConnection(); Statement st = conn.createStatement()) {
                ResultSet rs = st.executeQuery("SELECT COUNT(*) AS c, ROUND(SUM(balance), 2) AS t, SUM(CASE WHEN balance = 0 THEN 1 ELSE 0 END) AS z FROM economy");
                if (rs.next()) {
                    e.put("accounts", rs.getInt("c"));
                    e.put("circulation", rs.getDouble("t"));
                    e.put("emptyAccounts", rs.getInt("z"));
                }
            } catch (Exception ex) {
                e.put("error", redact(String.valueOf(ex.getMessage())));
            }
            m.put("economy", e);
        }

        if (plugin.getHomeManager() != null) {
            Map<String, Object> h = new LinkedHashMap<>();
            try (Connection conn = plugin.getHomeManager().getDatabase().openFreshConnection(); Statement st = conn.createStatement()) {
                ResultSet rs = st.executeQuery("SELECT COUNT(*) AS c, COUNT(DISTINCT uuid) AS o FROM homes");
                if (rs.next()) {
                    h.put("total", rs.getInt("c"));
                    h.put("owners", rs.getInt("o"));
                }
            } catch (Exception ex) {
                h.put("error", redact(String.valueOf(ex.getMessage())));
            }
            m.put("homes", h);
        }

        if (plugin.getWarpManager() != null) {
            var w = plugin.getWarpManager();
            m.put("warps", map("total", w.getAllWarps().size(), "visible", w.getVisibleWarps().size(), "categories", w.getCategories().size()));
        }

        PunishmentManager pm = plugin.getPunishmentManager();
        if (pm != null) {
            m.put("punishments", map("bans", pm.getActiveBans().size(), "ipBans", pm.getActiveIpBans().size(),
                    "mutes", pm.getAllMutes().size(), "networkSync", pm.getNetworkHook() != null));
        }

        if (plugin.getSpawnManager() != null) {
            var spawn = plugin.getSpawnManager();
            var loc = spawn.isSpawnSet() ? spawn.getSpawn() : null;
            m.put("spawn", map("set", spawn.isSpawnSet(), "world", loc != null && loc.getWorld() != null ? loc.getWorld().getName() : null));
        }

        if (plugin.getBackupManager() != null) {
            List<File> files = plugin.getBackupManager().listBackups();
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("count", files.size());
            if (!files.isEmpty()) {
                b.put("latestAt", Instant.ofEpochMilli(files.get(0).lastModified()).toString());
                b.put("latestSizeMb", round(files.get(0).length() / 1024.0 / 1024.0));
            }
            m.put("backups", b);
        }

        int afk = 0, vanished = 0, flying = 0;
        long ping = 0;
        Collection<? extends Player> online = Bukkit.getOnlinePlayers();
        for (Player p : online) {
            if (plugin.getAfkManager() != null && plugin.getAfkManager().isAFK(p)) afk++;
            if (plugin.getVanishManager() != null && plugin.getVanishManager().isVanished(p)) vanished++;
            if (plugin.getFlyManager() != null && plugin.getFlyManager().isFlying(p)) flying++;
            ping += p.getPing();
        }
        m.put("players", map("online", online.size(), "afk", afk, "vanished", vanished, "flying", flying,
                "averagePing", online.isEmpty() ? null : ping / online.size()));

        return m;
    }

    private Map<String, Object> buildLogs() throws Exception {
        File file = new File("logs", "latest.log");
        if (!file.isFile()) return map("available", false);

        //compiled once here bc they run on every single line of the log
        Pattern logLine = Pattern.compile("^\\[(\\d{2}:\\d{2}:\\d{2})(?:] \\[([^\\]]*)/| )(INFO|WARN|ERROR|FATAL|DEBUG)]: ?(.*)$");
        Pattern ansi = Pattern.compile("\u001B\\[[0-9;]*m");
        Pattern digits = Pattern.compile("\\d+(?:[.,]\\d+)*");
        UnaryOperator<String> redact = redactor();

        List<String> head = new ArrayList<>();
        ArrayDeque<String> tail = new ArrayDeque<>();
        int kept = 0;
        Map<String, Map<String, Object>> issues = new LinkedHashMap<>();
        Map<String, Object> current = null;

        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = redact.apply(ansi.matcher(raw).replaceAll(""));
                Matcher mt = logLine.matcher(line);
                boolean prefixed = mt.matches();

                //chat + commands are private (msg contents, /login passwords etc.) so keep them out of the paste
                boolean privateLine = prefixed && ((mt.group(2) != null && mt.group(2).startsWith("Async Chat Thread"))
                        || mt.group(4).contains(" issued server command: "));
                if (!privateLine) {
                    kept++;
                    if (head.size() < LOG_HEAD) head.add(line);
                    else {
                        tail.addLast(line);
                        if (tail.size() > LOG_TAIL) tail.removeFirst();
                    }
                }


                if (!prefixed) {
                    //continuation line, some stack traces print without a prefix
                    if (current != null) addTrace(current, line);
                    continue;
                }
                String level = mt.group(3);
                String msg = mt.group(4);
                if (!level.equals("WARN") && !level.equals("ERROR") && !level.equals("FATAL")) {
                    current = null;
                    continue;
                }
                String trimmed = msg.strip();
                if (trimmed.startsWith("at ") || trimmed.startsWith("Caused by") || trimmed.startsWith("... ") || trimmed.startsWith("Suppressed")) {
                    if (current != null) addTrace(current, trimmed);
                    continue;
                }

                //same error but other coords/ids/numbers = counts as one
                String key = level + digits.matcher(msg).replaceAll("#");
                Map<String, Object> issue = issues.get(key);
                if (issue == null) {
                    if (issues.size() >= 200) { current = null; continue; }
                    issue = new LinkedHashMap<>();
                    issue.put("level", level.equals("WARN") ? "warn" : "error");
                    issue.put("message", msg);
                    issue.put("count", 0);
                    issue.put("firstAt", mt.group(1));
                    issue.put("trace", new ArrayList<String>());
                    issues.put(key, issue);
                    current = issue;
                } else {
                    //same message again, dont collect the trace twice
                    current = null;
                }
                issue.put("count", (int) issue.get("count") + 1);
                issue.put("lastAt", mt.group(1));
            }
        }

        List<Map<String, Object>> list = new ArrayList<>(issues.values());
        for (Map<String, Object> i : list) {
            i.put("essc", mentionsEssc(i));
            if (((List<?>) i.get("trace")).isEmpty()) i.remove("trace");
        }
        //esscs first, then errors, then the loudest ones
        list.sort(Comparator
                .comparing((Map<String, Object> i) -> !(boolean) i.get("essc"))
                .thenComparing(i -> !"error".equals(i.get("level")))
                .thenComparing(i -> -(int) i.get("count")));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("available", true);
        m.put("file", "logs/latest.log");
        m.put("sizeKb", round(file.length() / 1024.0));
        m.put("issueCount", list.size());
        m.put("issues", list.subList(0, Math.min(MAX_ISSUES, list.size())));
        List<String> lines = new ArrayList<>(head);
        int skipped = kept - head.size() - tail.size();
        if (skipped > 0) lines.add("... " + skipped + " lines skipped ...");
        lines.addAll(tail);
        m.put("lines", lines.size() - (skipped > 0 ? 1 : 0));
        m.put("skipped", skipped);
        m.put("tail", lines);
        return m;
    }

    @SuppressWarnings("unchecked")
    private void addTrace(Map<String, Object> issue, String line) {
        List<String> trace = (List<String>) issue.get("trace");
        if (trace.size() < MAX_TRACE){
            trace.add(line.strip());
        }
    }

    @SuppressWarnings("unchecked")
    private boolean mentionsEssc(Map<String, Object> issue) {
        String msg = String.valueOf(issue.get("message"));
        if (msg.contains("EssentialsC") || msg.contains("godlycow")){
            return true;
        }
        Object trace = issue.get("trace");
        if (trace instanceof List<?> t) {
            for (Object l : t) if (String.valueOf(l).contains("godlycow")) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> buildProblems(Map<String, Object> logs, Map<String, String> failed) {
        List<Map<String, Object>> out = new ArrayList<>();
        var c = plugin.getConfigManager();

        try {
            for (Map<String, Object> mod : buildModules()) {
                if (!(boolean) mod.get("enabled") || (boolean) mod.get("loaded")){
                    continue;
                }
                if (ServerSoftware.isFolia() && "scoreboard".equals(mod.get("id")))
                {
                    problem(out, "info", "The scoreboard is turned off because it doesn't support Folia yet.");
                }
                else {
                    problem(out, "error", "The " + mod.get("id") + " module is enabled in the config but failed to load.");
                }
            }
            for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
                if (CONFLICTS.contains(p.getName()) && p.isEnabled()) {
                    problem(out, "error", p.getName() + " is installed. It overrides the same commands as EssentialsC.");
                }
                else if (!p.isEnabled()) {
                    problem(out, "warn", p.getName() + " is installed but failed to enable.");
                }
            }
            if (c.isEconomyEnabled() && !plugin.isVaultHooked()) {
                problem(out, "warn", "Economy is on but Vault isn't hooked, so other plugins can't see balances.");
            }
            if (VersionCheckUtil.isUpdateAvailable()) {
                problem(out, "warn", "EssentialsC " + VersionCheckUtil.getLatestVersion() + " is out. This server runs " + plugin.getDescription().getVersion() + ".");
            }

            try {
                double tps = Bukkit.getServer().getTPS()[0];
                if (tps < 18) problem(out, tps < 15 ? "error" : "warn", "TPS is " + round(tps) + " over the last minute.");
            } catch (Throwable ignored) {
            }

            Runtime rt = Runtime.getRuntime();
            long used = rt.totalMemory() - rt.freeMemory();
            if (used > rt.maxMemory() * 0.85)
                problem(out, "warn", "Memory is " + Math.round(used * 100.0 / rt.maxMemory()) + "% full.");

            if (logs != null && logs.get("issues") instanceof List<?> issues) {
                long ours = issues.stream().filter(i -> Boolean.TRUE.equals(((Map<String, Object>) i).get("essc"))).count();
                if (ours > 0)
                    problem(out, "error", (ours == 1 ? "1 warning or error in the log comes" : ours + " different warnings and errors in the log come") + " from EssentialsC.");
            }

            if (plugin.getSpawnManager() != null && !plugin.getSpawnManager().isSpawnSet())
                problem(out, "info", "No spawn is set, so /spawn does nothing yet.");
            if (plugin.getBackupManager() != null && plugin.getBackupManager().listBackups().isEmpty())
                problem(out, "info", "There are no backups yet.");
            if (c.isDebug())
                problem(out, "info", "Debug mode is on, which makes the console noisy.");
            if (!Bukkit.getOnlineMode() && !ServerSoftware.isFolia())
                problem(out, "info", "The server is in offline mode. That's normal behind a proxy.");
        } catch (Exception e) {
            problem(out, "warn", "Some checks couldn't run: " + redact(String.valueOf(e.getMessage())));
        }

        failed.forEach((k, v) -> problem(out, "warn", "The " + k + " section couldn't be collected: " + v));
        return out;
    }

    private void problem(List<Map<String, Object>> out, String level, String text) {
        out.add(map("level", level, "text", text));
    }

    //blanks out anything that looks like a password/token etc, the file gets posted publicly
    static String redactYaml(String yaml) {
        Pattern secretKey = Pattern.compile("^(\\s*-?\\s*(?:[\\w.]+[-_.])?(?:password|passwd|pass|token|secret|webhook|api[-_]?key|license|username|user|host|jdbc)(?:[-_.][\\w.-]*)?\\s*:)(?!\\s*(?:#.*)?$)(?!\\s*(?:true|false|-?\\d+(?:\\.\\d+)?)\\s*(?:#.*)?$).+$", Pattern.CASE_INSENSITIVE);
        UnaryOperator<String> redact = redactor();
        StringBuilder out = new StringBuilder();
        for (String line : yaml.split("\\R", -1)) {
            Matcher m = secretKey.matcher(line);
            out.append(m.matches() ? m.group(1) + " \"<hidden>\"" : redact.apply(line)).append('\n');
        }
        return out.toString().stripTrailing() + "\n";
    }

    //for one off strings like error msgs
    static String redact(String s) {
        return redactor().apply(s);
    }

    // hides ips, uuids and the owners home folder
    static UnaryOperator<String> redactor() {
        Pattern ipv6 = Pattern.compile("\\[(?=[0-9a-fA-F:]*::|(?:[0-9a-fA-F]{0,4}:){3})[0-9a-fA-F:]+(?:%[\\w.]+)?](?::\\d{1,5})?");
        //dont touch versions like 25.0.5.1+4 or 1.2.3.4-SNAPSHOT
        Pattern ipv4 = Pattern.compile("(?<![\\w.+-])(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?(?![\\w.+-])");
        Pattern uuid = Pattern.compile("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
        Pattern homeUnix = Pattern.compile("/(?:home|Users)/[^/\\s]+");
        Pattern homeWin = Pattern.compile("(?i)[A-Z]:\\\\Users\\\\[^\\\\\\s]+");
        return s -> {
            if (s == null) return null;
            s = ipv6.matcher(s).replaceAll("[ip hidden]");
            s = ipv4.matcher(s).replaceAll("x.x.x.x");
            s = uuid.matcher(s).replaceAll("<uuid>");
            s = homeUnix.matcher(s).replaceAll("~");
            return homeWin.matcher(s).replaceAll("~");
        };
    }

    private <T> T safe(Map<String, String> failed, String name, Section<T> section) {
        try {
            return section.get();
        } catch (Throwable e) {
            failed.put(name, redact(e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "")));
            return null;
        }
    }

    @FunctionalInterface
    private interface Section<T> {
        T get() throws Exception;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
