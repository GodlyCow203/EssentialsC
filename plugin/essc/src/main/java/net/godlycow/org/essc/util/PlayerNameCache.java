package net.godlycow.org.essc.util;

import net.godlycow.org.essc.EssentialsC;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

//names of everyone who joined before, so tab complete and name lookups dont have to go
//through getOfflinePlayers() on the main thread (that reads player files and lags big servers)
public class PlayerNameCache implements Listener {
    private final EssentialsC plugin;
    private final Map<String, UUID> byName = new ConcurrentHashMap<>();
    private final Map<UUID, String> byUuid = new ConcurrentHashMap<>();

    public PlayerNameCache(EssentialsC plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            long start = System.currentTimeMillis();
            int count = 0;
            for (OfflinePlayer p : plugin.getServer().getOfflinePlayers()) {
                String name = p.getName();
                if (name == null) {
                    continue;
                }
                //dont overwrite someone who joined while this was loading
                if (byUuid.putIfAbsent(p.getUniqueId(), name) == null) {
                    byName.putIfAbsent(name.toLowerCase(Locale.ROOT), p.getUniqueId());
                    count++;
                }
            }
            plugin.debug("Cached " + count + " player names in " + (System.currentTimeMillis() - start) + "ms");
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        put(event.getPlayer());
    }

    private void put(Player player) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        String old = byUuid.put(uuid, name);

        if (old != null && !old.equalsIgnoreCase(name)) {
            byName.remove(old.toLowerCase(Locale.ROOT), uuid);
        }
        byName.put(name.toLowerCase(Locale.ROOT), uuid);
    }

    public UUID getUuid(String name) {
        return name == null ? null : byName.get(name.toLowerCase(Locale.ROOT));
    }

    public String getName(UUID uuid) {
        return byUuid.get(uuid);
    }

    //names starting with the prefix, sorted and capped so a short prefix doesnt send thousands of names
    public List<String> complete(String prefix, int limit) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);

        List<String> out = new ArrayList<>();
        for (String name : byUuid.values()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(name);
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }
}
