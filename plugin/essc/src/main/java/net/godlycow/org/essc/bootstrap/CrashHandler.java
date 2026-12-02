package net.godlycow.org.essc.bootstrap;

import dev.faststats.Attributes;
import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.integration.metrics.faststats.FastStatsManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.logging.Level;

public final class CrashHandler {
    private static final Component CRASH_MESSAGE = Component.text()
            .append(Component.text("[EssentialsC] ", NamedTextColor.RED))
            .append(Component.text("Failed to load ---- check the console for details.", NamedTextColor.WHITE))
            .build();

    //phase is "load" or "enable"
    public static void handle(EssentialsC plugin, Throwable ex, String phase) {
        plugin.getLogger().severe("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        plugin.getLogger().severe("  EssentialsC encountered a fatal error during startup.");
        plugin.getLogger().severe("  " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        plugin.getLogger().severe("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        plugin.getLogger().log(Level.SEVERE, "Stack trace:", ex);

        trackError(plugin, ex, phase);

        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.isOp() || player.hasPermission("essentialsc.admin")) {
                player.sendMessage(CRASH_MESSAGE);
            }
        }

        //this runs onDisable, which shuts faststats down and sends the error
        plugin.getServer().getPluginManager().disablePlugin(plugin);
    }

    private static void trackError(EssentialsC plugin, Throwable ex, String phase) {
        try {
            //faststats only sends anything after ready$, normally that happens at the very end of startup
            plugin.getFastStatsManager().ready();
            FastStatsManager.ERROR_TRACKER.trackError(ex)
                    .attributes(Attributes.empty().put("phase", phase))
                    .handled(false);
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not report the startup error to FastStats: " + t);
        }
    }
}
