package net.godlycow.org.essc.util;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.back.BackManager;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import java.util.concurrent.CompletableFuture;

public final class TeleportHelper {
    private final EssentialsC plugin;
    private volatile boolean asyncTeleportUnsupported = false;

    public TeleportHelper(EssentialsC plugin) {
        this.plugin = plugin;
    }

    public CompletableFuture<Boolean> teleportAsync(Player player, Location location) {
        return teleportAsync(player, location, true);
    }

    public CompletableFuture<Boolean> teleportAsync(Player player, Location location, boolean saveBack) {
        BackManager backManager = plugin.getBackManager();

        if (saveBack && backManager != null && player.isOnline()) {
            backManager.setBackLocation(player, player.getLocation());
        }

        if (!asyncTeleportUnsupported) {
            try {
                return player.teleportAsync(location);
            } catch (UnsupportedOperationException e) {
                asyncTeleportUnsupported = true;
                plugin.getLogger().warning("This server does not support async teleports (" + e.getMessage() + "), using normal teleports instead !");
            }
        }

        return teleportSync(player, location.clone());
    }

    //hybrid servers *like arclight* throw on teleportAsync, so teleport on the players own thread instead
    private CompletableFuture<Boolean> teleportSync(Player player, Location location) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();

        ScheduledTask task = player.getScheduler().run(plugin, t -> {

            try {
                result.complete(player.teleport(location));
            } catch (Throwable ex) {
                result.completeExceptionally(ex);
            }

        }, () -> result.complete(false));

        if (task == null) {
            result.complete(false); //player is already gone
        }

        return result;
    }
}
