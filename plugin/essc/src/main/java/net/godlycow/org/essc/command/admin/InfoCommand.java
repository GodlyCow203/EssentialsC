package net.godlycow.org.essc.command.admin;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.language.LanguageManager;
import net.godlycow.org.essc.plugin.dump.DumpSectionCollector;
import net.godlycow.org.essc.server.software.ServerSoftware;
import net.godlycow.org.essc.util.VersionCheckUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class InfoCommand {

    private final EssentialsC plugin;
    private final LanguageManager lang;

    public InfoCommand(EssentialsC plugin) {
        this.plugin = plugin;
        this.lang = plugin.getLanguageManager();
    }

    public void execute(CommandSender sender) {
        lang.sendLine(sender, lang.get(sender, "essc.info.header"));

        String update;
        if (VersionCheckUtil.isUpdateAvailable())
            update = lang.getRaw(sender, "essc.info.update.available", Map.of("latest", escape(VersionCheckUtil.getLatestVersion())));
        else if (VersionCheckUtil.getLatestVersion().equals("unknown"))
            update = lang.getRaw(sender, "essc.info.update.unknown");
        else
            update = lang.getRaw(sender, "essc.info.update.latest");

        sender.sendMessage(lang.get(sender, "essc.info.plugin", Map.of(
                "version", escape(plugin.getDescription().getVersion()),
                "update", update)));

        String platform = switch (ServerSoftware.get()) {
            case FOLIA -> "Folia";
            case PAPER -> "Paper";
            case SPIGOT -> "Spigot";
        };
        sender.sendMessage(lang.get(sender, "essc.info.software", Map.of(
                "software", escape(Bukkit.getName()),
                "version", escape(Bukkit.getVersion()),
                "platform", platform)));

        sender.sendMessage(lang.get(sender, "essc.info.java", Map.of(
                "java", escape(System.getProperty("java.version")),
                "vendor", escape(System.getProperty("java.vendor")),
                "os", escape(System.getProperty("os.name")))));

        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024;
        long maxMb = runtime.maxMemory() / 1024 / 1024;

        sender.sendMessage(lang.get(sender, "essc.info.performance", Map.of(
                "tps", getTps(),
                "ram_used", String.valueOf(usedMb),
                "ram_max", String.valueOf(maxMb),
                "uptime", formatUptime(ManagementFactory.getRuntimeMXBean().getUptime()))));

        sender.sendMessage(lang.get(sender, "essc.info.players", Map.of(
                "online", String.valueOf(Bukkit.getOnlinePlayers().size()),
                "max", String.valueOf(Bukkit.getMaxPlayers()),
                "worlds", String.valueOf(Bukkit.getWorlds().size()),
                "online_mode", yesNo(sender, Bukkit.getOnlineMode()))));

        sender.sendMessage(lang.get(sender, "essc.info.config", Map.of(
                "language", escape(plugin.getConfigManager().getDefaultLanguage()),
                "small_caps", yesNo(sender, plugin.getConfigManager().isSmallCapsMessages()),
                "debug", yesNo(sender, plugin.getConfigManager().isDebug()))));

        sendModules(sender);
        sendIntegrations(sender);
        sendExpansions(sender);
        sendConflicts(sender);
    }

    @SuppressWarnings("unchecked")
    private void sendModules(CommandSender sender) {
        Map<String, Object> data = new LinkedHashMap<>();
        new DumpSectionCollector(plugin).collect(List.of("modules"), data);

        if (!(data.get("modules") instanceof Map<?, ?> modules))
            return;

        List<String> entries = new ArrayList<>();
        int active = 0;

        for (var module : modules.entrySet()) {
            Map<String, Object> status = (Map<String, Object>) module.getValue();
            String key = String.valueOf(module.getKey());
            String name = switch (key) {
                case "tpa", "afk", "rtp" -> key.toUpperCase(Locale.ROOT);
                default -> Character.toUpperCase(key.charAt(0)) + key.substring(1);
            };

            if (Boolean.TRUE.equals(status.get("active"))) {
                active++;
                entries.add(entry(sender, "on", name, lang.getRaw(sender, "essc.info.state.active")));
            } else if (Boolean.TRUE.equals(status.get("enabledByConfig"))) {
                entries.add(entry(sender, "bad", name, lang.getRaw(sender, "essc.info.state.failed")));
            } else {
                entries.add(entry(sender, "off", name, lang.getRaw(sender, "essc.info.state.disabled")));
            }
        }

        sender.sendMessage(lang.get(sender, "essc.info.modules", Map.of(
                "active", String.valueOf(active),
                "total", String.valueOf(modules.size()),
                "list", joinEntries(sender, entries))));
    }

    private void sendIntegrations(CommandSender sender) {
        List<String> entries = new ArrayList<>();

        addIntegration(sender, entries, "Vault", plugin.isVaultHooked());
        addIntegration(sender, entries, "LuckPerms", true);
        addIntegration(sender, entries, "PlaceholderAPI", true);
        addIntegration(sender, entries, "DiscordSRV", plugin.getDiscordSRVHook() != null);
        addIntegration(sender, entries, "floodgate", plugin.getBedrockUtil() != null);
        addIntegration(sender, entries, "TAB", true);

        sender.sendMessage(lang.get(sender, "essc.info.integrations", Map.of("list", joinEntries(sender, entries))));
    }

    private void addIntegration(CommandSender sender, List<String> entries, String pluginName, boolean hooked) {
        Plugin other = Bukkit.getPluginManager().getPlugin(pluginName);
        String name = pluginName.equals("floodgate") ? "Floodgate" : pluginName;

        if (other == null) {
            entries.add(entry(sender, "off", name, lang.getRaw(sender, "essc.info.state.missing")));
        } else if (other.isEnabled() && hooked) {
            String state = lang.getRaw(sender, "essc.info.state.hooked", Map.of("version", escape(other.getDescription().getVersion())));
            entries.add(entry(sender, "on", name, state));
        } else {
            entries.add(entry(sender, "bad", name, lang.getRaw(sender, "essc.info.state.not_hooked")));
        }
    }

    private void sendExpansions(CommandSender sender) {
        List<String> entries = new ArrayList<>();

        for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            var description = other.getDescription();
            if (!description.getDepend().contains(plugin.getName()) && !description.getSoftDepend().contains(plugin.getName()))
                continue;

            Map<String, String> version = Map.of("version", escape(description.getVersion()));
            if (other.isEnabled())
                entries.add(entry(sender, "on", other.getName(), lang.getRaw(sender, "essc.info.state.hooked", version)));
            else
                entries.add(entry(sender, "bad", other.getName(), lang.getRaw(sender, "essc.info.state.plugin_disabled", version)));
        }

        sender.sendMessage(lang.get(sender, "essc.info.expansions", Map.of("list", joinEntries(sender, entries))));
    }

    private void sendConflicts(CommandSender sender) {
        List<String> conflicts = new ArrayList<>();

        for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            if (other.getName().equals("Essentials") || other.getName().equals("CMI"))
                conflicts.add(escape(other.getName()));
        }

        if (conflicts.isEmpty())
            return;

        sender.sendMessage(lang.get(sender, "essc.info.conflicts", Map.of("list", String.join(", ", conflicts))));
    }

    private String entry(CommandSender sender, String style, String name, String state) {
        return lang.getRaw(sender, "essc.info.item." + style, Map.of("name", escape(name), "state", state));
    }

    private String joinEntries(CommandSender sender, List<String> entries) {
        if (entries.isEmpty())
            return lang.getRaw(sender, "essc.info.none");

        return String.join(lang.getRaw(sender, "essc.info.separator"), entries);
    }

    private String yesNo(CommandSender sender, boolean value) {
        return lang.getRaw(sender, value ? "essc.info.yes" : "essc.info.no");
    }

    private String getTps() {
        try {
            double tps = Math.min(20.0, Bukkit.getServer().getTPS()[0]);
            return String.format(Locale.ROOT, "%.1f", tps);
        } catch (Throwable ignored) {
            return "n/a";
        }
    }

    private String formatUptime(long millis) {
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = seconds % 86400 / 3600;
        long minutes = seconds % 3600 / 60;

        if (days > 0)
            return days + "d " + hours + "h " + minutes + "m";
        if (hours > 0)
            return hours + "h " + minutes + "m";

        return minutes + "m " + seconds % 60 + "s";
    }

    private String escape(String text) {
        return text == null ? "?" : MiniMessage.miniMessage().escapeTags(text);
    }
}
