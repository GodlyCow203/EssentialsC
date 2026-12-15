package net.godlycow.org.essc.plugin.config;

import net.godlycow.org.essc.EssentialsC;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CommandsConfig {

    private final EssentialsC plugin;
    private final File file;
    private FileConfiguration config;
    private final ConfigMigrator migrator;
    //enabled/priority/aliases as they were when commands got registered, those only apply on startup
    private Map<String, String> registeredWith = Map.of();

    public CommandsConfig(EssentialsC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "commands.yml");
        this.migrator = new ConfigMigrator(plugin);
    }

    public void load() {
        if (!file.exists()) {
            plugin.saveResource("commands.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        migrate();
        registeredWith = registrationSettings();
    }
    public List<String> reload() {
        config = YamlConfiguration.loadConfiguration(file);
        migrate();
        plugin.debug("commands.yml reloaded");

        Map<String, String> now = registrationSettings();
        List<String> changed = new ArrayList<>();
        for (String name : now.keySet()) {
            if (!now.get(name).equals(registeredWith.getOrDefault(name, defaultSettings()))) changed.add(name);
        }
        for (String name : registeredWith.keySet()) {
            if (!now.containsKey(name) && !registeredWith.get(name).equals(defaultSettings())) changed.add(name);
        }
        return changed;
    }

    private Map<String, String> registrationSettings() {
        Map<String, String> out = new HashMap<>();
        for (String name : config.getKeys(false)) {
            if (!config.isConfigurationSection(name))
                continue;
            out.put(name, isEnabled(name) + "|" + getPriority(name) + "|" + getAliases(name));
        }
        return out;
    }

    private String defaultSettings() {
        return "true|normal|[]";
    }

    public void migrate() {
        migrator.migrateCommands(config, file);
    }

    public boolean isEnabled(String command) {
        return config.getBoolean(command + ".enabled", true);
    }

    public String getPriority(String command) {
        return config.getString(command + ".priority", "normal").toLowerCase();
    }

    public List<String> getAliases(String command) {
        return config.getStringList(command + ".aliases");
    }

    public long getCooldown(String command) {
        return config.getLong(command + ".cooldown", 0L);
    }

    public String getCooldownBypassPermission(String command) {
        return config.getString(command + ".cooldown-bypass", null);
    }

    public double getCost(String command) {
        return config.getDouble(command + ".cost", 0D);
    }

    public String getCostBypassPermission(String command) {
        return config.getString(command + ".cost-bypass", null);
    }

    public boolean isCustomHelp(String command) {
        return config.getBoolean(command + ".help.custom", false);
    }

    public List<String> getCustomHelpLines(String command) {
        return config.getStringList(command + ".help.lines");
    }

    public FileConfiguration getConfig() {
        return config;
    }
}