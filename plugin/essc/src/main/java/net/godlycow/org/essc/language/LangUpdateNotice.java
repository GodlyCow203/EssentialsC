package net.godlycow.org.essc.language;

import net.godlycow.org.essc.EssentialsC;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class LangUpdateNotice implements Listener {

    public static final String FOLDER = "updated-defaults";

    private final EssentialsC plugin;

    public LangUpdateNotice(EssentialsC plugin) {
        this.plugin = plugin;
    }

    private File stateFile() {
        return new File(new File(plugin.getDataFolder(), "lang/" + FOLDER), "notice.yml");
    }

    public static void record(EssentialsC plugin, int version, Collection<String> files) {
        File file = new File(new File(plugin.getDataFolder(), "lang/" + FOLDER), "notice.yml");
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);

        Set<String> all = new LinkedHashSet<>();

        if (yml.getInt("version", 0) == version)
        {
            all.addAll(yml.getStringList("files"));
        } else {
            yml.set("dismissed", new ArrayList<String>());
        }

        all.addAll(files);

        yml.set("version", version);
        yml.set("files", new ArrayList<>(all));

        try {
            file.getParentFile().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + file.getPath() + ": " + e.getMessage());
        }
    }

    private boolean isPendingFor(UUID uuid) {
        File file = stateFile();
        if (!file.exists())
            return false;

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        if (yml.getStringList("files").isEmpty())
            return false;

        return !yml.getStringList("dismissed").contains(uuid.toString());
    }

    public boolean dismiss(UUID uuid) {
        File file = stateFile();
        if (!file.exists())
            return false;

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        List<String> dismissed = new ArrayList<>(yml.getStringList("dismissed"));

        if (dismissed.contains(uuid.toString()))
            return false;

        dismissed.add(uuid.toString());
        yml.set("dismissed", dismissed);
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + file.getPath() + ": " + e.getMessage());
        }
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        if (!player.isOp())
            return;

        if (!isPendingFor(player.getUniqueId()))
                return;

        player.getScheduler().runDelayed(plugin, task -> {
            if (!player.isOnline())
                return;

            var lang = plugin.getLanguageManager();

            player.sendMessage(lang.get(player, "lang-update.notice"));
            player.sendMessage(lang.get(player, "lang-update.dismiss"));

        }, null, 40L);
    }
}
